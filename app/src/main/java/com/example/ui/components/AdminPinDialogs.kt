package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.reauthenticateOwnerGoogleAccount
import com.example.util.PinSecurityHelper
import com.example.viewmodel.AppViewModel

@Composable
fun AdminPinUnlockDialog(
    onDismiss: () -> Unit,
    onVerifyPin: (pin: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onForgotPinClick: (() -> Unit)? = null
) {
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    KeyboardAwareFormDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        title = "Buka Akses Admin",
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.LockOpen,
                contentDescription = "Buka Akses Admin",
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        actions = {
            OutlinedButton(
                enabled = !isVerifying,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
            Button(
                enabled = !isVerifying && PinSecurityHelper.isValidPinFormat(pin),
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
        }
    ) {
        Text(
            text = "Masukkan PIN Admin (4–8 karakter angka/huruf) untuk membuka akses penuh Dashboard, Buku Besar, Penjualan, dan Pengaturan di perangkat ini.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { input ->
                pin = PinSecurityHelper.sanitizePinInput(input)
                errorMessage = null
            },
            label = { Text("PIN Admin (4-8 karakter)") },
            placeholder = { Text("Angka / huruf (4-8 karakter)") },
            singleLine = true,
            enabled = !isVerifying,
            isError = errorMessage != null,
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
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
                .bringIntoViewOnFocus()
                .testTag("admin_pin_unlock_input")
        )
        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (onForgotPinClick != null) {
            TextButton(
                onClick = onForgotPinClick,
                enabled = !isVerifying,
                modifier = Modifier.testTag("admin_pin_unlock_forgot_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.LockReset,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lupa PIN? Setel Ulang via Akun Google")
            }
        }
    }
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
    ) -> Unit,
    onForgotPinClick: (() -> Unit)? = null
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPins by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val visual = if (showPins) VisualTransformation.None else PasswordVisualTransformation()

    KeyboardAwareFormDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = if (hasExistingPin) "Ubah PIN Admin (4–8 Karakter)" else "Buat PIN Admin (4–8 Karakter)",
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = "Pengaturan PIN Admin",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        actions = {
            OutlinedButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
            Button(
                enabled = !isSaving,
                onClick = {
                    when {
                        hasExistingPin && !PinSecurityHelper.isValidPinFormat(oldPin) -> {
                            errorMessage = "Masukkan PIN Admin lama terlebih dahulu."
                        }
                        !PinSecurityHelper.isValidNewAdminPinFormat(newPin) -> {
                            errorMessage = "PIN Admin baru harus 4–8 karakter (angka atau huruf kecil/besar)."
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
        }
    ) {
        Text(
            text = if (hasExistingPin) {
                "Masukkan PIN Admin lama lalu tentukan PIN baru 4–8 karakter (boleh angka dan huruf kecil/besar). PIN ini juga melindungi penghapusan riwayat transaksi."
            } else {
                "PIN Admin (4–8 karakter: angka/huruf) melindungi penghapusan riwayat transaksi, Stok Awal, menu Keuangan, Penjualan, & pairing HP Karyawan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (hasExistingPin) {
            OutlinedTextField(
                value = oldPin,
                onValueChange = { input ->
                    oldPin = PinSecurityHelper.sanitizePinInput(input)
                    errorMessage = null
                },
                label = { Text("PIN Admin Lama") },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = visual,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("old_admin_pin_input")
            )
        }

        OutlinedTextField(
            value = newPin,
            onValueChange = { input ->
                newPin = PinSecurityHelper.sanitizePinInput(input)
                errorMessage = null
            },
            label = { Text(if (hasExistingPin) "PIN Admin Baru (4-8 karakter)" else "PIN Admin (4-8 karakter)") },
            placeholder = { Text("Contoh: 1234 atau Bos99") },
            singleLine = true,
            enabled = !isSaving,
            visualTransformation = visual,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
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
                .bringIntoViewOnFocus()
                .testTag("new_admin_pin_input")
        )

        OutlinedTextField(
            value = confirmPin,
            onValueChange = { input ->
                confirmPin = PinSecurityHelper.sanitizePinInput(input)
                errorMessage = null
            },
            label = { Text("Konfirmasi PIN Admin (4-8 karakter)") },
            singleLine = true,
            enabled = !isSaving,
            visualTransformation = visual,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("confirm_admin_pin_input")
        )

        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (hasExistingPin && onForgotPinClick != null) {
            TextButton(
                onClick = onForgotPinClick,
                enabled = !isSaving,
                modifier = Modifier.testTag("set_admin_pin_forgot_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.LockReset,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lupa PIN Lama? Setel Ulang via Akun Google")
            }
        }
    }
}

/**
 * Verification dialog requiring the 4-digit Admin PIN before deleting any transaction/history record.
 * If Admin PIN has never been configured yet, guides the owner to create a 4-digit PIN first.
 * Includes a "Lupa PIN? Setel Ulang via Akun Google" recovery path.
 */
@Composable
fun AdminPinDeleteConfirmDialog(
    appViewModel: AppViewModel,
    itemTitle: String,
    itemDescription: String,
    onDismiss: () -> Unit,
    onDeleteAuthorized: () -> Unit
) {
    val profile = appViewModel.businessProfile.value
    val hasAdminPin = profile.hasAdminPin
    var showCreatePinDialog by remember { mutableStateOf(false) }
    var showForgotPinDialog by remember { mutableStateOf(false) }

    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    if (showCreatePinDialog) {
        SetAdminPinDialog(
            hasExistingPin = false,
            onDismiss = { showCreatePinDialog = false },
            onSavePin = { oldPin, newPin, onSuccess, onError ->
                appViewModel.setOrUpdateAdminPin(
                    newPin = newPin,
                    currentPinIfRequired = oldPin,
                    onSuccess = {
                        showCreatePinDialog = false
                        onSuccess()
                    },
                    onError = onError
                )
            }
        )
        return
    }

    if (showForgotPinDialog) {
        ForgotAdminPinResetDialog(
            appViewModel = appViewModel,
            onDismiss = { showForgotPinDialog = false },
            onResetSuccess = {
                showForgotPinDialog = false
                pin = ""
                errorMessage = null
            }
        )
        return
    }

    if (!hasAdminPin) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("PIN Admin Diperlukan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Untuk keamanan data pembukuan, penghapusan \"$itemTitle\" memerlukan PIN Admin (4–8 karakter).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Anda belum mengatur PIN Admin. Buat PIN 4–8 karakter sekarang agar riwayat transaksi terlindungi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showCreatePinDialog = true },
                    modifier = Modifier.testTag("delete_guard_create_pin_button")
                ) {
                    Text("Buat PIN Admin", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        )
        return
    }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Konfirmasi Hapus (PIN Admin)",
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.DeleteForever,
                contentDescription = "Hapus dengan PIN Admin",
                tint = MaterialTheme.colorScheme.error
            )
        },
        actions = {
            OutlinedButton(onClick = onDismiss) {
                Text("Batal")
            }
            Button(
                enabled = PinSecurityHelper.isValidPinFormat(pin),
                onClick = {
                    appViewModel.verifyAdminPinForAction(
                        enteredPin = pin,
                        onSuccess = {
                            onDeleteAuthorized()
                        },
                        onError = { err ->
                            errorMessage = err
                            pin = ""
                        }
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("admin_pin_delete_confirm_button")
            ) {
                Text("Hapus Data", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = itemTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = itemDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        OutlinedTextField(
            value = pin,
            onValueChange = { input ->
                pin = PinSecurityHelper.sanitizePinInput(input)
                errorMessage = null
            },
            label = { Text("Masukkan PIN Admin (4-8 karakter)") },
            placeholder = { Text("Angka / huruf") },
            singleLine = true,
            isError = errorMessage != null,
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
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
                .bringIntoViewOnFocus()
                .testTag("admin_pin_delete_input")
        )

        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        TextButton(
            onClick = { showForgotPinDialog = true },
            modifier = Modifier.testTag("admin_pin_delete_forgot_button")
        ) {
            Icon(
                imageVector = Icons.Filled.LockReset,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Lupa PIN? Setel Ulang via Akun Google")
        }
    }
}

/**
 * Forgot Admin PIN recovery flow:
 * 1) Re-authenticates the active owner Google account via CredentialManager + FirebaseAuth.
 * 2) Allows entering & confirming a fresh 4-digit Admin PIN.
 */
@Composable
fun ForgotAdminPinResetDialog(
    appViewModel: AppViewModel,
    onDismiss: () -> Unit,
    onResetSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val ownerEmail = appViewModel.currentUserEmail

    var isVerifyingGoogle by remember { mutableStateOf(false) }
    var verifiedEmail by remember { mutableStateOf<String?>(null) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPins by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val visual = if (showPins) VisualTransformation.None else PasswordVisualTransformation()

    KeyboardAwareFormDialog(
        onDismissRequest = { if (!isVerifyingGoogle && !isSaving) onDismiss() },
        title = "Setel Ulang PIN Admin",
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.LockReset,
                contentDescription = "Setel Ulang PIN Admin",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        actions = {
            OutlinedButton(
                enabled = !isVerifyingGoogle && !isSaving,
                onClick = onDismiss
            ) {
                Text("Batal")
            }
            if (verifiedEmail == null) {
                Button(
                    enabled = !isVerifyingGoogle,
                    onClick = {
                        isVerifyingGoogle = true
                        errorMessage = null
                        reauthenticateOwnerGoogleAccount(
                            context = context,
                            credentialManager = credentialManager,
                            expectedEmail = ownerEmail,
                            scope = scope,
                            onVerified = { email ->
                                isVerifyingGoogle = false
                                verifiedEmail = email
                            },
                            onError = { err ->
                                isVerifyingGoogle = false
                                errorMessage = err
                            }
                        )
                    },
                    modifier = Modifier.testTag("forgot_pin_verify_google_button")
                ) {
                    if (isVerifyingGoogle) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memverifikasi...")
                    } else {
                        Text("Verifikasi Akun Google", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        when {
                            !PinSecurityHelper.isValidNewAdminPinFormat(newPin) -> errorMessage = "PIN Admin baru harus 4–8 karakter (angka/huruf)."
                            newPin != confirmPin -> errorMessage = "Konfirmasi PIN tidak sama."
                            else -> {
                                isSaving = true
                                errorMessage = null
                                appViewModel.resetAdminPinAfterGoogleReAuth(
                                    verifiedGoogleEmail = verifiedEmail.orEmpty(),
                                    newPin = newPin,
                                    onSuccess = {
                                        isSaving = false
                                        onResetSuccess()
                                    },
                                    onError = { err ->
                                        isSaving = false
                                        errorMessage = err
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("forgot_pin_save_new_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menyimpan...")
                    } else {
                        Text("Simpan PIN Baru", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        if (verifiedEmail == null) {
            Text(
                text = "Untuk menyetel ulang PIN Admin yang lupa, verifikasi ulang kepemilikan akun Google yang sedang aktif:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GppGood,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = ownerEmail.ifBlank { "Akun Google Pemilik" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Text(
                text = "Setelah verifikasi Google berhasil, Anda dapat langsung membuat PIN Admin (4–8 karakter) yang baru.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GppGood,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Terverifikasi: $verifiedEmail",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            OutlinedTextField(
                value = newPin,
                onValueChange = { input ->
                    newPin = PinSecurityHelper.sanitizePinInput(input)
                    errorMessage = null
                },
                label = { Text("PIN Admin Baru (4-8 karakter)") },
                placeholder = { Text("Contoh: 1234 atau Bos99") },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = visual,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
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
                    .bringIntoViewOnFocus()
                    .testTag("forgot_pin_new_input")
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { input ->
                    confirmPin = PinSecurityHelper.sanitizePinInput(input)
                    errorMessage = null
                },
                label = { Text("Konfirmasi PIN Baru (4-8 karakter)") },
                singleLine = true,
                enabled = !isSaving,
                visualTransformation = visual,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("forgot_pin_confirm_input")
            )
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/**
 * Startup reminder shown every time the Admin opens the app if Admin PIN has never been configured.
 */
@Composable
fun AdminPinSetupReminderDialog(
    onSetupNow: () -> Unit,
    onLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = "Pengingat PIN Admin",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Atur PIN Admin (4–8 Karakter)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PIN Admin belum pernah diatur pada akun usaha ini. Anda dapat menggunakan 4–8 karakter (angka dan/atau huruf).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "PIN Admin melindungi penghapusan riwayat transaksi agar tidak terhapus tidak sengaja, serta dapat disetel ulang kapan saja melalui verifikasi Akun Google pemilik.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSetupNow,
                modifier = Modifier.testTag("reminder_setup_admin_pin_button")
            ) {
                Text("Atur PIN Sekarang", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier.testTag("reminder_setup_admin_pin_later_button")
            ) {
                Text("Nanti Saja")
            }
        }
    )
}
