package com.salati.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.salati.app.ui.adhkar.AdhkarCategoryScreen
import com.salati.app.ui.adhkar.AdhkarHomeScreen
import com.salati.app.ui.adhkar.SmartAdhkarSettingsScreen
import com.salati.app.ui.hadith.HadithBooksScreen
import com.salati.app.ui.hadith.HadithListScreen
import com.salati.app.ui.hifz.HifzScreen
import com.salati.app.ui.home.HomeScreen
import com.salati.app.ui.more.MoreScreen
import com.salati.app.ui.mushaf.MushafIndexScreen
import com.salati.app.ui.mushaf.MushafScreen
import com.salati.app.ui.qibla.QiblaScreen
import com.salati.app.ui.settings.LocationScreen
import com.salati.app.ui.settings.PrayerSettingsScreen
import com.salati.app.ui.settings.SettingsScreen
import com.salati.app.ui.setup.SetupScreen
import com.salati.app.ui.theme.LocalQuranColors
import kotlinx.coroutines.flow.StateFlow

object Routes {
    const val HOME = "home"
    const val MUSHAF = "mushaf"
    const val HIFZ = "hifz"
    const val ADHKAR = "adhkar"
    const val MORE = "more"

    const val MUSHAF_READ = "mushaf/read?page={page}&surah={surah}&ayah={ayah}"
    const val HIFZ_SESSION = "hifz/session?surah={surah}&ayah={ayah}"
    const val ADHKAR_CATEGORY = "adhkar/category/{id}"
    const val ADHKAR_SMART = "adhkar/smart"
    const val QIBLA = "qibla"
    const val HADITH = "hadith"
    const val HADITH_BOOK = "hadith/book/{bookId}?hadith={hadith}"
    const val SETTINGS = "settings"
    const val PRAYER_SETTINGS = "settings/prayer/{prayer}"
    const val LOCATION = "settings/location"
    const val SETUP = "setup?first={first}"

    fun mushafPage(page: Int) = "mushaf/read?page=$page&surah=0&ayah=0"
    fun mushafAyah(surah: Int, ayah: Int) = "mushaf/read?page=0&surah=$surah&ayah=$ayah"
    fun hifzSession(surah: Int, ayah: Int) = "hifz/session?surah=$surah&ayah=$ayah"
    fun adhkarCategory(id: Int) = "adhkar/category/$id"
    fun hadithBook(bookId: Int, hadithId: Int = 0) = "hadith/book/$bookId?hadith=$hadithId"
    fun prayerSettings(prayer: Prayer) = "settings/prayer/${prayer.name}"
    fun setup(first: Boolean) = "setup?first=$first"
}

private enum class TopLevel(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Outlined.Mosque),
    MUSHAF(Routes.MUSHAF, R.string.nav_quran, Icons.AutoMirrored.Outlined.MenuBook),
    HIFZ(Routes.HIFZ, R.string.nav_hifz, Icons.Outlined.Mic),
    ADHKAR(Routes.ADHKAR, R.string.nav_adhkar, Icons.Outlined.Spa),
    MORE(Routes.MORE, R.string.nav_more, Icons.Outlined.GridView),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalatiNavHost(
    startOnSetup: Boolean,
    pendingAdhkar: StateFlow<Int?>,
    onAdhkarHandled: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = TopLevel.entries.any { it.route == destination?.route }

    // Deep link from a smart-adhkar notification.
    val adhkarId by pendingAdhkar.collectAsStateWithLifecycle()
    LaunchedEffect(adhkarId) {
        adhkarId?.let { navController.navigate(Routes.adhkarCategory(it)); onAdhkarHandled() }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                Box {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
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
                                label = { Text(stringResource(item.label), fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
    ) { padding ->
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        Box(Modifier.padding(bottom).consumeWindowInsets(bottom)) {
            NavHost(navController = navController, startDestination = if (startOnSetup) Routes.SETUP else Routes.HOME) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onOpenPrayer = { navController.navigate(Routes.prayerSettings(it)) },
                        onOpenLocation = { navController.navigate(Routes.LOCATION) },
                        onOpenPermissions = { navController.navigate(Routes.setup(false)) },
                        onOpenHadith = { h -> navController.navigate(Routes.hadithBook(h.bookId, h.id)) },
                    )
                }
                composable(Routes.MUSHAF) {
                    MushafIndexScreen(
                        onOpenPage = { navController.navigate(Routes.mushafPage(it)) },
                        onOpenAyah = { s, a -> navController.navigate(Routes.mushafAyah(s, a)) },
                    )
                }
                composable(
                    Routes.MUSHAF_READ,
                    arguments = listOf(
                        navArgument("page") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("surah") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) {
                    MushafScreen(
                        onBack = { navController.popBackStack() },
                        onMemorize = { s, a -> navController.navigate(Routes.hifzSession(s, a)) },
                    )
                }
                composable(Routes.HIFZ) { HifzScreen() }
                composable(
                    Routes.HIFZ_SESSION,
                    arguments = listOf(
                        navArgument("surah") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) { HifzScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.ADHKAR) {
                    AdhkarHomeScreen(
                        onOpenCategory = { navController.navigate(Routes.adhkarCategory(it)) },
                        onOpenSmartSettings = { navController.navigate(Routes.ADHKAR_SMART) },
                    )
                }
                composable(Routes.ADHKAR_CATEGORY, arguments = listOf(navArgument("id") { type = NavType.IntType })) {
                    AdhkarCategoryScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.ADHKAR_SMART) { SmartAdhkarSettingsScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.MORE) {
                    MoreScreen(
                        onOpen = { route -> navController.navigate(route) },
                    )
                }
                composable(Routes.QIBLA) {
                    QiblaScreen(onOpenLocation = { navController.navigate(Routes.LOCATION) })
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
                ) { HadithListScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onOpenPrayer = { navController.navigate(Routes.prayerSettings(it)) },
                        onOpenLocation = { navController.navigate(Routes.LOCATION) },
                        onOpenPermissions = { navController.navigate(Routes.setup(false)) },
                    )
                }
                composable(Routes.PRAYER_SETTINGS, arguments = listOf(navArgument("prayer") { type = NavType.StringType })) {
                    PrayerSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.LOCATION) { LocationScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.SETUP, arguments = listOf(navArgument("first") { type = NavType.BoolType; defaultValue = true })) { entry ->
                    val first = entry.arguments?.getBoolean("first") ?: true
                    SetupScreen(
                        firstRun = first,
                        onOpenLocation = { navController.navigate(Routes.LOCATION) },
                        onDone = {
                            if (first) {
                                navController.navigate(Routes.HOME) { popUpTo(Routes.SETUP) { inclusive = true } }
                            } else {
                                navController.popBackStack()
                            }
                        },
                    )
                }
            }
        }
    }
}
