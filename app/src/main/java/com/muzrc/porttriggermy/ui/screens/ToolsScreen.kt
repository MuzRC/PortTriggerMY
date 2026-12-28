package com.muzrc.porttriggermy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.porttriggermy.R
import com.muzrc.porttriggermy.core.adb.RebootMode
import com.muzrc.porttriggermy.ui.theme.AccentCyan
import com.muzrc.porttriggermy.ui.theme.AccentCyanContainer
import com.muzrc.porttriggermy.ui.theme.BgDark
import com.muzrc.porttriggermy.ui.theme.BorderDark
import com.muzrc.porttriggermy.ui.theme.StatusErrorAccent
import com.muzrc.porttriggermy.ui.theme.StatusErrorBg
import com.muzrc.porttriggermy.ui.theme.StatusErrorBorder
import com.muzrc.porttriggermy.ui.theme.StatusSuccessAccent
import com.muzrc.porttriggermy.ui.theme.StatusSuccessBg
import com.muzrc.porttriggermy.ui.theme.StatusSuccessBorder
import com.muzrc.porttriggermy.ui.theme.StatusWarningAccent
import com.muzrc.porttriggermy.ui.theme.StatusWarningBg
import com.muzrc.porttriggermy.ui.theme.StatusWarningBorder
import com.muzrc.porttriggermy.ui.theme.SurfaceDark
import com.muzrc.porttriggermy.ui.theme.TextPrimary
import com.muzrc.porttriggermy.ui.theme.TextSecondary

private val PRESET_PERMISSIONS = listOf(
    "WRITE_SECURE_SETTINGS" to "android.permission.WRITE_SECURE_SETTINGS",
    "DUMP" to "android.permission.DUMP",
    "PACKAGE_USAGE_STATS" to "android.permission.PACKAGE_USAGE_STATS"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onRescanUsb: () -> Unit,
    onStartShizuku: () -> Unit,
    onGrantPackageChanged: (String) -> Unit,
    onSelectPermission: (String) -> Unit,
    onGrantPermission: () -> Unit,
    onPickApkClick: () -> Unit,
    onRebootConfirmed: (RebootMode) -> Unit
) {
    var pendingRebootMode by remember { mutableStateOf<RebootMode?>(null) }
    val actionsEnabled = !state.isBusy && !state.isToolRunning

    pendingRebootMode?.let { mode ->
        val modeLabel = when (mode) {
            RebootMode.SYSTEM -> stringResource(R.string.btn_reboot_normal)
            RebootMode.RECOVERY -> stringResource(R.string.btn_reboot_recovery)
            RebootMode.BOOTLOADER -> stringResource(R.string.btn_reboot_bootloader)
        }
        AlertDialog(
            onDismissRequest = { pendingRebootMode = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.dialog_reboot_title, modeLabel),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.dialog_reboot_body, modeLabel))
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRebootMode = null
                        onRebootConfirmed(mode)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusErrorAccent,
                        contentColor = BgDark
                    )
                ) {
                    Text(
                        text = stringResource(R.string.btn_confirm),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRebootMode = null }) {
                    Text(
                        text = stringResource(R.string.btn_cancel),
                        color = TextPrimary
                    )
                }
            }
        )
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextPrimary
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.tools_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(onClick = onRescanUsb, enabled = actionsEnabled) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.btn_rescan_usb),
                            tint = AccentCyan
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status sambungan OTG semasa
            val connected = state.detectedTarget != null
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (connected) StatusSuccessBg else StatusWarningBg
                ),
                border = BorderStroke(
                    1.dp,
                    if (connected) StatusSuccessBorder else StatusWarningBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = if (connected) StatusSuccessAccent else StatusWarningAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (connected) {
                            stringResource(R.string.tools_device_ready, state.detectedTarget?.displayName ?: "Android USB")
                        } else {
                            stringResource(R.string.tools_device_missing)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (connected) StatusSuccessAccent else StatusWarningAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Status pelaksanaan atau maklum balas terakhir
            if (state.isToolRunning && state.apkInstallProgress == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = AccentCyanContainer),
                    border = BorderStroke(1.dp, AccentCyan)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = AccentCyan,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.tool_status_running),
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                state.toolFeedback?.let { feedback ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (feedback.isSuccess) StatusSuccessBg else StatusErrorBg
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (feedback.isSuccess) StatusSuccessBorder else StatusErrorBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (feedback.isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                contentDescription = null,
                                tint = if (feedback.isSuccess) StatusSuccessAccent else StatusErrorAccent,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = feedback.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            // 1. Mula Shizuku Satu Klik
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tool_shizuku_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.tool_shizuku_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onStartShizuku,
                        enabled = actionsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentCyan,
                            contentColor = BgDark
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.btn_start_shizuku),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 2. Beri Izin Khas (pm grant)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = StatusSuccessAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tool_grant_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.tool_grant_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = state.grantPackageInput,
                        onValueChange = onGrantPackageChanged,
                        label = { Text(stringResource(R.string.tool_grant_pkg_label)) },
                        placeholder = { Text(stringResource(R.string.tool_grant_pkg_hint)) },
                        singleLine = true,
                        enabled = actionsEnabled,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = AccentCyan,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PRESET_PERMISSIONS.forEach { (shortLabel, fullPermission) ->
                            FilterChip(
                                selected = state.selectedPermission == fullPermission,
                                onClick = { onSelectPermission(fullPermission) },
                                enabled = actionsEnabled,
                                label = {
                                    Text(
                                        text = shortLabel,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentCyanContainer,
                                    selectedLabelColor = AccentCyan
                                )
                            )
                        }
                    }

                    Button(
                        onClick = onGrantPermission,
                        enabled = actionsEnabled && state.grantPackageInput.contains("."),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusSuccessAccent,
                            contentColor = BgDark
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.btn_grant_perm),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 3. Pasang APK Melalui OTG (Sideload)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tool_apk_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.tool_apk_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    state.apkInstallProgress?.let { progress ->
                        val statusText = when {
                            progress.installing -> stringResource(R.string.apk_progress_installing)
                            progress.totalBytes > 0L -> {
                                val pct = ((progress.bytesSent * 100L) / progress.totalBytes).toInt().coerceIn(0, 100)
                                stringResource(R.string.apk_progress_uploading, pct)
                            }
                            else -> stringResource(
                                R.string.apk_progress_uploading_bytes,
                                formatByteSize(progress.bytesSent)
                            )
                        }

                        Text(
                            text = "${progress.fileName} — $statusText",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentCyan,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (progress.installing || progress.totalBytes <= 0L) {
                            LinearProgressIndicator(
                                color = AccentCyan,
                                trackColor = BorderDark,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            val fraction = (progress.bytesSent.toFloat() / progress.totalBytes.toFloat())
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = AccentCyan,
                                trackColor = BorderDark,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onPickApkClick,
                        enabled = actionsEnabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_pick_apk),
                            color = AccentCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 4. Kawalan Kuasa Peranti (Reboot / Recovery / Bootloader)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = StatusWarningAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tool_power_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = stringResource(R.string.tool_power_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pendingRebootMode = RebootMode.SYSTEM },
                            enabled = actionsEnabled,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StatusWarningBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_reboot_normal),
                                color = StatusWarningAccent,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { pendingRebootMode = RebootMode.RECOVERY },
                            enabled = actionsEnabled,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StatusErrorAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_reboot_recovery),
                                color = StatusErrorAccent,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { pendingRebootMode = RebootMode.BOOTLOADER },
                            enabled = actionsEnabled,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StatusErrorAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_reboot_bootloader),
                                color = StatusErrorAccent,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    return "%.2f MB".format(kb / 1024.0)
}
