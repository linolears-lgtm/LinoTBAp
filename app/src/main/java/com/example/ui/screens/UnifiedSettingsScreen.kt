package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BusinessProfile
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.layoutstudio.LayoutStudioTab
import com.example.ui.screens.receiptdesign.ReceiptDesignStudioTab
import com.example.ui.screens.voice.VoiceAssistantSettingsTab
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.util.DefaultStartupView
import com.example.util.SecureKeyStore
import com.example.viewmodel.AppViewModel

enum class SettingsTab(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    GENERAL(0, "General", Icons.Filled.Tune, "settings_tab_general"),
    COMMODITIES(1, "Jenis Barang", Icons.Filled.Inventory2, "settings_tab_commodities"),
    ACCESS_DEVICES(2, "Akses & PIN", Icons.Filled.AdminPanelSettings, "settings_tab_access"),
    DATA_BACKUP(3, "Backup & Data", Icons.Filled.CloudUpload, "settings_tab_backup"),
    UPLINE_DOWNLINE(4, "Upline & Downline", Icons.Filled.AccountTree, "settings_tab_upline"),
    VOICE_AI(5, "Asisten AI & Suara", Icons.Filled.RecordVoiceOver, "settings_tab_voice_ai"),
    RECEIPT_DESIGN(6, "Desain Nota", Icons.Filled.ReceiptLong, "settings_tab_receipt_design"),
    LAYOUT_STUDIO(7, "Tata Letak", Icons.Filled.DashboardCustomize, "settings_tab_layout_studio");

    companion object {
        fun fromIndex(index: Int): SettingsTab = entries.getOrElse(index) { GENERAL }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedSettingsScreen(
    appViewModel: AppViewModel,
    initialTab: Int = SettingsTab.GENERAL.index,
    canImportRestore: Boolean = true,
    onRequireActiveSubscription: (String) -> Unit = {},
    onVoiceEnabledChanged: (Boolean) -> Unit = {},
    onDefaultStartupViewChanged: (DefaultStartupView) -> Unit = {},
    onSyncDeltaNow: (() -> Unit)? = null,
    onNavigateBack: () -> Unit
) {
    val adaptive = LocalAdaptiveLayout.current
    val context = LocalContext.current
    val secureKeyStore = remember(context) { SecureKeyStore(context) }
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, SettingsTab.entries.lastIndex)) }
    var showBusinessProfileDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialTab) {
        selectedTabIndex = initialTab.coerceIn(0, SettingsTab.entries.lastIndex)
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Pengaturan",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = businessProfile.businessName.ifBlank { "UD. Nota Timbang Hasil Bumi" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("unified_settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(50)
                            )
                            .clickable { showBusinessProfileDialog = true }
                            .testTag("settings_business_profile_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storefront,
                                contentDescription = "Pengaturan Usaha dan Struk",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Usaha & Struk",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 12.dp
            ) {
                SettingsTab.entries.forEach { tab ->
                    SettingsTabItem(
                        tab = tab,
                        selected = selectedTabIndex == tab.index,
                        onClick = { selectedTabIndex = tab.index }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (SettingsTab.fromIndex(selectedTabIndex)) {
                    SettingsTab.GENERAL -> GeneralSettingsTab(
                        appViewModel = appViewModel,
                        onDefaultStartupViewChanged = onDefaultStartupViewChanged
                    )
                    SettingsTab.COMMODITIES -> CommodityManagerScreen(
                        appViewModel = appViewModel,
                        onNavigateBack = onNavigateBack,
                        embedded = true
                    )
                    SettingsTab.ACCESS_DEVICES -> DeviceAccessScreen(
                        appViewModel = appViewModel,
                        onNavigateBack = onNavigateBack,
                        embedded = true
                    )
                    SettingsTab.DATA_BACKUP -> DataBackupScreen(
                        appViewModel = appViewModel,
                        onNavigateBack = onNavigateBack,
                        embedded = true,
                        canImportRestore = canImportRestore,
                        onRequireActiveSubscription = onRequireActiveSubscription,
                        onSyncDeltaNow = onSyncDeltaNow
                    )
                    SettingsTab.UPLINE_DOWNLINE -> UplineDownlineScreen(
                        appViewModel = appViewModel,
                        onNavigateBack = onNavigateBack,
                        embedded = true
                    )
                    SettingsTab.VOICE_AI -> VoiceAssistantSettingsTab(
                        secureKeyStore = secureKeyStore,
                        onVoiceEnabledChanged = onVoiceEnabledChanged
                    )
                    SettingsTab.RECEIPT_DESIGN -> ReceiptDesignStudioTab(
                        appViewModel = appViewModel
                    )
                    SettingsTab.LAYOUT_STUDIO -> LayoutStudioTab(
                        appViewModel = appViewModel
                    )
                }
            }
        }
    }

    if (showBusinessProfileDialog) {
        BusinessProfileEditorDialog(
            profile = businessProfile,
            onDismiss = { showBusinessProfileDialog = false },
            onSave = { name, address, phone, scriptUrl ->
                appViewModel.saveBusinessProfile(
                    businessName = name,
                    businessAddress = address,
                    businessPhone = phone,
                    appsScriptUrl = scriptUrl,
                    onComplete = { showBusinessProfileDialog = false }
                )
            }
        )
    }
}

@Composable
private fun SettingsTabItem(
    tab: SettingsTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tab.testTag),
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

@Composable
fun BusinessProfileEditorDialog(
    profile: BusinessProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember(profile) { mutableStateOf(profile.businessName) }
    var address by remember(profile) { mutableStateOf(profile.businessAddress) }
    var phone by remember(profile) { mutableStateOf(profile.businessPhone) }
    var scriptUrl by remember(profile) { mutableStateOf(profile.appsScriptUrl) }

    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Pengaturan Usaha & Struk",
        subtitle = "Tampil pada bagian atas struk thermal, gambar PNG, dan ringkasan WhatsApp.",
        actions = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
            Button(
                onClick = { onSave(name, address, phone, scriptUrl) },
                modifier = Modifier.testTag("save_business_profile_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = { Text("Nama Usaha / Gudang") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_name_input")
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.take(160) },
            label = { Text("Alamat Singkat (Opsional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_address_input")
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.take(30) },
            label = { Text("No. Telepon / WhatsApp (Opsional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("business_phone_input")
        )
        OutlinedTextField(
            value = scriptUrl,
            onValueChange = { scriptUrl = it.take(300) },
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
                .testTag("apps_script_url_input")
        )
    }
}
