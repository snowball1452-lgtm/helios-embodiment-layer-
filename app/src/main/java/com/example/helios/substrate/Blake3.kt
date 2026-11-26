package com.example.helios.substrate

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin BLAKE3 cryptographic hash & extendable-output function (XOF).
 * Matches the canonical Rust `blake3` crate output byte-for-byte across all 3 Tri-Merkle axes,
 * blob CIDs, and 256-lane CRT wave projections.
 */
object Blake3 {
    private const val OUT_LEN = 32
    private const val BLOCK_LEN = 64
    private const val CHUNK_LEN = 1024

    private const val CHUNK_START = 1 shl 0
    private const val CHUNK_END = 1 shl 1
    private const val PARENT = 1 shl 2
    private const val ROOT = 1 shl 3

    private val IV = intArrayOf(
        0x6A09E667, 0xBB67AE85.toInt(), 0x3C6EF372, 0xA54FF53A.toInt(),
        0x510E527F, 0x9B05688C.toInt(), 0x1F83D9AB, 0x5BE0CD19
    )

    private val MSG_PERMUTATION = intArrayOf(2, 6, 3, 10, 7, 0, 4, 13, 1, 11, 12, 5, 9, 14, 15, 8)

    private fun g(state: IntArray, a: Int, b: Int, c: Int, d: Int, mx: Int, my: Int) {
        state[a] = state[a] + state[b] + mx
        state[d] = Integer.rotateRight(state[d] xor state[a], 16)
        state[c] = state[c] + state[d]
        state[b] = Integer.rotateRight(state[b] xor state[c], 12)
        state[a] = state[a] + state[b] + my
        state[d] = Integer.rotateRight(state[d] xor state[a], 8)
        state[c] = state[c] + state[d]
        state[b] = Integer.rotateRight(state[b] xor state[c], 7)
    }

    private fun round(state: IntArray, m: IntArray) {
        g(state, 0, 4, 8, 12, m[0], m[1])
        g(state, 1, 5, 9, 13, m[2], m[3])
        g(state, 2, 6, 10, 14, m[4], m[5])
        g(state, 3, 7, 11, 15, m[6], m[7])
        g(state, 0, 5, 10, 15, m[8], m[9])
        g(state, 1, 6, 11, 12, m[10], m[11])
        g(state, 2, 7, 8, 13, m[12], m[13])
        g(state, 3, 4, 9, 14, m[14], m[15])
    }

    private fun permute(m: IntArray) {
        val copy = m.copyOf()
        for (i in 0 until 16) {
            m[i] = copy[MSG_PERMUTATION[i]]
        }
    }

    private fun compress(
        cv: IntArray,
        blockWords: IntArray,
        counter: Long,
        blockLen: Int,
        flags: Int
    ): IntArray {
        val state = intArrayOf(
            cv[0], cv[1], cv[2], cv[3],
            cv[4], cv[5], cv[6], cv[7],
            IV[0], IV[1], IV[2], IV[3],
            counter.toInt(), (counter ushr 32).toInt(), blockLen, flags
        )
        val m = blockWords.copyOf()
        repeat(7) { roundIdx ->
            round(state, m)
            if (roundIdx < 6) permute(m)
        }
        for (i in 0 until 8) {
            state[i] = state[i] xor state[i + 8]
            state[i + 8] = state[i + 8] xor cv[i]
        }
        return state
    }

    private fun wordsFromBytes(bytes: ByteArray, offset: Int, len: Int): IntArray {
        val padded = ByteArray(BLOCK_LEN)
        if (len > 0) {
            System.arraycopy(bytes, offset, padded, 0, minOf(len, BLOCK_LEN))
        }
        val words = IntArray(16)
        val buf = ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 16) {
            words[i] = buf.int
        }
        return words
    }

    private class Output(
        val inputCv: IntArray,
        val blockWords: IntArray,
        val counter: Long,
        val blockLen: Int,
        val flags: Int
    ) {
        fun chainingValue(): IntArray = compress(inputCv, blockWords, counter, blockLen, flags).copyOf(8)

        fun rootBytes(outLen: Int): ByteArray {
            val out = ByteArray(outLen)
            var outOffset = 0
            var outputBlockCounter = 0L
            while (outOffset < outLen) {
                val words = compress(inputCv, blockWords, outputBlockCounter, blockLen, flags or ROOT)
                val blockBytes = ByteArray(64)
                val bb = ByteBuffer.wrap(blockBytes).order(ByteOrder.LITTLE_ENDIAN)
                for (w in words) bb.putInt(w)
                val take = minOf(64, outLen - outOffset)
                System.arraycopy(blockBytes, 0, out, outOffset, take)
                outOffset += take
                outputBlockCounter++
            }
            return out
        }
    }

    private class ChunkState(val keyWords: IntArray, val chunkCounter: Long, val flags: Int) {
        var cv = keyWords.copyOf()
        val block = ByteArray(BLOCK_LEN)
        var blockLen = 0
        var blocksCompressed = 0

        fun len(): Int = BLOCK_LEN * blocksCompressed + blockLen

        private fun startFlag(): Int = if (blocksCompressed == 0) CHUNK_START else 0

        fun update(input: ByteArray, start: Int, count: Int) {
            var pos = start
            var rem = count
            while (rem > 0) {
                if (blockLen == BLOCK_LEN) {
                    val words = wordsFromBytes(block, 0, BLOCK_LEN)
                    cv = compress(cv, words, chunkCounter, BLOCK_LEN, flags or startFlag()).copyOf(8)
                    blocksCompressed++
                    block.fill(0)
                    blockLen = 0
                }
                val want = BLOCK_LEN - blockLen
                val take = minOf(want, rem)
                System.arraycopy(input, pos, block, blockLen, take)
                blockLen += take
                pos += take
                rem -= take
            }
        }

        fun output(): Output {
            val words = wordsFromBytes(block, 0, blockLen)
            return Output(cv, words, chunkCounter, blockLen, flags or startFlag() or CHUNK_END)
        }
    }

    class Hasher {
        private val keyWords = IV.copyOf()
        private var chunkState = ChunkState(keyWords, 0L, 0)
        private val cvStack = ArrayList<IntArray>()

        private fun addChunkChainingValue(newCv: IntArray, totalChunks: Long) {
            var cv = newCv
            var chunks = totalChunks
            while ((chunks and 1L) == 0L) {
                val left = cvStack.removeAt(cvStack.lastIndex)
                val blockWords = IntArray(16)
                System.arraycopy(left, 0, blockWords, 0, 8)
                System.arraycopy(cv, 0, blockWords, 8, 8)
                cv = Output(keyWords, blockWords, 0L, BLOCK_LEN, PARENT).chainingValue()
                chunks = chunks ushr 1
            }
            cvStack.add(cv)
        }

        fun update(input: ByteArray): Hasher {
            var pos = 0
            var rem = input.size
            while (rem > 0) {
                if (chunkState.len() == CHUNK_LEN) {
                    val chunkCv = chunkState.output().chainingValue()
                    val totalChunks = chunkState.chunkCounter + 1
                    addChunkChainingValue(chunkCv, totalChunks)
                    chunkState = ChunkState(keyWords, totalChunks, 0)
                }
                val want = CHUNK_LEN - chunkState.len()
                val take = minOf(want, rem)
                chunkState.update(input, pos, take)
                pos += take
                rem -= take
            }
            return this
        }

        fun update(text: String): Hasher = update(text.toByteArray(Charsets.UTF_8))

        fun updateIntLE(value: Int): Hasher {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
            return update(b)
        }

        fun updateUInt16LE(value: Int): Hasher {
            val b = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
            return update(b)
        }

        fun updateLongLE(value: Long): Hasher {
            val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()
            return update(b)
        }

        fun finalizeBytes(outLen: Int = OUT_LEN): ByteArray {
            var output = chunkState.output()
            var i = cvStack.size
            while (i > 0) {
                i--
                val right = output.chainingValue()
                val left = cvStack[i]
                val blockWords = IntArray(16)
                System.arraycopy(left, 0, blockWords, 0, 8)
                System.arraycopy(right, 0, blockWords, 8, 8)
                output = Output(keyWords, blockWords, 0L, BLOCK_LEN, PARENT)
            }
            return output.rootBytes(outLen)
        }
    }

    fun hash(input: ByteArray): ByteArray = Hasher().update(input).finalizeBytes(OUT_LEN)

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun fromHex(hex: String): ByteArray? {
        if (hex.length != 64 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return null
        }
        return ByteArray(32) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
