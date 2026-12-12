package com.genggamdana.data.dashboard

import android.content.Context
import androidx.room.*
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "dashboard_profiles")
data class CachedProfile(@PrimaryKey val uid: String, val displayName: String)

@Entity(tableName = "dashboard_wallets", primaryKeys = ["uid", "providerId"])
data class CachedWallet(val uid: String, val providerId: String, val type: String, val openingBalance: Long)

data class CachedDashboard(
    @Embedded val profile: CachedProfile,
    @Relation(parentColumn = "uid", entityColumn = "uid") val wallets: List<CachedWallet>,
    @Relation(parentColumn = "uid", entityColumn = "ownerUid") val transactions: List<com.genggamdana.data.transactions.ManualTransaction>
)

@Dao
abstract class DashboardDao {
    @Transaction
    @Query("SELECT * FROM dashboard_profiles WHERE uid = :uid")
    abstract fun observe(uid: String): Flow<CachedDashboard?>

    fun observeSnapshot(uid: String): Flow<DashboardSnapshot?> = observe(uid).map { cached ->
        cached?.let {
            DashboardSnapshot(it.profile.uid, it.profile.displayName, it.wallets.sortedBy { wallet -> wallet.providerId }.map { wallet ->
                InitialWallet(wallet.providerId, WalletType.entries.single { type -> type.value == wallet.type }, wallet.openingBalance)
            }, it.transactions.sortedWith(compareByDescending<com.genggamdana.data.transactions.ManualTransaction> { tx -> tx.occurredAtSeconds }
                .thenByDescending { tx -> tx.occurredAtNanos }.thenBy { tx -> tx.transactionId }))
                .also { snapshot -> snapshot.validate() }
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putProfile(profile: CachedProfile)

    @Insert
    abstract suspend fun putWallets(wallets: List<CachedWallet>)

    @Query("DELETE FROM dashboard_wallets WHERE uid = :uid")
    abstract suspend fun deleteWallets(uid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putTransactions(items: List<com.genggamdana.data.transactions.ManualTransaction>)

    @Query("DELETE FROM cached_transactions WHERE ownerUid = :uid")
    abstract suspend fun deleteTransactions(uid: String)

    @Query("DELETE FROM dashboard_profiles WHERE uid = :uid")
    abstract suspend fun deleteProfile(uid: String)

    @Transaction
    open suspend fun clear(uid: String) {
        deleteTransactions(uid)
        deleteWallets(uid)
        deleteProfile(uid)
    }

    @Transaction
    open suspend fun replace(snapshot: DashboardSnapshot) {
        snapshot.validate()
        deleteWallets(snapshot.uid)
        putProfile(CachedProfile(snapshot.uid, snapshot.displayName))
        putWallets(snapshot.wallets.map { CachedWallet(snapshot.uid, it.providerId, it.type.value, it.openingBalance) })
        deleteTransactions(snapshot.uid)
        putTransactions(snapshot.transactions)
    }
}

@Database(entities = [CachedProfile::class, CachedWallet::class, com.genggamdana.data.transactions.ManualTransaction::class], version = 2, exportSchema = true)
abstract class DashboardDatabase : RoomDatabase() {
    abstract fun dashboardDao(): DashboardDao

    companion object {
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cached_transactions` (`ownerUid` TEXT NOT NULL, `transactionId` TEXT NOT NULL, `type` TEXT NOT NULL, `walletId` TEXT NOT NULL, `amount` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `occurredAtSeconds` INTEGER NOT NULL, `occurredAtNanos` INTEGER NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`ownerUid`, `transactionId`))")
            }
        }
        @Volatile private var instance: DashboardDatabase? = null

        fun getInstance(context: Context): DashboardDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, DashboardDatabase::class.java, "dashboard-cache.db")
                .addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
