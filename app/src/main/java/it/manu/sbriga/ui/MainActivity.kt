package it.manu.sbriga.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import it.manu.sbriga.SbrigaApp
import it.manu.sbriga.di.AppContainer
import it.manu.sbriga.ui.appointments.AppointmentsScreen
import it.manu.sbriga.ui.chat.ChatScreen
import it.manu.sbriga.ui.theme.SbrigaTheme

private object Routes {
    const val APPOINTMENTS = "appointments"
    const val CHAT = "chat"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (application as SbrigaApp).container

        setContent {
            SbrigaTheme {
                AppNav(container)
            }
        }
    }
}

@Composable
private fun AppNav(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.APPOINTMENTS) {
        composable(Routes.APPOINTMENTS) {
            AppointmentsScreen(
                repository = container.repository,
                onAskSbriga = { navController.navigate(Routes.CHAT) }
            )
        }
        composable(Routes.CHAT) {
            ChatScreen(
                orchestrator = container.orchestrator,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
