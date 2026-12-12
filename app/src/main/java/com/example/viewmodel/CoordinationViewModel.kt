package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CoordinationRepository
import com.example.data.model.DeviceAccess
import com.example.data.model.IntercomChunk
import com.example.data.model.IntercomSession
import com.example.data.model.IntercomTargetOption
import com.example.data.model.StaffMember
import com.example.data.model.TeamOrder
import com.example.data.model.TeamOrderItem
import com.example.data.model.WorkspaceAccessMode
import com.example.domain.OrderExtractorEngine
import com.example.ui.components.TeamAlertNotifier
import com.example.util.AdpcmIntercomEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class OrderDraftEditorState(
    val sourceImageUri: Uri? = null,
    val previewBitmap: Bitmap? = null,
    val compressedImageBase64: String? = null,
    val orderNumber: String = "",
    val recipientName: String = "",
    val note: String = "",
    val items: List<TeamOrderItem> = emptyList(),
    val selectedTargetIds: Set<String> = emptySet(), // empty = ALL
    val isExtracting: Boolean = false,
    val extractionSource: String = "",
    val isSending: Boolean = false,
    val errorMessage: String? = null
)

data class IntercomUiState(
    val activeSession: IntercomSession? = null,
    val joinedAudio: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isTestingMic: Boolean = false,
    val localRms: Float = 0f,
    val remoteRms: Float = 0f,
    val remoteSpeakerName: String = "",
    val selectedTargetIds: Set<String> = emptySet(), // empty = ALL
    val dismissedBannerSessionIds: Set<String> = emptySet(),
    val statusNote: String? = null
)

/**
 * Coordinates real-time Team Orders (AI/OCR price-free forwarding + checklist sync)
 * and Asymmetric 2-Way ADPCM Voice Intercom across Admin and Staff devices.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CoordinationViewModel(
    private val appContext: Context,
    private val coordinationRepository: CoordinationRepository,
    private val currentUserId: String,
    private val currentDeviceId: String,
    activeWorkspaceUidFlow: StateFlow<String>,
    accessModeFlow: StateFlow<WorkspaceAccessMode>,
    activeDeviceNameFlow: StateFlow<String>,
    private val isOnlineFlow: StateFlow<Boolean>
) : ViewModel() {

    private val workspaceUidFlow = activeWorkspaceUidFlow
    private val accessMode = accessModeFlow
    private val deviceNameFlow = activeDeviceNameFlow

    private val intercomEngine = AdpcmIntercomEngine(appContext)

    private var chunksObserverJob: Job? = null
    private val playedChunkIds = LinkedHashSet<String>()
    private val alertedOrderIds = mutableSetOf<String>()
    private var lastAlertedIntercomSessionId: String? = null
    private var initialOrdersSnapshotReceived = false
    private var initialSessionsSnapshotReceived = false

    val teamOrders: StateFlow<List<TeamOrder>> = workspaceUidFlow
        .flatMapLatest { uid -> coordinationRepository.observeTeamOrders(uid) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val intercomSessions: StateFlow<List<IntercomSession>> = workspaceUidFlow
        .flatMapLatest { uid -> coordinationRepository.observeIntercomSessions(uid) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val _orderDraft = MutableStateFlow(OrderDraftEditorState())
    val orderDraft: StateFlow<OrderDraftEditorState> = _orderDraft.asStateFlow()

    private val _intercomState = MutableStateFlow(IntercomUiState())
    val intercomState: StateFlow<IntercomUiState> = _intercomState.asStateFlow()

    private val _viewingOrderImage = MutableStateFlow<Pair<String, Bitmap?>?>(null)
    val viewingOrderImage: StateFlow<Pair<String, Bitmap?>?> = _viewingOrderImage.asStateFlow()

    private val _loadingOrderImage = MutableStateFlow(false)
    val loadingOrderImage: StateFlow<Boolean> = _loadingOrderImage.asStateFlow()

    private val _pendingSharedImageEvent = MutableStateFlow<Uri?>(null)
    val pendingSharedImageEvent: StateFlow<Uri?> = _pendingSharedImageEvent.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val myMemberKeys: Set<String>
        get() = setOf(currentUserId, currentDeviceId).filter { it.isNotBlank() }.toSet()

    val myPrimaryMemberKey: String
        get() = if (accessMode.value == WorkspaceAccessMode.STAFF_EMAIL_LINKED) currentUserId else currentDeviceId

    /** Orders targeted at this staff member (or all orders for Admin). */
    val relevantOrdersForStaff: StateFlow<List<TeamOrder>> = combine(
        teamOrders,
        accessMode
    ) { orders, mode ->
        if (mode == WorkspaceAccessMode.ADMIN) orders
        else orders.filter { it.targetsMember(myMemberKeys) }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val unacknowledgedOrderCount: StateFlow<Int> = relevantOrdersForStaff
        .combine(accessMode) { orders, mode ->
            if (mode == WorkspaceAccessMode.ADMIN) 0
            else orders.count { !it.completed && !it.acknowledgedByAny(myMemberKeys) }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 0
        )

    /**
     * Invasive incoming intercom call for Staff (Admin -> Staff).
     */
    val incomingInvasiveStaffCall: StateFlow<IntercomSession?> = combine(
        intercomSessions,
        accessMode
    ) { sessions, mode ->
        if (mode == WorkspaceAccessMode.ADMIN || mode == WorkspaceAccessMode.STAFF_REVOKED) return@combine null
        sessions.firstOrNull { session ->
            session.liveNow &&
                session.initiatorDeviceId != currentDeviceId &&
                session.targetsStaffKeys(myMemberKeys)
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    /**
     * Silent incoming intercom banner for Admin (Staff -> Admin).
     */
    val incomingSilentAdminCall: StateFlow<IntercomSession?> = combine(
        intercomSessions,
        accessMode,
        _intercomState
    ) { sessions, mode, icState ->
        if (mode != WorkspaceAccessMode.ADMIN) return@combine null
        sessions.firstOrNull { session ->
            session.liveNow &&
                session.isStaffCallingAdmin &&
                session.initiatorDeviceId != currentDeviceId &&
                session.id !in icState.dismissedBannerSessionIds
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    init {
        observeIncomingAlerts()
        observeActiveSessionSync()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun consumePendingSharedImageEvent() {
        _pendingSharedImageEvent.value = null
    }

    // ==================== SHARED IMAGE & ORDER EXTRACTION ====================

    fun onIncomingSharedImage(uri: Uri) {
        _pendingSharedImageEvent.value = uri
        loadImageForOrderDraft(uri, autoRunAi = true)
    }

    fun loadImageForOrderDraft(uri: Uri, autoRunAi: Boolean = false) {
        viewModelScope.launch {
            _orderDraft.update {
                it.copy(
                    sourceImageUri = uri,
                    errorMessage = null,
                    isExtracting = autoRunAi,
                    extractionSource = if (autoRunAi) "Memuat gambar..." else ""
                )
            }
            val prepared = withContext(Dispatchers.IO) {
                val bmp = OrderExtractorEngine.decodeScaledBitmap(appContext, uri, maxEdgePx = 1080)
                    ?: return@withContext null
                val b64 = OrderExtractorEngine.compressBitmapToBase64(bmp, maxBytes = 260_000)
                bmp to b64
            }
            if (prepared == null) {
                _orderDraft.update {
                    it.copy(
                        isExtracting = false,
                        errorMessage = "Gagal membaca gambar yang dipilih."
                    )
                }
                return@launch
            }
            _orderDraft.update {
                it.copy(
                    previewBitmap = prepared.first,
                    compressedImageBase64 = prepared.second,
                    isExtracting = false,
                    errorMessage = null
                )
            }
            if (autoRunAi) {
                extractOrderWithGemini()
            }
        }
    }

    fun extractOrderWithGemini() {
        val bmp = _orderDraft.value.previewBitmap
        if (bmp == null) {
            _orderDraft.update { it.copy(errorMessage = "Pilih gambar nota order terlebih dahulu.") }
            return
        }
        viewModelScope.launch {
            _orderDraft.update {
                it.copy(
                    isExtracting = true,
                    errorMessage = null,
                    extractionSource = "Mengekstrak item via AI Gemini (tanpa harga)..."
                )
            }
            val result = OrderExtractorEngine.extractWithGeminiAi(bmp)
            result.onSuccess { extracted ->
                _orderDraft.update { state ->
                    state.copy(
                        orderNumber = extracted.orderNumber.ifBlank { state.orderNumber },
                        recipientName = extracted.recipientName.ifBlank { state.recipientName },
                        items = extracted.items.ifEmpty { state.items },
                        isExtracting = false,
                        extractionSource = extracted.sourceLabel,
                        errorMessage = if (extracted.items.isEmpty()) {
                            "AI tidak menemukan baris barang. Silakan tambah manual atau coba Baca Cepat Offline."
                        } else null
                    )
                }
            }.onFailure { err ->
                // Automatic fallback to offline ML Kit OCR if Gemini fails or offline!
                Log.w(TAG, "Gemini extraction failed, falling back to offline OCR: ${err.message}")
                extractOrderOfflineMlKit(fallbackReason = err.localizedMessage)
            }
        }
    }

    fun extractOrderOfflineMlKit(fallbackReason: String? = null) {
        val bmp = _orderDraft.value.previewBitmap
        if (bmp == null) {
            _orderDraft.update { it.copy(errorMessage = "Pilih gambar nota order terlebih dahulu.") }
            return
        }
        viewModelScope.launch {
            _orderDraft.update {
                it.copy(
                    isExtracting = true,
                    errorMessage = null,
                    extractionSource = "Membaca teks nota secara offline (ML Kit OCR)..."
                )
            }
            val result = OrderExtractorEngine.extractOfflineWithMlKit(bmp)
            result.onSuccess { extracted ->
                val notePrefix = if (!fallbackReason.isNullOrBlank()) "Fallback OCR Offline" else extracted.sourceLabel
                _orderDraft.update { state ->
                    state.copy(
                        orderNumber = extracted.orderNumber.ifBlank { state.orderNumber },
                        recipientName = extracted.recipientName.ifBlank { state.recipientName },
                        items = extracted.items.ifEmpty { state.items },
                        isExtracting = false,
                        extractionSource = notePrefix,
                        errorMessage = if (extracted.items.isEmpty()) {
                            "Tidak ada item barang yang terbaca. Anda dapat menambah item secara manual."
                        } else null
                    )
                }
            }.onFailure { err ->
                _orderDraft.update {
                    it.copy(
                        isExtracting = false,
                        errorMessage = "Gagal membaca gambar: ${err.localizedMessage ?: "Coba tambah manual."}"
                    )
                }
            }
        }
    }

    fun updateOrderDraftHeader(orderNumber: String, recipientName: String, note: String) {
        _orderDraft.update {
            it.copy(orderNumber = orderNumber, recipientName = recipientName, note = note)
        }
    }

    fun addManualOrderItem(name: String = "", qtyText: String = "") {
        val newItem = TeamOrderItem(
            id = "m_${UUID.randomUUID().toString().take(8)}",
            name = name,
            qtyText = qtyText
        )
        _orderDraft.update { it.copy(items = it.items + newItem) }
    }

    fun updateOrderDraftItem(itemId: String, name: String, qtyText: String) {
        _orderDraft.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item.id == itemId) item.copy(name = name, qtyText = qtyText) else item
                }
            )
        }
    }

    fun removeOrderDraftItem(itemId: String) {
        _orderDraft.update { state ->
            state.copy(items = state.items.filterNot { it.id == itemId })
        }
    }

    fun toggleOrderTargetMember(memberId: String) {
        _orderDraft.update { state ->
            val next = state.selectedTargetIds.toMutableSet()
            if (memberId == "ALL") {
                next.clear()
            } else if (!next.add(memberId)) {
                next.remove(memberId)
            }
            state.copy(selectedTargetIds = next)
        }
    }

    fun clearOrderDraft() {
        _orderDraft.value = OrderDraftEditorState()
    }

    fun sendTeamOrder(onSent: () -> Unit = {}) {
        val draft = _orderDraft.value
        val validItems = draft.items.filter { it.name.isNotBlank() }
        if (validItems.isEmpty()) {
            _orderDraft.update { it.copy(errorMessage = "Tambahkan minimal 1 barang sebelum mengirim order.") }
            return
        }
        viewModelScope.launch {
            _orderDraft.update { it.copy(isSending = true, errorMessage = null) }
            val targets = if (draft.selectedTargetIds.isEmpty()) listOf("ALL") else draft.selectedTargetIds.toList()
            val result = coordinationRepository.createTeamOrder(
                orderNumber = draft.orderNumber,
                recipientName = draft.recipientName,
                note = draft.note,
                items = validItems,
                targetMemberIds = targets,
                createdByName = deviceNameFlow.value.ifBlank { "Admin" },
                imageBase64 = draft.compressedImageBase64,
                isOnline = isOnlineFlow.value
            )
            result.onSuccess {
                _orderDraft.value = OrderDraftEditorState()
                _toastMessage.value = "Order tanpa harga berhasil diteruskan ke tim (${validItems.size} item)."
                onSent()
            }.onFailure { err ->
                _orderDraft.update {
                    it.copy(
                        isSending = false,
                        errorMessage = err.localizedMessage ?: "Gagal mengirim order."
                    )
                }
            }
        }
    }

    /**
     * Forwards selected items from a Mode Toko Sales Invoice directly to Staff Checklists
     * (STRICTLY price-free) and links it to [sourceSaleId] so Delivery Notes immediately
     * deduct forwarded quantities and remind the user before printing.
     */
    fun forwardStoreSaleToStaff(
        sourceSaleId: String,
        orderNumber: String,
        recipientName: String,
        note: String,
        items: List<TeamOrderItem>,
        targetMemberIds: List<String>,
        onResult: (Result<TeamOrder>) -> Unit = {}
    ) {
        val validItems = items.filter { it.name.isNotBlank() && it.qtyNumeric > 0.0 }
        if (validItems.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Pilih minimal 1 barang untuk diteruskan ke karyawan.")))
            return
        }
        viewModelScope.launch {
            val targets = targetMemberIds.ifEmpty { listOf("ALL") }
            val result = coordinationRepository.createTeamOrder(
                orderNumber = orderNumber,
                recipientName = recipientName,
                note = note,
                items = validItems,
                targetMemberIds = targets,
                createdByName = deviceNameFlow.value.ifBlank { "Admin" },
                imageBase64 = null,
                sourceSaleId = sourceSaleId,
                isOnline = isOnlineFlow.value
            )
            result.onSuccess {
                _toastMessage.value = "Daftar barang (tanpa harga) diteruskan ke Karyawan & otomatis dipotong dari sisa Surat Jalan."
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Gagal meneruskan daftar barang ke karyawan."
            }
            onResult(result)
        }
    }

    fun acknowledgeOrder(order: TeamOrder) {
        TeamAlertNotifier.stopRepeatingAlert(appContext)
        viewModelScope.launch {
            coordinationRepository.acknowledgeTeamOrder(
                workspaceUid = workspaceUidFlow.value,
                order = order,
                memberKey = myPrimaryMemberKey,
                isOnline = isOnlineFlow.value
            )
        }
    }

    fun toggleOrderItemChecked(order: TeamOrder, itemId: String) {
        viewModelScope.launch {
            coordinationRepository.toggleTeamOrderItem(
                workspaceUid = workspaceUidFlow.value,
                order = order,
                itemId = itemId,
                checkedByName = deviceNameFlow.value.ifBlank { "Karyawan" },
                memberKey = myPrimaryMemberKey,
                isOnline = isOnlineFlow.value
            )
        }
    }

    fun deleteOrder(order: TeamOrder) {
        viewModelScope.launch {
            val result = coordinationRepository.deleteTeamOrder(
                orderId = order.id,
                hasImage = order.hasImage,
                isOnline = isOnlineFlow.value
            )
            result.onSuccess {
                _toastMessage.value = "Order dihapus."
            }
        }
    }

    fun openOrderImage(order: TeamOrder) {
        if (!order.hasImage || order.id.isBlank()) return
        viewModelScope.launch {
            _loadingOrderImage.value = true
            val result = coordinationRepository.fetchTeamOrderImage(workspaceUidFlow.value, order.id)
            val bitmap = withContext(Dispatchers.IO) {
                val b64 = result.getOrNull().orEmpty()
                if (b64.isBlank()) null
                else runCatching {
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            _loadingOrderImage.value = false
            if (bitmap != null) {
                _viewingOrderImage.value = order.id to bitmap
            } else {
                _toastMessage.value = "Gambar lampiran order tidak tersedia."
            }
        }
    }

    fun closeOrderImageViewer() {
        _viewingOrderImage.value = null
    }

    // ==================== 2-WAY INTERCOM ====================

    fun buildTargetOptions(
        staffMembers: List<StaffMember>,
        devices: List<DeviceAccess>
    ): List<IntercomTargetOption> {
        val options = mutableListOf<IntercomTargetOption>()
        staffMembers.filter { it.activeMember }.forEach { member ->
            options += IntercomTargetOption(
                id = member.staffUid.ifBlank { member.id },
                label = member.deviceName.ifBlank { member.staffEmail },
                subtitle = member.staffEmail.ifBlank { "Email Karyawan" },
                emailLinked = true
            )
        }
        devices.filter { it.resolvedRole().isStaff && it.deviceId != currentDeviceId }.forEach { dev ->
            options += IntercomTargetOption(
                id = dev.deviceId,
                label = dev.deviceName.ifBlank { "HP Karyawan" },
                subtitle = "Perangkat Kunci PIN",
                emailLinked = false
            )
        }
        return options
    }

    fun toggleIntercomTarget(memberId: String) {
        _intercomState.update { state ->
            val next = state.selectedTargetIds.toMutableSet()
            if (memberId == "ALL") {
                next.clear()
            } else if (!next.add(memberId)) {
                next.remove(memberId)
            }
            state.copy(selectedTargetIds = next)
        }
    }

    /** Admin calls 1, several, or all staff (invasive on staff devices). */
    fun startAdminIntercomCall() {
        if (_intercomState.value.activeSession != null) return
        stopMicTest()
        val selected = _intercomState.value.selectedTargetIds
        val targets = if (selected.isEmpty()) listOf("ALL") else selected.toList()
        viewModelScope.launch {
            val result = coordinationRepository.startIntercomSession(
                workspaceUid = workspaceUidFlow.value,
                initiatorDeviceId = currentDeviceId,
                initiatorName = "Admin (${deviceNameFlow.value.ifBlank { "Utama" }})",
                callingAsStaff = false,
                targetMemberIds = targets
            )
            result.onSuccess { session ->
                joinIntercomSessionAudio(session)
            }.onFailure { err ->
                _toastMessage.value = "Gagal memulai intercom: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    /** Staff calls Admin silently (non-intrusive banner + silent notification on Admin). */
    fun startStaffIntercomCallToAdmin() {
        if (_intercomState.value.activeSession != null) return
        stopMicTest()
        viewModelScope.launch {
            val result = coordinationRepository.startIntercomSession(
                workspaceUid = workspaceUidFlow.value,
                initiatorDeviceId = currentDeviceId,
                initiatorName = deviceNameFlow.value.ifBlank { "Karyawan" },
                callingAsStaff = true,
                targetMemberIds = listOf("ADMIN")
            )
            result.onSuccess { session ->
                joinIntercomSessionAudio(session)
            }.onFailure { err ->
                _toastMessage.value = "Gagal memanggil Admin: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    /** Answers an incoming Admin->Staff or Staff->Admin intercom session and joins 2-way audio. */
    fun answerIntercomSession(session: IntercomSession) {
        TeamAlertNotifier.stopRepeatingAlert(appContext)
        TeamAlertNotifier.clearAdminSilentIntercom(appContext)
        stopMicTest()
        viewModelScope.launch {
            coordinationRepository.markIntercomAnswered(
                workspaceUid = workspaceUidFlow.value,
                session = session,
                responderKey = myPrimaryMemberKey
            )
            joinIntercomSessionAudio(session)
        }
    }

    fun dismissSilentAdminBanner(sessionId: String) {
        TeamAlertNotifier.clearAdminSilentIntercom(appContext)
        _intercomState.update {
            it.copy(dismissedBannerSessionIds = it.dismissedBannerSessionIds + sessionId)
        }
    }

    fun endActiveIntercomSession(sessionOverride: IntercomSession? = null) {
        TeamAlertNotifier.stopRepeatingAlert(appContext)
        TeamAlertNotifier.clearAdminSilentIntercom(appContext)
        val session = sessionOverride ?: _intercomState.value.activeSession
        leaveAudioEngineOnly()
        if (session != null && session.id.isNotBlank()) {
            viewModelScope.launch {
                coordinationRepository.endIntercomSession(
                    workspaceUid = workspaceUidFlow.value,
                    sessionId = session.id
                )
            }
        }
    }

    fun toggleIntercomMute() {
        val next = !_intercomState.value.isMuted
        intercomEngine.muted = next
        _intercomState.update { it.copy(isMuted = next) }
    }

    fun toggleIntercomSpeaker() {
        val next = !_intercomState.value.isSpeakerOn
        intercomEngine.speakerOn = next
        _intercomState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleMicTest() {
        if (_intercomState.value.isTestingMic) {
            stopMicTest()
        } else {
            if (_intercomState.value.activeSession != null) return
            val started = intercomEngine.startLiveStream(
                loopbackTestOnly = true,
                onLocalRms = { rms -> _intercomState.update { it.copy(localRms = rms) } },
                onEncodedFrame = { _, _, _ -> }
            )
            if (started) {
                _intercomState.update { it.copy(isTestingMic = true, statusNote = "Uji Mic aktif — bicara untuk tes suara") }
            } else {
                _toastMessage.value = "Gagal memulai Uji Mic — pastikan izin mikrofon diaktifkan."
            }
        }
    }

    fun stopMicTest() {
        if (_intercomState.value.isTestingMic) {
            intercomEngine.stop()
            _intercomState.update { it.copy(isTestingMic = false, localRms = 0f, statusNote = null) }
        }
    }

    private fun joinIntercomSessionAudio(session: IntercomSession) {
        val workspaceUid = workspaceUidFlow.value
        val myName = deviceNameFlow.value.ifBlank { "Perangkat" }
        playedChunkIds.clear()
        chunksObserverJob?.cancel()

        val started = intercomEngine.startLiveStream(
            loopbackTestOnly = false,
            onLocalRms = { rms ->
                _intercomState.update { it.copy(localRms = rms) }
            },
            onEncodedFrame = { adpcmBase64, rms, seq ->
                coordinationRepository.sendIntercomChunk(
                    workspaceUid = workspaceUid,
                    sessionId = session.id,
                    senderDeviceId = currentDeviceId,
                    senderName = myName,
                    seq = seq,
                    sampleRate = AdpcmIntercomEngine.SAMPLE_RATE,
                    adpcmBase64 = adpcmBase64,
                    rmsLevel = rms
                )
            }
        )

        _intercomState.update {
            it.copy(
                activeSession = session,
                joinedAudio = started,
                isMuted = false,
                isSpeakerOn = true,
                statusNote = if (started) "Terhubung — Bicara 2 Arah Aktif" else "Audio gagal dimulai (cek izin mikrofon)"
            )
        }

        if (started) {
            chunksObserverJob = viewModelScope.launch {
                coordinationRepository.observeIntercomChunks(workspaceUid, session.id)
                    .collect { chunks ->
                        handleIncomingChunks(chunks)
                    }
            }
        }
    }

    private fun handleIncomingChunks(chunks: List<IntercomChunk>) {
        val now = System.currentTimeMillis()
        for (chunk in chunks) {
            if (chunk.id.isBlank() || chunk.id in playedChunkIds) continue
            playedChunkIds.add(chunk.id)
            if (playedChunkIds.size > 120) {
                val first = playedChunkIds.firstOrNull()
                if (first != null) playedChunkIds.remove(first)
            }
            // Ignore our own echoed chunks and chunks older than 8 seconds
            if (chunk.senderDeviceId == currentDeviceId) continue
            if (now - chunk.sentAtMillis > 8_000L) continue

            intercomEngine.playEncodedChunk(chunk.adpcmBase64)
            _intercomState.update {
                it.copy(
                    remoteRms = chunk.rmsLevel.toFloat().coerceIn(0f, 1f),
                    remoteSpeakerName = chunk.senderName
                )
            }
        }
    }

    private fun leaveAudioEngineOnly() {
        chunksObserverJob?.cancel()
        chunksObserverJob = null
        intercomEngine.stop()
        playedChunkIds.clear()
        _intercomState.update {
            it.copy(
                activeSession = null,
                joinedAudio = false,
                isMuted = false,
                localRms = 0f,
                remoteRms = 0f,
                remoteSpeakerName = "",
                statusNote = null
            )
        }
    }

    private fun observeActiveSessionSync() {
        viewModelScope.launch {
            intercomSessions.collect { sessions ->
                val active = _intercomState.value.activeSession ?: return@collect
                val updated = sessions.firstOrNull { it.id == active.id }
                if (updated == null || !updated.liveNow) {
                    TeamAlertNotifier.stopRepeatingAlert(appContext)
                    leaveAudioEngineOnly()
                } else {
                    _intercomState.update { it.copy(activeSession = updated) }
                }
            }
        }
    }

    private fun observeIncomingAlerts() {
        // Watch incoming intercom sessions for asymmetric alerts
        viewModelScope.launch {
            combine(
                incomingInvasiveStaffCall,
                incomingSilentAdminCall,
                _intercomState
            ) { staffCall, adminCall, icState ->
                Triple(staffCall, adminCall, icState.activeSession?.id)
            }.collect { (staffCall, adminCall, activeId) ->
                if (!initialSessionsSnapshotReceived) {
                    initialSessionsSnapshotReceived = true
                }
                if (staffCall != null && staffCall.id != activeId) {
                    if (lastAlertedIntercomSessionId != staffCall.id) {
                        lastAlertedIntercomSessionId = staffCall.id
                        TeamAlertNotifier.startRepeatingAlert(appContext)
                        TeamAlertNotifier.notifyStaffIntercom(
                            context = appContext,
                            callerName = staffCall.initiatorName
                        )
                    }
                } else {
                    TeamAlertNotifier.stopRepeatingAlert(appContext)
                }

                if (adminCall != null && adminCall.id != activeId) {
                    if (lastAlertedIntercomSessionId != adminCall.id) {
                        lastAlertedIntercomSessionId = adminCall.id
                        // STRICTLY SILENT on Admin device!
                        TeamAlertNotifier.notifyAdminSilentIntercom(
                            context = appContext,
                            callerName = adminCall.initiatorName
                        )
                    }
                }
            }
        }

        // Watch newly arriving orders for Staff alert
        viewModelScope.launch {
            combine(relevantOrdersForStaff, accessMode) { orders, mode -> orders to mode }
                .collect { (orders, mode) ->
                    if (!initialOrdersSnapshotReceived) {
                        initialOrdersSnapshotReceived = true
                        orders.forEach { alertedOrderIds.add(it.id) }
                        return@collect
                    }
                    if (mode == WorkspaceAccessMode.ADMIN || mode == WorkspaceAccessMode.STAFF_REVOKED) return@collect
                    val fresh = orders.firstOrNull {
                        it.id.isNotBlank() &&
                            it.id !in alertedOrderIds &&
                            !it.completed &&
                            !it.acknowledgedByAny(myMemberKeys)
                    }
                    if (fresh != null) {
                        alertedOrderIds.add(fresh.id)
                        TeamAlertNotifier.notifyStaffOrder(
                            context = appContext,
                            title = if (fresh.recipientName.isNotBlank()) "Order Baru: ${fresh.recipientName}" else "Order Baru dari Admin",
                            body = "${fresh.items.size} item barang siap dicek (tanpa harga)"
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        chunksObserverJob?.cancel()
        TeamAlertNotifier.stopRepeatingAlert(appContext)
        intercomEngine.stop()
    }

    private companion object {
        const val TAG = "CoordinationViewModel"
    }
}
