package com.example.data

import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Centralized economy configuration for the entire game.
 * Adjust any price, exponential upgrade growth rate, race reward, coin drop, or chest payout
 * in this single file to rebalance progression cleanly.
 */
object EconomyConfig {
    // --- Starting Wallet ---
    const val STARTING_COINS: Long = 600L
    const val STARTING_GEMS: Long = 15L

    // --- Upgrade Progression (Exponential: base * growth^(level - 1)) ---
    const val MAX_UPGRADE_LEVEL: Long = 20L
    const val UPGRADE_BASE_COST: Double = 1000.0
    const val UPGRADE_GROWTH_RATE: Double = 1.38
    const val UPGRADE_ROUNDING_STEP: Long = 50L

    fun upgradeCost(currentLevel: Long): Long {
        val lvl = currentLevel.coerceIn(1L, MAX_UPGRADE_LEVEL)
        val raw = UPGRADE_BASE_COST * UPGRADE_GROWTH_RATE.pow((lvl - 1L).toDouble())
        val rounded = (raw / UPGRADE_ROUNDING_STEP).roundToLong() * UPGRADE_ROUNDING_STEP
        return rounded.coerceAtLeast(UPGRADE_ROUNDING_STEP)
    }

    // --- Vehicle Unlock Prices ---
    const val VEHICLE_COST_HILL_CLIMBER: Long = 0L
    const val VEHICLE_COST_MOTOCROSS: Long = 8_500L
    const val VEHICLE_COST_DUNE_BUGGY: Long = 20_000L
    const val VEHICLE_COST_SPORTS_CAR: Long = 42_000L
    const val VEHICLE_COST_MONSTER_TRUCK: Long = 75_000L

    // --- Tuning Part Shop Prices ---
    const val PART_COST_NONE: Long = 0L
    const val PART_COST_WINGS: Long = 6_500L
    const val PART_COST_ROLLCAGE: Long = 8_000L
    const val PART_COST_MAGNET: Long = 9_500L
    const val PART_COST_WINTER_TIRES: Long = 11_000L
    const val PART_COST_TURBO: Long = 14_000L

    // --- Stage Cup Win Rewards (1st Place) ---
    const val CUP_WIN_COUNTRYSIDE: Long = 550L
    const val CUP_WIN_WINTER: Long = 800L
    const val CUP_WIN_DESERT: Long = 1_100L
    const val CUP_WIN_FOREST: Long = 1_450L
    const val CUP_WIN_MOON: Long = 1_950L

    // --- Podium Multipliers & Consolation ---
    const val CUP_SECOND_PLACE_RATIO: Float = 0.55f
    const val CUP_THIRD_PLACE_RATIO: Float = 0.30f
    const val CUP_FOURTH_PLACE_COINS: Long = 60L

    // --- Distance & Stunt Rewards ---
    const val DISTANCE_BONUS_PER_METER: Long = 1L
    const val FLIP_BONUS_COINS: Long = 300L
    const val AIR_TIME_COINS_PER_SECOND: Float = 60f
    const val AIR_TIME_MIN_COINS: Long = 50L
    const val AIR_TIME_MAX_COINS: Long = 350L
    const val WHEELIE_BONUS_COINS: Long = 100L

    // --- Track Coin Pickup Spawns ---
    const val COIN_CLUSTER_SPACING_METERS: Float = 30f
    const val COIN_CLUSTER_COUNT: Int = 4
    const val COIN_VALUE_BRONZE: Int = 5
    const val COIN_VALUE_SILVER: Int = 15
    const val COIN_VALUE_GOLD: Int = 45
    const val COIN_VALUE_MEGA: Int = 120
    const val COIN_MEGA_MIN_DISTANCE: Float = 750f

    // --- Reward Chest (Every 3 Wins / Adventure 250m+ Runs) ---
    const val CHEST_STARS_REQUIRED: Long = 3L
    const val CHEST_COIN_MIN: Long = 450L
    const val CHEST_COIN_MAX: Long = 850L
    const val CHEST_GEM_MIN: Long = 4L
    const val CHEST_GEM_MAX: Long = 10L
    const val CHEST_PART_UNLOCK_CHANCE: Float = 0.20f
}
