package com.muzrc.porttriggermy

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzrc.porttriggermy.core.locale.LocaleHelper
import com.muzrc.porttriggermy.ui.screens.GuideScreen
import com.muzrc.porttriggermy.ui.screens.HomeScreen
import com.muzrc.porttriggermy.ui.screens.HomeViewModel
import com.muzrc.porttriggermy.ui.screens.SettingsScreen
import com.muzrc.porttriggermy.ui.screens.ToolsScreen
import com.muzrc.porttriggermy.ui.theme.PortTriggerTheme

private enum class ActiveScreen {
    HOME,
    TOOLS,
    GUIDE,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()
    private lateinit var usbManager: UsbManager
    private var receiverRegistered = false

    companion object {
        private const val ACTION_USB_PERMISSION = "com.muzrc.porttriggermy.USB_PERMISSION"
        private const val REQ_CODE_USB_PERMISSION = 5555
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        UsbManager.EXTRA_DEVICE,
                        UsbDevice::class.java
                    )
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    viewModel.onUsbPermissionResult(device, granted)
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        UsbManager.EXTRA_DEVICE,
                        UsbDevice::class.java
                    )
                    viewModel.onUsbDeviceAttached(device)
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        UsbManager.EXTRA_DEVICE,
                        UsbDevice::class.java
                    )
                    viewModel.onUsbDeviceDetached(device)
                }
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        viewModel.setUsbPermissionRequester { device ->
            requestUsbPermission(device)
        }

        registerUsbReceiver()

        if (savedInstanceState == null) {
            handleLaunchIntent(intent)
        }

        setContent {
            PortTriggerTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var currentScreen by rememberSaveable { mutableStateOf(ActiveScreen.HOME) }

                val apkPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onApkUriSelected(uri)
                    }
                }

                BackHandler(enabled = currentScreen != ActiveScreen.HOME) {
                    currentScreen = ActiveScreen.HOME
                }

                when (currentScreen) {
                    ActiveScreen.HOME -> {
                        HomeScreen(
                            state = state,
                            onOpenTools = {
                                viewModel.clearToolFeedback()
                                currentScreen = ActiveScreen.TOOLS
                            },
                            onOpenGuide = { currentScreen = ActiveScreen.GUIDE },
                            onOpenSettings = { currentScreen = ActiveScreen.SETTINGS },
                            onAutoTriggerChanged = viewModel::onAutoTriggerChanged,
                            onPortInputChanged = viewModel::onPortInputChanged,
                            onTargetIpChanged = viewModel::onTargetIpInputChanged,
                            onTestWifiPort = viewModel::onTestWifiPortClicked,
                            onTriggerClick = viewModel::onManualTriggerClicked,
                            onRescanClick = { viewModel.scanForUsbDevices(allowAutoTrigger = false) },
                            onClearLogs = viewModel::clearLogs
                        )
                    }

                    ActiveScreen.TOOLS -> {
                        ToolsScreen(
                            state = state,
                            onBack = { currentScreen = ActiveScreen.HOME },
                            onRescanUsb = { viewModel.scanForUsbDevices(allowAutoTrigger = false) },
                            onStartShizuku = viewModel::onStartShizukuClicked,
                            onGrantPackageChanged = viewModel::onGrantPackageChanged,
                            onSelectPermission = viewModel::onSelectPermission,
                            onGrantPermission = viewModel::onGrantPermissionClicked,
                            onPickApkClick = {
                                apkPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.android.package-archive",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            onRebootConfirmed = viewModel::onRebootConfirmed
                        )
                    }

                    ActiveScreen.GUIDE -> {
                        GuideScreen(
                            onBack = { currentScreen = ActiveScreen.HOME }
                        )
                    }

                    ActiveScreen.SETTINGS -> {
                        SettingsScreen(
                            state = state,
                            onBack = { currentScreen = ActiveScreen.HOME },
                            onSelectLanguage = { lang ->
                                if (lang != state.languageCode) {
                                    viewModel.onLanguageChanged(lang)
                                    recreate()
                                }
                            },
                            onResetRsaKey = viewModel::onResetRsaKey,
                            onCheckUpdates = viewModel::checkForUpdates
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun registerUsbReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            this,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        if (launchIntent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            val device = IntentCompat.getParcelableExtra(
                launchIntent,
                UsbManager.EXTRA_DEVICE,
                UsbDevice::class.java
            )
            viewModel.onUsbDeviceAttached(device)
        } else {
            viewModel.scanForUsbDevices(allowAutoTrigger = viewModel.uiState.value.autoTrigger)
        }
    }

    private fun requestUsbPermission(device: UsbDevice) {
        val permissionIntent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(packageName)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            REQ_CODE_USB_PERMISSION,
            permissionIntent,
            flags
        )
        usbManager.requestPermission(device, pendingIntent)
    }
}
