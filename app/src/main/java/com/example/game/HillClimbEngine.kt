package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.EconomyConfig
import com.example.data.GameCatalog
import com.example.data.StageSpec
import com.example.data.VehicleBodyStyle
import com.example.data.VehicleProgress
import com.example.data.VehicleSpec
import com.example.ui.theme.DriverHelmetColors
import com.example.ui.theme.FuelOrange
import com.example.ui.theme.GemCyan
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TurboBlue
import com.example.ui.theme.VehiclePaintColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class HillClimbEngine(
    val mode: RaceMode,
    val stage: StageSpec,
    val vehicleSpec: VehicleSpec,
    val vehicleProgress: VehicleProgress,
    val equippedPart: String,
    private val soundEngine: SoundEngine? = null,
    val terrain: TerrainProfile = TerrainGenerator(stage),
    private val randomSeed: Int = stage.id.hashCode()
) {
    val physicsSolver = VehiclePhysicsSolver(
        stage = stage,
        vehicleSpec = vehicleSpec,
        vehicleProgress = vehicleProgress,
        equippedPart = equippedPart
    )

    val vehicle = VehicleRuntimeState()
    val collectibles = mutableListOf<CollectibleItem>()
    val particles = mutableListOf<Particle>()
    val popups = mutableListOf<FloatingPopup>()
    val rivals = mutableListOf<RivalCarState>()

    private var rng = Random(randomSeed)

    private val hasMagnet = equippedPart == GameCatalog.PART_MAGNET
    private val hasTurboPart = equippedPart == GameCatalog.PART_TURBO
    private val hasRollcagePart = equippedPart == GameCatalog.PART_ROLLCAGE

    // Fixed-timestep accumulator for framerate-independent, deterministic 240Hz simulation
    private var physicsAccumulator = 0f

    // Camera state (world space)
    var cameraX: Float = 3.5f
        private set
    var cameraY: Float = 1.6f
        private set
    var cameraZoom: Float = 1.0f
        private set

    // Run telemetry
    var fuel: Float = 1f
        private set
    var maxDistanceMeters: Int = 0
        private set
    var coinsFromPickups: Long = 0L
        private set
    var coinsFromStunts: Long = 0L
        private set
    var flipsCount: Int = 0
        private set
    var raceTime: Float = 0f
        private set
    var finishReason: FinishReason = FinishReason.NONE
        private set
    var finished: Boolean = false
        private set

    private var generatedUntilX: Float = 0f
    private var nextCollectibleId = 1
    private var nextPopupId = 1
    private var airTime = 0f
    private var airRotationAccum = 0f
    private var wheelieTime = 0f
    private var outOfFuelTimer = 0f
    private var crashCooldown = 0f
    private var lastGroundContact = true
    private var gasHeldForTurbo = 0f
    private var finishedCupPosition = 1
    private var dustEmitTimer = 0f
    private var snowEmitTimer = 0f
    private var scrapeSparkTimer = 0f
    private var lowFuelBeepTimer = 0f
    private var lastBrakePressed = false

    init {
        reset()
    }

    fun reset() {
        rng = Random(randomSeed)
        physicsAccumulator = 0f

        val startX = 2.0f
        physicsSolver.initializeVehicle(vehicle, terrain, startX)
        vehicle.driverHeadTilt = 0f
        vehicle.driverHeadVel = 0f
        vehicle.driverDown = false
        vehicle.turboCharge = 0f
        vehicle.turboActiveTime = 0f
        vehicle.rollcageHitsLeft = when {
            hasRollcagePart -> 2
            vehicleSpec.bodyStyle == VehicleBodyStyle.DUNE_BUGGY -> 1
            else -> 0
        }

        cameraX = startX + 3.2f
        cameraY = vehicle.y + 0.8f
        cameraZoom = 1.0f

        fuel = 1f
        maxDistanceMeters = 0
        coinsFromPickups = 0L
        coinsFromStunts = 0L
        flipsCount = 0
        raceTime = 0f
        finishReason = FinishReason.NONE
        finished = false
        airTime = 0f
        airRotationAccum = 0f
        wheelieTime = 0f
        outOfFuelTimer = 0f
        crashCooldown = 0f
        lastGroundContact = true
        gasHeldForTurbo = 0f
        finishedCupPosition = 1
        dustEmitTimer = 0f
        snowEmitTimer = 0f
        scrapeSparkTimer = 0f
        lowFuelBeepTimer = 0f
        lastBrakePressed = false

        collectibles.clear()
        particles.clear()
        popups.clear()
        generatedUntilX = 0f
        nextCollectibleId = 1
        ensureTerrainAhead(startX)

        rivals.clear()
        if (mode == RaceMode.CUP) {
            spawnCupRivals(startX)
        }
    }

    private fun spawnCupRivals(startX: Float) {
        val rivalSpecs = listOf(
            Triple("Nitro Rex", GameCatalog.VEHICLE_DUNE_BUGGY, 0.96f),
            Triple("Icy Maya", GameCatalog.VEHICLE_SPORTS_CAR, 0.90f),
            Triple("Turbo Tom", GameCatalog.VEHICLE_MOTOCROSS, 0.84f)
        )
        val playerPowerScale = 1f + ((vehicleProgress.garagePower - 20) / 360f).coerceIn(0f, 0.35f)
        rivalSpecs.forEachIndexed { idx, (name, vehId, pacing) ->
            val spec = GameCatalog.vehicleById(vehId)
            val rx = startX - 0.6f * (idx + 1)
            val ry = terrain.heightAt(rx) + spec.wheelRadius + spec.chassisHeight * 0.42f
            rivals.add(
                RivalCarState(
                    name = name,
                    bodyStyle = spec.bodyStyle,
                    paintColor = VehiclePaintColors[(idx + 2) % VehiclePaintColors.size],
                    helmetColor = DriverHelmetColors[(idx + 1) % DriverHelmetColors.size],
                    wheelRadius = spec.wheelRadius,
                    wheelbase = spec.wheelbase,
                    chassisWidth = spec.chassisWidth,
                    chassisHeight = spec.chassisHeight,
                    x = rx,
                    y = ry,
                    vx = 0f,
                    vy = 0f,
                    theta = 0f,
                    baseSpeedFactor = pacing * playerPowerScale,
                    phaseOffset = idx * 1.9f
                )
            )
        }
    }

    private fun ensureTerrainAhead(refX: Float) {
        val targetX = refX + 180f
        if (targetX > generatedUntilX) {
            val from = max(12f, generatedUntilX)
            val chunk = terrain.generateCollectibles(from, targetX, nextCollectibleId)
            nextCollectibleId += chunk.size + 1
            collectibles.addAll(chunk)
            generatedUntilX = targetX
        }
        if (collectibles.size > 220) {
            collectibles.removeAll { it.x < refX - 40f || it.collected }
        }
    }

    /**
     * Advance simulation by frame delta seconds using a true fixed-timestep accumulator (240Hz).
     */
    fun step(
        frameDtSeconds: Float,
        gasPressed: Boolean,
        brakePressed: Boolean,
        tiltBackPressed: Boolean = false,
        tiltForwardPressed: Boolean = false
    ) {
        val clampedDt = frameDtSeconds.coerceIn(0f, 0.05f)
        if (clampedDt <= 0f) return

        physicsAccumulator = (physicsAccumulator + clampedDt).coerceAtMost(VehiclePhysicsSolver.FIXED_DT * 14f)

        var stepsExecuted = 0
        while (physicsAccumulator >= VehiclePhysicsSolver.FIXED_DT && stepsExecuted < 14) {
            stepFixedSubstep(
                dt = VehiclePhysicsSolver.FIXED_DT,
                gasPressed = gasPressed,
                brakePressed = brakePressed,
                tiltBackPressed = tiltBackPressed,
                tiltForwardPressed = tiltForwardPressed
            )
            physicsAccumulator -= VehiclePhysicsSolver.FIXED_DT
            stepsExecuted++
        }

        updateParticlesAndPopups(clampedDt)
        updateCamera(clampedDt)
        ensureTerrainAhead(vehicle.x)

        // Live audio updates: engine RPM loop & low-fuel warning pulse
        val engineRunning = !finished && fuel > 0f && !vehicle.driverDown
        soundEngine?.updateEngineLoop(
            rpmNormalized = vehicle.rpmNormalized,
            throttle = if (gasPressed && engineRunning) vehicle.throttleSmoothed else 0f,
            active = engineRunning
        )
        if (!finished && fuel in 0.001f..0.26f) {
            lowFuelBeepTimer += clampedDt
            if (lowFuelBeepTimer >= 1.15f) {
                lowFuelBeepTimer = 0f
                soundEngine?.playLowFuel()
            }
        } else {
            lowFuelBeepTimer = 0f
        }
    }

    /**
     * Advances exactly one fixed physics step (useful for deterministic headless verification).
     */
    fun stepFixed(
        gasPressed: Boolean,
        brakePressed: Boolean,
        tiltBackPressed: Boolean = false,
        tiltForwardPressed: Boolean = false
    ) {
        stepFixedSubstep(
            dt = VehiclePhysicsSolver.FIXED_DT,
            gasPressed = gasPressed,
            brakePressed = brakePressed,
            tiltBackPressed = tiltBackPressed,
            tiltForwardPressed = tiltForwardPressed
        )
        updateParticlesAndPopups(VehiclePhysicsSolver.FIXED_DT)
        updateCamera(VehiclePhysicsSolver.FIXED_DT)
    }

    private fun stepFixedSubstep(
        dt: Float,
        gasPressed: Boolean,
        brakePressed: Boolean,
        tiltBackPressed: Boolean,
        tiltForwardPressed: Boolean
    ) {
        if (!finished) {
            raceTime += dt
        }
        if (crashCooldown > 0f) crashCooldown = max(0f, crashCooldown - dt)
        if (scrapeSparkTimer > 0f) scrapeSparkTimer = max(0f, scrapeSparkTimer - dt)

        val powerAllowed = !finished && fuel > 0f && !vehicle.driverDown
        val riderControlAllowed = !finished && !vehicle.driverDown
        val effectiveGas = gasPressed && powerAllowed
        val effectiveBrake = brakePressed && powerAllowed
        if (effectiveBrake && !lastBrakePressed && abs(vehicle.vx) > 2.2f && (vehicle.rearWheel.grounded || vehicle.frontWheel.grounded)) {
            soundEngine?.playBrake()
        }
        lastBrakePressed = effectiveBrake

        // Fuel consumption
        if (!finished) {
            val drainRate = if (effectiveGas) 0.040f else 0.025f
            fuel = (fuel - drainRate * dt).coerceAtLeast(0f)
            if (fuel <= 0f) {
                outOfFuelTimer += dt
                if ((outOfFuelTimer >= 2.8f && abs(vehicle.vx) < 2.2f) || outOfFuelTimer >= 4.2f) {
                    triggerFinish(FinishReason.OUT_OF_FUEL)
                }
            } else {
                outOfFuelTimer = 0f
            }
        }

        // Overcharged Turbo charging & activation
        if (hasTurboPart && !finished) {
            if (effectiveGas && !effectiveBrake && (vehicle.rearWheel.grounded || vehicle.frontWheel.grounded)) {
                gasHeldForTurbo += dt
                vehicle.turboCharge = (gasHeldForTurbo / 2.2f).coerceIn(0f, 1f)
                if (gasHeldForTurbo >= 2.2f && vehicle.turboActiveTime <= 0f) {
                    vehicle.turboActiveTime = 1.45f
                    gasHeldForTurbo = 0f
                    soundEngine?.playTurbo()
                    spawnPopup("TURBO BOOST!", "", vehicle.x, vehicle.y + 1.8f, TurboBlue)
                }
            } else if (vehicle.turboActiveTime <= 0f) {
                gasHeldForTurbo = max(0f, gasHeldForTurbo - dt * 1.8f)
                vehicle.turboCharge = (gasHeldForTurbo / 2.2f).coerceIn(0f, 1f)
            }
            if (vehicle.turboActiveTime > 0f) {
                vehicle.turboActiveTime = max(0f, vehicle.turboActiveTime - dt)
                vehicle.turboCharge = (vehicle.turboActiveTime / 1.45f).coerceIn(0f, 1f)
            }
        }

        // Execute physically coherent 2D rigid-body + independent 2-wheel suspension + tire + collision substep
        val events = physicsSolver.stepSubstep(
            vehicle = vehicle,
            terrain = terrain,
            input = VehicleControlInput(
                gasPressed = gasPressed,
                brakePressed = brakePressed,
                tiltBackPressed = tiltBackPressed,
                tiltForwardPressed = tiltForwardPressed,
                powerAllowed = powerAllowed,
                riderControlAllowed = riderControlAllowed
            ),
            dt = dt
        )

        // React to chassis scrape or heavy landing impacts with sparks & SFX
        if (events.chassisImpactSpeed > 3.2f && scrapeSparkTimer <= 0f) {
            scrapeSparkTimer = 0.14f
            spawnSparkBurst(vehicle.x, vehicle.y - vehicleSpec.chassisHeight * 0.25f, 6)
            soundEngine?.playImpact((events.chassisImpactSpeed / 10f).coerceIn(0.35f, 1.0f))
        } else if (events.maxImpactSpeed > 5.8f) {
            soundEngine?.playImpact((events.maxImpactSpeed / 12f).coerceIn(0.30f, 0.90f))
        }

        // Handle driver roof / head collision with physical Rollcage bounce impulse or Driver Down
        if (events.headImpact && !finished && crashCooldown <= 0f) {
            if (vehicle.rollcageHitsLeft > 0) {
                vehicle.rollcageHitsLeft--
                crashCooldown = 0.85f
                // Physical bounce impulse along outward contact normal + gentle righting spin
                vehicle.vx += events.headNormalX * 2.4f
                vehicle.vy = max(vehicle.vy + events.headNormalY * 4.8f, 4.6f)
                val sinT = sin(vehicle.theta)
                vehicle.omega += if (sinT >= 0f) -3.8f else 3.8f
                soundEngine?.playRollcageHit()
                spawnSparkBurst(events.headContactX, events.headContactY + 0.15f, 14)
                spawnPopup("ROLLCAGE SAVED!", "${vehicle.rollcageHitsLeft} left", vehicle.x, vehicle.y + 1.6f, FuelOrange)
            } else {
                vehicle.driverDown = true
                spawnSparkBurst(events.headContactX, events.headContactY + 0.15f, 18)
                triggerFinish(FinishReason.DRIVER_DOWN)
            }
        }

        // Track distance record
        val currentMeters = max(0, (vehicle.x - 2f).toInt())
        if (currentMeters > maxDistanceMeters) {
            maxDistanceMeters = currentMeters
        }

        // Track stunts (Air Time, Flips, Wheelies)
        trackStunts(dt, events.groundedWheels)

        // Emit tire dust / wheel-spin roost / turbo flames / snow
        emitDrivingParticles(dt, effectiveGas, events.groundedWheels, events.peakSlipVelocity)

        // Collectibles (Coins & Fuel + Magnet)
        checkCollectibles(dt)

        // Update AI Rivals & Cup Finish
        if (mode == RaceMode.CUP) {
            stepRivals(dt)
            if (!finished && maxDistanceMeters >= stage.cupLengthMeters) {
                finishedCupPosition = computeCurrentCupPosition()
                triggerFinish(FinishReason.FINISHED)
            }
        }
    }

    private fun trackStunts(dt: Float, groundedWheels: Int) {
        if (finished) return
        if (groundedWheels == 0) {
            airTime += dt
            airRotationAccum += vehicle.omega * dt
            if (abs(airRotationAccum) >= 5.55f) {
                val isBackflip = airRotationAccum > 0f
                val flipCoins = EconomyConfig.FLIP_BONUS_COINS
                flipsCount++
                coinsFromStunts += flipCoins
                airRotationAccum = 0f
                soundEngine?.playFlip()
                spawnPopup(
                    if (isBackflip) "BACKFLIP!" else "FRONTFLIP!",
                    "+$flipCoins",
                    vehicle.x,
                    vehicle.y + 2.2f,
                    TrophyGold
                )
            }
            wheelieTime = 0f
            lastGroundContact = false
        } else {
            if (!lastGroundContact && airTime >= 1.25f) {
                val bonus = ((airTime * EconomyConfig.AIR_TIME_COINS_PER_SECOND).toLong() / 25L) * 25L
                val clampedBonus = bonus.coerceIn(
                    EconomyConfig.AIR_TIME_MIN_COINS,
                    EconomyConfig.AIR_TIME_MAX_COINS
                )
                coinsFromStunts += clampedBonus
                soundEngine?.playStuntBonus()
                spawnPopup("AIR TIME!", "+$clampedBonus", vehicle.x, vehicle.y + 1.8f, GemCyan)
            }
            airTime = 0f
            airRotationAccum = 0f
            lastGroundContact = true

            if (vehicle.rearWheel.grounded && !vehicle.frontWheel.grounded && vehicle.vx > 3.5f) {
                wheelieTime += dt
                if (wheelieTime >= 2.1f) {
                    wheelieTime = 0f
                    val wheelieCoins = EconomyConfig.WHEELIE_BONUS_COINS
                    coinsFromStunts += wheelieCoins
                    soundEngine?.playStuntBonus()
                    spawnPopup("WHEELIE!", "+$wheelieCoins", vehicle.x, vehicle.y + 1.7f, Color(0xFF76FF03))
                }
            } else {
                wheelieTime = max(0f, wheelieTime - dt * 2f)
            }
        }
    }

    private fun emitDrivingParticles(
        dt: Float,
        effectiveGas: Boolean,
        groundedWheels: Int,
        peakSlipVelocity: Float
    ) {
        dustEmitTimer += dt
        val emitInterval = if (peakSlipVelocity > 2.2f) 0.025f else 0.048f
        if (dustEmitTimer >= emitInterval) {
            dustEmitTimer = 0f
            val shouldKickRoost = groundedWheels > 0 && ((effectiveGas && abs(vehicle.vx) > 2.0f) || peakSlipVelocity > 1.8f)
            if (shouldKickRoost && particles.size < 120) {
                val wheel = if (vehicle.rearWheel.grounded && abs(vehicle.rearWheel.slipVelocity) >= abs(vehicle.frontWheel.slipVelocity)) {
                    vehicle.rearWheel
                } else if (vehicle.rearWheel.grounded) {
                    vehicle.rearWheel
                } else {
                    vehicle.frontWheel
                }
                val roostSpeed = (1.8f + peakSlipVelocity * 0.55f).coerceAtMost(8.5f)
                particles.add(
                    Particle(
                        x = wheel.contactX,
                        y = wheel.contactY + 0.08f,
                        vx = -vehicle.vx * 0.22f - roostSpeed * (0.5f + rng.nextFloat() * 0.5f),
                        vy = 1.2f + rng.nextFloat() * (1.8f + peakSlipVelocity * 0.35f),
                        life = 0f,
                        maxLife = 0.42f + rng.nextFloat() * 0.22f,
                        size = 0.13f + rng.nextFloat() * 0.14f,
                        color = stage.groundCrustColor,
                        kind = ParticleKind.DIRT
                    )
                )
            }
            if (vehicle.turboActiveTime > 0f && particles.size < 130) {
                val cosT = cos(vehicle.theta)
                val sinT = sin(vehicle.theta)
                val exX = vehicle.x - (vehicleSpec.chassisWidth * 0.52f) * cosT
                val exY = vehicle.y - (vehicleSpec.chassisWidth * 0.52f) * sinT
                particles.add(
                    Particle(
                        x = exX,
                        y = exY,
                        vx = vehicle.vx * 0.2f - cosT * (6f + rng.nextFloat() * 4f),
                        vy = vehicle.vy * 0.2f - sinT * 5f + (rng.nextFloat() - 0.5f) * 1.4f,
                        life = 0f,
                        maxLife = 0.24f,
                        size = 0.26f + rng.nextFloat() * 0.18f,
                        color = if (rng.nextBoolean()) TurboBlue else GemCyan,
                        kind = ParticleKind.TURBO_FLAME
                    )
                )
            }
        }

        if (stage.hasSnow) {
            snowEmitTimer += dt
            if (snowEmitTimer >= 0.06f && particles.size < 95) {
                snowEmitTimer = 0f
                particles.add(
                    Particle(
                        x = cameraX + (rng.nextFloat() - 0.35f) * 26f,
                        y = cameraY + 11f,
                        vx = -1.5f + rng.nextFloat() * 1f,
                        vy = -3.2f - rng.nextFloat() * 1.5f,
                        life = 0f,
                        maxLife = 3.2f,
                        size = 0.11f + rng.nextFloat() * 0.08f,
                        color = Color.White.copy(alpha = 0.85f),
                        kind = ParticleKind.SNOW
                    )
                )
            }
        }
    }

    private fun checkCollectibles(dt: Float) {
        if (finished) return
        val pickupRadius = vehicleSpec.chassisWidth * 0.55f + 0.65f
        val magnetRadius = if (hasMagnet) 7.5f else 0f

        for (item in collectibles) {
            if (item.collected) continue
            val dx = vehicle.x - item.x
            val dy = vehicle.y - item.y
            val dist = hypot(dx, dy)

            if (hasMagnet && item.type == CollectibleType.COIN && dist < magnetRadius && dist > 0.1f) {
                val pull = 16.5f * dt
                item.x += (dx / dist) * pull
                item.y += (dy / dist) * pull
            }

            if (dist <= pickupRadius) {
                item.collected = true
                when (item.type) {
                    CollectibleType.COIN -> {
                        coinsFromPickups += item.value.toLong()
                        soundEngine?.playCoin()
                        spawnCoinSparkles(item.x, item.y)
                        if (item.value >= EconomyConfig.COIN_VALUE_GOLD) {
                            spawnPopup("+${item.value}", "", item.x, item.y + 0.8f, TrophyGold)
                        }
                    }
                    CollectibleType.FUEL -> {
                        fuel = 1f
                        outOfFuelTimer = 0f
                        soundEngine?.playFuel()
                        spawnPopup("FUEL FULL!", "", item.x, item.y + 1.1f, RacingRed)
                    }
                }
            }
        }
    }

    private fun stepRivals(dt: Float) {
        val cupLen = stage.cupLengthMeters.toFloat()
        for (rival in rivals) {
            val slope = terrain.slopeAt(rival.x)
            val targetAngle = atan(slope)
            val wave = sin(raceTime * 1.4f + rival.phaseOffset) * 1.6f

            val gapToPlayer = vehicle.x - rival.x
            val rubberBand = (gapToPlayer * 0.08f).coerceIn(-2.2f, 2.8f)

            val desiredSpeed = if (rival.finished) {
                max(0f, rival.vx - 8f * dt)
            } else {
                val base = (15.5f * rival.baseSpeedFactor + wave + rubberBand)
                val slopePenalty = (1f - slope.coerceIn(-0.4f, 0.7f) * 0.35f)
                (base * slopePenalty).coerceIn(7.5f, max(7.5f, physicsSolver.maxSpeedRef * 1.06f))
            }

            rival.vx += (desiredSpeed - rival.vx) * (dt * 3.2f).coerceAtMost(1f)
            rival.x += rival.vx * dt

            val groundY = terrain.heightAt(rival.x) + rival.wheelRadius + rival.chassisHeight * 0.38f
            rival.vy -= stage.gravity * dt
            rival.y += rival.vy * dt
            if (rival.y <= groundY) {
                rival.y = groundY
                val upwardLaunch = slope * rival.vx
                rival.vy = max(0f, upwardLaunch * 0.65f)
                rival.theta += (targetAngle - rival.theta) * (dt * 12f).coerceAtMost(1f)
            } else {
                rival.theta += (0f - rival.theta) * (dt * 2f).coerceAtMost(1f)
            }
            rival.wheelAngle -= (rival.vx / rival.wheelRadius) * dt

            if (!rival.finished && (rival.x - 2f) >= cupLen) {
                rival.finished = true
                rival.finishTime = raceTime
            }
        }
    }

    private fun computeCurrentCupPosition(): Int {
        var pos = 1
        for (rival in rivals) {
            if (rival.finished || rival.x > vehicle.x) {
                pos++
            }
        }
        return pos.coerceIn(1, 4)
    }

    private fun triggerFinish(reason: FinishReason) {
        if (finished) return
        finished = true
        finishReason = reason
        when (reason) {
            FinishReason.FINISHED -> {
                if (mode == RaceMode.CUP && finishedCupPosition >= 4) {
                    soundEngine?.playDefeat()
                } else {
                    soundEngine?.playVictory()
                }
            }
            FinishReason.DRIVER_DOWN -> {
                soundEngine?.playRollover()
                soundEngine?.playDefeat()
            }
            FinishReason.OUT_OF_FUEL -> soundEngine?.playDefeat()
            else -> soundEngine?.stopEngineLoops()
        }
    }

    fun buildResultSummary(forcedQuit: Boolean = false): RaceResultSummary {
        val reason = if (forcedQuit && !finished) FinishReason.QUIT else finishReason
        val position = if (mode == RaceMode.CUP) {
            if (reason == FinishReason.FINISHED) finishedCupPosition else 4
        } else 0

        val cupBonus = if (mode == RaceMode.CUP && reason == FinishReason.FINISHED) {
            when (position) {
                1 -> stage.cupWinCoins
                2 -> (stage.cupWinCoins * EconomyConfig.CUP_SECOND_PLACE_RATIO).toLong()
                3 -> (stage.cupWinCoins * EconomyConfig.CUP_THIRD_PLACE_RATIO).toLong()
                else -> EconomyConfig.CUP_FOURTH_PLACE_COINS
            }
        } else 0L

        val distanceBonus = (maxDistanceMeters * EconomyConfig.DISTANCE_BONUS_PER_METER)
        val trophies = if (mode == RaceMode.CUP) {
            when {
                reason != FinishReason.FINISHED -> -15L
                position == 1 -> 100L
                position == 2 -> 55L
                position == 3 -> 20L
                else -> -10L
            }
        } else {
            (maxDistanceMeters / 40L).coerceAtMost(60L)
        }

        val totalCoins = coinsFromPickups + coinsFromStunts + cupBonus + distanceBonus
        return RaceResultSummary(
            mode = mode,
            stageId = stage.id,
            vehicleId = vehicleSpec.id,
            distanceMeters = maxDistanceMeters.toLong(),
            coinsFromPickups = coinsFromPickups + distanceBonus,
            coinsFromStunts = coinsFromStunts,
            coinsFromCupBonus = cupBonus,
            totalCoinsEarned = totalCoins,
            flipsCount = flipsCount.toLong(),
            cupPosition = position,
            trophiesDelta = trophies,
            finishReason = reason,
            raceTimeSeconds = raceTime
        )
    }

    fun hudSnapshot(): HudSnapshot {
        val cupLen = stage.cupLengthMeters.toFloat().coerceAtLeast(1f)
        val progress = ((vehicle.x - 2f) / cupLen).coerceIn(0f, 1f)
        val rivalDots = rivals.map { r ->
            r.paintColor to ((r.x - 2f) / cupLen).coerceIn(0f, 1f)
        }
        return HudSnapshot(
            fuel = fuel,
            distanceMeters = maxDistanceMeters,
            coinsCollected = coinsFromPickups + coinsFromStunts,
            flipsCount = flipsCount,
            speedKmh = (hypot(vehicle.vx, vehicle.vy) * 3.6f).toInt(),
            rpmNormalized = vehicle.rpmNormalized,
            turboCharge = vehicle.turboCharge,
            turboActive = vehicle.turboActiveTime > 0f,
            rollcageHitsLeft = vehicle.rollcageHitsLeft,
            cupPosition = if (mode == RaceMode.CUP) {
                if (finished && finishReason == FinishReason.FINISHED) finishedCupPosition else computeCurrentCupPosition()
            } else 0,
            cupProgress = progress,
            rivalProgresses = rivalDots,
            lowFuelWarning = fuel < 0.26f && !finished,
            outOfFuelCountdown = if (fuel <= 0f && !finished) (3.0f - outOfFuelTimer).coerceAtLeast(0f) else 0f,
            finished = finished,
            finishReason = finishReason,
            raceTimeSeconds = raceTime
        )
    }

    private fun updateParticlesAndPopups(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.life += dt
            if (p.life >= p.maxLife) {
                pIter.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                if (p.kind == ParticleKind.DIRT || p.kind == ParticleKind.SPARK) {
                    p.vy -= stage.gravity * 0.7f * dt
                }
            }
        }
        val popIter = popups.iterator()
        while (popIter.hasNext()) {
            val pop = popIter.next()
            pop.age += dt
            if (pop.age >= pop.duration) {
                popIter.remove()
            }
        }
    }

    private fun updateCamera(dt: Float) {
        val lookAhead = (vehicle.vx * 0.24f).coerceIn(-1.2f, 5.2f)
        val targetX = vehicle.x + 2.8f + lookAhead
        val targetY = vehicle.y + 1.15f
        cameraX += (targetX - cameraX) * (dt * 6.5f).coerceAtMost(1f)
        cameraY += (targetY - cameraY) * (dt * 5.0f).coerceAtMost(1f)

        val speedZoom = (1f - (abs(vehicle.vx) / 65f).coerceIn(0f, 0.22f))
        cameraZoom += (speedZoom - cameraZoom) * (dt * 2.5f).coerceAtMost(1f)
    }

    private fun spawnPopup(text: String, subText: String, x: Float, y: Float, color: Color) {
        popups.add(
            FloatingPopup(
                id = nextPopupId++,
                text = text,
                subText = subText,
                worldX = x,
                worldY = y,
                color = color
            )
        )
    }

    private fun spawnSparkBurst(x: Float, y: Float, count: Int) {
        repeat(count) {
            val ang = rng.nextFloat() * PI.toFloat()
            val spd = 3f + rng.nextFloat() * 6f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(ang) * spd * (if (rng.nextBoolean()) 1f else -1f),
                    vy = sin(ang) * spd + 1.5f,
                    life = 0f,
                    maxLife = 0.55f,
                    size = 0.16f,
                    color = if (rng.nextBoolean()) TrophyGold else Color.White,
                    kind = ParticleKind.SPARK
                )
            )
        }
    }

    private fun spawnCoinSparkles(x: Float, y: Float) {
        repeat(6) {
            val ang = rng.nextFloat() * 2f * PI.toFloat()
            val spd = 2f + rng.nextFloat() * 3f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(ang) * spd,
                    vy = sin(ang) * spd,
                    life = 0f,
                    maxLife = 0.35f,
                    size = 0.14f,
                    color = TrophyGold,
                    kind = ParticleKind.COIN_GLINT
                )
            )
        }
    }
}
