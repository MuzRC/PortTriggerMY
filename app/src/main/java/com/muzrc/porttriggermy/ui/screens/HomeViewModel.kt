package com.muzrc.porttriggermy.ui.screens

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.porttriggermy.R
import com.muzrc.porttriggermy.core.adb.AdbCommandResult
import com.muzrc.porttriggermy.core.adb.AdbKeyManager
import com.muzrc.porttriggermy.core.adb.AdbTriggerResult
import com.muzrc.porttriggermy.core.adb.AdbUsbTarget
import com.muzrc.porttriggermy.core.adb.RebootMode
import com.muzrc.porttriggermy.core.adb.UsbAdbClient
import com.muzrc.porttriggermy.core.locale.LocaleHelper
import com.muzrc.porttriggermy.core.network.TcpPingResult
import com.muzrc.porttriggermy.core.network.TcpPortTester
import com.muzrc.porttriggermy.core.prefs.AppPreferences
import com.muzrc.porttriggermy.core.updater.UpdateCheckResult
import com.muzrc.porttriggermy.core.updater.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

data class ApkInstallProgress(
    val fileName: String,
    val bytesSent: Long,
    val totalBytes: Long,
    val installing: Boolean
)

data class ToolFeedback(
    val isSuccess: Boolean,
    val message: String
)

private sealed class PendingUsbAction {
    data object TriggerTcpIp : PendingUsbAction()
    data object StartShizuku : PendingUsbAction()
    data class GrantPermission(val packageName: String, val permission: String) : PendingUsbAction()
    data class InstallApk(val uri: Uri) : PendingUsbAction()
    data class Reboot(val mode: RebootMode) : PendingUsbAction()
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
    val targetIpInput: String = "",
    val isTestingWifi: Boolean = false,
    val wifiPingResult: TcpPingResult? = null,
    val errorMessage: String = "",
    val logs: List<String> = emptyList(),
    val languageCode: String = AppPreferences.LANG_SYSTEM,
    val rsaFingerprint: String? = null,
    val isCheckingUpdate: Boolean = false,
    val updateResult: UpdateCheckResult? = null,
    // State Alatan OTG (Fasa 5)
    val isToolRunning: Boolean = false,
    val toolFeedback: ToolFeedback? = null,
    val grantPackageInput: String = "",
    val selectedPermission: String = "android.permission.WRITE_SECURE_SETTINGS",
    val apkInstallProgress: ApkInstallProgress? = null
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

    private var activeJob: Job? = null
    private var wifiPingJob: Job? = null
    private var pendingPermissionCallback: ((UsbDevice) -> Unit)? = null
    private var pendingAction: PendingUsbAction? = null
    private var lastAutoTriggeredDeviceId: Int? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun localizedContext(): Context = LocaleHelper.wrapContext(getApplication())

    private fun createClient(): UsbAdbClient = UsbAdbClient(localizedContext(), keyManager)

    private fun isAnyUsbBusy(): Boolean = _uiState.value.isBusy || _uiState.value.isToolRunning

    fun setUsbPermissionRequester(requester: (UsbDevice) -> Unit) {
        pendingPermissionCallback = requester
    }

    fun scanForUsbDevices(allowAutoTrigger: Boolean = false) {
        if (isAnyUsbBusy()) return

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
        if (isAnyUsbBusy()) return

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
                if (state.phase == TriggerPhase.SUCCESS) {
                    state.copy(detectedTarget = null)
                } else if (!state.isBusy && !state.isToolRunning) {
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
        val actionToRun = pendingAction ?: PendingUsbAction.TriggerTcpIp
        pendingAction = null

        if (!granted) {
            val msg = ctx.getString(R.string.log_usb_perm_denied)
            appendLog(msg)
            _uiState.update {
                it.copy(
                    phase = TriggerPhase.ERROR,
                    errorMessage = msg,
                    isBusy = false,
                    isToolRunning = false,
                    toolFeedback = if (actionToRun != PendingUsbAction.TriggerTcpIp) {
                        ToolFeedback(isSuccess = false, message = msg)
                    } else {
                        it.toolFeedback
                    }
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
                    isBusy = false,
                    isToolRunning = false,
                    toolFeedback = if (actionToRun != PendingUsbAction.TriggerTcpIp) {
                        ToolFeedback(isSuccess = false, message = msg)
                    } else {
                        it.toolFeedback
                    }
                )
            }
            return
        }

        executeAction(target, actionToRun)
    }

    fun onManualTriggerClicked() {
        if (isAnyUsbBusy() || _uiState.value.isPortError) return
        val target = resolveOrReportMissingTarget(forTool = false) ?: return
        requestPermissionOrExecute(target, PendingUsbAction.TriggerTcpIp)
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

    fun onTargetIpInputChanged(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == '.' }.take(15)
        _uiState.update {
            it.copy(
                targetIpInput = cleaned,
                wifiPingResult = null
            )
        }
    }

    fun onTestWifiPortClicked() {
        val state = _uiState.value
        val host = state.targetIpInput.trim()
        if (host.isEmpty() || state.isTestingWifi) return

        val portToTest = if (state.phase == TriggerPhase.SUCCESS) state.successPort else state.validPort

        wifiPingJob?.cancel()
        wifiPingJob = viewModelScope.launch {
            _uiState.update { it.copy(isTestingWifi = true, wifiPingResult = null) }
            val result = TcpPortTester.testPort(host = host, port = portToTest)
            val ctx = localizedContext()
            when (result) {
                is TcpPingResult.Reachable -> {
                    vibrateSuccess()
                    appendLog(ctx.getString(R.string.wifi_ping_ok, result.port, result.host, result.latencyMs))
                }
                is TcpPingResult.Unreachable -> {
                    appendLog(ctx.getString(R.string.wifi_ping_fail, result.host, result.port, result.reason))
                }
            }
            _uiState.update {
                it.copy(
                    isTestingWifi = false,
                    wifiPingResult = result
                )
            }
        }
    }

    // =========================================================================
    // Tindakan Alatan OTG (Fasa 5)
    // =========================================================================

    fun onGrantPackageChanged(raw: String) {
        val cleaned = raw.filter { it.isLetterOrDigit() || it == '.' || it == '_' }.take(120)
        _uiState.update { it.copy(grantPackageInput = cleaned) }
    }

    fun onSelectPermission(permission: String) {
        _uiState.update { it.copy(selectedPermission = permission) }
    }

    fun onStartShizukuClicked() {
        if (isAnyUsbBusy()) return
        val target = resolveOrReportMissingTarget(forTool = true) ?: return
        requestPermissionOrExecute(target, PendingUsbAction.StartShizuku)
    }

    fun onGrantPermissionClicked() {
        if (isAnyUsbBusy()) return
        val pkg = _uiState.value.grantPackageInput.trim()
        val perm = _uiState.value.selectedPermission.trim()
        val ctx = localizedContext()

        if (pkg.isEmpty() || !pkg.contains(".")) {
            _uiState.update {
                it.copy(toolFeedback = ToolFeedback(isSuccess = false, message = ctx.getString(R.string.err_invalid_package)))
            }
            return
        }

        val target = resolveOrReportMissingTarget(forTool = true) ?: return
        requestPermissionOrExecute(target, PendingUsbAction.GrantPermission(pkg, perm))
    }

    fun onApkUriSelected(uri: Uri) {
        if (isAnyUsbBusy()) return
        val target = resolveOrReportMissingTarget(forTool = true) ?: return
        requestPermissionOrExecute(target, PendingUsbAction.InstallApk(uri))
    }

    fun onRebootConfirmed(mode: RebootMode) {
        if (isAnyUsbBusy()) return
        val target = resolveOrReportMissingTarget(forTool = true) ?: return
        requestPermissionOrExecute(target, PendingUsbAction.Reboot(mode))
    }

    fun clearToolFeedback() {
        _uiState.update { it.copy(toolFeedback = null) }
    }

    // =========================================================================
    // Tetapan & Kemas Kini
    // =========================================================================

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

    // =========================================================================
    // Logik Pelaksanaan USB Dalaman
    // =========================================================================

    private fun resolveOrReportMissingTarget(forTool: Boolean): AdbUsbTarget? {
        val ctx = localizedContext()
        val client = createClient()
        val target = _uiState.value.detectedTarget ?: client.findAdbDevice()

        if (target == null) {
            val msg = ctx.getString(R.string.log_no_adb_device)
            appendLog(msg)
            _uiState.update {
                it.copy(
                    detectedTarget = null,
                    phase = if (it.phase == TriggerPhase.SUCCESS) TriggerPhase.SUCCESS else TriggerPhase.IDLE,
                    toolFeedback = if (forTool) {
                        ToolFeedback(isSuccess = false, message = ctx.getString(R.string.tools_device_missing))
                    } else {
                        it.toolFeedback
                    }
                )
            }
            return null
        }

        _uiState.update { it.copy(detectedTarget = target) }
        return target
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
            requestPermissionOrExecute(target, PendingUsbAction.TriggerTcpIp)
        }
    }

    private fun requestPermissionOrExecute(target: AdbUsbTarget, action: PendingUsbAction) {
        val ctx = localizedContext()
        val client = createClient()

        if (client.hasPermission(target.device)) {
            executeAction(target, action)
        } else {
            pendingAction = action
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

    private fun executeAction(target: AdbUsbTarget, action: PendingUsbAction) {
        when (action) {
            PendingUsbAction.TriggerTcpIp -> executeTriggerTcpIp(target)
            PendingUsbAction.StartShizuku -> executeToolCommand(target) { client ->
                client.startShizuku(target = target, onLog = ::appendLog)
            }
            is PendingUsbAction.GrantPermission -> executeToolCommand(target) { client ->
                client.grantPermission(
                    target = target,
                    packageName = action.packageName,
                    permission = action.permission,
                    onLog = ::appendLog
                )
            }
            is PendingUsbAction.InstallApk -> executeInstallApk(target, action.uri)
            is PendingUsbAction.Reboot -> executeToolCommand(target) { client ->
                client.rebootDevice(target = target, mode = action.mode, onLog = ::appendLog)
            }
        }
    }

    private fun executeTriggerTcpIp(target: AdbUsbTarget) {
        val port = _uiState.value.validPort
        val client = createClient()

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    detectedTarget = target,
                    phase = TriggerPhase.CONNECTING,
                    isBusy = true,
                    errorMessage = "",
                    wifiPingResult = null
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
                            targetIpInput = result.targetIp ?: it.targetIpInput,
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

    private fun executeToolCommand(
        target: AdbUsbTarget,
        runner: suspend (UsbAdbClient) -> AdbCommandResult
    ) {
        val client = createClient()
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    detectedTarget = target,
                    isToolRunning = true,
                    toolFeedback = null,
                    apkInstallProgress = null
                )
            }

            val result = runner(client)
            val fingerprint = keyManager.getFingerprint()

            when (result) {
                is AdbCommandResult.Success -> {
                    vibrateSuccess()
                    _uiState.update {
                        it.copy(
                            isToolRunning = false,
                            toolFeedback = ToolFeedback(isSuccess = true, message = result.output),
                            rsaFingerprint = fingerprint
                        )
                    }
                }

                is AdbCommandResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isToolRunning = false,
                            toolFeedback = ToolFeedback(isSuccess = false, message = result.reason),
                            rsaFingerprint = fingerprint
                        )
                    }
                }
            }
        }
    }

    private fun executeInstallApk(target: AdbUsbTarget, uri: Uri) {
        val client = createClient()
        val app = getApplication<Application>()

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val (fileName, fileSize) = withContext(Dispatchers.IO) {
                queryApkMetadata(app, uri)
            }

            _uiState.update {
                it.copy(
                    detectedTarget = target,
                    isToolRunning = true,
                    toolFeedback = null,
                    apkInstallProgress = ApkInstallProgress(
                        fileName = fileName,
                        bytesSent = 0L,
                        totalBytes = fileSize,
                        installing = false
                    )
                )
            }

            val result = withContext(Dispatchers.IO) {
                val inputStream = app.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    AdbCommandResult.Failure("Tidak dapat membaca fail APK yang dipilih.")
                } else {
                    inputStream.use { stream ->
                        client.installApk(
                            target = target,
                            apkFileName = fileName,
                            apkStream = stream,
                            totalBytes = fileSize,
                            onProgress = { sent, total, installing ->
                                _uiState.update { state ->
                                    state.copy(
                                        apkInstallProgress = ApkInstallProgress(
                                            fileName = fileName,
                                            bytesSent = sent,
                                            totalBytes = total,
                                            installing = installing
                                        )
                                    )
                                }
                            },
                            onLog = ::appendLog
                        )
                    }
                }
            }

            val fingerprint = keyManager.getFingerprint()
            when (result) {
                is AdbCommandResult.Success -> {
                    vibrateSuccess()
                    _uiState.update {
                        it.copy(
                            isToolRunning = false,
                            apkInstallProgress = null,
                            toolFeedback = ToolFeedback(isSuccess = true, message = result.output),
                            rsaFingerprint = fingerprint
                        )
                    }
                }

                is AdbCommandResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isToolRunning = false,
                            apkInstallProgress = null,
                            toolFeedback = ToolFeedback(isSuccess = false, message = result.reason),
                            rsaFingerprint = fingerprint
                        )
                    }
                }
            }
        }
    }

    private fun queryApkMetadata(context: Context, uri: Uri): Pair<String, Long> {
        var name = "app.apk"
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val candidate = cursor.getString(nameIdx)
                        if (!candidate.isNullOrBlank()) name = candidate
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }

    private fun appendLog(message: String) {
        val stamp = timeFormat.format(Date())
        val formatted = "[$stamp] $message"
        _uiState.update { state ->
            val updated = (state.logs + formatted).takeLast(100)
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
