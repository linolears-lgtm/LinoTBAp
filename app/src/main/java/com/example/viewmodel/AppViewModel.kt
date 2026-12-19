package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncRepository
import com.example.data.CoordinationRepository
import com.example.data.DriveSyncOutcome
import com.example.data.FirestoreBackupRestorer
import com.example.data.GoogleDriveAuthHelper
import com.example.data.GoogleDriveSheetsSyncService
import com.example.data.NotaRepository
import com.example.data.ReceiptActiveThemeHolder
import com.example.data.ReceiptTemplateRepository
import com.example.data.RestoreExistingIds
import com.example.data.RestoreResultSummary
import com.example.data.WorkspaceLayoutHolder
import com.example.data.WorkspaceLayoutRepository
import com.example.data.local.FullBackupArchive
import com.example.data.local.LocalCollectionType
import com.example.data.local.LocalMirrorRepository
import com.example.data.local.LocalStorageStats
import com.example.data.local.toDto
import com.example.data.model.AppWidgetRegistry
import com.example.data.model.BusinessProfile
import com.example.data.model.LayoutPresetSlots
import com.example.data.model.PublicLayoutPreset
import com.example.data.model.ReceiptBuiltInPresets
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.RegisteredWidgetMeta
import com.example.data.model.UserLayoutPreset
import com.example.data.model.WidgetHostTarget
import com.example.data.model.WorkspaceLayoutConfig
import com.example.data.model.CashJournalEntry
import com.example.data.model.CatalogEntry
import com.example.data.model.CatalogType
import com.example.data.model.CommodityConfig
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeviceAccess
import com.example.data.model.DeviceRole
import com.example.data.model.ExpenseEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.StaffLink
import com.example.data.model.StaffMember
import com.example.data.model.StaffMemberStatus
import com.example.data.model.SyncedCashJournalEntry
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.SyncedWeighingRecord
import com.example.data.model.UiState
import com.example.data.model.UplineLink
import com.example.data.model.UplineSummary
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingRecord
import com.example.data.model.WeighingTransaction
import com.example.data.model.WorkspaceAccessMode
import com.example.data.model.WorkspacePublicInfo
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CashMutationCalculator
import com.example.domain.CommodityRules
import com.example.domain.OffsetNoteKind
import com.example.domain.TransferDetailFormatter
import com.example.domain.CommodityStockSummary
import com.example.domain.FifoCalculator
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PartyLedgerSummary
import com.example.domain.UplineSummaryCalculator
import com.example.domain.shouldTriggerSheetsSyncReminder
import com.example.util.DeviceIdentityStore
import com.example.util.DoPhotoStorageManager
import com.example.util.DriveSyncConfig
import com.example.util.DriveSyncPrefsStore
import com.example.util.NetworkMonitor
import com.example.util.PinSecurityHelper
import com.example.util.SyncCollectionKeys
import com.example.util.SyncCursorStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

data class DeviceAccessState(
    val isInitialized: Boolean = false,
    val currentDeviceId: String = "",
    val currentDeviceName: String = "",
    val effectiveRole: DeviceRole = DeviceRole.STAFF_NOTA_30,
    val hasAdminPin: Boolean = false,
    val currentDeviceRecord: DeviceAccess? = null
)

data class FinancialSummary(
    val initialCashBalance: Double = 0.0,
    val initialBankBalance: Double = 0.0,
    val currentCashBalance: Double = 0.0,
    val currentBankBalance: Double = 0.0,
    val staffEceranBalance: Double = 0.0,
    val cashAccountCount: Int = 1,
    val bankAccountCount: Int = 1,
    val staffEceranCount: Int = 0,
    val totalOtherIncome: Double = 0.0,
    val totalCashOutPurchases: Double = 0.0,
    val totalBankOutPurchases: Double = 0.0,
    val totalCashInSales: Double = 0.0,
    val totalBankInSales: Double = 0.0,
    val totalDebtCashIn: Double = 0.0,
    val totalDebtCashOut: Double = 0.0,
    val totalDebtBankIn: Double = 0.0,
    val totalDebtBankOut: Double = 0.0,
    val totalCashOutExpenses: Double = 0.0,
    val totalBankOutExpenses: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val totalJournalCashIn: Double = 0.0,
    val totalJournalCashOut: Double = 0.0,
    val totalJournalBankIn: Double = 0.0,
    val totalJournalBankOut: Double = 0.0,
    val totalPayableToSellers: Double = 0.0,
    val totalReceivableFromBuyers: Double = 0.0,
    val activePayablePartyCount: Int = 0,
    val activeReceivablePartyCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(
    private val appContext: Context,
    private val repository: NotaRepository,
    private val localMirrorRepository: LocalMirrorRepository,
    private val backupRestorer: FirestoreBackupRestorer,
    private val driveSyncService: GoogleDriveSheetsSyncService,
    private val driveSyncPrefsStore: DriveSyncPrefsStore,
    private val networkMonitor: NetworkMonitor,
    private val cloudSyncRepository: CloudSyncRepository,
    private val deviceIdentityStore: DeviceIdentityStore,
    private val currentUserId: String,
    private val coordinationRepository: CoordinationRepository = CoordinationRepository(appContext),
    private val receiptTemplateRepository: ReceiptTemplateRepository = ReceiptTemplateRepository(appContext),
    private val workspaceLayoutRepository: WorkspaceLayoutRepository = WorkspaceLayoutRepository(appContext),
    private val syncCursorStore: SyncCursorStore = SyncCursorStore(appContext)
) : ViewModel() {

    private val idLocale = Locale("id", "ID")
    val currentDeviceId: String = deviceIdentityStore.getOrCreateDeviceId()
    val defaultDeviceName: String = deviceIdentityStore.getDefaultDeviceName()

    private val _profileLoaded = MutableStateFlow(false)
    private val _devicesLoaded = MutableStateFlow(false)
    private val _staffLinkLoaded = MutableStateFlow(false)
    private val _staffMembershipLoaded = MutableStateFlow(false)
    private var hasAutoRegisteredDevice = false
    private var consecutiveFailedPinAttempts = 0
    private var pinLockoutUntilMillis = 0L
    private var driveAutoSyncJob: Job? = null
    private var uplineSummarySyncJob: Job? = null
    private val deltaSyncMutex = Mutex()

    private val _isDeltaSyncing = MutableStateFlow(false)
    val isDeltaSyncing: StateFlow<Boolean> = _isDeltaSyncing.asStateFlow()

    private val _lastDeltaSyncMillis = MutableStateFlow(0L)
    val lastDeltaSyncMillis: StateFlow<Long> = _lastDeltaSyncMillis.asStateFlow()

    private val _driveBootstrapSummary = MutableStateFlow<String?>(null)
    val driveBootstrapSummary: StateFlow<String?> = _driveBootstrapSummary.asStateFlow()

    val localStorageStats: StateFlow<LocalStorageStats> =
        localMirrorRepository.observeStorageStats(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = LocalStorageStats()
            )

    private val _driveSyncConfig = MutableStateFlow(DriveSyncConfig())
    val driveSyncConfig: StateFlow<DriveSyncConfig> = _driveSyncConfig.asStateFlow()

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _driveSyncError = MutableStateFlow<String?>(null)
    val driveSyncError: StateFlow<String?> = _driveSyncError.asStateFlow()

    val currentUserEmail: String
        get() = Firebase.auth.currentUser?.email?.trim().orEmpty()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    val businessProfile: StateFlow<BusinessProfile> = repository.observeBusinessProfile(currentUserId)
        .onEach { profile ->
            _profileLoaded.value = true
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { localMirrorRepository.mirrorBusinessProfile(currentUserId, profile) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing business profile", firestoreError ?: error)
            _profileLoaded.value = true
            val cachedProfile = runCatching {
                localMirrorRepository.loadMirroredBusinessProfile(currentUserId)
            }.getOrNull()
            emit(cachedProfile ?: BusinessProfile(id = currentUserId, userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = BusinessProfile(id = currentUserId, userId = currentUserId)
        )

    val registeredDevices: StateFlow<List<DeviceAccess>> = repository.observeDevices(currentUserId)
        .onEach { devices ->
            _devicesLoaded.value = true
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { localMirrorRepository.mirrorDevices(currentUserId, devices) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing devices", firestoreError ?: error)
            _devicesLoaded.value = true
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val deviceAccessState: StateFlow<DeviceAccessState> = combine(
        businessProfile,
        registeredDevices,
        _profileLoaded,
        _devicesLoaded
    ) { profile, devices, profileReady, devicesReady ->
        val cachedRole = deviceIdentityStore.getCachedRole(currentUserId)
        val cachedPin = deviceIdentityStore.getCachedPinEnabled(currentUserId)
        val ready = profileReady && devicesReady
        val hasPin = if (ready) profile.hasAdminPin else cachedPin
        val record = devices.firstOrNull { it.deviceId == currentDeviceId }

        val effectiveRole = when {
            !ready -> {
                // Fail-closed: if previously locked or unknown on first boot, wait before showing Admin
                cachedRole ?: DeviceRole.STAFF_NOTA_30
            }
            record != null -> {
                val role = if (!hasPin) DeviceRole.ADMIN else record.resolvedRole()
                deviceIdentityStore.setCachedRole(currentUserId, role)
                deviceIdentityStore.setCachedPinEnabled(currentUserId, hasPin)
                role
            }
            else -> {
                // New unregistered device: locked to Karyawan (Eceran, Nota 30 & 300) automatically if Admin PIN is active
                val initialRole = if (hasPin) DeviceRole.STAFF_NOTA_30_300 else DeviceRole.ADMIN
                deviceIdentityStore.setCachedRole(currentUserId, initialRole)
                deviceIdentityStore.setCachedPinEnabled(currentUserId, hasPin)
                if (!hasAutoRegisteredDevice) {
                    hasAutoRegisteredDevice = true
                    registerCurrentDeviceInternal(initialRole)
                }
                initialRole
            }
        }

        DeviceAccessState(
            isInitialized = ready || cachedRole?.isStaff == true,
            currentDeviceId = currentDeviceId,
            currentDeviceName = record?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
            effectiveRole = effectiveRole,
            hasAdminPin = hasPin,
            currentDeviceRecord = record
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DeviceAccessState(
            isInitialized = deviceIdentityStore.getCachedRole(currentUserId)?.isStaff == true,
            currentDeviceId = currentDeviceId,
            currentDeviceName = defaultDeviceName,
            effectiveRole = deviceIdentityStore.getCachedRole(currentUserId) ?: DeviceRole.STAFF_NOTA_30,
            hasAdminPin = deviceIdentityStore.getCachedPinEnabled(currentUserId)
        )
    )

    val staffLink: StateFlow<StaffLink?> = coordinationRepository.observeStaffLink(currentUserId)
        .onEach { _staffLinkLoaded.value = true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val myStaffMembership: StateFlow<StaffMember?> = staffLink
        .flatMapLatest { link ->
            if (link == null || link.adminUid.isBlank()) {
                _staffMembershipLoaded.value = true
                flowOf(null)
            } else {
                _staffMembershipLoaded.value = false
                coordinationRepository.observeMyStaffMembership(link.adminUid, currentUserId)
                    .onEach { _staffMembershipLoaded.value = true }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val activeWorkspaceUid: StateFlow<String> = staffLink
        .map { link ->
            link?.adminUid?.takeIf { it.isNotBlank() } ?: currentUserId
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = currentUserId
        )

    val workspaceAccessMode: StateFlow<WorkspaceAccessMode> = combine(
        staffLink,
        myStaffMembership,
        _staffMembershipLoaded,
        deviceAccessState
    ) { link, member, memberLoaded, devState ->
        when {
            link != null -> {
                when {
                    member?.activeMember == true -> WorkspaceAccessMode.STAFF_EMAIL_LINKED
                    !memberLoaded -> WorkspaceAccessMode.STAFF_EMAIL_LINKED
                    else -> WorkspaceAccessMode.STAFF_REVOKED
                }
            }
            else -> WorkspaceAccessMode.ADMIN
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = WorkspaceAccessMode.ADMIN
        )

    val workspacePublicInfo: StateFlow<WorkspacePublicInfo?> = activeWorkspaceUid
        .flatMapLatest { uid -> coordinationRepository.observeWorkspacePublicInfo(uid) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    private val _cloudReceiptPresets = MutableStateFlow<List<ReceiptDesignPreset>>(emptyList())
    val cloudReceiptPresets: StateFlow<List<ReceiptDesignPreset>> = _cloudReceiptPresets.asStateFlow()
    private var loadedReceiptPresetsUid: String? = null
    private var isLoadingReceiptPresets = false

    fun refreshReceiptPresets(force: Boolean = false) {
        val uid = activeWorkspaceUid.value
        if (uid.isBlank() || isLoadingReceiptPresets) return
        if (!force && loadedReceiptPresetsUid == uid) return
        isLoadingReceiptPresets = true
        viewModelScope.launch {
            try {
                val fetched = receiptTemplateRepository.fetchTemplatesOnce(uid)
                if (activeWorkspaceUid.value == uid) {
                    _cloudReceiptPresets.value = fetched
                    loadedReceiptPresetsUid = uid
                }
            } finally {
                isLoadingReceiptPresets = false
            }
        }
    }

    val allReceiptPresets: StateFlow<List<ReceiptDesignPreset>> = cloudReceiptPresets
        .map { cloud ->
            val builtIns = ReceiptBuiltInPresets.all().filter { b ->
                cloud.none { it.builtInKey == b.builtInKey }
            }
            (cloud + builtIns).sortedWith(compareBy<ReceiptDesignPreset> { !it.cloudSaved }.thenBy { it.sortOrder }.thenBy { it.name })
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ReceiptBuiltInPresets.all()
        )

    val activeReceiptTemplateId: StateFlow<String> = workspacePublicInfo
        .map { info ->
            info?.activeReceiptTemplateId?.ifBlank { ReceiptBuiltInPresets.CLASSIC_GREEN_ID }
                ?: ReceiptActiveThemeHolder.current(appContext).id
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ReceiptActiveThemeHolder.current(appContext).id
        )

    val activeReceiptPreset: StateFlow<ReceiptDesignPreset> = combine(
        allReceiptPresets,
        activeReceiptTemplateId
    ) { presets, activeId ->
        presets.firstOrNull { it.id == activeId || it.builtInKey == activeId }
            ?: ReceiptActiveThemeHolder.current(appContext).takeIf { it.id == activeId }
            ?: presets.firstOrNull()
            ?: ReceiptBuiltInPresets.defaultPreset
    }
        .onEach { preset ->
            ReceiptActiveThemeHolder.updateActive(preset, appContext)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ReceiptActiveThemeHolder.current(appContext)
        )

    val activeStoreReceiptTemplateId: StateFlow<String> = workspacePublicInfo
        .map { info ->
            info?.activeStoreReceiptTemplateId?.ifBlank { ReceiptBuiltInPresets.MODERN_BLUE_ID }
                ?: ReceiptActiveThemeHolder.currentStore(appContext).id
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ReceiptActiveThemeHolder.currentStore(appContext).id
        )

    val activeStoreReceiptPreset: StateFlow<ReceiptDesignPreset> = combine(
        allReceiptPresets,
        activeStoreReceiptTemplateId
    ) { presets, activeStoreId ->
        presets.firstOrNull { it.id == activeStoreId || it.builtInKey == activeStoreId }
            ?: ReceiptActiveThemeHolder.currentStore(appContext).takeIf { it.id == activeStoreId }
            ?: ReceiptBuiltInPresets.defaultStorePreset
    }
        .onEach { preset ->
            ReceiptActiveThemeHolder.updateActiveStore(preset, appContext)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ReceiptActiveThemeHolder.currentStore(appContext)
        )

    private val layoutPrefsStore = com.example.util.AppPreferencesStore(appContext)

    private val _userLayoutPresets = MutableStateFlow<List<UserLayoutPreset>>(emptyList())
    val userLayoutPresets: StateFlow<List<UserLayoutPreset>> = _userLayoutPresets.asStateFlow()
    private var loadedUserLayoutPresetsUid: String? = null
    private var isLoadingUserLayoutPresets = false

    fun refreshUserLayoutPresets(force: Boolean = false) {
        val uid = activeWorkspaceUid.value
        if (uid.isBlank() || isLoadingUserLayoutPresets) return
        if (!force && loadedUserLayoutPresetsUid == uid) return
        isLoadingUserLayoutPresets = true
        viewModelScope.launch {
            try {
                val fetched = workspaceLayoutRepository.fetchUserLayoutPresetsOnce(uid)
                if (activeWorkspaceUid.value == uid) {
                    _userLayoutPresets.value = fetched
                    loadedUserLayoutPresetsUid = uid
                }
            } finally {
                isLoadingUserLayoutPresets = false
            }
        }
    }

    private val _communityLayoutPresets = MutableStateFlow<List<PublicLayoutPreset>>(emptyList())
    val communityLayoutPresets: StateFlow<List<PublicLayoutPreset>> = _communityLayoutPresets.asStateFlow()

    private val _isLoadingCommunityGallery = MutableStateFlow(false)
    val isLoadingCommunityGallery: StateFlow<Boolean> = _isLoadingCommunityGallery.asStateFlow()
    private var communityGalleryLoadedAtMillis: Long = 0L

    fun loadCommunityGalleryIfNeeded(force: Boolean = false) {
        if (_isLoadingCommunityGallery.value) return
        val now = System.currentTimeMillis()
        val isCacheFresh = communityGalleryLoadedAtMillis > 0L &&
            (now - communityGalleryLoadedAtMillis) < COMMUNITY_GALLERY_CACHE_TTL_MILLIS
        if (!force && isCacheFresh) return
        _isLoadingCommunityGallery.value = true
        viewModelScope.launch {
            try {
                val fetched = workspaceLayoutRepository.fetchCommunityGalleryOnce(limit = 60L)
                _communityLayoutPresets.value = fetched
                communityGalleryLoadedAtMillis = System.currentTimeMillis()
            } finally {
                _isLoadingCommunityGallery.value = false
            }
        }
    }

    val activeLayoutPresetId: StateFlow<String> = workspacePublicInfo
        .map { info ->
            val raw = info?.activeLayoutPresetId?.trim().orEmpty()
            when {
                raw.isNotBlank() -> raw
                else -> WorkspaceLayoutHolder.currentSlotId(appContext)
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = WorkspaceLayoutHolder.currentSlotId(appContext)
        )

    val activeLayoutConfig: StateFlow<WorkspaceLayoutConfig> = combine(
        userLayoutPresets,
        activeLayoutPresetId
    ) { presets, activeSlot ->
        val resolved = if (LayoutPresetSlots.isCustomSlot(activeSlot)) {
            presets.firstOrNull { it.slotId == activeSlot }?.parsedConfig()
                ?: WorkspaceLayoutHolder.current(appContext).takeIf {
                    WorkspaceLayoutHolder.currentSlotId(appContext) == activeSlot
                }
                ?: WorkspaceLayoutConfig.defaultConfig()
        } else {
            WorkspaceLayoutConfig.defaultConfig()
        }
        resolved to activeSlot
    }
        .onEach { (cfg, slot) ->
            WorkspaceLayoutHolder.updateActive(cfg, slot, appContext)
        }
        .map { it.first }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = WorkspaceLayoutHolder.current(appContext)
        )

    init {
        viewModelScope.launch {
            combine(
                activeWorkspaceUid,
                activeReceiptTemplateId,
                activeStoreReceiptTemplateId
            ) { uid, hbId, storeId ->
                Triple(uid, hbId, storeId)
            }
                .distinctUntilChanged()
                .collect { (uid, hbId, storeId) ->
                    if (loadedReceiptPresetsUid != null && loadedReceiptPresetsUid != uid) {
                        _cloudReceiptPresets.value = emptyList()
                        loadedReceiptPresetsUid = null
                    }
                    if (uid.isNotBlank()) {
                        val needsCloudFetch = listOf(hbId, storeId).any { id ->
                            id.isNotBlank() &&
                                ReceiptBuiltInPresets.all().none { it.id == id || it.builtInKey == id } &&
                                _cloudReceiptPresets.value.none { it.id == id || it.builtInKey == id }
                        }
                        if (needsCloudFetch && loadedReceiptPresetsUid != uid) {
                            refreshReceiptPresets()
                        }
                    }
                }
        }
        viewModelScope.launch {
            combine(activeWorkspaceUid, activeLayoutPresetId) { uid, slotId -> uid to slotId }
                .distinctUntilChanged()
                .collect { (uid, slotId) ->
                    if (loadedUserLayoutPresetsUid != null && loadedUserLayoutPresetsUid != uid) {
                        _userLayoutPresets.value = emptyList()
                        loadedUserLayoutPresetsUid = null
                    }
                    if (uid.isNotBlank() &&
                        LayoutPresetSlots.isCustomSlot(slotId) &&
                        loadedUserLayoutPresetsUid != uid
                    ) {
                        refreshUserLayoutPresets()
                    }
                }
        }
    }

    private val _seenAddOnWidgetIds = MutableStateFlow(layoutPrefsStore.getSeenAddOnWidgetIds())
    val seenAddOnWidgetIds: StateFlow<Set<String>> = _seenAddOnWidgetIds.asStateFlow()

    val unseenAddOnWidgets: StateFlow<List<RegisteredWidgetMeta>> = combine(
        seenAddOnWidgetIds,
        activeLayoutConfig
    ) { seen, layout ->
        AppWidgetRegistry.addOnDiscoveryWidgets.filter { meta ->
            val spec = layout.widgets.firstOrNull { it.widgetId == meta.id }
            val alreadyPlaced = spec != null && spec.hostTarget != WidgetHostTarget.UNPLACED && spec.visible
            !seen.contains(meta.id) && !alreadyPlaced
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val effectiveBusinessName: StateFlow<String> = combine(
        workspaceAccessMode,
        businessProfile,
        workspacePublicInfo,
        staffLink
    ) { mode, profile, pubInfo, link ->
        when (mode) {
            WorkspaceAccessMode.STAFF_EMAIL_LINKED, WorkspaceAccessMode.STAFF_REVOKED ->
                pubInfo?.businessName?.ifBlank { link?.businessName.orEmpty() }
                    ?.ifBlank { "Gudang Timbang" } ?: "Gudang Timbang"
            else -> profile.businessName.ifBlank { "UD. Nota Timbang Hasil Bumi" }
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = "UD. Nota Timbang Hasil Bumi"
        )

    val allowStaffEceran: StateFlow<Boolean> = combine(
        workspaceAccessMode,
        myStaffMembership,
        deviceAccessState
    ) { mode, member, devState ->
        when (mode) {
            WorkspaceAccessMode.STAFF_EMAIL_LINKED -> member?.allowEceran ?: true
            WorkspaceAccessMode.STAFF_PIN_LOCKED -> devState.currentDeviceRecord?.allowEceran ?: true
            WorkspaceAccessMode.STAFF_REVOKED -> false
            WorkspaceAccessMode.ADMIN -> true
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    val weighingOnlyMode: StateFlow<Boolean> = businessProfile
        .map { it.weighingOnlyMode }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    val activeDeviceDisplayName: StateFlow<String> = combine(
        workspaceAccessMode,
        myStaffMembership,
        staffLink,
        deviceAccessState
    ) { mode, member, link, devState ->
        when (mode) {
            WorkspaceAccessMode.STAFF_EMAIL_LINKED, WorkspaceAccessMode.STAFF_REVOKED ->
                member?.deviceName?.ifBlank { link?.deviceName.orEmpty() }?.ifBlank { defaultDeviceName }
                    ?: defaultDeviceName
            WorkspaceAccessMode.STAFF_PIN_LOCKED ->
                devState.currentDeviceName.ifBlank { defaultDeviceName }
            WorkspaceAccessMode.ADMIN ->
                devState.currentDeviceName.ifBlank { defaultDeviceName }
        }
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = defaultDeviceName
        )

    val staffMembers: StateFlow<List<StaffMember>> = staffLink
        .flatMapLatest { link ->
            if (link != null) flowOf(emptyList())
            else coordinationRepository.observeStaffMembers(currentUserId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(REALTIME_STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val weighingRecordsState: StateFlow<UiState<List<SyncedWeighingRecord>>> = staffLink
        .flatMapLatest { link ->
            if (link != null) {
                flowOf<UiState<List<SyncedWeighingRecord>>>(UiState.Success(emptyList()))
            } else {
                localMirrorRepository.observeWeighingRecords(currentUserId)
                    .map<List<SyncedWeighingRecord>, UiState<List<SyncedWeighingRecord>>> { UiState.Success(it) }
                    .catch { err ->
                        if (err is CancellationException) throw err
                        emit(UiState.Error(err.localizedMessage ?: "Gagal memuat riwayat timbang."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = UiState.Loading
        )

    val myUplineLinks: StateFlow<List<UplineLink>> = staffLink
        .flatMapLatest { link ->
            if (link != null) flowOf(emptyList())
            else coordinationRepository.observeMyUplineLinks(currentUserId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(REALTIME_STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val myDownlineLinks: StateFlow<List<UplineLink>> = staffLink
        .flatMapLatest { link ->
            val email = currentUserEmail
            if (link != null || email.isBlank()) flowOf(emptyList())
            else coordinationRepository.observeMyDownlineLinks(email)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(REALTIME_STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val firestoreCommoditiesFlow: StateFlow<List<CommodityConfig>> =
        activeWorkspaceUid
            .flatMapLatest { workspaceUid ->
                if (workspaceUid.isBlank()) flowOf(emptyList())
                else localMirrorRepository.observeCommodities(workspaceUid)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local commodities", error)
                        emit(emptyList())
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = emptyList()
            )

    val commodityConfigs: StateFlow<List<CommodityConfig>> = firestoreCommoditiesFlow
        .map { saved ->
            if (saved.isEmpty()) CommodityRules.defaultCommodityConfigs else saved
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = CommodityRules.defaultCommodityConfigs
        )

    val transactionsState: StateFlow<UiState<List<SyncedTransaction>>> =
        staffLink
            .flatMapLatest { link ->
                if (link != null) {
                    flowOf<UiState<List<SyncedTransaction>>>(UiState.Success(emptyList()))
                } else {
                    localMirrorRepository.observeTransactions(currentUserId)
                        .map<List<SyncedTransaction>, UiState<List<SyncedTransaction>>> { UiState.Success(it) }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            Log.w(TAG, "Error observing local transactions", error)
                            emit(UiState.Error(error.message ?: "Gagal memuat data transaksi."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState.Loading
            )

    val salesState: StateFlow<UiState<List<SyncedSale>>> =
        staffLink
            .flatMapLatest { link ->
                if (link != null) {
                    flowOf<UiState<List<SyncedSale>>>(UiState.Success(emptyList()))
                } else {
                    localMirrorRepository.observeSales(currentUserId)
                        .map<List<SyncedSale>, UiState<List<SyncedSale>>> { UiState.Success(it) }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            Log.w(TAG, "Error observing local sales", error)
                            emit(UiState.Error(error.message ?: "Gagal memuat data penjualan."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState.Loading
            )

    private val catalogFlow = activeWorkspaceUid
        .flatMapLatest { workspaceUid ->
            if (workspaceUid.isBlank()) flowOf(emptyList())
            else localMirrorRepository.observeCatalog(workspaceUid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing local catalog", error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    /** Shared Room-backed contacts readable by both Admin and active Staff (single source of truth). */
    val sharedWorkspaceContacts: StateFlow<List<CustomerContact>> = activeWorkspaceUid
        .flatMapLatest { workspaceUid ->
            if (workspaceUid.isBlank()) flowOf(emptyList())
            else localMirrorRepository.observeContacts(workspaceUid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing shared contacts", error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val contacts: StateFlow<List<CustomerContact>> = staffLink
        .flatMapLatest { link ->
            if (link != null) {
                flowOf(emptyList())
            } else {
                localMirrorRepository.observeContacts(currentUserId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local contacts", error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val debtEntries: StateFlow<List<DebtLedgerEntry>> = staffLink
        .flatMapLatest { link ->
            if (link != null) {
                flowOf(emptyList())
            } else {
                localMirrorRepository.observeDebtEntries(currentUserId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local debtEntries", error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val weighingDraftsState: StateFlow<UiState<List<SyncedWeighingDraft>>> =
        activeWorkspaceUid
            .flatMapLatest { workspaceUid ->
                repository.observeWeighingDrafts(workspaceUid)
                    .onEach { list ->
                        if (workspaceUid == currentUserId) {
                            viewModelScope.launch {
                                runCatching {
                                    localMirrorRepository.mirrorWeighingDrafts(
                                        currentUserId,
                                        list.map { it.draft }
                                    )
                                }
                            }
                        }
                    }
                    .map<List<SyncedWeighingDraft>, UiState<List<SyncedWeighingDraft>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing weighingDrafts", rootError)
                        emit(UiState.Error(rootError.message ?: "Gagal memuat antrean draf timbangan."))
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(REALTIME_STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val expensesState: StateFlow<UiState<List<SyncedExpenseEntry>>> =
        staffLink
            .flatMapLatest { link ->
                if (link != null) {
                    flowOf<UiState<List<SyncedExpenseEntry>>>(UiState.Success(emptyList()))
                } else {
                    localMirrorRepository.observeExpenses(currentUserId)
                        .map<List<SyncedExpenseEntry>, UiState<List<SyncedExpenseEntry>>> { UiState.Success(it) }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            Log.w(TAG, "Error observing local expenses", error)
                            emit(UiState.Error(error.message ?: "Gagal memuat buku pengeluaran."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState.Loading
            )

    val cashJournalsState: StateFlow<UiState<List<SyncedCashJournalEntry>>> =
        staffLink
            .flatMapLatest { link ->
                if (link != null) {
                    flowOf<UiState<List<SyncedCashJournalEntry>>>(UiState.Success(emptyList()))
                } else {
                    localMirrorRepository.observeCashJournals(currentUserId)
                        .map<List<SyncedCashJournalEntry>, UiState<List<SyncedCashJournalEntry>>> { UiState.Success(it) }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            Log.w(TAG, "Error observing local cashJournals", error)
                            emit(UiState.Error(error.message ?: "Gagal memuat jurnal kas."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Lazily,
                initialValue = UiState.Loading
            )

    val pendingDraftCount: StateFlow<Int> = weighingDraftsState
        .map { state -> if (state is UiState.Success) state.data.size else 0 }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val pendingSyncCount: StateFlow<Int> = combine(
        transactionsState,
        salesState,
        weighingDraftsState,
        expensesState,
        cashJournalsState
    ) { txState, saleState, draftState, expState, journalState ->
        val txPending = if (txState is UiState.Success) txState.data.count { it.pendingSync } else 0
        val salePending = if (saleState is UiState.Success) saleState.data.count { it.pendingSync } else 0
        val draftPending = if (draftState is UiState.Success) draftState.data.count { it.pendingSync } else 0
        val expPending = if (expState is UiState.Success) expState.data.count { it.pendingSync } else 0
        val journalPending = if (journalState is UiState.Success) journalState.data.count { it.pendingSync } else 0
        txPending + salePending + draftPending + expPending + journalPending
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val totalTransactionCount: StateFlow<Int> = combine(
        transactionsState,
        salesState,
        expensesState,
        debtEntries,
        cashJournalsState
    ) { txState, saleState, expState, debts, journalState ->
        val txCount = if (txState is UiState.Success) txState.data.size else 0
        val saleCount = if (saleState is UiState.Success) saleState.data.size else 0
        val expCount = if (expState is UiState.Success) expState.data.size else 0
        val journalCount = if (journalState is UiState.Success) journalState.data.size else 0
        txCount + saleCount + expCount + debts.size + journalCount
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val shouldShowSheetsSyncReminder: StateFlow<Boolean> = combine(
        totalTransactionCount,
        driveSyncConfig
    ) { totalCount, syncCfg ->
        shouldTriggerSheetsSyncReminder(
            totalTransactionCount = totalCount,
            isDriveConnected = syncCfg.isConnected,
            lastSyncMillis = syncCfg.lastSyncMillis,
            nowMillis = System.currentTimeMillis()
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    val savedSellers: StateFlow<List<String>> = combine(contacts, catalogFlow, transactionsState) { contactList, catalog, txState ->
        val map = linkedMapOf<String, String>()
        contactList.filter { it.resolvedContactType() == ContactType.SUPPLIER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        catalog.filter { it.resolvedType() == CatalogType.SELLER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.sellerName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val savedBuyers: StateFlow<List<String>> = combine(contacts, catalogFlow, salesState) { contactList, catalog, saleState ->
        val map = linkedMapOf<String, String>()
        contactList.filter { it.resolvedContactType() == ContactType.BUYER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        catalog.filter { it.resolvedType() == CatalogType.BUYER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        if (saleState is UiState.Success) {
            saleState.data.forEach { synced ->
                val name = synced.sale.buyerName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val allPartyNames: StateFlow<List<String>> = combine(
        savedSellers,
        savedBuyers,
        weighingDraftsState
    ) { sellers, buyers, draftState ->
        val map = linkedMapOf<String, String>()
        (sellers + buyers).forEach { name ->
            val clean = name.trim()
            val key = clean.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = clean
        }
        if (draftState is UiState.Success) {
            draftState.data.forEach { synced ->
                val clean = synced.draft.partyName.trim()
                val key = clean.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = clean
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val savedCommodities: StateFlow<List<String>> = combine(
        commodityConfigs,
        catalogFlow,
        transactionsState
    ) { configs, catalog, txState ->
        val map = linkedMapOf<String, String>()
        configs.forEach { cfg ->
            val name = cfg.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        catalog.filter { it.resolvedType() == CatalogType.COMMODITY }.forEach { entry ->
            val name = entry.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.commodityName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.toList()
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CommodityRules.defaultCommodities
        )

    val savedExpenseCategories: StateFlow<List<String>> = combine(
        catalogFlow,
        expensesState
    ) { catalog, expState ->
        val map = linkedMapOf<String, String>()
        catalog.filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }.forEach { entry ->
            val name = entry.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        if (expState is UiState.Success) {
            expState.data.forEach { synced ->
                val name = synced.expense.categoryName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val storeUnitCatalogEntries: StateFlow<List<CatalogEntry>> = catalogFlow
        .map { list -> list.filter { it.resolvedType() == CatalogType.STORE_UNIT } }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val partySummaries: StateFlow<List<PartyLedgerSummary>> = combine(
        contacts,
        transactionsState,
        salesState,
        debtEntries
    ) { contactList, txState, saleState, entries ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()
        PartyBalanceCalculator.computePartySummaries(
            contacts = contactList,
            purchases = purchases,
            sales = sales,
            debtEntries = entries
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val financialAccounts: StateFlow<List<com.example.data.model.FinancialAccount>> = staffLink
        .flatMapLatest { link ->
            if (link != null) {
                flowOf(emptyList())
            } else {
                localMirrorRepository.observeFinancialAccounts(currentUserId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local financial accounts", error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val nonOperationalEntries: StateFlow<List<com.example.data.model.NonOperationalEntry>> = staffLink
        .flatMapLatest { link ->
            if (link != null) {
                flowOf(emptyList())
            } else {
                localMirrorRepository.observeNonOperationalEntries(currentUserId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local non-operational entries", error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    init {
        ReceiptActiveThemeHolder.ensureInitialized(appContext)
        WorkspaceLayoutHolder.ensureInitialized(appContext)
        viewModelScope.launch(Dispatchers.IO) {
            _driveSyncConfig.value = driveSyncPrefsStore.load(currentUserId)
            _lastDeltaSyncMillis.value = syncCursorStore.getLastDeltaSyncMillis(currentUserId)
        }
        viewModelScope.launch {
            combine(
                activeWorkspaceUid,
                staffLink,
                _staffLinkLoaded,
                isOnline
            ) { uid, link, linkLoaded, online ->
                Triple(uid, link != null, linkLoaded && online)
            }
                .distinctUntilChanged()
                .collect { (uid, isStaff, readyOnline) ->
                    if (uid.isNotBlank() && readyOnline) {
                        syncWorkspaceDeltaInternal(uid, isStaff, force = false)
                    }
                }
        }
    }

    fun syncAllDeltaNow(force: Boolean = true) {
        val uid = activeWorkspaceUid.value
        if (uid.isBlank() || !isOnline.value) return
        val isStaff = staffLink.value != null
        viewModelScope.launch {
            syncWorkspaceDeltaInternal(uid, isStaff, force = force)
        }
    }

    fun upsertContactLocally(workspaceUid: String, contact: CustomerContact) {
        if (workspaceUid.isBlank() || contact.id.isBlank()) return
        viewModelScope.launch {
            runCatching {
                localMirrorRepository.upsertContacts(workspaceUid, listOf(contact))
            }
        }
    }

    private suspend fun syncWorkspaceDeltaInternal(
        workspaceUid: String,
        isStaff: Boolean,
        force: Boolean
    ) {
        if (workspaceUid.isBlank() || !isOnline.value) return
        val nowCheck = System.currentTimeMillis()
        if (!force &&
            syncCursorStore.isBootstrapCompleted(workspaceUid) &&
            nowCheck - syncCursorStore.getLastDeltaSyncMillis(workspaceUid) < DELTA_SYNC_THROTTLE_MILLIS
        ) {
            return
        }

        deltaSyncMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (!force &&
                syncCursorStore.isBootstrapCompleted(workspaceUid) &&
                recheckNow - syncCursorStore.getLastDeltaSyncMillis(workspaceUid) < DELTA_SYNC_THROTTLE_MILLIS
            ) {
                return
            }

            _isDeltaSyncing.value = true
            try {
                // Stage 2: Mandatory Google Drive First-Read Bootstrap when Room is empty on a new/reinstalled device
                if (!isStaff && !syncCursorStore.isBootstrapCompleted(workspaceUid)) {
                    val hasLocal = runCatching { localMirrorRepository.hasAnyDataRecords(workspaceUid) }.getOrDefault(true)
                    if (!hasLocal) {
                        val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(appContext)
                        if (!token.isNullOrBlank()) {
                            val cfg = withContext(Dispatchers.IO) { driveSyncPrefsStore.load(workspaceUid) }
                            val archiveRes = driveSyncService.downloadBackupFromDrive(
                                accessToken = token,
                                existingFolderId = cfg.folderId,
                                existingBackupFileId = cfg.backupFileId
                            )
                            archiveRes.onSuccess { archive ->
                                if (archive.totalRecords > 0) {
                                    localMirrorRepository.upsertArchiveLocally(workspaceUid, archive)
                                    val safeCursor = (archive.exportedAtMillis - 60_000L).coerceAtLeast(1L)
                                    syncCursorStore.setAllCursorsAtLeast(
                                        workspaceUid = workspaceUid,
                                        collections = SyncCollectionKeys.ALL_COLLECTIONS,
                                        millis = safeCursor
                                    )
                                    syncCursorStore.setTombstoneCursorMillis(workspaceUid, safeCursor)
                                    val updatedCfg = cfg.copy(isConnected = true)
                                    _driveSyncConfig.value = updatedCfg
                                    driveSyncPrefsStore.save(workspaceUid, updatedCfg)
                                    _driveBootstrapSummary.value =
                                        "Dipulihkan ${archive.totalRecords} data dari Google Drive (0 read Firebase untuk riwayat lama)."
                                }
                            }
                        }
                    }
                }

                // Stage 1: Parallel Delta Fetch from Firestore (updatedAt > cursor)
                coroutineScope {
                    val cmdCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.COMMODITIES)
                    val catCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.CATALOG)
                    val contactCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.CONTACTS)
                    val tombCursor = syncCursorStore.getTombstoneCursorMillis(workspaceUid)

                    val cmdDeferred = async { repository.fetchCommoditiesDelta(workspaceUid, cmdCursor) }
                    val catDeferred = async { repository.fetchCatalogDelta(workspaceUid, catCursor) }
                    val contactDeferred = async { repository.fetchContactsDelta(workspaceUid, contactCursor) }
                    val tombDeferred = async { repository.fetchTombstonesDelta(workspaceUid, tombCursor) }

                    val txCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.TRANSACTIONS)
                    val saleCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.SALES)
                    val debtCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.DEBT_ENTRIES)
                    val expCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.EXPENSES)
                    val cjCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.CASH_JOURNALS)
                    val faCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.FINANCIAL_ACCOUNTS)
                    val nonOpCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.NON_OPERATIONAL)
                    val wrCursor = syncCursorStore.getCursorMillis(workspaceUid, SyncCollectionKeys.WEIGHING_RECORDS)

                    val txDeferred = if (!isStaff) async { repository.fetchTransactionsDelta(workspaceUid, txCursor) } else null
                    val saleDeferred = if (!isStaff) async { repository.fetchSalesDelta(workspaceUid, saleCursor) } else null
                    val debtDeferred = if (!isStaff) async { repository.fetchDebtEntriesDelta(workspaceUid, debtCursor) } else null
                    val expDeferred = if (!isStaff) async { repository.fetchExpensesDelta(workspaceUid, expCursor) } else null
                    val cjDeferred = if (!isStaff) async { repository.fetchCashJournalsDelta(workspaceUid, cjCursor) } else null
                    val faDeferred = if (!isStaff) async { repository.fetchFinancialAccountsDelta(workspaceUid, faCursor) } else null
                    val nonOpDeferred = if (!isStaff) async { repository.fetchNonOperationalDelta(workspaceUid, nonOpCursor) } else null
                    val wrDeferred = if (!isStaff) async { coordinationRepository.fetchWeighingRecordsDelta(workspaceUid, wrCursor) } else null

                    var allCoreSucceeded = true

                    cmdDeferred.await().onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertCommodities(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.COMMODITIES,
                            maxOf(delta.maxUpdatedAtMillis, if (cmdCursor == 0L) System.currentTimeMillis() else cmdCursor)
                        )
                    }.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta commodities failed: ${it.message}") }

                    catDeferred.await().onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertCatalog(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.CATALOG,
                            maxOf(delta.maxUpdatedAtMillis, if (catCursor == 0L) System.currentTimeMillis() else catCursor)
                        )
                    }.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta catalog failed: ${it.message}") }

                    contactDeferred.await().onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertContacts(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.CONTACTS,
                            maxOf(delta.maxUpdatedAtMillis, if (contactCursor == 0L) System.currentTimeMillis() else contactCursor)
                        )
                    }.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta contacts failed: ${it.message}") }

                    txDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertTransactions(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.TRANSACTIONS,
                            maxOf(delta.maxUpdatedAtMillis, if (txCursor == 0L) System.currentTimeMillis() else txCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta transactions failed: ${it.message}") }

                    saleDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertSales(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.SALES,
                            maxOf(delta.maxUpdatedAtMillis, if (saleCursor == 0L) System.currentTimeMillis() else saleCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta sales failed: ${it.message}") }

                    debtDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertDebtEntries(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.DEBT_ENTRIES,
                            maxOf(delta.maxUpdatedAtMillis, if (debtCursor == 0L) System.currentTimeMillis() else debtCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta debtEntries failed: ${it.message}") }

                    expDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertExpenses(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.EXPENSES,
                            maxOf(delta.maxUpdatedAtMillis, if (expCursor == 0L) System.currentTimeMillis() else expCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta expenses failed: ${it.message}") }

                    cjDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertCashJournals(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.CASH_JOURNALS,
                            maxOf(delta.maxUpdatedAtMillis, if (cjCursor == 0L) System.currentTimeMillis() else cjCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta cashJournals failed: ${it.message}") }

                    faDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertFinancialAccounts(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.FINANCIAL_ACCOUNTS,
                            maxOf(delta.maxUpdatedAtMillis, if (faCursor == 0L) System.currentTimeMillis() else faCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta financialAccounts failed: ${it.message}") }

                    nonOpDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertNonOperationalEntries(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.NON_OPERATIONAL,
                            maxOf(delta.maxUpdatedAtMillis, if (nonOpCursor == 0L) System.currentTimeMillis() else nonOpCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta nonOperational failed: ${it.message}") }

                    wrDeferred?.await()?.onSuccess { delta ->
                        if (delta.items.isNotEmpty()) localMirrorRepository.upsertWeighingRecords(workspaceUid, delta.items)
                        syncCursorStore.setCursorMillis(
                            workspaceUid,
                            SyncCollectionKeys.WEIGHING_RECORDS,
                            maxOf(delta.maxUpdatedAtMillis, if (wrCursor == 0L) System.currentTimeMillis() else wrCursor)
                        )
                    }?.onFailure { allCoreSucceeded = false; Log.w(TAG, "Delta weighingRecords failed: ${it.message}") }

                    tombDeferred.await().onSuccess { delta ->
                        if (delta.items.isNotEmpty()) {
                            delta.items.groupBy { it.collection }.forEach { (col, records) ->
                                val localType = SyncCollectionKeys.toLocalCollectionType(col)
                                if (localType != null) {
                                    localMirrorRepository.deleteRecords(
                                        workspaceUid,
                                        localType,
                                        records.map { it.recordId }
                                    )
                                }
                            }
                        }
                        syncCursorStore.setTombstoneCursorMillis(
                            workspaceUid,
                            maxOf(delta.maxUpdatedAtMillis, System.currentTimeMillis())
                        )
                    }

                    if (allCoreSucceeded) {
                        syncCursorStore.setBootstrapCompleted(workspaceUid, true)
                        val doneAt = System.currentTimeMillis()
                        syncCursorStore.setLastDeltaSyncMillis(workspaceUid, doneAt)
                        _lastDeltaSyncMillis.value = doneAt
                    }
                }
            } finally {
                _isDeltaSyncing.value = false
            }
        }
    }

    private val _storeProductsMirror = MutableStateFlow<List<com.example.data.model.StoreProduct>>(emptyList())
    val storeProductsMirror: StateFlow<List<com.example.data.model.StoreProduct>> = _storeProductsMirror.asStateFlow()

    private val _storeSalesMirror = MutableStateFlow<List<com.example.data.model.StoreSale>>(emptyList())
    val storeSalesMirror: StateFlow<List<com.example.data.model.StoreSale>> = _storeSalesMirror.asStateFlow()

    private val _storePurchasesMirror = MutableStateFlow<List<com.example.data.model.StorePurchase>>(emptyList())
    val storePurchasesMirror: StateFlow<List<com.example.data.model.StorePurchase>> = _storePurchasesMirror.asStateFlow()

    private val _storeAdjustmentsMirror = MutableStateFlow<List<com.example.data.model.StoreStockAdjustment>>(emptyList())
    val storeAdjustmentsMirror: StateFlow<List<com.example.data.model.StoreStockAdjustment>> = _storeAdjustmentsMirror.asStateFlow()

    private val _storeDeliveryNotesMirror = MutableStateFlow<List<com.example.data.model.DeliveryNote>>(emptyList())
    val storeDeliveryNotesMirror: StateFlow<List<com.example.data.model.DeliveryNote>> = _storeDeliveryNotesMirror.asStateFlow()

    fun syncStoreFinancialsMirror(
        products: List<com.example.data.model.StoreProduct>,
        sales: List<com.example.data.model.StoreSale>,
        purchases: List<com.example.data.model.StorePurchase>,
        adjustments: List<com.example.data.model.StoreStockAdjustment> = emptyList(),
        deliveryNotes: List<com.example.data.model.DeliveryNote> = emptyList()
    ) {
        _storeProductsMirror.value = products
        _storeSalesMirror.value = sales
        _storePurchasesMirror.value = purchases
        _storeAdjustmentsMirror.value = adjustments
        _storeDeliveryNotesMirror.value = deliveryNotes
    }

    private data class LedgerExtraFlows(
        val debtEntries: List<DebtLedgerEntry>,
        val expenses: List<ExpenseEntry>,
        val journals: List<CashJournalEntry>,
        val nonOp: List<com.example.data.model.NonOperationalEntry>,
        val storeSales: List<com.example.data.model.StoreSale>,
        val storePurchases: List<com.example.data.model.StorePurchase>
    )

    private val debtExpensesAndJournalsFlow = combine(
        debtEntries,
        expensesState,
        cashJournalsState
    ) { entries, expState, journalState ->
        val expenses = if (expState is UiState.Success) expState.data.map { it.expense } else emptyList()
        val journals = if (journalState is UiState.Success) journalState.data.map { it.entry } else emptyList()
        Triple(entries, expenses, journals)
    }

    private val ledgerExtraFlows = combine(
        debtExpensesAndJournalsFlow,
        nonOperationalEntries,
        _storeSalesMirror,
        _storePurchasesMirror
    ) { (entries, expenses, journals), nonOp, storeSales, storePurchases ->
        LedgerExtraFlows(entries, expenses, journals, nonOp, storeSales, storePurchases)
    }

    val multiAccountSnapshot: StateFlow<com.example.domain.MultiAccountFinancialSnapshot> = combine(
        financialAccounts,
        businessProfile,
        transactionsState,
        salesState,
        ledgerExtraFlows
    ) { accounts, profile, txState, saleState, extras ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()
        com.example.domain.AccountBalanceCalculator.computeAccountBalances(
            storedAccounts = accounts,
            profile = profile,
            purchases = purchases,
            sales = sales,
            expenses = extras.expenses,
            debtEntries = extras.debtEntries,
            cashJournals = extras.journals,
            nonOperationalEntries = extras.nonOp,
            storeSales = extras.storeSales,
            storePurchases = extras.storePurchases
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = com.example.domain.MultiAccountFinancialSnapshot()
        )

    val financialSummary: StateFlow<FinancialSummary> = combine(
        multiAccountSnapshot,
        transactionsState,
        salesState,
        partySummaries,
        debtExpensesAndJournalsFlow
    ) { multiAcc, txState, saleState, summaries, (entries, expenses, journals) ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

        val cashOut = purchases.sumOf { it.cashPaid }
        val bankOut = purchases.sumOf { it.bankPaid }
        val cashIn = sales.sumOf { it.cashReceived }
        val bankIn = sales.sumOf { it.bankReceived }

        val debtImpact = PartyBalanceCalculator.computeDebtCashImpact(entries)
        val journalImpact = CashMutationCalculator.computeJournalImpact(journals)

        val cashOutExpenses = expenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val bankOutExpenses = expenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.amount.coerceAtLeast(0.0) }

        val totalPayable = summaries.sumOf { it.currentPayable }
        val totalReceivable = summaries.sumOf { it.currentReceivable }
        val payableCount = summaries.count { it.currentPayable > 0.5 }
        val receivableCount = summaries.count { it.currentReceivable > 0.5 }

        FinancialSummary(
            initialCashBalance = multiAcc.totalInitialCash,
            initialBankBalance = multiAcc.totalInitialBank,
            currentCashBalance = multiAcc.totalCashBalance,
            currentBankBalance = multiAcc.totalBankBalance,
            staffEceranBalance = multiAcc.totalStaffEceranBalance,
            cashAccountCount = multiAcc.cashAccounts.size.coerceAtLeast(1),
            bankAccountCount = multiAcc.bankAccounts.size.coerceAtLeast(1),
            staffEceranCount = multiAcc.staffEceranAccounts.size,
            totalOtherIncome = multiAcc.totalOtherIncome,
            totalCashOutPurchases = cashOut,
            totalBankOutPurchases = bankOut,
            totalCashInSales = cashIn,
            totalBankInSales = bankIn,
            totalDebtCashIn = debtImpact.cashIn,
            totalDebtCashOut = debtImpact.cashOut,
            totalDebtBankIn = debtImpact.bankIn,
            totalDebtBankOut = debtImpact.bankOut,
            totalCashOutExpenses = cashOutExpenses,
            totalBankOutExpenses = bankOutExpenses,
            totalExpenses = cashOutExpenses + bankOutExpenses,
            totalJournalCashIn = journalImpact.cashIn,
            totalJournalCashOut = journalImpact.cashOut,
            totalJournalBankIn = journalImpact.bankIn,
            totalJournalBankOut = journalImpact.bankOut,
            totalPayableToSellers = totalPayable,
            totalReceivableFromBuyers = totalReceivable,
            activePayablePartyCount = payableCount,
            activeReceivablePartyCount = receivableCount
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = FinancialSummary()
        )

    val commodityStocks: StateFlow<List<CommodityStockSummary>> = combine(
        transactionsState,
        salesState
    ) { txState, saleState ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()
        FifoCalculator.computeAllCommodityStocks(purchases, sales)
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun saveBusinessProfile(
        businessName: String,
        businessAddress: String,
        businessPhone: String,
        appsScriptUrl: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveBusinessProfile(
                businessName = businessName,
                businessAddress = businessAddress,
                businessPhone = businessPhone,
                appsScriptUrl = appsScriptUrl,
                existingProfile = businessProfile.value
            )
            result.onSuccess {
                coordinationRepository.syncWorkspacePublicInfo(
                    businessName = businessName,
                    businessAddress = businessAddress,
                    businessPhone = businessPhone,
                    defaultStaffAllowEceran = businessProfile.value.defaultStaffAllowEceran,
                    activeReceiptTemplateId = activeReceiptTemplateId.value,
                    activeStoreReceiptTemplateId = activeStoreReceiptTemplateId.value,
                    activeLayoutPresetId = activeLayoutPresetId.value,
                    isOnline = isOnline.value
                )
                _statusBanner.value = "Pengaturan usaha berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan pengaturan: ${err.localizedMessage ?: "Kesalahan tidak diketahui"}"
            }
        }
    }

    fun saveReceiptPreset(
        preset: ReceiptDesignPreset,
        activateForHasilBumi: Boolean = false,
        activateForStore: Boolean = false,
        setActive: Boolean = false,
        onComplete: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val existingCount = cloudReceiptPresets.value.size
            val isNewDoc = !preset.cloudSaved || preset.id.startsWith("builtin_")
            if (isNewDoc && existingCount >= 12) {
                val msg = "Maksimal 12 preset kustom tersimpan di Cloud. Hapus salah satu preset lama terlebih dahulu."
                _statusBanner.value = msg
                onError(msg)
                return@launch
            }

            val result = receiptTemplateRepository.saveTemplate(
                preset = preset,
                isOnline = isOnline.value
            )
            result.onSuccess { savedId ->
                val savedPreset = preset.copy(
                    id = savedId,
                    cloudSaved = true,
                    createdAt = preset.createdAt ?: com.google.firebase.Timestamp.now()
                )
                _cloudReceiptPresets.value = (_cloudReceiptPresets.value.filterNot { it.id == savedId } + savedPreset)
                    .sortedWith(compareBy<ReceiptDesignPreset> { it.sortOrder }.thenBy { it.name })
                val doHasilBumi = activateForHasilBumi || setActive
                val doStore = activateForStore
                if (doHasilBumi || doStore) {
                    if (doHasilBumi) ReceiptActiveThemeHolder.updateActive(savedPreset, appContext)
                    if (doStore) ReceiptActiveThemeHolder.updateActiveStore(savedPreset, appContext)
                    val prof = businessProfile.value
                    coordinationRepository.syncWorkspacePublicInfo(
                        businessName = prof.businessName,
                        businessAddress = prof.businessAddress,
                        businessPhone = prof.businessPhone,
                        defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                        activeReceiptTemplateId = if (doHasilBumi) savedId else activeReceiptTemplateId.value,
                        activeStoreReceiptTemplateId = if (doStore) savedId else activeStoreReceiptTemplateId.value,
                        activeLayoutPresetId = activeLayoutPresetId.value,
                        isOnline = isOnline.value
                    )
                }
                _statusBanner.value = when {
                    doHasilBumi && doStore -> "Desain \"${savedPreset.name}\" tersimpan & aktif untuk Hasil Bumi + Toko."
                    doHasilBumi -> "Desain \"${savedPreset.name}\" tersimpan & aktif untuk Mode Hasil Bumi."
                    doStore -> "Desain \"${savedPreset.name}\" tersimpan & aktif untuk Mode Toko."
                    else -> "Preset nota \"${savedPreset.name}\" berhasil disimpan ke Cloud."
                }
                onComplete(savedId)
            }.onFailure { err ->
                val msg = "Gagal menyimpan desain nota: ${err.localizedMessage ?: "Kesalahan jaringan"}"
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun activateReceiptPreset(
        preset: ReceiptDesignPreset,
        forHasilBumi: Boolean = true,
        forStore: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (forHasilBumi) ReceiptActiveThemeHolder.updateActive(preset, appContext)
            if (forStore) ReceiptActiveThemeHolder.updateActiveStore(preset, appContext)
            val targetHasilBumiId = if (forHasilBumi) preset.id else activeReceiptTemplateId.value
            val targetStoreId = if (forStore) preset.id else activeStoreReceiptTemplateId.value
            val prof = businessProfile.value
            val result = coordinationRepository.syncWorkspacePublicInfo(
                businessName = prof.businessName,
                businessAddress = prof.businessAddress,
                businessPhone = prof.businessPhone,
                defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                activeReceiptTemplateId = targetHasilBumiId,
                activeStoreReceiptTemplateId = targetStoreId,
                activeLayoutPresetId = activeLayoutPresetId.value,
                isOnline = isOnline.value
            )
            val modeText = when {
                forHasilBumi && forStore -> "Mode Hasil Bumi & Mode Toko"
                forStore -> "Mode Toko"
                else -> "Mode Hasil Bumi"
            }
            result.onSuccess {
                _statusBanner.value = "Tema aktif $modeText: ${preset.name} (sinkron semua perangkat)."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Tema aktif $modeText di perangkat ini (sinkron tertunda: ${err.localizedMessage ?: "offline"})."
                onComplete()
            }
        }
    }

    fun deleteReceiptPreset(
        templateId: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = receiptTemplateRepository.deleteTemplate(
                templateId = templateId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _cloudReceiptPresets.value = _cloudReceiptPresets.value.filterNot { it.id == templateId }
                val resetHb = activeReceiptTemplateId.value == templateId
                val resetStore = activeStoreReceiptTemplateId.value == templateId
                if (resetHb || resetStore) {
                    if (resetHb) ReceiptActiveThemeHolder.updateActive(ReceiptBuiltInPresets.defaultPreset, appContext)
                    if (resetStore) ReceiptActiveThemeHolder.updateActiveStore(ReceiptBuiltInPresets.defaultStorePreset, appContext)
                    val prof = businessProfile.value
                    coordinationRepository.syncWorkspacePublicInfo(
                        businessName = prof.businessName,
                        businessAddress = prof.businessAddress,
                        businessPhone = prof.businessPhone,
                        defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                        activeReceiptTemplateId = if (resetHb) ReceiptBuiltInPresets.CLASSIC_GREEN_ID else activeReceiptTemplateId.value,
                        activeStoreReceiptTemplateId = if (resetStore) ReceiptBuiltInPresets.MODERN_BLUE_ID else activeStoreReceiptTemplateId.value,
                        activeLayoutPresetId = activeLayoutPresetId.value,
                        isOnline = isOnline.value
                    )
                }
                _statusBanner.value = "Preset nota berhasil dihapus."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus preset: ${err.localizedMessage ?: "Kesalahan"}"
            }
        }
    }

    fun saveLayoutPreset(
        slotId: String,
        name: String,
        authorLabel: String,
        config: WorkspaceLayoutConfig,
        sourceGalleryId: String = "",
        activate: Boolean = true,
        onComplete: (Boolean) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (!LayoutPresetSlots.isCustomSlot(slotId)) {
                val msg = "Pilih Slot 1 atau Slot 2 (maksimal 2 preset kustom selain Default)."
                _statusBanner.value = msg
                onError(msg)
                return@launch
            }
            val existing = userLayoutPresets.value.firstOrNull { it.slotId == slotId }
            val safeAuthor = authorLabel.trim().ifBlank {
                businessProfile.value.businessName.trim().take(28).ifBlank { "Pengguna" }
            }
            val result = workspaceLayoutRepository.saveUserLayoutPreset(
                slotId = slotId,
                name = name,
                authorLabel = safeAuthor,
                config = config,
                sourceGalleryId = sourceGalleryId,
                existingCreatedAt = existing?.createdAt,
                isOnline = isOnline.value
            )
            result.onSuccess { outcome ->
                val nowTs = com.google.firebase.Timestamp.now()
                val updatedPreset = UserLayoutPreset(
                    id = slotId,
                    userId = activeWorkspaceUid.value,
                    slotId = slotId,
                    name = name.trim().take(60).ifBlank { LayoutPresetSlots.displaySlotLabel(slotId) },
                    authorLabel = safeAuthor.trim().take(40).ifBlank { "Pengguna" },
                    layoutJson = config.toJsonString(),
                    changeCount = outcome.changeCount,
                    publishedToGallery = outcome.publishedToGallery,
                    sourceGalleryId = sourceGalleryId.trim().take(128),
                    createdAt = existing?.createdAt ?: nowTs,
                    updatedAt = nowTs
                )
                _userLayoutPresets.value = (_userLayoutPresets.value.filterNot { it.slotId == slotId } + updatedPreset)
                    .sortedBy { it.slotId }
                if (outcome.publishedToGallery || existing?.publishedToGallery == true) {
                    communityGalleryLoadedAtMillis = 0L
                }
                if (activate) {
                    WorkspaceLayoutHolder.updateActive(config, slotId, appContext)
                    val prof = businessProfile.value
                    coordinationRepository.syncWorkspacePublicInfo(
                        businessName = prof.businessName,
                        businessAddress = prof.businessAddress,
                        businessPhone = prof.businessPhone,
                        defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                        activeReceiptTemplateId = activeReceiptTemplateId.value,
                        activeStoreReceiptTemplateId = activeStoreReceiptTemplateId.value,
                        activeLayoutPresetId = slotId,
                        isOnline = isOnline.value
                    )
                }
                _statusBanner.value = if (outcome.publishedToGallery) {
                    "Preset \"$name\" (${outcome.changeCount} ubahan) tersimpan & otomatis tampil di Galeri Layout Komunitas!"
                } else {
                    "Preset \"$name\" (${outcome.changeCount} ubahan) berhasil disimpan di ${LayoutPresetSlots.displaySlotLabel(slotId)}."
                }
                onComplete(outcome.publishedToGallery)
            }.onFailure { err ->
                val msg = "Gagal menyimpan preset tata letak: ${err.localizedMessage ?: "Kesalahan jaringan"}"
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun activateLayoutSlot(
        slotId: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val targetSlot = if (LayoutPresetSlots.isCustomSlot(slotId)) slotId else LayoutPresetSlots.DEFAULT_ID
            val targetConfig = if (LayoutPresetSlots.isCustomSlot(targetSlot)) {
                userLayoutPresets.value.firstOrNull { it.slotId == targetSlot }?.parsedConfig()
                    ?: WorkspaceLayoutConfig.defaultConfig()
            } else {
                WorkspaceLayoutConfig.defaultConfig()
            }
            WorkspaceLayoutHolder.updateActive(targetConfig, targetSlot, appContext)
            val prof = businessProfile.value
            val result = coordinationRepository.syncWorkspacePublicInfo(
                businessName = prof.businessName,
                businessAddress = prof.businessAddress,
                businessPhone = prof.businessPhone,
                defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                activeReceiptTemplateId = activeReceiptTemplateId.value,
                activeStoreReceiptTemplateId = activeStoreReceiptTemplateId.value,
                activeLayoutPresetId = targetSlot,
                isOnline = isOnline.value
            )
            val label = userLayoutPresets.value.firstOrNull { it.slotId == targetSlot }?.name
                ?: LayoutPresetSlots.displaySlotLabel(targetSlot)
            result.onSuccess {
                _statusBanner.value = "Tata letak aktif: $label (sinkron semua perangkat)."
                onComplete()
            }.onFailure {
                _statusBanner.value = "Tata letak aktif: $label di perangkat ini."
                onComplete()
            }
        }
    }

    fun deleteLayoutPreset(
        slotId: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = workspaceLayoutRepository.deleteUserLayoutPreset(
                slotId = slotId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _userLayoutPresets.value = _userLayoutPresets.value.filterNot { it.slotId == slotId }
                communityGalleryLoadedAtMillis = 0L
                if (activeLayoutPresetId.value == slotId) {
                    WorkspaceLayoutHolder.updateActive(
                        WorkspaceLayoutConfig.defaultConfig(),
                        LayoutPresetSlots.DEFAULT_ID,
                        appContext
                    )
                    val prof = businessProfile.value
                    coordinationRepository.syncWorkspacePublicInfo(
                        businessName = prof.businessName,
                        businessAddress = prof.businessAddress,
                        businessPhone = prof.businessPhone,
                        defaultStaffAllowEceran = prof.defaultStaffAllowEceran,
                        activeReceiptTemplateId = activeReceiptTemplateId.value,
                        activeStoreReceiptTemplateId = activeStoreReceiptTemplateId.value,
                        activeLayoutPresetId = LayoutPresetSlots.DEFAULT_ID,
                        isOnline = isOnline.value
                    )
                }
                _statusBanner.value = "${LayoutPresetSlots.displaySlotLabel(slotId)} berhasil dihapus."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus preset tata letak: ${err.localizedMessage ?: "Kesalahan"}"
            }
        }
    }

    fun installCommunityLayoutPreset(
        publicPreset: PublicLayoutPreset,
        targetSlotId: String,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val parsed = publicPreset.parsedConfig()
        saveLayoutPreset(
            slotId = targetSlotId,
            name = publicPreset.name.ifBlank { "Preset Komunitas" },
            authorLabel = businessProfile.value.businessName.trim().take(28).ifBlank { "Pengguna" },
            config = parsed,
            sourceGalleryId = publicPreset.id,
            activate = true,
            onComplete = {
                if (publicPreset.authorUid != currentUserId) {
                    _communityLayoutPresets.value = _communityLayoutPresets.value.map { item ->
                        if (item.id == publicPreset.id) item.copy(installCount = item.installCount + 1) else item
                    }
                }
                viewModelScope.launch {
                    workspaceLayoutRepository.incrementCommunityInstallCount(
                        publicId = publicPreset.id,
                        authorUid = publicPreset.authorUid,
                        isOnline = isOnline.value
                    )
                }
                _statusBanner.value = "Preset \"${publicPreset.name}\" terpasang & aktif di ${LayoutPresetSlots.displaySlotLabel(targetSlotId)}!"
                onComplete()
            },
            onError = onError
        )
    }

    fun dismissNewWidgetNotification(widgetId: String) {
        layoutPrefsStore.markAddOnWidgetSeen(widgetId)
        _seenAddOnWidgetIds.value = layoutPrefsStore.getSeenAddOnWidgetIds()
    }

    fun placeAddOnWidget(
        widgetId: String,
        targetHost: WidgetHostTarget,
        onComplete: () -> Unit = {}
    ) {
        layoutPrefsStore.markAddOnWidgetSeen(widgetId)
        _seenAddOnWidgetIds.value = layoutPrefsStore.getSeenAddOnWidgetIds()
        val updatedConfig = activeLayoutConfig.value.placeAddOnWidget(widgetId, targetHost)
        val currentSlot = activeLayoutPresetId.value
        val targetSlot = if (LayoutPresetSlots.isCustomSlot(currentSlot)) {
            currentSlot
        } else {
            LayoutPresetSlots.SLOT_1
        }
        val existing = userLayoutPresets.value.firstOrNull { it.slotId == targetSlot }
        val presetName = existing?.name?.ifBlank { "Tata Letak Kustom 1" } ?: "Tata Letak Kustom 1"
        val widgetTitle = AppWidgetRegistry.find(widgetId)?.title ?: "Widget Baru"
        saveLayoutPreset(
            slotId = targetSlot,
            name = presetName,
            authorLabel = existing?.authorLabel.orEmpty(),
            config = updatedConfig,
            sourceGalleryId = existing?.sourceGalleryId.orEmpty(),
            activate = true,
            onComplete = {
                _statusBanner.value = if (targetHost == WidgetHostTarget.UNPLACED) {
                    "\"$widgetTitle\" disimpan di daftar Widget Baru."
                } else {
                    "\"$widgetTitle\" berhasil dipasang di ${targetHost.label}!"
                }
                onComplete()
            }
        )
    }

    fun toggleWeighingOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.saveWeighingOnlyMode(
                weighingOnlyMode = enabled,
                existingProfile = businessProfile.value,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = if (enabled) {
                    "Mode Timbang Saja aktif — menu Buku Besar, Keuangan & Penjualan disembunyikan."
                } else {
                    "Mode Lengkap aktif — seluruh menu Buku Besar & Keuangan ditampilkan."
                }
            }.onFailure { err ->
                _statusBanner.value = "Gagal mengubah mode: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveInitialBalances(
        initialCashBalance: Double,
        initialBankBalance: Double,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveInitialBalances(
                initialCashBalance = initialCashBalance,
                initialBankBalance = initialBankBalance,
                existingProfile = businessProfile.value,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Saldo awal kas tunai & bank berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan saldo awal: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveCommodityConfig(
        config: CommodityConfig,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val isFirstCustomization = firestoreCommoditiesFlow.value.isEmpty()
            val seedOthers = if (isFirstCustomization) {
                CommodityRules.defaultCommodityConfigs.filterNot {
                    it.id == config.id ||
                        it.name.trim().lowercase(idLocale) == config.name.trim().lowercase(idLocale)
                }
            } else {
                emptyList()
            }
            val result = repository.saveCommodityConfig(
                config = config,
                seedBatchIfEmpty = seedOthers,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                val toUpsert = buildList {
                    add(saved)
                    seedOthers.forEach { seed ->
                        add(
                            seed.copy(
                                id = NotaRepository.buildCommodityDocId(seed.name),
                                userId = currentUserId
                            )
                        )
                    }
                }
                localMirrorRepository.upsertCommodities(currentUserId, toUpsert)
                _statusBanner.value = "Jenis barang \"${saved.name}\" berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan jenis barang: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteCommodityConfig(config: CommodityConfig) {
        val currentList = commodityConfigs.value
        if (currentList.size <= 1) {
            _statusBanner.value = "Minimal harus tersisa 1 jenis barang."
            return
        }
        viewModelScope.launch {
            val isFirstCustomization = firestoreCommoditiesFlow.value.isEmpty()
            val seedRemaining = if (isFirstCustomization) {
                CommodityRules.defaultCommodityConfigs.filterNot { it.id == config.id }
            } else {
                emptyList()
            }
            val result = repository.deleteCommodityConfig(
                commodityId = config.id,
                seedRemainingIfEmpty = seedRemaining,
                isOnline = isOnline.value
            )
            result.onSuccess {
                if (seedRemaining.isNotEmpty()) {
                    localMirrorRepository.upsertCommodities(
                        currentUserId,
                        seedRemaining.map {
                            it.copy(id = NotaRepository.buildCommodityDocId(it.name), userId = currentUserId)
                        }
                    )
                } else if (config.id.isNotBlank() && !config.id.startsWith("default_")) {
                    localMirrorRepository.deleteRecord(
                        currentUserId,
                        LocalCollectionType.COMMODITIES,
                        config.id
                    )
                }
                _statusBanner.value = "Jenis barang \"${config.name}\" berhasil dihapus."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus jenis barang: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val result = repository.deleteTransaction(
                transactionId = transactionId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(
                    currentUserId,
                    LocalCollectionType.TRANSACTIONS,
                    transactionId
                )
                _statusBanner.value = "Transaksi pembelian berhasil dihapus."
                scheduleDriveAutoSyncIfEnabled()
                scheduleUplineSummarySync()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus transaksi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteSale(saleId: String) {
        viewModelScope.launch {
            val result = repository.deleteSale(
                saleId = saleId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(
                    currentUserId,
                    LocalCollectionType.SALES,
                    saleId
                )
                _statusBanner.value = "Transaksi penjualan berhasil dihapus."
                scheduleDriveAutoSyncIfEnabled()
                scheduleUplineSummarySync()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus penjualan: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    suspend fun saveWeighingTransaction(
        transaction: WeighingTransaction,
        sourceDraftId: String? = null
    ): Result<WeighingTransaction> {
        val knownSellers = savedSellers.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val knownCommodities = savedCommodities.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val wasOnline = isOnline.value
        var createdId = ""
        val result = repository.saveTransaction(
            transaction = transaction,
            knownSellers = knownSellers,
            knownCommodities = knownCommodities,
            isOnline = wasOnline,
            onCloudCommitted = {
                if (createdId.isNotBlank()) {
                    viewModelScope.launch {
                        localMirrorRepository.markRecordSynced(
                            currentUserId,
                            LocalCollectionType.TRANSACTIONS,
                            createdId
                        )
                    }
                }
            }
        )
        result.onSuccess { saved ->
            createdId = saved.id
            localMirrorRepository.upsertTransactions(
                currentUserId,
                listOf(saved),
                pendingSync = !wasOnline
            )
            val newCatalogEntries = buildList {
                val sellerKey = saved.sellerName.trim().lowercase(idLocale)
                if (sellerKey.isNotEmpty() && sellerKey !in knownSellers) {
                    add(
                        CatalogEntry(
                            id = NotaRepository.buildCatalogDocId(CatalogType.SELLER, saved.sellerName),
                            userId = currentUserId,
                            entryType = CatalogType.SELLER.name,
                            name = saved.sellerName
                        )
                    )
                }
                val commKey = saved.commodityName.trim().lowercase(idLocale)
                if (commKey.isNotEmpty() && commKey !in knownCommodities) {
                    add(
                        CatalogEntry(
                            id = NotaRepository.buildCatalogDocId(CatalogType.COMMODITY, saved.commodityName),
                            userId = currentUserId,
                            entryType = CatalogType.COMMODITY.name,
                            name = saved.commodityName
                        )
                    )
                }
            }
            if (newCatalogEntries.isNotEmpty()) {
                localMirrorRepository.upsertCatalog(currentUserId, newCatalogEntries)
            }
            if (!sourceDraftId.isNullOrBlank()) {
                viewModelScope.launch {
                    repository.deleteWeighingDraft(
                        draftId = sourceDraftId,
                        isOnline = isOnline.value
                    )
                }
            }
            scheduleDriveAutoSyncIfEnabled()
            scheduleUplineSummarySync()
            val scriptUrl = businessProfile.value.appsScriptUrl.trim()
            if (scriptUrl.startsWith("https://") && isOnline.value) {
                viewModelScope.launch {
                    cloudSyncRepository.pushToAppsScript(
                        webAppUrl = scriptUrl,
                        businessName = businessProfile.value.businessName,
                        transaction = saved
                    ).onFailure { err ->
                        Log.w(TAG, "Optional Apps Script push failed: ${err.message}")
                    }
                }
            }
        }
        return result
    }

    suspend fun saveSalesTransaction(
        sale: SalesTransaction,
        sourceDraftId: String? = null
    ): Result<SalesTransaction> {
        val knownBuyers = savedBuyers.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val wasOnline = isOnline.value
        var createdId = ""
        val result = repository.saveSale(
            sale = sale,
            knownBuyers = knownBuyers,
            isOnline = wasOnline,
            onCloudCommitted = {
                if (createdId.isNotBlank()) {
                    viewModelScope.launch {
                        localMirrorRepository.markRecordSynced(
                            currentUserId,
                            LocalCollectionType.SALES,
                            createdId
                        )
                    }
                }
            }
        )
        result.onSuccess { saved ->
            createdId = saved.id
            localMirrorRepository.upsertSales(
                currentUserId,
                listOf(saved),
                pendingSync = !wasOnline
            )
            val buyerKey = saved.buyerName.trim().lowercase(idLocale)
            if (buyerKey.isNotEmpty() && buyerKey !in knownBuyers) {
                localMirrorRepository.upsertCatalog(
                    currentUserId,
                    listOf(
                        CatalogEntry(
                            id = NotaRepository.buildCatalogDocId(CatalogType.BUYER, saved.buyerName),
                            userId = currentUserId,
                            entryType = CatalogType.BUYER.name,
                            name = saved.buyerName
                        )
                    )
                )
            }
            if (!sourceDraftId.isNullOrBlank()) {
                viewModelScope.launch {
                    repository.deleteWeighingDraft(
                        draftId = sourceDraftId,
                        isOnline = isOnline.value
                    )
                }
            }
            scheduleDriveAutoSyncIfEnabled()
            scheduleUplineSummarySync()
        }
        return result
    }

    suspend fun saveWeighingRecord(
        record: WeighingRecord,
        sourceDraftId: String? = null
    ): Result<WeighingRecord> {
        val wasOnline = isOnline.value
        var createdId = ""
        val result = coordinationRepository.saveWeighingRecord(
            record = record,
            isOnline = wasOnline,
            onCloudCommitted = {
                if (createdId.isNotBlank()) {
                    viewModelScope.launch {
                        localMirrorRepository.markRecordSynced(
                            currentUserId,
                            LocalCollectionType.WEIGHING_RECORDS,
                            createdId
                        )
                    }
                }
            }
        )
        result.onSuccess { saved ->
            createdId = saved.id
            localMirrorRepository.upsertWeighingRecords(
                currentUserId,
                listOf(saved),
                pendingSync = !wasOnline
            )
            if (!sourceDraftId.isNullOrBlank()) {
                viewModelScope.launch {
                    repository.deleteWeighingDraft(
                        draftId = sourceDraftId,
                        isOnline = isOnline.value
                    )
                }
            }
            _statusBanner.value = "Nota timbang \"${saved.partyName}\" tersimpan ke Riwayat Timbang (tanpa Buku Besar)."
            scheduleUplineSummarySync()
        }.onFailure { err ->
            _statusBanner.value = "Gagal menyimpan Riwayat Timbang: ${err.localizedMessage ?: "Coba lagi"}"
        }
        return result
    }

    fun deleteWeighingRecord(recordId: String) {
        viewModelScope.launch {
            val result = coordinationRepository.deleteWeighingRecord(
                recordId = recordId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(
                    currentUserId,
                    LocalCollectionType.WEIGHING_RECORDS,
                    recordId
                )
                _statusBanner.value = "Riwayat timbang berhasil dihapus."
                scheduleUplineSummarySync()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus riwayat timbang: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    suspend fun saveWeighingDraft(draft: WeighingDraft): Result<WeighingDraft> {
        val deviceName = activeDeviceDisplayName.value.ifBlank { defaultDeviceName }
        val enriched = draft.copy(
            createdByDeviceId = currentDeviceId,
            createdByDeviceName = deviceName
        )
        return repository.saveWeighingDraft(
            draft = enriched,
            isOnline = isOnline.value,
            workspaceUid = activeWorkspaceUid.value
        )
    }

    suspend fun updateWeighingDraftByStaff(
        originalDraft: WeighingDraft,
        editedDraft: WeighingDraft
    ): Result<WeighingDraft> {
        val deviceName = activeDeviceDisplayName.value.ifBlank { defaultDeviceName }
        return repository.updateWeighingDraftWithStaffEdit(
            originalDraft = originalDraft,
            editedDraft = editedDraft,
            editedByDeviceName = deviceName,
            isOnline = isOnline.value,
            workspaceUid = activeWorkspaceUid.value
        )
    }

    fun approveEceranDraftToTransaction(
        draft: WeighingDraft,
        overrideCashAccountId: String? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val snapshot = multiAccountSnapshot.value
            val resolvedCashSummary = when {
                !overrideCashAccountId.isNullOrBlank() ->
                    snapshot.allAccountSummaries.firstOrNull { it.account.id == overrideCashAccountId }
                        ?: snapshot.defaultCashAccount
                else ->
                    AccountBalanceCalculator.findStaffEceranAccount(
                        accounts = snapshot.allAccountSummaries,
                        staffIdOrDeviceId = draft.createdByDeviceId,
                        staffName = draft.createdByDeviceName
                    ) ?: snapshot.defaultCashAccount
            }
            val resolvedBankSummary = snapshot.defaultBankAccount
            val rawTx = draft.toPreviewPurchaseTransaction()
            val enrichedTx = rawTx.copy(
                cashAccountId = if (rawTx.cashPaid > 0.5) resolvedCashSummary?.account?.id.orEmpty() else "",
                cashAccountName = if (rawTx.cashPaid > 0.5) resolvedCashSummary?.account?.displayTitle().orEmpty() else "",
                bankAccountId = if (rawTx.bankPaid > 0.5) resolvedBankSummary?.account?.id.orEmpty() else "",
                bankAccountName = if (rawTx.bankPaid > 0.5) resolvedBankSummary?.account?.displayTitle().orEmpty() else "",
                bankTransferDetail = if (rawTx.bankPaid > 0.5) {
                    val matchedContact = contacts.value.firstOrNull {
                        it.name.equals(rawTx.sellerName.trim(), ignoreCase = true)
                    }
                    TransferDetailFormatter.buildPurchaseTransferDetail(
                        warehouseBank = resolvedBankSummary?.account,
                        customerBankName = matchedContact?.bankName.orEmpty(),
                        customerAccountNumber = matchedContact?.bankAccountNumber.orEmpty(),
                        customerAccountHolder = matchedContact?.bankAccountHolder.orEmpty()
                    )
                } else ""
            )
            val result = saveWeighingTransaction(
                transaction = enrichedTx,
                sourceDraftId = draft.id.ifBlank { null }
            )
            result.onSuccess {
                val cashLabel = if (enrichedTx.cashPaid > 0.5 && enrichedTx.cashAccountName.isNotBlank()) {
                    " (Tunai dari ${enrichedTx.cashAccountName})"
                } else ""
                _statusBanner.value = "Nota Eceran \"${draft.partyName}\" disetujui dan masuk Buku Besar$cashLabel."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyetujui Nota Eceran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteWeighingDraft(draftId: String, showBanner: Boolean = true) {
        viewModelScope.launch {
            val result = repository.deleteWeighingDraft(
                draftId = draftId,
                isOnline = isOnline.value
            )
            if (showBanner) {
                result.onSuccess {
                    _statusBanner.value = "Item antrean review karyawan berhasil dihapus."
                }.onFailure { err ->
                    _statusBanner.value = "Gagal menghapus item antrean: ${err.localizedMessage ?: "Coba lagi"}"
                }
            }
        }
    }

    fun saveContact(
        contact: CustomerContact,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val normalizedName = contact.name.trim().lowercase()
            val existingByName = if (contact.id.isBlank() && normalizedName.isNotEmpty()) {
                contacts.value.firstOrNull { it.name.trim().lowercase() == normalizedName }
            } else {
                null
            }
            val contactToSave = if (existingByName != null) {
                // Preserve existing Mode Toko tag & stored details while applying Hasil Bumi tag
                existingByName.copy(
                    contactType = contact.contactType,
                    address = contact.address.trim().ifBlank { existingByName.address },
                    phone = contact.phone.trim().ifBlank { existingByName.phone },
                    bankName = contact.bankName.trim().ifBlank { existingByName.bankName },
                    bankAccountNumber = contact.bankAccountNumber.trim().ifBlank { existingByName.bankAccountNumber },
                    bankAccountHolder = contact.bankAccountHolder.trim().ifBlank { existingByName.bankAccountHolder },
                    initialReceivable = if (contact.initialReceivable > 0.0 || contact.initialPayable > 0.0) contact.initialReceivable else existingByName.initialReceivable,
                    initialPayable = if (contact.initialReceivable > 0.0 || contact.initialPayable > 0.0) contact.initialPayable else existingByName.initialPayable
                )
            } else {
                contact
            }
            val result = repository.saveContact(
                contact = contactToSave,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                localMirrorRepository.upsertContacts(currentUserId, listOf(saved))
                _statusBanner.value = "Profil \"${saved.name}\" berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan profil: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteContact(
        contactId: String,
        contactName: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.deleteContact(
                contactId = contactId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.CONTACTS, contactId)
                _statusBanner.value = "Profil \"$contactName\" berhasil dihapus."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus profil: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveDebtEntry(
        entry: DebtLedgerEntry,
        allocations: List<com.example.domain.PlannedNoteAllocation> = emptyList(),
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveDebtEntry(
                entry = entry,
                allocations = allocations,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                localMirrorRepository.upsertDebtEntries(currentUserId, listOf(saved))
                val txMap = (transactionsState.value as? UiState.Success)?.data
                    ?.associate { it.transaction.id to it.transaction }.orEmpty()
                val saleMap = (salesState.value as? UiState.Success)?.data
                    ?.associate { it.sale.id to it.sale }.orEmpty()
                val spMap = _storePurchasesMirror.value.associateBy { it.id }
                val ssMap = _storeSalesMirror.value.associateBy { it.id }
                val updatedTx = mutableListOf<WeighingTransaction>()
                val updatedSales = mutableListOf<SalesTransaction>()
                val updatedStorePurchases = mutableListOf<com.example.data.model.StorePurchase>()
                val updatedStoreSales = mutableListOf<com.example.data.model.StoreSale>()

                allocations.filter { it.note.noteId.isNotBlank() && it.allocatedAmount > 0.5 }.forEach { alloc ->
                    val nextUnpaid = alloc.remainingAfter.coerceAtLeast(0.0)
                    val nextSettled = (alloc.note.currentSettled + alloc.allocatedAmount).coerceAtLeast(0.0)
                    val noteCol = alloc.note.collectionName.ifBlank {
                        if (alloc.note.isPurchase) "transactions" else "sales"
                    }
                    when (noteCol) {
                        "transactions" -> txMap[alloc.note.noteId]?.let {
                            updatedTx += it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled)
                        }
                        "sales" -> saleMap[alloc.note.noteId]?.let {
                            updatedSales += it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled)
                        }
                        "storePurchases" -> spMap[alloc.note.noteId]?.let {
                            updatedStorePurchases += it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled)
                        }
                        "storeSales" -> ssMap[alloc.note.noteId]?.let {
                            updatedStoreSales += it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled)
                        }
                    }
                }
                if (updatedTx.isNotEmpty()) localMirrorRepository.upsertTransactions(currentUserId, updatedTx)
                if (updatedSales.isNotEmpty()) localMirrorRepository.upsertSales(currentUserId, updatedSales)
                if (updatedStorePurchases.isNotEmpty()) localMirrorRepository.upsertStorePurchases(currentUserId, updatedStorePurchases)
                if (updatedStoreSales.isNotEmpty()) localMirrorRepository.upsertStoreSales(currentUserId, updatedStoreSales)

                val linkedInfo = if (allocations.isNotEmpty()) {
                    val paidCount = allocations.count { it.willBecomePaid }
                    if (paidCount > 0) " • $paidCount nota lunas" else " • ${allocations.size} nota diperbarui"
                } else {
                    ""
                }
                _statusBanner.value = "${saved.resolvedEntryType().simplifiedActionLabel} untuk ${saved.contactName} tercatat (${saved.resolvedPaymentMethod().label}$linkedInfo)."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal mencatat mutasi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun applyCrossNoteOffset(
        plan: com.example.domain.CrossNoteOffsetPlan,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.applyCrossNoteOffset(
                plan = plan,
                isOnline = isOnline.value
            )
            result.onSuccess {
                mirrorOffsetNoteUpdate(
                    note = plan.payableNote,
                    nextUnpaid = plan.payableNextUnpaid.coerceAtLeast(0.0),
                    nextSettled = plan.payableNextSettled.coerceAtLeast(0.0),
                    nextOffsets = plan.payableNextOffsets.take(30)
                )
                mirrorOffsetNoteUpdate(
                    note = plan.receivableNote,
                    nextUnpaid = plan.receivableNextUnpaid.coerceAtLeast(0.0),
                    nextSettled = plan.receivableNextSettled.coerceAtLeast(0.0),
                    nextOffsets = plan.receivableNextOffsets.take(30)
                )
                _statusBanner.value =
                    "Potong nota ${com.example.domain.Formatters.formatRupiah(plan.amount)} berhasil diterapkan ke kedua nota."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                _statusBanner.value =
                    "Gagal menerapkan potong nota: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    private suspend fun mirrorOffsetNoteUpdate(
        note: com.example.domain.OffsettableNote,
        nextUnpaid: Double,
        nextSettled: Double,
        nextOffsets: List<com.example.data.model.NoteOffsetRecord>
    ) {
        when (note.kind) {
            OffsetNoteKind.HASIL_BUMI_PURCHASE -> {
                (transactionsState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.transaction.id == note.id }?.transaction
                    ?.let {
                        localMirrorRepository.upsertTransactions(
                            currentUserId,
                            listOf(it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled, noteOffsets = nextOffsets))
                        )
                    }
            }
            OffsetNoteKind.HASIL_BUMI_SALE -> {
                (salesState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.sale.id == note.id }?.sale
                    ?.let {
                        localMirrorRepository.upsertSales(
                            currentUserId,
                            listOf(it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled, noteOffsets = nextOffsets))
                        )
                    }
            }
            OffsetNoteKind.STORE_PURCHASE -> {
                _storePurchasesMirror.value.firstOrNull { it.id == note.id }?.let {
                    localMirrorRepository.upsertStorePurchases(
                        currentUserId,
                        listOf(it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled, noteOffsets = nextOffsets))
                    )
                }
            }
            OffsetNoteKind.STORE_SALE -> {
                _storeSalesMirror.value.firstOrNull { it.id == note.id }?.let {
                    localMirrorRepository.upsertStoreSales(
                        currentUserId,
                        listOf(it.copy(unpaidAmount = nextUnpaid, settledAmount = nextSettled, noteOffsets = nextOffsets))
                    )
                }
            }
        }
    }

    fun deleteDebtEntry(
        entry: DebtLedgerEntry,
        storePurchases: List<com.example.data.model.StorePurchase> = emptyList(),
        storeSales: List<com.example.data.model.StoreSale> = emptyList()
    ) {
        viewModelScope.launch {
            val txState = transactionsState.value
            val saleState = salesState.value
            val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
            val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

            val result = repository.deleteDebtEntry(
                entry = entry,
                purchases = purchases,
                sales = sales,
                isOnline = isOnline.value,
                storePurchases = storePurchases,
                storeSales = storeSales
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.DEBT_ENTRIES, entry.id)
                val parsedAllocations = entry.parsedNoteAllocations()
                if (parsedAllocations.isNotEmpty()) {
                    val purchaseById = purchases.associateBy { it.id }
                    val saleById = sales.associateBy { it.id }
                    val spById = storePurchases.associateBy { it.id }
                    val ssById = storeSales.associateBy { it.id }
                    val revertedTx = mutableListOf<WeighingTransaction>()
                    val revertedSales = mutableListOf<SalesTransaction>()
                    val revertedSp = mutableListOf<com.example.data.model.StorePurchase>()
                    val revertedSs = mutableListOf<com.example.data.model.StoreSale>()

                    parsedAllocations.forEach { alloc ->
                        val tx = purchaseById[alloc.noteId]
                        val sale = saleById[alloc.noteId]
                        val sp = spById[alloc.noteId]
                        val ss = ssById[alloc.noteId]
                        when {
                            tx != null -> {
                                val maxObligation = (tx.totalPrice - tx.cashPaid - tx.bankPaid - tx.totalOffsetAmount).coerceAtLeast(0.0)
                                val revert = minOf(alloc.amount, (tx.settledAmount - tx.totalOffsetAmount).coerceAtLeast(0.0))
                                if (revert > 0.005) {
                                    revertedTx += tx.copy(
                                        settledAmount = (tx.settledAmount - revert).coerceAtLeast(0.0),
                                        unpaidAmount = (tx.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                    )
                                }
                            }
                            sale != null -> {
                                val maxObligation = (sale.totalRevenue - sale.cashReceived - sale.bankReceived - sale.totalOffsetAmount).coerceAtLeast(0.0)
                                val revert = minOf(alloc.amount, (sale.settledAmount - sale.totalOffsetAmount).coerceAtLeast(0.0))
                                if (revert > 0.005) {
                                    revertedSales += sale.copy(
                                        settledAmount = (sale.settledAmount - revert).coerceAtLeast(0.0),
                                        unpaidAmount = (sale.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                    )
                                }
                            }
                            sp != null -> {
                                val maxObligation = (sp.totalAmount - sp.cashPaid - sp.bankPaid - sp.totalOffsetAmount).coerceAtLeast(0.0)
                                val revert = minOf(alloc.amount, (sp.settledAmount - sp.totalOffsetAmount).coerceAtLeast(0.0))
                                if (revert > 0.005) {
                                    revertedSp += sp.copy(
                                        settledAmount = (sp.settledAmount - revert).coerceAtLeast(0.0),
                                        unpaidAmount = (sp.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                    )
                                }
                            }
                            ss != null -> {
                                val maxObligation = (ss.totalAmount - ss.cashReceived - ss.bankReceived - ss.totalOffsetAmount).coerceAtLeast(0.0)
                                val revert = minOf(alloc.amount, (ss.settledAmount - ss.totalOffsetAmount).coerceAtLeast(0.0))
                                if (revert > 0.005) {
                                    revertedSs += ss.copy(
                                        settledAmount = (ss.settledAmount - revert).coerceAtLeast(0.0),
                                        unpaidAmount = (ss.unpaidAmount + revert).coerceIn(0.0, maxObligation)
                                    )
                                }
                            }
                        }
                    }
                    if (revertedTx.isNotEmpty()) localMirrorRepository.upsertTransactions(currentUserId, revertedTx)
                    if (revertedSales.isNotEmpty()) localMirrorRepository.upsertSales(currentUserId, revertedSales)
                    if (revertedSp.isNotEmpty()) localMirrorRepository.upsertStorePurchases(currentUserId, revertedSp)
                    if (revertedSs.isNotEmpty()) localMirrorRepository.upsertStoreSales(currentUserId, revertedSs)
                }
                val reverted = parsedAllocations.size
                _statusBanner.value = if (reverted > 0) {
                    "Mutasi dihapus & sisa $reverted nota terkait dikembalikan."
                } else {
                    "Mutasi berhasil dihapus."
                }
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus mutasi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== MULTI-DEVICE ACCESS & ADMIN PIN ====================

    private fun registerCurrentDeviceInternal(role: DeviceRole) {
        viewModelScope.launch {
            repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = defaultDeviceName,
                role = role,
                existsInCloud = false,
                isOnline = isOnline.value
            )
        }
    }

    fun setOrUpdateAdminPin(
        newPin: String,
        currentPinIfRequired: String = "",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!PinSecurityHelper.isValidNewAdminPinFormat(newPin)) {
            onError("PIN Admin harus 4–8 karakter (angka dan/atau huruf).")
            return
        }
        val profile = businessProfile.value
        viewModelScope.launch {
            if (profile.hasAdminPin) {
                val matchesOld = withContext(Dispatchers.Default) {
                    PinSecurityHelper.verifyPin(
                        pin = currentPinIfRequired,
                        saltHex = profile.adminPinSalt,
                        expectedHashHex = profile.adminPinHash
                    )
                }
                if (!matchesOld) {
                    onError("PIN Admin lama tidak cocok.")
                    return@launch
                }
            }

            val (salt, hash, pairingHash) = withContext(Dispatchers.Default) {
                val generatedSalt = PinSecurityHelper.generateSaltHex()
                val computedHash = PinSecurityHelper.hashPin(newPin, generatedSalt)
                val teamHash = PinSecurityHelper.computeTeamPairingHash(generatedSalt, newPin)
                Triple(generatedSalt, computedHash, teamHash)
            }

            val pinResult = repository.saveAdminPin(
                adminPinHash = hash,
                adminPinSalt = salt,
                existingProfile = profile,
                isOnline = isOnline.value
            )
            pinResult.onSuccess {
                // Publish workspace directory + server-side PIN verifier so staff can pair using own Google email
                coordinationRepository.publishWorkspaceDirectoryAndVerifier(
                    adminEmailRaw = currentUserEmail,
                    businessName = profile.businessName,
                    teamPinSalt = salt,
                    teamPinHash = pairingHash,
                    pairingEnabled = true,
                    isOnline = isOnline.value
                )
                coordinationRepository.syncWorkspacePublicInfo(
                    businessName = profile.businessName,
                    businessAddress = profile.businessAddress,
                    businessPhone = profile.businessPhone,
                    defaultStaffAllowEceran = profile.defaultStaffAllowEceran,
                    activeReceiptTemplateId = activeReceiptTemplateId.value,
                    activeStoreReceiptTemplateId = activeStoreReceiptTemplateId.value,
                    activeLayoutPresetId = activeLayoutPresetId.value,
                    isOnline = isOnline.value
                )
                deviceIdentityStore.setCachedPinEnabled(currentUserId, true)
                val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
                repository.upsertDeviceAccess(
                    deviceId = currentDeviceId,
                    deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                    role = DeviceRole.ADMIN,
                    existsInCloud = existingDev != null,
                    isOnline = isOnline.value,
                    allowEceran = existingDev?.allowEceran ?: true
                )
                deviceIdentityStore.setCachedRole(currentUserId, DeviceRole.ADMIN)
                _statusBanner.value = "PIN Admin berhasil disimpan & siap dipakai pairing Karyawan."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menyimpan PIN Admin.")
            }
        }
    }

    /**
     * Verifies the Admin PIN before allowing sensitive actions such as deleting history entries.
     */
    fun verifyAdminPinForAction(
        enteredPin: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMillis) {
            val remainingSec = ((pinLockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
            onError("Terlalu banyak percobaan salah. Coba lagi dalam $remainingSec detik.")
            return
        }
        val profile = businessProfile.value
        if (!profile.hasAdminPin) {
            onError("PIN Admin belum diatur. Atur PIN terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                PinSecurityHelper.verifyPin(
                    pin = enteredPin,
                    saltHex = profile.adminPinSalt,
                    expectedHashHex = profile.adminPinHash
                )
            }
            if (!valid) {
                consecutiveFailedPinAttempts += 1
                if (consecutiveFailedPinAttempts >= MAX_PIN_ATTEMPTS) {
                    pinLockoutUntilMillis = System.currentTimeMillis() + PIN_COOLDOWN_MILLIS
                    consecutiveFailedPinAttempts = 0
                    onError("PIN salah 5 kali. Tunggu 30 detik sebelum mencoba lagi.")
                } else {
                    val left = MAX_PIN_ATTEMPTS - consecutiveFailedPinAttempts
                    onError("PIN Admin salah. Sisa percobaan: $left")
                }
                return@launch
            }
            consecutiveFailedPinAttempts = 0
            pinLockoutUntilMillis = 0L
            onSuccess()
        }
    }

    /**
     * Resets the 4-digit Admin PIN after the active owner re-authenticates their Google account.
     */
    fun resetAdminPinAfterGoogleReAuth(
        verifiedGoogleEmail: String,
        newPin: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val activeEmail = currentUserEmail
        if (activeEmail.isBlank() || !verifiedGoogleEmail.trim().equals(activeEmail, ignoreCase = true)) {
            onError("Akun Google yang dipilih tidak cocok dengan akun pemilik aktif ($activeEmail).")
            return
        }
        if (!PinSecurityHelper.isValidNewAdminPinFormat(newPin)) {
            onError("PIN Admin baru harus 4–8 karakter (angka dan/atau huruf).")
            return
        }
        val profile = businessProfile.value
        viewModelScope.launch {
            val (salt, hash, pairingHash) = withContext(Dispatchers.Default) {
                val generatedSalt = PinSecurityHelper.generateSaltHex()
                val computedHash = PinSecurityHelper.hashPin(newPin, generatedSalt)
                val teamHash = PinSecurityHelper.computeTeamPairingHash(generatedSalt, newPin)
                Triple(generatedSalt, computedHash, teamHash)
            }
            val pinResult = repository.saveAdminPin(
                adminPinHash = hash,
                adminPinSalt = salt,
                existingProfile = profile,
                isOnline = isOnline.value
            )
            pinResult.onSuccess {
                coordinationRepository.publishWorkspaceDirectoryAndVerifier(
                    adminEmailRaw = currentUserEmail,
                    businessName = profile.businessName,
                    teamPinSalt = salt,
                    teamPinHash = pairingHash,
                    pairingEnabled = true,
                    isOnline = isOnline.value
                )
                consecutiveFailedPinAttempts = 0
                pinLockoutUntilMillis = 0L
                deviceIdentityStore.setCachedPinEnabled(currentUserId, true)
                _statusBanner.value = "PIN Admin berhasil disetel ulang."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menyetel ulang PIN Admin.")
            }
        }
    }

    fun verifyAdminPinAndUnlockCurrentDevice(
        enteredPin: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMillis) {
            val remainingSec = ((pinLockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
            onError("Terlalu banyak percobaan salah. Coba lagi dalam $remainingSec detik.")
            return
        }
        val profile = businessProfile.value
        if (!profile.hasAdminPin) {
            onError("PIN Admin belum diatur di akun ini.")
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                PinSecurityHelper.verifyPin(
                    pin = enteredPin,
                    saltHex = profile.adminPinSalt,
                    expectedHashHex = profile.adminPinHash
                )
            }
            if (!valid) {
                consecutiveFailedPinAttempts += 1
                if (consecutiveFailedPinAttempts >= MAX_PIN_ATTEMPTS) {
                    pinLockoutUntilMillis = System.currentTimeMillis() + PIN_COOLDOWN_MILLIS
                    consecutiveFailedPinAttempts = 0
                    onError("PIN salah 5 kali. Tunggu 30 detik sebelum mencoba lagi.")
                } else {
                    val left = MAX_PIN_ATTEMPTS - consecutiveFailedPinAttempts
                    onError("PIN Admin salah. Sisa percobaan: $left")
                }
                return@launch
            }

            consecutiveFailedPinAttempts = 0
            pinLockoutUntilMillis = 0L
            val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
            val result = repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                role = DeviceRole.ADMIN,
                existsInCloud = existingDev != null,
                isOnline = isOnline.value
            )
            result.onSuccess {
                deviceIdentityStore.setCachedRole(currentUserId, DeviceRole.ADMIN)
                _statusBanner.value = "Mode Admin berhasil dibuka pada perangkat ini."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal membuka akses perangkat.")
            }
        }
    }

    fun updateDeviceRole(
        device: DeviceAccess,
        newRole: DeviceRole,
        onError: (String) -> Unit = {}
    ) {
        if (newRole.isStaff && !businessProfile.value.hasAdminPin) {
            onError("Buat PIN Admin terlebih dahulu sebelum mengunci perangkat ke Mode Karyawan.")
            return
        }
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = device.deviceId,
                deviceName = device.deviceName.ifBlank { defaultDeviceName },
                role = newRole,
                existsInCloud = true,
                isOnline = isOnline.value
            )
            result.onSuccess {
                if (device.deviceId == currentDeviceId) {
                    deviceIdentityStore.setCachedRole(currentUserId, newRole)
                }
                val actionLabel = when (newRole) {
                    DeviceRole.STAFF_NOTA_30 -> "diatur ke Mode Karyawan (Nota 30 Saja)"
                    DeviceRole.STAFF_NOTA_30_300 -> "diatur ke Mode Karyawan (Nota 30 + Timbang 300)"
                    DeviceRole.ADMIN -> "dibuka menjadi Admin (Akses Penuh)"
                }
                _statusBanner.value = "${device.deviceName} $actionLabel."
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal mengubah peran perangkat.")
            }
        }
    }

    fun lockCurrentDeviceToStaff(
        targetRole: DeviceRole = DeviceRole.STAFF_NOTA_30,
        onError: (String) -> Unit = {}
    ) {
        if (!businessProfile.value.hasAdminPin) {
            onError("Buat PIN Admin terlebih dahulu sebelum mengunci perangkat ini.")
            return
        }
        val staffRole = if (targetRole.isStaff) targetRole else DeviceRole.STAFF_NOTA_30
        val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                role = staffRole,
                existsInCloud = existingDev != null,
                isOnline = isOnline.value
            )
            result.onSuccess {
                deviceIdentityStore.setCachedRole(currentUserId, staffRole)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal mengunci perangkat.")
            }
        }
    }

    fun renameDevice(
        device: DeviceAccess,
        newName: String,
        onComplete: () -> Unit = {}
    ) {
        val clean = newName.trim().take(80)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = device.deviceId,
                deviceName = clean,
                role = device.resolvedRole(),
                existsInCloud = true,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Nama perangkat diubah menjadi \"$clean\"."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal mengganti nama perangkat: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteDeviceRecord(device: DeviceAccess) {
        if (device.deviceId == currentDeviceId) {
            _statusBanner.value = "Tidak dapat menghapus perangkat yang sedang dipakai."
            return
        }
        viewModelScope.launch {
            val result = repository.deleteDeviceAccess(
                deviceId = device.deviceId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Perangkat \"${device.deviceName}\" dihapus dari daftar."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus perangkat: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun updateDeviceAllowEceran(device: DeviceAccess, allowEceran: Boolean) {
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = device.deviceId,
                deviceName = device.deviceName.ifBlank { defaultDeviceName },
                role = device.resolvedRole(),
                existsInCloud = true,
                isOnline = isOnline.value,
                allowEceran = allowEceran
            )
            result.onSuccess {
                _statusBanner.value = if (allowEceran) {
                    "Nota Eceran diaktifkan untuk ${device.deviceName}."
                } else {
                    "Nota Eceran disembunyikan untuk ${device.deviceName}."
                }
            }.onFailure { err ->
                _statusBanner.value = "Gagal memperbarui izin Eceran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== PERSONAL-EMAIL STAFF PAIRING & MANAGEMENT ====================

    fun pairWithAdminEmail(
        adminEmail: String,
        teamPin: String,
        deviceName: String,
        onSuccess: (StaffLink) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = coordinationRepository.pairAsStaffWithEmail(
                adminEmailRaw = adminEmail,
                teamPin = teamPin,
                deviceId = currentDeviceId,
                deviceName = deviceName.ifBlank { defaultDeviceName }
            )
            result.onSuccess { link ->
                _statusBanner.value = "Berhasil terhubung sebagai Karyawan di ${link.businessName.ifBlank { link.adminEmail }}."
                onSuccess(link)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menghubungkan perangkat ke Admin.")
            }
        }
    }

    fun unlinkFromAdminWorkspace(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val adminUid = staffLink.value?.adminUid
            val result = coordinationRepository.unlinkStaffAccount(adminUid)
            result.onSuccess {
                _statusBanner.value = "Perangkat dilepas dari tim Admin. Kembali ke akun pribadi."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal melepas tautan: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun updateStaffMemberAccess(
        member: StaffMember,
        deviceName: String = member.deviceName,
        status: StaffMemberStatus = member.resolvedStatus(),
        allowEceran: Boolean = member.allowEceran
    ) {
        viewModelScope.launch {
            val result = coordinationRepository.updateStaffMemberByAdmin(
                staffUid = member.staffUid.ifBlank { member.id },
                deviceName = deviceName,
                status = status,
                allowEceran = allowEceran,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Pengaturan karyawan \"$deviceName\" diperbarui."
            }.onFailure { err ->
                _statusBanner.value = "Gagal memperbarui karyawan: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteStaffMember(member: StaffMember) {
        viewModelScope.launch {
            val result = coordinationRepository.deleteStaffMember(
                staffUid = member.staffUid.ifBlank { member.id },
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Karyawan \"${member.deviceName}\" dihapus dari daftar tim."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus karyawan: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== UPLINE – DOWNLINE MONITORING ====================

    fun appointUpline(
        uplineEmail: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = coordinationRepository.appointUpline(
                downlineBusinessName = businessProfile.value.businessName,
                uplineEmailRaw = uplineEmail
            )
            result.onSuccess {
                syncUplineSummaryNow(showBanner = false)
                _statusBanner.value = "Upline ${it.uplineEmail} ditunjuk & diberi akses pantau stok & timbang harian."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menunjuk Upline.")
            }
        }
    }

    fun revokeUplineLink(link: UplineLink) {
        viewModelScope.launch {
            val result = coordinationRepository.revokeUplineLink(link.id)
            result.onSuccess {
                _statusBanner.value = "Akses Upline ${link.uplineEmail} dicabut."
            }.onFailure { err ->
                _statusBanner.value = "Gagal mencabut akses Upline: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun observeDownlineSummary(downlineUid: String): Flow<UplineSummary?> =
        coordinationRepository.observeDownlineSummary(downlineUid)

    fun syncUplineSummaryNow(showBanner: Boolean = false) {
        if (staffLink.value != null) return
        viewModelScope.launch {
            val purchases = (transactionsState.value as? UiState.Success)?.data?.map { it.transaction }.orEmpty()
            val sales = (salesState.value as? UiState.Success)?.data?.map { it.sale }.orEmpty()
            val records = (weighingRecordsState.value as? UiState.Success)?.data?.map { it.record }.orEmpty()
            val summary = withContext(Dispatchers.Default) {
                UplineSummaryCalculator.buildSummary(
                    userId = currentUserId,
                    businessName = businessProfile.value.businessName,
                    purchases = purchases,
                    sales = sales,
                    weighingRecords = records
                )
            }
            val result = coordinationRepository.publishUplineSummary(summary, isOnline = isOnline.value)
            if (showBanner) {
                result.onSuccess {
                    _statusBanner.value = "Ringkasan stok & timbang harian berhasil disinkronkan ke Upline."
                }.onFailure { err ->
                    _statusBanner.value = "Gagal sinkron ringkasan Upline: ${err.localizedMessage ?: "Coba lagi"}"
                }
            }
        }
    }

    private fun scheduleUplineSummarySync() {
        if (staffLink.value != null) return
        if (myUplineLinks.value.none { it.active }) return
        uplineSummarySyncJob?.cancel()
        uplineSummarySyncJob = viewModelScope.launch {
            delay(2_000L)
            syncUplineSummaryNow(showBanner = false)
        }
    }

    fun saveExpense(
        entry: ExpenseEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val knownCatKeys = catalogFlow.value
                .filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }
                .map { it.name.trim().lowercase(idLocale) }
                .toSet()
            val wasOnline = isOnline.value
            var createdId = ""
            val result = repository.saveExpense(
                entry = entry,
                knownCategories = knownCatKeys,
                isOnline = wasOnline,
                onCloudCommitted = {
                    if (createdId.isNotBlank()) {
                        viewModelScope.launch {
                            localMirrorRepository.markRecordSynced(
                                currentUserId,
                                LocalCollectionType.EXPENSES,
                                createdId
                            )
                        }
                    }
                }
            )
            result.onSuccess { saved ->
                createdId = saved.id
                localMirrorRepository.upsertExpenses(currentUserId, listOf(saved), pendingSync = !wasOnline)
                val catKey = saved.categoryName.trim().lowercase(idLocale)
                if (catKey.isNotEmpty() && catKey !in knownCatKeys) {
                    localMirrorRepository.upsertCatalog(
                        currentUserId,
                        listOf(
                            CatalogEntry(
                                id = NotaRepository.buildCatalogDocId(CatalogType.EXPENSE_CATEGORY, saved.categoryName),
                                userId = currentUserId,
                                entryType = CatalogType.EXPENSE_CATEGORY.name,
                                name = saved.categoryName
                            )
                        )
                    )
                }
                _statusBanner.value = if (wasOnline) {
                    "Pengeluaran \"${saved.categoryName}\" tersimpan & memotong ${saved.resolvedPaymentMethod().label}."
                } else {
                    "Pengeluaran \"${saved.categoryName}\" tersimpan offline & menunggu sinkron cloud."
                }
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menyimpan pengeluaran."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun updateExpense(
        entry: ExpenseEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val knownCatKeys = catalogFlow.value
                .filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }
                .map { it.name.trim().lowercase(idLocale) }
                .toSet()
            val wasOnline = isOnline.value
            val result = repository.updateExpense(
                entry = entry,
                knownCategories = knownCatKeys,
                isOnline = wasOnline,
                onCloudCommitted = {
                    viewModelScope.launch {
                        localMirrorRepository.markRecordSynced(
                            currentUserId,
                            LocalCollectionType.EXPENSES,
                            entry.id
                        )
                    }
                }
            )
            result.onSuccess { saved ->
                localMirrorRepository.upsertExpenses(currentUserId, listOf(saved), pendingSync = !wasOnline)
                val catKey = saved.categoryName.trim().lowercase(idLocale)
                if (catKey.isNotEmpty() && catKey !in knownCatKeys) {
                    localMirrorRepository.upsertCatalog(
                        currentUserId,
                        listOf(
                            CatalogEntry(
                                id = NotaRepository.buildCatalogDocId(CatalogType.EXPENSE_CATEGORY, saved.categoryName),
                                userId = currentUserId,
                                entryType = CatalogType.EXPENSE_CATEGORY.name,
                                name = saved.categoryName
                            )
                        )
                    )
                }
                _statusBanner.value = "Pengeluaran \"${saved.categoryName}\" berhasil diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memperbarui pengeluaran."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun deleteExpense(expenseId: String, categoryLabel: String = "") {
        viewModelScope.launch {
            val result = repository.deleteExpense(
                expenseId = expenseId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.EXPENSES, expenseId)
                val suffix = if (categoryLabel.isNotBlank()) " \"$categoryLabel\"" else ""
                _statusBanner.value = "Pengeluaran$suffix dihapus & saldo kas disesuaikan."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus pengeluaran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveCashJournal(
        entry: CashJournalEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val wasOnline = isOnline.value
            var createdId = ""
            val result = repository.saveCashJournal(
                entry = entry,
                isOnline = wasOnline,
                onCloudCommitted = {
                    if (createdId.isNotBlank()) {
                        viewModelScope.launch {
                            localMirrorRepository.markRecordSynced(
                                currentUserId,
                                LocalCollectionType.CASH_JOURNALS,
                                createdId
                            )
                        }
                    }
                }
            )
            result.onSuccess { saved ->
                createdId = saved.id
                localMirrorRepository.upsertCashJournals(currentUserId, listOf(saved), pendingSync = !wasOnline)
                _statusBanner.value = "Jurnal \"${saved.resolvedEntryType().shortLabel}\" disimpan & saldo kas diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menyimpan jurnal kas."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun updateCashJournal(
        entry: CashJournalEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val wasOnline = isOnline.value
            val result = repository.updateCashJournal(
                entry = entry,
                isOnline = wasOnline,
                onCloudCommitted = {
                    viewModelScope.launch {
                        localMirrorRepository.markRecordSynced(
                            currentUserId,
                            LocalCollectionType.CASH_JOURNALS,
                            entry.id
                        )
                    }
                }
            )
            result.onSuccess { saved ->
                localMirrorRepository.upsertCashJournals(currentUserId, listOf(saved), pendingSync = !wasOnline)
                _statusBanner.value = "Jurnal \"${saved.resolvedEntryType().shortLabel}\" berhasil diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memperbarui jurnal kas."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun deleteCashJournal(entryId: String, label: String = "") {
        viewModelScope.launch {
            val result = repository.deleteCashJournal(
                entryId = entryId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.CASH_JOURNALS, entryId)
                val suffix = if (label.isNotBlank()) " \"$label\"" else ""
                _statusBanner.value = "Jurnal$suffix dihapus & saldo kas disesuaikan."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus jurnal kas: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== MULTI-ACCOUNT FINANCIAL ACCOUNTS ====================

    fun saveFinancialAccount(
        account: com.example.data.model.FinancialAccount,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val existing = financialAccounts.value
            val result = repository.saveFinancialAccount(
                account = account,
                existingAccounts = existing,
                existingProfile = businessProfile.value,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                val updatedAccounts = buildList {
                    add(saved)
                    if (saved.defaultQuickPay && saved.resolvedType() != com.example.data.model.FinancialAccountType.STAFF_ECERAN) {
                        existing.filter {
                            it.resolvedType() == saved.resolvedType() && it.id != saved.id && it.defaultQuickPay
                        }.forEach { sibling ->
                            add(sibling.copy(defaultQuickPay = false))
                        }
                    }
                }
                localMirrorRepository.upsertFinancialAccounts(currentUserId, updatedAccounts)
                if (isOnline.value) {
                    repository.fetchFinancialAccountsDelta(
                        currentUserId,
                        syncCursorStore.getCursorMillis(currentUserId, SyncCollectionKeys.FINANCIAL_ACCOUNTS)
                    ).onSuccess { delta ->
                        if (delta.items.isNotEmpty()) {
                            localMirrorRepository.upsertFinancialAccounts(currentUserId, delta.items)
                        }
                        syncCursorStore.setCursorMillis(
                            currentUserId,
                            SyncCollectionKeys.FINANCIAL_ACCOUNTS,
                            delta.maxUpdatedAtMillis
                        )
                    }
                }
                val defaultTag = if (saved.defaultQuickPay) " (Default Cepat)" else ""
                _statusBanner.value = "Akun \"${saved.name}\"$defaultTag disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan akun kas/bank: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun setDefaultQuickPayAccount(account: com.example.data.model.FinancialAccount) {
        viewModelScope.launch {
            val existing = financialAccounts.value
            val result = repository.setDefaultQuickPayAccount(
                account = account,
                existingAccounts = existing,
                existingProfile = businessProfile.value,
                isOnline = isOnline.value
            )
            result.onSuccess {
                val updatedAccounts = buildList {
                    add(account.copy(defaultQuickPay = true, archived = false))
                    existing.filter {
                        it.resolvedType() == account.resolvedType() && it.id != account.id && it.defaultQuickPay
                    }.forEach { sibling ->
                        add(sibling.copy(defaultQuickPay = false))
                    }
                }
                localMirrorRepository.upsertFinancialAccounts(currentUserId, updatedAccounts)
                if (isOnline.value) {
                    repository.fetchFinancialAccountsDelta(
                        currentUserId,
                        syncCursorStore.getCursorMillis(currentUserId, SyncCollectionKeys.FINANCIAL_ACCOUNTS)
                    ).onSuccess { delta ->
                        if (delta.items.isNotEmpty()) {
                            localMirrorRepository.upsertFinancialAccounts(currentUserId, delta.items)
                        }
                        syncCursorStore.setCursorMillis(
                            currentUserId,
                            SyncCollectionKeys.FINANCIAL_ACCOUNTS,
                            delta.maxUpdatedAtMillis
                        )
                    }
                }
                _statusBanner.value = "\"${account.name}\" dijadikan Default Pembayaran Cepat."
            }.onFailure { err ->
                _statusBanner.value = "Gagal mengatur default akun: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteFinancialAccount(account: com.example.data.model.FinancialAccount) {
        viewModelScope.launch {
            val result = repository.deleteFinancialAccount(
                accountId = account.id,
                isOnline = isOnline.value
            )
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.FINANCIAL_ACCOUNTS, account.id)
                _statusBanner.value = "Akun \"${account.name}\" dihapus."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus akun: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun toggleStaffEceranWallet(
        staffId: String,
        staffName: String,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.toggleStaffEceranAccount(
                staffId = staffId,
                staffName = staffName,
                enabled = enabled,
                existingAccounts = financialAccounts.value,
                isOnline = isOnline.value
            )
            result.onSuccess { updatedWallet ->
                if (updatedWallet != null) {
                    localMirrorRepository.upsertFinancialAccounts(currentUserId, listOf(updatedWallet))
                }
                _statusBanner.value = if (enabled) {
                    "Kas Eceran untuk $staffName diaktifkan. Anda dapat mengisi saldonya via Pindah Saldo."
                } else {
                    "Kas Eceran untuk $staffName dinonaktifkan."
                }
            }.onFailure { err ->
                _statusBanner.value = "Gagal mengatur Kas Eceran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== LOCAL BACKUP, RESTORE & GOOGLE DRIVE/SHEETS ====================

    suspend fun buildCurrentBackupArchive(): FullBackupArchive = withContext(Dispatchers.Default) {
        val localFallback = localMirrorRepository.buildArchiveFromLocal(currentUserId)
        val liveProfile = businessProfile.value
        val liveTx = (transactionsState.value as? UiState.Success)?.data?.map { it.transaction.toDto() }
        val liveSales = (salesState.value as? UiState.Success)?.data?.map { it.sale.toDto() }
        val liveExpenses = (expensesState.value as? UiState.Success)?.data?.map { it.expense.toDto() }
        val liveCashJournals = (cashJournalsState.value as? UiState.Success)?.data?.map { it.entry.toDto() }
        val liveDrafts = (weighingDraftsState.value as? UiState.Success)?.data?.map { it.draft.toDto() }
        val liveCommodities = firestoreCommoditiesFlow.value.map { it.toDto() }
        val liveCatalog = catalogFlow.value.map { it.toDto() }
        val liveContacts = contacts.value.map { it.toDto() }
        val liveDebts = debtEntries.value.map { it.toDto() }
        val liveFinancialAccounts = financialAccounts.value.map { it.toDto() }
        val liveNonOp = nonOperationalEntries.value.map { it.toDto() }
        val liveWeighingRecords = (weighingRecordsState.value as? UiState.Success)?.data?.map { it.record.toDto() }

        FullBackupArchive(
            schemaVersion = FullBackupArchive.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            businessName = liveProfile.businessName.ifBlank { localFallback.businessName },
            profile = liveProfile.toDto(),
            commodities = liveCommodities.ifEmpty { localFallback.commodities },
            catalog = liveCatalog.ifEmpty { localFallback.catalog },
            contacts = liveContacts.ifEmpty { localFallback.contacts },
            transactions = liveTx ?: localFallback.transactions,
            sales = liveSales ?: localFallback.sales,
            debtEntries = liveDebts.ifEmpty { localFallback.debtEntries },
            weighingDrafts = liveDrafts ?: localFallback.weighingDrafts,
            expenses = liveExpenses ?: localFallback.expenses,
            cashJournals = liveCashJournals ?: localFallback.cashJournals,
            storeProducts = _storeProductsMirror.value.map { it.toDto() }.ifEmpty { localFallback.storeProducts },
            storePurchases = _storePurchasesMirror.value.map { it.toDto() }.ifEmpty { localFallback.storePurchases },
            storeSales = _storeSalesMirror.value.map { it.toDto() }.ifEmpty { localFallback.storeSales },
            storeDeliveryNotes = _storeDeliveryNotesMirror.value.map { it.toDto() }.ifEmpty { localFallback.storeDeliveryNotes },
            storeStockAdjustments = _storeAdjustmentsMirror.value.map { it.toDto() }.ifEmpty { localFallback.storeStockAdjustments },
            financialAccounts = liveFinancialAccounts.ifEmpty { localFallback.financialAccounts },
            nonOperationalEntries = liveNonOp.ifEmpty { localFallback.nonOperationalEntries },
            weighingRecords = liveWeighingRecords ?: localFallback.weighingRecords
        )
    }

    fun restoreFromBackupArchive(
        archive: FullBackupArchive,
        onComplete: (Result<RestoreResultSummary>) -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                localMirrorRepository.upsertArchiveLocally(currentUserId, archive)
            }
            val existingIds = RestoreExistingIds(
                profileExists = businessProfile.value.createdAt != null,
                commodityIds = firestoreCommoditiesFlow.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                catalogIds = catalogFlow.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                contactIds = contacts.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                transactionIds = (transactionsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.transaction.id.ifBlank { null } }?.toSet().orEmpty(),
                saleIds = (salesState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.sale.id.ifBlank { null } }?.toSet().orEmpty(),
                debtEntryIds = debtEntries.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                draftIds = (weighingDraftsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.draft.id.ifBlank { null } }?.toSet().orEmpty(),
                expenseIds = (expensesState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.expense.id.ifBlank { null } }?.toSet().orEmpty(),
                cashJournalIds = (cashJournalsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.entry.id.ifBlank { null } }?.toSet().orEmpty(),
                storeProductIds = _storeProductsMirror.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                storePurchaseIds = _storePurchasesMirror.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                storeSaleIds = _storeSalesMirror.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                storeDeliveryNoteIds = _storeDeliveryNotesMirror.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                storeAdjustmentIds = _storeAdjustmentsMirror.value.mapNotNull { it.id.ifBlank { null } }.toSet()
            )
            val result = backupRestorer.mergeRestoreArchive(
                archive = archive,
                existingProfile = businessProfile.value,
                existingIds = existingIds,
                isOnline = isOnline.value
            )
            result.onSuccess { summary ->
                syncAllDeltaNow(force = true)
                _statusBanner.value = "Berhasil memulihkan ${summary.restoredCount} catatan ke HP & Firebase."
            }.onFailure { err ->
                _statusBanner.value = "Restore lokal berhasil, tetapi sync cloud gagal: ${err.localizedMessage ?: "Coba lagi"}"
            }
            onComplete(result)
        }
    }

    fun setDriveAutoSync(enabled: Boolean) {
        val updated = _driveSyncConfig.value.copy(autoSyncEnabled = enabled)
        _driveSyncConfig.value = updated
        driveSyncPrefsStore.save(currentUserId, updated)
        if (enabled) {
            scheduleDriveAutoSyncIfEnabled()
        }
    }

    fun disconnectGoogleDrive() {
        driveAutoSyncJob?.cancel()
        driveSyncPrefsStore.clearConnection(currentUserId)
        _driveSyncConfig.value = driveSyncPrefsStore.load(currentUserId)
        _driveSyncError.value = null
        _statusBanner.value = "Koneksi otomatis Google Drive & Sheets diputus."
    }

    fun syncToGoogleDriveNow(
        accessToken: String,
        showBanner: Boolean = true,
        onComplete: (Result<DriveSyncOutcome>) -> Unit = {}
    ) {
        if (_isDriveSyncing.value) return
        viewModelScope.launch {
            _isDriveSyncing.value = true
            _driveSyncError.value = null
            try {
                val archive = buildCurrentBackupArchive()
                val current = _driveSyncConfig.value
                val result = driveSyncService.syncAllToGoogleDriveAndSheets(
                    accessToken = accessToken,
                    archive = archive,
                    financialSummary = financialSummary.value,
                    partySummaries = partySummaries.value,
                    existingFolderId = current.folderId,
                    existingSpreadsheetId = current.spreadsheetId,
                    existingBackupFileId = current.backupFileId
                )
                result.onSuccess { outcome ->
                    var photosFolderId = current.photosFolderId
                    var uploadedPhotoCount = 0
                    val uid = currentUserId
                    if (uid.isNotBlank()) {
                        val storeRepo = com.example.data.StoreRepository(appContext)
                        // Upload any pending local D/O sale photos to Google Drive subfolder
                        _storeSalesMirror.value
                            .filter { it.documentationPhotoFileName.isNotBlank() && it.documentationPhotoDriveFileId.isBlank() }
                            .forEach { sale ->
                                val bytes = withContext(Dispatchers.IO) {
                                    DoPhotoStorageManager.readPhotoBytes(appContext, sale.documentationPhotoFileName)
                                }
                                if (bytes != null) {
                                    driveSyncService.uploadJpegPhotoToDrive(
                                        accessToken = accessToken,
                                        fileName = sale.documentationPhotoFileName,
                                        jpegBytes = bytes,
                                        existingFolderId = outcome.folderId,
                                        existingPhotosFolderId = photosFolderId
                                    ).onSuccess { photoOut ->
                                        photosFolderId = photoOut.photosFolderId
                                        uploadedPhotoCount++
                                        storeRepo.updateSaleDocumentationPhoto(
                                            ownerUid = uid,
                                            saleId = sale.id,
                                            fileName = sale.documentationPhotoFileName,
                                            driveFileId = photoOut.driveFileId,
                                            isOnline = isOnline.value
                                        )
                                    }
                                }
                            }
                        // Upload any pending local Delivery Note (Nota Antaran D/O) photos to Google Drive subfolder
                        _storeDeliveryNotesMirror.value
                            .filter { it.documentationPhotoFileName.isNotBlank() && it.documentationPhotoDriveFileId.isBlank() }
                            .forEach { dn ->
                                val bytes = withContext(Dispatchers.IO) {
                                    DoPhotoStorageManager.readPhotoBytes(appContext, dn.documentationPhotoFileName)
                                }
                                if (bytes != null) {
                                    driveSyncService.uploadJpegPhotoToDrive(
                                        accessToken = accessToken,
                                        fileName = dn.documentationPhotoFileName,
                                        jpegBytes = bytes,
                                        existingFolderId = outcome.folderId,
                                        existingPhotosFolderId = photosFolderId
                                    ).onSuccess { photoOut ->
                                        photosFolderId = photoOut.photosFolderId
                                        uploadedPhotoCount++
                                        storeRepo.updateDeliveryNoteDocumentationPhoto(
                                            ownerUid = uid,
                                            deliveryNoteId = dn.id,
                                            fileName = dn.documentationPhotoFileName,
                                            driveFileId = photoOut.driveFileId,
                                            isOnline = isOnline.value
                                        )
                                    }
                                }
                            }
                    }

                    val photoSuffix = if (uploadedPhotoCount > 0) " • $uploadedPhotoCount foto D/O terbackup ke Drive" else ""
                    val updated = current.copy(
                        isConnected = true,
                        folderId = outcome.folderId,
                        photosFolderId = photosFolderId,
                        spreadsheetId = outcome.spreadsheetId,
                        spreadsheetUrl = outcome.spreadsheetUrl,
                        backupFileId = outcome.backupFileId,
                        lastSyncMillis = outcome.syncedAtMillis,
                        lastSyncSummary = outcome.summaryMessage + photoSuffix
                    )
                    _driveSyncConfig.value = updated
                    driveSyncPrefsStore.save(currentUserId, updated)
                    if (showBanner) {
                        _statusBanner.value = "Google Drive & Sheets diperbarui: ${outcome.summaryMessage}$photoSuffix"
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Gagal sinkron ke Google Drive/Sheets."
                    _driveSyncError.value = msg
                    if (showBanner) {
                        _statusBanner.value = msg
                    }
                }
                onComplete(result)
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun downloadBackupFromDriveForPreview(
        accessToken: String,
        onLoaded: (FullBackupArchive) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isDriveSyncing.value) return
        viewModelScope.launch {
            _isDriveSyncing.value = true
            _driveSyncError.value = null
            try {
                val current = _driveSyncConfig.value
                val result = driveSyncService.downloadBackupFromDrive(
                    accessToken = accessToken,
                    existingFolderId = current.folderId,
                    existingBackupFileId = current.backupFileId
                )
                result.onSuccess { archive ->
                    onLoaded(archive)
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Gagal mengunduh backup dari Google Drive."
                    _driveSyncError.value = msg
                    onError(msg)
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    /**
     * Silently uploads a single compressed D/O documentation JPEG photo to the user's Google Drive
     * subfolder ("Nota Timbang & Buku Besar/Foto Dokumentasi D-O") so ZERO photo bytes ever touch Firestore.
     */
    fun uploadDoPhotoToDriveSilent(
        fileName: String,
        onUploaded: (driveFileId: String) -> Unit = {}
    ) {
        if (fileName.isBlank() || !isOnline.value) return
        viewModelScope.launch {
            val bytes = kotlinx.coroutines.withContext(Dispatchers.IO) {
                DoPhotoStorageManager.readPhotoBytes(appContext, fileName)
            } ?: return@launch
            val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(appContext)
            if (token.isNullOrBlank()) return@launch
            val currentCfg = _driveSyncConfig.value
            val result = driveSyncService.uploadJpegPhotoToDrive(
                accessToken = token,
                fileName = fileName,
                jpegBytes = bytes,
                existingFolderId = currentCfg.folderId,
                existingPhotosFolderId = currentCfg.photosFolderId
            )
            result.onSuccess { outcome ->
                val updated = currentCfg.copy(
                    isConnected = true,
                    folderId = outcome.appFolderId,
                    photosFolderId = outcome.photosFolderId
                )
                _driveSyncConfig.value = updated
                driveSyncPrefsStore.save(currentUserId, updated)
                onUploaded(outcome.driveFileId)
            }
        }
    }

    /**
     * Downloads a D/O documentation photo from the user's Google Drive when missing locally,
     * caching it into filesDir/do_photos/ for fast subsequent offline viewing.
     */
    suspend fun downloadDoPhotoFromDrive(
        fileName: String,
        driveFileId: String
    ): Result<Boolean> {
        if (driveFileId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID file Google Drive kosong."))
        }
        val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(appContext)
            ?: return Result.failure(
                IllegalStateException("Hubungkan Google Drive di menu Backup & Restore untuk mengunduh foto dokumentasi.")
            )
        val dl = driveSyncService.downloadPhotoBytesFromDrive(
            accessToken = token,
            driveFileId = driveFileId
        )
        return dl.mapCatching { bytes ->
            val targetName = fileName.ifBlank { "do_${driveFileId.take(12)}.jpg" }
            val saved = kotlinx.coroutines.withContext(Dispatchers.IO) {
                DoPhotoStorageManager.saveCompressedBytes(appContext, targetName, bytes)
            }
            saved.exists() && saved.length() > 0L
        }
    }

    private fun scheduleDriveAutoSyncIfEnabled() {
        val cfg = _driveSyncConfig.value
        if (!cfg.isConnected || !cfg.autoSyncEnabled) return
        if (!isOnline.value) return
        if (deviceAccessState.value.effectiveRole.isStaff) return

        driveAutoSyncJob?.cancel()
        driveAutoSyncJob = viewModelScope.launch {
            delay(DRIVE_AUTO_SYNC_DEBOUNCE_MILLIS)
            val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(appContext)
            if (!token.isNullOrBlank()) {
                syncToGoogleDriveNow(accessToken = token, showBanner = false)
            }
        }
    }

    fun saveNonOperationalEntry(
        entry: com.example.data.model.NonOperationalEntry,
        onComplete: (Result<com.example.data.model.NonOperationalEntry>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveNonOperationalEntry(entry, isOnline = isOnline.value)
            result.onSuccess { saved ->
                localMirrorRepository.upsertNonOperationalEntries(currentUserId, listOf(saved))
                _statusBanner.value = "${saved.resolvedType().shortLabel} '${saved.title}' tersimpan."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menyimpan catatan Non-Operasional."
            }
            onComplete(result)
        }
    }

    fun deleteNonOperationalEntry(
        entryId: String,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.deleteNonOperationalEntry(entryId, isOnline = isOnline.value)
            result.onSuccess {
                localMirrorRepository.deleteRecord(currentUserId, LocalCollectionType.NON_OPERATIONAL, entryId)
                _statusBanner.value = "Catatan Non-Operasional dihapus."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menghapus catatan."
            }
            onComplete(result)
        }
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val REALTIME_STOP_TIMEOUT_MILLIS = 60_000L
        const val DELTA_SYNC_THROTTLE_MILLIS = 30_000L
        const val MAX_PIN_ATTEMPTS = 5
        const val PIN_COOLDOWN_MILLIS = 30_000L
        const val DRIVE_AUTO_SYNC_DEBOUNCE_MILLIS = 25_000L
        const val COMMUNITY_GALLERY_CACHE_TTL_MILLIS = 10L * 60L * 1000L
    }
}
