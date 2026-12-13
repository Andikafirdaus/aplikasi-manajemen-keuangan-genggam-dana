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
data class CachedWallet(val uid: String, val providerId: String, val type: String, val openingBalance: Long,
    @ColumnInfo(defaultValue = "1") val active: Boolean = true)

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
                InitialWallet(wallet.providerId, WalletType.entries.single { type -> type.value == wallet.type }, wallet.openingBalance, wallet.active)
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

    @Query("SELECT * FROM cached_categories WHERE ownerUid = :uid ORDER BY name, categoryId")
    abstract fun observeCategories(uid: String): Flow<List<com.genggamdana.data.categories.CustomCategory>>

    @Query("DELETE FROM cached_categories WHERE ownerUid = :uid")
    abstract suspend fun deleteCategories(uid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putCategories(items: List<com.genggamdana.data.categories.CustomCategory>)

    @Transaction
    open suspend fun replaceCategories(uid: String, items: List<com.genggamdana.data.categories.CustomCategory>) {
        items.forEach { require(it.ownerUid == uid); it.validate() }
        deleteCategories(uid)
        putCategories(items)
    }

    @Query("SELECT * FROM cached_budgets WHERE ownerUid = :uid ORDER BY monthId")
    abstract fun observeBudgets(uid: String): Flow<List<com.genggamdana.data.budgets.MonthlyBudget>>

    @Query("DELETE FROM cached_budgets WHERE ownerUid = :uid")
    abstract suspend fun deleteBudgets(uid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putBudgets(items: List<com.genggamdana.data.budgets.MonthlyBudget>)

    @Transaction
    open suspend fun replaceBudgets(uid: String, items: List<com.genggamdana.data.budgets.MonthlyBudget>) {
        items.forEach { require(it.ownerUid == uid); it.validate() }
        deleteBudgets(uid)
        putBudgets(items)
    }

    @Transaction
    open suspend fun clear(uid: String) {
        deleteBudgets(uid)
        deleteCategories(uid)
        deleteTransactions(uid)
        deleteWallets(uid)
        deleteProfile(uid)
    }

    @Transaction
    open suspend fun replace(snapshot: DashboardSnapshot) {
        snapshot.validate()
        deleteWallets(snapshot.uid)
        putProfile(CachedProfile(snapshot.uid, snapshot.displayName))
        putWallets(snapshot.wallets.map { CachedWallet(snapshot.uid, it.providerId, it.type.value, it.openingBalance, it.active) })
        deleteTransactions(snapshot.uid)
        putTransactions(snapshot.transactions)
    }
}

@Database(entities = [CachedProfile::class, CachedWallet::class, com.genggamdana.data.transactions.ManualTransaction::class, com.genggamdana.data.categories.CustomCategory::class, com.genggamdana.data.budgets.MonthlyBudget::class], version = 6, exportSchema = true)
abstract class DashboardDatabase : RoomDatabase() {
    abstract fun dashboardDao(): DashboardDao

    companion object {
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cached_transactions` (`ownerUid` TEXT NOT NULL, `transactionId` TEXT NOT NULL, `type` TEXT NOT NULL, `walletId` TEXT NOT NULL, `amount` INTEGER NOT NULL, `categoryId` TEXT NOT NULL, `occurredAtSeconds` INTEGER NOT NULL, `occurredAtNanos` INTEGER NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`ownerUid`, `transactionId`))")
            }
        }
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cached_categories` (`ownerUid` TEXT NOT NULL, `categoryId` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `archived` INTEGER NOT NULL, PRIMARY KEY(`ownerUid`, `categoryId`))")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `dashboard_wallets` ADD COLUMN `active` INTEGER NOT NULL DEFAULT 1")
            }
        }
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cached_transactions` ADD COLUMN `destinationWalletId` TEXT")
            }
        }
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cached_budgets` (`ownerUid` TEXT NOT NULL, `monthId` TEXT NOT NULL, `limitAmount` INTEGER NOT NULL, PRIMARY KEY(`ownerUid`, `monthId`))")
            }
        }
        @Volatile private var instance: DashboardDatabase? = null

        fun getInstance(context: Context): DashboardDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, DashboardDatabase::class.java, "dashboard-cache.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { instance = it }
        }
    }
}
