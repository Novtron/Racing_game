package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class ChestReward(
    val coins: Long,
    val gems: Long,
    val unlockedPartName: String?
)

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePlayerProfile(userId: String): Flow<PlayerProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlayerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeVehicles(userId: String): Flow<List<VehicleProgress>> = flow {
        val path = "users/$userId/vehicles"
        emitAll(
            db.collection("users").document(userId).collection("vehicles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VehicleProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeStageRecords(userId: String): Flow<List<StageRecord>> = flow {
        val path = "users/$userId/stageRecords"
        emitAll(
            db.collection("users").document(userId).collection("stageRecords")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StageRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeRaceHistory(userId: String): Flow<List<RaceHistoryEntry>> = flow {
        val path = "users/$userId/raceHistory"
        emitAll(
            db.collection("users").document(userId).collection("raceHistory")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RaceHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun ensurePlayerInitialized(userId: String, displayName: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }

            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            if (!snap.exists()) {
                val cleanName = (displayName?.trim()?.take(30).orEmpty())
                    .ifBlank { "Hill Racer" }
                val profilePayload = mapOf(
                    "userId" to uid,
                    "driverName" to cleanName,
                    "coins" to EconomyConfig.STARTING_COINS,
                    "gems" to EconomyConfig.STARTING_GEMS,
                    "trophies" to 0L,
                    "cupsWon" to 0L,
                    "totalDistanceMeters" to 0L,
                    "selectedVehicleId" to GameCatalog.VEHICLE_HILL_CLIMBER,
                    "driverColorIndex" to 0L,
                    "driverHelmetIndex" to 0L,
                    "equippedPart" to GameCatalog.PART_NONE,
                    "unlockedParts" to listOf(GameCatalog.PART_NONE),
                    "chestWinsCounter" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(profilePayload).await()
            }

            // Ensure starter Hill Climber jeep exists in vehicles subcollection
            val starterRef = userRef.collection("vehicles").document(GameCatalog.VEHICLE_HILL_CLIMBER)
            val starterSnap = starterRef.get().await()
            if (!starterSnap.exists()) {
                val starterPayload = mapOf(
                    "vehicleId" to GameCatalog.VEHICLE_HILL_CLIMBER,
                    "unlocked" to true,
                    "engineLevel" to 1L,
                    "gripLevel" to 1L,
                    "suspensionLevel" to 1L,
                    "drivetrainLevel" to 1L,
                    "paintIndex" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                starterRef.set(starterPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun selectVehicle(userId: String, vehicleId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(GameCatalog.vehicles.any { it.id == vehicleId })
            db.collection("users").document(uid).update(
                mapOf(
                    "selectedVehicleId" to vehicleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unlockVehicle(
        userId: String,
        profile: PlayerProfile,
        spec: VehicleSpec
    ): Result<Unit> {
        val path = "users/$userId/vehicles/${spec.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(profile.coins >= spec.unlockCost) { "Not enough coins" }

            val userRef = db.collection("users").document(uid)
            val vehicleRef = userRef.collection("vehicles").document(spec.id)
            val existing = vehicleRef.get().await()
            val newCoins = (profile.coins - spec.unlockCost).coerceAtLeast(0L)

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to newCoins,
                    "selectedVehicleId" to spec.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existing.exists()) {
                batch.update(
                    vehicleRef,
                    mapOf(
                        "unlocked" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    vehicleRef,
                    mapOf(
                        "vehicleId" to spec.id,
                        "unlocked" to true,
                        "engineLevel" to 1L,
                        "gripLevel" to 1L,
                        "suspensionLevel" to 1L,
                        "drivetrainLevel" to 1L,
                        "paintIndex" to spec.defaultPaintIndex.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upgradeVehicleStat(
        userId: String,
        profile: PlayerProfile,
        vehicle: VehicleProgress,
        stat: UpgradeStat
    ): Result<Unit> {
        val path = "users/$userId/vehicles/${vehicle.vehicleId}"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val currentLevel = when (stat) {
                UpgradeStat.ENGINE -> vehicle.engineLevel
                UpgradeStat.GRIP -> vehicle.gripLevel
                UpgradeStat.SUSPENSION -> vehicle.suspensionLevel
                UpgradeStat.DRIVETRAIN -> vehicle.drivetrainLevel
            }
            require(currentLevel < EconomyConfig.MAX_UPGRADE_LEVEL) { "Max level reached" }
            val cost = GameCatalog.upgradeCost(currentLevel)
            require(profile.coins >= cost) { "Not enough coins" }

            val fieldName = when (stat) {
                UpgradeStat.ENGINE -> "engineLevel"
                UpgradeStat.GRIP -> "gripLevel"
                UpgradeStat.SUSPENSION -> "suspensionLevel"
                UpgradeStat.DRIVETRAIN -> "drivetrainLevel"
            }

            val userRef = db.collection("users").document(uid)
            val vehicleRef = userRef.collection("vehicles").document(vehicle.vehicleId)
            val existing = vehicleRef.get().await()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to (profile.coins - cost).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existing.exists()) {
                batch.update(
                    vehicleRef,
                    mapOf(
                        fieldName to (currentLevel + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    vehicleRef,
                    mapOf(
                        "vehicleId" to vehicle.vehicleId,
                        "unlocked" to true,
                        "engineLevel" to if (stat == UpgradeStat.ENGINE) 2L else 1L,
                        "gripLevel" to if (stat == UpgradeStat.GRIP) 2L else 1L,
                        "suspensionLevel" to if (stat == UpgradeStat.SUSPENSION) 2L else 1L,
                        "drivetrainLevel" to if (stat == UpgradeStat.DRIVETRAIN) 2L else 1L,
                        "paintIndex" to vehicle.paintIndex.coerceIn(0L, 7L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVehiclePaint(
        userId: String,
        vehicleId: String,
        paintIndex: Int
    ): Result<Unit> {
        val path = "users/$userId/vehicles/$vehicleId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val clamped = paintIndex.toLong().coerceIn(0L, 7L)
            val vehicleRef = db.collection("users").document(uid)
                .collection("vehicles").document(vehicleId)
            val snap = vehicleRef.get().await()
            if (snap.exists()) {
                vehicleRef.update(
                    mapOf(
                        "paintIndex" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                vehicleRef.set(
                    mapOf(
                        "vehicleId" to vehicleId,
                        "unlocked" to (vehicleId == GameCatalog.VEHICLE_HILL_CLIMBER),
                        "engineLevel" to 1L,
                        "gripLevel" to 1L,
                        "suspensionLevel" to 1L,
                        "drivetrainLevel" to 1L,
                        "paintIndex" to clamped,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDriverStyle(
        userId: String,
        colorIndex: Int,
        helmetIndex: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "driverColorIndex" to colorIndex.toLong().coerceIn(0L, 7L),
                    "driverHelmetIndex" to helmetIndex.toLong().coerceIn(0L, 5L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipPart(
        userId: String,
        profile: PlayerProfile,
        part: TuningPartSpec
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val alreadyUnlocked = part.id == GameCatalog.PART_NONE || profile.unlockedParts.contains(part.id)
            if (alreadyUnlocked) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "equippedPart" to part.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(profile.coins >= part.cost) { "Not enough coins" }
                val updatedParts = (profile.unlockedParts + part.id).distinct().take(10)
                db.collection("users").document(uid).update(
                    mapOf(
                        "coins" to (profile.coins - part.cost).coerceAtLeast(0L),
                        "equippedPart" to part.id,
                        "unlockedParts" to updatedParts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun openRewardChest(userId: String, profile: PlayerProfile): Result<ChestReward> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(profile.chestWinsCounter >= EconomyConfig.CHEST_STARS_REQUIRED) {
                "Need ${EconomyConfig.CHEST_STARS_REQUIRED} chest stars to open"
            }

            val coinBonus = (EconomyConfig.CHEST_COIN_MIN..EconomyConfig.CHEST_COIN_MAX).random()
            val gemBonus = (EconomyConfig.CHEST_GEM_MIN..EconomyConfig.CHEST_GEM_MAX).random()
            val newlyUnlocked = if (kotlin.random.Random.nextFloat() < EconomyConfig.CHEST_PART_UNLOCK_CHANCE) {
                GameCatalog.tuningParts
                    .filter { it.id != GameCatalog.PART_NONE && !profile.unlockedParts.contains(it.id) }
                    .randomOrNull()
            } else {
                null
            }
            val updatedParts = if (newlyUnlocked != null) {
                (profile.unlockedParts + newlyUnlocked.id).distinct().take(10)
            } else {
                profile.unlockedParts
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "coins" to (profile.coins + coinBonus).coerceAtMost(999999999L),
                    "gems" to (profile.gems + gemBonus).coerceAtMost(999999L),
                    "chestWinsCounter" to (profile.chestWinsCounter - EconomyConfig.CHEST_STARS_REQUIRED).coerceAtLeast(0L),
                    "unlockedParts" to updatedParts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                ChestReward(
                    coins = coinBonus,
                    gems = gemBonus,
                    unlockedPartName = newlyUnlocked?.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordRaceCompletion(
        userId: String,
        profile: PlayerProfile,
        existingStageRecord: StageRecord?,
        mode: String,
        stageId: String,
        vehicleId: String,
        distanceMeters: Long,
        coinsCollected: Long,
        flipsCount: Long,
        cupPosition: Long,
        trophiesDelta: Long,
        finishReason: String
    ): Result<Unit> {
        val path = "users/$userId/raceHistory"
        return try {
            val uid = requireUserId()
            check(uid == userId)

            val clampedDist = distanceMeters.coerceIn(0L, 999999L)
            val clampedCoins = coinsCollected.coerceIn(0L, 999999L)
            val clampedFlips = flipsCount.coerceIn(0L, 999L)
            val clampedPos = cupPosition.coerceIn(0L, 4L)
            val clampedDelta = trophiesDelta.coerceIn(-100L, 500L)

            val newCoins = (profile.coins + clampedCoins).coerceIn(0L, 999999999L)
            val newTrophies = (profile.trophies + clampedDelta).coerceIn(0L, 999999L)
            val isCupWin = mode == "cup" && clampedPos == 1L
            val newCupsWon = (profile.cupsWon + if (isCupWin) 1L else 0L).coerceAtMost(999999L)
            val newTotalDist = (profile.totalDistanceMeters + clampedDist).coerceAtMost(999999999L)
            val chestGain = when {
                isCupWin -> 1L
                mode == "adventure" && clampedDist >= 250L -> 1L
                else -> 0L
            }
            val newChestCounter = (profile.chestWinsCounter + chestGain).coerceAtMost(10L)

            val userRef = db.collection("users").document(uid)
            val stageRef = userRef.collection("stageRecords").document(stageId)
            val historyRef = userRef.collection("raceHistory").document()

            val stageSnap = stageRef.get().await()
            val prevDist = existingStageRecord?.bestDistanceMeters ?: 0L
            val prevRank = existingStageRecord?.bestCupRank ?: 0L
            val prevCoins = existingStageRecord?.coinsEarnedBest ?: 0L
            val bestDist = maxOf(prevDist, clampedDist)
            val bestRank = when {
                clampedPos == 0L -> prevRank
                prevRank == 0L -> clampedPos
                else -> minOf(prevRank, clampedPos)
            }
            val bestCoins = maxOf(prevCoins, clampedCoins)

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to newCoins,
                    "trophies" to newTrophies,
                    "cupsWon" to newCupsWon,
                    "totalDistanceMeters" to newTotalDist,
                    "chestWinsCounter" to newChestCounter,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (stageSnap.exists()) {
                batch.update(
                    stageRef,
                    mapOf(
                        "bestDistanceMeters" to bestDist,
                        "bestCupRank" to bestRank,
                        "coinsEarnedBest" to bestCoins,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    stageRef,
                    mapOf(
                        "stageId" to stageId,
                        "bestDistanceMeters" to bestDist,
                        "bestCupRank" to bestRank,
                        "coinsEarnedBest" to bestCoins,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                historyRef,
                mapOf(
                    "mode" to mode,
                    "stageId" to stageId,
                    "vehicleId" to vehicleId,
                    "distanceMeters" to clampedDist,
                    "coinsCollected" to clampedCoins,
                    "flipsCount" to clampedFlips,
                    "cupPosition" to clampedPos,
                    "trophiesDelta" to clampedDelta,
                    "finishReason" to finishReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
