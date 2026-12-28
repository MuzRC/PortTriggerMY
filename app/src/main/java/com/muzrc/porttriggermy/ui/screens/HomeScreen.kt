package com.muzrc.porttriggermy.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzrc.porttriggermy.BuildConfig
import com.muzrc.porttriggermy.R
import com.muzrc.porttriggermy.core.network.TcpPingResult
import com.muzrc.porttriggermy.ui.theme.AccentCyan
import com.muzrc.porttriggermy.ui.theme.BgDark
import com.muzrc.porttriggermy.ui.theme.BorderDark
import com.muzrc.porttriggermy.ui.theme.StatusErrorAccent
import com.muzrc.porttriggermy.ui.theme.StatusErrorBg
import com.muzrc.porttriggermy.ui.theme.StatusErrorBorder
import com.muzrc.porttriggermy.ui.theme.StatusIdleAccent
import com.muzrc.porttriggermy.ui.theme.StatusIdleBg
import com.muzrc.porttriggermy.ui.theme.StatusIdleBorder
import com.muzrc.porttriggermy.ui.theme.StatusSuccessAccent
import com.muzrc.porttriggermy.ui.theme.StatusSuccessBg
import com.muzrc.porttriggermy.ui.theme.StatusSuccessBorder
import com.muzrc.porttriggermy.ui.theme.StatusWarningAccent
import com.muzrc.porttriggermy.ui.theme.StatusWarningBg
import com.muzrc.porttriggermy.ui.theme.StatusWarningBorder
import com.muzrc.porttriggermy.ui.theme.SurfaceDark
import com.muzrc.porttriggermy.ui.theme.SurfaceVariantDark
import com.muzrc.porttriggermy.ui.theme.TextPrimary
import com.muzrc.porttriggermy.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenTools: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onAutoTriggerChanged: (Boolean) -> Unit,
    onPortInputChanged: (String) -> Unit,
    onTargetIpChanged: (String) -> Unit,
    onTestWifiPort: () -> Unit,
    onTriggerClick: () -> Unit,
    onRescanClick: () -> Unit,
    onClearLogs: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceVariantDark)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenTools) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = stringResource(R.string.cd_tools),
                            tint = StatusSuccessAccent
                        )
                    }
                    IconButton(onClick = onOpenGuide) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = stringResource(R.string.cd_guide),
                            tint = AccentCyan
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = TextPrimary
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
            StatusHeroCard(state = state)

            if (state.phase == TriggerPhase.SUCCESS || state.targetIpInput.isNotBlank()) {
                WifiConnectTestCard(
                    state = state,
                    onTargetIpChanged = onTargetIpChanged,
                    onCopyCommand = { cmd ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("ADB Connect Command", cmd)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.msg_cmd_copied), Toast.LENGTH_SHORT).show()
                    },
                    onTestWifiPort = onTestWifiPort
                )
            }

            if (state.phase == TriggerPhase.IDLE || state.phase == TriggerPhase.ERROR) {
                QuickGuideBanner(onOpenGuide = onOpenGuide)
            }

            ControlsCard(
                state = state,
                onAutoTriggerChanged = onAutoTriggerChanged,
                onPortInputChanged = onPortInputChanged,
                onTriggerClick = onTriggerClick,
                onRescanClick = onRescanClick
            )

            MiniLogTerminalCard(
                logs = state.logs,
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("PortTriggerMY Log", state.logs.joinToString("\n"))
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(context, context.getString(R.string.msg_log_copied), Toast.LENGTH_SHORT).show()
                },
                onClear = onClearLogs
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatusHeroCard(state: HomeUiState) {
    val targetBg = when (state.phase) {
        TriggerPhase.IDLE -> StatusIdleBg
        TriggerPhase.DETECTED, TriggerPhase.WAITING_PERMISSION, TriggerPhase.CONNECTING -> StatusWarningBg
        TriggerPhase.SUCCESS -> StatusSuccessBg
        TriggerPhase.ERROR -> StatusErrorBg
    }
    val targetBorder = when (state.phase) {
        TriggerPhase.IDLE -> StatusIdleBorder
        TriggerPhase.DETECTED, TriggerPhase.WAITING_PERMISSION, TriggerPhase.CONNECTING -> StatusWarningBorder
        TriggerPhase.SUCCESS -> StatusSuccessBorder
        TriggerPhase.ERROR -> StatusErrorBorder
    }
    val targetAccent = when (state.phase) {
        TriggerPhase.IDLE -> StatusIdleAccent
        TriggerPhase.DETECTED, TriggerPhase.WAITING_PERMISSION, TriggerPhase.CONNECTING -> StatusWarningAccent
        TriggerPhase.SUCCESS -> StatusSuccessAccent
        TriggerPhase.ERROR -> StatusErrorAccent
    }

    val bgColor by animateColorAsState(targetValue = targetBg, label = "heroBg")
    val borderColor by animateColorAsState(targetValue = targetBorder, label = "heroBorder")
    val accentColor by animateColorAsState(targetValue = targetAccent, label = "heroAccent")

    val title = when (state.phase) {
        TriggerPhase.IDLE -> stringResource(R.string.status_idle_title)
        TriggerPhase.DETECTED -> stringResource(R.string.status_detected_title)
        TriggerPhase.WAITING_PERMISSION -> stringResource(R.string.status_permission_title)
        TriggerPhase.CONNECTING -> stringResource(R.string.status_connecting_title)
        TriggerPhase.SUCCESS -> stringResource(R.string.status_success_title, state.successPort)
        TriggerPhase.ERROR -> stringResource(R.string.status_error_title)
    }

    val desc = when (state.phase) {
        TriggerPhase.IDLE -> stringResource(R.string.status_idle_desc)
        TriggerPhase.DETECTED -> stringResource(
            R.string.status_detected_desc,
            state.validPort,
            state.detectedTarget?.displayName ?: "Android USB"
        )
        TriggerPhase.WAITING_PERMISSION -> stringResource(R.string.status_permission_desc)
        TriggerPhase.CONNECTING -> stringResource(R.string.status_connecting_desc)
        TriggerPhase.SUCCESS -> stringResource(R.string.status_success_desc, state.successPort)
        TriggerPhase.ERROR -> stringResource(R.string.status_error_desc, state.errorMessage)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (state.phase == TriggerPhase.CONNECTING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = accentColor,
                        strokeWidth = 3.dp
                    )
                } else {
                    val icon = when (state.phase) {
                        TriggerPhase.SUCCESS -> Icons.Rounded.CheckCircle
                        TriggerPhase.ERROR -> Icons.Rounded.Error
                        else -> Icons.Rounded.Usb
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary.copy(alpha = 0.92f)
                )
            }
        }
    }
}

@Composable
private fun WifiConnectTestCard(
    state: HomeUiState,
    onTargetIpChanged: (String) -> Unit,
    onCopyCommand: (String) -> Unit,
    onTestWifiPort: () -> Unit
) {
    val activePort = if (state.phase == TriggerPhase.SUCCESS) state.successPort else state.validPort
    val cleanIp = state.targetIpInput.trim()
    val adbConnectCmd = if (cleanIp.isNotEmpty()) "adb connect $cleanIp:$activePort" else ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, StatusSuccessBorder.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = StatusSuccessAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.target_ip_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedTextField(
                value = state.targetIpInput,
                onValueChange = onTargetIpChanged,
                label = { Text(stringResource(R.string.target_ip_input_label)) },
                placeholder = { Text(stringResource(R.string.target_ip_hint)) },
                singleLine = true,
                enabled = !state.isTestingWifi,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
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

            if (adbConnectCmd.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = adbConnectCmd,
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopyCommand(adbConnectCmd) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_copy_cmd),
                            color = TextPrimary,
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = onTestWifiPort,
                        enabled = !state.isTestingWifi,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusSuccessAccent,
                            contentColor = BgDark
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isTestingWifi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = BgDark,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_testing_wifi),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Wifi,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_test_wifi),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            when (val ping = state.wifiPingResult) {
                is TcpPingResult.Reachable -> {
                    Text(
                        text = stringResource(R.string.wifi_ping_ok, ping.port, ping.host, ping.latencyMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusSuccessAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                is TcpPingResult.Unreachable -> {
                    Text(
                        text = stringResource(R.string.wifi_ping_fail, ping.host, ping.port, ping.reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusErrorAccent
                    )
                }

                null -> Unit
            }
        }
    }
}

@Composable
private fun QuickGuideBanner(onOpenGuide: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.tip_missing_device),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = onOpenGuide,
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MenuBook,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_open_guide),
                    color = AccentCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ControlsCard(
    state: HomeUiState,
    onAutoTriggerChanged: (Boolean) -> Unit,
    onPortInputChanged: (String) -> Unit,
    onTriggerClick: () -> Unit,
    onRescanClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.auto_trigger_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.auto_trigger_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.autoTrigger,
                    onCheckedChange = onAutoTriggerChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = AccentCyan
                    )
                )
            }

            HorizontalDivider(color = BorderDark)

            OutlinedTextField(
                value = state.portInput,
                onValueChange = onPortInputChanged,
                label = { Text(stringResource(R.string.port_label)) },
                placeholder = { Text(stringResource(R.string.port_hint)) },
                isError = state.isPortError,
                supportingText = if (state.isPortError) {
                    { Text(stringResource(R.string.port_invalid), color = StatusErrorAccent) }
                } else {
                    null
                },
                singleLine = true,
                enabled = !state.isBusy && !state.isToolRunning,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onTriggerClick,
                    enabled = !state.isBusy && !state.isToolRunning && !state.isPortError,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentCyan,
                        contentColor = BgDark
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isBusy) {
                            stringResource(R.string.btn_triggering)
                        } else {
                            stringResource(R.string.btn_trigger_now, state.validPort)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onRescanClick,
                    enabled = !state.isBusy && !state.isToolRunning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BorderDark),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.btn_rescan_usb),
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniLogTerminalCard(
    logs: List<String>,
    onCopy: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.log_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Row {
                    TextButton(
                        onClick = onCopy,
                        enabled = logs.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_copy_log), fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = onClear,
                        enabled = logs.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_clear_log), fontSize = 12.sp)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 230.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.log_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    Text(
                        text = logs.joinToString("\n"),
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusSuccessAccent.copy(alpha = 0.92f),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}
