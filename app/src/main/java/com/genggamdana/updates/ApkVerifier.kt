package com.genggamdana.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

object ApkVerifier {

    fun installedIdentity(context: Context): ApkIdentity {
        val pm = context.packageManager
        val pkgName = context.packageName
        val info = getInstalledPackageInfo(pm, pkgName)
        return ApkIdentity(
            packageName = info.packageName,
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            signers = extractSignerHashes(info)
        )
    }

    fun archiveIdentity(context: Context, apkFile: File): ApkIdentity {
        val pm = context.packageManager
        val info = getArchivePackageInfo(pm, apkFile)
            ?: throw IllegalArgumentException("File APK tidak valid atau tidak dapat dibaca.")
        return ApkIdentity(
            packageName = info.packageName,
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            signers = extractSignerHashes(info)
        )
    }

    fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyDownloadedApk(context: Context, metadata: UpdateMetadata, apkFile: File) {
        val actualHash = sha256File(apkFile)
        val installed = installedIdentity(context)
        val archive = archiveIdentity(context, apkFile)
        verifyApkIdentity(
            metadata = metadata,
            hash = actualHash,
            installed = installed,
            archive = archive
        )
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfo(pm: PackageManager, pkgName: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                pkgName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(pm: PackageManager, apkFile: File): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerHashes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                // Compare current signers, not historical keys from a rotation lineage.
                signingInfo.apkContentsSigners
            } else {
                emptyArray()
            }
        } else {
            info.signatures ?: emptyArray()
        }
        return signatures.map { sha256(it.toByteArray()) }.toSet()
    }
}
