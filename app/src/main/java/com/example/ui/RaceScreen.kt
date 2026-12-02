package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.GameCatalog
import com.example.data.PlayerGameData
import com.example.game.FinishReason
import com.example.game.HillClimbEngine
import com.example.game.RaceMode
import com.example.game.RaceResultSummary
import com.example.game.SoundEngine
import com.example.game.render.GameSpriteAtlas
import com.example.game.render.drawHillClimbWorld
import com.example.game.render.rememberGameSpriteAtlas
import com.example.ui.theme.GarageCardBorder
import com.example.ui.theme.GarageDarkBg
import com.example.ui.theme.GarageSurface
import com.example.ui.theme.GemCyan
import com.example.ui.theme.RacingRed
import com.example.ui.theme.RacingRedDark
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TrophyGoldDark
import com.example.ui.theme.TurfGreen
import com.example.ui.theme.TurfGreenBright
import com.example.viewmodel.ActiveRaceSession
import java.util.Locale

@Composable
fun RaceScreen(
    session: ActiveRaceSession,
    gameData: PlayerGameData,
    onRaceFinished: (RaceResultSummary) -> Unit,
    onRestart: () -> Unit,
    onExitToGarage: () -> Unit
) {
    val stageSpec = remember(session.stageId) { GameCatalog.stageById(session.stageId) }
    val vehicleSpec = remember(session.vehicleId) { GameCatalog.vehicleById(session.vehicleId) }
    val vehicleProgress = remember(gameData, session.vehicleId) {
        gameData.progressForVehicle(session.vehicleId)
    }

    // Load lazy-cached sprite atlas covering all 28 sliced asset sheets
    val spriteAtlas = rememberGameSpriteAtlas()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val soundEngine = remember(context) { SoundEngine(context) }
    DisposableEffect(soundEngine) {
        onDispose { soundEngine.release() }
    }

    val engine = remember(session.sessionKey) {
        HillClimbEngine(
            mode = session.mode,
            stage = stageSpec,
            vehicleSpec = vehicleSpec,
            vehicleProgress = vehicleProgress,
            equippedPart = gameData.profile.equippedPart,
            soundEngine = soundEngine
        )
    }

    var isPaused by remember(session.sessionKey) { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(soundEngine.isMuted()) }
    var gasPressed by remember(session.sessionKey) { mutableStateOf(false) }
    var brakePressed by remember(session.sessionKey) { mutableStateOf(false) }
    var tiltBackPressed by remember(session.sessionKey) { mutableStateOf(false) }
    var tiltForwardPressed by remember(session.sessionKey) { mutableStateOf(false) }
    var frameTick by remember(session.sessionKey) { mutableLongStateOf(0L) }
    var animTime by remember(session.sessionKey) { mutableStateOf(0f) }
    var hud by remember(session.sessionKey) { mutableStateOf(engine.hudSnapshot()) }
    var resultSummary by remember(session.sessionKey) { mutableStateOf<RaceResultSummary?>(null) }

    BackHandler {
        soundEngine.playUiClick()
        if (resultSummary != null) {
            onExitToGarage()
        } else {
            isPaused = !isPaused
        }
    }

    LaunchedEffect(session.sessionKey) {
        soundEngine.playRaceMusic(stageSpec.id)
    }

    LaunchedEffect(isPaused, resultSummary != null) {
        if (resultSummary != null) {
            soundEngine.stopEngineLoops()
        } else if (isPaused) {
            soundEngine.pauseMusicAndEngine()
        } else {
            soundEngine.resumeMusicAndEngine()
        }
    }

    DisposableEffect(lifecycleOwner, soundEngine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> soundEngine.pauseMusicAndEngine()
                Lifecycle.Event.ON_RESUME -> {
                    if (!isPaused && resultSummary == null) {
                        soundEngine.resumeMusicAndEngine()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 60fps VSync-locked physics & render loop
    LaunchedEffect(session.sessionKey, isPaused) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L && !isPaused) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.045f)
                    animTime += dt
                    engine.step(
                        frameDtSeconds = dt,
                        gasPressed = gasPressed,
                        brakePressed = brakePressed,
                        tiltBackPressed = tiltBackPressed,
                        tiltForwardPressed = tiltForwardPressed
                    )
                    val snap = engine.hudSnapshot()
                    hud = snap
                    soundEngine.updateEngineLoop(
                        rpmNormalized = snap.rpmNormalized,
                        throttle = if (gasPressed) 1f else 0f,
                        active = !snap.finished && !isPaused
                    )
                    if (snap.finished && resultSummary == null) {
                        val summary = engine.buildResultSummary(forcedQuit = false)
                        resultSummary = summary
                        onRaceFinished(summary)
                    }
                }
                lastNanos = now
                frameTick = now
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "low_fuel")
    val lowFuelAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(350), RepeatMode.Reverse),
        label = "fuel_blink"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live 2D Textured Alpine Night Physics World Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ignored = frameTick
            if (ignored >= 0L) {
                drawHillClimbWorld(
                    engine = engine,
                    paintIndex = vehicleProgress.paintIndex.toInt(),
                    driverColorIndex = gameData.profile.driverColorIndex.toInt(),
                    driverHelmetIndex = gameData.profile.driverHelmetIndex.toInt(),
                    animTimeSeconds = animTime,
                    atlas = spriteAtlas
                )
            }
        }

        // 2. Tactical Industrial Top HUD (Timer/Score Left • Helmet Progress Center • Sound/Restart/Pause Right)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            TacticalTimerScorePanel(
                raceTimeSeconds = hud.raceTimeSeconds,
                points = hud.coinsCollected,
                isCupMode = session.mode == RaceMode.CUP,
                fuel = hud.fuel,
                lowFuelWarning = hud.lowFuelWarning,
                lowFuelAlpha = lowFuelAlpha,
                rollcageHitsLeft = hud.rollcageHitsLeft,
                modifier = Modifier.align(Alignment.TopStart)
            )

            Column(
                modifier = Modifier.align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TacticalTrackProgressBar(
                    mode = session.mode,
                    progress = hud.cupProgress,
                    distanceMeters = hud.distanceMeters,
                    cupPosition = hud.cupPosition,
                    rivalProgresses = hud.rivalProgresses,
                    driverHelmetIndex = gameData.profile.driverHelmetIndex.toInt()
                )
                if (hud.lowFuelWarning) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RacingRed.copy(alpha = lowFuelAlpha * 0.92f)
                    ) {
                        val warnText = if (hud.fuel <= 0f) {
                            "OUT OF FUEL! ${"%.1f".format(Locale.US, hud.outOfFuelCountdown)}s"
                        } else {
                            stringResource(R.string.low_fuel_warning)
                        }
                        Text(
                            text = warnText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TacticalSpriteSquareButton(
                    spriteRes = R.drawable.hud_btn_sound,
                    contentDescription = stringResource(R.string.sound_toggle_desc),
                    onClick = {
                        isMuted = soundEngine.toggleMute()
                        soundEngine.playUiClick()
                    },
                    tag = "race_mute_button",
                    dimmed = isMuted
                )
                TacticalSpriteSquareButton(
                    spriteRes = R.drawable.hud_btn_restart,
                    contentDescription = stringResource(R.string.restart_button_desc),
                    onClick = {
                        soundEngine.playUiClick()
                        onRestart()
                    },
                    tag = "race_quick_restart_button"
                )
                TacticalSpriteSquareButton(
                    spriteRes = R.drawable.hud_btn_pause,
                    contentDescription = stringResource(R.string.pause_button_desc),
                    onClick = {
                        soundEngine.playUiClick()
                        isPaused = true
                    },
                    tag = "race_pause_button"
                )
            }
        }

        // 3. Tactical Industrial Bottom Controls (Tilt Left • Open Speedometer Center • Brake+Gas Pedals Right)
        if (resultSummary == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Bottom-Left: Dual circular Tilt Back & Tilt Forward buttons
                Row(
                    modifier = Modifier.align(Alignment.BottomStart),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    TacticalTiltButton(
                        isForward = false,
                        pressed = tiltBackPressed,
                        onPressedChange = { tiltBackPressed = it },
                        contentDescription = stringResource(R.string.tilt_back_desc),
                        tag = "tilt_back_button"
                    )
                    TacticalTiltButton(
                        isForward = true,
                        pressed = tiltForwardPressed,
                        onPressedChange = { tiltForwardPressed = it },
                        contentDescription = stringResource(R.string.tilt_forward_desc),
                        tag = "tilt_forward_button"
                    )
                }

                // Bottom-Center: Open-bottom circular riveted speedometer
                TacticalSpeedometerDial(
                    speedKmh = hud.speedKmh,
                    rpmNormalized = hud.rpmNormalized,
                    turboCharge = hud.turboCharge,
                    turboActive = hud.turboActive,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Bottom-Right: Side-by-side vertical Brake (ribbed) & Gas (tall slotted) foot pedals
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    TacticalFootPedal(
                        isGas = false,
                        pressed = brakePressed,
                        onPressedChange = { brakePressed = it },
                        contentDescription = stringResource(R.string.pedal_brake),
                        tag = "pedal_brake"
                    )
                    TacticalFootPedal(
                        isGas = true,
                        pressed = gasPressed,
                        onPressedChange = { gasPressed = it },
                        contentDescription = stringResource(R.string.pedal_gas),
                        tag = "pedal_gas"
                    )
                }
            }
        }

        // 4. Landscape-Compact Pause Overlay
        if (isPaused && resultSummary == null) {
            PauseOverlay(
                stageName = stageSpec.name,
                distanceMeters = hud.distanceMeters,
                onResume = {
                    soundEngine.playUiClick()
                    isPaused = false
                },
                onRestart = {
                    soundEngine.playUiClick()
                    onRestart()
                },
                onQuit = {
                    soundEngine.playUiClick()
                    if (hud.distanceMeters > 15) {
                        onRaceFinished(engine.buildResultSummary(forcedQuit = true))
                    }
                    onExitToGarage()
                }
            )
        }

        // 5. Landscape-Compact Post-Race Results Overlay
        resultSummary?.let { summary ->
            RaceResultOverlay(
                summary = summary,
                stageName = stageSpec.name,
                onRaceAgain = {
                    soundEngine.playUiClick()
                    onRestart()
                },
                onGarage = {
                    soundEngine.playUiClick()
                    onExitToGarage()
                }
            )
        }
    }
}

@Composable
private fun PauseOverlay(
    stageName: String,
    distanceMeters: Int,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onQuit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8080F18))
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(20.dp),
            color = GarageSurface,
            border = BorderStroke(2.dp, TrophyGold.copy(alpha = 0.75f))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("PAUSED", style = MaterialTheme.typography.headlineLarge, color = TrophyGold)
                Text("$stageName • ${distanceMeters}m", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArcadeButton(
                        text = stringResource(R.string.action_resume),
                        onClick = onResume,
                        topColor = TurfGreenBright,
                        bottomColor = TurfGreen,
                        icon = Icons.Filled.PlayArrow,
                        modifier = Modifier.weight(1f),
                        tag = "pause_resume_button"
                    )
                    ArcadeButton(
                        text = stringResource(R.string.action_restart),
                        onClick = onRestart,
                        topColor = TrophyGold,
                        bottomColor = TrophyGoldDark,
                        icon = Icons.Filled.Replay,
                        modifier = Modifier.weight(1f),
                        tag = "pause_restart_button"
                    )
                }
                ArcadeButton(
                    text = stringResource(R.string.action_garage),
                    onClick = onQuit,
                    topColor = RacingRed,
                    bottomColor = RacingRedDark,
                    icon = Icons.Filled.Garage,
                    modifier = Modifier.fillMaxWidth(),
                    tag = "pause_garage_button"
                )
            }
        }
    }
}

@Composable
private fun RaceResultOverlay(
    summary: RaceResultSummary,
    stageName: String,
    onRaceAgain: () -> Unit,
    onGarage: () -> Unit
) {
    val bannerTitle = when {
        summary.mode == RaceMode.CUP && summary.finishReason == FinishReason.FINISHED -> {
            when (summary.cupPosition) {
                1 -> "1ST PLACE VICTORY!"
                2 -> "2ND PLACE PODIUM!"
                3 -> "3RD PLACE PODIUM!"
                else -> "4TH PLACE"
            }
        }
        else -> summary.finishReason.headline
    }
    val bannerColor = when {
        summary.mode == RaceMode.CUP && summary.cupPosition == 1 -> TrophyGold
        summary.finishReason == FinishReason.FINISHED -> TurfGreenBright
        else -> RacingRed
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC0070D16))
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 580.dp),
            shape = RoundedCornerShape(20.dp),
            color = GarageSurface,
            border = BorderStroke(2.dp, bannerColor)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val badgeRes = when {
                            summary.finishReason == FinishReason.DRIVER_DOWN -> R.drawable.driver_pose_6
                            summary.mode == RaceMode.CUP && summary.finishReason == FinishReason.FINISHED ->
                                GameSpriteAtlas.podiumTrophyRes(summary.cupPosition)
                            summary.finishReason == FinishReason.FINISHED -> R.drawable.item_trophy_gold
                            else -> R.drawable.driver_pose_5
                        }
                        Image(
                            painter = painterResource(badgeRes),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(bannerTitle, style = MaterialTheme.typography.headlineMedium, color = bannerColor)
                            Text(
                                text = "$stageName • ${summary.distanceMeters}m • ${"%.1f".format(Locale.US, summary.raceTimeSeconds)}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GarageDarkBg,
                        border = BorderStroke(1.5.dp, TrophyGold)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(R.drawable.item_coin_glow),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("EARNED", style = MaterialTheme.typography.labelSmall, color = TrophyGold)
                                Text("+${summary.totalCoinsEarned}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GarageDarkBg,
                    border = BorderStroke(1.dp, GarageCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResultStatRow("Distance & Pickups", "+${summary.coinsFromPickups} coins", Color.White)
                        ResultStatRow("Stunts & Flips (${summary.flipsCount})", "+${summary.coinsFromStunts} coins", GemCyan)
                        if (summary.coinsFromCupBonus > 0L) {
                            ResultStatRow("Cup Podium Bonus", "+${summary.coinsFromCupBonus} coins", TrophyGold)
                        }
                        val trophySign = if (summary.trophiesDelta >= 0) "+" else ""
                        ResultStatRow(
                            "Ranked Trophies",
                            "$trophySign${summary.trophiesDelta}",
                            if (summary.trophiesDelta >= 0) TurfGreenBright else RacingRed
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ArcadeButton(
                        text = stringResource(R.string.action_garage),
                        onClick = onGarage,
                        topColor = Color(0xFF475569),
                        bottomColor = Color(0xFF1E293B),
                        icon = Icons.Filled.Garage,
                        modifier = Modifier.weight(1f),
                        tag = "result_garage_button"
                    )
                    ArcadeButton(
                        text = stringResource(R.string.action_restart),
                        onClick = onRaceAgain,
                        topColor = TrophyGold,
                        bottomColor = TrophyGoldDark,
                        icon = Icons.Filled.Replay,
                        modifier = Modifier.weight(1f),
                        tag = "result_restart_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultStatRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
    }
}
