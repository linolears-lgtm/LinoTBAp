package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LockPerson
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocusWithMargin
import com.example.util.PinSecurityHelper
import com.example.viewmodel.AppViewModel

@Composable
fun StaffPairingDialog(
    appViewModel: AppViewModel,
    initialAdminEmail: String = "",
    initialDeviceName: String = defaultAndroidDeviceLabel(),
    onDismiss: () -> Unit,
    onPairedSuccess: () -> Unit = onDismiss
) {
    var adminEmail by remember(initialAdminEmail) { mutableStateOf(initialAdminEmail) }
    var teamPin by remember { mutableStateOf("") }
    var showTeamPin by remember { mutableStateOf(false) }
    var deviceName by remember(initialDeviceName) { mutableStateOf(initialDeviceName) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    KeyboardAwareFormDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Masuk sebagai Karyawan",
        actions = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
            Button(
                enabled = !isSubmitting &&
                    adminEmail.trim().contains("@") &&
                    PinSecurityHelper.isValidPinFormat(teamPin) &&
                    deviceName.trim().isNotEmpty(),
                onClick = {
                    isSubmitting = true
                    errorMessage = null
                    appViewModel.pairWithAdminEmail(
                        adminEmail = adminEmail.trim(),
                        teamPin = teamPin,
                        deviceName = deviceName.trim(),
                        onSuccess = {
                            isSubmitting = false
                            onPairedSuccess()
                        },
                        onError = { err ->
                            isSubmitting = false
                            errorMessage = err
                        }
                    )
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("staff_pairing_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menghubungkan...")
                } else {
                    Text("Hubungkan ke Admin", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Text(
            text = "Gunakan akun Google pribadi Anda untuk terhubung ke ruang kerja Admin. Data buku besar & keuangan Admin tetap terkunci aman.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = adminEmail,
            onValueChange = {
                adminEmail = it.take(120)
                errorMessage = null
            },
            label = { Text("Email Google Admin") },
            placeholder = { Text("contoh: bos.gudang@gmail.com") },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Email, contentDescription = null)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocusWithMargin()
                .testTag("staff_pairing_admin_email_input")
        )

        OutlinedTextField(
            value = teamPin,
            onValueChange = { raw ->
                teamPin = PinSecurityHelper.sanitizePinInput(raw)
                errorMessage = null
            },
            label = { Text("PIN Tim Admin (4-8 karakter)") },
            placeholder = { Text("Angka & huruf a-z / A-Z") },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Key, contentDescription = null)
            },
            trailingIcon = {
                IconButton(onClick = { showTeamPin = !showTeamPin }) {
                    Icon(
                        imageVector = if (showTeamPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showTeamPin) "Sembunyikan PIN" else "Tampilkan PIN"
                    )
                }
            },
            singleLine = true,
            visualTransformation = if (showTeamPin) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocusWithMargin()
                .testTag("staff_pairing_pin_input")
        )

        OutlinedTextField(
            value = deviceName,
            onValueChange = {
                deviceName = it.take(60)
                errorMessage = null
            },
            label = { Text("Nama Karyawan / Perangkat") },
            placeholder = { Text("Mis. Budi — HP Timbangan 1") },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.PhoneAndroid, contentDescription = null)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocusWithMargin()
                .testTag("staff_pairing_device_name_input")
        )

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
fun StaffRevokedScreen(
    appViewModel: AppViewModel,
    adminEmail: String,
    businessName: String,
    onSignOutConfirmed: () -> Unit
) {
    var showRepairDialog by remember { mutableStateOf(false) }
    var isUnlinking by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .border(
                        1.5.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                        MaterialTheme.shapes.extraLarge
                    )
                    .testTag("staff_revoked_card")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = "Akses Dicabut",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Text(
                        text = "Akses Karyawan Dicabut",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Admin gudang \"${businessName.ifBlank { adminEmail }}\" telah menonaktifkan atau mencabut akses perangkat ini. Minta Admin mengaktifkan kembali akses Anda, atau hubungkan ulang dengan PIN terbaru.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (adminEmail.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LockPerson,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ADMIN TERHUBUNG",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = adminEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showRepairDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("staff_revoked_repair_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Badge,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hubungkan Ulang (Input PIN)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        enabled = !isUnlinking,
                        onClick = {
                            isUnlinking = true
                            appViewModel.unlinkFromAdminWorkspace {
                                isUnlinking = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("staff_revoked_unlink_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LinkOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isUnlinking) "Melepas..." else "Beralih ke Ruang Kerja Sendiri")
                    }

                    TextButton(
                        onClick = onSignOutConfirmed,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("staff_revoked_signout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Keluar Akun Google")
                    }
                }
            }
        }
    }

    if (showRepairDialog) {
        StaffPairingDialog(
            appViewModel = appViewModel,
            initialAdminEmail = adminEmail,
            onDismiss = { showRepairDialog = false }
        )
    }
}

private fun defaultAndroidDeviceLabel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    return when {
        model.isBlank() -> "HP Karyawan"
        manufacturer.isNotBlank() && model.startsWith(manufacturer, ignoreCase = true) -> model
        manufacturer.isNotBlank() -> "$manufacturer $model"
        else -> model
    }.take(60)
}
