package com.salati.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.salati.app.R
import com.salati.app.domain.model.Prayer
import com.salati.app.ui.hadith.HadithBooksScreen
import com.salati.app.ui.hadith.HadithListScreen
import com.salati.app.ui.home.HomeScreen
import com.salati.app.ui.qibla.QiblaScreen
import com.salati.app.ui.quran.QuranReaderScreen
import com.salati.app.ui.quran.SurahListScreen
import com.salati.app.ui.settings.LocationScreen
import com.salati.app.ui.settings.PermissionsScreen
import com.salati.app.ui.settings.PrayerSettingsScreen
import com.salati.app.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val QIBLA = "qibla"
    const val QURAN = "quran"
    const val HADITH = "hadith"
    const val SETTINGS = "settings"
    const val READER = "quran/read/{surah}?ayah={ayah}"
    const val HADITH_BOOK = "hadith/book/{bookId}?hadith={hadith}"
    const val PRAYER_SETTINGS = "settings/prayer/{prayer}"
    const val LOCATION = "settings/location"
    const val PERMISSIONS = "settings/permissions"

    fun reader(surah: Int, ayah: Int = 0) = "quran/read/$surah?ayah=$ayah"
    fun hadithBook(bookId: Int, hadithId: Int = 0) = "hadith/book/$bookId?hadith=$hadithId"
    fun prayerSettings(prayer: Prayer) = "settings/prayer/${prayer.name}"
}

private enum class TopLevel(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Filled.Mosque),
    QIBLA(Routes.QIBLA, R.string.nav_qibla, Icons.Filled.Explore),
    QURAN(Routes.QURAN, R.string.nav_quran, Icons.AutoMirrored.Filled.MenuBook),
    HADITH(Routes.HADITH, R.string.nav_hadith, Icons.Outlined.AutoStories),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalatiNavHost(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = TopLevel.entries.any { it.route == destination?.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevel.entries.forEach { item ->
                        val selected = destination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Inner screens draw their own top bars; only consume the bottom bar inset here.
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        Box(Modifier.padding(bottom).consumeWindowInsets(bottom)) {
            NavHost(navController = navController, startDestination = Routes.HOME) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onOpenPrayer = { navController.navigate(Routes.prayerSettings(it)) },
                        onOpenLocation = { navController.navigate(Routes.LOCATION) },
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                        onOpenHadith = { h -> navController.navigate(Routes.hadithBook(h.bookId, h.id)) },
                    )
                }
                composable(Routes.QIBLA) {
                    QiblaScreen(onOpenLocation = { navController.navigate(Routes.LOCATION) })
                }
                composable(Routes.QURAN) {
                    SurahListScreen(onOpen = { surah, ayah -> navController.navigate(Routes.reader(surah, ayah)) })
                }
                composable(
                    Routes.READER,
                    arguments = listOf(
                        navArgument("surah") { type = NavType.IntType },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) {
                    QuranReaderScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateSurah = { s -> navController.navigate(Routes.reader(s)) { popUpTo(Routes.QURAN) } },
                    )
                }
                composable(Routes.HADITH) {
                    HadithBooksScreen(onOpenBook = { id, hadith -> navController.navigate(Routes.hadithBook(id, hadith)) })
                }
                composable(
                    Routes.HADITH_BOOK,
                    arguments = listOf(
                        navArgument("bookId") { type = NavType.IntType },
                        navArgument("hadith") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) {
                    HadithListScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onOpenPrayer = { navController.navigate(Routes.prayerSettings(it)) },
                        onOpenLocation = { navController.navigate(Routes.LOCATION) },
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    )
                }
                composable(
                    Routes.PRAYER_SETTINGS,
                    arguments = listOf(navArgument("prayer") { type = NavType.StringType }),
                ) {
                    PrayerSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.LOCATION) { LocationScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = { navController.popBackStack() }) }
            }
        }
    }
}
