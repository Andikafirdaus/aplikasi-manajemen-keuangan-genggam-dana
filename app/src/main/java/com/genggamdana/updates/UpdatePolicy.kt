package com.genggamdana.updates

import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

const val DISTRIBUTION_REPO = "Andikafirdaus/aplikasi-manajemen-keuangan-genggam-dana"

data class UpdateMetadata(
    val versionCode: Long,
    val versionName: String,
    val apkName: String,
    val sha256: String
) {
    init {
        require(versionCode > 0 && versionName.isNotBlank() && versionName.length <= 100)
        require(apkName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk")))
        require(sha256.matches(Regex("[a-fA-F0-9]{64}")))
    }
}

data class ReleaseAsset(val name: String, val url: String, val size: Long)
data class StableRelease(val stable: Boolean, val assets: List<ReleaseAsset>)
data class AvailableUpdate(val metadata: UpdateMetadata, val apk: ReleaseAsset)

interface ReleaseSource {
    suspend fun latest(): StableRelease?
    suspend fun metadata(asset: ReleaseAsset): UpdateMetadata
}

sealed interface UpdateCheckResult {
    data class Available(val update: AvailableUpdate) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object ConnectionFailed : UpdateCheckResult
}

class UpdateChecker(private val source: ReleaseSource) {
    suspend fun checkResult(installedCode: Long): UpdateCheckResult = try {
        val release = source.latest()
        if (release == null || !release.stable) UpdateCheckResult.UpToDate else {
            val asset = release.assets.single { it.name == "update.json" }
            val metadata = source.metadata(asset)
            if (metadata.versionCode <= installedCode) UpdateCheckResult.UpToDate else {
                val apk = release.assets.single { it.name == metadata.apkName }
                require(apk.size in 1..MAX_APK_BYTES)
                UpdateCheckResult.Available(AvailableUpdate(metadata, apk))
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        UpdateCheckResult.ConnectionFailed
    }

    suspend fun check(installedCode: Long): AvailableUpdate? =
        (checkResult(installedCode) as? UpdateCheckResult.Available)?.update
}

const val MAX_APK_BYTES = 512L * 1024 * 1024

data class ApkIdentity(val packageName: String, val versionCode: Long, val signers: Set<String>)

fun verifyApkIdentity(metadata: UpdateMetadata, hash: String, installed: ApkIdentity, archive: ApkIdentity) {
    require(hash.equals(metadata.sha256, ignoreCase = true)) { "SHA-256 APK tidak cocok." }
    require(installed.packageName == "com.genggamdana" && archive.packageName == installed.packageName) {
        "Package APK bukan com.genggamdana."
    }
    require(archive.versionCode == metadata.versionCode && archive.versionCode > installed.versionCode) {
        "VersionCode APK tidak cocok atau bukan versi lebih baru."
    }
    require(installed.signers.isNotEmpty() && archive.signers == installed.signers) {
        "Sertifikat penandatangan APK tidak cocok."
    }
}

fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { "%02x".format(it) }
