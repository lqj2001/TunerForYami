package com.yindiaoyi.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.yindiaoyi.app.data.SettingsStore

@Composable
fun AppNav(settings: SettingsStore) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                settings = settings,
                onOpenPiano = { navController.navigate("piano") },
                onOpenTuner = { navController.navigate("tuner") },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("piano") {
            PianoScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("tuner") {
            TunerScreen(
                settings = settings,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate("settings") },
                onOpenPiano = { navController.navigate("piano") }
            )
        }
        composable("settings") {
            SettingsScreen(
                settings = settings,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
