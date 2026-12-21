package cz.shellywear.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController

private val AppColors = Colors(
    primary = Color(0xFFFFB300),
    primaryVariant = Color(0xFFFF8F00),
    secondary = Color(0xFFFFD54F),
    onPrimary = Color.Black,
    onSecondary = Color.Black,
)

@Composable
fun AppRoot(vm: MainViewModel) {
    MaterialTheme(colors = AppColors) {
        val nav = rememberSwipeDismissableNavController()
        SwipeDismissableNavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    vm = vm,
                    onOpenLight = { nav.navigate("light/" + Uri.encode(it)) },
                    onOpenSettings = { nav.navigate("settings") },
                )
            }
            composable("light/{id}") { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                LightScreen(
                    vm = vm,
                    id = id,
                    onColor = { nav.navigate("color/" + Uri.encode(id)) },
                    onWhite = { nav.navigate("white/" + Uri.encode(id)) },
                )
            }
            composable("color/{id}") { entry ->
                ColorScreen(vm, entry.arguments?.getString("id").orEmpty())
            }
            composable("white/{id}") { entry ->
                WhiteScreen(vm, entry.arguments?.getString("id").orEmpty())
            }
            composable("settings") {
                SettingsScreen(vm, onOpenDevice = { nav.navigate("device/" + Uri.encode(it)) })
            }
            composable("device/{id}") { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                DeviceScreen(
                    vm = vm,
                    id = id,
                    onRemoved = { nav.popBackStack() },
                    onLink = { nav.navigate("link/" + Uri.encode(id)) },
                )
            }
            composable("link/{id}") { entry ->
                LinkScreen(
                    vm = vm,
                    id = entry.arguments?.getString("id").orEmpty(),
                    onDone = { nav.popBackStack() },
                )
            }
        }
    }
}
