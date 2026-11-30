package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChestReward
import com.example.data.EconomyConfig
import com.example.data.GameCatalog
import com.example.data.GameRepository
import com.example.data.PlayerGameData
import com.example.data.PlayerProfile
import com.example.data.TuningPartSpec
import com.example.data.UpgradeStat
import com.example.data.VehicleSpec
import com.example.game.RaceMode
import com.example.game.RaceResultSummary
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GameUiState {
    data object Loading : GameUiState
    data class Ready(val data: PlayerGameData) : GameUiState
    data class Error(val message: String) : GameUiState
}

enum class HubTab(val label: String) {
    CUPS("Cups"),
    ADVENTURE("Adventure"),
    GARAGE("Garage"),
    RECORDS("Records")
}

data class ActiveRaceSession(
    val mode: RaceMode,
    val stageId: String,
    val vehicleId: String,
    val sessionKey: Long = System.currentTimeMillis()
)

class GameViewModel(
    private val repository: GameRepository,
    private val currentUserId: String,
    private val initialDisplayName: String?
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(HubTab.CUPS)
    val selectedTab: StateFlow<HubTab> = _selectedTab.asStateFlow()

    private val _selectedStageId = MutableStateFlow(GameCatalog.STAGE_WINTER)
    val selectedStageId: StateFlow<String> = _selectedStageId.asStateFlow()

    private val _activeRace = MutableStateFlow<ActiveRaceSession?>(null)
    val activeRace: StateFlow<ActiveRaceSession?> = _activeRace.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _chestReward = MutableStateFlow<ChestReward?>(null)
    val chestReward: StateFlow<ChestReward?> = _chestReward.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val gameState: StateFlow<GameUiState> = combine(
        repository.observePlayerProfile(currentUserId),
        repository.observeVehicles(currentUserId),
        repository.observeStageRecords(currentUserId),
        repository.observeRaceHistory(currentUserId)
    ) { profile, vehicles, stageRecords, history ->
        if (profile == null) {
            GameUiState.Loading
        } else {
            GameUiState.Ready(
                PlayerGameData(
                    profile = profile,
                    vehicles = vehicles.associateBy { it.vehicleId },
                    stageRecords = stageRecords.associateBy { it.stageId },
                    raceHistory = history
                )
            )
        }
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing player game data", rootError)
            emit(GameUiState.Error(rootError.message ?: "Failed to sync player profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = GameUiState.Loading
        )

    init {
        initializeProfile()
    }

    fun initializeProfile() {
        viewModelScope.launch {
            val result = repository.ensurePlayerInitialized(currentUserId, initialDisplayName)
            result.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to initialize profile"
            }
        }
    }

    fun selectTab(tab: HubTab) {
        _selectedTab.value = tab
    }

    fun selectStage(stageId: String) {
        _selectedStageId.value = stageId
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun dismissChestReward() {
        _chestReward.value = null
    }

    fun startRace(mode: RaceMode, stageId: String) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val selectedVeh = ready.data.profile.selectedVehicleId
        val vehProg = ready.data.progressForVehicle(selectedVeh)
        val playableVehicleId = if (vehProg.unlocked) selectedVeh else GameCatalog.VEHICLE_HILL_CLIMBER
        _activeRace.value = ActiveRaceSession(
            mode = mode,
            stageId = stageId,
            vehicleId = playableVehicleId
        )
    }

    fun restartActiveRace() {
        val current = _activeRace.value ?: return
        _activeRace.value = current.copy(sessionKey = System.currentTimeMillis())
    }

    fun exitRace() {
        _activeRace.value = null
    }

    fun onRaceFinished(summary: RaceResultSummary) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val profile = ready.data.profile
        val stageRecord = ready.data.stageRecords[summary.stageId]
        viewModelScope.launch {
            repository.recordRaceCompletion(
                userId = currentUserId,
                profile = profile,
                existingStageRecord = stageRecord,
                mode = summary.mode.firestoreValue,
                stageId = summary.stageId,
                vehicleId = summary.vehicleId,
                distanceMeters = summary.distanceMeters,
                coinsCollected = summary.totalCoinsEarned,
                flipsCount = summary.flipsCount,
                cupPosition = summary.cupPosition.toLong(),
                trophiesDelta = summary.trophiesDelta,
                finishReason = summary.finishReason.firestoreValue
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to save race progress"
            }
        }
    }

    fun selectVehicle(vehicleId: String) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        if (!ready.data.progressForVehicle(vehicleId).unlocked) return
        viewModelScope.launch {
            repository.selectVehicle(currentUserId, vehicleId)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not switch vehicle" }
        }
    }

    fun unlockVehicle(spec: VehicleSpec) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val profile = ready.data.profile
        if (profile.coins < spec.unlockCost) {
            _bannerMessage.value = "Need ${spec.unlockCost - profile.coins} more coins to unlock ${spec.name}!"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.unlockVehicle(currentUserId, profile, spec)
                .onSuccess { _bannerMessage.value = "${spec.name} unlocked!" }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Failed to unlock vehicle" }
            _isBusy.value = false
        }
    }

    fun upgradeStat(vehicleId: String, stat: UpgradeStat) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val profile = ready.data.profile
        val veh = ready.data.progressForVehicle(vehicleId)
        val currentLevel = when (stat) {
            UpgradeStat.ENGINE -> veh.engineLevel
            UpgradeStat.GRIP -> veh.gripLevel
            UpgradeStat.SUSPENSION -> veh.suspensionLevel
            UpgradeStat.DRIVETRAIN -> veh.drivetrainLevel
        }
        if (currentLevel >= EconomyConfig.MAX_UPGRADE_LEVEL) {
            _bannerMessage.value = "Already at MAX Level ${EconomyConfig.MAX_UPGRADE_LEVEL}!"
            return
        }
        val cost = GameCatalog.upgradeCost(currentLevel)
        if (profile.coins < cost) {
            _bannerMessage.value = "Need ${cost - profile.coins} more coins!"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.upgradeVehicleStat(currentUserId, profile, veh, stat)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Upgrade failed" }
            _isBusy.value = false
        }
    }

    fun setVehiclePaint(vehicleId: String, paintIndex: Int) {
        viewModelScope.launch {
            repository.updateVehiclePaint(currentUserId, vehicleId, paintIndex)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Paint update failed" }
        }
    }

    fun setDriverStyle(colorIndex: Int, helmetIndex: Int) {
        viewModelScope.launch {
            repository.updateDriverStyle(currentUserId, colorIndex, helmetIndex)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Driver update failed" }
        }
    }

    fun unlockOrEquipPart(part: TuningPartSpec) {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val profile: PlayerProfile = ready.data.profile
        val unlocked = part.id == GameCatalog.PART_NONE || profile.unlockedParts.contains(part.id)
        if (!unlocked && profile.coins < part.cost) {
            _bannerMessage.value = "Need ${part.cost - profile.coins} more coins for ${part.name}!"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.unlockOrEquipPart(currentUserId, profile, part)
                .onSuccess {
                    _bannerMessage.value = if (unlocked) "${part.name} equipped!" else "${part.name} unlocked & equipped!"
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not equip part" }
            _isBusy.value = false
        }
    }

    fun openChest() {
        val ready = gameState.value as? GameUiState.Ready ?: return
        val profile = ready.data.profile
        if (profile.chestWinsCounter < EconomyConfig.CHEST_STARS_REQUIRED) {
            _bannerMessage.value = "Win Cups or drive 250m+ in Adventure to fill your Chest!"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.openRewardChest(currentUserId, profile)
                .onSuccess { reward -> _chestReward.value = reward }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Could not open chest" }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "GameViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
