package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.helios.data.SkillEntity
import com.example.helios.data.SkillKind
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VaultIndigo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SkillsSheet(
    skills: List<SkillEntity>,
    onDismiss: () -> Unit,
    onImportSkillFile: () -> Unit,
    onImportGemAsSkill: (
        name: String,
        instructions: String,
        preferredTier: String,
        allowedTools: List<String>,
        referenceUris: List<Uri>
    ) -> Unit,
    onAddDeepLinkGem: (name: String, url: String, description: String) -> Unit,
    onPickGemReferenceFiles: ((List<Uri>) -> Unit) -> Unit,
    onToggleSkill: (SkillEntity, Boolean) -> Unit,
    onRunSkill: (SkillEntity) -> Unit,
    onDeleteSkill: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showGemModal by remember { mutableStateOf(false) }
    var showDeepLinkModal by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Native SKILL.md & Gem Registry",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        "/workspace/skills/ · 256-D AnchorBank Auto-Triggering",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            // Three Ingestion Entry Points
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportSkillFile,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("import_skill_file_button")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import SKILL.md / .zip")
                }
                OutlinedButton(
                    onClick = { showGemModal = true },
                    modifier = Modifier.testTag("open_gem_importer_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste / Import Gem")
                }
                OutlinedButton(
                    onClick = { showDeepLinkModal = true },
                    modifier = Modifier.testTag("open_deeplink_gem_button")
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Deep-Link Gem")
                }
            }

            HorizontalDivider(color = HairlineBorder)

            if (skills.isEmpty()) {
                Text(
                    "No skills registered yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
            } else {
                skills.forEach { skill ->
                    val kind = runCatching { SkillKind.valueOf(skill.kind) }.getOrDefault(SkillKind.LOCAL_SKILL)
                    Surface(
                        color = SurfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, if (skill.enabled) PrimaryTeal.copy(alpha = 0.35f) else HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        skill.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        "${kind.label} · tier=${skill.preferredTier}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (kind) {
                                            SkillKind.LOCAL_SKILL -> PrimaryTeal
                                            SkillKind.GEM_IMPORT -> VaultIndigo
                                            SkillKind.DEEP_LINK -> AccentPeach
                                        }
                                    )
                                }
                                Switch(
                                    checked = skill.enabled,
                                    onCheckedChange = { onToggleSkill(skill, it) }
                                )
                            }
                            Text(
                                skill.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (skill.allowedToolsCsv.isNotBlank()) {
                                Text(
                                    "Scoped tools: ${skill.allowedToolsCsv}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryAzure,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { onRunSkill(skill) }) {
                                    Icon(
                                        imageVector = if (kind == SkillKind.DEEP_LINK) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (kind == SkillKind.DEEP_LINK) "Open in Gemini" else "Trigger Skill")
                                }
                                IconButton(onClick = { onDeleteSkill(skill.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete skill",
                                        tint = QuarantineCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGemModal) {
        var gemName by remember { mutableStateOf("") }
        var gemInstructions by remember { mutableStateOf("") }
        var preferredTier by remember { mutableStateOf("gemma4:31b") }
        val selectedTools = remember {
            mutableStateListOf("computer.read_file", "computer.write_file", "artifact.share")
        }
        val refUris = remember { mutableStateListOf<Uri>() }

        val candidateTools = listOf(
            "computer.read_file",
            "computer.write_file",
            "computer.exec",
            "shop.audit_drawer",
            "google.drive.search",
            "google.drive.convert_sheet",
            "google.calendar.list",
            "google.gmail.list",
            "twin.rehearse_trajectory",
            "artifact.share"
        )

        AlertDialog(
            onDismissRequest = { showGemModal = false },
            containerColor = SurfaceCard,
            title = { Text("Gem-to-Skill Compiler") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Paste a Google Gem's name and custom instructions. Helios compiles it into /workspace/skills/SKILL.md and indexes a 256-D AnchorBank centroid.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = gemName,
                        onValueChange = { gemName = it },
                        label = { Text("Gem Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gem_name_input")
                    )
                    OutlinedTextField(
                        value = gemInstructions,
                        onValueChange = { gemInstructions = it },
                        label = { Text("Custom Instructions (Markdown)") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("gem_instructions_input")
                    )
                    Text("Preferred Specialist Tier:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("clef", "beam", "gemma4:31b", "inkling-2-small", "gemini-4-carbon").forEach { tier ->
                            FilterChip(
                                selected = preferredTier == tier,
                                onClick = { preferredTier = tier },
                                label = { Text(tier) }
                            )
                        }
                    }
                    Text("Allowed Tools Scope:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        candidateTools.forEach { t ->
                            val picked = t in selectedTools
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    if (picked) selectedTools.remove(t) else selectedTools.add(t)
                                },
                                label = { Text(t) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onPickGemReferenceFiles { uris ->
                                refUris.clear()
                                refUris.addAll(uris)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (refUris.isEmpty()) "Attach Reference Files (.pdf/.csv/.md)"
                            else "${refUris.size} reference file(s) staged"
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportGemAsSkill(
                            gemName,
                            gemInstructions,
                            preferredTier,
                            selectedTools.toList(),
                            refUris.toList()
                        )
                        showGemModal = false
                    },
                    enabled = gemName.isNotBlank() && gemInstructions.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("compile_gem_button")
                ) {
                    Text("Compile SKILL.md")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGemModal = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeepLinkModal) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://gemini.google.com/gem/") }
        var desc by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showDeepLinkModal = false },
            containerColor = SurfaceCard,
            title = { Text("Add Gemini Deep-Link Handoff") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Gem Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("gemini.google.com/gem/<id>") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Semantic Trigger Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddDeepLinkGem(name, url, desc)
                        showDeepLinkModal = false
                    },
                    enabled = name.isNotBlank() && url.startsWith("https://"),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) { Text("Save Deep-Link") }
            },
            dismissButton = {
                TextButton(onClick = { showDeepLinkModal = false }) { Text("Cancel") }
            }
        )
    }
}
