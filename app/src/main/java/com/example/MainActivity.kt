package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.data.FirebaseAvailability
import com.example.data.LOCAL_USER_ID
import com.example.data.configureAppCheck
import com.example.ui.AiVideoStudioApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private enum class AuthGateState {
    Checking,
    SignedOut,
    SignedIn
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check FIRST before rendering UI or creating ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            StudioTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val firebaseReady = remember { FirebaseAvailability.isConfigured(context) }
    if (firebaseReady) {
        FirebaseAppContent()
    } else {
        // No google-services.json in this build: skip Google Sign-In and keep projects on-device.
        AiVideoStudioApp(
            userId = LOCAL_USER_ID,
            userDisplayName = "Guest",
            userEmail = null,
            onSignOut = {}
        )
    }
}

@Composable
private fun FirebaseAppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var authState by remember {
        mutableStateOf(
            if (Firebase.auth.currentUser != null) AuthGateState.SignedIn else AuthGateState.Checking
        )
    }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (authState == AuthGateState.Checking) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { authState = AuthGateState.SignedIn },
                onUnauthenticated = { authState = AuthGateState.SignedOut },
                scope = scope
            )
        }
    }

    when (authState) {
        AuthGateState.Checking -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBlack),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ElectricBlue)
            }
        }

        AuthGateState.SignedOut -> {
            AuthScreen(
                isLoading = isSigningIn,
                errorMessage = authError,
                onSignInClick = {
                    authError = null
                    isSigningIn = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isSigningIn = false
                            authState = AuthGateState.SignedIn
                        },
                        onAuthError = { msg ->
                            isSigningIn = false
                            authError = msg
                        },
                        onAuthCancelled = {
                            isSigningIn = false
                        },
                        scope = scope
                    )
                }
            )
        }

        AuthGateState.SignedIn -> {
            val user = Firebase.auth.currentUser
            if (user == null) {
                authState = AuthGateState.SignedOut
            } else {
                key(user.uid) {
                    AiVideoStudioApp(
                        userId = user.uid,
                        userDisplayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Creator",
                        userEmail = user.email,
                        onSignOut = {
                            signOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = {
                                    authState = AuthGateState.SignedOut
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}
