package com.example.data

import androidx.compose.ui.graphics.Color

enum class VehicleBodyStyle {
    JEEP,
    MOTOCROSS,
    DUNE_BUGGY,
    SPORTS_CAR,
    MONSTER_TRUCK
}

data class VehicleSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val unlockCost: Long,
    val wheelbase: Float,       // meters between rear & front axle
    val chassisWidth: Float,    // meters
    val chassisHeight: Float,   // meters
    val wheelRadius: Float,     // meters
    val mass: Float,            // kg-scaled physics units
    val baseAccel: Float,       // base wheel drive force
    val baseMaxSpeed: Float,    // m/s
    val baseGrip: Float,        // traction coefficient
    val baseSpringK: Float,     // suspension spring stiffness
    val baseDamping: Float,     // suspension damping
    val maxSuspensionTravel: Float, // meters
    val airTorque: Float,       // mid-air pitch rotation torque
    val defaultAwdRatio: Float, // 0f = RWD, 0.5f = 50/50 AWD
    val stat4Label: String,     // 4th upgrade stat label
    val bodyStyle: VehicleBodyStyle,
    val defaultPaintIndex: Int
)

data class StageSpec(
    val id: String,
    val name: String,
    val cupName: String,
    val description: String,
    val cupLengthMeters: Int,
    val gravity: Float,
    val frictionMultiplier: Float,
    val terrainRoughness: Float,
    val hillAmplitude: Float,
    val unlockTrophies: Long,
    val cupWinCoins: Long,
    val skyTop: Color,
    val skyBottom: Color,
    val mountainColor: Color,
    val farHillColor: Color,
    val groundCrustColor: Color,
    val groundDirtColor: Color,
    val groundDeepColor: Color,
    val accentColor: Color,
    val hasSnow: Boolean = false,
    val isNightSpace: Boolean = false
)

data class TuningPartSpec(
    val id: String,
    val name: String,
    val description: String,
    val cost: Long,
    val badgeColor: Color
)

data class DriverRank(
    val title: String,
    val minTrophies: Long,
    val badgeColor: Color
)

object GameCatalog {
    const val VEHICLE_HILL_CLIMBER = "hill_climber"
    const val VEHICLE_MOTOCROSS = "motocross"
    const val VEHICLE_DUNE_BUGGY = "dune_buggy"
    const val VEHICLE_SPORTS_CAR = "sports_car"
    const val VEHICLE_MONSTER_TRUCK = "monster_truck"

    const val STAGE_COUNTRYSIDE = "countryside"
    const val STAGE_WINTER = "winter"
    const val STAGE_DESERT = "desert"
    const val STAGE_FOREST = "forest"
    const val STAGE_MOON = "moon"

    const val PART_NONE = "none"
    const val PART_WINGS = "wings"
    const val PART_MAGNET = "magnet"
    const val PART_TURBO = "turbo"
    const val PART_WINTER_TIRES = "winter_tires"
    const val PART_ROLLCAGE = "rollcage"

    val vehicles: List<VehicleSpec> = listOf(
        VehicleSpec(
            id = VEHICLE_HILL_CLIMBER,
            name = "Hill Climber",
            subtitle = "Balanced 4x4 Jeep",
            unlockCost = EconomyConfig.VEHICLE_COST_HILL_CLIMBER,
            wheelbase = 2.45f,
            chassisWidth = 3.25f,
            chassisHeight = 1.05f,
            wheelRadius = 0.52f,
            mass = 1.05f,
            baseAccel = 18.5f,
            baseMaxSpeed = 23.0f,
            baseGrip = 1.05f,
            baseSpringK = 46f,
            baseDamping = 7.4f,
            maxSuspensionTravel = 0.58f,
            airTorque = 5.4f,
            defaultAwdRatio = 0.42f,
            stat4Label = "4WD",
            bodyStyle = VehicleBodyStyle.JEEP,
            defaultPaintIndex = 0
        ),
        VehicleSpec(
            id = VEHICLE_MOTOCROSS,
            name = "Motocross",
            subtitle = "Stunt & Flip Bike",
            unlockCost = EconomyConfig.VEHICLE_COST_MOTOCROSS,
            wheelbase = 1.95f,
            chassisWidth = 2.35f,
            chassisHeight = 0.72f,
            wheelRadius = 0.46f,
            mass = 0.72f,
            baseAccel = 22.5f,
            baseMaxSpeed = 27.0f,
            baseGrip = 0.98f,
            baseSpringK = 40f,
            baseDamping = 6.2f,
            maxSuspensionTravel = 0.64f,
            airTorque = 7.6f,
            defaultAwdRatio = 0.15f,
            stat4Label = "Air Control",
            bodyStyle = VehicleBodyStyle.MOTOCROSS,
            defaultPaintIndex = 4
        ),
        VehicleSpec(
            id = VEHICLE_DUNE_BUGGY,
            name = "Dune Buggy",
            subtitle = "Steep Hill Climber",
            unlockCost = EconomyConfig.VEHICLE_COST_DUNE_BUGGY,
            wheelbase = 2.65f,
            chassisWidth = 3.45f,
            chassisHeight = 0.88f,
            wheelRadius = 0.55f,
            mass = 0.92f,
            baseAccel = 21.5f,
            baseMaxSpeed = 26.0f,
            baseGrip = 1.28f,
            baseSpringK = 52f,
            baseDamping = 8.2f,
            maxSuspensionTravel = 0.65f,
            airTorque = 5.8f,
            defaultAwdRatio = 0.50f,
            stat4Label = "Rollcage",
            bodyStyle = VehicleBodyStyle.DUNE_BUGGY,
            defaultPaintIndex = 2
        ),
        VehicleSpec(
            id = VEHICLE_SPORTS_CAR,
            name = "Sports Car",
            subtitle = "High-Speed Downforce",
            unlockCost = EconomyConfig.VEHICLE_COST_SPORTS_CAR,
            wheelbase = 2.75f,
            chassisWidth = 3.70f,
            chassisHeight = 0.76f,
            wheelRadius = 0.44f,
            mass = 1.00f,
            baseAccel = 27.0f,
            baseMaxSpeed = 33.5f,
            baseGrip = 1.20f,
            baseSpringK = 58f,
            baseDamping = 9.0f,
            maxSuspensionTravel = 0.44f,
            airTorque = 4.9f,
            defaultAwdRatio = 0.45f,
            stat4Label = "Downforce",
            bodyStyle = VehicleBodyStyle.SPORTS_CAR,
            defaultPaintIndex = 1
        ),
        VehicleSpec(
            id = VEHICLE_MONSTER_TRUCK,
            name = "Monster Truck",
            subtitle = "Giant Tire Crusher",
            unlockCost = EconomyConfig.VEHICLE_COST_MONSTER_TRUCK,
            wheelbase = 2.95f,
            chassisWidth = 3.85f,
            chassisHeight = 1.25f,
            wheelRadius = 0.78f,
            mass = 1.45f,
            baseAccel = 26.0f,
            baseMaxSpeed = 28.5f,
            baseGrip = 1.38f,
            baseSpringK = 66f,
            baseDamping = 9.8f,
            maxSuspensionTravel = 0.78f,
            airTorque = 4.8f,
            defaultAwdRatio = 0.50f,
            stat4Label = "Torque",
            bodyStyle = VehicleBodyStyle.MONSTER_TRUCK,
            defaultPaintIndex = 5
        )
    )

    val stages: List<StageSpec> = listOf(
        StageSpec(
            id = STAGE_COUNTRYSIDE,
            name = "Countryside",
            cupName = "Hillside Cup",
            description = "Rolling green pastures & breezy jumps",
            cupLengthMeters = 360,
            gravity = 13.0f,
            frictionMultiplier = 1.0f,
            terrainRoughness = 1.0f,
            hillAmplitude = 1.0f,
            unlockTrophies = 0L,
            cupWinCoins = EconomyConfig.CUP_WIN_COUNTRYSIDE,
            skyTop = Color(0xFF1E88E5),
            skyBottom = Color(0xFF81D4FA),
            mountainColor = Color(0xFF5C8D89),
            farHillColor = Color(0xFF4CAF50),
            groundCrustColor = Color(0xFF55B83B),
            groundDirtColor = Color(0xFF795548),
            groundDeepColor = Color(0xFF4E342E),
            accentColor = Color(0xFF66BB6A)
        ),
        StageSpec(
            id = STAGE_WINTER,
            name = "Alpine Night",
            cupName = "Alpine Ghost Cup",
            description = "Moonlit snowy cliffs & icy ridges",
            cupLengthMeters = 410,
            gravity = 13.0f,
            frictionMultiplier = 0.72f,
            terrainRoughness = 1.08f,
            hillAmplitude = 1.20f,
            unlockTrophies = 0L,
            cupWinCoins = EconomyConfig.CUP_WIN_WINTER,
            skyTop = Color(0xFF0A1726),
            skyBottom = Color(0xFF4C7F9C),
            mountainColor = Color(0xFF2B465B),
            farHillColor = Color(0xFF476980),
            groundCrustColor = Color(0xFFF0F9FF),
            groundDirtColor = Color(0xFF263544),
            groundDeepColor = Color(0xFF141D27),
            accentColor = Color(0xFF38BDF8),
            hasSnow = true
        ),
        StageSpec(
            id = STAGE_DESERT,
            name = "Desert Canyon",
            cupName = "Sunburst Cup",
            description = "Massive dunes & high-flying mega ramps",
            cupLengthMeters = 450,
            gravity = 13.2f,
            frictionMultiplier = 0.88f,
            terrainRoughness = 0.95f,
            hillAmplitude = 1.38f,
            unlockTrophies = 150L,
            cupWinCoins = EconomyConfig.CUP_WIN_DESERT,
            skyTop = Color(0xFFE65100),
            skyBottom = Color(0xFFFFCC80),
            mountainColor = Color(0xFFBF5A36),
            farHillColor = Color(0xFFD97736),
            groundCrustColor = Color(0xFFF5B041),
            groundDirtColor = Color(0xFFA04000),
            groundDeepColor = Color(0xFF6E2C00),
            accentColor = Color(0xFFFF9800)
        ),
        StageSpec(
            id = STAGE_FOREST,
            name = "Dark Forest",
            cupName = "Timber Trail Cup",
            description = "Steep muddy climbs & technical roots",
            cupLengthMeters = 480,
            gravity = 13.5f,
            frictionMultiplier = 0.82f,
            terrainRoughness = 1.35f,
            hillAmplitude = 1.32f,
            unlockTrophies = 350L,
            cupWinCoins = EconomyConfig.CUP_WIN_FOREST,
            skyTop = Color(0xFF102A27),
            skyBottom = Color(0xFF2E5E4E),
            mountainColor = Color(0xFF1B3B35),
            farHillColor = Color(0xFF234D3E),
            groundCrustColor = Color(0xFF388E3C),
            groundDirtColor = Color(0xFF4A3728),
            groundDeepColor = Color(0xFF2C1E14),
            accentColor = Color(0xFF26A69A)
        ),
        StageSpec(
            id = STAGE_MOON,
            name = "Moon Crater",
            cupName = "Lunar Gravity Cup",
            description = "Ultra-low gravity for insane 360° flips!",
            cupLengthMeters = 520,
            gravity = 4.2f,
            frictionMultiplier = 0.90f,
            terrainRoughness = 1.15f,
            hillAmplitude = 1.45f,
            unlockTrophies = 600L,
            cupWinCoins = EconomyConfig.CUP_WIN_MOON,
            skyTop = Color(0xFF050816),
            skyBottom = Color(0xFF141E3C),
            mountainColor = Color(0xFF2D3548),
            farHillColor = Color(0xFF434C61),
            groundCrustColor = Color(0xFFB0BEC5),
            groundDirtColor = Color(0xFF607D8B),
            groundDeepColor = Color(0xFF37474F),
            accentColor = Color(0xFF7C4DFF),
            isNightSpace = true
        )
    )

    val tuningParts: List<TuningPartSpec> = listOf(
        TuningPartSpec(
            id = PART_NONE,
            name = "Stock Setup",
            description = "Pure classic factory balance",
            cost = EconomyConfig.PART_COST_NONE,
            badgeColor = Color(0xFF78909C)
        ),
        TuningPartSpec(
            id = PART_WINGS,
            name = "Flight Wings",
            description = "Glides further in mid-air for huge jumps",
            cost = EconomyConfig.PART_COST_WINGS,
            badgeColor = Color(0xFF29B6F6)
        ),
        TuningPartSpec(
            id = PART_MAGNET,
            name = "Coin Magnet",
            description = "Pulls nearby gold coins right to your ride",
            cost = EconomyConfig.PART_COST_MAGNET,
            badgeColor = Color(0xFFFFC107)
        ),
        TuningPartSpec(
            id = PART_TURBO,
            name = "Overcharged Turbo",
            description = "Hold gas for 2.2s to trigger blue fire boost",
            cost = EconomyConfig.PART_COST_TURBO,
            badgeColor = Color(0xFF2979FF)
        ),
        TuningPartSpec(
            id = PART_WINTER_TIRES,
            name = "Studded Tires",
            description = "+45% traction on slippery winter & mud hills",
            cost = EconomyConfig.PART_COST_WINTER_TIRES,
            badgeColor = Color(0xFF00E5FF)
        ),
        TuningPartSpec(
            id = PART_ROLLCAGE,
            name = "Steel Rollcage",
            description = "Absorbs 2 head-on roof impacts safely",
            cost = EconomyConfig.PART_COST_ROLLCAGE,
            badgeColor = Color(0xFFFF7043)
        )
    )

    val driverRanks: List<DriverRank> = listOf(
        DriverRank("Bronze I", 0L, Color(0xFFCD7F32)),
        DriverRank("Bronze II", 120L, Color(0xFFD48C46)),
        DriverRank("Silver I", 280L, Color(0xFFB0BEC5)),
        DriverRank("Silver II", 500L, Color(0xFFCFD8DC)),
        DriverRank("Gold I", 800L, Color(0xFFFFC107)),
        DriverRank("Gold II", 1200L, Color(0xFFFFD54F)),
        DriverRank("Platinum", 1800L, Color(0xFF26C6DA)),
        DriverRank("Diamond", 2600L, Color(0xFF7C4DFF)),
        DriverRank("Legend", 4000L, Color(0xFFFF3D00))
    )

    fun vehicleById(id: String): VehicleSpec =
        vehicles.firstOrNull { it.id == id } ?: vehicles.first()

    fun stageById(id: String): StageSpec =
        stages.firstOrNull { it.id == id } ?: stages.first()

    fun partById(id: String): TuningPartSpec =
        tuningParts.firstOrNull { it.id == id } ?: tuningParts.first()

    fun rankForTrophies(trophies: Long): DriverRank =
        driverRanks.lastOrNull { trophies >= it.minTrophies } ?: driverRanks.first()

    fun nextRankForTrophies(trophies: Long): DriverRank? =
        driverRanks.firstOrNull { trophies < it.minTrophies }

    fun upgradeCost(currentLevel: Long): Long = EconomyConfig.upgradeCost(currentLevel)
}
