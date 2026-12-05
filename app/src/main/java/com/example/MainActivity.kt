package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.data.firebase.SchoolRepository
import com.example.data.model.StaffMember
import com.example.ui.components.AppRoutes
import com.example.ui.screens.ClassDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SectionStudentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StaffVerificationErrorScreen
import com.example.ui.screens.StaffVerifyingScreen
import com.example.ui.screens.UnauthorizedScreen
import com.example.ui.theme.ShalaHaziriTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.StaffGateState
import com.example.ui.viewmodel.StaffGateViewModel
import com.example.util.ConnectivityObserver
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShalaHaziriTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var awaitingContinueTap by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            },
            onUnauthenticated = { },
            scope = scope
        )
    }

    if (showSplash) {
        SplashScreen(onSplashFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null || awaitingContinueTap) {
        LoginScreen(
            signedInUser = user,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                awaitingContinueTap = true
            },
            onContinueClicked = {
                awaitingContinueTap = false
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            StaffGateHost(
                user = user,
                onSwitchAccount = {
                    signOutUser(credentialManager, scope) {
                        awaitingContinueTap = false
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                                awaitingContinueTap = true
                            },
                            onAuthError = { },
                            scope = scope
                        )
                    }
                },
                onSignOut = {
                    signOutUser(credentialManager, scope) {
                        awaitingContinueTap = false
                    }
                }
            )
        }
    }
}

@Composable
private fun StaffGateHost(
    user: FirebaseUser,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val uid = user.uid
    val gateViewModel: StaffGateViewModel = viewModel(
        key = "gate_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                StaffGateViewModel(SchoolRepository(app), user)
            }
        }
    )

    val gateState by gateViewModel.state.collectAsStateWithLifecycle()

    when (val state = gateState) {
        is StaffGateState.Verifying -> StaffVerifyingScreen()
        is StaffGateState.Unauthorized -> UnauthorizedScreen(
            email = state.email,
            onSwitchAccount = onSwitchAccount,
            onSignOut = onSignOut
        )
        is StaffGateState.Error -> StaffVerificationErrorScreen(
            message = state.message,
            onRetry = { gateViewModel.verify() },
            onSignOut = onSignOut
        )
        is StaffGateState.Authorized -> {
            AuthenticatedAppNav(
                currentUserId = uid,
                staff = state.staff,
                onSwitchAccount = onSwitchAccount,
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun AuthenticatedAppNav(
    currentUserId: String,
    staff: StaffMember,
    onSwitchAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val viewModel: MainViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                MainViewModel(
                    repository = SchoolRepository(app),
                    connectivityObserver = ConnectivityObserver(app),
                    currentStaff = staff
                )
            }
        }
    )

    val navController = rememberNavController()

    val navigateBottom: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(AppRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME
    ) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                viewModel = viewModel,
                onOpenClass = { grade ->
                    navController.navigate(AppRoutes.classDetail(grade))
                },
                onNavigateBottom = navigateBottom,
                onSwitchAccount = onSwitchAccount,
                onSignOutConfirmed = onSignOut
            )
        }

        composable(
            route = AppRoutes.CLASS_DETAIL,
            arguments = listOf(navArgument("grade") { type = NavType.IntType })
        ) { backStackEntry ->
            val grade = backStackEntry.arguments?.getInt("grade") ?: 9
            ClassDetailScreen(
                grade = grade,
                viewModel = viewModel,
                onOpenSection = { sectionId ->
                    navController.navigate(AppRoutes.sectionStudents(grade, sectionId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = AppRoutes.SECTION_STUDENTS,
            arguments = listOf(
                navArgument("grade") { type = NavType.IntType },
                navArgument("sectionId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val grade = backStackEntry.arguments?.getInt("grade") ?: 9
            val sectionId = backStackEntry.arguments?.getString("sectionId") ?: ""
            SectionStudentsScreen(
                grade = grade,
                sectionId = sectionId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateBottom = navigateBottom
            )
        }

        composable(AppRoutes.RECORDINGS) {
            RecordingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateBottom = navigateBottom
            )
        }

        composable(AppRoutes.REPORTS) {
            ReportsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateBottom = navigateBottom
            )
        }
    }
}
