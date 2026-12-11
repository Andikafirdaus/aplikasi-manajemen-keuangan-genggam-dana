package com.genggamdana.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.genggamdana.R

enum class MainDestination(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    Home(R.string.nav_home, R.drawable.ic_nav_home),
    Transactions(R.string.nav_transactions, R.drawable.ic_nav_transactions),
    Add(R.string.nav_add, R.drawable.ic_nav_add),
    Statistics(R.string.nav_statistics, R.drawable.ic_nav_statistics),
    Profile(R.string.nav_profile, R.drawable.ic_nav_profile)
}
