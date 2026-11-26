package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.helios.ai.AicoreNanoAvailability
import com.example.helios.ai.LiteRtLmModelCatalog
import com.example.helios.ai.ModelLabUiState
import com.example.helios.ai.ModelLabVerdict
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.ai.OnDeviceModelLabRunner
import com.example.helios.ai.OnDeviceReadinessSummary
import com.example.helios.sensory.LiteRtModelStatus
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PeachContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.QuarantineCrimsonBg
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIndigo
import com.example.ui.theme.VaultIndigoBg
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg

/**
 * Compact 3-engine offline readiness badge strip shared by the Console header and Model Lab.
 */
@Composable
fun OnDeviceReadinessBadgeStrip(
    readiness: OnDeviceReadinessSummary,
    onChipClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReadinessChip(
            label = readiness.nanoLabel,
            accent = when {
                readiness.nanoReady -> VerifiedEmerald
                readiness.nanoDownloadable -> SecondaryAzure
                else -> TextSecondary
            },
            bg = when {
                readiness.nanoReady -> VerifiedEmeraldBg
                readiness.nanoDownloadable -> TealContainer
                else -> SurfaceContainer
            },
            onClick = onChipClick,
            testTag = "readiness_badge_nano"
        )
        ReadinessChip(
            label = readiness.litertLmLabel,
            accent = if (readiness.litertLmReady) VerifiedEmerald else AccentPeach,
            bg = if (readiness.litertLmReady) VerifiedEmeraldBg else PeachContainer,
            onClick = onChipClick,
            testTag = "readiness_badge_litertlm"
        )
        ReadinessChip(
            label = readiness.embedderLabel,
            accent = if (readiness.embedderReady) VerifiedEmerald else VaultIndigo,
            bg = if (readiness.embedderReady) VerifiedEmeraldBg else VaultIndigoBg,
            onClick = onChipClick,
            testTag = "readiness_badge_embedder"
        )
    }
}

@Composable
private fun ReadinessChip(
    label: String,
    accent: Color,
    bg: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Memory,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Interactive Tier 4 On-Device Model Lab card inside the Helios telemetry tab.
 * All probes, downloads, sample fact seeding, and retrieval tests are manually triggered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnDeviceModelLabCard(
    readiness: OnDeviceReadinessSummary,
    onDeviceLlmStatus: OnDeviceLlmStatus,
    liteRtStatus: LiteRtModelStatus,
    labState: ModelLabUiState,
    onReprobeAll: () -> Unit,
    onPrepareNano: () -> Unit,
    onDownloadLiteRtLmPreset: (url: String, filename: String) -> Unit,
    onPickLiteRtLmFile: () -> Unit,
    onPickEmbeddingFile: () -> Unit,
    onOpenConnections: () -> Unit,
    onSeedSampleFacts: () -> Unit,
    onRunOfflineTest: (String) -> Unit,
    onStopOfflineTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    var promptDraft by remember {
        mutableStateOf(OnDeviceModelLabRunner.PRESET_PROMPTS.first().prompt)
    }
    var showCitations by remember { mutableStateOf(true) }

    val cardAccent = when {
        readiness.anyOfflineLlmReady -> VerifiedEmerald
        readiness.nanoDownloadable -> SecondaryAzure
        else -> AccentPeach
    }

    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("on_device_model_lab_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Manual Re-Probe button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = PrimaryTeal)
                    Column {
                        Text("Tier 4 · On-Device Model Lab", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (readiness.anyOfflineLlmReady) {
                                "${readiness.offlineLlmCount} offline text engine(s) ready · maxMutations = 0"
                            } else {
                                "Download or import weights below to test offline retrieval"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onReprobeAll,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("model_lab_reprobe_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Re-probe on-device models",
                        tint = SecondaryAzure
                    )
                }
            }

            // Shared Readiness Badges
            OnDeviceReadinessBadgeStrip(
                readiness = readiness,
                onChipClick = onOpenConnections
            )

            // Engine Matrix
            Surface(
                color = SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. AICore Gemini Nano
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Gemini Nano (AICore) · ${onDeviceLlmStatus.aicoreStatus.label}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (readiness.nanoReady) VerifiedEmerald else TextPrimary
                            )
                            Text(
                                text = onDeviceLlmStatus.aicoreDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onPrepareNano,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("model_lab_prepare_nano_button")
                        ) {
                            Text(if (readiness.nanoReady) "Warmup" else "Prepare")
                        }
                    }

                    // 2. LiteRT-LM Gemma 3 1B / Qwen3
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "2. LiteRT-LM Fallback · ${if (onDeviceLlmStatus.litertLmInstalled) onDeviceLlmStatus.litertLmModelName else "Not installed"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (onDeviceLlmStatus.litertLmInstalled) VerifiedEmerald else TextPrimary
                        )
                        Text(
                            text = onDeviceLlmStatus.statusDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (onDeviceLlmStatus.isDownloading) {
                            LinearProgressIndicator(
                                progress = { onDeviceLlmStatus.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = PrimaryTeal
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val gemmaPreset = LiteRtLmModelCatalog.presets.first()
                            val openPreset = LiteRtLmModelCatalog.presets.last()
                            OutlinedButton(
                                onClick = { onDownloadLiteRtLmPreset(openPreset.url, openPreset.filename) },
                                enabled = !onDeviceLlmStatus.isDownloading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("model_lab_download_qwen_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Get Qwen3 (Open)")
                            }
                            OutlinedButton(
                                onClick = { onDownloadLiteRtLmPreset(gemmaPreset.url, gemmaPreset.filename) },
                                enabled = !onDeviceLlmStatus.isDownloading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("model_lab_download_gemma_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Get Gemma 3 1B")
                            }
                            OutlinedButton(
                                onClick = onPickLiteRtLmFile,
                                enabled = !onDeviceLlmStatus.isDownloading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("model_lab_import_litertlm_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import .litertlm")
                            }
                        }
                    }

                    // 3. EmbeddingGemma 256-D
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "3. EmbeddingGemma 256-D · ${if (liteRtStatus.modelInstalled) "LiteRT .tflite Active" else "Deterministic MRL Fallback"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (liteRtStatus.modelInstalled) VerifiedEmerald else VaultIndigo
                            )
                            Text(
                                text = liteRtStatus.statusDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onPickEmbeddingFile,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("model_lab_import_tflite_button")
                        ) {
                            Text(if (liteRtStatus.modelInstalled) "Replace" else "Import")
                        }
                    }
                }
            }

            // Sample Fact Seeding + Preset Test Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSeedSampleFacts,
                    enabled = !labState.isRunning,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("model_lab_seed_facts_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryTeal)
                    Spacer(Modifier.width(6.dp))
                    Text("Seed Sample Facts")
                }
                TextButton(
                    onClick = onOpenConnections,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("All Connections")
                }
            }

            if (!labState.sampleSeedStatus.isNullOrBlank()) {
                Text(
                    text = labState.sampleSeedStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = VerifiedEmerald
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OnDeviceModelLabRunner.PRESET_PROMPTS.forEach { preset ->
                    FilterChip(
                        selected = promptDraft == preset.prompt,
                        onClick = { promptDraft = preset.prompt },
                        label = {
                            Text(
                                text = preset.chipLabel,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (preset.expectsRefusal) QuarantineCrimsonBg else TealContainer,
                            selectedLabelColor = if (preset.expectsRefusal) QuarantineCrimson else PrimaryTeal
                        ),
                        modifier = Modifier.testTag("model_lab_preset_${preset.id}")
                    )
                }
            }

            OutlinedTextField(
                value = promptDraft,
                onValueChange = { promptDraft = it },
                label = { Text("Forced Offline Tier 4 Test Prompt") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_lab_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onRunOfflineTest(promptDraft) },
                    enabled = !labState.isRunning && promptDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("model_lab_run_test_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (labState.isRunning) "Running Offline Test…" else "Run Offline Lab Test")
                }
                if (labState.isRunning) {
                    OutlinedButton(
                        onClick = onStopOfflineTest,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("model_lab_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop test", tint = QuarantineCrimson, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Live Lab Result Card
            if (labState.verdict != ModelLabVerdict.IDLE) {
                val (verdictColor, verdictBg, verdictIcon) = when (labState.verdict) {
                    ModelLabVerdict.GROUNDED_PASS -> Triple(VerifiedEmerald, VerifiedEmeraldBg, Icons.Rounded.CheckCircle)
                    ModelLabVerdict.ZERO_MATCH_REFUSED -> Triple(QuarantineCrimson, QuarantineCrimsonBg, Icons.Rounded.Shield)
                    ModelLabVerdict.NO_MODEL_READY -> Triple(AccentPeach, PeachContainer, Icons.Rounded.Warning)
                    ModelLabVerdict.ERROR -> Triple(QuarantineCrimson, QuarantineCrimsonBg, Icons.Rounded.Warning)
                    ModelLabVerdict.RETRIEVING, ModelLabVerdict.STREAMING -> Triple(SecondaryAzure, TealContainer, Icons.Rounded.Memory)
                    ModelLabVerdict.IDLE -> Triple(TextSecondary, SurfaceContainer, Icons.Rounded.Memory)
                }

                Surface(
                    color = verdictBg,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("model_lab_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(verdictIcon, contentDescription = null, tint = verdictColor, modifier = Modifier.size(18.dp))
                                Text(
                                    text = labState.verdict.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = verdictColor
                                )
                            }
                            labState.selectedEngine?.let { eng ->
                                Surface(color = SurfaceCard, shape = CircleShape) {
                                    Text(
                                        text = eng.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryTeal,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (labState.isRunning) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = verdictColor
                            )
                        }

                        Text(
                            text = "Scanned ${labState.totalScanned} stores · ${labState.matches.size} verified hits · " +
                                "Retrieve ${labState.retrievalMs}ms · Infer ${labState.inferenceMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )

                        if (labState.leaseSummary.isNotBlank()) {
                            Text(
                                text = labState.leaseSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultIndigo
                            )
                        }

                        if (labState.streamedResponse.isNotBlank()) {
                            Surface(
                                color = SurfaceCard,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = labState.streamedResponse,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (!labState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = labState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = QuarantineCrimson
                            )
                        }

                        if (labState.matches.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCitations = !showCitations },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Verified Atomic Citations (${labState.matches.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PrimaryTeal
                                )
                                Icon(
                                    imageVector = if (showCitations) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showCitations) "Hide citations" else "Show citations",
                                    tint = PrimaryTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = showCitations) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    labState.matches.forEach { hit ->
                                        Surface(
                                            color = SurfaceCard,
                                            shape = MaterialTheme.shapes.small,
                                            border = BorderStroke(1.dp, HairlineBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = "[${hit.sourceId}] · ${hit.sourceKind.label} · score=${"%.2f".format(hit.score)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PrimaryTeal
                                                )
                                                Text(
                                                    text = hit.snippet,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
