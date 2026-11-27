package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    val userId: String = "",
    val driverName: String = "Hill Racer",
    val coins: Long = 1000L,
    val gems: Long = 20L,
    val trophies: Long = 0L,
    val cupsWon: Long = 0L,
    val totalDistanceMeters: Long = 0L,
    val selectedVehicleId: String = GameCatalog.VEHICLE_HILL_CLIMBER,
    val driverColorIndex: Long = 0L,
    val driverHelmetIndex: Long = 0L,
    val equippedPart: String = GameCatalog.PART_NONE,
    val unlockedParts: List<String> = listOf(GameCatalog.PART_NONE),
    val chestWinsCounter: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VehicleProgress(
    val vehicleId: String = GameCatalog.VEHICLE_HILL_CLIMBER,
    val unlocked: Boolean = false,
    val engineLevel: Long = 1L,
    val gripLevel: Long = 1L,
    val suspensionLevel: Long = 1L,
    val drivetrainLevel: Long = 1L,
    val paintIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val garagePower: Int
        get() = ((engineLevel + gripLevel + suspensionLevel + drivetrainLevel) * 5L).toInt()
}

@Keep
@IgnoreExtraProperties
data class StageRecord(
    val stageId: String = GameCatalog.STAGE_COUNTRYSIDE,
    val bestDistanceMeters: Long = 0L,
    val bestCupRank: Long = 0L,
    val coinsEarnedBest: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RaceHistoryEntry(
    @DocumentId val docId: String = "",
    val mode: String = "adventure",
    val stageId: String = GameCatalog.STAGE_COUNTRYSIDE,
    val vehicleId: String = GameCatalog.VEHICLE_HILL_CLIMBER,
    val distanceMeters: Long = 0L,
    val coinsCollected: Long = 0L,
    val flipsCount: Long = 0L,
    val cupPosition: Long = 0L,
    val trophiesDelta: Long = 0L,
    val finishReason: String = "finished",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class PlayerGameData(
    val profile: PlayerProfile,
    val vehicles: Map<String, VehicleProgress>,
    val stageRecords: Map<String, StageRecord>,
    val raceHistory: List<RaceHistoryEntry>
) {
    fun progressForVehicle(vehicleId: String): VehicleProgress {
        return vehicles[vehicleId] ?: VehicleProgress(
            vehicleId = vehicleId,
            unlocked = vehicleId == GameCatalog.VEHICLE_HILL_CLIMBER,
            paintIndex = GameCatalog.vehicleById(vehicleId).defaultPaintIndex.toLong()
        )
    }

    fun recordForStage(stageId: String): StageRecord {
        return stageRecords[stageId] ?: StageRecord(stageId = stageId)
    }
}

enum class UpgradeStat {
    ENGINE,
    GRIP,
    SUSPENSION,
    DRIVETRAIN
}
