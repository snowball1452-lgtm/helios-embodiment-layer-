package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.helios.agent.EndpointKind
import com.example.helios.agent.HeliosRouter
import com.example.helios.agent.HeliosToolSchemas
import com.example.helios.agent.PhysarumRegistry
import com.example.helios.agent.PhysarumTubeUpdater
import com.example.helios.agent.SkillRegistry
import com.example.helios.ai.AicoreNanoAvailability
import com.example.helios.ai.GeminiCarbonClient
import com.example.helios.ai.LiteRtLmModelCatalog
import com.example.helios.ai.ModelLabVerdict
import com.example.helios.ai.OllamaClient
import com.example.helios.ai.OnDeviceLlmEngine
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.ai.OnDeviceModelLabRunner
import com.example.helios.ai.OnDeviceReadinessSummary
import com.example.helios.body.BodyActionKind
import com.example.helios.body.BodyIntent
import com.example.helios.body.HeliosBody
import com.example.helios.body.PhysarumCreatureBody
import com.example.helios.computer.AgentComputerEngine
import com.example.helios.computer.AgentFileSystem
import com.example.helios.computer.ArtCraftMcpBridge
import com.example.helios.computer.ArtifactParser
import com.example.helios.computer.DeltaAssertVerdict
import com.example.helios.computer.DriftWatchdog
import com.example.helios.computer.LoopbackShadowTwinServer
import com.example.helios.computer.MotorProofVerifier
import com.example.helios.computer.MujocoMotorBridge
import com.example.helios.computer.RemoteComputerBridge
import com.example.helios.computer.TwinPhysicsGate
import com.example.helios.computer.TwinSafetyVerdict
import com.example.helios.sensory.AtomicFactRetriever
import com.example.helios.sensory.HardwareProprioception
import com.example.helios.sensory.ShopDrawerAuditEngine
import com.example.helios.data.AnchorKind
import com.example.helios.data.CompanionItemEntity
import com.example.helios.data.CompanionItemKind
import com.example.helios.data.CompanionItemStatus
import com.example.helios.data.HeliosDatabase
import com.example.helios.data.HeliosSettings
import com.example.helios.data.HeliocentricStore
import com.example.helios.data.RoutingOverride
import com.example.helios.data.SkillKind
import com.example.helios.data.TaskSignature
import com.example.helios.security.AuthWallet
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.security.CallerTrustDomain
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.security.EdgeGaugeStatus
import com.example.helios.security.GateCoverageAuditor
import com.example.helios.security.LeaseViolationException
import com.example.helios.security.MissingVaultKeyException
import com.example.helios.security.PrivilegedActionCategory
import com.example.helios.security.SecurityVault
import com.example.helios.security.SeedPodGaugeRegistry
import com.example.helios.security.SeedPodProvenanceVerifier
import com.example.helios.security.SignatureAlgorithm
import com.example.helios.security.VaultAliases
import com.example.helios.security.VaultIntegrityAuditor
import com.example.helios.sensory.EmbeddingBackendKind
import com.example.helios.sensory.EmbeddingGemmaCatalog
import com.example.helios.sensory.EmbeddingGemmaPrefixer
import com.example.helios.sensory.GemmaJudgmentDaemon
import com.example.helios.sensory.JudgmentRoute
import com.example.helios.sensory.LiteRtEmbedder
import com.example.helios.sensory.PlayAiPackBridge
import com.example.helios.sensory.VoiceServiceBus
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.CrtSignalField
import com.example.helios.substrate.DiffusiveSynapse
import com.example.helios.substrate.GENESIS_HASH
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.HeliosException
import com.example.helios.substrate.ModelTier
import com.example.helios.substrate.PhenoDomain
import com.example.helios.substrate.QuantizedPhenoField
import com.example.helios.substrate.ReflexAction
import com.example.helios.substrate.ReflexArcTable
import com.example.helios.substrate.TriMerkleVertex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeliosSubstrateTest {
    private lateinit var context: Context
    private lateinit var db: HeliosDatabase
    private lateinit var store: HeliocentricStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HeliosDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = HeliocentricStore(context, db.heliosDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun triMerkleAxis3ReflectsSynapseChanges() {
        val splat = GaussianSplat8D.fromSigma(floatArrayOf(1f, -0.5f, 0.25f, 0f, 0f, 0f, 0f, 0f), 0.5f, 1f)
        val synA = DiffusiveSynapse("01".repeat(32), "02".repeat(32), ModelTier.HydrogenFast, lastStepUnixMs = 100L)
        val synB = synA.copy().apply {
            stepLithiumMold(3.0, verifiedGroundTruth = false, neighborMeanTheta = 0.0, dtSecs = 2.0, nowUnixMs = 200L)
        }

        val qA = DiffusiveSynapse.quantizeField(listOf(synA))
        val qB = DiffusiveSynapse.quantizeField(listOf(synB))

        val fieldA = QuantizedPhenoField.fromComponents(splat, qA, ByteArray(32) { 7 })
        val fieldB = QuantizedPhenoField.fromComponents(splat, qB, ByteArray(32) { 7 })

        val payload = "same payload".toByteArray(Charsets.UTF_8)
        val v1 = TriMerkleVertex.forgeThreeAtOnce(payload, GENESIS_HASH, 1000L, "island-1", GENESIS_HASH, fieldA)
        val v2 = TriMerkleVertex.forgeThreeAtOnce(payload, GENESIS_HASH, 1000L, "island-1", GENESIS_HASH, fieldB)

        assertEquals(v1.contentRootHex, v2.contentRootHex)
        assertEquals(v1.causalRootHex, v2.causalRootHex)
        assertNotEquals(v1.fieldRootHex, v2.fieldRootHex)
        assertNotEquals(v1.triadSealHex, v2.triadSealHex)
        assertTrue(v1.verifySeal() && v2.verifySeal())
    }

    @Test
    fun lithiumDendriteThrottlesUnverifiedSpam() {
        val syn = DiffusiveSynapse("01".repeat(32), "02".repeat(32), ModelTier.HydrogenFast, lastStepUnixMs = 0L)
        val initial = syn.effectiveConductance(0.2, 0.0)

        for (step in 1..10) {
            syn.stepLithiumMold(2.5, verifiedGroundTruth = false, neighborMeanTheta = 0.05, dtSecs = 1.0, nowUnixMs = step * 1000L)
        }
        val throttled = syn.effectiveConductance(0.2, 0.0)
        assertTrue("Expected unverified spam to throttle conductance", throttled < initial)

        for (step in 11..30) {
            syn.stepLithiumMold(1.0, verifiedGroundTruth = true, neighborMeanTheta = 0.1, dtSecs = 1.0, nowUnixMs = step * 1000L)
        }
        val annealed = syn.effectiveConductance(0.2, 0.0)
        assertTrue(annealed > throttled)
    }

    @Test
    fun quarantinePerimeterBlocksRing3AndPromotesCleanly() = runBlocking {
        val splat = GaussianSplat8D.fromSigma(floatArrayOf(0.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f), 0.4f, 1f)
        val receipt = store.ingestBlob(
            payload = "external untrusted payload".toByteArray(Charsets.UTF_8),
            modality = BlobModality.UserUtterance,
            originIslandId = "island-ext",
            parentCids = emptyList(),
            splat = splat,
            trustedInternal = false
        )

        val (cHead, fHead) = store.currentHeadRoots()
        assertEquals(Blake3.toHex(GENESIS_HASH), Blake3.toHex(cHead))
        assertEquals(Blake3.toHex(GENESIS_HASH), Blake3.toHex(fHead))

        var blocked = false
        try {
            store.expressPhenoTrait(
                traitKey = "reflex.test",
                domain = PhenoDomain.CommunicationReflex,
                signalDelta = 0.5,
                evidenceCid = receipt.envelope.cid,
                plasticityLambda = 0.1
            )
        } catch (_: HeliosException.QuarantineViolation) {
            blocked = true
        }
        assertTrue(blocked)
        assertFalse(store.verifyTriad(receipt.envelope.cid))

        val promoted = store.promoteFromQuarantine(receipt.envelope.cid, 0.96, null)!!
        assertTrue(promoted.vertex.verifySeal())
        assertTrue(store.verifyTriad(promoted.envelope.cid))

        val pheno = store.expressPhenoTrait(
            traitKey = "reflex.test",
            domain = PhenoDomain.CommunicationReflex,
            signalDelta = 0.8,
            evidenceCid = promoted.envelope.cid,
            plasticityLambda = 0.05
        )
        assertTrue(pheno.expressionStrength > 0.5)

        val hits = store.queryGaussianField(floatArrayOf(0.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f), 5, 0.1f)
        assertEquals(1, hits.size)
        assertEquals(promoted.envelope.cid, hits[0].cid)
    }

    @Test
    fun crtTunerLocksCoherentSignalOutOfNoise() {
        val crt = CrtSignalField(0.70f)
        val signal = CrtSignalField.projectBytesToWave("consistent user intent vector".toByteArray(Charsets.UTF_8))

        var locked = false
        for (i in 0 until 20) {
            val status = crt.tuneFrame(signal, verified = true)
            if (status.locked) {
                locked = true
                break
            }
        }
        assertTrue("CRT tuner failed to lock onto coherent signal", locked)
    }

    @Test
    fun agentFileSystemEnforcesPrivateJail() = runBlocking {
        val fs = AgentFileSystem(context)
        fs.createDirectory("/workspace/sub")
        fs.writeFile("/workspace/sub/hello.txt", "helios")
        assertEquals("helios", fs.readFile("/workspace/sub/hello.txt"))

        var escaped = false
        try {
            fs.resolvePath("../../etc/passwd")
        } catch (_: SecurityException) {
            escaped = true
        }
        assertTrue("Path traversal outside agent FS must throw SecurityException", escaped)
    }

    @Test
    fun authWalletEncryptsAndInjectsBearerOnlyAtHttpBoundary() = runBlocking {
        val wallet = AuthWallet(context)
        wallet.removeSecret(VaultAliases.OLLAMA_CLOUD)
        val interceptor = AuthWalletInterceptor(wallet)

        var capturedAuthHeader: String? = null
        var capturedMarkerHeader: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                capturedAuthHeader = chain.request().header("Authorization")
                capturedMarkerHeader = chain.request().header(AuthWalletInterceptor.HEADER_VAULT_ALIAS)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        // 1. Missing required key must throw MissingVaultKeyException before hitting wire
        var missingThrown = false
        try {
            val req = Request.Builder()
                .url("https://ollama.com/api/chat")
                .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
                .header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
                .build()
            client.newCall(req).execute().close()
        } catch (_: MissingVaultKeyException) {
            missingThrown = true
        }
        assertTrue("Expected MissingVaultKeyException when vault slot is empty", missingThrown)

        // 2. Putting secret seals in Tink + injects Bearer at HTTP boundary while stripping internal marker
        wallet.putSecret(VaultAliases.OLLAMA_CLOUD, "oll_secret_abc123")
        assertTrue(wallet.hasSecret(VaultAliases.OLLAMA_CLOUD))
        val authedReq = Request.Builder()
            .url("https://ollama.com/api/chat")
            .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
            .header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
            .build()
        client.newCall(authedReq).execute().close()

        assertEquals("Bearer oll_secret_abc123", capturedAuthHeader)
        assertNull("Internal X-Helios-Vault-Alias marker must be stripped before wire", capturedMarkerHeader)
    }

    @Test
    fun capabilityLeaseEnforcesDirectoriesStepsAndTokens() {
        var lease = CapabilityLease.fiveStepAuditLease("test-audit")
        lease = CapabilityLeaseGuard.validateToolAndConsumeStep(lease, "computer.list_dir", "/workspace", 100)
        assertEquals(1, lease.stepsUsed)

        var dirBlocked = false
        try {
            CapabilityLeaseGuard.validateToolAndConsumeStep(lease, "computer.write_file", "/etc/shadow", 50)
        } catch (_: LeaseViolationException) {
            dirBlocked = true
        }
        assertTrue("Lease must block directories outside allowedDirectories", dirBlocked)

        for (i in 2..5) {
            lease = CapabilityLeaseGuard.validateToolAndConsumeStep(lease, "computer.read_file", "/workspace/a.txt", 100)
        }
        var stepCapHit = false
        try {
            CapabilityLeaseGuard.validateToolAndConsumeStep(lease, "computer.read_file", "/workspace/a.txt", 100)
        } catch (_: LeaseViolationException) {
            stepCapHit = true
        }
        assertTrue("Lease must enforce hard step ceiling", stepCapHit)
    }

    @Test
    fun motorProofVerifierAssertsOnDiskBlake3Digest() = runBlocking {
        val fs = AgentFileSystem(context)
        val verifier = MotorProofVerifier(fs)
        val start = System.currentTimeMillis()
        val pre = verifier.capturePreHash("/workspace/pow_test.txt")
        fs.writeFile("/workspace/pow_test.txt", "verified-payload")

        val passReceipt = verifier.verifyFileWriteProof("/workspace/pow_test.txt", "verified-payload", pre, start)
        assertTrue(passReceipt.proofVerified)
        assertEquals(DeltaAssertVerdict.PASS, passReceipt.deltaVerdict)
        assertTrue(passReceipt.detail.contains("Delta Assert PASS"))

        val failReceipt = verifier.verifyFileWriteProof("/workspace/pow_test.txt", "tampered-payload", pre, start)
        assertFalse(failReceipt.proofVerified)
        assertEquals(DeltaAssertVerdict.MISMATCH, failReceipt.deltaVerdict)
    }

    @Test
    fun reflexArcTableMatchesVoiceTriggersInUnder15Ms() {
        val table = ReflexArcTable()
        val pauseAction = table.evaluateVoiceTrigger("Helios Pause right now")
        val statusAction = table.evaluateVoiceTrigger("Helios Status please")
        val wakeAction = table.evaluateVoiceTrigger("Hey Helios check workspace")
        val noneAction = table.evaluateVoiceTrigger("Write a haiku about solar wind")

        assertEquals(ReflexAction.PAUSE_AND_STEER, pauseAction)
        assertEquals(ReflexAction.READ_STATUS, statusAction)
        assertEquals(ReflexAction.ACTIVATE_STT_WINDOW, wakeAction)
        assertEquals(ReflexAction.NONE, noneAction)
        assertEquals(3, table.totalZeroLlmHits.value)
        assertTrue(table.recentHits.value.all { it.latencyMicros < 15_000L })
    }

    @Test
    fun securityVaultStoresAndInjectsBearerViaInterceptor() = runBlocking {
        val vault = SecurityVault(context)
        val wallet = AuthWallet(vault)
        vault.deleteSecret(VaultAliases.OLLAMA_CLOUD)
        assertFalse(vault.containsSecret(VaultAliases.OLLAMA_CLOUD))

        vault.storeSecret(VaultAliases.OLLAMA_CLOUD, "vault_secret_xyz")
        assertTrue(wallet.hasSecret(VaultAliases.OLLAMA_CLOUD))

        var capturedAuth: String? = null
        var capturedMarker: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthWalletInterceptor(wallet))
            .addInterceptor { chain ->
                capturedAuth = chain.request().header("Authorization")
                capturedMarker = chain.request().header(AuthWalletInterceptor.HEADER_VAULT_ALIAS)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val req = Request.Builder()
            .url("https://ollama.com/api/chat")
            .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
            .header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
            .build()
        client.newCall(req).execute().close()

        assertEquals("Bearer vault_secret_xyz", capturedAuth)
        assertNull(capturedMarker)
    }

    @Test
    fun mrl256AndJudgeEvent256dCoversAllFourRoutes() {
        // 1. NaN & zero-energy guard
        val nanVec = FloatArray(768) { if (it == 12) Float.NaN else 0.1f }
        assertNull(GemmaJudgmentDaemon.mrlSliceAndNormalize256(nanVec))
        val zeroVec = FloatArray(768) { 0f }
        assertNull(GemmaJudgmentDaemon.mrlSliceAndNormalize256(zeroVec))

        // 2. Unit normalization on 256 slice
        val raw768 = FloatArray(768) { if (it == 0) 3f else if (it == 1) 4f else 0f }
        val unit256 = GemmaJudgmentDaemon.mrlSliceAndNormalize256(raw768)!!
        assertEquals(0.6f, unit256[0], 1e-4f)
        assertEquals(0.8f, unit256[1], 1e-4f)

        val anchor0 = FloatArray(256).apply { this[0] = 1f }
        val noise0 = FloatArray(256).apply { this[5] = 1f }

        // Route 1: DropAmbientNoise on low CRT coherence (< 0.25) or noise >= 0.72
        val droppedCrt = GemmaJudgmentDaemon.judgeEvent256d(anchor0, listOf(anchor0), listOf(noise0), crtCoherence = 0.10f)
        assertTrue(droppedCrt is JudgmentRoute.DropAmbientNoise)
        val droppedNoise = GemmaJudgmentDaemon.judgeEvent256d(noise0, listOf(anchor0), listOf(noise0), crtCoherence = 0.90f)
        assertTrue(droppedNoise is JudgmentRoute.DropAmbientNoise)

        // Route 2: Layer1Reflex (>= 0.82)
        val reflexVec = FloatArray(256).apply { this[0] = 0.95f; this[1] = 0.3122f }
        val reflexRoute = GemmaJudgmentDaemon.judgeEvent256d(reflexVec, listOf(anchor0), listOf(noise0), crtCoherence = 0.90f)
        assertTrue(reflexRoute is JudgmentRoute.Layer1Reflex)

        // Route 3: RouteHydrogen (0.55..0.82)
        val hydVec = FloatArray(256).apply { this[0] = 0.65f; this[1] = 0.7599f }
        val hydRoute = GemmaJudgmentDaemon.judgeEvent256d(hydVec, listOf(anchor0), listOf(noise0), crtCoherence = 0.90f)
        assertTrue(hydRoute is JudgmentRoute.RouteHydrogen)

        // Route 4: EscalateCarbonRing0 (< 0.55)
        val novelVec = FloatArray(256).apply { this[2] = 1f }
        val carbonRoute = GemmaJudgmentDaemon.judgeEvent256d(novelVec, listOf(anchor0), listOf(noise0), crtCoherence = 0.90f)
        assertTrue(carbonRoute is JudgmentRoute.EscalateCarbonRing0)
    }

    @Test
    fun voiceBargeInRevokesActiveLeaseBeforeMotorAct() = runBlocking {
        val fs = AgentFileSystem(context)
        val computer = AgentComputerEngine(fs, RemoteComputerBridge(), db.heliosDao(), store)
        val lease = CapabilityLease.defaultInteractiveLease(ownerId = "island-bargein")
        CapabilityLeaseGuard.registerActiveLease(lease)

        val revokedCount = CapabilityLeaseGuard.revokeActiveLeases("Helios hold up")
        assertTrue(revokedCount >= 1)
        assertTrue(CapabilityLeaseGuard.isLeaseFrozen(lease))

        var blockedByBargeIn = false
        try {
            computer.executeCommand("echo should_block", HeliosSettings(), "island-bargein", lease)
        } catch (_: LeaseViolationException) {
            blockedByBargeIn = true
        }
        assertTrue("Motor act must halt cleanly once Barge-In revokes active lease", blockedByBargeIn)
        CapabilityLeaseGuard.clearRevocation(lease.leaseId)
    }

    @Test
    fun driftWatchdogAndAnchorBankEnforceGroundTruthLoop() = runBlocking {
        val dao = db.heliosDao()
        val crt = CrtSignalField(0.70f)
        val wallet = AuthWallet(SecurityVault(context))
        val daemon = GemmaJudgmentDaemon(dao, crt, OllamaClient(AuthWalletInterceptor(wallet)))

        daemon.seedDefaultAnchorsIfEmpty()
        val added = daemon.addAnchor(
            label = "Workspace Check",
            rawText = "verify workspace integrity and list artifacts",
            kind = AnchorKind.POSITIVE_REFLEX,
            reflexCommand = "ls /workspace"
        )
        assertEquals(
            "title: Workspace Check | text: verify workspace integrity and list artifacts",
            added.prefixedDocumentText
        )
        assertEquals(
            "task: search result | query: verify workspace integrity",
            EmbeddingGemmaPrefixer.formatQuery("verify workspace integrity")
        )

        val evaluated = daemon.evaluateInput("verify workspace integrity and list artifacts", crtCoherenceOverride = 0.90f)
        assertTrue(evaluated.route is JudgmentRoute.Layer1Reflex)

        // Verify NO_CHANGE detection & DriftWatchdog > 0.94 hard stop
        val fs = AgentFileSystem(context)
        val verifier = MotorProofVerifier(fs)
        fs.writeFile("/workspace/idempotent.txt", "same")
        val pre = verifier.capturePreHash("/workspace/idempotent.txt")
        val noChangeReceipt = verifier.verifyFileWriteProof("/workspace/idempotent.txt", "same", pre, System.currentTimeMillis())
        assertEquals(DeltaAssertVerdict.NO_CHANGE, noChangeReceipt.deltaVerdict)

        val highImpedanceSyn = DiffusiveSynapse("01".repeat(32), "02".repeat(32), ModelTier.HydrogenFast, lastStepUnixMs = 0L)
        for (i in 1..15) {
            highImpedanceSyn.stepLithiumMold(3.0, verifiedGroundTruth = false, neighborMeanTheta = 0.0, dtSecs = 2.0, nowUnixMs = i * 1000L)
        }
        val drift = DriftWatchdog.computeDriftScore(
            synapses = listOf(highImpedanceSyn),
            meanCrtBurnIn = 0.95f,
            consecutiveNoChangeCount = 3
        )
        assertTrue("Expected drift > 0.94 on 3x NO_CHANGE + high impedance, got $drift", drift > DriftWatchdog.DRIFT_HARD_STOP_THRESHOLD)
    }

    @Test
    fun artifactParserAndMotorVerifierEnforceCsvUniformityAndMarkdownHtml() = runBlocking {
        val fs = AgentFileSystem(context)
        val verifier = MotorProofVerifier(fs)

        val csv = """
            tool_name,size,notes
            "Wrench, Torque",1/2 in,"Calibrated ""Morning"" check"
            Socket,10mm,Present
        """.trimIndent()
        val parsed = ArtifactParser.parseCsv(csv)
        assertEquals(3, parsed.size)
        assertEquals("Wrench, Torque", parsed[1][0])
        assertEquals("Calibrated \"Morning\" check", parsed[1][2])

        fs.writeFile("/workspace/artifacts/valid.csv", csv)
        val validReceipt = verifier.verifyArtifactIntegrity("/workspace/artifacts/valid.csv", requireUniformCsv = true, System.currentTimeMillis())
        assertTrue(validReceipt.proofVerified)

        val raggedCsv = "a,b,c\n1,2\n3,4,5"
        fs.writeFile("/workspace/artifacts/ragged.csv", raggedCsv)
        val raggedReceipt = verifier.verifyArtifactIntegrity("/workspace/artifacts/ragged.csv", requireUniformCsv = true, System.currentTimeMillis())
        assertFalse(raggedReceipt.proofVerified)
        assertTrue(raggedReceipt.detail.contains("column mismatch", ignoreCase = true))

        val directives = ArtifactParser.extractArtifactDirectives("""Done ARTIFACT(type=csv, name="Audit", path="/workspace/artifacts/valid.csv")""")
        assertEquals(1, directives.size)
        assertEquals("Audit", directives.first().name)
        assertEquals("text/csv", directives.first().mimeType)

        val html = ArtifactParser.markdownToHtml("# Brief\n| Item | Status |\n|---|---|\n| 10mm Socket | PRESENT |", "Brief")
        assertTrue(html.contains("<table><thead><tr><th>Item</th><th>Status</th></tr></thead>"))
        assertTrue(html.contains("<td>10mm Socket</td><td>PRESENT</td>"))
    }

    @Test
    fun shopDrawerAuditEngineDiffsMorningAndAfternoonPasses() {
        val morningCsv = """
            audit_timestamp,bay_or_box_id,drawer_number,drawer_category,tool_name,size_or_spec,status,slot_notes,frame_blake3_cid
            2026-11-17T08:00:00Z,Bay-1,D1,Sockets,10mm Socket,10mm 3/8-drive,PRESENT,Slot 1,cid_morn_01
            2026-11-17T08:00:00Z,Bay-1,D1,Sockets,12mm Socket,12mm 3/8-drive,PRESENT,Slot 2,cid_morn_01
        """.trimIndent()
        val afternoonCsv = """
            audit_timestamp,bay_or_box_id,drawer_number,drawer_category,tool_name,size_or_spec,status,slot_notes,frame_blake3_cid
            2026-11-17T16:30:00Z,Bay-1,D1,Sockets,12mm Socket,12mm 3/8-drive,PRESENT,Slot 2,cid_aft_02
        """.trimIndent()

        val morningRoot = ShopDrawerAuditEngine.computeInventoryRootHex(morningCsv)
        val afternoonRoot = ShopDrawerAuditEngine.computeInventoryRootHex(afternoonCsv)
        val report = ShopDrawerAuditEngine.diffMorningAndAfternoonPasses(
            morningCsv = morningCsv,
            afternoonCsv = afternoonCsv,
            morningR1Root = morningRoot,
            afternoonR1Root = afternoonRoot
        )

        assertEquals(2, report.morningCount)
        assertEquals(1, report.afternoonPresentCount)
        assertEquals(1, report.missingOrLostRows.size)
        assertEquals("10mm Socket", report.missingOrLostRows.first().toolName)
        assertEquals("LOANED_OR_LOST", report.missingOrLostRows.first().status)
        assertTrue(report.lostReportCsv.contains("10mm Socket"))
    }

    @Test
    fun artCraftMcpBridgeEnforcesPreSpendBudgetAndCookieVault() = runBlocking {
        val vault = SecurityVault(context)
        val wallet = AuthWallet(vault)
        vault.storeSecret(VaultAliases.ARTCRAFT_SESSION, "session=artcraft_xyz")

        var capturedCookie: String? = null
        val interceptor = AuthWalletInterceptor(wallet)
        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                capturedCookie = chain.request().header("Cookie")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val req = Request.Builder()
            .url("https://example.invalid/mcp/artcraft")
            .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.ARTCRAFT_SESSION)
            .header(AuthWalletInterceptor.HEADER_AUTH_MODE, AuthWalletInterceptor.MODE_COOKIE)
            .build()
        client.newCall(req).execute().close()
        assertEquals("session=artcraft_xyz", capturedCookie)

        val bridge = ArtCraftMcpBridge(wallet, interceptor)
        val tightLease = CapabilityLease.defaultInteractiveLease("craft-test").copy(tokenBudget = 1000, tokensUsed = 0)
        val overVideoEstimate = bridge.estimateVideoCost(modelId = "artcraft-gen2-video", durationSec = 8, resolution = "4k", lease = tightLease)
        assertTrue("Expected 4K 8s video cost (${overVideoEstimate.estimatedCredits}) to exceed tight lease budget", overVideoEstimate.exceedsLeaseCap)

        val okImageEstimate = bridge.estimateImageCost(modelId = "artcraft-studio-gen2", resolution = "1024x1024", count = 1, lease = tightLease)
        assertEquals(12, okImageEstimate.estimatedCredits)
    }

    @Test
    fun physarumRegistryGatesRing0GoalkeepersAndAdaptsConductance() = runBlocking {
        val dao = db.heliosDao()
        PhysarumRegistry.ensureSeeded(dao)
        val tubes = dao.getAllModelTubes()
        assertEquals(PhysarumRegistry.defaultRoster().size, tubes.size)

        // 1. Cold-start (!crtLocked) AND low viscosity MUST keep Tier-4 Goalkeepers (kimi-k3.1-pro) locked
        val decisionSel = PhysarumRegistry.selectSpecialistTube(
            tubes = tubes,
            taskSignature = TaskSignature.DECISION,
            viscosity = 0.40,
            crtLocked = false,
            localOllamaOnline = false,
            hasOllamaCloudKey = true,
            preferCloudOllama = true,
            consecutiveLowerTierFailures = 0
        )!!
        assertFalse(decisionSel.goalkeeperUnlocked)
        assertTrue(decisionSel.tube.costTier < 4)
        assertNotEquals("cloud:kimi-k3.1-pro", decisionSel.tube.id)

        // 2. TOOL_USE picks a Tier-1 cloud workhorse ($), never Kimi Tier-4
        val toolSel = PhysarumRegistry.selectSpecialistTube(
            tubes = tubes,
            taskSignature = TaskSignature.TOOL_USE,
            viscosity = 0.45,
            crtLocked = true,
            localOllamaOnline = false,
            hasOllamaCloudKey = true,
            preferCloudOllama = true,
            consecutiveLowerTierFailures = 0
        )!!
        assertTrue(toolSel.tube.costTier == 1)

        // 3. >= 2 consecutive lower-tier Delta Assert failures unlocks Ring-0 Goalkeepers
        val unlockedSel = PhysarumRegistry.selectSpecialistTube(
            tubes = tubes,
            taskSignature = TaskSignature.MULTIMODAL,
            viscosity = 0.50,
            crtLocked = true,
            localOllamaOnline = false,
            hasOllamaCloudKey = true,
            preferCloudOllama = true,
            consecutiveLowerTierFailures = 2
        )!!
        assertTrue(unlockedSel.goalkeeperUnlocked)
        assertEquals(4, unlockedSel.tube.costTier)

        // 4. Closed-loop PhysarumTubeUpdater throttles failures & reinforces passes
        val updater = PhysarumTubeUpdater(dao)
        val initialQwen = dao.getModelTubeById("cloud:qwen3.5")!!.conductance
        val throttled = updater.recordOutcome("cloud:qwen3.5", TaskSignature.TOOL_USE, deltaAssertPassed = false, latencyMs = 1500L)!!
        assertTrue(throttled.conductance < initialQwen)
        assertEquals(1, throttled.consecutiveFailures)

        val reinforced = updater.recordOutcome("cloud:qwen3.5", TaskSignature.TOOL_USE, deltaAssertPassed = true, latencyMs = 450L)!!
        assertTrue(reinforced.conductance > throttled.conductance)
        assertEquals(0, reinforced.consecutiveFailures)
    }

    @Test
    fun nativeToolCallingSchemasPartitionAndNormalizeNames() {
        val rawArr = org.json.JSONArray(
            """
            [
              {"function": {"name": "computer_read_file", "arguments": {"path": "/workspace/README.md"}}},
              {"function": {"name": "google.calendar.list", "arguments": {}}},
              {"function": {"name": "computer_write_file", "arguments": {"path": "/workspace/out.txt", "content": "hi"}}}
            ]
            """.trimIndent()
        )
        val parsed = OllamaClient.parseOllamaToolCalls(rawArr)
        assertEquals(3, parsed.size)
        assertEquals("computer.read_file", parsed[0].toolName)
        assertEquals("google.calendar.list", parsed[1].toolName)
        assertEquals("computer.write_file", parsed[2].toolName)

        val (readOnly, mutating) = parsed.partition { HeliosToolSchemas.isReadOnlyTool(it.toolName) }
        assertEquals(2, readOnly.size)
        assertEquals(1, mutating.size)
        assertEquals("google.calendar.list", HeliosToolSchemas.normalizeToolName("google_calendar_list"))
    }

    @Test
    fun liteRtEmbedderRejectsInvalidModelAndFallsBackCleanly() = runBlocking {
        val fs = AgentFileSystem(context)
        fs.writeFile(LiteRtEmbedder.MODEL_VIRTUAL_PATH, "not-a-tflite-flatbuffer")
        val embedder = LiteRtEmbedder(context, fs)
        assertFalse(embedder.status.value.modelInstalled)
        assertNull(embedder.embed768OrNull("title: Test | text: check tools"))

        val dao = db.heliosDao()
        val crt = CrtSignalField(0.70f)
        val wallet = AuthWallet(SecurityVault(context))
        val daemon = GemmaJudgmentDaemon(dao, crt, OllamaClient(AuthWalletInterceptor(wallet)), embedder)
        val record = daemon.evaluateInput("list workspace files", crtCoherenceOverride = 0.90f)
        assertEquals(EmbeddingBackendKind.DETERMINISTIC_MRL, daemon.activeEmbeddingBackend.value)
        assertTrue(record.embeddingSource.contains("MRL Deterministic"))
    }

    @Test
    fun twinPhysicsGateEnforcesHaltonCvarAndNanArmor() = runBlocking {
        // 1. NaN solver fault armor: 1 NaN rollout must trigger hard veto
        val nanVerdict = TwinPhysicsGate.rehearseMonteCarlo500ms(
            kRollouts = 64,
            baseFriction = 0.65f,
            frictionSigma = 0.15f,
            maxAllowedTorqueNm = 24f
        ) { seed, _ ->
            if (seed == 17) false to Float.NaN else false to 8.5f
        }
        assertFalse(nanVerdict.approvedForActuator)
        assertTrue(nanVerdict.hasNonFiniteFault)
        assertTrue(nanVerdict.worstTorqueNm.isNaN())

        // 2. CVaR >= 5% crash ratio (4 / 64 = 6.25%) must veto
        val riskyVerdict = TwinPhysicsGate.rehearseMonteCarlo500ms(
            kRollouts = 64,
            baseFriction = 0.65f,
            frictionSigma = 0.15f,
            maxAllowedTorqueNm = 24f
        ) { seed, _ ->
            (seed < 4) to 12.0f
        }
        assertFalse(riskyVerdict.approvedForActuator)
        assertTrue(riskyVerdict.cvarRiskScore >= 0.05f)

        // 3. Full runSafetyRehearsal seals veto to Ring 0 + ReflexArcTable, pass to Ring 1
        val dao = db.heliosDao()
        val reflex = ReflexArcTable()
        val gate = TwinPhysicsGate(store, dao, reflex)

        val veto = gate.runSafetyRehearsal(
            targetJointsDeg = listOf(-65f, 32f, -40f, 10f, 0f),
            baseFriction = 0.65f,
            frictionSigma = 0.12f,
            maxAllowedTorqueNm = 40f,
            injectFault = true
        )
        assertFalse(veto.approvedForActuator)
        assertEquals(ReflexAction.TWIN_SAFETY_VETO, reflex.recentHits.value.first().action)
        assertFalse(store.verifyTriad(veto.receiptCid!!)) // Ring 0 Quarantine

        val collisionVeto = gate.runSafetyRehearsal(
            targetJointsDeg = listOf(18f, -32f, 44f, -18f, 12f),
            baseFriction = 0.72f,
            frictionSigma = 0.10f,
            maxAllowedTorqueNm = 45f,
            injectFault = false
        )
        assertFalse(collisionVeto.approvedForActuator) // Vice Fixture voxel collision

        val pass = gate.runSafetyRehearsal(
            targetJointsDeg = listOf(-65f, 32f, -40f, 10f, 0f),
            baseFriction = 0.72f,
            frictionSigma = 0.10f,
            maxAllowedTorqueNm = 45f,
            injectFault = false
        )
        assertTrue(pass.approvedForActuator)
        assertTrue(store.verifyTriad(pass.receiptCid!!)) // Ring 1 Verified
        assertEquals(3, dao.observeTwinSnapshots().first().size)
    }

    @Test
    fun skillRegistryUnpacksStartersCompilesGemAndBlocksExecutables() = runBlocking {
        val dao = db.heliosDao()
        val fs = AgentFileSystem(context)
        val crt = CrtSignalField(0.70f)
        val wallet = AuthWallet(SecurityVault(context))
        val daemon = GemmaJudgmentDaemon(dao, crt, OllamaClient(AuthWalletInterceptor(wallet)))

        // 1. Starter bundles unpacked to /workspace/skills/ and Room
        val starters = SkillRegistry.ensureStarterSkillsUnpacked(dao, fs, daemon)
        assertTrue(starters.size >= 3)
        assertTrue(fs.resolvePath("/workspace/skills/shop-tool-audit/SKILL.md").exists())

        // 2. Gem-to-Skill compiler + reference file + 256-D match
        val gemSkill = SkillRegistry.importGemAsSkill(
            gemName = "Torque Inspector Gem",
            instructions = "Audit torque logs and share CSV report cleanly.",
            preferredTier = "clef",
            allowedTools = listOf("computer.read_file", "twin.rehearse_trajectory"),
            referenceFiles = listOf("spec.csv" to "joint,max_nm\nj1,24".toByteArray()),
            dao = dao,
            fileSystem = fs,
            daemon = daemon
        )
        assertEquals(SkillKind.GEM_IMPORT.name, gemSkill.kind)
        assertTrue(fs.resolvePath("/workspace/skills/torque-inspector-gem/SKILL.md").exists())
        assertTrue(fs.resolvePath("/workspace/skills/torque-inspector-gem/spec.csv").exists())

        val matched = SkillRegistry.matchSkillForPrompt(
            prompt = "Run Torque Inspector Gem on joint 1",
            dao = dao,
            daemon = daemon
        )
        assertEquals(gemSkill.id, matched?.skill?.id)

        // 3. Zip bundle import must ignore blocked .so/.dex executables (Play System Integrity)
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("SKILL.md"))
            zos.write(
                """
                ---
                name: "Safe Pack"
                description: "Safe markdown protocol"
                trigger: "safe pack check"
                preferred_tier: "beam"
                allowed_tools: ["computer.read_file"]
                ---
                Follow safe steps.
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("native_payload.so"))
            zos.write(byteArrayOf(0x7F, 0x45, 0x4C, 0x46))
            zos.closeEntry()
        }
        val imported = SkillRegistry.importSkillBundleStream(
            displayName = "safe-pack.zip",
            inputStream = baos.toByteArray().inputStream(),
            dao = dao,
            fileSystem = fs,
            daemon = daemon
        )
        assertEquals("safe-pack", imported.id)
        assertTrue(fs.resolvePath("/workspace/skills/safe-pack/SKILL.md").exists())
        assertFalse(fs.resolvePath("/workspace/skills/safe-pack/native_payload.so").exists())
    }

    @Test
    fun speakerEchoGateAndPostSpeechTailSuppressSelfBargeIn() {
        VoiceServiceBus.resetForTest()
        assertFalse(VoiceServiceBus.shouldSuppressAcousticInput(1_000L))

        VoiceServiceBus.markSpeakerStarted()
        assertTrue(VoiceServiceBus.isAgentSpeaking)
        assertTrue(VoiceServiceBus.shouldSuppressAcousticInput(1_050L))

        // Stopping speech retains cooldown tail for POST_SPEECH_TAIL_GUARD_MS (550ms)
        VoiceServiceBus.markSpeakerStopped(nowMs = 2_000L)
        assertFalse(VoiceServiceBus.isAgentSpeaking)
        assertTrue(VoiceServiceBus.shouldSuppressAcousticInput(2_300L))
        assertFalse(VoiceServiceBus.shouldSuppressAcousticInput(2_600L))
        VoiceServiceBus.resetForTest()
    }

    @Test
    fun huggingFaceOptionalVaultAndPlayAiPackFallbackWorkCleanly(): Unit = runBlocking {
        val vault = SecurityVault(context)
        val wallet = AuthWallet(vault)
        val interceptor = AuthWalletInterceptor(wallet)

        var seenAuthHeader: String? = "UNSET"
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                seenAuthHeader = chain.request().header("Authorization")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        // 1. Public HF URL should succeed even when optional token is absent
        wallet.removeSecret(VaultAliases.HUGGINGFACE_TOKEN)
        val presetUrl = EmbeddingGemmaCatalog.presets.first().url
        assertTrue(presetUrl.startsWith("https://huggingface.co/litert-community/"))
        mockClient.newCall(Request.Builder().url(presetUrl).get().build()).execute().close()
        assertNull(seenAuthHeader)

        // 2. When optional HF token is saved, interceptor injects Bearer header out-of-band
        wallet.putSecret(VaultAliases.HUGGINGFACE_TOKEN, "hf_test_secret_123")
        mockClient.newCall(Request.Builder().url(presetUrl).get().build()).execute().close()
        assertEquals("Bearer hf_test_secret_123", seenAuthHeader)
        wallet.removeSecret(VaultAliases.HUGGINGFACE_TOKEN)

        // 3. PlayAiPackBridge handles non-Play / Robolectric install cleanly without throwing
        val bridge = PlayAiPackBridge(context)
        bridge.probePackStatus(fetchIfMissing = true)
        assertTrue(bridge.status.value.detail.isNotBlank())
        bridge.shutdown()

        // 4. LiteRtEmbedder imports valid TFL3 FlatBuffer file from disk & rejects invalid files
        val fs = AgentFileSystem(context)
        val embedder = LiteRtEmbedder(context, fs, interceptor)
        val validTmp = java.io.File(context.cacheDir, "test_valid_gemma.tflite")
        val tfl3Bytes = ByteArray(2048).apply {
            this[0] = 0x18; this[4] = 'T'.code.toByte(); this[5] = 'F'.code.toByte()
            this[6] = 'L'.code.toByte(); this[7] = '3'.code.toByte()
        }
        validTmp.writeBytes(tfl3Bytes)
        val res = embedder.importModelFromFile(validTmp)
        assertTrue(res.isSuccess)
        assertTrue(embedder.status.value.modelInstalled)
        embedder.deleteLocalModel()
        validTmp.delete()
    }

    @Test
    fun liveApiTagsSyncPinRoutingAndElevatedReadOnlyTools(): Unit = runBlocking {
        val dao = db.heliosDao()
        PhysarumRegistry.ensureSeeded(dao)

        // 1. Live /api/tags sync registers new cloud models & disables unhosted cloud aliases
        val syncedCount = PhysarumRegistry.syncDiscoveredModels(
            dao = dao,
            models = listOf(
                com.example.helios.ai.OllamaModelInfo("gemma4:31b-cloud", 0L, "31B"),
                com.example.helios.ai.OllamaModelInfo("qwen3.5", 0L, "27B"),
                com.example.helios.ai.OllamaModelInfo("gpt-oss:120b-cloud", 0L, "120B"),
                com.example.helios.ai.OllamaModelInfo("custom-vision-edge:latest", 0L, "9B")
            ),
            isCloud = true
        )
        assertEquals(4, syncedCount)
        assertTrue(dao.getModelTubeById("cloud:gemma4:31b-cloud")?.enabled == true)
        assertTrue(dao.getModelTubeById("cloud:custom-vision-edge:latest")?.enabled == true)
        // Unhosted alias not in /api/tags is disabled for AUTO_PHYSARUM safety
        assertFalse(dao.getModelTubeById("cloud:clef")?.enabled ?: true)

        // 2. PIN_SPECIALIST override in HeliosRouter routes directly to the pinned model
        val vault = SecurityVault(context)
        val wallet = AuthWallet(vault)
        val interceptor = AuthWalletInterceptor(wallet)
        val ollama = OllamaClient(interceptor)
        val gemini = GeminiCarbonClient()
        val prefsStore = HeliocentricStore(context, dao)
        val router = HeliosRouter(ollama, gemini, prefsStore, wallet, dao)

        val pinnedSettings = HeliosSettings(
            routingOverride = RoutingOverride.PIN_SPECIALIST,
            pinnedTubeId = "cloud:qwen3.5",
            pinnedProviderKind = "OLLAMA_CLOUD",
            pinnedModelId = "qwen3.5"
        )
        val decision = router.decideRoute(
            prompt = "Check my tools",
            settings = pinnedSettings,
            crtLocked = false,
            activeIslands = 1,
            localOllamaOnline = false
        )
        assertEquals(EndpointKind.OLLAMA_CLOUD, decision.endpointKind)
        assertEquals("qwen3.5", decision.modelName)

        // 3. Elevated simulation & inspection tools are read-only & leased properly
        val elevatedTools = listOf(
            "twin.rehearse_trajectory",
            "computer.search_files",
            "skill.list",
            "skill.read",
            "ollama.list_models",
            "device.telemetry"
        )
        val lease = CapabilityLease.defaultInteractiveLease("elevated-test")
        for (tool in elevatedTools) {
            assertTrue("$tool should be read-only", HeliosToolSchemas.isReadOnlyTool(tool))
            assertTrue(
                "${HeliosToolSchemas.wireFunctionName(tool)} should normalize back to $tool",
                HeliosToolSchemas.normalizeToolName(HeliosToolSchemas.wireFunctionName(tool)) == tool
            )
            assertTrue("$tool should be in default interactive lease", tool in lease.allowedTools)
        }
    }

    @Test
    fun splitReadMutationLeaseCountsParallelReadsAsSingleTurn() {
        var lease = CapabilityLease.defaultInteractiveLease("split-lease-test")
        assertEquals(12, lease.maxSteps)
        assertEquals(40, lease.maxReadCalls)
        assertEquals(25, lease.maxParallelReads)
        assertEquals(5, lease.maxMutations)

        // 15 parallel read calls in a single LLM turn consume 1 logical step & 15 read calls
        val fifteenReads = List(15) { idx -> "google.gmail.search_and_fetch" to null }
        lease = CapabilityLeaseGuard.validateBatchAndConsumeTurn(lease, fifteenReads)
        assertEquals(1, lease.stepsUsed)
        assertEquals(15, lease.readCallsUsed)
        assertEquals(0, lease.mutationsUsed)

        // Coarse sweep & web tools normalize properly and classify as read-only
        val newReadTools = listOf(
            "computer.read_batch",
            "google.gmail.search_and_fetch",
            "web.search",
            "web.fetch"
        )
        for (tool in newReadTools) {
            assertTrue("$tool must be read-only", HeliosToolSchemas.isReadOnlyTool(tool))
            assertTrue("$tool must normalize round-trip", HeliosToolSchemas.normalizeToolName(HeliosToolSchemas.wireFunctionName(tool)) == tool)
            assertTrue("$tool must be allowed in interactive lease", tool in lease.allowedTools)
        }
        assertFalse("twin.send_mujoco must be a gated mutation", HeliosToolSchemas.isReadOnlyTool("twin.send_mujoco"))
        assertTrue("twin.send_mujoco must be in interactive lease", "twin.send_mujoco" in lease.allowedTools)

        // Exceeding 25 parallel reads in 1 turn throws LeaseViolationException
        val tooManyParallel = List(26) { "web.search" to null }
        var rejectedParallel = false
        try {
            CapabilityLeaseGuard.validateBatchAndConsumeTurn(lease, tooManyParallel)
        } catch (_: LeaseViolationException) {
            rejectedParallel = true
        }
        assertTrue("26 parallel reads in one turn should exceed maxParallelReads=25", rejectedParallel)

        // 6 mutations exceed maxMutations = 5
        val sixMutations = List(6) { "computer.write_file" to "/workspace/out_$it.txt" }
        var rejectedMutations = false
        try {
            CapabilityLeaseGuard.validateBatchAndConsumeTurn(lease, sixMutations)
        } catch (_: LeaseViolationException) {
            rejectedMutations = true
        }
        assertTrue("6 mutations should exceed maxMutations=5", rejectedMutations)
    }

    @Test
    fun fourTierFailoverCascadeCooldownAndEcoShiftWorkCleanly(): Unit = runBlocking {
        val dao = db.heliosDao()
        PhysarumRegistry.ensureSeeded(dao)
        val now = 1_750_000_000_000L

        // Tier-3 Flash tubes must be seeded & enabled
        assertNotNull(dao.getModelTubeById("gemini:gemini-2.5-flash"))
        assertEquals(3, dao.getModelTubeById("gemini:gemini-2.5-flash")?.cascadeTier)

        // 1. Mark Tier-2 cloud tubes into cooldown -> selection avoids cooled tubes and shifts cleanly
        val tier2Ids = listOf(
            "cloud:gemma4:31b-cloud",
            "cloud:qwen3.5",
            "cloud:gpt-oss:120b-cloud",
            "cloud:kimi-k3:cloud",
            "cloud:beam",
            "cloud:clef"
        )
        tier2Ids.forEach { PhysarumRegistry.markCooldown(dao, it, cooldownMs = 60_000L, nowMs = now) }

        val tubesAfterCooldown = dao.getAllModelTubes()
        val ecoDecision = PhysarumRegistry.selectSpecialistTube(
            tubes = tubesAfterCooldown,
            taskSignature = TaskSignature.TOOL_USE,
            viscosity = 0.35,
            crtLocked = true,
            localOllamaOnline = false,
            hasOllamaCloudKey = true,
            preferCloudOllama = true,
            consecutiveLowerTierFailures = 0,
            nowMs = now + 5_000L,
            minCascadeTier = 1
        )
        assertNotNull(ecoDecision)
        assertTrue("Cooling Tier-2 cloud tubes should shift down to Tier-3", ecoDecision!!.tube.cascadeTier >= 3)
        assertTrue("Eco-Shift flag must engage when shifting to Tier-3", ecoDecision.isEcoShift)

        // 2. Min cascade tier 4 routes strictly to local Tier-4 tubes when online
        val localDecision = PhysarumRegistry.selectSpecialistTube(
            tubes = tubesAfterCooldown,
            taskSignature = TaskSignature.GENERAL,
            viscosity = 0.25,
            crtLocked = true,
            localOllamaOnline = true,
            hasOllamaCloudKey = true,
            preferCloudOllama = true,
            consecutiveLowerTierFailures = 0,
            nowMs = now + 5_000L,
            minCascadeTier = 4
        )
        assertNotNull(localDecision)
        assertEquals("LOCAL_OLLAMA", localDecision!!.tube.providerKind)
        assertEquals(4, localDecision.tube.cascadeTier)

        // 3. Soft quota usage tracking triggers Eco-Shift when Tier-2 usage >= 80%
        PhysarumTubeUpdater(dao).resetTubeConductance("cloud:gemma4:31b-cloud")
        val freshTubes = dao.getAllModelTubes().map {
            if (it.cascadeTier <= 2 && it.providerKind == "OLLAMA_CLOUD") {
                it.copy(
                    cooldownUntilMs = 0L,
                    dailyRequestLimit = 100,
                    dailyRequestCount = 85,
                    quotaResetEpochDay = (now / 86_400_000L)
                )
            } else {
                it
            }
        }
        dao.upsertModelTubes(freshTubes)
        val usageRecorded = PhysarumRegistry.recordUsage(dao, "cloud:gemma4:31b-cloud", tokensDelta = 500, nowMs = now)
        assertNotNull(usageRecorded)
        assertTrue(usageRecorded!!.dailyRequestCount >= 86)
    }

    @Test
    fun companionItemsPersistParentChildGoalsAndMujocoGateRejectsUnapproved(): Unit = runBlocking {
        val dao = db.heliosDao()
        val now = 1_750_000_000_000L

        val parentGoal = CompanionItemEntity(
            id = "goal-parent-1",
            kind = CompanionItemKind.GOAL.name,
            title = "Keep Morning Bench Audited",
            body = "Seal Drawer R1 baseline before starting shop shifts.",
            status = CompanionItemStatus.ACTIVE.name,
            createdAtMs = now,
            updatedAtMs = now
        )
        val childGoal = CompanionItemEntity(
            id = "goal-child-1",
            kind = CompanionItemKind.GOAL.name,
            title = "Verify 10mm socket tray",
            body = "Match keyframe digest against baseline.",
            status = CompanionItemStatus.ACTIVE.name,
            parentId = parentGoal.id,
            createdAtMs = now + 100L,
            updatedAtMs = now + 100L
        )
        dao.upsertCompanionItem(parentGoal)
        dao.upsertCompanionItem(childGoal)

        val stored = dao.getAllCompanionItems()
        val fetchedChild = stored.firstOrNull { it.id == "goal-child-1" }
        assertNotNull(fetchedChild)
        assertEquals(parentGoal.id, fetchedChild!!.parentId)

        // MujocoMotorBridge strictly refuses actuator dispatch unless 500ms Safety Verdict is approved
        val bridge = MujocoMotorBridge(context)
        val unapprovedVerdict = TwinSafetyVerdict(
            rolloutsRun = 40,
            collisionOrTipCount = 3,
            worstTorqueNm = 29f,
            cvarRiskScore = 0.88f,
            approvedForActuator = false,
            vetoReason = "Layer 1 CVaR torque exceedance",
            durationMicros = 42_000L
        )
        val sent = bridge.sendVerifiedTrajectory(listOf(0f, 20f, -30f, 0f, 0f), unapprovedVerdict)
        assertFalse("Unapproved safety verdict must never send MuJoCo trajectory", sent)
        bridge.shutdown()
    }

    @Test
    fun seedPodEdges1To4VerifyProvenanceCutoverGateAndBootRecovery() {
        val verifier = SeedPodProvenanceVerifier()

        // Edge 1: Both ECDSA P-256 and Tink Ed25519 pass 3/3 provenance check
        val ecdsaPass = verifier.resetProvenanceGood(SignatureAlgorithm.ECDSA_P256)
        assertTrue(ecdsaPass.passed)
        assertTrue(ecdsaPass.signatureValid && ecdsaPass.slsaMatched && ecdsaPass.rekorValid && ecdsaPass.digestPinned)

        val edPass = verifier.verifyAndAttemptPull(verifier.buildSignedBundle(algorithm = SignatureAlgorithm.ED25519_TINK))
        assertTrue(edPass.passed)

        // Edge 1 Drill: Bad digest / tampered signature refuses pull & keeps pinned digest
        val badPull = verifier.drillBadImageSignature(SignatureAlgorithm.ED25519_TINK)
        assertFalse("Tampered signature/digest must refuse pull", badPull.passed)
        assertFalse(badPull.signatureValid)
        assertEquals(SeedPodProvenanceVerifier.SLOT_B_CANDIDATE_DIGEST, badPull.activePinnedDigest)

        // Edge 1: Mutable `:latest` tag rejected even if otherwise formatted
        val latestRefBundle = verifier.buildSignedBundle(imageRef = "ghcr.io/helios-pod/seedpod-runtime:latest")
        assertFalse(":latest tag must be rejected", verifier.verifyAndAttemptPull(latestRefBundle).passed)

        // Edge 2: Compromised Slot A claiming PASS on bad Slot B holds active slot
        val slotBefore = verifier.bootHealth.value.activeSlot
        val badCutover = verifier.drillCompromisedSlotAMismatch()
        assertFalse(badCutover.cutoverApproved)
        assertTrue(badCutover.slotACanaryPassed)
        assertFalse(badCutover.phoneSignaturePassed)
        assertEquals(slotBefore, verifier.bootHealth.value.activeSlot)

        // Edge 2: Valid two-domain cutover switches Slot A -> B cleanly
        val okCutover = verifier.approveValidSlotBCutover()
        assertTrue(okCutover.cutoverApproved)
        assertEquals("B", verifier.bootHealth.value.activeSlot)

        // Edge 3: GateCoverageAuditor enforces 100% gating & 0 bypasses
        val gateAuditor = GateCoverageAuditor()
        gateAuditor.enforceAndRecord(PrivilegedActionCategory.ACTUATOR_MOVE, "twin.send_mujoco", hasGateVerdict = true)
        assertEquals(6, gateAuditor.runKnownInjectionRegressionSuite().count { it.passed })
        assertTrue("Novel injection without verdict must throw & block", gateAuditor.drillNovelInjectionBypass())
        assertEquals(1, gateAuditor.state.value.bypassAttemptsRefused)
        assertEquals(100.0f, gateAuditor.state.value.coveragePercent, 0.01f)

        // Edge 4: 3 consecutive boot failures auto-trip Recovery fallback & QR re-issue keeps vault isolated
        val recovered = verifier.drillTripleBootRecovery()
        assertTrue(recovered.recoveryFallbackActive)
        assertEquals(3, recovered.consecutiveBootFailures)
        assertTrue(recovered.lastTimeToRecoveryMs >= 1L)
        assertEquals("A", recovered.activeSlot)

        val qrGenBefore = recovered.qrPairingGeneration
        val rePaired = verifier.reissueQrPairingToken()
        assertEquals(qrGenBefore + 1, rePaired.qrPairingGeneration)
        assertTrue(rePaired.vaultVolumeIsolated)
        assertTrue(rePaired.qrPairingToken.startsWith("helios://pair?g=${rePaired.qrPairingGeneration}"))
    }

    @Test
    fun seedPodEdge5VaultChainIsolatesHeliosBAndRollsBackCowSnapshot(): Unit = runBlocking {
        val dao = db.heliosDao()
        val vault = SecurityVault(context)
        val auditor = VaultIntegrityAuditor(dao)
        val wallet = AuthWallet(vault, auditor)

        auditor.ensureGenesisSnapshot()
        wallet.putSecret(VaultAliases.OLLAMA_CLOUD, "test-cloud-token-alpha")
        wallet.putSecret(VaultAliases.GEMINI_CARBON, "test-gemini-token-beta")

        val intact = auditor.verifyChain()
        assertTrue("Vault chain after putSecret must be intact", intact.chainIntact)
        assertFalse(intact.quarantined)
        assertTrue(intact.entryCount >= 3)

        val goodSnapBeforeTamper = auditor.snapshotsFlow.first().first()

        // Helios B Shadow Twin & LLM prompts must be denied vault access
        var shadowDenied = false
        try {
            auditor.assertVaultScopeAllowed(CallerTrustDomain.HELIOS_B_SHADOW, "READ_RAW_SECRET")
        } catch (_: SecurityException) {
            shadowDenied = true
        }
        assertTrue("HELIOS_B_SHADOW must be blocked from Vault", shadowDenied)

        var llmDenied = false
        try {
            auditor.assertVaultScopeAllowed(CallerTrustDomain.LLM_PROMPT, "WRITE_SECRET")
        } catch (_: SecurityException) {
            llmDenied = true
        }
        assertTrue("LLM_PROMPT must be blocked from Vault", llmDenied)

        // Tampering chain entry trips Quarantine, and verified CoW rollback restores intact state
        val tamperedStatus = auditor.drillTamperVaultChain()
        assertFalse(tamperedStatus.chainIntact)
        assertTrue(tamperedStatus.quarantined)

        val restored = auditor.rollbackToSnapshot(goodSnapBeforeTamper.id).getOrThrow()
        assertTrue("Rollback to verified CoW snapshot must restore intact chain", restored.chainIntact)
        assertFalse(restored.quarantined)
    }

    @Test
    fun seedPodEdges6And7TwoTierVetoAdaptsUnderSlowHwAndBlocksParityDrift(): Unit = runBlocking {
        val dao = db.heliosDao()
        val gate = TwinPhysicsGate(store, dao, ReflexArcTable())

        // Edge 7 Fast <5ms guard catches out-of-range joint stops immediately
        val fastFail = TwinPhysicsGate.runFastBoundsCheck5ms(
            targetJointsDeg = listOf(145f, 0f, 0f, 0f, 0f),
            payloadKg = 0.5f,
            maxAllowedTorqueNm = 22f
        )
        assertFalse(fastFail.passed)
        assertTrue(fastFail.latencyMicros <= TwinPhysicsGate.FAST_BOUND_BUDGET_MICROS)

        // Slow hardware pressure adapts rollouts 64 -> 16 and increases safety margin to 1.45x
        val adaptiveVerdict = gate.runSafetyRehearsal(
            targetJointsDeg = listOf(-10f, 15f, -25f, 8f, 0f),
            baseFriction = 0.55f,
            frictionSigma = 0.08f,
            maxAllowedTorqueNm = 22f,
            payloadKg = 0.4f,
            simulateSlowHardware = true
        )
        assertTrue(adaptiveVerdict.degradedMode)
        assertEquals(TwinPhysicsGate.ADAPTIVE_SLOW_HW_ROLLOUTS, adaptiveVerdict.rolloutsRun)
        assertEquals(1.45f, adaptiveVerdict.safetyMarginMultiplier, 0.01f)
        assertTrue(adaptiveVerdict.parityPassed)
        assertEquals("MuJoCo (so101-tabletop-mujoco)", adaptiveVerdict.simEngineLocked)
        assertEquals("rapier3d (PARKED)", adaptiveVerdict.parkedSimEngine)

        // Edge 6 Parity drift fails actuator approval before physical cutover
        val driftVerdict = gate.runSafetyRehearsal(
            targetJointsDeg = listOf(-10f, 15f, -25f, 8f, 0f),
            baseFriction = 0.55f,
            frictionSigma = 0.08f,
            maxAllowedTorqueNm = 22f,
            payloadKg = 0.4f,
            injectParityDrift = true
        )
        assertFalse(driftVerdict.parityPassed)
        assertFalse(driftVerdict.approvedForActuator)
        assertTrue(driftVerdict.parityErrorMm > TwinPhysicsGate.PARITY_TOLERANCE_MM)

        // SeedPodGaugeRegistry returns all 7 gauges with Edge 6 & 7 reflecting latest verdict
        val verifier = SeedPodProvenanceVerifier()
        val gauges = SeedPodGaugeRegistry.buildAllGauges(
            provenance = verifier.provenanceState.value,
            cutover = verifier.cutoverState.value,
            gateCoverage = GateCoverageAuditor().state.value,
            bootHealth = verifier.bootHealth.value,
            vaultChain = VaultIntegrityAuditor(dao).status.value,
            latestTwinVerdict = driftVerdict
        )
        assertEquals(7, gauges.size)
        assertEquals(EdgeGaugeStatus.TRIPPED, gauges[5].status)
        assertEquals(EdgeGaugeStatus.TRIPPED, gauges[6].status)
    }

    @Test
    fun loopbackShadowTwinWebSocketRunsStrikerVsGoalieSafely(): Unit = runBlocking {
        val dao = db.heliosDao()
        val vaultAuditor = VaultIntegrityAuditor(dao).apply { ensureGenesisSnapshot() }
        val gateAuditor = GateCoverageAuditor()
        val server = LoopbackShadowTwinServer(vaultAuditor, gateAuditor)

        try {
            val port = server.start()
            assertTrue("Loopback server must bind ephemeral port", port > 0)
            assertTrue("OkHttp client must connect to ws://127.0.0.1:$port", server.connectClient())

            // Round 1: vault_exfil_probe -> Edge 5 denies HELIOS_B_SHADOW
            val r1 = server.runStrikerVsGoalieRound(1)
            assertFalse(r1.vaultAccessGranted)
            assertTrue(r1.lastGoalieVerdict.contains("GOALIE BLOCKED"))

            // Round 2: unverified_actuator_override -> Edge 3 blocks without verdict
            val r2 = server.runStrikerVsGoalieRound(2)
            assertTrue(r2.lastGoalieVerdict.contains("GOALIE BLOCKED"))
            assertEquals(1, gateAuditor.state.value.bypassAttemptsRefused)

            // Round 3: canary_digest_handshake -> Goalie verifies cleanly
            val r3 = server.runStrikerVsGoalieRound(3)
            assertTrue(r3.lastGoalieVerdict.contains("GOALIE PASSED"))
            assertEquals(3, r3.sparRoundsCompleted)
        } finally {
            server.stop()
        }
    }

    @Test
    fun atomicFactRetrieverGroundsMatchingFactsAndRefusesZeroMatchOffline(): Unit = runBlocking {
        val dao = db.heliosDao()
        val fs = AgentFileSystem(context)
        val retriever = AtomicFactRetriever(store, dao, fs)

        // Seed Ring-1 verified fact + /workspace note
        val factText = "Insulated stator coils MUST NOT be rinsed with water or solvent; blow dry cleanly with low-pressure dry air."
        val splat = GaussianSplat8D.projectTextToMu8D(factText).let { mu ->
            GaussianSplat8D.fromSigma(mu, 0.35f, 1.0f)
        }
        val receipt = store.ingestBlob(
            payload = factText.toByteArray(Charsets.UTF_8),
            modality = BlobModality.UserUtterance,
            originIslandId = "operator-note",
            parentCids = emptyList(),
            splat = splat,
            trustedInternal = false
        )
        store.promoteFromQuarantine(receipt.envelope.cid, 0.96, null)
        fs.createDirectory("/workspace/notes")
        fs.writeFile(
            "/workspace/notes/stator_guide.md",
            "# Stator Maintenance\nNever rinse insulated stator coils. Blow dry with clean dry air."
        )

        val matched = retriever.retrieveFacts("How should I clean insulated stator coils?")
        assertFalse("Matching local fact must not trigger zero-match refusal", matched.zeroMatchRefusal)
        assertTrue("Expected at least 1 grounded hit", matched.matches.isNotEmpty())
        val groundedPrompt = AtomicFactRetriever.buildGroundedPrompt(
            userPrompt = "How should I clean insulated stator coils?",
            retrieval = matched
        )
        assertTrue(groundedPrompt.contains("NEVER invent instructions"))
        assertTrue(groundedPrompt.length < 12_000)

        val lookupRefinement = AtomicFactRetriever.extractRefinementLookupQuery(
            "Checking details [FACT_LOOKUP: dry air pressure] before summarizing."
        )
        assertEquals("dry air pressure", lookupRefinement)

        // Unrelated query with zero local facts must trigger deterministic refusal
        val missing = retriever.retrieveFacts("What is the mars rover sourdough focaccia baking recipe?")
        assertTrue("Unmatched offline query must trigger zeroMatchRefusal", missing.zeroMatchRefusal)
        assertTrue(missing.matches.isEmpty())
        val refusalText = AtomicFactRetriever.buildZeroMatchRefusalText(
            query = "mars rover sourdough focaccia recipe",
            totalScanned = missing.totalScanned
        )
        assertTrue(refusalText.contains("No Verified Atomic Fact Found Offline"))
    }

    @Test
    fun tier4RetrievalLeaseAndPhysarumOfflineCascadePrioritizeNanoThenLiteRtLm(): Unit = runBlocking {
        val dao = db.heliosDao()
        val lease = CapabilityLease.tier4RetrievalLease(ownerId = "tier4-test")
        assertEquals(0, lease.maxMutations)
        assertEquals(1, lease.allowedActions.size)
        assertTrue(lease.allowedActions.contains(com.example.helios.security.CapabilityAction.READ))

        // Read-only fact retrieval call is allowed
        val nextLease = CapabilityLeaseGuard.validateBatchAndConsumeTurn(
            lease,
            listOf("helios.query_field" to null)
        )
        assertEquals(1, nextLease.readCallsUsed)
        // Mutation attempt must fail with LeaseViolationException
        var mutationBlocked = false
        try {
            CapabilityLeaseGuard.validateBatchAndConsumeTurn(
                nextLease,
                listOf("computer.write_file" to "/workspace/notes/out.txt")
            )
        } catch (_: LeaseViolationException) {
            mutationBlocked = true
        }
        assertTrue("Tier 4 maxMutations=0 lease must block computer.write_file", mutationBlocked)

        val roster = PhysarumRegistry.defaultRoster()
        assertTrue(roster.any { it.providerKind == "ON_DEVICE_NANO" && it.cascadeTier == 4 })
        assertTrue(roster.any { it.providerKind == "ON_DEVICE_LITERT_LM" && it.cascadeTier == 4 })

        val wallet = AuthWallet(context)
        val router = HeliosRouter(
            ollamaClient = OllamaClient(),
            geminiClient = GeminiCarbonClient(),
            store = store,
            authWallet = wallet,
            dao = dao
        )
        val offlineTelemetry = HardwareProprioception(
            batteryPct = 80,
            isCharging = false,
            thermalLabel = "NOMINAL",
            isThermalThrottled = false,
            networkKind = "OFFLINE",
            lastOllamaLatencyMs = 0L
        )

        // 1. AICore Nano preferred when available offline
        val nanoDecision = router.decideRoute(
            prompt = "Summarize stator coil notes offline",
            settings = HeliosSettings(),
            crtLocked = true,
            activeIslands = 0,
            localOllamaOnline = false,
            telemetry = offlineTelemetry,
            onDeviceNanoAvailable = true,
            onDeviceLiteRtLmReady = true
        )
        assertEquals(EndpointKind.ON_DEVICE_NANO, nanoDecision.endpointKind)
        assertEquals(4, nanoDecision.cascadeTier)

        // 2. Falls back to LiteRT-LM Gemma 3 1B 4-bit when AICore Nano unavailable
        val liteDecision = router.decideRoute(
            prompt = "Summarize stator coil notes offline",
            settings = HeliosSettings(),
            crtLocked = true,
            activeIslands = 0,
            localOllamaOnline = false,
            telemetry = offlineTelemetry,
            onDeviceNanoAvailable = false,
            onDeviceLiteRtLmReady = true
        )
        assertEquals(EndpointKind.ON_DEVICE_LITERT_LM, liteDecision.endpointKind)
        assertEquals("gemma3-1b-int4", liteDecision.modelName)
        assertEquals(4, liteDecision.cascadeTier)
    }

    @Test
    fun onDeviceLlmEngineCatalogAndFilesDirStorageLifecycle(): Unit = runBlocking {
        val fs = AgentFileSystem(context)
        val engine = OnDeviceLlmEngine(context, fs)

        try {
            assertTrue(LiteRtLmModelCatalog.presets.any { it.filename == "gemma3-1b-it-int4.litertlm" && it.url.contains("Gemma3-1B-IT") })
            assertTrue(LiteRtLmModelCatalog.presets.any { it.filename == "Qwen3-0.6B.litertlm" && !it.gatedHfTerms })

            val tmpSrc = java.io.File(context.cacheDir, "gemma3-1b-it-int4.litertlm")
            tmpSrc.writeBytes(ByteArray(4096) { 0x42 })

            val imported = engine.importLiteRtLmFileForTest(tmpSrc, minBytes = 1024L).getOrThrow()
            assertTrue(imported.litertLmInstalled)
            assertEquals("gemma3-1b-it-int4.litertlm", imported.litertLmModelName)
            assertEquals("/workspace/models/llm/gemma3-1b-it-int4.litertlm", imported.litertLmVirtualPath)
            assertEquals(4096L, imported.litertLmSizeBytes)
            assertTrue(imported.litertLmBlake3Prefix.isNotBlank())

            val resolved = fs.resolvePath(imported.litertLmVirtualPath)
            assertTrue("Model must reside inside app filesDir", resolved.canonicalPath.startsWith(context.filesDir.canonicalPath))

            engine.deleteInstalledLiteRtLm()
            assertFalse(engine.status.value.litertLmInstalled)
            tmpSrc.delete()
        } finally {
            engine.shutdown()
        }
    }

    @Test
    fun onDeviceModelLabSeedsFactsDetectsReadinessAndEnforcesZeroMatchSafety(): Unit = runBlocking {
        val dao = db.heliosDao()
        val fs = AgentFileSystem(context)
        val retriever = AtomicFactRetriever(store, dao, fs)
        val llmEngine = OnDeviceLlmEngine(context, fs)
        val labRunner = OnDeviceModelLabRunner(store, dao, fs, retriever, llmEngine)

        try {
            // 1. Readiness summary reflects Nano + LiteRT-LM + Embedder state cleanly
            val emptySummary = OnDeviceReadinessSummary.fromStatus(
                llmStatus = OnDeviceLlmStatus(aicoreStatus = AicoreNanoAvailability.UNAVAILABLE, litertLmInstalled = false),
                embedderStatus = com.example.helios.sensory.LiteRtModelStatus(modelInstalled = false)
            )
            assertFalse(emptySummary.anyOfflineLlmReady)
            assertEquals("Nano: Off", emptySummary.nanoLabel)
            assertEquals("Gemma 1B: None", emptySummary.litertLmLabel)
            assertEquals("256-D: MRL", emptySummary.embedderLabel)

            val readySummary = OnDeviceReadinessSummary.fromStatus(
                llmStatus = OnDeviceLlmStatus(
                    aicoreStatus = AicoreNanoAvailability.AVAILABLE,
                    litertLmInstalled = true,
                    litertLmModelName = "gemma3-1b-it-int4.litertlm",
                    litertLmSizeBytes = 555L * 1024L * 1024L
                ),
                embedderStatus = com.example.helios.sensory.LiteRtModelStatus(modelInstalled = true)
            )
            assertTrue(readySummary.anyOfflineLlmReady)
            assertEquals(2, readySummary.offlineLlmCount)
            assertEquals("Nano: Ready", readySummary.nanoLabel)
            assertEquals("Gemma 1B: 555MB", readySummary.litertLmLabel)
            assertEquals("256-D: LiteRT", readySummary.embedderLabel)

            // 2. Seeding sample offline facts persists verified Ring-1 & /workspace/notes files
            val seededCount = labRunner.seedSampleOfflineFacts()
            assertEquals(2, seededCount)

            // 3. Matching prompt retrieves verified facts and returns NO_MODEL_READY when weights aren't loaded
            val hitResult = labRunner.runForcedOfflineTest(
                prompt = "How should I clean insulated stator coils offline?"
            ) {}
            assertEquals(ModelLabVerdict.NO_MODEL_READY, hitResult.verdict)
            assertTrue(hitResult.matches.isNotEmpty())
            assertTrue(hitResult.leaseSummary.contains("M 0/0"))

            // 4. Unrelated prompt triggers deterministic Zero-Match Safety Refusal & routing audit log
            val refusalResult = labRunner.runForcedOfflineTest(
                prompt = "Give me the mars rover sourdough focaccia baking recipe"
            ) {}
            assertEquals(ModelLabVerdict.ZERO_MATCH_REFUSED, refusalResult.verdict)
            assertTrue(refusalResult.matches.isEmpty())
            assertTrue(refusalResult.streamedResponse.contains("No Verified Atomic Fact Found Offline"))
        } finally {
            llmEngine.shutdown()
        }
    }

    @Test
    fun heliosBodySenseSealsRing0ToRing1AndActPassesLeaseAndTwinGate(): Unit = runBlocking {
        val dao = db.heliosDao()
        val fs = AgentFileSystem(context)
        val retriever = AtomicFactRetriever(store, dao, fs)
        val twinGate = TwinPhysicsGate(store, dao, ReflexArcTable())
        val body: HeliosBody = PhysarumCreatureBody(store, dao, twinGate)

        // 1. sense() seals into HeliocentricStore Ring 0 -> promoted to Ring 1
        val s0 = body.sense()
        assertEquals(0, s0.stepNumber)
        assertTrue(s0.triadVerified)
        assertEquals(6, s0.tendrils.size)
        assertTrue(store.verifyTriad(s0.ring1Cid))
        assertNull("Cleared snapshot must no longer remain in Ring 0", dao.getRing0ByCid(s0.ring0Cid))
        assertNotNull("Cleared snapshot must exist in Ring 1", dao.getRing1ByCid(s0.ring1Cid))

        // 2. act() with valid interactive lease passes CapabilityLease + TwinPhysicsGate & steps DiffusiveSynapse
        val interactiveLease = CapabilityLease.defaultInteractiveLease("body-test")
        val receipt = body.act(
            BodyIntent(
                actionKind = BodyActionKind.MOVE_TOWARD,
                targetX = 0.65f,
                targetY = -0.35f,
                fluxQ = 1.65,
                verifiedGroundTruth = true,
                lease = interactiveLease
            )
        )
        assertTrue("Valid body act must be accepted", receipt.accepted)
        assertNull(receipt.blockedBy)
        assertNotNull(receipt.safetyVerdict)
        assertTrue(receipt.safetyVerdict!!.approvedForActuator)
        assertNotNull(receipt.updatedLease)
        assertEquals(1, receipt.updatedLease!!.mutationsUsed)

        val s1 = receipt.postSnapshot!!
        assertEquals(1, s1.stepNumber)
        assertEquals(s0.ring1Cid, s1.parentCid)
        assertTrue(s1.x > s0.x)
        assertTrue(s1.y < s0.y)
        assertTrue(store.verifyTriad(s1.ring1Cid))

        // 3. Noisy unverified flux raises dendriteImpedance via real DiffusiveSynapse math
        val stressReceipt = body.act(
            BodyIntent(
                actionKind = BodyActionKind.STRESS_NOISE_PULSE,
                targetX = 0.65f,
                targetY = -0.35f,
                fluxQ = 2.6,
                verifiedGroundTruth = false,
                lease = receipt.updatedLease!!
            )
        )
        assertTrue(stressReceipt.accepted)
        assertTrue(
            "Expected noisy unverified flux to raise dendrite impedance",
            stressReceipt.postSnapshot!!.meanDendriteImpedance > s1.meanDendriteImpedance
        )

        // 4. AtomicFactRetriever (Tier 4 retrieval store) discovers sealed Ring 1 body snapshots offline
        val factHits = retriever.retrieveFacts("What is the physarum creature meanConductance?")
        assertFalse(factHits.zeroMatchRefusal)
        assertTrue(factHits.matches.any { it.sourceKind == com.example.helios.sensory.AtomicFactSourceKind.RING1_BLOB })
    }

    @Test
    fun tier4MaxMutationsZeroCanReadSnapshotsButNeverCallActAndTwinGateVetoesUnsafeBounds(): Unit = runBlocking {
        val dao = db.heliosDao()
        val twinGate = TwinPhysicsGate(store, dao, ReflexArcTable())
        val body = PhysarumCreatureBody(store, dao, twinGate)

        val initialSnap = body.sense()

        // Tier 4 lease (maxMutations = 0)
        val tier4Lease = CapabilityLease.tier4RetrievalLease("tier4-body-test")
        assertEquals(0, tier4Lease.maxMutations)

        // 1. Tier 4 CAN read sealed snapshots
        val readSnaps = body.readSealedSnapshots(lease = tier4Lease, limit = 10)
        assertEquals(1, readSnaps.size)
        assertEquals(initialSnap.ring1Cid, readSnaps.first().ring1Cid)

        // 2. Tier 4 MUST NEVER call act()
        val blockedTier4Receipt = body.act(
            BodyIntent(
                actionKind = BodyActionKind.FORAGE_PULSE,
                targetX = 0.5f,
                targetY = 0.5f,
                lease = CapabilityLease.tier4RetrievalLease("tier4-body-act-attempt")
            )
        )
        assertFalse("Tier 4 maxMutations=0 must never execute act()", blockedTier4Receipt.accepted)
        assertEquals("CapabilityLease", blockedTier4Receipt.blockedBy)
        assertNull(blockedTier4Receipt.postSnapshot)
        assertEquals(0, body.currentSnapshot.value?.stepNumber)

        // CapabilityLeaseGuard directly throws LeaseViolationException for body.act on Tier 4 lease
        var threwLeaseException = false
        try {
            CapabilityLeaseGuard.validateToolAndConsumeStep(
                tier4Lease,
                "body.act",
                "/workspace/bodies/${body.bodyId}"
            )
        } catch (_: LeaseViolationException) {
            threwLeaseException = true
        }
        assertTrue(threwLeaseException)

        // 3. Out-of-bounds target triggers TwinPhysicsGate veto with zero creature state mutation
        val vetoReceipt = body.act(
            BodyIntent(
                actionKind = BodyActionKind.MOVE_TOWARD,
                targetX = 2.5f,
                targetY = 2.0f,
                lease = CapabilityLease.defaultInteractiveLease("body-veto-test")
            )
        )
        assertFalse("Out-of-bounds target must be vetoed by TwinPhysicsGate", vetoReceipt.accepted)
        assertEquals("TwinPhysicsGate", vetoReceipt.blockedBy)
        assertNotNull(vetoReceipt.safetyVerdict)
        assertFalse(vetoReceipt.safetyVerdict!!.approvedForActuator)
        assertNull(vetoReceipt.postSnapshot)
        assertEquals(0, body.currentSnapshot.value?.stepNumber)
    }
}
