package com.example.auth

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.app
import java.security.MessageDigest

data class SignInDiagnosticInfo(
    val appVersion: String,
    val packageName: String,
    val firebaseProjectId: String,
    val isWebClientIdConfigured: Boolean,
    val webClientIdPreview: String,
    val sha1: String,
    val sha256: String
)

object SigningDiagnostics {

    fun collect(context: Context): SignInDiagnosticInfo {
        val appContext = context.applicationContext
        val clientId = resolveWebClientId(appContext)
        val preview = if (clientId.isNullOrBlank()) {
            "Tidak ditemukan"
        } else if (clientId.length > 20) {
            "${clientId.take(14)}...${clientId.takeLast(6)}"
        } else {
            clientId
        }
        val projectId = runCatching { Firebase.app.options.projectId }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "Tidak tersedia"

        val certBytes = extractPrimarySigningCertificateBytes(appContext)
        val sha1 = certBytes?.let { computeDigestHex(it, "SHA-1") } ?: "Tidak dapat membaca sertifikat APK"
        val sha256 = certBytes?.let { computeDigestHex(it, "SHA-256") } ?: "Tidak dapat membaca sertifikat APK"

        return SignInDiagnosticInfo(
            appVersion = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            packageName = appContext.packageName,
            firebaseProjectId = projectId,
            isWebClientIdConfigured = !clientId.isNullOrBlank(),
            webClientIdPreview = preview,
            sha1 = sha1,
            sha256 = sha256
        )
    }

    private fun extractPrimarySigningCertificateBytes(context: Context): ByteArray? = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val packageInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = packageInfo.signingInfo ?: return null
            val signatures = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signatures?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val packageInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            packageInfo.signatures?.firstOrNull()?.toByteArray()
        }
    }.getOrNull()

    private fun computeDigestHex(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { byte -> "%02X".format(byte.toInt() and 0xFF) }
    }
}
