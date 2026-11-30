package com.example.game

import com.example.data.GameCatalog
import com.example.data.StageSpec
import com.example.data.VehicleBodyStyle
import com.example.data.VehicleProgress
import com.example.data.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Per-substep control inputs to the 2D vehicle physics solver.
 */
data class VehicleControlInput(
    val gasPressed: Boolean,
    val brakePressed: Boolean,
    val tiltBackPressed: Boolean = false,
    val tiltForwardPressed: Boolean = false,
    val powerAllowed: Boolean = true,
    val riderControlAllowed: Boolean = true
)

/**
 * Telemetry/events produced during a physics substep for audio, particles, and game rules.
 */
data class PhysicsStepEvents(
    val groundedWheels: Int,
    val maxImpactSpeed: Float,
    val chassisImpactSpeed: Float,
    val headImpact: Boolean,
    val headContactX: Float,
    val headContactY: Float,
    val headNormalX: Float,
    val headNormalY: Float,
    val peakSlipVelocity: Float
)

/**
 * Physically coherent 2D side-view rigid-body vehicle physics solver.
 *
 * Models:
 * - Rigid chassis with mass, moment of inertia, and Center of Mass offset.
 * - Two independently simulated unsprung wheels with mass, radius, and rotational inertia.
 * - Independent coilover spring + asymmetric bump/rebound damper + hydraulic bump-stop + hard travel limit.
 * - Multi-gear automatic drivetrain, bell-shaped engine torque curve, clutch coupling, and engine braking.
 * - Slip-ratio longitudinal tire traction model supporting genuine wheel spin on slippery surfaces.
 * - Multi-point impulse-based rigid-body collision for chassis hull & wheels against curved terrain and solid obstacles.
 * - Symplectic (semi-implicit) Euler integration driven at a fixed 240Hz timestep.
 */
class VehiclePhysicsSolver(
    private val stage: StageSpec,
    private val vehicleSpec: VehicleSpec,
    private val vehicleProgress: VehicleProgress,
    private val equippedPart: String
) {
    companion object {
        const val FIXED_DT: Float = 1f / 240f
        const val IDLE_RPM: Float = 1100f
        const val REDLINE_RPM: Float = 7600f
        private val FORWARD_GEAR_RATIOS = floatArrayOf(3.15f, 2.08f, 1.44f, 1.02f)
        private const val REVERSE_GEAR_RATIO = -2.55f
        private const val FINAL_DRIVE_RATIO = 1.65f
    }

    // Upgrade levels normalized cleanly from 0..20 so Level 0..20 progressions are strictly monotonic
    private val engLvl = vehicleProgress.engineLevel.coerceIn(0L, 20L).toFloat()
    private val gripLvl = vehicleProgress.gripLevel.coerceIn(0L, 20L).toFloat()
    private val suspLvl = vehicleProgress.suspensionLevel.coerceIn(0L, 20L).toFloat()
    private val driveLvl = vehicleProgress.drivetrainLevel.coerceIn(0L, 20L).toFloat()

    // Upgrade & part multipliers
    private val engineFactor = 1f + engLvl * 0.042f
    private val gripFactor = 1f + gripLvl * 0.085f
    private val suspensionFactor = 1f + suspLvl * 0.036f
    private val drivetrainFactor = 1f + driveLvl * 0.034f

    // Combined traction & stability index: strictly increases with EVERY individual upgrade stat
    private val tractionControlScore: Float =
        engLvl * 0.75f + gripLvl * 1.15f + suspLvl * 0.65f + driveLvl * 0.90f

    // Pacejka tire slip stiffness multiplier (higher = tire bites faster with strictly less slip velocity)
    private val slipStiffnessGain: Float =
        1f + engLvl * 0.085f + gripLvl * 0.125f + suspLvl * 0.060f + driveLvl * 0.085f

    // Base TCS slip-velocity ceiling (m/s): generous raw wheelspin at Lv 0, strictly tighter with every upgrade
    private val baseUpgradeSlipCap: Float =
        0.30f + 5.60f * exp(-tractionControlScore * 0.058f)

    // Load-adaptive torque vectoring blend factor (routes torque to the planted axle under acceleration)
    private val loadVectoringBlend: Float = (0.18f + driveLvl * 0.052f + suspLvl * 0.015f).coerceIn(0.18f, 0.85f)

    // Anti-squat / pitch stability improves cleanly with upgrades so upgraded vehicles stay planted
    private val pitchLeverScale: Float =
        (0.70f - suspLvl * 0.015f - driveLvl * 0.010f - engLvl * 0.008f - gripLvl * 0.005f).coerceIn(0.32f, 0.70f)
    private val spinReactionScale: Float =
        (0.85f - tractionControlScore * 0.016f).coerceIn(0.22f, 0.85f)

    private val hasWings = equippedPart == GameCatalog.PART_WINGS
    private val hasWinterTires = equippedPart == GameCatalog.PART_WINTER_TIRES

    // Rigid chassis physical properties (SI units: kg, m, kg*m^2)
    val chassisMass: Float = vehicleSpec.mass * 100f
    val invChassisMass: Float = 1f / chassisMass
    val chassisInertia: Float = chassisMass *
        (vehicleSpec.chassisWidth * vehicleSpec.chassisWidth + vehicleSpec.chassisHeight * vehicleSpec.chassisHeight) / 10.5f
    val invChassisInertia: Float = 1f / chassisInertia

    // Center-of-mass local X offset (+ forward, - rearward) shaping natural weight balance
    val comOffsetX: Float = when (vehicleSpec.bodyStyle) {
        VehicleBodyStyle.MOTOCROSS -> -0.07f
        VehicleBodyStyle.DUNE_BUGGY -> -0.05f
        VehicleBodyStyle.SPORTS_CAR -> 0.03f
        VehicleBodyStyle.MONSTER_TRUCK -> -0.02f
        VehicleBodyStyle.JEEP -> -0.02f
    }

    // Wheel unsprung mass & rotational inertia
    private val wheelMassRatio: Float = when (vehicleSpec.bodyStyle) {
        VehicleBodyStyle.MONSTER_TRUCK -> 0.115f
        VehicleBodyStyle.MOTOCROSS -> 0.085f
        else -> 0.095f
    }
    val wheelMass: Float = chassisMass * wheelMassRatio
    val wheelRadius: Float = vehicleSpec.wheelRadius
    val wheelInertia: Float = 0.65f * wheelMass * wheelRadius * wheelRadius
    private val invWheelInertia: Float = 1f / wheelInertia

    // Suspension geometry & physical spring-damper tuning
    val maxTravel: Float = vehicleSpec.maxSuspensionTravel
    val mountOffsetY: Float = -vehicleSpec.chassisHeight * 0.36f
    private val halfWB: Float = vehicleSpec.wheelbase * 0.5f
    private val rearMountLocalX: Float = -halfWB - comOffsetX
    private val frontMountLocalX: Float = +halfWB - comOffsetX

    // Calibrated so static earth sag is ~31% of travel (natural frequency ~1.35 Hz)
    private val refGravity = 13.0f
    private val springK: Float = run {
        val cornerMass = chassisMass * 0.5f
        val baseStaticStiffness = (cornerMass * refGravity) / (maxTravel * 0.32f)
        val specMod = (vehicleSpec.baseSpringK / 48f).coerceIn(0.75f, 1.45f)
        baseStaticStiffness * specMod * (0.94f + 0.06f * suspensionFactor)
    }
    private val criticalDamping: Float = 2f * sqrt(springK * (chassisMass * 0.5f))
    // Suspension upgrades increase damping ratio slightly to keep tires glued over rough terrain
    private val dampingBump: Float = criticalDamping *
        (0.44f + (vehicleSpec.baseDamping / 80f).coerceIn(0f, 0.10f) + suspLvl * 0.008f)
    private val dampingRebound: Float = criticalDamping *
        (0.58f + (vehicleSpec.baseDamping / 80f).coerceIn(0f, 0.12f) + suspLvl * 0.010f)

    // Drivetrain & tire grip calibration (cap front share at 0.44 so front wheel doesn't spin under launch)
    val awdFrontRatio: Float = (vehicleSpec.defaultAwdRatio + driveLvl * 0.010f)
        .coerceIn(0.08f, 0.44f)
    val maxSpeedRef: Float = vehicleSpec.baseMaxSpeed * engineFactor
    // Tire grip scales strongly with Grip plus contact/drivetrain/ECU synergy so torque upgrades stay planted
    private val tireGripMultiplier: Float = vehicleSpec.baseGrip *
        (gripFactor + engLvl * 0.026f + suspLvl * 0.022f + driveLvl * 0.026f) *
        (if (hasWinterTires) 1.42f else 1f)

    // Peak engine crankshaft torque (N*m) before gear multiplication
    private val peakEngineTorque: Float = run {
        val desiredFirstGearForce = vehicleSpec.baseAccel * chassisMass * 0.72f * engineFactor *
            (1f + (drivetrainFactor - 1f) * 0.22f)
        val totalFirstRatio = FORWARD_GEAR_RATIOS[0] * FINAL_DRIVE_RATIO
        (desiredFirstGearForce * wheelRadius) / totalFirstRatio
    }

    // Caliper brake torque per wheel (N*m)
    private val maxBrakeTorquePerWheel: Float =
        chassisMass * refGravity * wheelRadius * 0.75f

    // Rider body-weight pitch torque authority (N*m)
    private val riderPitchTorque: Float =
        vehicleSpec.airTorque * chassisInertia * 0.72f *
            (if (vehicleSpec.bodyStyle == VehicleBodyStyle.MOTOCROSS) (1f + driveLvl * 0.014f) else 1f)

    // 6-vertex rigid-body chassis collision hull in local coordinates (relative to CoM)
    private data class HullPoint(val lx: Float, val ly: Float, val radius: Float)

    private val chassisHull: List<HullPoint> = run {
        val hw = vehicleSpec.chassisWidth * 0.46f
        val hh = vehicleSpec.chassisHeight * 0.5f
        listOf(
            HullPoint(-hw - comOffsetX, -hh * 0.52f, 0.09f),      // Rear lower bumper
            HullPoint(-comOffsetX, -hh * 0.62f, 0.09f),           // Belly skid plate
            HullPoint(+hw - comOffsetX, -hh * 0.52f, 0.09f),      // Front lower bumper
            HullPoint(+hw * 1.02f - comOffsetX, +hh * 0.25f, 0.09f), // Front nose / hood
            HullPoint(+hw * 0.42f - comOffsetX, +hh * 1.18f, 0.10f), // Front roof / rollbar
            HullPoint(-hw * 0.62f - comOffsetX, +hh * 1.18f, 0.10f)  // Rear roof / rollbar
        )
    }
    private val driverHeadLocalX: Float = -0.14f * vehicleSpec.chassisWidth - comOffsetX
    private val driverHeadLocalY: Float = vehicleSpec.chassisHeight * 0.88f

    /**
     * Initializes chassis & independent wheel physical state cleanly resting on terrain.
     */
    fun initializeVehicle(vehicle: VehicleRuntimeState, terrain: TerrainProfile, startX: Float) {
        val groundY = terrain.heightAt(startX)
        val staticSag = ((chassisMass * 0.5f * stage.gravity) / springK).coerceIn(0f, maxTravel * 0.55f)
        val initialTravel = (maxTravel - staticSag).coerceIn(0.05f, maxTravel)

        vehicle.mass = chassisMass
        vehicle.inertia = chassisInertia
        vehicle.x = startX
        vehicle.y = groundY + wheelRadius + initialTravel - mountOffsetY
        vehicle.vx = 0f
        vehicle.vy = 0f
        vehicle.theta = kotlin.math.atan(terrain.slopeAt(startX))
        vehicle.omega = 0f
        vehicle.currentGear = 1
        vehicle.engineRpm = IDLE_RPM
        vehicle.throttleSmoothed = 0f
        vehicle.brakeSmoothed = 0f
        vehicle.wheelSpinIntensity = 0f
        vehicle.chassisContacting = false
        vehicle.rpmNormalized = 0.10f

        initWheel(vehicle.rearWheel, initialTravel)
        initWheel(vehicle.frontWheel, initialTravel)
        syncWheelWorldKinematics(vehicle)
    }

    private fun initWheel(wheel: WheelRuntimeState, initialTravel: Float) {
        wheel.radius = wheelRadius
        wheel.mass = wheelMass
        wheel.inertia = wheelInertia
        wheel.travel = initialTravel
        wheel.travelVel = 0f
        wheel.compression = (maxTravel - initialTravel).coerceIn(0f, maxTravel)
        wheel.angle = 0f
        wheel.omega = 0f
        wheel.vx = 0f
        wheel.vy = 0f
        wheel.grounded = true
        wheel.bottomedOut = false
        wheel.normalForce = chassisMass * 0.5f * stage.gravity
        wheel.longitudinalForce = 0f
        wheel.slipVelocity = 0f
        wheel.slipRatio = 0f
    }

    fun syncWheelWorldKinematics(vehicle: VehicleRuntimeState) {
        val cosT = cos(vehicle.theta)
        val sinT = sin(vehicle.theta)
        val strutDownX = sinT
        val strutDownY = -cosT

        syncSingleWheel(vehicle, vehicle.rearWheel, rearMountLocalX, cosT, sinT, strutDownX, strutDownY)
        syncSingleWheel(vehicle, vehicle.frontWheel, frontMountLocalX, cosT, sinT, strutDownX, strutDownY)
    }

    private fun syncSingleWheel(
        vehicle: VehicleRuntimeState,
        wheel: WheelRuntimeState,
        mountLocalX: Float,
        cosT: Float,
        sinT: Float,
        strutDownX: Float,
        strutDownY: Float
    ) {
        val mx = vehicle.x + mountLocalX * cosT - mountOffsetY * sinT
        val my = vehicle.y + mountLocalX * sinT + mountOffsetY * cosT
        wheel.worldX = mx + strutDownX * wheel.travel
        wheel.worldY = my + strutDownY * wheel.travel
        val rx = wheel.worldX - vehicle.x
        val ry = wheel.worldY - vehicle.y
        wheel.vx = vehicle.vx - vehicle.omega * ry + strutDownX * wheel.travelVel
        wheel.vy = vehicle.vy + vehicle.omega * rx + strutDownY * wheel.travelVel
        wheel.compression = (maxTravel - wheel.travel).coerceIn(0f, maxTravel)
    }

    /**
     * Advances rigid-body chassis, independent suspension, wheels, drivetrain, and collisions by ONE fixed substep dt.
     */
    fun stepSubstep(
        vehicle: VehicleRuntimeState,
        terrain: TerrainProfile,
        input: VehicleControlInput,
        dt: Float = FIXED_DT
    ): PhysicsStepEvents {
        // 1. Smooth throttle & brake pedal actuation for progressive torque buildup (no instant spikes)
        val targetThrottle = if (input.gasPressed && input.powerAllowed) 1f else 0f
        val targetBrake = if (input.brakePressed && input.powerAllowed) 1f else 0f
        val throttleRate = if (targetThrottle > vehicle.throttleSmoothed) 14f else 18f
        val brakeRate = if (targetBrake > vehicle.brakeSmoothed) 16f else 20f
        vehicle.throttleSmoothed += (targetThrottle - vehicle.throttleSmoothed) * (dt * throttleRate).coerceAtMost(1f)
        vehicle.brakeSmoothed += (targetBrake - vehicle.brakeSmoothed) * (dt * brakeRate).coerceAtMost(1f)

        val cosT = cos(vehicle.theta)
        val sinT = sin(vehicle.theta)
        val strutDownX = sinT
        val strutDownY = -cosT
        val strutUpX = -sinT
        val strutUpY = cosT

        // 2. Accumulate external forces & torques on rigid chassis
        var fx = 0f
        var fy = -stage.gravity * chassisMass
        var torque = 0f

        // Quadratic aerodynamic drag & optional Sports Car downforce / Flight Wings lift
        val speedSq = vehicle.vx * vehicle.vx + vehicle.vy * vehicle.vy
        val speed = sqrt(speedSq)
        val aeroDragCoeff = when (vehicleSpec.bodyStyle) {
            VehicleBodyStyle.SPORTS_CAR -> 0.42f
            VehicleBodyStyle.MOTOCROSS -> 0.48f
            VehicleBodyStyle.MONSTER_TRUCK -> 0.88f
            else -> 0.62f
        }
        fx -= vehicle.vx * speed * aeroDragCoeff
        fy -= vehicle.vy * speed * aeroDragCoeff

        if (vehicleSpec.bodyStyle == VehicleBodyStyle.SPORTS_CAR && speed > 6f) {
            val downforce = speed * speed * 0.55f * drivetrainFactor
            fy -= downforce
        }

        // 3. Update automatic gearbox & physical engine RPM coupled to driven wheel angular velocity
        val forwardSpeed = vehicle.vx * cosT + vehicle.vy * sinT
        val drivenWheelOmega = -(vehicle.rearWheel.omega * (1f - awdFrontRatio) + vehicle.frontWheel.omega * awdFrontRatio)
        updateTransmissionAndRpm(vehicle, forwardSpeed, drivenWheelOmega, dt)

        // Compute available engine crankshaft torque from torque curve
        val turboMult = if (vehicle.turboActiveTime > 0f) 1.46f else 1f
        val rpmNorm = ((vehicle.engineRpm - IDLE_RPM) / (REDLINE_RPM - IDLE_RPM)).coerceIn(0f, 1.15f)
        val torqueCurveVal = evaluateEngineTorqueCurve(rpmNorm)
        val rawEngineTorque = peakEngineTorque * torqueCurveVal * turboMult

        // Determine driving vs braking mode cleanly
        val isReversing = vehicle.brakeSmoothed > 0.05f &&
            vehicle.throttleSmoothed < 0.05f &&
            forwardSpeed <= 0.45f &&
            drivenWheelOmega <= 1.2f

        val activeGearRatio = when {
            isReversing -> REVERSE_GEAR_RATIO
            else -> FORWARD_GEAR_RATIOS[(vehicle.currentGear - 1).coerceIn(0, FORWARD_GEAR_RATIOS.lastIndex)]
        }
        val totalDrivetrainRatio = activeGearRatio * FINAL_DRIVE_RATIO

        // Total wheel torque before splitting across rear & front axles (negative omega = forward +X)
        val totalDriveTorque: Float = when {
            vehicle.throttleSmoothed > 0.01f -> -rawEngineTorque * totalDrivetrainRatio * vehicle.throttleSmoothed
            isReversing -> -rawEngineTorque * (REVERSE_GEAR_RATIO * FINAL_DRIVE_RATIO) * 0.68f * vehicle.brakeSmoothed
            else -> 0f
        }
        val brakingIntensity = if (!isReversing && vehicle.brakeSmoothed > 0.01f) vehicle.brakeSmoothed else 0f

        // 4. Solve Rear & Front Independent Suspensions, Wheel Dynamics, and Tire-Ground Contact
        var groundedWheels = 0
        var maxImpactSpeed = 0f
        var peakSlipVel = 0f

        // Load-adaptive LSD/AWD torque split: shift drive torque toward whichever grounded wheel holds more normal load
        val totalNormalPrev = vehicle.rearWheel.normalForce + vehicle.frontWheel.normalForce
        val dynamicFrontShare = if (totalNormalPrev > 20f) {
            val loadFrontShare = (vehicle.frontWheel.normalForce / totalNormalPrev).coerceIn(0.08f, 0.52f)
            (awdFrontRatio * (1f - loadVectoringBlend) + loadFrontShare * loadVectoringBlend)
                .coerceIn(0.08f, 0.48f)
        } else {
            awdFrontRatio
        }
        val dynamicRearShare = 1f - dynamicFrontShare

        val rearWasGrounded = vehicle.rearWheel.grounded
        val frontWasGrounded = vehicle.frontWheel.grounded

        val wheelStepRear = solveWheelAndSuspension(
            vehicle = vehicle,
            wheel = vehicle.rearWheel,
            mountLocalX = rearMountLocalX,
            driveShare = dynamicRearShare,
            totalDriveTorque = totalDriveTorque,
            brakingIntensity = brakingIntensity,
            activeGearRatioAbs = abs(totalDrivetrainRatio),
            otherWheelGrounded = frontWasGrounded,
            terrain = terrain,
            cosT = cosT,
            sinT = sinT,
            strutDownX = strutDownX,
            strutDownY = strutDownY,
            strutUpX = strutUpX,
            strutUpY = strutUpY,
            dt = dt
        )
        fx += wheelStepRear.chassisFx
        fy += wheelStepRear.chassisFy
        torque += wheelStepRear.chassisTorque
        if (wheelStepRear.grounded) groundedWheels++
        maxImpactSpeed = max(maxImpactSpeed, wheelStepRear.impactSpeed)
        peakSlipVel = max(peakSlipVel, abs(vehicle.rearWheel.slipVelocity))

        val wheelStepFront = solveWheelAndSuspension(
            vehicle = vehicle,
            wheel = vehicle.frontWheel,
            mountLocalX = frontMountLocalX,
            driveShare = dynamicFrontShare,
            totalDriveTorque = totalDriveTorque,
            brakingIntensity = brakingIntensity,
            activeGearRatioAbs = abs(totalDrivetrainRatio),
            otherWheelGrounded = rearWasGrounded || wheelStepRear.grounded,
            terrain = terrain,
            cosT = cosT,
            sinT = sinT,
            strutDownX = strutDownX,
            strutDownY = strutDownY,
            strutUpX = strutUpX,
            strutUpY = strutUpY,
            dt = dt
        )
        fx += wheelStepFront.chassisFx
        fy += wheelStepFront.chassisFy
        torque += wheelStepFront.chassisTorque
        if (wheelStepFront.grounded) groundedWheels++
        maxImpactSpeed = max(maxImpactSpeed, wheelStepFront.impactSpeed)
        peakSlipVel = max(peakSlipVel, abs(vehicle.frontWheel.slipVelocity))

        vehicle.wheelSpinIntensity = (peakSlipVel / 4.0f).coerceIn(0f, 3f)

        // 5. Flight Wings aerodynamic glide (only when airborne and descending)
        if (groundedWheels == 0 && hasWings && vehicle.vy < 0f) {
            val liftForce = min(
                stage.gravity * chassisMass * 0.44f,
                abs(vehicle.vy) * chassisMass * 0.95f + abs(vehicle.vx) * chassisMass * 0.16f
            )
            fy += liftForce
        }

        // 6. Physical Rider Body-Weight Shift Torque (smoothly bounded, never snaps to a target angle!)
        if (input.riderControlAllowed) {
            val riderDir = when {
                input.tiltBackPressed && !input.tiltForwardPressed -> 1f
                input.tiltForwardPressed && !input.tiltBackPressed -> -1f
                groundedWheels == 0 && input.gasPressed && !input.brakePressed -> 0.62f
                groundedWheels == 0 && input.brakePressed && !input.gasPressed -> -0.62f
                else -> 0f
            }
            if (riderDir != 0f) {
                val authority = when (groundedWheels) {
                    0 -> 1.0f
                    1 -> 0.68f
                    else -> 0.40f // Subtle weight shift on both wheels for steep climbs / wheelies
                }
                // Softly taper torque at high spin rate to reflect physical human/flywheel ceiling
                val omegaAssistLimit = 7.2f
                val taper = (1f - (vehicle.omega * riderDir / omegaAssistLimit)).coerceIn(0.10f, 1.35f)
                torque += riderDir * riderPitchTorque * authority * taper
            }
        }

        // 7. Natural low aerodynamic angular drag (preserves angular momentum in mid-air; ground damping comes from suspension dampers!)
        val aeroAngDrag = if (groundedWheels == 0) 0.16f else 0.32f
        torque -= vehicle.omega * chassisInertia * aeroAngDrag

        // 8. Symplectic Euler Rigid-Body Integration
        vehicle.vx += fx * invChassisMass * dt
        vehicle.vy += fy * invChassisMass * dt
        vehicle.omega += torque * invChassisInertia * dt
        vehicle.omega = vehicle.omega.coerceIn(-11.0f, 11.0f)

        vehicle.x += vehicle.vx * dt
        vehicle.y += vehicle.vy * dt
        vehicle.theta += vehicle.omega * dt

        // Left world boundary wall
        if (vehicle.x < -7f) {
            vehicle.x = -7f
            if (vehicle.vx < 0f) vehicle.vx = -vehicle.vx * 0.2f
        }

        // 9. Multi-Point Rigid-Body Chassis Hull & Driver Head Collision (Impulse Solver)
        val chassisCollision = resolveChassisHullCollisions(vehicle, terrain)

        // 10. Resync final wheel positions to post-integration chassis pose for crisp rendering
        syncWheelWorldKinematics(vehicle)

        // NaN safety guard
        if (!vehicle.x.isFinite() || !vehicle.y.isFinite() || !vehicle.theta.isFinite()) {
            initializeVehicle(vehicle, terrain, 2.0f)
        }

        // Driver bobble head spring physics driven by real chassis acceleration & pitch
        val headTarget = (-vehicle.omega * 0.22f - (fx * invChassisMass) * 0.015f).coerceIn(-0.65f, 0.65f)
        val headAcc = (headTarget - vehicle.driverHeadTilt) * 85f - vehicle.driverHeadVel * 9.5f
        vehicle.driverHeadVel += headAcc * dt
        vehicle.driverHeadTilt = (vehicle.driverHeadTilt + vehicle.driverHeadVel * dt).coerceIn(-0.8f, 0.8f)

        return PhysicsStepEvents(
            groundedWheels = groundedWheels,
            maxImpactSpeed = maxImpactSpeed,
            chassisImpactSpeed = chassisCollision.maxImpactSpeed,
            headImpact = chassisCollision.headImpact,
            headContactX = chassisCollision.headContactX,
            headContactY = chassisCollision.headContactY,
            headNormalX = chassisCollision.headNormalX,
            headNormalY = chassisCollision.headNormalY,
            peakSlipVelocity = peakSlipVel
        )
    }

    private data class WheelSolveResult(
        val chassisFx: Float,
        val chassisFy: Float,
        val chassisTorque: Float,
        val grounded: Boolean,
        val impactSpeed: Float
    )

    private fun solveWheelAndSuspension(
        vehicle: VehicleRuntimeState,
        wheel: WheelRuntimeState,
        mountLocalX: Float,
        driveShare: Float,
        totalDriveTorque: Float,
        brakingIntensity: Float,
        activeGearRatioAbs: Float,
        otherWheelGrounded: Boolean,
        terrain: TerrainProfile,
        cosT: Float,
        sinT: Float,
        strutDownX: Float,
        strutDownY: Float,
        strutUpX: Float,
        strutUpY: Float,
        dt: Float
    ): WheelSolveResult {
        val mountWorldX = vehicle.x + mountLocalX * cosT - mountOffsetY * sinT
        val mountWorldY = vehicle.y + mountLocalX * sinT + mountOffsetY * cosT
        val rMountX = mountWorldX - vehicle.x
        val rMountY = mountWorldY - vehicle.y
        val vMountX = vehicle.vx - vehicle.omega * rMountY
        val vMountY = vehicle.vy + vehicle.omega * rMountX

        // Unsprung wheel integration along strut axis (+ = extending away from chassis)
        val prevComp = (maxTravel - wheel.travel).coerceIn(0f, maxTravel)
        val preSpringForce = computeSpringForce(prevComp)
        val preDamperForce = computeDamperForce(wheel.travelVel)
        val preStrutPush = (preSpringForce + preDamperForce).coerceAtLeast(0f)

        // Gravity projection along strutDown = (0, -g) · (sinT, -cosT) = +g * cosT
        val gravityAlongStrut = stage.gravity * cosT
        // Strut acceleration on unsprung wheel mass (with gentle internal bushing damping when extending freely)
        val wheelStrutAccel = (preStrutPush / wheelMass) + gravityAlongStrut - wheel.travelVel * 5.5f
        wheel.travelVel = (wheel.travelVel + wheelStrutAccel * dt).coerceIn(-12f, 12f)
        wheel.travel += wheel.travelVel * dt

        // Enforce suspension droop stop (maximum extension)
        if (wheel.travel > maxTravel) {
            wheel.travel = maxTravel
            if (wheel.travelVel > 0f) {
                wheel.travelVel = 0f
            }
        }
        // Enforce soft lower bound before ground query
        if (wheel.travel < 0f) {
            wheel.travel = 0f
            if (wheel.travelVel < 0f) wheel.travelVel = 0f
        }

        // Candidate wheel center in world coordinates
        wheel.worldX = mountWorldX + strutDownX * wheel.travel
        wheel.worldY = mountWorldY + strutDownY * wheel.travel
        wheel.compression = (maxTravel - wheel.travel).coerceIn(0f, maxTravel)
        wheel.bottomedOut = false

        val contact = terrain.findCircleContact(wheel.worldX, wheel.worldY, wheelRadius)

        var chassisFx = 0f
        var chassisFy = 0f
        var chassisTorque = 0f
        var impactSpeed = 0f

        // Compute wheel drive / brake / engine-brake torques
        val wheelDriveTorque = totalDriveTorque * driveShare
        val prevWheelOmega = wheel.omega

        // Engine braking when off-throttle and off-brake
        val engineBrakeTorque = if (abs(totalDriveTorque) < 1f && brakingIntensity < 0.01f) {
            val engineDragCoeff = 0.036f * peakEngineTorque * activeGearRatioAbs * driveShare
            -tanh(wheel.omega * 0.45f) * engineDragCoeff
        } else 0f

        if (contact == null) {
            // Wheel is AIRBORNE: no ground normal force or traction.
            wheel.grounded = false
            wheel.normalForce = 0f
            wheel.longitudinalForce = 0f
            wheel.slipVelocity = 0f
            wheel.slipRatio = 0f

            // Electronic LSD anti-wheel-hop: when the OTHER wheel is still on the ground (brief bump hop),
            // prevent the momentarily unloaded wheel from overspeeding wildly before touchdown.
            // During full mid-air jumps (!otherWheelGrounded), wheels spin freely for natural mid-air pitch!
            var effectiveAirDriveTorque = wheelDriveTorque
            if (otherWheelGrounded && abs(wheelDriveTorque) > 1f) {
                val chassisFwdSpeed = vehicle.vx * cosT + vehicle.vy * sinT
                val airSlip = chassisFwdSpeed + wheel.omega * wheelRadius
                if (wheelDriveTorque * airSlip > 0f && abs(airSlip) > baseUpgradeSlipCap) {
                    val overshoot = abs(airSlip) - baseUpgradeSlipCap
                    val lsdDamp = (overshoot / wheelRadius) * wheelInertia * 24f
                    effectiveAirDriveTorque = -sign(airSlip) * lsdDamp
                }
            }

            // Apply caliper brake cleanly without sign flip
            var netWheelTorque = effectiveAirDriveTorque + engineBrakeTorque - wheel.omega * 0.14f
            if (brakingIntensity > 0.01f && abs(wheel.omega) > 0.01f) {
                val brakeT = maxBrakeTorquePerWheel * brakingIntensity
                val maxStopTorque = abs(wheel.omega) * wheelInertia / dt
                netWheelTorque -= sign(wheel.omega) * min(brakeT, maxStopTorque)
            }

            val alphaW = netWheelTorque * invWheelInertia
            val maxOmega = (maxSpeedRef * 1.65f) / wheelRadius
            val newOmega = (wheel.omega + alphaW * dt).coerceIn(-maxOmega, maxOmega)
            val actualAlphaW = (newOmega - prevWheelOmega) / dt
            wheel.omega = newOmega
            wheel.angle += wheel.omega * dt

            // Newton's 3rd law: flywheel reaction torque on chassis from wheel angular acceleration!
            chassisTorque -= wheelInertia * actualAlphaW * 1.35f

            wheel.vx = vMountX + strutDownX * wheel.travelVel
            wheel.vy = vMountY + strutDownY * wheel.travelVel

            return WheelSolveResult(chassisFx, chassisFy, chassisTorque, grounded = false, impactSpeed = 0f)
        }

        // Wheel is GROUNDED (against terrain or solid obstacle)
        wheel.grounded = true
        wheel.contactX = contact.pointX
        wheel.contactY = contact.pointY
        wheel.contactNormalX = contact.normalX
        wheel.contactNormalY = contact.normalY

        val nx = contact.normalX
        val ny = contact.normalY
        val tx = contact.tangentX
        val ty = contact.tangentY

        // Alignment of contact normal with chassis upward strut axis
        val nDotUp = nx * strutUpX + ny * strutUpY

        var normalForce: Float
        if (nDotUp > 0.24f) {
            // Normal drives wheel compression along the suspension strut
            val prevTravel = wheel.travel
            val requiredCompression = contact.penetration / nDotUp.coerceAtLeast(0.45f)
            val targetTravel = prevTravel - requiredCompression

            if (targetTravel >= 0f) {
                // Within suspension travel range!
                wheel.travel = targetTravel
                wheel.compression = (maxTravel - wheel.travel).coerceIn(0f, maxTravel)
                wheel.worldX = mountWorldX + strutDownX * wheel.travel
                wheel.worldY = mountWorldY + strutDownY * wheel.travel

                // Constrain wheel strut velocity so wheel tracks ground surface along normal
                val vMountDotN = vMountX * nx + vMountY * ny
                val vWheelBeforeN = vMountDotN - wheel.travelVel * nDotUp
                if (vWheelBeforeN < 0f) {
                    impactSpeed = max(impactSpeed, -vWheelBeforeN)
                    // Set travelVel so v_wheel · n == 0 -> travelVel = vMountDotN / nDotUp
                    wheel.travelVel = (vMountDotN / nDotUp.coerceAtLeast(0.45f)).coerceIn(-14f, 14f)
                }

                // Exact Hooke's law + progressive hydraulic bump stop + asymmetric bump/rebound damper
                val fSpring = computeSpringForce(wheel.compression)
                val fDamp = computeDamperForce(wheel.travelVel)
                val fStrut = (fSpring + fDamp).coerceAtLeast(0f)

                val sFx = strutUpX * fStrut
                val sFy = strutUpY * fStrut
                chassisFx += sFx
                chassisFy += sFy
                chassisTorque += rMountX * sFy - rMountY * sFx

                // Tire normal load against surface (suspension force projected onto normal + unsprung weight)
                normalForce = (fStrut * nDotUp + wheelMass * stage.gravity * ny).coerceAtLeast(0f)
            } else {
                // SUSPENSION BOTTOMED OUT! Hit hard travel stop and resolve excess penetration via rigid-body impulse!
                wheel.bottomedOut = true
                wheel.travel = 0f
                wheel.compression = maxTravel
                wheel.travelVel = 0f
                wheel.worldX = mountWorldX
                wheel.worldY = mountWorldY

                val overPen = (-targetTravel) * nDotUp
                val fStrutMax = computeSpringForce(maxTravel)
                val sFx = strutUpX * fStrutMax
                val sFy = strutUpY * fStrutMax
                chassisFx += sFx
                chassisFy += sFy
                chassisTorque += rMountX * sFy - rMountY * sFx

                // Impulse at tire contact point to halt penetration cleanly without teleportation
                val rcX = contact.pointX - vehicle.x
                val rcY = contact.pointY - vehicle.y
                val vContactX = vehicle.vx - vehicle.omega * rcY
                val vContactY = vehicle.vy + vehicle.omega * rcX
                val vRelN = vContactX * nx + vContactY * ny
                var impulseN = 0f
                if (vRelN < 0f) {
                    impactSpeed = max(impactSpeed, -vRelN)
                    val rCrossN = rcX * ny - rcY * nx
                    val invEffMass = invChassisMass + rCrossN * rCrossN * invChassisInertia
                    val restitution = if (vRelN < -2.0f) contact.material.restitution * 0.45f else 0f
                    impulseN = (-(1f + restitution) * vRelN / invEffMass).coerceAtLeast(0f)
                    vehicle.vx += nx * impulseN * invChassisMass
                    vehicle.vy += ny * impulseN * invChassisMass
                    vehicle.omega += rCrossN * impulseN * invChassisInertia
                }
                // Soft Baumgarte-style positional correction (slop + partial correction = zero jitter/teleport)
                val corr = max(0f, overPen - 0.006f) * 0.48f
                vehicle.x += nx * corr
                vehicle.y += ny * corr

                normalForce = (fStrutMax * nDotUp + wheelMass * stage.gravity * ny + impulseN / dt).coerceAtLeast(0f)
            }
        } else {
            // Steep obstacle face or inverted wheel collision: resolve via direct rigid-body normal impulse
            val rcX = contact.pointX - vehicle.x
            val rcY = contact.pointY - vehicle.y
            val vContactX = vehicle.vx - vehicle.omega * rcY
            val vContactY = vehicle.vy + vehicle.omega * rcX
            val vRelN = vContactX * nx + vContactY * ny
            var impulseN = 0f
            if (vRelN < 0f) {
                impactSpeed = max(impactSpeed, -vRelN)
                val rCrossN = rcX * ny - rcY * nx
                val invEffMass = invChassisMass + rCrossN * rCrossN * invChassisInertia
                val restitution = if (vRelN < -1.5f) contact.material.restitution else 0f
                impulseN = (-(1f + restitution) * vRelN / invEffMass).coerceAtLeast(0f)
                vehicle.vx += nx * impulseN * invChassisMass
                vehicle.vy += ny * impulseN * invChassisMass
                vehicle.omega += rCrossN * impulseN * invChassisInertia
            }
            val corr = max(0f, contact.penetration - 0.006f) * 0.45f
            vehicle.x += nx * corr
            vehicle.y += ny * corr
            normalForce = (impulseN / dt).coerceAtLeast(0f)
        }

        wheel.normalForce = normalForce
        wheel.vx = vMountX + strutDownX * wheel.travelVel
        wheel.vy = vMountY + strutDownY * wheel.travelVel

        // --- Tire Longitudinal Friction, Slip, Rolling Resistance & Wheel Rotational Integration ---
        val vWheelTan = wheel.vx * tx + wheel.vy * ty

        // Effective tire-surface friction coefficient mu
        val muSurface = contact.material.friction
        val winterBonus = if (hasWinterTires && muSurface < 0.85f) 1.32f else 1f
        val muEff = if (muSurface < 0.30f && !hasWinterTires) {
            // On sheer black ice without studded tires, rubber compound gains taper physically
            val iceGripMult = 1f + (tireGripMultiplier - 1f) * 0.40f
            (muSurface * iceGripMult).coerceAtLeast(0.05f)
        } else {
            (muSurface * tireGripMultiplier * winterBonus).coerceAtLeast(0.05f)
        }
        val maxTractionForce = normalForce * muEff

        // Rolling resistance torque resisting wheel spin
        val rollingTorque = -tanh(wheel.omega * 2.5f) * contact.material.rollingResistance * normalForce * wheelRadius

        // Closed-loop Electronic Traction Control (TCS):
        // Delivers 100% usable surface traction while preventing runaway wheelspin above maxControlledSlipVel.
        val frictionTorqueLimit = maxTractionForce * wheelRadius
        val surfaceSlipFactor = (0.45f / muSurface.coerceIn(0.12f, 1.0f)).coerceIn(0.65f, 2.50f)
        val maxControlledSlipVel = baseUpgradeSlipCap * surfaceSlipFactor
        val currentSlipVel = vWheelTan + wheel.omega * wheelRadius
        val drivingIntoSlip = wheelDriveTorque * currentSlipVel > 0f
        val absCurrentSlip = abs(currentSlipVel)

        val controlledDriveTorque = if (drivingIntoSlip && (abs(wheelDriveTorque) > frictionTorqueLimit || absCurrentSlip > maxControlledSlipVel)) {
            val slipProgress = (absCurrentSlip / maxControlledSlipVel.coerceAtLeast(0.15f)).coerceIn(0f, 3.0f)
            if (slipProgress >= 1.0f) {
                val overshoot = absCurrentSlip - maxControlledSlipVel
                val tcsBrakeTorque = (overshoot / wheelRadius) * wheelInertia * 32f
                val netAllowed = (frictionTorqueLimit - tcsBrakeTorque).coerceAtLeast(-frictionTorqueLimit * 0.65f)
                sign(wheelDriveTorque) * netAllowed
            } else {
                val excess = (abs(wheelDriveTorque) - frictionTorqueLimit).coerceAtLeast(0f)
                val allowRatio = (1f - slipProgress) * (1f - slipProgress)
                sign(wheelDriveTorque) * (min(abs(wheelDriveTorque), frictionTorqueLimit) + excess * allowRatio)
            }
        } else {
            wheelDriveTorque
        }

        // Combine drive, engine-braking, and rolling torques
        var appliedTorque = controlledDriveTorque + engineBrakeTorque + rollingTorque

        // Caliper brake torque resists current wheel rotation cleanly
        if (brakingIntensity > 0.01f) {
            val brakeT = maxBrakeTorquePerWheel * brakingIntensity
            if (abs(wheel.omega) > 0.05f) {
                val maxStopT = abs(wheel.omega) * wheelInertia / dt
                appliedTorque -= sign(wheel.omega) * min(brakeT, maxStopT)
            } else if (abs(vWheelTan) > 0.04f) {
                // Static brake hold on hills!
                appliedTorque += sign(vWheelTan) * min(brakeT, maxTractionForce * wheelRadius)
            }
        }

        // Predict free-spinning angular velocity under applied drivetrain/brake torque
        val omegaPred = wheel.omega + (appliedTorque * invWheelInertia) * dt
        val predictedSlipVel = vWheelTan + omegaPred * wheelRadius

        // Exact force needed to eliminate slip completely in one step (coupled chassis + wheel inertia)
        val invCombinedMass = invChassisMass + (wheelRadius * wheelRadius * invWheelInertia)
        val stickForce = -predictedSlipVel / (invCombinedMass * dt)

        // Smooth Pacejka-like regularized slip traction curve (tighter slip stiffness with higher upgrades)
        val vRef = (max(1.05f, abs(vWheelTan) * 0.06f) / slipStiffnessGain).coerceAtLeast(0.16f)
        val normSlip = -predictedSlipVel / vRef
        val pacejkaForce = maxTractionForce * tanh(normSlip * 1.55f)

        // Clamp magnitude by both stickForce (prevents timestep sign-overshoot) and maxTractionForce (friction cone!)
        val maxAllowedMag = min(maxTractionForce, abs(stickForce))
        val longitudinalForce = if (abs(pacejkaForce) <= maxAllowedMag) {
            pacejkaForce
        } else {
            sign(stickForce) * maxAllowedMag
        }

        // Integrate physical wheel angular velocity from BOTH drivetrain torque and ground reaction (+R * F_long)
        val maxOmega = (maxSpeedRef * 1.75f) / wheelRadius
        val newOmega = (omegaPred + (wheelRadius * longitudinalForce * invWheelInertia) * dt)
            .coerceIn(-maxOmega, maxOmega)
        val actualAlphaW = (newOmega - prevWheelOmega) / dt
        wheel.omega = newOmega
        wheel.angle += wheel.omega * dt

        // Record true post-step slip telemetry (non-zero when tires spin on ice or lock under hard braking!)
        val actualSlipVel = vWheelTan + wheel.omega * wheelRadius
        wheel.longitudinalForce = longitudinalForce
        wheel.slipVelocity = actualSlipVel
        wheel.slipRatio = abs(actualSlipVel) / max(1.0f, abs(vWheelTan))

        // Apply ground tangential force at tire contact patch -> produces natural acceleration AND weight transfer!
        val ftX = tx * longitudinalForce
        val ftY = ty * longitudinalForce
        val rcX = contact.pointX - vehicle.x
        val rcY = contact.pointY - vehicle.y
        chassisFx += ftX
        chassisFy += ftY
        // Anti-squat / anti-dive pitch lever improves smoothly with upgrades to prevent runaway wheelie flips
        chassisTorque += (rcX * ftY - rcY * ftX) * pitchLeverScale
        // Internal angular momentum conservation reaction from wheel spin-up
        chassisTorque -= wheelInertia * actualAlphaW * spinReactionScale

        return WheelSolveResult(
            chassisFx = chassisFx,
            chassisFy = chassisFy,
            chassisTorque = chassisTorque,
            grounded = true,
            impactSpeed = impactSpeed
        )
    }

    /**
     * Hooke's law linear spring + progressive hydraulic bump stop past 80% compression.
     */
    private fun computeSpringForce(compression: Float): Float {
        val c = compression.coerceIn(0f, maxTravel)
        var f = springK * c
        val bumpStart = maxTravel * 0.80f
        if (c > bumpStart) {
            val over = c - bumpStart
            val span = (maxTravel - bumpStart).coerceAtLeast(0.05f)
            f += springK * 3.2f * over * (1f + over / span)
        }
        return f
    }

    /**
     * Asymmetric digressive off-road shock damper:
     * Linear damping at low/medium shaft speeds for crisp body control, with high-speed blow-off
     * valving above the knee velocity so sharp bumps & rocks absorb smoothly without catapulting.
     */
    private fun computeDamperForce(travelVel: Float): Float {
        val kneeSpeed = 1.65f
        val absV = abs(travelVel)
        val effV = if (absV <= kneeSpeed) {
            absV
        } else {
            kneeSpeed + (absV - kneeSpeed) * 0.34f
        }
        return if (travelVel < 0f) {
            dampingBump * effV
        } else {
            -dampingRebound * effV
        }
    }

    /**
     * Bell-shaped engine torque curve peaking at mid-high RPM with soft redline taper.
     */
    private fun evaluateEngineTorqueCurve(rpmNorm: Float): Float {
        val clamped = rpmNorm.coerceIn(0f, 1.15f)
        val bell = 0.76f + 0.42f * sin((clamped * 0.86f * PI).toFloat())
        val redlineTaper = if (clamped > 0.94f) {
            (1f - (clamped - 0.94f) * 3.8f).coerceIn(0.18f, 1f)
        } else 1f
        return (bell * redlineTaper).coerceIn(0.20f, 1.22f)
    }

    /**
     * Updates 4-speed automatic gearbox with hysteresis and couples engine RPM to driven wheel angular velocity.
     */
    private fun updateTransmissionAndRpm(
        vehicle: VehicleRuntimeState,
        forwardSpeed: Float,
        drivenWheelOmegaForward: Float,
        dt: Float
    ) {
        val isReversing = vehicle.brakeSmoothed > 0.05f &&
            vehicle.throttleSmoothed < 0.05f &&
            forwardSpeed <= 0.45f &&
            drivenWheelOmegaForward <= 1.2f

        if (isReversing) {
            vehicle.currentGear = -1
        } else {
            if (vehicle.currentGear < 1) vehicle.currentGear = 1
            val currentRatio = FORWARD_GEAR_RATIOS[(vehicle.currentGear - 1).coerceIn(0, FORWARD_GEAR_RATIOS.lastIndex)]
            val wheelCoupledRpm = abs(drivenWheelOmegaForward) * currentRatio * FINAL_DRIVE_RATIO * 54f
            if (wheelCoupledRpm > 6500f && vehicle.currentGear < FORWARD_GEAR_RATIOS.size) {
                vehicle.currentGear++
            } else if (wheelCoupledRpm < 2850f && vehicle.currentGear > 1) {
                vehicle.currentGear--
            }
        }

        val activeRatio = if (vehicle.currentGear < 0) {
            abs(REVERSE_GEAR_RATIO)
        } else {
            FORWARD_GEAR_RATIOS[(vehicle.currentGear - 1).coerceIn(0, FORWARD_GEAR_RATIOS.lastIndex)]
        }

        val coupledRpm = IDLE_RPM + abs(drivenWheelOmegaForward) * activeRatio * FINAL_DRIVE_RATIO * 52f
        val clutchLoadFloor = IDLE_RPM + vehicle.throttleSmoothed * 2100f
        val targetRpm = max(coupledRpm, clutchLoadFloor).coerceIn(IDLE_RPM, REDLINE_RPM + 350f)

        vehicle.engineRpm += (targetRpm - vehicle.engineRpm) * (dt * 14f).coerceAtMost(1f)
        vehicle.rpmNormalized = ((vehicle.engineRpm - IDLE_RPM) / (REDLINE_RPM - IDLE_RPM)).coerceIn(0.06f, 1f)
    }

    private data class ChassisCollisionResult(
        val maxImpactSpeed: Float,
        val headImpact: Boolean,
        val headContactX: Float,
        val headContactY: Float,
        val headNormalX: Float,
        val headNormalY: Float
    )

    /**
     * Multi-point 2D rigid-body impulse solver for chassis hull + rollcage/roof + driver head
     * against both terrain and solid physical obstacles.
     */
    private fun resolveChassisHullCollisions(
        vehicle: VehicleRuntimeState,
        terrain: TerrainProfile
    ): ChassisCollisionResult {
        var maxImpact = 0f
        var anyChassisContact = false

        val cosT = cos(vehicle.theta)
        val sinT = sin(vehicle.theta)

        for (pt in chassisHull) {
            val wx = vehicle.x + pt.lx * cosT - pt.ly * sinT
            val wy = vehicle.y + pt.lx * sinT + pt.ly * cosT
            val contact = terrain.findPointContact(wx, wy, pt.radius) ?: continue

            anyChassisContact = true
            val nx = contact.normalX
            val ny = contact.normalY
            val tx = contact.tangentX
            val ty = contact.tangentY
            val rx = wx - vehicle.x
            val ry = wy - vehicle.y

            val vPtX = vehicle.vx - vehicle.omega * ry
            val vPtY = vehicle.vy + vehicle.omega * rx
            val vRelN = vPtX * nx + vPtY * ny

            var jn = 0f
            if (vRelN < 0f) {
                maxImpact = max(maxImpact, -vRelN)
                val rCrossN = rx * ny - ry * nx
                val denomN = invChassisMass + rCrossN * rCrossN * invChassisInertia
                val restitution = if (vRelN < -1.8f) contact.material.restitution else 0f
                jn = (-(1f + restitution) * vRelN / denomN).coerceAtLeast(0f)

                vehicle.vx += nx * jn * invChassisMass
                vehicle.vy += ny * jn * invChassisMass
                vehicle.omega += rCrossN * jn * invChassisInertia
            }

            // Coulomb chassis scrape friction impulse
            val vPtPostX = vehicle.vx - vehicle.omega * ry
            val vPtPostY = vehicle.vy + vehicle.omega * rx
            val vRelT = vPtPostX * tx + vPtPostY * ty
            val rCrossT = rx * ty - ry * tx
            val denomT = invChassisMass + rCrossT * rCrossT * invChassisInertia
            val chassisMu = (contact.material.friction * 0.55f).coerceIn(0.15f, 0.70f)
            val maxFrictionJ = max(jn, chassisMass * stage.gravity * FIXED_DT * 0.35f) * chassisMu
            val jt = (-vRelT / denomT).coerceIn(-maxFrictionJ, maxFrictionJ)

            vehicle.vx += tx * jt * invChassisMass
            vehicle.vy += ty * jt * invChassisMass
            vehicle.omega += rCrossT * jt * invChassisInertia

            // Slop-guarded positional resolution along outward surface normal (prevents penetration & jitter)
            val corr = max(0f, contact.penetration - 0.008f) * 0.44f
            vehicle.x += nx * corr
            vehicle.y += ny * corr
        }

        vehicle.chassisContacting = anyChassisContact

        // Driver head sensor check (triggers Rollcage Save or Driver Down when inverted/roof strikes ground)
        val hCos = cos(vehicle.theta)
        val hSin = sin(vehicle.theta)
        val headX = vehicle.x + driverHeadLocalX * hCos - driverHeadLocalY * hSin
        val headY = vehicle.y + driverHeadLocalX * hSin + driverHeadLocalY * hCos
        val headContact = terrain.findPointContact(headX, headY, pointRadius = 0.25f)

        var headImpact = false
        var hx = headX
        var hy = headY
        var hnx = 0f
        var hny = 1f

        if (headContact != null) {
            val nx = headContact.normalX
            val ny = headContact.normalY
            val rx = headX - vehicle.x
            val ry = headY - vehicle.y
            val vPtX = vehicle.vx - vehicle.omega * ry
            val vPtY = vehicle.vy + vehicle.omega * rx
            val vRelN = vPtX * nx + vPtY * ny

            if (vRelN < 0f) {
                val rCrossN = rx * ny - ry * nx
                val denomN = invChassisMass + rCrossN * rCrossN * invChassisInertia
                val jn = (-(1.15f) * vRelN / denomN).coerceAtLeast(0f)
                vehicle.vx += nx * jn * invChassisMass
                vehicle.vy += ny * jn * invChassisMass
                vehicle.omega += rCrossN * jn * invChassisInertia
            }
            val corr = max(0f, headContact.penetration - 0.006f) * 0.52f
            vehicle.x += nx * corr
            vehicle.y += ny * corr

            // Head impact counts as roof crash when chassis is substantially tilted/upside-down
            if (hCos < 0.08f) {
                headImpact = true
                hx = headContact.pointX
                hy = headContact.pointY
                hnx = nx
                hny = ny
            }
        }

        return ChassisCollisionResult(
            maxImpactSpeed = maxImpact,
            headImpact = headImpact,
            headContactX = hx,
            headContactY = hy,
            headNormalX = hnx,
            headNormalY = hny
        )
    }
}
