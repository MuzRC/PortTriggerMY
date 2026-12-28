package com.muzrc.porttriggermy.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muzrc.porttriggermy.BuildConfig
import com.muzrc.porttriggermy.R
import com.muzrc.porttriggermy.core.prefs.AppPreferences
import com.muzrc.porttriggermy.core.updater.UpdateCheckResult
import com.muzrc.porttriggermy.ui.theme.AccentCyan
import com.muzrc.porttriggermy.ui.theme.AccentCyanContainer
import com.muzrc.porttriggermy.ui.theme.BgDark
import com.muzrc.porttriggermy.ui.theme.BorderDark
import com.muzrc.porttriggermy.ui.theme.StatusErrorAccent
import com.muzrc.porttriggermy.ui.theme.StatusSuccessAccent
import com.muzrc.porttriggermy.ui.theme.SurfaceDark
import com.muzrc.porttriggermy.ui.theme.TextPrimary
import com.muzrc.porttriggermy.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onResetRsaKey: () -> Unit,
    onCheckUpdates: () -> Unit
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
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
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
            // 1. Bahasa Aplikasi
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
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_lang_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LanguageChip(
                            label = stringResource(R.string.settings_lang_system),
                            selected = state.languageCode == AppPreferences.LANG_SYSTEM,
                            onClick = { onSelectLanguage(AppPreferences.LANG_SYSTEM) },
                            modifier = Modifier.weight(1f)
                        )
                        LanguageChip(
                            label = stringResource(R.string.settings_lang_ms),
                            selected = state.languageCode == AppPreferences.LANG_MS,
                            onClick = { onSelectLanguage(AppPreferences.LANG_MS) },
                            modifier = Modifier.weight(1f)
                        )
                        LanguageChip(
                            label = stringResource(R.string.settings_lang_en),
                            selected = state.languageCode == AppPreferences.LANG_EN,
                            onClick = { onSelectLanguage(AppPreferences.LANG_EN) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Pengurusan Kunci RSA ADB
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
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_key_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_key_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Text(
                        text = if (state.rsaFingerprint != null) {
                            stringResource(R.string.settings_key_created, state.rsaFingerprint)
                        } else {
                            stringResource(R.string.settings_key_not_created)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.rsaFingerprint != null) StatusSuccessAccent else TextSecondary,
                        fontFamily = FontFamily.Monospace
                    )

                    OutlinedButton(
                        onClick = {
                            onResetRsaKey()
                            Toast.makeText(
                                context,
                                context.getString(R.string.msg_key_reset),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        enabled = state.rsaFingerprint != null,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StatusErrorAccent.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = stringResource(R.string.btn_reset_key),
                            color = StatusErrorAccent
                        )
                    }
                }
            }

            // 3. Semakan Kemas Kini GitHub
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
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_update_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_update_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (state.isCheckingUpdate) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = AccentCyan,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.msg_checking_update),
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentCyan
                            )
                        }
                    } else {
                        when (val result = state.updateResult) {
                            is UpdateCheckResult.UpToDate -> {
                                Text(
                                    text = stringResource(R.string.msg_up_to_date, result.currentVersion),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusSuccessAccent
                                )
                            }

                            is UpdateCheckResult.UpdateAvailable -> {
                                Text(
                                    text = stringResource(R.string.msg_update_available, result.latestVersion),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AccentCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (result.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = result.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (result.downloadUrl.isNotBlank()) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl))
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AccentCyan,
                                            contentColor = BgDark
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(R.string.btn_open_release),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            is UpdateCheckResult.Error -> {
                                Text(
                                    text = stringResource(R.string.msg_update_failed, result.message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusErrorAccent
                                )
                            }

                            null -> Unit
                        }
                    }

                    OutlinedButton(
                        onClick = onCheckUpdates,
                        enabled = !state.isCheckingUpdate,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderDark)
                    ) {
                        Text(
                            text = stringResource(R.string.btn_check_update),
                            color = TextPrimary
                        )
                    }
                }
            }

            // 4. Perihal
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${stringResource(R.string.app_name)} ${stringResource(R.string.version_label, BuildConfig.VERSION_NAME)} (Build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentCyan
                    )
                    Text(
                        text = stringResource(R.string.settings_about_author),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AccentCyanContainer,
            selectedLabelColor = AccentCyan
        ),
        modifier = modifier
    )
}
