package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AdminPinUnlockDialog
import com.example.ui.components.ForgotAdminPinResetDialog
import com.example.ui.components.SetAdminPinDialog
import com.example.viewmodel.AppViewModel

/**
 * Post-Google-Sign-In role selector.
 * Eliminates single-login shared-email staff mode:
 * - "Admin User": new accounts create an Admin PIN (4-8 alphanumeric) first; existing accounts verify Admin PIN.
 * - "Untuk Karyawan": links personal staff Google account via Admin Email + Admin PIN.
 */
@Composable
fun PostLoginRoleGateScreen(
    appViewModel: AppViewModel,
    userEmail: String?,
    userDisplayName: String?,
    hasAdminPin: Boolean,
    onAdminVerified: () -> Unit,
    onSignOut: () -> Unit
) {
    var showCreateAdminPinDialog by remember { mutableStateOf(false) }
    var showVerifyAdminPinDialog by remember { mutableStateOf(false) }
    var showForgotPinDialog by remember { mutableStateOf(false) }
    var showStaffPairingDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Pilih Mode Akses",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Tentukan apakah akun Google ini digunakan sebagai Admin pemilik usaha atau sebagai Karyawan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (!userEmail.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(50)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = userDisplayName?.takeIf { it.isNotBlank() }?.let { "$it ($userEmail)" } ?: userEmail,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Option 1: Admin User
                RoleChoiceCard(
                    title = "Admin User",
                    subtitle = if (hasAdminPin) {
                        "Pemilik / pengelola usaha • Lanjut verifikasi PIN Admin Anda untuk membuka pembukuan penuh."
                    } else {
                        "Pemilik / pengelola usaha • Buat PIN Admin (4–8 huruf/angka) terlebih dahulu untuk mengamankan akun."
                    },
                    badge = if (hasAdminPin) "VERIFIKASI PIN" else "BUAT PIN BARU",
                    icon = Icons.Filled.AdminPanelSettings,
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "role_gate_admin_card",
                    onClick = {
                        if (hasAdminPin) {
                            showVerifyAdminPinDialog = true
                        } else {
                            showCreateAdminPinDialog = true
                        }
                    }
                )

                // Option 2: Untuk Karyawan
                RoleChoiceCard(
                    title = "Untuk Karyawan",
                    subtitle = "Masuk menggunakan email pribadi Anda • Masukkan Email Admin dan PIN Admin untuk terhubung ke gudang/toko.",
                    badge = "EMAIL ADMIN + PIN",
                    icon = Icons.Filled.Badge,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    testTag = "role_gate_staff_card",
                    onClick = { showStaffPairingDialog = true }
                )

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("role_gate_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Ganti Akun Google / Keluar")
                }
            }
        }
    }

    if (showCreateAdminPinDialog) {
        SetAdminPinDialog(
            hasExistingPin = false,
            onDismiss = { showCreateAdminPinDialog = false },
            onSavePin = { oldPin, newPin, onSuccess, onError ->
                appViewModel.setOrUpdateAdminPin(
                    newPin = newPin,
                    currentPinIfRequired = oldPin,
                    onSuccess = {
                        onSuccess()
                        showCreateAdminPinDialog = false
                        onAdminVerified()
                    },
                    onError = onError
                )
            }
        )
    }

    if (showVerifyAdminPinDialog) {
        AdminPinUnlockDialog(
            onDismiss = { showVerifyAdminPinDialog = false },
            onVerifyPin = { pin, onSuccess, onError ->
                appViewModel.verifyAdminPinForAction(
                    enteredPin = pin,
                    onSuccess = {
                        onSuccess()
                        showVerifyAdminPinDialog = false
                        onAdminVerified()
                    },
                    onError = onError
                )
            },
            onForgotPinClick = {
                showVerifyAdminPinDialog = false
                showForgotPinDialog = true
            }
        )
    }

    if (showForgotPinDialog) {
        ForgotAdminPinResetDialog(
            appViewModel = appViewModel,
            onDismiss = { showForgotPinDialog = false },
            onResetSuccess = {
                showForgotPinDialog = false
                onAdminVerified()
            }
        )
    }

    if (showStaffPairingDialog) {
        StaffPairingDialog(
            appViewModel = appViewModel,
            onDismiss = { showStaffPairingDialog = false },
            onPairedSuccess = {
                showStaffPairingDialog = false
            }
        )
    }
}

@Composable
private fun RoleChoiceCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.5.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
