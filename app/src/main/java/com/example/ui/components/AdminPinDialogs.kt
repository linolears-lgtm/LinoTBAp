package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun AdminPinUnlockDialog(
    onDismiss: () -> Unit,
    onVerifyPin: (pin: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.LockOpen,
                contentDescription = "Buka Akses Admin",
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = {
            Text(
                text = "Buka Akses Admin",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan PIN Admin (4–6 angka) untuk membuka akses penuh Dashboard, Buku Besar, Penjualan, dan Pengaturan di perangkat ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        pin = input.filter(Char::isDigit).take(6)
                        errorMessage = null
                    },
                    label = { Text("PIN Admin") },
                    placeholder = { Text("4–6 angka") },
                    singleLine = true,
                    enabled = !isVerifying,
                    isError = errorMessage != null,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPin) "Sembunyikan PIN" else "Tampilkan PIN"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pin_unlock_input")
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isVerifying && pin.length in 4..6,
                onClick = {
                    isVerifying = true
                    errorMessage = null
                    onVerifyPin(
                        pin,
                        {
                            isVerifying = false
                            onDismiss()
                        },
                        { err ->
                            isVerifying = false
                            errorMessage = err
                            pin = ""
                        }
                    )
                },
                modifier = Modifier.testTag("admin_pin_unlock_confirm_button")
            ) {
                if (isVerifying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("Memeriksa...")
                    }
                } else {
                    Text("Buka Admin", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                enabled = !isVerifying,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun SetAdminPinDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onSavePin: (
        oldPin: String,
        newPin: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPins by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val visual = if (showPins) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = "Pengaturan PIN Admin",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (hasExistingPin) "Ubah PIN Admin" else "Buat PIN Admin",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (hasExistingPin) {
                        "Masukkan PIN Admin lama lalu tentukan PIN baru (4–6 angka). Semua perangkat karyawan yang terkunci tetap aman."
                    } else {
                        "PIN Admin melindungi menu Keuangan, Penjualan, & Pengaturan. Perangkat baru yang login dengan akun Google ini akan otomatis terkunci di Mode Karyawan (Nota Timbang 30)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasExistingPin) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { input ->
                            oldPin = input.filter(Char::isDigit).take(6)
                            errorMessage = null
                        },
                        label = { Text("PIN Admin Lama") },
                        singleLine = true,
                        enabled = !isSaving,
                        visualTransformation = visual,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("old_admin_pin_input")
                    )
                }

                OutlinedTextField(
                    value = newPin,
                    onValueChange = { input ->
                        newPin = input.filter(Char::isDigit).take(6)
                        errorMessage = null
                    },
                    label = { Text(if (hasExistingPin) "PIN Admin Baru (4–6 angka)" else "PIN Admin (4–6 angka)") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = visual,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPins = !showPins }) {
                            Icon(
                                imageVector = if (showPins) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPins) "Sembunyikan PIN" else "Tampilkan PIN"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_admin_pin_input")
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        confirmPin = input.filter(Char::isDigit).take(6)
                        errorMessage = null
                    },
                    label = { Text("Konfirmasi PIN Admin") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = visual,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_admin_pin_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    when {
                        hasExistingPin && oldPin.length !in 4..6 -> {
                            errorMessage = "Masukkan PIN Admin lama (4–6 angka)."
                        }
                        newPin.length !in 4..6 -> {
                            errorMessage = "PIN Admin baru harus terdiri dari 4 sampai 6 angka."
                        }
                        newPin != confirmPin -> {
                            errorMessage = "Konfirmasi PIN tidak sama dengan PIN baru."
                        }
                        else -> {
                            isSaving = true
                            errorMessage = null
                            onSavePin(
                                oldPin,
                                newPin,
                                {
                                    isSaving = false
                                    onDismiss()
                                },
                                { err ->
                                    isSaving = false
                                    errorMessage = err
                                }
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_admin_pin_button")
            ) {
                if (isSaving) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("Menyimpan...")
                    }
                } else {
                    Text("Simpan PIN", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
        }
    )
}
