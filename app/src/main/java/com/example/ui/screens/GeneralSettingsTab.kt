package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.util.AppPreferencesStore
import com.example.util.DefaultStartupView
import com.example.viewmodel.AppViewModel

@Composable
fun GeneralSettingsTab(
    appViewModel: AppViewModel,
    onDefaultStartupViewChanged: (DefaultStartupView) -> Unit = {}
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val prefsStore = remember(context) { AppPreferencesStore(context) }
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var businessName by remember(businessProfile.businessName) { mutableStateOf(businessProfile.businessName) }
    var businessAddress by remember(businessProfile.businessAddress) { mutableStateOf(businessProfile.businessAddress) }
    var businessPhone by remember(businessProfile.businessPhone) { mutableStateOf(businessProfile.businessPhone) }
    var appsScriptUrl by remember(businessProfile.appsScriptUrl) { mutableStateOf(businessProfile.appsScriptUrl) }
    var profileSavedFeedback by remember { mutableStateOf<String?>(null) }

    var selectedDefaultView by remember { mutableStateOf(prefsStore.getDefaultStartupView()) }
    var viewSavedFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(businessProfile) {
        if (businessName.isBlank() && businessProfile.businessName.isNotBlank()) {
            businessName = businessProfile.businessName
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = adaptive.maxContentWidth),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card 1: Edit Nama Usaha & Identitas Struk
            item(key = "general_business_profile_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Nama Usaha & Identitas Struk",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tampil di beranda aplikasi, struk thermal, Nota Antaran, dan PNG WhatsApp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = businessName,
                            onValueChange = {
                                businessName = it.take(80)
                                profileSavedFeedback = null
                            },
                            label = { Text("Nama Usaha / Toko / Gudang") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("general_business_name_input")
                        )

                        OutlinedTextField(
                            value = businessAddress,
                            onValueChange = {
                                businessAddress = it.take(160)
                                profileSavedFeedback = null
                            },
                            label = { Text("Alamat Usaha (Opsional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("general_business_address_input")
                        )

                        OutlinedTextField(
                            value = businessPhone,
                            onValueChange = {
                                businessPhone = it.take(30)
                                profileSavedFeedback = null
                            },
                            label = { Text("No. Telepon / WhatsApp (Opsional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("general_business_phone_input")
                        )

                        OutlinedTextField(
                            value = appsScriptUrl,
                            onValueChange = {
                                appsScriptUrl = it.take(300)
                                profileSavedFeedback = null
                            },
                            label = { Text("URL Google Apps Script (Opsional)") },
                            placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus()
                                .testTag("general_apps_script_url_input")
                        )

                        if (profileSavedFeedback != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = profileSavedFeedback.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Button(
                            onClick = {
                                appViewModel.saveBusinessProfile(
                                    businessName = businessName,
                                    businessAddress = businessAddress,
                                    businessPhone = businessPhone,
                                    appsScriptUrl = appsScriptUrl,
                                    onComplete = {
                                        profileSavedFeedback = "Nama & identitas usaha berhasil disimpan."
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("general_save_business_profile_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Simpan Nama & Profil Usaha", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Card 2: Default View Saat Buka Aplikasi
            item(key = "general_default_view_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DashboardCustomize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tampilan Awal (Default View)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Pilih mode kerja yang langsung terbuka saat Admin membuka aplikasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DefaultViewOptionRow(
                            option = DefaultStartupView.HASIL_BUMI,
                            icon = Icons.Filled.Agriculture,
                            selected = selectedDefaultView == DefaultStartupView.HASIL_BUMI,
                            testTag = "general_default_view_hasil_bumi",
                            onSelect = {
                                selectedDefaultView = DefaultStartupView.HASIL_BUMI
                                prefsStore.setDefaultStartupView(DefaultStartupView.HASIL_BUMI)
                                onDefaultStartupViewChanged(DefaultStartupView.HASIL_BUMI)
                                viewSavedFeedback = "Tampilan awal diatur ke Mode Timbang Hasil Bumi."
                            }
                        )

                        DefaultViewOptionRow(
                            option = DefaultStartupView.TOKO,
                            icon = Icons.Filled.Storefront,
                            selected = selectedDefaultView == DefaultStartupView.TOKO,
                            testTag = "general_default_view_toko",
                            onSelect = {
                                selectedDefaultView = DefaultStartupView.TOKO
                                prefsStore.setDefaultStartupView(DefaultStartupView.TOKO)
                                onDefaultStartupViewChanged(DefaultStartupView.TOKO)
                                viewSavedFeedback = "Tampilan awal diatur ke Mode Jualan Toko (POS)."
                            }
                        )

                        DefaultViewOptionRow(
                            option = DefaultStartupView.DUAL_VIEW_TABLET,
                            icon = Icons.Filled.ViewSidebar,
                            selected = selectedDefaultView == DefaultStartupView.DUAL_VIEW_TABLET,
                            testTag = "general_default_view_dual_tablet",
                            onSelect = {
                                selectedDefaultView = DefaultStartupView.DUAL_VIEW_TABLET
                                prefsStore.setDefaultStartupView(DefaultStartupView.DUAL_VIEW_TABLET)
                                onDefaultStartupViewChanged(DefaultStartupView.DUAL_VIEW_TABLET)
                                viewSavedFeedback = if (adaptive.isDualViewCapable) {
                                    "Tampilan awal diatur ke Dual-View Tablet."
                                } else {
                                    "Tersimpan (Dual-View aktif di Tablet; di HP tetap mulai di Hasil Bumi)."
                                }
                            }
                        )

                        if (viewSavedFeedback != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = viewSavedFeedback.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun DefaultViewOptionRow(
    option: DefaultStartupView,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onSelect: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.primaryContainer.copy(alpha = 0.42f) else cs.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) cs.primary else cs.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onSelect)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onSelect
            )
            Icon(
                imageVector = icon,
                contentDescription = option.title,
                tint = if (selected) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}
