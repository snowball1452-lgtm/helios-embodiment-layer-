package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.helios.body.BodyActionKind
import com.example.helios.body.BodyActionReceipt
import com.example.helios.body.BodyStateSnapshot
import com.example.helios.computer.AgentFileEntry
import com.example.helios.computer.LoopbackTwinStatus
import com.example.helios.computer.MujocoBridgeStatus
import com.example.helios.computer.RemoteHealthStatus
import com.example.helios.computer.TwinKinematicsState
import com.example.helios.computer.TwinSafetyVerdict
import com.example.helios.data.ComputerLogEntity
import com.example.helios.data.ComputerTargetMode
import com.example.helios.data.HeliosSettings
import com.example.helios.data.TwinSnapshotEntity
import com.example.helios.google.DriveFileItem
import com.example.helios.google.GoogleAuthState
import com.example.ui.ComputerBrowserState
import com.example.ui.GoogleLayersUiState
import com.example.ui.components.DigitalTwinViewport
import com.example.ui.components.PhysarumCreatureCard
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
import com.example.ui.theme.VaultIndigo
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg

@Composable
fun ComputerScreen(
    settings: HeliosSettings,
    remoteHealth: RemoteHealthStatus,
    browserState: ComputerBrowserState,
    computerLogs: List<ComputerLogEntity>,
    googleAuthState: GoogleAuthState,
    googleLayers: GoogleLayersUiState,
    twinKinematics: TwinKinematicsState = TwinKinematicsState(),
    twinSafetyVerdict: TwinSafetyVerdict? = null,
    twinSnapshots: List<TwinSnapshotEntity> = emptyList(),
    mujocoStatus: MujocoBridgeStatus = MujocoBridgeStatus(),
    loopbackStatus: LoopbackTwinStatus = LoopbackTwinStatus(),
    physarumSnapshot: BodyStateSnapshot? = null,
    physarumLastReceipt: BodyActionReceipt? = null,
    physarumHistory: List<BodyStateSnapshot> = emptyList(),
    physarumTier4ReadCount: Int? = null,
    onSetComputerMode: (ComputerTargetMode) -> Unit,
    onRunCommand: (String) -> Unit,
    onRefreshDir: (String?) -> Unit,
    onOpenEntry: (AgentFileEntry) -> Unit,
    onCloseFileViewer: () -> Unit,
    onSaveFileContent: (String, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateFile: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onDeleteMultiple: (List<String>) -> Unit = {},
    onTogglePinPath: (String) -> Unit = {},
    onShareFile: (AgentFileEntry) -> Unit = {},
    onRefreshGoogleLayers: () -> Unit,
    onMountDriveFile: (DriveFileItem) -> Unit,
    onOpenConnections: () -> Unit,
    onRunTwinSafetyRehearsal: (List<Float>, Float, Boolean) -> Unit = { _, _, _ -> },
    onRunTwinTwoTierDrill: (List<Float>, Float, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onSelectTwinReplaySnapshot: (TwinSnapshotEntity) -> Unit = {},
    onNudgeTwinLivePose: (List<Float>, Float, Float) -> Unit = { _, _, _ -> },
    onUpdateTwinPhysicsParams: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onStartMujocoDiscovery: () -> Unit = {},
    onConnectMujocoBridge: (String) -> Unit = {},
    onDisconnectMujocoBridge: () -> Unit = {},
    onDispatchTwinToMujoco: (List<Float>, Float) -> Unit = { _, _ -> },
    onStartLoopbackTwin: () -> Unit = {},
    onStopLoopbackTwin: () -> Unit = {},
    onRunLoopbackSparring: () -> Unit = {},
    onSensePhysarumBody: () -> Unit = {},
    onActPhysarumBody: (Float, Float, BodyActionKind, Boolean, Double) -> Unit = { _, _, _, _, _ -> },
    onTestTier4BodyBlock: () -> Unit = {},
    onTestPhysicsVetoOnBody: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var subView by remember { mutableStateOf(0) } // 0 = Terminal, 1 = Filesystem, 2 = Google Layers, 3 = Digital Twin
    var selectedBodyTarget by remember { mutableStateOf(0) } // 0 = Physarum Canvas (Step 0), 1 = SO-ARM101 Twin
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(8.dp))

        // Target Host Switcher: Local Sandbox vs Remote Companion Bridge
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = settings.computerMode == ComputerTargetMode.LOCAL_SANDBOX,
                onClick = { onSetComputerMode(ComputerTargetMode.LOCAL_SANDBOX) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("mode_local_sandbox")
            ) {
                Text("Private Sandbox")
            }
            SegmentedButton(
                selected = settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE,
                onClick = { onSetComputerMode(ComputerTargetMode.REMOTE_BRIDGE) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("mode_remote_bridge")
            ) {
                Text(if (remoteHealth.online) "Remote (${remoteHealth.hostname})" else "Remote Bridge")
            }
        }

        Spacer(Modifier.height(8.dp))

        // Sub-section switcher
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = subView == 0,
                onClick = { subView = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 4),
                modifier = Modifier.testTag("computer_tab_terminal")
            ) { Text("Terminal", maxLines = 1) }
            SegmentedButton(
                selected = subView == 1,
                onClick = { subView = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 4),
                modifier = Modifier.testTag("computer_tab_files")
            ) { Text("Files", maxLines = 1) }
            SegmentedButton(
                selected = subView == 2,
                onClick = { subView = 2 },
                shape = SegmentedButtonDefaults.itemShape(2, 4),
                modifier = Modifier.testTag("computer_tab_google")
            ) { Text("Layers", maxLines = 1) }
            SegmentedButton(
                selected = subView == 3,
                onClick = { subView = 3 },
                shape = SegmentedButtonDefaults.itemShape(3, 4),
                modifier = Modifier.testTag("computer_tab_twin")
            ) { Text("Twin", maxLines = 1) }
        }

        if (!browserState.statusMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = browserState.statusMessage,
                style = MaterialTheme.typography.labelSmall,
                color = AccentPeach
            )
        }

        Spacer(Modifier.height(10.dp))

        when (subView) {
            0 -> TerminalSubView(
                cwd = browserState.currentDir,
                isRemote = settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE,
                logs = computerLogs,
                loopbackStatus = loopbackStatus,
                onRunCommand = onRunCommand,
                onStartLoopbackTwin = onStartLoopbackTwin,
                onStopLoopbackTwin = onStopLoopbackTwin,
                onRunLoopbackSparring = onRunLoopbackSparring,
                modifier = Modifier.weight(1f)
            )
            1 -> FilesystemSubView(
                browserState = browserState,
                isRemote = settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE,
                pinnedLibraryPathsCsv = settings.pinnedLibraryPathsCsv,
                onRefreshDir = onRefreshDir,
                onOpenEntry = onOpenEntry,
                onCloseFileViewer = onCloseFileViewer,
                onSaveFileContent = onSaveFileContent,
                onOpenNewFolder = { showNewFolderDialog = true },
                onOpenNewFile = { showNewFileDialog = true },
                onDeleteEntry = onDeleteEntry,
                onDeleteMultiple = onDeleteMultiple,
                onTogglePinPath = onTogglePinPath,
                onShareFile = onShareFile,
                modifier = Modifier.weight(1f)
            )
            2 -> GoogleLayersSubView(
                googleAuthState = googleAuthState,
                googleLayers = googleLayers,
                onRefresh = onRefreshGoogleLayers,
                onMountDriveFile = onMountDriveFile,
                onOpenConnections = onOpenConnections,
                modifier = Modifier.weight(1f)
            )
            else -> Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedBodyTarget == 0,
                        onClick = { selectedBodyTarget = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("body_selector_physarum")
                    ) {
                        Text("Physarum Canvas", maxLines = 1)
                    }
                    SegmentedButton(
                        selected = selectedBodyTarget == 1,
                        onClick = { selectedBodyTarget = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("body_selector_so101")
                    ) {
                        Text("SO-ARM101 Twin", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (selectedBodyTarget == 0) {
                    PhysarumCreatureCard(
                        snapshot = physarumSnapshot,
                        lastReceipt = physarumLastReceipt,
                        history = physarumHistory,
                        tier4ReadCount = physarumTier4ReadCount,
                        onSense = onSensePhysarumBody,
                        onActToward = onActPhysarumBody,
                        onTestTier4Block = onTestTier4BodyBlock,
                        onTestPhysicsVeto = onTestPhysicsVetoOnBody,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    DigitalTwinViewport(
                        settings = settings,
                        kinematics = twinKinematics,
                        safetyVerdict = twinSafetyVerdict,
                        snapshots = twinSnapshots,
                        mujocoStatus = mujocoStatus,
                        onRunSafetyRehearsal = onRunTwinSafetyRehearsal,
                        onRunTwoTierDrill = onRunTwinTwoTierDrill,
                        onSelectReplaySnapshot = onSelectTwinReplaySnapshot,
                        onNudgeLivePose = onNudgeTwinLivePose,
                        onUpdatePhysicsParams = onUpdateTwinPhysicsParams,
                        onStartMujocoDiscovery = onStartMujocoDiscovery,
                        onConnectMujoco = onConnectMujocoBridge,
                        onDisconnectMujoco = onDisconnectMujocoBridge,
                        onDispatchToMujoco = onDispatchTwinToMujoco,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Create Directory") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Directory name") },
                    singleLine = true,
                    modifier = Modifier.testTag("new_folder_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(name)
                        showNewFolderDialog = false
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        var name by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Create File in Agent FS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Filename (e.g. notes.md)") },
                        singleLine = true,
                        modifier = Modifier.testTag("new_file_name_input")
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Initial Content") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFile(name, body)
                        showNewFileDialog = false
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TerminalSubView(
    cwd: String,
    isRemote: Boolean,
    logs: List<ComputerLogEntity>,
    loopbackStatus: LoopbackTwinStatus,
    onRunCommand: (String) -> Unit,
    onStartLoopbackTwin: () -> Unit,
    onStopLoopbackTwin: () -> Unit,
    onRunLoopbackSparring: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cmdInput by remember { mutableStateOf("") }
    var expandLoopbackCard by remember { mutableStateOf(true) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Loopback Shadow Twin (Helios B on ws://127.0.0.1) & Zero-Vault Isolation Card
        Surface(
            color = SurfaceCard,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(
                1.dp,
                if (loopbackStatus.running) VerifiedEmerald.copy(alpha = 0.65f) else HairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (loopbackStatus.running) {
                                "Helios B Loopback (${loopbackStatus.wsUrl})"
                            } else {
                                "Loopback Shadow Twin (Helios B · 127.0.0.1)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryTeal
                        )
                        Text(
                            text = "Vault Keys: 0 (Isolated) · RTT ${loopbackStatus.rttMicros}µs · Rounds ${loopbackStatus.sparRoundsCompleted}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    TextButton(onClick = { expandLoopbackCard = !expandLoopbackCard }) {
                        Text(if (expandLoopbackCard) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (expandLoopbackCard) {
                    Text(
                        text = loopbackStatus.statusDetail,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (loopbackStatus.running) VerifiedEmerald else TextSecondary
                    )
                    if (loopbackStatus.lastStrikerShot.isNotBlank()) {
                        Text(
                            text = "${loopbackStatus.lastStrikerShot}\n-> ${loopbackStatus.lastGoalieVerdict}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultIndigo
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (loopbackStatus.running) {
                            OutlinedButton(
                                onClick = onStopLoopbackTwin,
                                border = BorderStroke(1.dp, QuarantineCrimson),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("loopback_stop_btn")
                            ) {
                                Text("Stop 127.0.0.1", color = QuarantineCrimson, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            Button(
                                onClick = onRunLoopbackSparring,
                                colors = ButtonDefaults.buttonColors(containerColor = VaultIndigo),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("loopback_spar_btn")
                            ) {
                                Text("Spar (Goalie vs Striker)", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        } else {
                            Button(
                                onClick = onStartLoopbackTwin,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("loopback_start_btn")
                            ) {
                                Text("Start Helios B (127.0.0.1)", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ls", "pwd", "state", "env", "find", "uname", "help").forEach { quick ->
                AssistChip(
                    onClick = { onRunCommand(quick) },
                    label = { Text(quick, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Crisp Deep Pine-Charcoal terminal output well with Porcelain frame
        Surface(
            color = TextPrimary,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                reverseLayout = true,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (logs.isEmpty()) {
                    item {
                        Text(
                            text = "helios-sh ready at $cwd. Type 'help' or run a command.",
                            style = MaterialTheme.typography.labelMedium,
                            color = TealContainer
                        )
                    }
                }
                items(logs, key = { it.id }) { log ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${if (isRemote) "remote" else "helios"}:${log.cwd}$ ${log.command}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TealContainer
                        )
                        if (log.output.isNotBlank()) {
                            Text(
                                text = log.output,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (log.exitCode == 0) Color(0xFFEAF2F4) else Color(0xFFFFB3BA)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!log.artifactCid.isNullOrBlank()) {
                                Text(
                                    text = "↳ cid:${log.artifactCid.take(12)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF7DE2B8)
                                )
                            }
                            if (log.verifiedOnDisk && !log.proofHashHex.isNullOrBlank()) {
                                Surface(
                                    color = VerifiedEmeraldBg,
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = VerifiedEmerald,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "PoW ${log.proofHashHex.take(10)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VerifiedEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = cmdInput,
                onValueChange = { cmdInput = it },
                placeholder = { Text("$cwd $ …") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input")
            )
            Button(
                onClick = {
                    val trimmed = cmdInput.trim()
                    if (trimmed.isNotEmpty()) {
                        cmdInput = ""
                        onRunCommand(trimmed)
                    }
                },
                enabled = cmdInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.testTag("terminal_run_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run command")
            }
        }
    }
}

@Composable
private fun FilesystemSubView(
    browserState: ComputerBrowserState,
    isRemote: Boolean,
    pinnedLibraryPathsCsv: String,
    onRefreshDir: (String?) -> Unit,
    onOpenEntry: (AgentFileEntry) -> Unit,
    onCloseFileViewer: () -> Unit,
    onSaveFileContent: (String, String) -> Unit,
    onOpenNewFolder: () -> Unit,
    onOpenNewFile: () -> Unit,
    onDeleteEntry: (String) -> Unit,
    onDeleteMultiple: (List<String>) -> Unit,
    onTogglePinPath: (String) -> Unit,
    onShareFile: (AgentFileEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    if (browserState.selectedFilePath != null) {
        BackHandler {
            onCloseFileViewer()
        }
        var editMode by remember(browserState.selectedFilePath) { mutableStateOf(false) }
        var draft by remember(browserState.selectedFilePath, browserState.selectedFileContent) {
            mutableStateOf(browserState.selectedFileContent)
        }
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onCloseFileViewer) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to files")
                    }
                    Text(browserState.selectedFilePath, style = MaterialTheme.typography.labelMedium, color = SecondaryAzure)
                }
                Row {
                    if (editMode) {
                        Button(
                            onClick = {
                                onSaveFileContent(browserState.selectedFilePath, draft)
                                editMode = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    } else {
                        OutlinedButton(onClick = { editMode = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (editMode) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            } else {
                Surface(
                    color = SurfaceCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    LazyColumn(contentPadding = PaddingValues(14.dp)) {
                        item {
                            Text(
                                text = browserState.selectedFileContent.ifEmpty { "(empty file)" },
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("ALL") } // ALL, ARTIFACTS, MEDIA, SYSTEM
    var sortMode by remember { mutableStateOf("PINNED") } // PINNED, RECENT, SIZE, NAME
    var gridView by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedPaths by remember(browserState.currentDir) { mutableStateOf(setOf<String>()) }

    val pinnedSet = remember(pinnedLibraryPathsCsv) {
        pinnedLibraryPathsCsv.split('|').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val protectedRoots = remember { setOf("/workspace", "/state", "/mounts") }

    val filteredSortedEntries = remember(
        browserState.entries,
        searchQuery,
        categoryFilter,
        sortMode,
        pinnedSet
    ) {
        browserState.entries
            .filter { entry ->
                val matchesSearch = searchQuery.isBlank() ||
                    entry.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    entry.relativePath.contains(searchQuery.trim(), ignoreCase = true)
                val ext = entry.name.substringAfterLast('.', "").lowercase()
                val pathLower = entry.relativePath.lowercase()
                val matchesCategory = when (categoryFilter) {
                    "ARTIFACTS" -> !entry.isDirectory && (ext in setOf("md", "txt", "csv", "html", "log") || "/artifacts/" in pathLower || "/notes/" in pathLower)
                    "MEDIA" -> !entry.isDirectory && ext in setOf("png", "jpg", "jpeg", "webp", "mp4", "wav", "ogg")
                    "SYSTEM" -> pathLower.startsWith("/state") || pathLower.startsWith("/mounts") || "/models/" in pathLower || "/skills/" in pathLower || ext in setOf("json", "tflite")
                    else -> true
                }
                matchesSearch && matchesCategory
            }
            .sortedWith(
                when (sortMode) {
                    "RECENT" -> compareByDescending<AgentFileEntry> { it.relativePath in pinnedSet }
                        .thenByDescending { it.lastModifiedMs }
                    "SIZE" -> compareByDescending<AgentFileEntry> { it.relativePath in pinnedSet }
                        .thenByDescending { it.sizeBytes }
                    "NAME" -> compareBy<AgentFileEntry> { !it.isDirectory }
                        .thenBy { it.name.lowercase() }
                    else -> compareByDescending<AgentFileEntry> { it.relativePath in pinnedSet }
                        .thenByDescending { it.isDirectory }
                        .thenBy { it.name.lowercase() }
                }
            )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (browserState.currentDir != "/" && browserState.currentDir != "~") {
                    IconButton(onClick = {
                        val parent = browserState.currentDir.substringBeforeLast("/", "/").ifEmpty { "/" }
                        onRefreshDir(parent)
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder")
                    }
                }
                Text(
                    text = browserState.currentDir,
                    style = MaterialTheme.typography.labelMedium,
                    color = SecondaryAzure,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { gridView = !gridView },
                    modifier = Modifier.testTag("library_toggle_layout_button")
                ) {
                    Icon(
                        imageVector = if (gridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = if (gridView) "Switch to list view" else "Switch to grid view",
                        tint = SecondaryAzure
                    )
                }
                if (!isRemote) {
                    IconButton(
                        onClick = {
                            multiSelectMode = !multiSelectMode
                            if (!multiSelectMode) selectedPaths = emptySet()
                        },
                        modifier = Modifier.testTag("library_multiselect_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckBox,
                            contentDescription = "Toggle multi-select",
                            tint = if (multiSelectMode) VaultIndigo else TextSecondary
                        )
                    }
                    IconButton(onClick = onOpenNewFolder) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New directory", tint = PrimaryTeal)
                    }
                    IconButton(onClick = onOpenNewFile) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = "New file", tint = PrimaryTeal)
                    }
                }
                IconButton(onClick = { onRefreshDir(null) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh directory")
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search Workspace Library…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input")
        )

        Spacer(Modifier.height(6.dp))

        if (!isRemote) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("/", "/workspace", "/workspace/artifacts", "/state", "/mounts").forEach { root ->
                    AssistChip(
                        onClick = { onRefreshDir(root) },
                        label = { Text(root, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "ALL" to "All",
                "ARTIFACTS" to "Artifacts",
                "MEDIA" to "Media",
                "SYSTEM" to "System"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = categoryFilter == key,
                    onClick = { categoryFilter = key },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("library_cat_${key.lowercase()}")
                )
            }
            listOf(
                "PINNED" to "Sort: Pinned",
                "RECENT" to "Recent",
                "SIZE" to "Size",
                "NAME" to "Name"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = sortMode == key,
                    onClick = { sortMode = key },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (multiSelectMode && !isRemote) {
            Surface(
                color = TealContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedPaths.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryTeal
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedPaths = emptySet() }) { Text("Clear") }
                        Button(
                            onClick = {
                                onDeleteMultiple(selectedPaths.toList())
                                selectedPaths = emptySet()
                                multiSelectMode = false
                            },
                            enabled = selectedPaths.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = QuarantineCrimson),
                            modifier = Modifier.testTag("library_delete_selected_btn")
                        ) { Text("Delete Selected") }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        if (gridView) {
            val paired = remember(filteredSortedEntries) { filteredSortedEntries.chunked(2) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                items(paired) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { entry ->
                            LibraryGridItemCard(
                                entry = entry,
                                isPinned = entry.relativePath in pinnedSet,
                                isRemote = isRemote,
                                multiSelectMode = multiSelectMode,
                                isSelected = entry.relativePath in selectedPaths,
                                canDelete = entry.relativePath !in protectedRoots,
                                onToggleSelect = {
                                    selectedPaths = if (entry.relativePath in selectedPaths) {
                                        selectedPaths - entry.relativePath
                                    } else {
                                        selectedPaths + entry.relativePath
                                    }
                                },
                                onOpenEntry = { onOpenEntry(entry) },
                                onTogglePin = { onTogglePinPath(entry.relativePath) },
                                onShare = { onShareFile(entry) },
                                onDelete = { onDeleteEntry(entry.relativePath) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                items(filteredSortedEntries, key = { it.relativePath }) { entry ->
                    val isPinned = entry.relativePath in pinnedSet
                    val isSelected = entry.relativePath in selectedPaths
                    val canMutate = !isRemote && entry.relativePath !in protectedRoots
                    Surface(
                        onClick = {
                            if (multiSelectMode && canMutate) {
                                selectedPaths = if (isSelected) selectedPaths - entry.relativePath else selectedPaths + entry.relativePath
                            } else {
                                onOpenEntry(entry)
                            }
                        },
                        color = if (isSelected) TealContainer.copy(alpha = 0.55f) else SurfaceCard,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, if (isPinned) AccentPeach.copy(alpha = 0.7f) else HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (multiSelectMode && canMutate) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedPaths = if (checked) selectedPaths + entry.relativePath else selectedPaths - entry.relativePath
                                        }
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) AccentPeach else SecondaryAzure
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (entry.isDirectory) "${entry.sizeBytes} items" else "${entry.sizeBytes} bytes",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onTogglePinPath(entry.relativePath) },
                                    modifier = Modifier.testTag("library_pin_${entry.name}")
                                ) {
                                    Icon(
                                        imageVector = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = if (isPinned) "Unpin ${entry.name}" else "Pin ${entry.name}",
                                        tint = if (isPinned) AccentPeach else TextSecondary
                                    )
                                }
                                if (!isRemote && !entry.isDirectory) {
                                    IconButton(onClick = { onShareFile(entry) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share ${entry.name}", tint = PrimaryTeal)
                                    }
                                }
                                if (canMutate && !multiSelectMode) {
                                    IconButton(onClick = { onDeleteEntry(entry.relativePath) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${entry.name}", tint = QuarantineCrimson)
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

@Composable
private fun LibraryGridItemCard(
    entry: AgentFileEntry,
    isPinned: Boolean,
    isRemote: Boolean,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    canDelete: Boolean,
    onToggleSelect: () -> Unit,
    onOpenEntry: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = {
            if (multiSelectMode && canDelete && !isRemote) onToggleSelect() else onOpenEntry()
        },
        color = if (isSelected) TealContainer.copy(alpha = 0.55f) else SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (isPinned) AccentPeach.copy(alpha = 0.7f) else HairlineBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                    contentDescription = null,
                    tint = if (entry.isDirectory) AccentPeach else SecondaryAzure
                )
                IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isPinned) "Unpin" else "Pin",
                        tint = if (isPinned) AccentPeach else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (entry.isDirectory) "${entry.sizeBytes} items" else "${entry.sizeBytes} B",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            if (!isRemote && (!entry.isDirectory || canDelete)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (!entry.isDirectory) {
                        IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share ${entry.name}", tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (canDelete && !multiSelectMode) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete ${entry.name}", tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleLayersSubView(
    googleAuthState: GoogleAuthState,
    googleLayers: GoogleLayersUiState,
    onRefresh: () -> Unit,
    onMountDriveFile: (DriveFileItem) -> Unit,
    onOpenConnections: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!googleAuthState.isWorkspaceConnected) {
        Surface(
            color = SurfaceCard,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, VaultIndigo.copy(alpha = 0.45f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Google Workspace Layers Disconnected", style = MaterialTheme.typography.titleLarge, color = VaultIndigo)
                Text(
                    text = "Authorize Google OAuth to browse Google Drive documents, Gmail messages, and Calendar events directly inside Helios Computer and mount them into Ring 0 Quarantine.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Button(
                    onClick = onOpenConnections,
                    colors = ButtonDefaults.buttonColors(containerColor = VaultIndigo)
                ) {
                    Text("Connect Google OAuth")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Connected: ${googleAuthState.signedInEmail.ifBlank { "Google OAuth" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = VerifiedEmerald
                )
                OutlinedButton(onClick = onRefresh, enabled = !googleLayers.isLoading) {
                    if (googleLayers.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Layers")
                }
            }
        }

        if (!googleLayers.error.isNullOrBlank()) {
            item {
                Text(googleLayers.error, style = MaterialTheme.typography.bodySmall, color = QuarantineCrimson)
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, tint = AccentPeach)
                Text("Google Drive (${googleLayers.driveFiles.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(googleLayers.driveFiles, key = { "drive_${it.id}" }) { file ->
            Surface(
                color = SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.bodyMedium)
                        Text(file.mimeType, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    OutlinedButton(onClick = { onMountDriveFile(file) }) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mount")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = SecondaryAzure)
                Text("Gmail Inbox (${googleLayers.gmailMessages.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(googleLayers.gmailMessages, key = { "mail_${it.id}" }) { msg ->
            Surface(
                color = SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(msg.subject, style = MaterialTheme.typography.titleMedium)
                    Text(msg.from, style = MaterialTheme.typography.labelSmall, color = SecondaryAzure)
                    Text(msg.snippet, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = VaultIndigo)
                Text("Calendar Upcoming (${googleLayers.calendarEvents.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(googleLayers.calendarEvents, key = { "cal_${it.id}" }) { ev ->
            Surface(
                color = SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(ev.summary, style = MaterialTheme.typography.titleMedium)
                    Text(ev.startTime, style = MaterialTheme.typography.labelSmall, color = VaultIndigo)
                    if (ev.location.isNotBlank()) {
                        Text(ev.location, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}
