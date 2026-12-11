package com.genggamdana.data.onboarding

interface OnboardingRepository {
    suspend fun isCompleted(uid: String): Boolean
    /** Returns only after the server transaction commits, or an existing completed profile is confirmed. */
    suspend fun complete(uid: String, submission: OnboardingSubmission)
}
