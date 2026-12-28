package com.muzrc.porttriggermy.ui.screens

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbDevice
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.porttriggermy.R
import com.muzrc.porttriggermy.core.adb.AdbKeyManager
import com.muzrc.porttriggermy.core.adb.AdbTriggerResult
import com.muzrc.porttriggermy.core.adb.AdbUsbTarget
import com.muzrc.porttriggermy.core.adb.UsbAdbClient
import com.muzrc.porttriggermy.core.locale.LocaleHelper
import com.muzrc.porttriggermy.core.prefs.AppPreferences
import com.muzrc.porttriggermy.core.updater.UpdateCheckResult
import com.muzrc.porttriggermy.core.updater.UpdateChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TriggerPhase {
    IDLE,
    DETECTED,
    WAITING_PERMISSION,
    CONNECTING,
    SUCCESS,
    ERROR
}

data class HomeUiState(
    val phase: TriggerPhase = TriggerPhase.IDLE,
    val detectedTarget: AdbUsbTarget? = null,
    val autoTrigger: Boolean = true,
    val portInput: String = AppPreferences.DEFAULT_PORT.toString(),
    val validPort: Int = AppPreferences.DEFAULT_PORT,
    val isPortError: Boolean = false,
    val isBusy: Boolean = false,
    val successPort: Int = AppPreferences.DEFAULT_PORT,
    val errorMessage: String = "",
    val logs: List<String> = emptyList(),
    val languageCode: String = AppPreferences.LANG_SYSTEM,
    val rsaFingerprint: String? = null,
    val isCheckingUpdate: Boolean = false,
    val updateResult: UpdateCheckResult? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val keyManager = AdbKeyManager(application)

    private val _uiState = MutableStateFlow(
        HomeUiState(
            autoTrigger = prefs.autoTrigger,
            portInput = prefs.targetPort.toString(),
            validPort = prefs.targetPort,
            languageCode = prefs.languageCode,
            rsaFingerprint = keyManager.getFingerprint()
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var triggerJob: Job? = null
    private var pendingPermissionCallback: ((UsbDevice) -> Unit)? = null
    private var lastAutoTriggeredDeviceId: Int? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun localizedContext(): Context = LocaleHelper.wrapContext(getApplication())

    private fun createClient(): UsbAdbClient = UsbAdbClient(localizedContext(), keyManager)

    fun setUsbPermissionRequester(requester: (UsbDevice) -> Unit) {
        pendingPermissionCallback = requester
    }

    fun scanForUsbDevices(allowAutoTrigger: Boolean = false) {
        if (_uiState.value.isBusy) return

        val ctx = localizedContext()
        val client = createClient()
        appendLog(ctx.getString(R.string.log_scan_start))

        val target = client.findAdbDevice()
        if (target == null) {
            appendLog(ctx.getString(R.string.log_no_adb_device))
            lastAutoTriggeredDeviceId = null
            _uiState.update { state ->
                state.copy(
                    detectedTarget = null,
                    phase = if (state.phase == TriggerPhase.SUCCESS) TriggerPhase.SUCCESS else TriggerPhase.IDLE,
                    errorMessage = ""
                )
            }
            return
        }

        handleTargetFound(target, allowAutoTrigger)
    }

    fun onUsbDeviceAttached(device: UsbDevice?) {
        if (_uiState.value.isBusy) return

        val client = createClient()
        val target = if (device != null) {
            client.inspectDeviceForAdb(device) ?: client.findAdbDevice()
        } else {
            client.findAdbDevice()
        }

        if (target != null) {
            lastAutoTriggeredDeviceId = null
            handleTargetFound(target, allowAutoTrigger = _uiState.value.autoTrigger)
        } else {
            scanForUsbDevices(allowAutoTrigger = _uiState.value.autoTrigger)
        }
    }

    fun onUsbDeviceDetached(device: UsbDevice?) {
        val currentTarget = _uiState.value.detectedTarget
        if (device == null || currentTarget == null || currentTarget.device.deviceId == device.deviceId) {
            lastAutoTriggeredDeviceId = null
            _uiState.update { state ->
                // Kekalkan kad HIJAU jika tcpip baru sahaja berjaya (adbd restart memang putuskan USB sebentar)
                if (state.phase == TriggerPhase.SUCCESS) {
                    state.copy(detectedTarget = null)
                } else if (!state.isBusy) {
                    state.copy(
                        detectedTarget = null,
                        phase = TriggerPhase.IDLE,
                        errorMessage = ""
                    )
                } else {
                    state
                }
            }
        }
    }

    fun onUsbPermissionResult(device: UsbDevice?, granted: Boolean) {
        val ctx = localizedContext()
        val client = createClient()

        if (!granted) {
            val msg = ctx.getString(R.string.log_usb_perm_denied)
            appendLog(msg)
            _uiState.update {
                it.copy(
                    phase = TriggerPhase.ERROR,
                    errorMessage = msg,
                    isBusy = false
                )
            }
            return
        }

        val target = (device?.let { client.inspectDeviceForAdb(it) })
            ?: _uiState.value.detectedTarget
            ?: client.findAdbDevice()

        if (target == null) {
            val msg = ctx.getString(R.string.log_no_adb_device)
            appendLog(msg)
            _uiState.update {
                it.copy(
                    phase = TriggerPhase.IDLE,
                    detectedTarget = null,
                    isBusy = false
                )
            }
            return
        }

        executeTrigger(target)
    }

    fun onManualTriggerClicked() {
        if (_uiState.value.isBusy) return
        if (_uiState.value.isPortError) return

        val ctx = localizedContext()
        val client = createClient()
        val target = _uiState.value.detectedTarget ?: client.findAdbDevice()

        if (target == null) {
            appendLog(ctx.getString(R.string.log_no_adb_device))
            _uiState.update {
                it.copy(
                    detectedTarget = null,
                    phase = TriggerPhase.IDLE,
                    errorMessage = ""
                )
            }
            return
        }

        _uiState.update { it.copy(detectedTarget = target) }
        requestPermissionOrExecute(target)
    }

    fun onAutoTriggerChanged(enabled: Boolean) {
        prefs.autoTrigger = enabled
        _uiState.update { it.copy(autoTrigger = enabled) }
    }

    fun onPortInputChanged(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(5)
        val parsed = digitsOnly.toIntOrNull()
        val valid = parsed != null && parsed in AppPreferences.MIN_PORT..AppPreferences.MAX_PORT

        if (valid && parsed != null) {
            prefs.targetPort = parsed
        }

        _uiState.update {
            it.copy(
                portInput = digitsOnly,
                validPort = if (valid && parsed != null) parsed else it.validPort,
                isPortError = !valid
            )
        }
    }

    fun onLanguageChanged(langCode: String) {
        prefs.languageCode = langCode
        _uiState.update { it.copy(languageCode = langCode) }
    }

    fun onResetRsaKey() {
        keyManager.resetKey()
        _uiState.update { it.copy(rsaFingerprint = null) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun checkForUpdates() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateResult = null) }
            val result = UpdateChecker.checkForUpdate()
            _uiState.update {
                it.copy(
                    isCheckingUpdate = false,
                    updateResult = result
                )
            }
        }
    }

    private fun handleTargetFound(target: AdbUsbTarget, allowAutoTrigger: Boolean) {
        val ctx = localizedContext()
        appendLog(
            ctx.getString(
                R.string.log_device_found,
                target.displayName,
                target.device.vendorId,
                target.device.productId
            )
        )

        _uiState.update {
            it.copy(
                detectedTarget = target,
                phase = TriggerPhase.DETECTED,
                errorMessage = ""
            )
        }

        val shouldAutoRun = allowAutoTrigger &&
            !_uiState.value.isPortError &&
            lastAutoTriggeredDeviceId != target.device.deviceId

        if (shouldAutoRun) {
            lastAutoTriggeredDeviceId = target.device.deviceId
            requestPermissionOrExecute(target)
        }
    }

    private fun requestPermissionOrExecute(target: AdbUsbTarget) {
        val ctx = localizedContext()
        val client = createClient()

        if (client.hasPermission(target.device)) {
            executeTrigger(target)
        } else {
            appendLog(ctx.getString(R.string.log_request_usb_perm))
            _uiState.update {
                it.copy(
                    detectedTarget = target,
                    phase = TriggerPhase.WAITING_PERMISSION,
                    errorMessage = ""
                )
            }
            pendingPermissionCallback?.invoke(target.device)
        }
    }

    private fun executeTrigger(target: AdbUsbTarget) {
        val port = _uiState.value.validPort
        val client = createClient()

        triggerJob?.cancel()
        triggerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    detectedTarget = target,
                    phase = TriggerPhase.CONNECTING,
                    isBusy = true,
                    errorMessage = ""
                )
            }

            val result = client.triggerTcpIp(
                target = target,
                port = port,
                onLog = { line -> appendLog(line) }
            )

            val fingerprint = keyManager.getFingerprint()

            when (result) {
                is AdbTriggerResult.Success -> {
                    vibrateSuccess()
                    _uiState.update {
                        it.copy(
                            phase = TriggerPhase.SUCCESS,
                            successPort = result.port,
                            isBusy = false,
                            errorMessage = "",
                            rsaFingerprint = fingerprint
                        )
                    }
                }

                is AdbTriggerResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            phase = TriggerPhase.ERROR,
                            errorMessage = result.reason,
                            isBusy = false,
                            rsaFingerprint = fingerprint
                        )
                    }
                }
            }
        }
    }

    private fun appendLog(message: String) {
        val stamp = timeFormat.format(Date())
        val formatted = "[$stamp] $message"
        _uiState.update { state ->
            val updated = (state.logs + formatted).takeLast(80)
            state.copy(logs = updated)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateSuccess() {
        runCatching {
            val app = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(120L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
