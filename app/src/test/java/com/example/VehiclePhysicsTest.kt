package com.example

import com.example.data.GameCatalog
import com.example.data.VehicleProgress
import com.example.game.FinishReason
import com.example.game.HillClimbEngine
import com.example.game.RaceMode
import com.example.game.SurfaceMaterial
import com.example.game.TerrainObstacle
import com.example.game.TerrainProfile
import com.example.game.VehiclePhysicsSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Deterministic verification suite covering all 13 core 2D side-view vehicle physics scenarios
 * plus solid obstacle collisions and simulation determinism.
 */
class VehiclePhysicsTest {

    private class CustomTerrain(
        private val heightFn: (Float) -> Float,
        private val material: SurfaceMaterial = SurfaceMaterial("tarmac", friction = 1.05f, rollingResistance = 0.02f, restitution = 0.12f),
        private val obstacles: List<TerrainObstacle> = emptyList()
    ) : TerrainProfile {
        override fun heightAt(x: Float): Float = heightFn(x)
        override fun materialAt(x: Float): SurfaceMaterial = material
        override fun obstaclesInRange(minX: Float, maxX: Float): List<TerrainObstacle> =
            obstacles.filter { it.x in (minX - 2f)..(maxX + 2f) }
    }

    private fun createEngine(
        terrain: TerrainProfile,
        vehicleId: String = GameCatalog.VEHICLE_HILL_CLIMBER,
        stageId: String = GameCatalog.STAGE_COUNTRYSIDE,
        equippedPart: String = GameCatalog.PART_NONE,
        upgradeLevel: Long = 5L
    ): HillClimbEngine {
        val stage = GameCatalog.stageById(stageId)
        val spec = GameCatalog.vehicleById(vehicleId)
        val progress = VehicleProgress(
            vehicleId = vehicleId,
            unlocked = true,
            engineLevel = upgradeLevel,
            gripLevel = upgradeLevel,
            suspensionLevel = upgradeLevel,
            drivetrainLevel = upgradeLevel
        )
        return HillClimbEngine(
            mode = RaceMode.ADVENTURE,
            stage = stage,
            vehicleSpec = spec,
            vehicleProgress = progress,
            equippedPart = equippedPart,
            soundEngine = null,
            terrain = terrain,
            randomSeed = 42
        )
    }

    private fun runSeconds(
        engine: HillClimbEngine,
        seconds: Float,
        gas: Boolean = false,
        brake: Boolean = false,
        tiltBack: Boolean = false,
        tiltForward: Boolean = false,
        onStep: (() -> Unit)? = null
    ) {
        val steps = (seconds / VehiclePhysicsSolver.FIXED_DT).toInt()
        repeat(steps) {
            engine.stepFixed(
                gasPressed = gas,
                brakePressed = brake,
                tiltBackPressed = tiltBack,
                tiltForwardPressed = tiltForward
            )
            onStep?.invoke()
        }
    }

    @Test
    fun scenario01_drivingOnFlatTerrain() {
        val flat = CustomTerrain({ 0f })
        val engine = createEngine(flat)

        // Let vehicle settle on flat ground
        runSeconds(engine, 0.5f)
        assertTrue("Both wheels grounded at rest", engine.vehicle.rearWheel.grounded && engine.vehicle.frontWheel.grounded)
        assertTrue("Static sag within realistic travel range", engine.vehicle.rearWheel.compression in 0.05f..0.42f)

        // Accelerate with full gas for 3.5 seconds
        var maxGearReached = 1
        runSeconds(engine, 3.5f, gas = true) {
            maxGearReached = max(maxGearReached, engine.vehicle.currentGear)
        }
        val cruiseSpeed = engine.vehicle.vx
        assertTrue("Vehicle accelerated cleanly on flat road (vx=$cruiseSpeed)", cruiseSpeed > 14f)
        assertTrue("Automatic gearbox shifted up (gear=$maxGearReached)", maxGearReached >= 2)
        // Physical rolling coherence: wheel angular velocity matches linear speed on high-grip flat road
        val expectedOmega = -cruiseSpeed / engine.vehicle.rearWheel.radius
        val wheelTrackingError = abs(engine.vehicle.rearWheel.omega - expectedOmega)
        assertTrue("Wheel omega tracks linear motion physically (err=$wheelTrackingError)", wheelTrackingError < 4.5f)

        // Release throttle -> engine braking + rolling resistance decelerates vehicle naturally
        runSeconds(engine, 1.5f, gas = false, brake = false)
        assertTrue("Engine braking slows vehicle (after=${engine.vehicle.vx}, before=$cruiseSpeed)", engine.vehicle.vx < cruiseSpeed - 1.2f)

        // Apply brake -> decelerates strongly toward stop
        val beforeBrake = engine.vehicle.vx
        runSeconds(engine, 1.2f, brake = true)
        assertTrue("Braking reduces speed decisively (after=${engine.vehicle.vx}, before=$beforeBrake)", engine.vehicle.vx < beforeBrake - 6f)
    }

    @Test
    fun scenario02_climbingSteepHill() {
        val flatEngine = createEngine(CustomTerrain({ 0f }))
        // Smooth transition into a 22-degree (~40% grade) steep uphill slope
        val steepHill = CustomTerrain({ x ->
            if (x <= 10f) 0f
            else {
                val d = x - 10f
                val blend = (d / 6f).coerceIn(0f, 1f)
                val slope = 0.40f * blend
                if (d < 6f) 0.40f * (d * d) / 12f else 0.40f * 3f + 0.40f * (d - 6f)
            }
        })
        val hillEngine = createEngine(steepHill)

        runSeconds(flatEngine, 4.5f, gas = true)
        runSeconds(hillEngine, 4.5f, gas = true)

        assertTrue("Vehicle climbed steep hill significantly (y=${hillEngine.vehicle.y})", hillEngine.vehicle.y > 4.0f)
        assertTrue("Steep hill reduces speed vs flat (hill=${hillEngine.vehicle.vx}, flat=${flatEngine.vehicle.vx})",
            hillEngine.vehicle.vx < flatEngine.vehicle.vx)
        assertFalse("Vehicle did not crash on steep climb", hillEngine.finished)
    }

    @Test
    fun scenario03_descendingSteepHill() {
        // Steep downhill (-36% grade) after x = 5m
        val downhill = CustomTerrain({ x ->
            if (x <= 5f) 0f else -0.36f * (x - 5f)
        })
        val engine = createEngine(downhill)
        engine.vehicle.x = 12f
        engine.vehicle.y = downhill.heightAt(12f) + 1.1f
        engine.vehicle.vx = 2.0f
        engine.physicsSolver.syncWheelWorldKinematics(engine.vehicle)

        // Coast downhill with NO throttle -> gravity accelerates vehicle
        runSeconds(engine, 2.2f, gas = false, brake = false)
        val coastDownSpeed = engine.vehicle.vx
        assertTrue("Gravity accelerates vehicle downhill (vx=$coastDownSpeed)", coastDownSpeed > 7.5f)

        // Brake downhill -> speed reduces and front suspension compresses under weight transfer!
        var maxFrontDiff = -10f
        runSeconds(engine, 1.0f, gas = false, brake = true) {
            if (engine.vehicle.frontWheel.grounded && engine.vehicle.rearWheel.grounded) {
                val diff = engine.vehicle.frontWheel.compression - engine.vehicle.rearWheel.compression
                maxFrontDiff = max(maxFrontDiff, diff)
            }
        }
        assertTrue("Braking downhill slows vehicle (after=${engine.vehicle.vx}, before=$coastDownSpeed)",
            engine.vehicle.vx < coastDownSpeed - 2.0f)
        assertTrue("Braking downhill transfers weight onto front suspension (diff=$maxFrontDiff)", maxFrontDiff > 0.02f)
    }

    @Test
    fun scenario04_drivingOverSmallBumps() {
        val smallBumps = CustomTerrain({ x ->
            if (x <= 8f) 0f else sin((x - 8f) * 1.9f) * 0.14f
        })
        val engine = createEngine(smallBumps)

        var maxIndependentDelta = 0f
        var maxAbsTheta = 0f
        runSeconds(engine, 3.5f, gas = true) {
            val delta = abs(engine.vehicle.frontWheel.compression - engine.vehicle.rearWheel.compression)
            maxIndependentDelta = max(maxIndependentDelta, delta)
            maxAbsTheta = max(maxAbsTheta, abs(engine.vehicle.theta))
        }

        assertTrue("Front & rear suspensions react independently (delta=$maxIndependentDelta)", maxIndependentDelta > 0.04f)
        assertTrue("Chassis remains composed over small bumps (maxTheta=$maxAbsTheta)", maxAbsTheta < 0.55f)
        assertTrue("Vehicle covered distance cleanly (x=${engine.vehicle.x})", engine.vehicle.x > 25f)
    }

    @Test
    fun scenario05_drivingOverLargeBumps() {
        val largeBumps = CustomTerrain({ x ->
            if (x <= 12f) 0f else if (x < 48f) sin((x - 12f) * 0.72f) * 0.58f else 0f
        })
        val engine = createEngine(largeBumps)

        var maxCompressionSeen = 0f
        var minGroundClearance = Float.POSITIVE_INFINITY
        runSeconds(engine, 4.5f, gas = true) {
            maxCompressionSeen = max(maxCompressionSeen, max(engine.vehicle.rearWheel.compression, engine.vehicle.frontWheel.compression))
            val clearance = engine.vehicle.y - largeBumps.heightAt(engine.vehicle.x)
            minGroundClearance = kotlin.math.min(minGroundClearance, clearance)
        }

        assertTrue("Large bumps deeply compress suspension (maxComp=$maxCompressionSeen)",
            maxCompressionSeen > engine.physicsSolver.maxTravel * 0.65f)
        assertTrue("Chassis never clips/tunnels below terrain (minClearance=$minGroundClearance)",
            minGroundClearance > 0.15f)
        assertFalse("Vehicle stays intact over large bumps", engine.finished)
    }

    @Test
    fun scenario06_jumpingOffRamp() {
        // Launch ramp up to x = 22m, then deep valley drop-off
        val ramp = CustomTerrain({ x ->
            when {
                x < 10f -> 0f
                x <= 22f -> (x - 10f) * 0.36f
                else -> -8.0f
            }
        })
        val engine = createEngine(ramp)

        var becameAirborne = false
        var takeoffVx = 0f
        var midAirVx = 0f
        var airborneSteps = 0

        runSeconds(engine, 3.6f, gas = true) {
            val airborne = !engine.vehicle.rearWheel.grounded && !engine.vehicle.frontWheel.grounded
            if (airborne && engine.vehicle.x > 22.5f) {
                if (!becameAirborne) {
                    becameAirborne = true
                    takeoffVx = engine.vehicle.vx
                }
                airborneSteps++
                if (airborneSteps == 120) { // 0.5 seconds into jump
                    midAirVx = engine.vehicle.vx
                }
            }
        }

        assertTrue("Vehicle cleanly launched airborne off ramp", becameAirborne && airborneSteps >= 120)
        assertTrue("Horizontal momentum preserved in flight (takeoff=$takeoffVx, midAir=$midAirVx)",
            midAirVx > takeoffVx * 0.80f && midAirVx > 5f)
    }

    @Test
    fun scenario07_rotatingInMidAir() {
        val deepFloor = CustomTerrain({ -80f })

        // Part A: Angular momentum conservation with no input
        val coastEngine = createEngine(deepFloor, vehicleId = GameCatalog.VEHICLE_MOTOCROSS)
        coastEngine.vehicle.y = 50f
        coastEngine.vehicle.theta = 0f
        coastEngine.vehicle.omega = 2.5f
        coastEngine.physicsSolver.syncWheelWorldKinematics(coastEngine.vehicle)
        runSeconds(coastEngine, 0.5f, gas = false, brake = false)
        assertTrue("Angular momentum preserved in air (omega=${coastEngine.vehicle.omega})",
            coastEngine.vehicle.omega > 2.0f)
        assertTrue("Chassis rotated naturally without snapping back (theta=${coastEngine.vehicle.theta})",
            coastEngine.vehicle.theta > 1.0f)

        // Part B: Gas / Tilt-Back pitches nose UP (+CCW)
        val backEngine = createEngine(deepFloor, vehicleId = GameCatalog.VEHICLE_MOTOCROSS)
        backEngine.vehicle.y = 50f
        backEngine.vehicle.omega = 0f
        backEngine.physicsSolver.syncWheelWorldKinematics(backEngine.vehicle)
        runSeconds(backEngine, 0.45f, gas = true, tiltBack = true)
        assertTrue("Throttle/Tilt-Back rotates nose up (omega=${backEngine.vehicle.omega})",
            backEngine.vehicle.omega > 1.5f && backEngine.vehicle.theta > 0.3f)

        // Part C: Brake / Tilt-Forward pitches nose DOWN (-CW)
        val fwdEngine = createEngine(deepFloor, vehicleId = GameCatalog.VEHICLE_MOTOCROSS)
        fwdEngine.vehicle.y = 50f
        fwdEngine.vehicle.omega = 0f
        fwdEngine.physicsSolver.syncWheelWorldKinematics(fwdEngine.vehicle)
        runSeconds(fwdEngine, 0.45f, brake = true, tiltForward = true)
        assertTrue("Brake/Tilt-Forward rotates nose down (omega=${fwdEngine.vehicle.omega})",
            fwdEngine.vehicle.omega < -1.5f && fwdEngine.vehicle.theta < -0.3f)
    }

    @Test
    fun scenario08_landingOnBothWheels() {
        val flat = CustomTerrain({ 0f })
        val engine = createEngine(flat)
        engine.vehicle.y = 3.2f
        engine.vehicle.vy = -1.0f
        engine.vehicle.theta = 0f
        engine.vehicle.rearWheel.travel = engine.physicsSolver.maxTravel
        engine.vehicle.frontWheel.travel = engine.physicsSolver.maxTravel
        engine.physicsSolver.syncWheelWorldKinematics(engine.vehicle)

        var maxRearComp = 0f
        var maxFrontComp = 0f
        var minY = Float.POSITIVE_INFINITY
        runSeconds(engine, 2.0f) {
            maxRearComp = max(maxRearComp, engine.vehicle.rearWheel.compression)
            maxFrontComp = max(maxFrontComp, engine.vehicle.frontWheel.compression)
            minY = kotlin.math.min(minY, engine.vehicle.y)
        }

        assertTrue("Both wheels compressed strongly on landing (r=$maxRearComp, f=$maxFrontComp)",
            maxRearComp > engine.physicsSolver.maxTravel * 0.65f && maxFrontComp > engine.physicsSolver.maxTravel * 0.65f)
        assertTrue("No terrain penetration during hard landing (minY=$minY)", minY > 0.45f)
        assertTrue("Settled stably after landing (vy=${engine.vehicle.vy})", abs(engine.vehicle.vy) < 0.25f)
        assertTrue("Both wheels grounded after settling", engine.vehicle.rearWheel.grounded && engine.vehicle.frontWheel.grounded)
    }

    @Test
    fun scenario09_landingOnOneWheel() {
        val flat = CustomTerrain({ 0f })
        val engine = createEngine(flat)
        engine.vehicle.y = 2.8f
        engine.vehicle.theta = 0.45f // ~26 deg nose-up so rear wheel hits first
        engine.vehicle.omega = 0f
        engine.vehicle.rearWheel.travel = engine.physicsSolver.maxTravel
        engine.vehicle.frontWheel.travel = engine.physicsSolver.maxTravel
        engine.physicsSolver.syncWheelWorldKinematics(engine.vehicle)

        var sawRearOnlyContact = false
        var minOmegaAfterImpact = 0f
        runSeconds(engine, 2.2f) {
            if (engine.vehicle.rearWheel.grounded && !engine.vehicle.frontWheel.grounded) {
                sawRearOnlyContact = true
            }
            if (sawRearOnlyContact) {
                minOmegaAfterImpact = kotlin.math.min(minOmegaAfterImpact, engine.vehicle.omega)
            }
        }

        assertTrue("Rear wheel contacted ground before front wheel", sawRearOnlyContact)
        assertTrue("One-wheel impact naturally pitched nose downward (minOmega=$minOmegaAfterImpact)", minOmegaAfterImpact < -0.5f)
        assertTrue("Vehicle settled onto both wheels cleanly (theta=${engine.vehicle.theta})",
            engine.vehicle.rearWheel.grounded && engine.vehicle.frontWheel.grounded && abs(engine.vehicle.theta) < 0.15f)
    }

    @Test
    fun scenario10_landingOnChassis() {
        val flat = CustomTerrain({ 0f })
        val engine = createEngine(flat, vehicleId = GameCatalog.VEHICLE_HILL_CLIMBER, equippedPart = GameCatalog.PART_NONE)
        // Drop inverted onto roof/chassis
        engine.vehicle.y = 2.4f
        engine.vehicle.theta = PI.toFloat()
        engine.vehicle.omega = 0f
        engine.physicsSolver.syncWheelWorldKinematics(engine.vehicle)

        var minChassisY = Float.POSITIVE_INFINITY
        runSeconds(engine, 1.6f) {
            minChassisY = kotlin.math.min(minChassisY, engine.vehicle.y)
        }

        assertTrue("Rigid-body chassis collision prevented ground sinking (minY=$minChassisY)", minChassisY > 0.15f)
        assertEquals("Inverted roof crash triggers DRIVER_DOWN without rollcage", FinishReason.DRIVER_DOWN, engine.finishReason)
    }

    @Test
    fun scenario11_suspensionCompressionAndRebound() {
        val flat = CustomTerrain({ 0f })
        val engine = createEngine(flat)
        engine.vehicle.y = 2.4f
        engine.vehicle.theta = 0f
        engine.vehicle.rearWheel.travel = engine.physicsSolver.maxTravel
        engine.vehicle.frontWheel.travel = engine.physicsSolver.maxTravel
        engine.physicsSolver.syncWheelWorldKinematics(engine.vehicle)

        var peakCompression = 0f
        var postPeakMinCompression = Float.POSITIVE_INFINITY
        var reachedPeak = false
        var elapsed = 0f

        runSeconds(engine, 2.6f) {
            elapsed += VehiclePhysicsSolver.FIXED_DT
            val comp = engine.vehicle.rearWheel.compression
            if (elapsed < 0.9f && comp > peakCompression) {
                peakCompression = comp
                reachedPeak = true
            } else if (reachedPeak && elapsed in 0.6f..1.4f) {
                postPeakMinCompression = kotlin.math.min(postPeakMinCompression, comp)
            }
        }

        val finalCompression = engine.vehicle.rearWheel.compression
        assertTrue("Initial drop created clear compression peak ($peakCompression)", peakCompression > 0.30f)
        assertTrue("Suspension rebounded noticeably after peak (reboundMin=$postPeakMinCompression < peak=$peakCompression)",
            postPeakMinCompression < peakCompression - 0.08f)
        assertTrue("Damping settled vehicle cleanly (finalVy=${engine.vehicle.vy}, finalComp=$finalCompression)",
            abs(engine.vehicle.vy) < 0.08f && abs(engine.vehicle.rearWheel.travelVel) < 0.08f)
    }

    @Test
    fun scenario12_wheelSpinOnSlipperyTerrain() {
        val iceMat = SurfaceMaterial("black_ice", friction = 0.20f, rollingResistance = 0.01f, restitution = 0.12f)
        val tarmacMat = SurfaceMaterial("tarmac", friction = 1.15f, rollingResistance = 0.02f, restitution = 0.12f)

        val iceEngine = createEngine(CustomTerrain({ 0f }, material = iceMat), vehicleId = GameCatalog.VEHICLE_SPORTS_CAR)
        val tarmacEngine = createEngine(CustomTerrain({ 0f }, material = tarmacMat), vehicleId = GameCatalog.VEHICLE_SPORTS_CAR)

        var peakIceSlip = 0f
        runSeconds(iceEngine, 1.5f, gas = true) {
            val slip = max(abs(iceEngine.vehicle.rearWheel.slipVelocity), abs(iceEngine.vehicle.frontWheel.slipVelocity))
            peakIceSlip = max(peakIceSlip, slip)
        }
        runSeconds(tarmacEngine, 1.5f, gas = true)

        assertTrue("Tires genuinely spin on slippery ice (peakIceSlip=$peakIceSlip m/s)", peakIceSlip > 2.2f)
        assertTrue("Acceleration is significantly lower on ice (${iceEngine.vehicle.vx}) vs tarmac (${tarmacEngine.vehicle.vx})",
            iceEngine.vehicle.vx < tarmacEngine.vehicle.vx * 0.72f)
    }

    @Test
    fun scenario13_flippingAndRecovering() {
        // Part A: Full 360-degree mid-air backflip with Motocross
        val highDrop = CustomTerrain({ -120f })
        val stuntEngine = createEngine(
            terrain = highDrop,
            vehicleId = GameCatalog.VEHICLE_MOTOCROSS,
            stageId = GameCatalog.STAGE_MOON
        )
        stuntEngine.vehicle.y = 30f
        stuntEngine.physicsSolver.syncWheelWorldKinematics(stuntEngine.vehicle)

        runSeconds(stuntEngine, 2.2f, gas = true, tiltBack = true)
        assertTrue("Motocross completed full 360 backflip (theta=${stuntEngine.vehicle.theta}, flips=${stuntEngine.flipsCount})",
            stuntEngine.vehicle.theta >= (2.0 * PI).toFloat() && stuntEngine.flipsCount >= 1)

        // Part B: Recovery from inverted impact using Dune Buggy Rollcage + player tilt input
        val flat = CustomTerrain({ 0f })
        val recoveryEngine = createEngine(flat, vehicleId = GameCatalog.VEHICLE_DUNE_BUGGY)
        assertEquals("Dune Buggy starts with 1 rollcage hit", 1, recoveryEngine.vehicle.rollcageHitsLeft)
        recoveryEngine.vehicle.y = 1.9f
        recoveryEngine.vehicle.theta = 2.75f // Nearly upside down
        recoveryEngine.physicsSolver.syncWheelWorldKinematics(recoveryEngine.vehicle)

        runSeconds(recoveryEngine, 2.4f, gas = true, tiltBack = true)
        assertFalse("Rollcage saved driver and prevented game over", recoveryEngine.finished)
        assertEquals("Rollcage absorbed roof impact", 0, recoveryEngine.vehicle.rollcageHitsLeft)
    }

    @Test
    fun scenario14_solidObstacleCollisionAndDeterminism() {
        val boulder = TerrainObstacle(id = 1, x = 14f, y = 0.05f, radius = 0.34f)
        val obstacleTrack = CustomTerrain({ 0f }, obstacles = listOf(boulder))

        val engA = createEngine(obstacleTrack)
        val engB = createEngine(obstacleTrack)

        var climbedOverBoulder = false
        runSeconds(engA, 2.8f, gas = true) {
            if (engA.vehicle.x > 16f) climbedOverBoulder = true
        }
        runSeconds(engB, 2.8f, gas = true)

        assertTrue("Vehicle physically rode over solid boulder without tunneling", climbedOverBoulder)
        assertEquals("Deterministic X position", engA.vehicle.x, engB.vehicle.x, 1e-5f)
        assertEquals("Deterministic Y position", engA.vehicle.y, engB.vehicle.y, 1e-5f)
        assertEquals("Deterministic pitch angle", engA.vehicle.theta, engB.vehicle.theta, 1e-5f)
        assertEquals("Deterministic wheel angle", engA.vehicle.rearWheel.angle, engB.vehicle.rearWheel.angle, 1e-5f)
    }

    private data class SlipTelemetry(
        val avgSlipVel: Float,
        val peakSlipVel: Float,
        val rolledOver: Boolean
    )

    private fun measureVehicleSlip(
        vehicleId: String,
        eng: Long,
        grip: Long,
        susp: Long,
        drive: Long
    ): SlipTelemetry {
        val track = CustomTerrain(
            heightFn = { x ->
                if (x <= 6f) 0f else sin((x - 6f) * 0.16f) * 0.65f + (x - 6f) * 0.04f
            },
            material = SurfaceMaterial("slick_snow_dirt", friction = 0.45f, rollingResistance = 0.02f, restitution = 0.10f)
        )
        val stage = GameCatalog.stageById(GameCatalog.STAGE_WINTER)
        val spec = GameCatalog.vehicleById(vehicleId)
        val progress = VehicleProgress(
            vehicleId = vehicleId,
            unlocked = true,
            engineLevel = eng,
            gripLevel = grip,
            suspensionLevel = susp,
            drivetrainLevel = drive
        )
        val engine = HillClimbEngine(
            mode = RaceMode.ADVENTURE,
            stage = stage,
            vehicleSpec = spec,
            vehicleProgress = progress,
            equippedPart = GameCatalog.PART_NONE,
            soundEngine = null,
            terrain = track,
            randomSeed = 7
        )

        var sumSlip = 0.0
        var samples = 0
        var peakSlip = 0f
        runSeconds(engine, 2.2f, gas = true) {
            val groundedRear = engine.vehicle.rearWheel.grounded
            val groundedFront = engine.vehicle.frontWheel.grounded
            if (groundedRear || groundedFront) {
                val rSlip = if (groundedRear) abs(engine.vehicle.rearWheel.slipVelocity) else 0f
                val fSlip = if (groundedFront) abs(engine.vehicle.frontWheel.slipVelocity) else 0f
                val stepSlip = max(rSlip, fSlip)
                sumSlip += stepSlip
                samples++
                peakSlip = max(peakSlip, stepSlip)
            }
        }
        val avgSlip = if (samples > 0) (sumSlip / samples).toFloat() else 0f
        return SlipTelemetry(
            avgSlipVel = avgSlip,
            peakSlipVel = peakSlip,
            rolledOver = engine.finishReason == FinishReason.DRIVER_DOWN
        )
    }

    @Test
    fun scenario15_upgradesStrictlyReduceSlipAcrossAllVehicles() {
        val tolerance = 0.03f
        val sb = StringBuilder()
        sb.appendLine("\n=== STAGE 4 SLIP TABLE (Avg Slip Velocity m/s, Levels 0..10) ===")

        for (spec in GameCatalog.vehicles) {
            val allSlips = mutableListOf<Float>()
            val engSlips = mutableListOf<Float>()
            val gripSlips = mutableListOf<Float>()
            val suspSlips = mutableListOf<Float>()
            val driveSlips = mutableListOf<Float>()

            for (lvl in 0L..10L) {
                val allRes = measureVehicleSlip(spec.id, lvl, lvl, lvl, lvl)
                val engRes = measureVehicleSlip(spec.id, lvl, 0L, 0L, 0L)
                val gripRes = measureVehicleSlip(spec.id, 0L, lvl, 0L, 0L)
                val suspRes = measureVehicleSlip(spec.id, 0L, 0L, lvl, 0L)
                val driveRes = measureVehicleSlip(spec.id, 0L, 0L, 0L, lvl)

                assertFalse("${spec.name} All Lv$lvl must not flip/roll over", allRes.rolledOver)
                assertFalse("${spec.name} Engine Lv$lvl must not flip/roll over", engRes.rolledOver)
                assertFalse("${spec.name} Grip Lv$lvl must not flip/roll over", gripRes.rolledOver)
                assertFalse("${spec.name} Susp Lv$lvl must not flip/roll over", suspRes.rolledOver)
                assertFalse("${spec.name} Drive Lv$lvl must not flip/roll over", driveRes.rolledOver)

                allSlips.add(allRes.avgSlipVel)
                engSlips.add(engRes.avgSlipVel)
                gripSlips.add(gripRes.avgSlipVel)
                suspSlips.add(suspRes.avgSlipVel)
                driveSlips.add(driveRes.avgSlipVel)
            }

            fun verifyDecreasing(label: String, values: List<Float>) {
                for (i in 1 until values.size) {
                    assertTrue(
                        "${spec.name} [$label] slip increased from Lv${i - 1} (${values[i - 1]}) to Lv$i (${values[i]})",
                        values[i] <= values[i - 1] + tolerance
                    )
                }
                assertTrue(
                    "${spec.name} [$label] Lv10 (${values.last()}) must be strictly less slippery than Lv0 (${values.first()})",
                    values.last() < values.first() * 0.90f
                )
            }

            verifyDecreasing("ALL", allSlips)
            verifyDecreasing("ENGINE", engSlips)
            verifyDecreasing("GRIP", gripSlips)
            verifyDecreasing("SUSP", suspSlips)
            verifyDecreasing("DRIVE", driveSlips)

            sb.appendLine("${spec.name} | ALL  : " + allSlips.mapIndexed { i, v -> "L$i=%.2f".format(v) }.joinToString(" "))
            sb.appendLine("${spec.name} | ENG  : " + engSlips.mapIndexed { i, v -> "L$i=%.2f".format(v) }.joinToString(" "))
            sb.appendLine("${spec.name} | GRIP : " + gripSlips.mapIndexed { i, v -> "L$i=%.2f".format(v) }.joinToString(" "))
            sb.appendLine("${spec.name} | SUSP : " + suspSlips.mapIndexed { i, v -> "L$i=%.2f".format(v) }.joinToString(" "))
            sb.appendLine("${spec.name} | DRIVE: " + driveSlips.mapIndexed { i, v -> "L$i=%.2f".format(v) }.joinToString(" "))
        }
        println(sb.toString())
    }

    @Test
    fun scenario16_economyAndMissingAudioSafety() {
        // Exponential upgrade curve strictly increases with widening step increments
        var prevCost = 0L
        var prevDelta = 0L
        for (lvl in 1L..19L) {
            val cost = GameCatalog.upgradeCost(lvl)
            assertTrue("Upgrade cost Lv$lvl ($cost) > previous ($prevCost)", cost > prevCost)
            if (lvl >= 3L) {
                val delta = cost - prevCost
                assertTrue("Exponential step delta Lv$lvl ($delta) >= previous delta ($prevDelta)", delta >= prevDelta)
                prevDelta = delta
            }
            prevCost = cost
        }
        // SoundEngine without context or audio files must never throw
        val sound = com.example.game.SoundEngine(null)
        sound.playMusic(com.example.game.AudioCue.BGM_MENU)
        sound.playMusic(com.example.game.AudioCue.BGM_GARAGE)
        sound.playRaceMusic(GameCatalog.STAGE_WINTER)
        sound.updateEngineLoop(0.8f, throttle = 1f, active = true)
        sound.playBrake()
        sound.playImpact(0.7f)
        sound.playRollover()
        sound.playCoin()
        sound.playPurchase()
        sound.playUpgrade()
        sound.playVehicleUnlock()
        sound.playUiClick()
        sound.release()
    }
}
