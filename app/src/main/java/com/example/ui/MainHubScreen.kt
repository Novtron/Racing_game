package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ChestReward
import com.example.data.EconomyConfig
import com.example.data.GameCatalog
import com.example.data.PlayerGameData
import com.example.game.AudioCue
import com.example.game.RaceMode
import com.example.game.SoundEngine
import com.example.game.render.GameSpriteAtlas
import com.example.ui.theme.GarageCardBorder
import com.example.ui.theme.GarageDarkBg
import com.example.ui.theme.GarageSurface
import com.example.ui.theme.GarageSurfaceElevated
import com.example.ui.theme.GemCyan
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TurfGreen
import com.example.ui.theme.TurfGreenBright
import com.example.viewmodel.GameUiState
import com.example.viewmodel.GameViewModel
import com.example.viewmodel.HubTab
import java.util.Locale

@Composable
fun MainHubScreen(
    viewModel: GameViewModel,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.gameState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedStageId by viewModel.selectedStageId.collectAsStateWithLifecycle()
    val activeRace by viewModel.activeRace.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val chestReward by viewModel.chestReward.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hubSound = remember(context) { SoundEngine(context) }
    DisposableEffect(hubSound) {
        onDispose { hubSound.release() }
    }

    DisposableEffect(lifecycleOwner, hubSound, activeRace != null) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> hubSound.pauseMusicAndEngine()
                Lifecycle.Event.ON_RESUME -> {
                    if (activeRace == null) {
                        hubSound.resumeMusicAndEngine()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(activeRace != null, selectedTab) {
        if (activeRace != null) {
            hubSound.stopMusic()
        } else {
            val cue = if (selectedTab == HubTab.GARAGE) AudioCue.BGM_GARAGE else AudioCue.BGM_MENU
            hubSound.playMusic(cue)
        }
    }

    LaunchedEffect(chestReward) {
        if (chestReward != null) {
            hubSound.playChestOpen()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    when (val state = uiState) {
        GameUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(GarageDarkBg),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = TrophyGold)
                    Spacer(Modifier.height(14.dp))
                    Text("Loading your Garage...", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
        }

        is GameUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(GarageDarkBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = GarageSurface,
                    border = BorderStroke(1.5.dp, RacingRed)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Sync Interrupted", style = MaterialTheme.typography.headlineMedium, color = RacingRed)
                        Text(
                            state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        ArcadeButton(
                            text = "RETRY",
                            onClick = { viewModel.initializeProfile() },
                            topColor = TurfGreenBright,
                            bottomColor = TurfGreen,
                            tag = "error_retry_button"
                        )
                    }
                }
            }
        }

        is GameUiState.Ready -> {
            val raceSession = activeRace
            if (raceSession != null) {
                RaceScreen(
                    session = raceSession,
                    gameData = state.data,
                    onRaceFinished = { summary -> viewModel.onRaceFinished(summary) },
                    onRestart = { viewModel.restartActiveRace() },
                    onExitToGarage = { viewModel.exitRace() }
                )
            } else {
                AdaptiveHubScaffold(
                    gameData = state.data,
                    selectedTab = selectedTab,
                    selectedStageId = selectedStageId,
                    isBusy = isBusy,
                    snackbarHostState = snackbarHostState,
                    onSelectTab = { tab ->
                        hubSound.playUiClick()
                        viewModel.selectTab(tab)
                    },
                    onSelectStage = { stageId ->
                        hubSound.playUiClick()
                        viewModel.selectStage(stageId)
                    },
                    onStartRace = { mode, stageId ->
                        hubSound.playUiClick()
                        viewModel.startRace(mode, stageId)
                    },
                    onOpenChest = {
                        hubSound.playUiClick()
                        viewModel.openChest()
                    },
                    onSelectVehicle = { vehicleId ->
                        hubSound.playUiClick()
                        viewModel.selectVehicle(vehicleId)
                    },
                    onUnlockVehicle = { spec ->
                        if (state.data.profile.coins >= spec.unlockCost) {
                            hubSound.playVehicleUnlock()
                        } else {
                            hubSound.playUiClick()
                        }
                        viewModel.unlockVehicle(spec)
                    },
                    onUpgradeStat = { vehicleId, stat ->
                        val veh = state.data.progressForVehicle(vehicleId)
                        val lvl = when (stat) {
                            com.example.data.UpgradeStat.ENGINE -> veh.engineLevel
                            com.example.data.UpgradeStat.GRIP -> veh.gripLevel
                            com.example.data.UpgradeStat.SUSPENSION -> veh.suspensionLevel
                            com.example.data.UpgradeStat.DRIVETRAIN -> veh.drivetrainLevel
                        }
                        if (lvl < EconomyConfig.MAX_UPGRADE_LEVEL && state.data.profile.coins >= GameCatalog.upgradeCost(lvl)) {
                            hubSound.playUpgrade()
                        } else {
                            hubSound.playUiClick()
                        }
                        viewModel.upgradeStat(vehicleId, stat)
                    },
                    onSetVehiclePaint = { vehicleId, paintIdx ->
                        hubSound.playUiClick()
                        viewModel.setVehiclePaint(vehicleId, paintIdx)
                    },
                    onSetDriverStyle = { colorIdx, helmetIdx ->
                        hubSound.playUiClick()
                        viewModel.setDriverStyle(colorIdx, helmetIdx)
                    },
                    onUnlockOrEquipPart = { part ->
                        val unlocked = part.id == GameCatalog.PART_NONE ||
                            state.data.profile.unlockedParts.contains(part.id)
                        when {
                            unlocked -> hubSound.playUiClick()
                            state.data.profile.coins >= part.cost -> hubSound.playPurchase()
                            else -> hubSound.playUiClick()
                        }
                        viewModel.unlockOrEquipPart(part)
                    },
                    onSignOut = {
                        hubSound.playUiClick()
                        onSignOut()
                    }
                )
            }
        }
    }

    chestReward?.let { reward ->
        ChestRewardDialog(
            reward = reward,
            onDismiss = {
                hubSound.playUiClick()
                viewModel.dismissChestReward()
            }
        )
    }
}

@Composable
private fun AdaptiveHubScaffold(
    gameData: PlayerGameData,
    selectedTab: HubTab,
    selectedStageId: String,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (HubTab) -> Unit,
    onSelectStage: (String) -> Unit,
    onStartRace: (RaceMode, String) -> Unit,
    onOpenChest: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onUnlockVehicle: (com.example.data.VehicleSpec) -> Unit,
    onUpgradeStat: (String, com.example.data.UpgradeStat) -> Unit,
    onSetVehiclePaint: (String, Int) -> Unit,
    onSetDriverStyle: (Int, Int) -> Unit,
    onUnlockOrEquipPart: (com.example.data.TuningPartSpec) -> Unit,
    onSignOut: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(GarageDarkBg)
    ) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = GarageDarkBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                HubTopResourceBar(gameData = gameData)
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = GarageSurface,
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    ) {
                        HubTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color(0xFF1A1400),
                                    selectedTextColor = TrophyGold,
                                    indicatorColor = TrophyGold,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = GarageSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.displayCutout)
                    ) {
                        Spacer(Modifier.height(12.dp))
                        HubTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { onSelectTab(tab) },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color(0xFF1A1400),
                                    selectedTextColor = TrophyGold,
                                    indicatorColor = TrophyGold,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        HubTab.CUPS -> CupsTab(
                            gameData = gameData,
                            selectedStageId = selectedStageId,
                            isBusy = isBusy,
                            onSelectStage = onSelectStage,
                            onStartCupRace = { stageId -> onStartRace(RaceMode.CUP, stageId) },
                            onOpenChest = onOpenChest,
                            onGoToGarage = { onSelectTab(HubTab.GARAGE) }
                        )
                        HubTab.ADVENTURE -> AdventureTab(
                            gameData = gameData,
                            onStartAdventure = { stageId -> onStartRace(RaceMode.ADVENTURE, stageId) }
                        )
                        HubTab.GARAGE -> GarageTab(
                            gameData = gameData,
                            isBusy = isBusy,
                            onSelectVehicle = onSelectVehicle,
                            onUnlockVehicle = onUnlockVehicle,
                            onUpgradeStat = onUpgradeStat,
                            onSetVehiclePaint = onSetVehiclePaint,
                            onSetDriverStyle = onSetDriverStyle,
                            onUnlockOrEquipPart = onUnlockOrEquipPart
                        )
                        HubTab.RECORDS -> RecordsTab(
                            gameData = gameData,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTopResourceBar(gameData: PlayerGameData) {
    val profile = gameData.profile
    val rank = GameCatalog.rankForTrophies(profile.trophies)
    Surface(
        color = GarageSurface,
        border = BorderStroke(1.dp, GarageCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Driver Rank Pill
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GarageSurfaceElevated,
                border = BorderStroke(1.5.dp, rank.badgeColor)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(GameSpriteAtlas.rankMedalRes(profile.trophies)),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(rank.title, style = MaterialTheme.typography.labelMedium, color = rank.badgeColor)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.item_trophy_gold),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("${profile.trophies}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            // Currencies
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CurrencyPill(
                    icon = Icons.Filled.MonetizationOn,
                    iconTint = TrophyGold,
                    valueText = formatCompact(profile.coins)
                )
                CurrencyPill(
                    icon = Icons.Filled.Diamond,
                    iconTint = GemCyan,
                    valueText = "${profile.gems}"
                )
            }
        }
    }
}

@Composable
private fun ChestRewardDialog(
    reward: ChestReward,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GarageSurface,
        titleContentColor = TrophyGold,
        icon = {
            Image(
                painter = painterResource(R.drawable.item_chest_open),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(64.dp)
            )
        },
        title = {
            Text("TREASURE CHEST OPENED!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(
                        painter = painterResource(R.drawable.item_coin_glow),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(26.dp)
                    )
                    Text("+${reward.coins} Coins", style = MaterialTheme.typography.titleLarge, color = TrophyGold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(
                        painter = painterResource(R.drawable.item_gem),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(22.dp)
                    )
                    Text("+${reward.gems} Gems", style = MaterialTheme.typography.titleMedium, color = GemCyan)
                }
                if (reward.unlockedPartName != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GarageDarkBg,
                        border = BorderStroke(1.5.dp, TurfGreenBright)
                    ) {
                        Text(
                            text = "NEW TUNING PART: ${reward.unlockedPartName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TurfGreenBright,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            ArcadeButton(
                text = "AWESOME!",
                onClick = onDismiss,
                topColor = TurfGreenBright,
                bottomColor = TurfGreen,
                modifier = Modifier.fillMaxWidth(),
                tag = "chest_dialog_ok"
            )
        }
    )
}

private fun tabIcon(tab: HubTab): ImageVector = when (tab) {
    HubTab.CUPS -> Icons.Filled.Flag
    HubTab.ADVENTURE -> Icons.Filled.Terrain
    HubTab.GARAGE -> Icons.Filled.Build
    HubTab.RECORDS -> Icons.Filled.Person
}

private fun formatCompact(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 10_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
