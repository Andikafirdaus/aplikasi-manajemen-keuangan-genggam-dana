package com.genggamdana.notification

import android.content.Context
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.data.auth.AuthorizedSession
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

internal data class PartnerPushSettings(val enabled: Boolean = false, val syncing: Boolean = false, val failed: Boolean = false)

/** Main-thread coordinator; late network results cannot reopen a revoked local binding. */
internal class PartnerPushRegistration private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("partner_push", Context.MODE_PRIVATE)
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var adminUid: String? = null
    private var revision = 0L
    private val mutableSettings = MutableStateFlow(PartnerPushSettings())
    val settings = mutableSettings.asStateFlow()

    init {
        auth.addAuthStateListener {
            val uid = it.currentUser?.uid
            if (adminUid != null && adminUid != uid) {
                revision++
                adminUid = null
                mutableSettings.value = PartnerPushSettings()
            }
            if (active()?.let { target -> target.uid != uid } == true) clearDelivery()
            if (uid == null || (active()?.uid != uid && adminUid != uid)) setAutoInit(false)
        }
    }

    fun bind(session: AuthorizedSession) {
        if (auth.currentUser?.uid != session.uid) return
        adminUid = session.uid.takeIf { session.role == AccountRole.Admin }
        sync(session.uid)
    }

    fun resume() {
        val uid = adminUid ?: return
        if (auth.currentUser?.uid == uid && !settings.value.syncing) sync(uid)
    }

    fun setEnabled(uid: String, enabled: Boolean) {
        if (adminUid != uid || auth.currentUser?.uid != uid) return
        if (enabled && !PartnerPushNotifications.permitted(context)) return
        prefs.edit().putBoolean("enabled_$uid", enabled).commit()
        sync(uid)
    }

    fun tokenChanged() {
        val uid = auth.currentUser?.uid ?: return
        if (active()?.uid == uid) sync(uid, fromFcm = true)
    }

    private fun active() = PartnerPushContract.target(prefs.getString("active_uid", null), prefs.getString("active_id", null))

    fun accepts(target: PartnerPushTarget) = target.matches(auth.currentUser?.uid, active(),
        prefs.getBoolean("enabled_${target.uid}", false) && PartnerPushNotifications.permitted(context))

    private fun setAutoInit(enabled: Boolean) {
        val messaging = FirebaseMessaging.getInstance()
        if (messaging.isAutoInitEnabled != enabled) messaging.isAutoInitEnabled = enabled
    }

    private fun clearDelivery() {
        revision++
        setAutoInit(false)
        prefs.edit().remove("active_uid").remove("active_id").commit()
        PartnerPushNotifications.cancel(context)
    }

    private fun sync(uid: String, fromFcm: Boolean = false) {
        val enabled = prefs.getBoolean("enabled_$uid", false) && (adminUid == uid || (fromFcm && active()?.uid == uid))
        val permitted = PartnerPushNotifications.permitted(context)
        val register = enabled && permitted
        if (register) PartnerPushNotifications.createChannel(context)
        if (!register) {
            if (active()?.uid == uid) clearDelivery() else setAutoInit(false)
        }
        val version = ++revision
        fun current() = version == revision && auth.currentUser?.uid == uid
        mutableSettings.value = PartnerPushSettings(enabled, syncing = true)
        scope.launch {
            val success = pushAttempt(10_000) {
                if (!current()) return@pushAttempt
                var id = prefs.getString("device_$uid", null)
                if (id != null && (!register || active()?.registrationId != id)) {
                    device(uid, id).delete().await()
                    if (!current()) return@pushAttempt
                    prefs.edit().remove("device_$uid").commit()
                    id = null
                }
                if (!register || !current()) return@pushAttempt
                val token = FirebaseMessaging.getInstance().token.await()
                if (!current() || !PartnerPushNotifications.permitted(context)) return@pushAttempt
                val registrationId = id ?: UUID.randomUUID().toString()
                check(prefs.edit().putString("device_$uid", registrationId).commit())
                device(uid, registrationId).set(mapOf("token" to token, "updatedAt" to FieldValue.serverTimestamp())).await()
                if (current() && PartnerPushNotifications.permitted(context)) {
                    check(prefs.edit().putString("active_uid", uid).putString("active_id", registrationId).commit())
                    setAutoInit(true)
                }
            }
            if (current()) mutableSettings.value = PartnerPushSettings(enabled, failed = !success || (enabled && !permitted))
        }
    }

    suspend fun beforeSignOut() {
        val uid = auth.currentUser?.uid
        adminUid = null
        clearDelivery()
        mutableSettings.value = PartnerPushSettings()
        if (uid == null) return
        val id = prefs.getString("device_$uid", null) ?: return
        pushAttempt(3_000) {
            device(uid, id).delete().await()
            prefs.edit().remove("device_$uid").commit()
        }
    }

    private fun device(uid: String, id: String) = db.collection("deviceRegistrations").document(uid).collection("devices").document(id)

    suspend fun canOpen(target: PartnerPushTarget) =
        adminUid == target.uid && accepts(target) && hasPartnerAccess(auth, db, target.uid) &&
            adminUid == target.uid && accepts(target)

    companion object {
        private var instance: PartnerPushRegistration? = null
        fun get(context: Context) = instance ?: PartnerPushRegistration(context.applicationContext).also { instance = it }
    }
}
