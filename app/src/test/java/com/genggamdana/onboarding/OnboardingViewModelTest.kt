package com.genggamdana.onboarding

import com.genggamdana.data.onboarding.*
import com.genggamdana.ui.onboarding.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private class FakeRepository : OnboardingRepository {
        var completed = false
        var failCheck = false
        var failSave = false
        var gate: CompletableDeferred<Unit>? = null
        var calls = 0
        val profiles = mutableMapOf<String, OnboardingSubmission>()
        override suspend fun isCompleted(uid: String): Boolean {
            gate?.await()
            check(!failCheck)
            return completed || uid in profiles
        }
        override suspend fun complete(uid: String, submission: OnboardingSubmission) {
            calls++
            gate?.await()
            check(!failSave)
            if (uid !in profiles) profiles[uid] = submission
        }
    }
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun newAndExistingUsersAreRoutedAfterCheck() = runTest(dispatcher) {
        for (complete in listOf(false, true)) {
            val repo = FakeRepository().apply { completed = complete }
            val vm = OnboardingViewModel(repo)
            vm.bind("uid")
            assertEquals(OnboardingPhase.Checking, vm.state.value.phase)
            advanceUntilIdle()
            assertEquals(if (complete) OnboardingPhase.Complete else OnboardingPhase.Editing, vm.state.value.phase)
        }
    }

    @Test fun checkFailureIsNotNewUserAndCanRetry() = runTest(dispatcher) {
        val repo = FakeRepository().apply { failCheck = true }
        val vm = OnboardingViewModel(repo)
        vm.bind("uid")
        advanceUntilIdle()
        assertEquals(OnboardingPhase.CheckError, vm.state.value.phase)
        repo.failCheck = false
        vm.retry()
        advanceUntilIdle()
        assertEquals(OnboardingPhase.Editing, vm.state.value.phase)
    }

    @Test fun stepsValidationCashAndMultipleSelections() = runTest(dispatcher) {
        val vm = OnboardingViewModel(FakeRepository())
        vm.bind("uid")
        advanceUntilIdle()
        vm.next()
        assertEquals(OnboardingError.InvalidName, vm.state.value.error)
        vm.name("Nama")
        vm.next()
        vm.toggle("bri"); vm.toggle("bca"); vm.toggle("gopay"); vm.toggle("cash")
        assertEquals(setOf("cash", "bri", "bca", "gopay"), vm.state.value.draft.selected)
        vm.next()
        vm.balance("bri", "-1"); vm.next()
        assertEquals(3, vm.state.value.step)
        vm.balance("bri", "100"); vm.next()
        assertEquals(4, vm.state.value.step)
        vm.back()
        assertEquals(3, vm.state.value.step)
    }

    @Test fun duplicateSaveBlockedAndFailureCanRetry() = runTest(dispatcher) {
        val repo = FakeRepository()
        val vm = OnboardingViewModel(repo)
        vm.bind("uid", "Nama"); advanceUntilIdle()
        repeat(3) { vm.next() }
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate; repo.failSave = true
        vm.save(); vm.save(); runCurrent()
        assertEquals(1, repo.calls)
        assertTrue(vm.state.value.saving)
        assertEquals(OnboardingPhase.Editing, vm.state.value.phase)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(OnboardingError.SaveFailed, vm.state.value.error)
        repo.failSave = false; vm.save(); advanceUntilIdle()
        assertEquals(OnboardingPhase.Complete, vm.state.value.phase)
        assertEquals(listOf("cash"), repo.profiles["uid"]!!.wallets.map { it.providerId })
    }

    @Test fun otherDeviceCompletionDoesNotOverwriteAndAccountSwitchResets() = runTest(dispatcher) {
        val repo = FakeRepository()
        val vm = OnboardingViewModel(repo)
        vm.bind("one", "First"); advanceUntilIdle()
        repeat(3) { vm.next() }
        val original = OnboardingValidation.submission(OnboardingDraft("Other device"))
        repo.profiles["one"] = original
        vm.save(); advanceUntilIdle()
        assertEquals(original, repo.profiles["one"])
        vm.bind(null)
        assertEquals(OnboardingDraft(), vm.state.value.draft)
        vm.bind("two"); advanceUntilIdle()
        assertEquals("two", vm.state.value.uid)
        assertEquals(1, vm.state.value.step)
        assertEquals(OnboardingPhase.Editing, vm.state.value.phase)
    }

    @Test fun pendingCheckCannotLeakAcrossAccounts() = runTest(dispatcher) {
        val repo = FakeRepository().apply { gate = CompletableDeferred() }
        val vm = OnboardingViewModel(repo)
        vm.bind("one"); runCurrent()
        vm.bind(null)
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertNull(vm.state.value.uid)
        assertEquals(OnboardingDraft(), vm.state.value.draft)
    }
}
