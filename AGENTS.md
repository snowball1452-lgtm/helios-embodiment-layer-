# HELIOS AGENT ARCHITECTURE SPECIFICATION (`AGENTS.md`)

Helios Agent enforces a strict **4-Layer Embodied Cognitive Stack** on Android with Play Creator Program compliance, hardware-backed out-of-band credential brokering, and deterministic BLAKE3/Tri-Merkle proof-of-work verification.

## 1. The 4-Layer Embodiment Stack

1. **Layer 1 — Deterministic Substrate (`helios/substrate/`, `helios/data/`)**
   - Zero LLM awareness. Owns `Blake3`, `TriMerkleVertex`, `CrtSignalField`, `DiffusiveSynapse` (Lithium-Physarum), `ReflexArcTable`, and `HeliosDatabase` (Room).
   - **Invariant**: Every sensory observation, motor write, and state checkpoint generates a Tri-Merkle receipt (`Content × Causal × Field`) or Quarantine entry (`Ring 0`) before promotion to `Ring 1`.
   - **Checkpointing**: Every agent turn and tool step writes an immutable `ExecutionCheckpointEntity` so background kills, budget stops, or HITL pauses resume cleanly from the exact step.

2. **Layer 2 — Sensory & Proprioception (`helios/sensory/`)**
   - Compresses active workspace/UI/device state into a compact `PrimitiveActionGraph` (~150 tokens) plus live hardware telemetry (battery %, charging, thermal status, network type, Ollama latency).
   - Includes `VoiceSensoryBridge` (Stage A zero-LLM trigger gate for `"Hey Helios"`, `"Helios Pause"`, `"Helios Status"` + Stage B offline-preferred `SpeechRecognizer`).

3. **Layer 3 — Closed-Loop Motor & Out-of-Band Credential Edge (`helios/computer/`, `helios/security/`)**
   - **Play Compliant Actuation**: Operates strictly over the sandboxed `AgentFileSystem`, standard Android `Intent` routing, `RemoteComputerBridge`, and sentence-streaming TTS (`VoiceSensoryBridge`). Does NOT declare `BIND_ACCESSIBILITY_SERVICE`.
   - **Proof-of-Work**: Every file/computer mutation hashes pre-state and verifies actual post-state BLAKE3 digests on disk (`MotorProofVerifier`) before advancing the state machine.
   - **Capability Leases**: Every worker must hold an active `CapabilityLease` (`allowedDirectories`, `allowedTools`, `allowedActions`, `maxSteps`, `tokenBudget`, `expiresAtMs`).
   - **Out-of-Band Tink API Wallet**: Secrets (`vault://ollama_cloud`, `vault://gemini_carbon`) are encrypted with Android Keystore + Google Tink inside DataStore and injected exclusively inside `AuthWalletInterceptor` at the OkHttp edge *after* BLAKE3 witnesses hash the clean request payload.

4. **Layer 4 — Disposable Cognitive Router (`helios/ai/`, `helios/agent/`)**
   - Routes **Local Ollama** first, escalating explicitly to **Ollama Cloud** (`https://ollama.com/api/chat` with Bearer vault injection) or **GeminiCarbon** (Firebase AI Logic) with full `RoutingAuditEntity` transparency—never silently degrading complex tasks.
   - **Caveman Protocol**: Inter-agent/tool turns support typed primitives (`READ(...)`, `WRITE(...)`, `EXEC(...)`, `ASSERT_HASH(...)`, `ESCALATE(...)`).
   - **Hard Stops & HITL Steering**: Enforces `3` consecutive identical error stops, step/token/TTL ceilings, `PRE_TOOL` operator approvals, and live `Pause & Steer` injection.
