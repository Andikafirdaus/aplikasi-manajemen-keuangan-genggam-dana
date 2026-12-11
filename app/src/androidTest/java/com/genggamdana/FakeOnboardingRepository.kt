package com.genggamdana

import com.genggamdana.data.onboarding.OnboardingRepository
import com.genggamdana.data.onboarding.OnboardingSubmission
import kotlinx.coroutines.CompletableDeferred

internal class FakeOnboardingRepository(var completed: Boolean = true) : OnboardingRepository {
    var checkFailure = false
    var saveFailure = false
    var checkGate: CompletableDeferred<Unit>? = null
    var saveGate: CompletableDeferred<Unit>? = null
    val checkedUids = mutableListOf<String>()
    val saved = mutableMapOf<String, OnboardingSubmission>()
    var saves = 0
    override suspend fun isCompleted(uid: String): Boolean {
        checkedUids += uid
        checkGate?.await()
        check(!checkFailure)
        return completed || uid in saved
    }
    override suspend fun complete(uid: String, submission: OnboardingSubmission) {
        saves++
        saveGate?.await()
        check(!saveFailure)
        if (uid !in saved) saved[uid] = submission
    }
}
