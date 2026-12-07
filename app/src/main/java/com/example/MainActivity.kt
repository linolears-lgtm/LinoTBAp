package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.signOutFromApp
import com.example.data.CloudSyncRepository
import com.example.data.FirestoreProvider
import com.example.data.NotaRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BukuBesarScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.NotaTimbangScreen
import com.example.ui.screens.RiwayatScreen
import com.example.ui.theme.NotaTimbangTheme
import com.example.util.NetworkMonitor
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_NOTA_TIMBANG = "nota_timbang"
private const val ROUTE_BUKU_BESAR = "buku_besar"
private const val ROUTE_RIWAYAT = "riwayat"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NotaTimbangTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        key(user.uid) {
            AuthenticatedAppNav(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedAppNav(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()

    val appViewModel: AppViewModel = viewModel(
        key = "app_vm_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getInstance(app)
                AppViewModel(
                    repository = NotaRepository(db),
                    networkMonitor = NetworkMonitor(app),
                    cloudSyncRepository = CloudSyncRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val notaViewModel: NotaViewModel = viewModel(
        key = "nota_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { NotaViewModel() }
        }
    )

    NavHost(
        navController = navController,
        startDestination = ROUTE_DASHBOARD
    ) {
        composable(ROUTE_DASHBOARD) {
            DashboardScreen(
                appViewModel = appViewModel,
                userDisplayName = userDisplayName,
                userEmail = userEmail,
                onNavigateToNota = { navController.navigate(ROUTE_NOTA_TIMBANG) },
                onNavigateToBukuBesar = { navController.navigate(ROUTE_BUKU_BESAR) },
                onNavigateToRiwayat = { navController.navigate(ROUTE_RIWAYAT) },
                onSignOutConfirmed = {
                    signOutFromApp(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }

        composable(ROUTE_NOTA_TIMBANG) {
            NotaTimbangScreen(
                appViewModel = appViewModel,
                notaViewModel = notaViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(ROUTE_BUKU_BESAR) {
            BukuBesarScreen(
                appViewModel = appViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(ROUTE_RIWAYAT) {
            RiwayatScreen(
                appViewModel = appViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
