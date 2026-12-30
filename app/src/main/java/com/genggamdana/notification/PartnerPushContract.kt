package com.genggamdana.notification

internal data class PartnerPushTarget(val uid: String, val registrationId: String) {
    fun matches(currentUid: String?, active: PartnerPushTarget?, permitted: Boolean): Boolean =
        permitted && uid == currentUid && this == active
}

internal object PartnerPushContract {
    const val TYPE = "partner_transaction"
    const val UID = "recipientUid"
    const val REGISTRATION = "registrationId"
    const val OPEN = "com.genggamdana.OPEN_PARTNER_NOTIFICATION"
    private val uuid = Regex("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")

    fun parse(data: Map<String, String>, hasNotificationPayload: Boolean): PartnerPushTarget? =
        if (!hasNotificationPayload && data["type"] == TYPE && data.keys == setOf("type", UID, REGISTRATION)) {
            target(data[UID], data[REGISTRATION])
        } else null

    fun target(uid: String?, registrationId: String?): PartnerPushTarget? {
        if (uid.isNullOrBlank() || uid.length > 128 || '/' in uid ||
            registrationId == null || !uuid.matches(registrationId)) return null
        return PartnerPushTarget(uid, registrationId)
    }
}
