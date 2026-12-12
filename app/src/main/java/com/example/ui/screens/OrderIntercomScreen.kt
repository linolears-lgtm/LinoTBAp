package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.IntercomSession
import com.example.data.model.IntercomTargetOption
import com.example.data.model.TeamOrder
import com.example.domain.Formatters
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.CoordinationViewModel
import com.example.viewmodel.IntercomUiState
import com.example.viewmodel.OrderDraftEditorState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderIntercomScreen(
    appViewModel: AppViewModel,
    coordinationViewModel: CoordinationViewModel,
    initialTab: Int = 0,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val staffMembers by appViewModel.staffMembers.collectAsStateWithLifecycle()
    val registeredDevices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val teamOrders by coordinationViewModel.teamOrders.collectAsStateWithLifecycle()
    val intercomSessions by coordinationViewModel.intercomSessions.collectAsStateWithLifecycle()
    val orderDraft by coordinationViewModel.orderDraft.collectAsStateWithLifecycle()
    val intercomState by coordinationViewModel.intercomState.collectAsStateWithLifecycle()
    val toastMessage by coordinationViewModel.toastMessage.collectAsStateWithLifecycle()
    val pendingSharedUri by coordinationViewModel.pendingSharedImageEvent.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val targetOptions = remember(staffMembers, registeredDevices) {
        coordinationViewModel.buildTargetOptions(staffMembers, registeredDevices)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coordinationViewModel.loadImageForOrderDraft(uri = uri, autoRunAi = true)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin mikrofon diperlukan untuk Intercom 2 arah & Uji Mic.")
            }
        }
        pendingMicAction = null
    }

    fun runWithMicPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(pendingSharedUri) {
        if (pendingSharedUri != null) {
            selectedTab = 0
            coordinationViewModel.consumePendingSharedImageEvent()
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            coordinationViewModel.clearToast()
        }
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Order & Intercom Tim",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Teruskan Order Tanpa Harga • Intercom 2 Arah Multi-Karyawan",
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
                                .testTag("order_intercom_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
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
                .scaffoldImeContentPadding(innerPadding)
        ) {
            if (adaptive.useSplitPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                    ) {
                        OrderForwardingPane(
                            orderDraft = orderDraft,
                            teamOrders = teamOrders,
                            targetOptions = targetOptions,
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onExtractGemini = { coordinationViewModel.extractOrderWithGemini() },
                            onExtractOffline = { coordinationViewModel.extractOrderOfflineMlKit() },
                            onUpdateHeader = { num, rec, note ->
                                coordinationViewModel.updateOrderDraftHeader(num, rec, note)
                            },
                            onAddItem = { name, qty -> coordinationViewModel.addManualOrderItem(name, qty) },
                            onUpdateItem = { id, name, qty -> coordinationViewModel.updateOrderDraftItem(id, name, qty) },
                            onRemoveItem = { id -> coordinationViewModel.removeOrderDraftItem(id) },
                            onToggleTarget = { id -> coordinationViewModel.toggleOrderTargetMember(id) },
                            onClearDraft = { coordinationViewModel.clearOrderDraft() },
                            onSendOrder = { coordinationViewModel.sendTeamOrder() },
                            onOpenOrderImage = { order -> coordinationViewModel.openOrderImage(order) },
                            onDeleteOrder = { order -> coordinationViewModel.deleteOrder(order) }
                        )
                    }

                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                    ) {
                        IntercomControlPane(
                            intercomState = intercomState,
                            sessions = intercomSessions,
                            targetOptions = targetOptions,
                            onToggleTarget = { id -> coordinationViewModel.toggleIntercomTarget(id) },
                            onStartCall = { runWithMicPermission { coordinationViewModel.startAdminIntercomCall() } },
                            onToggleMicTest = {
                                if (intercomState.isTestingMic) {
                                    coordinationViewModel.toggleMicTest()
                                } else {
                                    runWithMicPermission { coordinationViewModel.toggleMicTest() }
                                }
                            },
                            onAnswerSession = { session ->
                                runWithMicPermission { coordinationViewModel.answerIntercomSession(session) }
                            },
                            onToggleMute = { coordinationViewModel.toggleIntercomMute() },
                            onToggleSpeaker = { coordinationViewModel.toggleIntercomSpeaker() },
                            onEndCall = { coordinationViewModel.endActiveIntercomSession() }
                        )
                    }
                }
            } else {
                SecondaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.testTag("tab_order_forwarding"),
                        text = { Text("Teruskan Order (${teamOrders.size})", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.testTag("tab_intercom_2way"),
                        text = {
                            val liveCount = intercomSessions.count { it.liveNow }
                            Text(
                                text = if (liveCount > 0) "Intercom • LIVE" else "Intercom 2 Arah",
                                maxLines = 1
                            )
                        }
                    )
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = adaptive.maxContentWidth)
                    ) {
                        if (selectedTab == 0) {
                            OrderForwardingPane(
                                orderDraft = orderDraft,
                                teamOrders = teamOrders,
                                targetOptions = targetOptions,
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onExtractGemini = { coordinationViewModel.extractOrderWithGemini() },
                                onExtractOffline = { coordinationViewModel.extractOrderOfflineMlKit() },
                                onUpdateHeader = { num, rec, note ->
                                    coordinationViewModel.updateOrderDraftHeader(num, rec, note)
                                },
                                onAddItem = { name, qty -> coordinationViewModel.addManualOrderItem(name, qty) },
                                onUpdateItem = { id, name, qty -> coordinationViewModel.updateOrderDraftItem(id, name, qty) },
                                onRemoveItem = { id -> coordinationViewModel.removeOrderDraftItem(id) },
                                onToggleTarget = { id -> coordinationViewModel.toggleOrderTargetMember(id) },
                                onClearDraft = { coordinationViewModel.clearOrderDraft() },
                                onSendOrder = { coordinationViewModel.sendTeamOrder() },
                                onOpenOrderImage = { order -> coordinationViewModel.openOrderImage(order) },
                                onDeleteOrder = { order -> coordinationViewModel.deleteOrder(order) }
                            )
                        } else {
                            IntercomControlPane(
                                intercomState = intercomState,
                                sessions = intercomSessions,
                                targetOptions = targetOptions,
                                onToggleTarget = { id -> coordinationViewModel.toggleIntercomTarget(id) },
                                onStartCall = { runWithMicPermission { coordinationViewModel.startAdminIntercomCall() } },
                                onToggleMicTest = {
                                    if (intercomState.isTestingMic) {
                                        coordinationViewModel.toggleMicTest()
                                    } else {
                                        runWithMicPermission { coordinationViewModel.toggleMicTest() }
                                    }
                                },
                                onAnswerSession = { session ->
                                    runWithMicPermission { coordinationViewModel.answerIntercomSession(session) }
                                },
                                onToggleMute = { coordinationViewModel.toggleIntercomMute() },
                                onToggleSpeaker = { coordinationViewModel.toggleIntercomSpeaker() },
                                onEndCall = { coordinationViewModel.endActiveIntercomSession() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderForwardingPane(
    orderDraft: OrderDraftEditorState,
    teamOrders: List<TeamOrder>,
    targetOptions: List<IntercomTargetOption>,
    onPickPhoto: () -> Unit,
    onExtractGemini: () -> Unit,
    onExtractOffline: () -> Unit,
    onUpdateHeader: (String, String, String) -> Unit,
    onAddItem: (String, String) -> Unit,
    onUpdateItem: (String, String, String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onToggleTarget: (String) -> Unit,
    onClearDraft: () -> Unit,
    onSendOrder: () -> Unit,
    onOpenOrderImage: (TeamOrder) -> Unit,
    onDeleteOrder: (TeamOrder) -> Unit
) {
    var newItemName by remember { mutableStateOf("") }
    var newItemQty by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Teruskan Gambar Nota Order (Tanpa Harga)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Pilih foto dari Galeri atau Bagikan langsung dari WhatsApp. Semua Rp, harga satuan & total otomatis dibuang.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (orderDraft.previewBitmap != null || orderDraft.items.isNotEmpty() || orderDraft.recipientName.isNotBlank()) {
                            TextButton(onClick = onClearDraft) {
                                Text("Reset")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickPhoto,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_order_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pilih Foto Order", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    if (orderDraft.previewBitmap != null) {
                        Image(
                            bitmap = orderDraft.previewBitmap.asImageBitmap(),
                            contentDescription = "Pratinjau foto nota order",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onExtractGemini,
                                enabled = !orderDraft.isExtracting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("extract_order_gemini_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ekstrak AI", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onExtractOffline,
                                enabled = !orderDraft.isExtracting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("extract_order_offline_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DocumentScanner,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Baca Cepat Offline", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    AnimatedVisibility(visible = orderDraft.isExtracting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Membaca daftar barang & menyaring harga...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    if (orderDraft.extractionSource.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Sumber ekstraksi: ${orderDraft.extractionSource} • Harga otomatis dibuang",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!orderDraft.errorMessage.isNullOrBlank()) {
                        Text(
                            text = orderDraft.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = orderDraft.recipientName,
                            onValueChange = { onUpdateHeader(orderDraft.orderNumber, it, orderDraft.note) },
                            label = { Text("Kepada / Tujuan") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .weight(1.3f)
                                .bringIntoViewOnFocus()
                                .testTag("order_recipient_input")
                        )
                        OutlinedTextField(
                            value = orderDraft.orderNumber,
                            onValueChange = { onUpdateHeader(it, orderDraft.recipientName, orderDraft.note) },
                            label = { Text("No. Order") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .weight(0.9f)
                                .bringIntoViewOnFocus()
                                .testTag("order_number_input")
                        )
                    }

                    OutlinedTextField(
                        value = orderDraft.note,
                        onValueChange = { onUpdateHeader(orderDraft.orderNumber, orderDraft.recipientName, it) },
                        label = { Text("Catatan Gudang (tanpa harga)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .testTag("order_note_input")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "DAFTAR BARANG (${orderDraft.items.size} ITEM)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )

                    orderDraft.items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = item.name,
                                onValueChange = { onUpdateItem(item.id, it, item.qtyText) },
                                label = { Text("Barang #${idx + 1}") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .bringIntoViewOnFocus()
                            )
                            OutlinedTextField(
                                value = item.qtyText,
                                onValueChange = { onUpdateItem(item.id, item.name, it) },
                                label = { Text("Jumlah") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.8f)
                                    .bringIntoViewOnFocus()
                            )
                            IconButton(
                                onClick = { onRemoveItem(item.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Hapus item",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newItemName,
                            onValueChange = { newItemName = it },
                            label = { Text("Tambah barang manual") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.4f)
                                .bringIntoViewOnFocus()
                                .testTag("order_add_item_name_input")
                        )
                        OutlinedTextField(
                            value = newItemQty,
                            onValueChange = { newItemQty = it },
                            label = { Text("Qty / Krg") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.8f)
                                .bringIntoViewOnFocus()
                                .testTag("order_add_item_qty_input")
                        )
                        IconButton(
                            onClick = {
                                if (newItemName.trim().isNotEmpty()) {
                                    onAddItem(newItemName.trim(), newItemQty.trim())
                                    newItemName = ""
                                    newItemQty = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("order_add_item_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Tambah baris barang",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "TUJUAN KARYAWAN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = orderDraft.selectedTargetIds.isEmpty(),
                            onClick = { onToggleTarget("ALL") },
                            label = { Text("Semua Karyawan") },
                            modifier = Modifier.testTag("order_target_all_chip")
                        )
                        targetOptions.forEach { option ->
                            FilterChip(
                                selected = option.id in orderDraft.selectedTargetIds,
                                onClick = { onToggleTarget(option.id) },
                                label = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Button(
                        onClick = onSendOrder,
                        enabled = !orderDraft.isSending && (orderDraft.items.isNotEmpty() || orderDraft.compressedImageBase64 != null),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("send_team_order_button")
                    ) {
                        if (orderDraft.isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kirim Order Tanpa Harga ke Karyawan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "ORDER TERKIRIM & PROGRES CEKLIS (${teamOrders.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (teamOrders.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada order yang diteruskan ke karyawan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(teamOrders, key = { it.id }) { order ->
                SentOrderStatusCard(
                    order = order,
                    onOpenImage = { onOpenOrderImage(order) },
                    onDelete = { onDeleteOrder(order) }
                )
            }
        }
    }
}

@Composable
private fun SentOrderStatusCard(
    order: TeamOrder,
    onOpenImage: () -> Unit,
    onDelete: () -> Unit
) {
    val total = order.items.size
    val checked = order.checkedCount
    val done = order.completed || (total > 0 && checked == total)
    val accent = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.4f), MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(order.recipientName.ifBlank { "Order Gudang" })
                            if (order.orderNumber.isNotBlank()) append(" • #${order.orderNumber}")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatters.formatDateTime(order.createdAtMillis)} • Diterima: ${order.acknowledgedBy.size} perangkat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (done) "SELESAI" else "$checked/$total CEK",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            if (order.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${order.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            order.items.take(6).forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (item.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (item.qtyText.isNotBlank()) "${item.name} — ${item.qtyText}" else item.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (order.items.size > 6) {
                Text(
                    text = "+${order.items.size - 6} item lainnya...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (order.hasImage) {
                    OutlinedButton(
                        onClick = onOpenImage,
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lihat Foto")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus order",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntercomControlPane(
    intercomState: IntercomUiState,
    sessions: List<IntercomSession>,
    targetOptions: List<IntercomTargetOption>,
    onToggleTarget: (String) -> Unit,
    onStartCall: () -> Unit,
    onToggleMicTest: () -> Unit,
    onAnswerSession: (IntercomSession) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val activeSession = intercomState.activeSession
        if (activeSession != null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                        .testTag("admin_active_intercom_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "INTERCOM 2 ARAH AKTIF",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = intercomState.statusNote ?: "Terhubung • ${activeSession.answeredBy.size} menjawab",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Mic Anda", style = MaterialTheme.typography.labelSmall)
                            LinearProgressIndicator(
                                progress = { intercomState.localRms.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = if (intercomState.remoteSpeakerName.isNotBlank()) "Suara Masuk (${intercomState.remoteSpeakerName})" else "Suara Masuk",
                                style = MaterialTheme.typography.labelSmall
                            )
                            LinearProgressIndicator(
                                progress = { intercomState.remoteRms.coerceIn(0f, 1f) },
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("intercom_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (intercomState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (intercomState.isMuted) "Buka Mic" else "Bisukan", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onToggleSpeaker,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("intercom_speaker_button")
                            ) {
                                Icon(
                                    imageVector = if (intercomState.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (intercomState.isSpeakerOn) "Speaker" else "Earpiece", maxLines = 1)
                            }
                        }

                        Button(
                            onClick = onEndCall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("intercom_end_call_button")
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Akhiri Panggilan Intercom", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Panggil 1 atau Banyak Karyawan Sekaligus",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Panggilan dari Admin memunculkan layar penuh + nada panggil di HP Karyawan. Sebaliknya, panggilan dari Karyawan masuk secara senyap di HP Admin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = intercomState.selectedTargetIds.isEmpty(),
                            onClick = { onToggleTarget("ALL") },
                            label = { Text("Semua Karyawan") },
                            modifier = Modifier.testTag("intercom_target_all_chip")
                        )
                        targetOptions.forEach { option ->
                            FilterChip(
                                selected = option.id in intercomState.selectedTargetIds,
                                onClick = { onToggleTarget(option.id) },
                                label = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartCall,
                            enabled = activeSession == null,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(50.dp)
                                .testTag("start_admin_intercom_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Panggil Intercom", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onToggleMicTest,
                            enabled = activeSession == null,
                            modifier = Modifier
                                .weight(0.8f)
                                .height(50.dp)
                                .testTag("intercom_mic_test_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (intercomState.isTestingMic) "Stop Uji" else "Uji Mic", maxLines = 1)
                        }
                    }

                    AnimatedVisibility(visible = intercomState.isTestingMic) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Uji Mic Aktif — bicara ke mikrofon, suara akan terdengar kembali",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(
                                progress = { intercomState.localRms.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "RIWAYAT PANGGILAN INTERCOM (${sessions.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (sessions.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada sesi intercom. Pilih karyawan di atas lalu tekan Panggil Intercom.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (session.liveNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.medium
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${session.initiatorName.ifBlank { "Perangkat" }} ${if (session.isStaffCallingAdmin) "→ Admin (Senyap)" else "→ Karyawan"}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${Formatters.formatDateTime(session.startedAtMillis)} • ${if (session.liveNow) "SEDANG BERLANGSUNG" else "Selesai"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (session.liveNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (session.liveNow && activeSession?.id != session.id) {
                            Button(
                                onClick = { onAnswerSession(session) },
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Gabung")
                            }
                        }
                    }
                }
            }
        }
    }
}
