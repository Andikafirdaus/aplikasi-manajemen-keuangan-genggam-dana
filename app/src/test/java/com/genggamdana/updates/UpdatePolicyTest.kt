package com.genggamdana.updates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class UpdatePolicyTest {
    private val validHash = "a".repeat(64)
    private val otherHash = "b".repeat(64)
    private val validSigner = "1".repeat(64)
    private val otherSigner = "2".repeat(64)
    private val sampleMetadata = UpdateMetadata(2L, "1.1.0", "genggam-dana-v1.1.0.apk", validHash)
    private val updateJsonAsset = ReleaseAsset(
        "update.json",
        "https://github.com/Andikafirdaus/Genggam-Dana-App/releases/download/v1.1.0/update.json",
        256L
    )
    private val apkAsset = ReleaseAsset(
        "genggam-dana-v1.1.0.apk",
        "https://github.com/Andikafirdaus/Genggam-Dana-App/releases/download/v1.1.0/genggam-dana-v1.1.0.apk",
        15_000_000L
    )

    private fun fakeSource(
        latestResult: suspend () -> StableRelease?,
        metadataResult: suspend (ReleaseAsset) -> UpdateMetadata = { sampleMetadata }
    ): ReleaseSource = object : ReleaseSource {
        override suspend fun latest(): StableRelease? = latestResult()
        override suspend fun metadata(asset: ReleaseAsset): UpdateMetadata = metadataResult(asset)
    }

    @Test
    fun check_returnsAvailableUpdate_whenNewerStableReleaseExists() = runTest {
        val source = fakeSource({ StableRelease(true, listOf(updateJsonAsset, apkAsset)) })
        val result = UpdateChecker(source).check(installedCode = 1L)
        assertNotNull(result)
        assertEquals(sampleMetadata, result?.metadata)
        assertEquals(apkAsset, result?.apk)
    }

    @Test
    fun check_returnsNull_whenInstalledVersionIsSameOrNewer() = runTest {
        val source = fakeSource({ StableRelease(true, listOf(updateJsonAsset, apkAsset)) })
        assertNull(UpdateChecker(source).check(installedCode = 2L))
        assertNull(UpdateChecker(source).check(installedCode = 3L))
    }

    @Test
    fun check_returnsNull_whenReleaseIsNotStableOrMissing() = runTest {
        val prereleaseSource = fakeSource({ StableRelease(false, listOf(updateJsonAsset, apkAsset)) })
        val noReleaseSource = fakeSource({ null })
        assertNull(UpdateChecker(prereleaseSource).check(installedCode = 1L))
        assertNull(UpdateChecker(noReleaseSource).check(installedCode = 1L))
    }

    @Test
    fun check_returnsNull_whenConnectionFails() = runTest {
        val failingSource = fakeSource({ throw IOException("Network unreachable") })
        assertNull(UpdateChecker(failingSource).check(installedCode = 1L))
    }

    @Test
    fun check_rethrowsCancellation() = runTest {
        val cancelledSource = fakeSource({ throw CancellationException("cancelled") })
        var caught = false
        try {
            UpdateChecker(cancelledSource).check(installedCode = 1L)
        } catch (_: CancellationException) {
            caught = true
        }
        assertEquals(true, caught)
    }

    @Test
    fun verifyApkIdentity_succeeds_whenAllChecksMatch() {
        val installed = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        val archive = ApkIdentity("com.genggamdana", 2L, setOf(validSigner))
        verifyApkIdentity(sampleMetadata, validHash.uppercase(), installed, archive)
    }

    @Test
    fun verifyApkIdentity_fails_whenSha256Mismatches() {
        val installed = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        val archive = ApkIdentity("com.genggamdana", 2L, setOf(validSigner))
        assertThrows(IllegalArgumentException::class.java) {
            verifyApkIdentity(sampleMetadata, otherHash, installed, archive)
        }
    }

    @Test
    fun verifyApkIdentity_fails_whenPackageMismatches() {
        val installed = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        val archive = ApkIdentity("com.evil.clone", 2L, setOf(validSigner))
        assertThrows(IllegalArgumentException::class.java) {
            verifyApkIdentity(sampleMetadata, validHash, installed, archive)
        }
    }

    @Test
    fun verifyApkIdentity_fails_whenVersionCodeMismatchesOrDowngrades() {
        val installed = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        val wrongCodeArchive = ApkIdentity("com.genggamdana", 3L, setOf(validSigner))
        val sameCodeArchive = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        assertThrows(IllegalArgumentException::class.java) {
            verifyApkIdentity(sampleMetadata, validHash, installed, wrongCodeArchive)
        }
        assertThrows(IllegalArgumentException::class.java) {
            verifyApkIdentity(sampleMetadata, validHash, installed, sameCodeArchive)
        }
    }

    @Test
    fun verifyApkIdentity_fails_whenSignerMismatches() {
        val installed = ApkIdentity("com.genggamdana", 1L, setOf(validSigner))
        val wrongSignerArchive = ApkIdentity("com.genggamdana", 2L, setOf(otherSigner))
        assertThrows(IllegalArgumentException::class.java) {
            verifyApkIdentity(sampleMetadata, validHash, installed, wrongSignerArchive)
        }
    }

    @Test
    fun metadata_rejectsInvalidApkNameOrSha256() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdateMetadata(2L, "1.1.0", "../evil.apk", validHash)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UpdateMetadata(2L, "1.1.0", "app.apk", "not-a-sha256")
        }
    }

    @Test
    fun check_returnsNull_whenApkAssetMissingOrTooLarge() = runTest {
        val missingApk = fakeSource(
            latestResult = { StableRelease(true, listOf(updateJsonAsset)) },
            metadataResult = { sampleMetadata }
        )
        assertNull(UpdateChecker(missingApk).check(installedCode = 1L))

        val hugeApk = fakeSource(
            latestResult = {
                StableRelease(
                    true,
                    listOf(
                        updateJsonAsset,
                        ReleaseAsset("genggam-dana-v1.1.0.apk", "https://example.com/huge.apk", MAX_APK_BYTES + 1L)
                    )
                )
            },
            metadataResult = { sampleMetadata }
        )
        assertNull(UpdateChecker(hugeApk).check(installedCode = 1L))
    }

    @Test
    fun check_returnsNull_whenMetadataFailsToParse() = runTest {
        val badMetadata = fakeSource(
            latestResult = { StableRelease(true, listOf(updateJsonAsset, apkAsset)) },
            metadataResult = { throw IllegalStateException("bad json") }
        )
        assertNull(UpdateChecker(badMetadata).check(installedCode = 1L))
    }

    @Test
    fun checkResult_distinguishesAvailableUpToDateAndConnectionFailed() = runTest {
        val availableSource = fakeSource({ StableRelease(true, listOf(updateJsonAsset, apkAsset)) })
        val failingSource = fakeSource({ throw IOException("offline") })

        assertEquals(
            UpdateCheckResult.Available(AvailableUpdate(sampleMetadata, apkAsset)),
            UpdateChecker(availableSource).checkResult(installedCode = 1L)
        )
        assertEquals(
            UpdateCheckResult.UpToDate,
            UpdateChecker(availableSource).checkResult(installedCode = 2L)
        )
        assertEquals(
            UpdateCheckResult.ConnectionFailed,
            UpdateChecker(failingSource).checkResult(installedCode = 1L)
        )
    }

    @Test
    fun uiState_reopensPopupAfterDismissAndShowsManualNoticesOnlyForManualChecks() {
        val update = AvailableUpdate(sampleMetadata, apkAsset)
        val afterStartup = UpdateUiState().checked(UpdateCheckResult.Available(update), manual = false)
        assertEquals(update, afterStartup.available)
        assertNull(afterStartup.notice)

        // Simulating user tapping "Nanti"
        val dismissed = UpdateUiState()
        assertNull(dismissed.available)

        // Manual check from Profile reopens popup
        val reopened = dismissed.copy(checking = true, manualChecking = true)
            .checked(UpdateCheckResult.Available(update), manual = true)
        assertEquals(update, reopened.available)
        assertNull(reopened.notice)

        // Manual check when up to date
        val upToDate = dismissed.copy(checking = true, manualChecking = true)
            .checked(UpdateCheckResult.UpToDate, manual = true)
        assertNull(upToDate.available)
        assertEquals(UpdateCheckNotice.UpToDate, upToDate.notice)

        // Manual check when connection fails
        val manualFailed = dismissed.copy(checking = true, manualChecking = true)
            .checked(UpdateCheckResult.ConnectionFailed, manual = true)
        assertNull(manualFailed.available)
        assertEquals(UpdateCheckNotice.Failed, manualFailed.notice)

        // Automatic startup check when connection fails stays silent
        val autoFailed = UpdateUiState(checking = true)
            .checked(UpdateCheckResult.ConnectionFailed, manual = false)
        assertNull(autoFailed.available)
        assertNull(autoFailed.notice)
    }
}
