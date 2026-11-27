package com.mrmovix.pro

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mrmovix.pro.ui.MainViewModel
import com.mrmovix.pro.ui.screens.CategoryScreen
import com.mrmovix.pro.ui.screens.DetailsScreen
import com.mrmovix.pro.ui.screens.DownloadsScreen
import com.mrmovix.pro.ui.screens.FavoritesScreen
import com.mrmovix.pro.ui.screens.HistoryScreen
import com.mrmovix.pro.ui.screens.HomeScreen
import com.mrmovix.pro.ui.screens.Nav
import com.mrmovix.pro.ui.screens.ProfileScreen
import com.mrmovix.pro.ui.screens.SearchScreen
import com.mrmovix.pro.ui.screens.ShortsScreen
import com.mrmovix.pro.ui.screens.SourcesScreen
import com.mrmovix.pro.ui.theme.MrMovixTheme

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Default.Home),
    Tab("search", "Search", Icons.Default.Search),
    Tab("shorts", "Shorts", Icons.Default.Slideshow),
    Tab("downloads", "Downloads", Icons.Default.Download),
    Tab("profile", "Profile", Icons.Default.Person),
)

class MainActivity : ComponentActivity() {
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(applicationContext.graph) } })
            val mode by vm.mode.collectAsStateWithLifecycle()
            MrMovixTheme(kids = mode.kidsMode) {
                val navController = rememberNavController()
                val context = LocalContext.current
                val nav = remember(navController) { Nav(navController, context) }
                val entry by navController.currentBackStackEntryAsState()
                val route = entry?.destination?.route
                Scaffold(bottomBar = {
                    if (tabs.any { it.route == route }) NavigationBar {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = {
                                    navController.navigate(t.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(t.icon, null) }, label = { Text(t.label) },
                            )
                        }
                    }
                }) { pad ->
                    NavHost(navController, startDestination = "home", modifier = Modifier.padding(pad).consumeWindowInsets(pad)) {
                        composable("home") { HomeScreen(vm, nav) }
                        composable("search") { SearchScreen(vm, nav) }
                        composable("shorts") { ShortsScreen(vm, nav) }
                        composable("downloads") { DownloadsScreen(vm, nav) }
                        composable("profile") { ProfileScreen(vm, nav) }
                        composable("favorites") { FavoritesScreen(vm, nav) }
                        composable("history") { HistoryScreen(vm, nav) }
                        composable("sources") { SourcesScreen(vm, nav) }
                        composable("details/{id}") { DetailsScreen(vm, nav, it.arguments?.getString("id").orEmpty()) }
                        composable("category/{name}") { CategoryScreen(vm, nav, it.arguments?.getString("name").orEmpty()) }
                    }
                }
            }
        }
    }
}
