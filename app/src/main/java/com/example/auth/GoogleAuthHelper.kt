package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class AuthErrorFeedback(
    val message: String,
    val showDiagnosticsHint: Boolean = false
)

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Resolves the Google Sign-In Web Client ID using a direct static R.string reference so
 * R8 / Android Resource Shrinker never strips it in release or optimized builds.
 */
internal fun resolveWebClientId(context: Context): String? =
    runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.trim()
        ?.takeIf { it.isNotBlank() }

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        Log.w("Auth", "Silent auto sign-in skipped: default_web_client_id unavailable.")
        onUnauthenticated()
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (AuthErrorFeedback) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {}
) {
    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        onAuthError(
            AuthErrorFeedback(
                message = "Konfigurasi Google Sign-In tidak ditemukan di APK ini. Pastikan google-services.json berisi OAuth Web Client ID lalu bangun ulang aplikasi.",
                showDiagnosticsHint = true
            )
        )
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError(
            AuthErrorFeedback(
                message = "Konteks layar tidak valid untuk login Google.",
                showDiagnosticsHint = false
            )
        )
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError(
                    AuthErrorFeedback(
                        message = "Jenis kredensial Google tidak dikenali.",
                        showDiagnosticsHint = true
                    )
                )
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            val detail = e.message.orEmpty()
            val looksLikeConfigRejection = detail.contains("16") ||
                detail.contains("reauth", ignoreCase = true) ||
                detail.contains("28436") ||
                detail.contains("developer", ignoreCase = true)
            val hint = if (looksLikeConfigRejection) {
                "Login ditolak Google Play Services. Biasanya SHA-1 keystore rilis/Play Store APK ini belum terdaftar di Firebase Console."
            } else {
                "Login dibatalkan. Jika jendela pilih akun tidak muncul atau langsung tertutup, periksa SHA-1 APK di Diagnostik."
            }
            onAuthCancelled(hint)
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credential available on device: ${e.message}", e)
            onAuthError(
                AuthErrorFeedback(
                    message = "Tidak ditemukan akun Google aktif di perangkat ini. Tambahkan akun Google di Pengaturan HP lalu coba lagi.",
                    showDiagnosticsHint = true
                )
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential provider configuration error", e)
            onAuthError(
                AuthErrorFeedback(
                    message = "Layanan Google Play Services belum siap atau perlu diperbarui di perangkat ini.",
                    showDiagnosticsHint = true
                )
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e("Auth", "Credential Manager unsupported on device", e)
            onAuthError(
                AuthErrorFeedback(
                    message = "Perangkat ini belum mendukung Credential Manager Google Play Services. Perbarui Google Play Services terlebih dahulu.",
                    showDiagnosticsHint = true
                )
            )
        } catch (e: FirebaseNetworkException) {
            Log.w("Auth", "Network error during Firebase sign-in: ${e.message}", e)
            onAuthError(
                AuthErrorFeedback(
                    message = "Tidak ada koneksi internet saat menghubungkan akun Google. Pastikan jaringan aktif untuk login pertama kali.",
                    showDiagnosticsHint = false
                )
            )
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "FirebaseAuthException (${e.errorCode}): ${e.message}", e)
            onAuthError(
                AuthErrorFeedback(
                    message = "Autentikasi Firebase gagal (${e.errorCode}). Periksa pendaftaran SHA-1 keystore di Firebase Console atau coba lagi.",
                    showDiagnosticsHint = true
                )
            )
        } catch (e: GetCredentialException) {
            Log.e("Auth", "GetCredentialException (${e.type}): ${e.message}", e)
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.localizedMessage.orEmpty() }
            val isShaMismatch = raw.contains("10") ||
                raw.contains("16") ||
                raw.contains("28436") ||
                raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                raw.contains("reauth", ignoreCase = true)
            val msg = if (isShaMismatch) {
                "Konfigurasi SHA-1 keystore rilis/Play Store APK ini belum cocok di Firebase Console. Buka Diagnostik untuk menyalin SHA-1 aktif."
            } else if (raw.isNotBlank()) {
                "Gagal masuk dengan Google: $raw"
            } else {
                "Gagal masuk dengan Google. Periksa koneksi internet dan konfigurasi SHA-1."
            }
            onAuthError(AuthErrorFeedback(message = msg, showDiagnosticsHint = true))
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(
                AuthErrorFeedback(
                    message = e.localizedMessage ?: "Gagal masuk dengan Google. Coba lagi.",
                    showDiagnosticsHint = true
                )
            )
        }
    }
}

fun signOutFromApp(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

/**
 * Re-authenticates the currently signed-in Google owner account via Jetpack Credential Manager
 * and Firebase Auth reauthenticate() before allowing a forgotten Admin PIN reset.
 */
fun reauthenticateOwnerGoogleAccount(
    context: Context,
    credentialManager: CredentialManager,
    expectedEmail: String,
    scope: CoroutineScope,
    onVerified: (verifiedEmail: String) -> Unit,
    onError: (String) -> Unit
) {
    val activeUser = Firebase.auth.currentUser
    val targetEmail = expectedEmail.trim().ifBlank { activeUser?.email?.trim().orEmpty() }
    if (activeUser == null || targetEmail.isBlank()) {
        onError("Sesi akun Google pemilik tidak ditemukan. Silakan masuk ulang terlebih dahulu.")
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        onError("Konfigurasi Google Sign-In tidak ditemukan di APK ini.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onError("Konteks layar tidak valid untuk verifikasi akun Google.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val chosenEmail = googleCred.id.trim()
                if (!chosenEmail.equals(targetEmail, ignoreCase = true)) {
                    onError("Akun Google yang dipilih ($chosenEmail) berbeda dengan akun pemilik aktif ($targetEmail). Pilih akun pemilik yang sama.")
                    return@launch
                }
                activeUser.reauthenticate(
                    GoogleAuthProvider.getCredential(googleCred.idToken, null)
                ).await()
                onVerified(chosenEmail)
            } else {
                onError("Kredensial Google tidak valid. Silakan coba lagi.")
            }
        } catch (_: GetCredentialCancellationException) {
            onError("Verifikasi Google dibatalkan.")
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseNetworkException) {
            onError("Tidak ada koneksi internet. Sambungkan internet untuk verifikasi ulang akun Google.")
        } catch (e: Exception) {
            Log.w("Auth", "Owner Google re-auth failed: ${e.message}", e)
            onError("Verifikasi ulang akun Google gagal: ${e.localizedMessage ?: "Coba lagi."}")
        }
    }
}

