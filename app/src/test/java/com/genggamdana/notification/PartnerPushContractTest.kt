package com.genggamdana.notification

import org.junit.Assert.*
import org.junit.Test

class PartnerPushContractTest {
    private val active = PartnerPushTarget("admin", "12345678-1234-1234-1234-123456789abc")
    private val data = mapOf("type" to "partner_transaction", "recipientUid" to active.uid,
        "registrationId" to active.registrationId)

    @Test fun onlyRecognizedDataOnlyMessagesAreAccepted() {
        assertEquals(active, PartnerPushContract.parse(data, false))
        assertNull(PartnerPushContract.parse(data, true))
        assertNull(PartnerPushContract.parse(data + ("amount" to "10000"), false))
        assertNull(PartnerPushContract.parse(data + ("type" to "other"), false))
        assertNull(PartnerPushContract.parse(data - "recipientUid", false))
        assertNull(PartnerPushContract.parse(data + ("registrationId" to "bad"), false))
    }

    @Test fun currentAccountPermissionAndExactBindingAreRequired() {
        assertTrue(active.matches("admin", active, true))
        assertFalse(active.matches("other", active, true))
        assertFalse(active.matches(null, active, true))
        assertFalse(active.matches("admin", active, false))
        assertFalse(active.matches("admin", null, true))
        assertFalse(active.matches("admin", active.copy(registrationId = "22345678-1234-1234-1234-123456789abc"), true))
    }
}
