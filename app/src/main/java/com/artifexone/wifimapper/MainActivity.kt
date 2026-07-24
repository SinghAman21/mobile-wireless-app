package com.artifexone.wifimapper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Wifi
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.artifexone.wifimapper.ui.channels.ChannelsScreen
import com.artifexone.wifimapper.ui.common.PermissionGate
import com.artifexone.wifimapper.ui.scanner.ScannerScreen
import com.artifexone.wifimapper.ui.surveys.SurveyDetailScreen
import com.artifexone.wifimapper.ui.surveys.SurveysScreen
import com.artifexone.wifimapper.ui.theme.WifiMapperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WifiMapperTheme {
                PermissionGate {
                    WifiMapperApp()
                }
            }
        }
    }
}

private data class Tab(val route: String, val labelRes: Int, val icon: ImageVector)

@Composable
fun WifiMapperApp() {
    val navController = rememberNavController()
    val tabs = listOf(
        Tab("scanner", R.string.tab_scanner, Icons.Default.Wifi),
        Tab("channels", R.string.tab_channels, Icons.Default.BarChart),
        Tab("surveys", R.string.tab_surveys, Icons.Default.Map),
    )

    Scaffold(
        bottomBar = {
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = backStackEntry?.destination
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentDestination?.hierarchy
                            ?.any { it.route == tab.route } == true,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "scanner",
            modifier = Modifier.padding(padding),
        ) {
            composable("scanner") { ScannerScreen() }
            composable("channels") { ChannelsScreen() }
            composable("surveys") {
                SurveysScreen(onOpenSurvey = { id ->
                    navController.navigate("survey/$id")
                })
            }
            composable(
                "survey/{surveyId}",
                arguments = listOf(navArgument("surveyId") { type = NavType.LongType })
            ) { entry ->
                val surveyId = entry.arguments?.getLong("surveyId") ?: return@composable
                SurveyDetailScreen(surveyId = surveyId, onBack = { navController.popBackStack() })
            }
        }
    }
}
