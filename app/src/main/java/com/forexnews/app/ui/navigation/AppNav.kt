package com.forexnews.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.Settings
import com.forexnews.app.ui.calendar.CalendarScreen
import com.forexnews.app.ui.feeds.FeedsScreen
import com.forexnews.app.ui.news.NewsScreen
import com.forexnews.app.ui.settings.SettingsScreen

private data class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val NAV_ITEMS = listOf(
    NavItem("calendar", "Calendar", Icons.Filled.CalendarMonth),
    NavItem("news", "News", Icons.Filled.Article),
    NavItem("feeds", "Feeds", Icons.Filled.RssFeed),
    NavItem("settings", "Settings", Icons.Filled.Settings)
)

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val settings by ServiceLocator.settings.settings
        .collectAsStateWithLifecycle(initialValue = Settings())
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "calendar"

    val startDestination = if (settings.defaultTab in NAV_ITEMS.map { it.route }) {
        settings.defaultTab
    } else {
        "calendar"
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NAV_ITEMS.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            navController.navigate(item.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding)
        ) {
            composable("calendar") { CalendarScreen() }
            composable("news") { NewsScreen() }
            composable("feeds") { FeedsScreen() }
            composable("settings") { SettingsScreen() }
        }
    }
}
