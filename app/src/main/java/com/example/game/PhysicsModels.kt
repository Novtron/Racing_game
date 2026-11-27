package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.VehicleBodyStyle

enum class RaceMode(val firestoreValue: String) {
    ADVENTURE("adventure"),
    CUP("cup")
}

enum class FinishReason(val firestoreValue: String, val headline: String) {
    NONE("finished", ""),
    FINISHED("finished", "FINISH!"),
    DRIVER_DOWN("driver_down", "DRIVER DOWN!"),
    OUT_OF_FUEL("out_of_fuel", "OUT OF FUEL!"),
    QUIT("quit", "RACE ENDED")
}

enum class CollectibleType {
    COIN,
    FUEL
}

data class CollectibleItem(
    val id: Int,
    var x: Float,
    var y: Float,
    val type: CollectibleType,
    val value: Int,
    var collected: Boolean = false
)

enum class ParticleKind {
    DIRT,
    SMOKE,
    TURBO_FLAME,
    SPARK,
    COIN_GLINT,
    SNOW
}

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val size: Float,
    val color: Color,
    val kind: ParticleKind
)

data class FloatingPopup(
    val id: Int,
    val text: String,
    val subText: String,
    val worldX: Float,
    val worldY: Float,
    val color: Color,
    var age: Float = 0f,
    val duration: Float = 1.35f
)

/**
 * Physical state of an independently simulated wheel and its suspension strut.
 */
data class WheelRuntimeState(
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var travel: Float = 0.5f,           // Current strut extension length along strut axis (0 = fully bottomed)
    var travelVel: Float = 0f,          // Extension velocity along strut axis (+ extending, - compressing)
    var compression: Float = 0f,        // maxTravel - travel (>= 0)
    var angle: Float = 0f,              // Integrated wheel rotation angle (rad)
    var omega: Float = 0f,              // Physical wheel angular velocity (rad/s, negative = rolling +X)
    var radius: Float = 0.5f,           // Wheel radius (m)
    var mass: Float = 10f,              // Unsprung wheel mass (kg)
    var inertia: Float = 1.6f,          // Rotational inertia (kg*m^2)
    var grounded: Boolean = false,
    var bottomedOut: Boolean = false,
    var normalForce: Float = 0f,        // Last solved tire-ground normal force (N)
    var longitudinalForce: Float = 0f,  // Last solved tangential traction force (N)
    var slipVelocity: Float = 0f,       // Tire tread velocity relative to ground (m/s)
    var slipRatio: Float = 0f,          // Dimensionless longitudinal slip magnitude
    var contactX: Float = 0f,
    var contactY: Float = 0f,
    var contactNormalX: Float = 0f,
    var contactNormalY: Float = 1f
)

/**
 * Physical rigid-body state of the vehicle chassis, drivetrain, and rider.
 */
data class VehicleRuntimeState(
    var x: Float = 0f,
    var y: Float = 1.5f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var theta: Float = 0f,              // Pitch angle in radians (+ is CCW / nose up)
    var omega: Float = 0f,              // Angular velocity in rad/s (+ is CCW / nose up)
    var mass: Float = 105f,             // Rigid chassis mass (kg)
    var inertia: Float = 110f,          // Rigid chassis moment of inertia (kg*m^2)
    val rearWheel: WheelRuntimeState = WheelRuntimeState(),
    val frontWheel: WheelRuntimeState = WheelRuntimeState(),
    var currentGear: Int = 1,           // -1 = Reverse, 1..4 = Forward gears
    var engineRpm: Float = 1100f,       // Physical engine RPM
    var throttleSmoothed: Float = 0f,   // Smoothed throttle input [0..1]
    var brakeSmoothed: Float = 0f,      // Smoothed brake input [0..1]
    var wheelSpinIntensity: Float = 0f, // Peak wheel slip indicator [0..1+]
    var chassisContacting: Boolean = false,
    var driverHeadTilt: Float = 0f,
    var driverHeadVel: Float = 0f,
    var driverDown: Boolean = false,
    var rollcageHitsLeft: Int = 0,
    var rpmNormalized: Float = 0.1f,
    var turboCharge: Float = 0f,
    var turboActiveTime: Float = 0f
)

data class RivalCarState(
    val name: String,
    val bodyStyle: VehicleBodyStyle,
    val paintColor: Color,
    val helmetColor: Color,
    val wheelRadius: Float,
    val wheelbase: Float,
    val chassisWidth: Float,
    val chassisHeight: Float,
    var x: Float = 0f,
    var y: Float = 1.2f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var theta: Float = 0f,
    var wheelAngle: Float = 0f,
    val baseSpeedFactor: Float,
    val phaseOffset: Float,
    var finished: Boolean = false,
    var finishTime: Float = 0f
)

data class RaceResultSummary(
    val mode: RaceMode,
    val stageId: String,
    val vehicleId: String,
    val distanceMeters: Long,
    val coinsFromPickups: Long,
    val coinsFromStunts: Long,
    val coinsFromCupBonus: Long,
    val totalCoinsEarned: Long,
    val flipsCount: Long,
    val cupPosition: Int,
    val trophiesDelta: Long,
    val finishReason: FinishReason,
    val raceTimeSeconds: Float
)

data class HudSnapshot(
    val fuel: Float = 1f,
    val distanceMeters: Int = 0,
    val coinsCollected: Long = 0L,
    val flipsCount: Int = 0,
    val speedKmh: Int = 0,
    val rpmNormalized: Float = 0.1f,
    val turboCharge: Float = 0f,
    val turboActive: Boolean = false,
    val rollcageHitsLeft: Int = 0,
    val cupPosition: Int = 1,
    val cupProgress: Float = 0f,
    val rivalProgresses: List<Pair<Color, Float>> = emptyList(),
    val lowFuelWarning: Boolean = false,
    val outOfFuelCountdown: Float = 0f,
    val finished: Boolean = false,
    val finishReason: FinishReason = FinishReason.NONE,
    val raceTimeSeconds: Float = 0f
)
