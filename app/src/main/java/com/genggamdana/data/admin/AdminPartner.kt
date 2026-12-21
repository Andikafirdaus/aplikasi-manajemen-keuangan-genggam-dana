package com.genggamdana.data.admin

import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.dashboard.toInitialWallet
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.toManualTransaction
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.google.firebase.firestore.SnapshotMetadata
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

sealed interface AdminPartnerState {
    data object Connecting : AdminPartnerState
    data object Offline : AdminPartnerState
    data object NotLinked : AdminPartnerState
    data object Denied : AdminPartnerState
    data object Failed : AdminPartnerState
    data class Ready(val data: AdminPartnerSnapshot) : AdminPartnerState
}

data class AdminPartnerSnapshot(val dashboard: DashboardSnapshot, val categoryNames: Map<String, String>)

fun interface AdminPartnerRepository { fun observe(): Flow<AdminPartnerState> }

class FirebaseAdminPartnerRepository(
    private val uid: String,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : AdminPartnerRepository {
    // SDK callbacks, setup and cleanup all run on Main.
    override fun observe(): Flow<AdminPartnerState> = callbackFlow {
        val email = auth.currentUser?.takeIf { it.uid == uid }?.email
        if (email == null) {
            trySend(AdminPartnerState.Denied)
            close()
            return@callbackFlow
        }
        val registrations = mutableListOf<ListenerRegistration>()
        val confirmed = mutableSetOf<String>()
        val required = setOf("account", "link", "reciprocal", "wallets", "transactions", "categories")
        var ended = false
        var owner: String? = null
        var startedLink = false
        var startedData = false
        var wallets = emptyList<InitialWallet>()
        var transactions = emptyList<ManualTransaction>()
        var categories = emptyMap<String, String>()

        fun stop(state: AdminPartnerState) {
            if (ended) return
            ended = true
            trySend(state)
            close()
        }
        fun emit() {
            if (ended || !confirmed.containsAll(required)) return
            val ids = wallets.map { it.providerId }.toSet()
            // Atomic writes can arrive in separate collection callbacks.
            if ("cash" !in ids || transactions.any { it.walletId !in ids ||
                    (it.destinationWalletId != null && it.destinationWalletId !in ids) }) {
                trySend(AdminPartnerState.Connecting)
                return
            }
            val snapshot = DashboardSnapshot(requireNotNull(owner), "Pasangan", wallets, transactions)
            snapshot.validate()
            trySend(AdminPartnerState.Ready(AdminPartnerSnapshot(snapshot, categories)))
        }
        fun receive(key: String, metadata: SnapshotMetadata?, error: FirebaseFirestoreException?, update: () -> Unit) {
            if (ended) return
            if (auth.currentUser?.uid != uid) { stop(AdminPartnerState.Denied); return }
            if (error != null) {
                stop(when (error.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    FirebaseFirestoreException.Code.UNAUTHENTICATED -> AdminPartnerState.Denied
                    else -> AdminPartnerState.Failed
                })
                return
            }
            if (metadata == null) return
            if (metadata.isFromCache || metadata.hasPendingWrites()) {
                confirmed.remove(key)
                trySend(AdminPartnerState.Offline)
                return
            }
            confirmed += key
            try { update(); emit() } catch (_: Exception) { stop(AdminPartnerState.Failed) }
        }
        fun watch(key: String, ref: DocumentReference, update: (DocumentSnapshot) -> Unit) {
            registrations += ref.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                receive(key, snapshot?.metadata, error) { update(requireNotNull(snapshot)) }
            }
        }
        fun watchQuery(key: String, query: Query, update: (QuerySnapshot) -> Unit) {
            registrations += query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                receive(key, snapshot?.metadata, error) { update(requireNotNull(snapshot)) }
            }
        }
        fun watchPartner(partner: String) {
            if (startedData) return
            startedData = true
            val root = db.collection("users").document(partner)
            watchQuery("wallets", root.collection("wallets")) { wallets = it.documents.map { doc -> doc.toInitialWallet() } }
            watchQuery("transactions", root.collection("transactions").whereIn("type", listOf("income", "expense", "transfer"))) {
                transactions = it.documents.map { doc -> doc.toManualTransaction(partner).copy(note = "") }
            }
            watchQuery("categories", root.collection("categories")) {
                categories = it.documents.associate { doc -> doc.id to requireNotNull(doc.getString("name")) }
            }
        }
        val authListener = FirebaseAuth.AuthStateListener { if (it.currentUser?.uid != uid) stop(AdminPartnerState.Denied) }
        auth.addAuthStateListener(authListener)
        watch("account", db.collection("allowed_accounts").document(email)) {
            if (it.getBoolean("enabled") != true || it.getString("role") != "admin") stop(AdminPartnerState.Denied)
            else if (!startedLink) {
                startedLink = true
                watch("link", db.collection("admin_partner_links").document(uid)) link@{ link ->
                    val partner = link.getString("partnerUid")
                    if (!link.exists() && owner == null) { stop(AdminPartnerState.NotLinked); return@link }
                    if (link.getBoolean("enabled") != true || partner.isNullOrBlank() || partner == uid ||
                        '/' in partner || (owner != null && owner != partner)) {
                        stop(AdminPartnerState.Denied)
                        return@link
                    }
                    if (owner == null) {
                        owner = partner
                        watch("reciprocal", db.collection("partner_admin_links").document(partner)) { reverse ->
                            if (reverse.getBoolean("enabled") != true || reverse.getString("adminUid") != uid)
                                stop(AdminPartnerState.Denied)
                            else watchPartner(partner)
                        }
                    }
                }
            }
        }
        awaitClose {
            ended = true
            registrations.forEach { it.remove() }
            auth.removeAuthStateListener(authListener)
        }
    }.conflate().flowOn(Dispatchers.Main.immediate)
}
