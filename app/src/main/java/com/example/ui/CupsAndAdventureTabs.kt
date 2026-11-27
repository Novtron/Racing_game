package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.PlayerGameData
import com.example.data.StageSpec
import com.example.game.render.GameSpriteAtlas
import com.example.ui.theme.FuelOrange
import com.example.ui.theme.GarageCardBorder
import com.example.ui.theme.GarageDarkBg
import com.example.ui.theme.GarageSurface
import com.example.ui.theme.GarageSurfaceElevated
import com.example.ui.theme.GemCyan
import com.example.ui.theme.SkyBlueBright
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TrophyGoldDark
import com.example.ui.theme.TurfGreen
import com.example.ui.theme.TurfGreenBright

@Composable
fun CupsTab(
    gameData: PlayerGameData,
    selectedStageId: String,
    isBusy: Boolean,
    onSelectStage: (String) -> Unit,
    onStartCupRace: (String) -> Unit,
    onOpenChest: () -> Unit,
    onGoToGarage: () -> Unit
) {
    val profile = gameData.profile
    val selectedVehicle = GameCatalog.vehicleById(profile.selectedVehicleId)
    val vehicleProgress = gameData.progressForVehicle(selectedVehicle.id)
    val selectedStage = GameCatalog.stageById(selectedStageId)
    val partSpec = GameCatalog.partById(profile.equippedPart)
    val cupUnlocked = profile.trophies >= selectedStage.unlockTrophies
    val chestReady = profile.chestWinsCounter >= 3L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Vehicle Showcase + Quick Race Hero Row (landscape-friendly height)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GarageSurface,
                border = BorderStroke(2.dp, TrophyGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                ) {
                    VehiclePreviewStage(
                        vehicleSpec = selectedVehicle,
                        stageSpec = selectedStage,
                        paintIndex = vehicleProgress.paintIndex.toInt(),
                        driverColorIndex = profile.driverColorIndex.toInt(),
                        driverHelmetIndex = profile.driverHelmetIndex.toInt(),
                        equippedPart = profile.equippedPart,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top-left Vehicle Name + Garage Power
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GarageDarkBg.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, TrophyGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = selectedVehicle.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "GP ${vehicleProgress.garagePower} • ${partSpec.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TrophyGold
                            )
                        }
                    }

                    // Top-right Quick Tune Shortcut
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GarageSurfaceElevated.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, SkyBlueBright),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clickable(onClick = onGoToGarage)
                            .testTag("cups_quick_garage_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ui_icon_wrench),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("TUNE", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }

                    // Bottom-right Instant RACE! CTA right on the showcase for immediate landscape launch
                    ArcadeButton(
                        text = if (cupUnlocked) stringResource(R.string.action_race) else "LOCKED",
                        onClick = { onStartCupRace(selectedStage.id) },
                        enabled = cupUnlocked,
                        topColor = TrophyGold,
                        bottomColor = TrophyGoldDark,
                        icon = Icons.Filled.Flag,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        tag = "hero_quick_race_button"
                    )
                }
            }
        }

        // 2. Reward Chest Progress Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (chestReady) Color(0xFF2B2108) else GarageSurface,
                border = BorderStroke(
                    width = if (chestReady) 2.dp else 1.5.dp,
                    color = if (chestReady) TrophyGold else GarageCardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(
                                if (chestReady) R.drawable.item_chest_open else R.drawable.item_chest_closed
                            ),
                            contentDescription = "Reward Chest",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (chestReady) "CHEST READY!" else "WIN CHEST (${profile.chestWinsCounter.coerceAtMost(3)}/3)",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (chestReady) TrophyGold else Color.White
                            )
                            Spacer(Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { (profile.chestWinsCounter.toFloat() / 3f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = TrophyGold,
                                trackColor = GarageDarkBg
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    ArcadeButton(
                        text = if (chestReady) stringResource(R.string.action_open_chest) else "WIN 3",
                        onClick = onOpenChest,
                        enabled = chestReady && !isBusy,
                        topColor = TrophyGold,
                        bottomColor = TrophyGoldDark,
                        tag = "open_chest_button"
                    )
                }
            }
        }

        // 3. Cup Selector Carousel
        item {
            Text(
                text = "SELECT CUP SERIES",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(GameCatalog.stages, key = { it.id }) { stage ->
                    val unlocked = profile.trophies >= stage.unlockTrophies
                    val selected = stage.id == selectedStageId
                    val record = gameData.recordForStage(stage.id)
                    CupStageCard(
                        stage = stage,
                        selected = selected,
                        unlocked = unlocked,
                        bestCupRank = record.bestCupRank.toInt(),
                        onClick = { onSelectStage(stage.id) }
                    )
                }
            }
        }

        // 4. Primary RACE! Action Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GarageSurface,
                border = BorderStroke(1.5.dp, selectedStage.accentColor.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedStage.cupName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "${selectedStage.cupLengthMeters}m • 4 Racers • +${selectedStage.cupWinCoins} Win Bonus",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!cupUnlocked) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GarageDarkBg,
                                border = BorderStroke(1.dp, TrophyGold)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Lock, null, tint = TrophyGold, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${selectedStage.unlockTrophies}", style = MaterialTheme.typography.labelMedium, color = TrophyGold)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    ArcadeButton(
                        text = if (cupUnlocked) stringResource(R.string.action_race) else "NEED ${selectedStage.unlockTrophies} TROPHIES",
                        onClick = { onStartCupRace(selectedStage.id) },
                        enabled = cupUnlocked,
                        topColor = TurfGreenBright,
                        bottomColor = TurfGreen,
                        icon = Icons.Filled.Flag,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        tag = "start_cup_race_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun CupStageCard(
    stage: StageSpec,
    selected: Boolean,
    unlocked: Boolean,
    bestCupRank: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) GarageSurfaceElevated else GarageSurface,
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.5.dp,
            color = if (selected) TrophyGold else GarageCardBorder
        ),
        modifier = Modifier
            .width(172.dp)
            .clickable(onClick = onClick)
            .testTag("cup_card_${stage.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            ) {
                BiomePreviewBanner(stage = stage, modifier = Modifier.fillMaxSize())
                if (!unlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(GarageDarkBg.copy(alpha = 0.62f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = TrophyGold, modifier = Modifier.size(28.dp))
                    }
                } else if (bestCupRank in 1..3) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GarageDarkBg.copy(alpha = 0.82f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(GameSpriteAtlas.podiumTrophyRes(bestCupRank)),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("#$bestCupRank", style = MaterialTheme.typography.labelSmall, color = TrophyGold)
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = stage.cupName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (unlocked) "${stage.cupLengthMeters}m • +${stage.cupWinCoins}" else "Unlock: ${stage.unlockTrophies} Trophies",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unlocked) TrophyGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AdventureTab(
    gameData: PlayerGameData,
    onStartAdventure: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "ENDLESS ADVENTURE",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "Push as far as your fuel & skill allow to earn massive coins and set distance records.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(GameCatalog.stages, key = { it.id }) { stage ->
            val record = gameData.recordForStage(stage.id)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = GarageSurface,
                border = BorderStroke(1.5.dp, stage.accentColor.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    ) {
                        BiomePreviewBanner(stage = stage, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, GarageDarkBg.copy(alpha = 0.85f))
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(stage.name, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                                Text(stage.description, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE2E8F0))
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GarageDarkBg.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, TrophyGold)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("BEST", style = MaterialTheme.typography.labelSmall, color = TrophyGold)
                                    Text("${record.bestDistanceMeters}m", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StageStatChip(
                                icon = Icons.Filled.Terrain,
                                label = "Grip ${(stage.frictionMultiplier * 100).toInt()}%",
                                tint = GemCyan
                            )
                            StageStatChip(
                                icon = Icons.Filled.Speed,
                                label = if (stage.gravity < 8f) "Low Gravity!" else "Standard G",
                                tint = if (stage.gravity < 8f) TrophyGold else FuelOrange
                            )
                        }
                        ArcadeButton(
                            text = stringResource(R.string.action_drive),
                            onClick = { onStartAdventure(stage.id) },
                            topColor = TurfGreenBright,
                            bottomColor = TurfGreen,
                            icon = Icons.Filled.PlayArrow,
                            tag = "adventure_drive_${stage.id}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageStatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}
