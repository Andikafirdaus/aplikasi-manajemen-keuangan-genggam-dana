package com.genggamdana.updates

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UpdateUiState(
    val available: AvailableUpdate? = null,
    val busy: Boolean = false,
    val percent: Int = 0,
    val verifying: Boolean = false,
    val ready: File? = null,
    val error: String? = null,
    val checking: Boolean = false,
    val manualChecking: Boolean = false,
    val notice: UpdateCheckNotice? = null
)

enum class UpdateCheckNotice { UpToDate, Failed }

internal fun UpdateUiState.checked(result: UpdateCheckResult, manual: Boolean): UpdateUiState =
    copy(
        available = (result as? UpdateCheckResult.Available)?.update,
        checking = false,
        manualChecking = false,
        error = null,
        ready = null,
        notice = if (!manual) null else when (result) {
            UpdateCheckResult.UpToDate -> UpdateCheckNotice.UpToDate
            UpdateCheckResult.ConnectionFailed -> UpdateCheckNotice.Failed
            is UpdateCheckResult.Available -> null
        }
    )

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val client = GitHubReleaseClient()
    private val mutableState = MutableStateFlow(UpdateUiState())
    val state = mutableState.asStateFlow()
    private var downloadJob: Job? = null
    private val target = File(application.cacheDir, "updates/update.apk")

    init {
        automaticCheck()
    }

    private fun automaticCheck() {
        val current = mutableState.value
        if (current.busy || current.checking) return
        mutableState.value = current.copy(checking = true)
        launchCheck(clearCache = true) { result ->
            mutableState.value = mutableState.value.checked(result, manual = mutableState.value.manualChecking)
        }
    }

    fun checkForUpdate() {
        val current = mutableState.value
        if (current.busy || current.ready != null) return
        if (current.checking) {
            mutableState.value = current.copy(manualChecking = true, notice = null)
            return
        }
        mutableState.value = current.copy(checking = true, manualChecking = true, notice = null)
        launchCheck(clearCache = false) { result ->
            mutableState.value = mutableState.value.checked(result, manual = true)
        }
    }

    private fun launchCheck(clearCache: Boolean, onCompleted: (UpdateCheckResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    if (clearCache) target.parentFile?.listFiles()?.forEach { it.delete() }
                    val app = getApplication<Application>()
                    UpdateChecker(client).checkResult(ApkVerifier.installedIdentity(app).versionCode)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    UpdateCheckResult.ConnectionFailed
                }
            }
            onCompleted(result)
        }
    }

    fun dismiss() {
        if (!mutableState.value.busy) mutableState.value = UpdateUiState()
    }

    fun cancelDownload() {
        val job = downloadJob ?: return
        job.cancel()
        viewModelScope.launch {
            job.join()
            downloadJob = null
            target.delete()
            mutableState.value = UpdateUiState(available = mutableState.value.available)
        }
    }

    fun permissionDenied() {
        mutableState.value = mutableState.value.copy(error = "Izin pemasangan belum diberikan. Aktifkan izin lalu coba lagi.")
    }

    fun clearError() { mutableState.value = mutableState.value.copy(error = null) }

    fun download() {
        val update = mutableState.value.available ?: return
        if (mutableState.value.busy) return
        mutableState.value = UpdateUiState(available = update, busy = true)
        downloadJob = viewModelScope.launch {
            try {
                client.download(update.apk, target) { percent ->
                    mutableState.value = mutableState.value.copy(percent = percent)
                }
                mutableState.value = mutableState.value.copy(verifying = true)
                withContext(Dispatchers.IO) {
                    ApkVerifier.verifyDownloadedApk(getApplication(), update.metadata, target)
                }
                mutableState.value = mutableState.value.copy(busy = false, ready = target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                target.delete()
                mutableState.value = UpdateUiState(available = update,
                    error = "APK tidak dipasang. ${e.message ?: "Unduhan atau verifikasi gagal."}")
            }
        }
    }

    // Revalidate immediately before handing the private cached file to Android.
    suspend fun verifyForInstaller(file: File) = withContext(Dispatchers.IO) {
        val update = mutableState.value.available ?: error("Update tidak tersedia")
        ApkVerifier.verifyDownloadedApk(getApplication(), update.metadata, file)
    }

    fun installerOpened() { mutableState.value = UpdateUiState() }

    fun installerFailed() {
        target.delete()
        mutableState.value = mutableState.value.copy(ready = null,
            error = "Pemasang Android tidak dapat dibuka atau verifikasi gagal. Silakan coba lagi.")
    }

    fun dismissError() {
        mutableState.value = UpdateUiState()
    }
}
