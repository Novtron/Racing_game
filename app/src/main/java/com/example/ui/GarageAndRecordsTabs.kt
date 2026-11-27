package com.example.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.PlayerGameData
import com.example.data.RaceHistoryEntry
import com.example.data.TuningPartSpec
import com.example.data.UpgradeStat
import com.example.data.VehicleBodyStyle
import com.example.data.VehicleSpec
import com.example.game.render.GameSpriteAtlas
import com.example.ui.theme.FuelOrange
import com.example.ui.theme.GarageCardBorder
import com.example.ui.theme.GarageDarkBg
import com.example.ui.theme.GarageSurface
import com.example.ui.theme.GarageSurfaceElevated
import com.example.ui.theme.GemCyan
import com.example.ui.theme.RacingRed
import com.example.ui.theme.RacingRedDark
import com.example.ui.theme.SkyBlueBright
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TrophyGoldDark
import com.example.ui.theme.TurfGreen
import com.example.ui.theme.TurfGreenBright
import com.example.ui.theme.VehiclePaintColors

@Composable
fun GarageTab(
    gameData: PlayerGameData,
    isBusy: Boolean,
    onSelectVehicle: (String) -> Unit,
    onUnlockVehicle: (VehicleSpec) -> Unit,
    onUpgradeStat: (String, UpgradeStat) -> Unit,
    onSetVehiclePaint: (String, Int) -> Unit,
    onSetDriverStyle: (Int, Int) -> Unit,
    onUnlockOrEquipPart: (TuningPartSpec) -> Unit
) {
    val profile = gameData.profile
    var inspectedVehicleId by remember(profile.selectedVehicleId) {
        mutableStateOf(profile.selectedVehicleId)
    }
    val spec = GameCatalog.vehicleById(inspectedVehicleId)
    val vehProg = gameData.progressForVehicle(spec.id)
    val isEquippedVehicle = profile.selectedVehicleId == spec.id

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Vehicle Carousel Strip with real sliced vehicle thumbnails (asset01..05)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(GameCatalog.vehicles, key = { it.id }) { vSpec ->
                    val vProg = gameData.progressForVehicle(vSpec.id)
                    val selected = vSpec.id == inspectedVehicleId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) GarageSurfaceElevated else GarageSurface,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = when {
                                selected -> TrophyGold
                                vProg.unlocked -> TurfGreenBright.copy(alpha = 0.55f)
                                else -> GarageCardBorder
                            }
                        ),
                        modifier = Modifier
                            .clickable {
                                inspectedVehicleId = vSpec.id
                                if (vProg.unlocked) onSelectVehicle(vSpec.id)
                            }
                            .testTag("garage_vehicle_chip_${vSpec.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(width = 48.dp, height = 30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(GameSpriteAtlas.vehicleThumbRes(vSpec.bodyStyle)),
                                    contentDescription = vSpec.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(if (vProg.unlocked) 1f else 0.38f)
                                )
                                if (!vProg.unlocked) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = TrophyGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(vSpec.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    text = if (vProg.unlocked) "GP ${vProg.garagePower}" else "${vSpec.unlockCost} coins",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (vProg.unlocked) TurfGreenBright else TrophyGold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Live Showcase + Unlock / Selected Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = GarageSurface,
                border = BorderStroke(2.dp, GarageCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                    ) {
                        VehiclePreviewStage(
                            vehicleSpec = spec,
                            stageSpec = GameCatalog.stages.first(),
                            paintIndex = vehProg.paintIndex.toInt(),
                            driverColorIndex = profile.driverColorIndex.toInt(),
                            driverHelmetIndex = profile.driverHelmetIndex.toInt(),
                            equippedPart = profile.equippedPart,
                            locked = !vehProg.unlocked,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GarageDarkBg.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(spec.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                Text(spec.subtitle, style = MaterialTheme.typography.labelSmall, color = GemCyan)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isEquippedVehicle) TurfGreen else GarageDarkBg.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = when {
                                    !vehProg.unlocked -> "LOCKED"
                                    isEquippedVehicle -> "ACTIVE RIDE"
                                    else -> "OWNED"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (!vehProg.unlocked) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Unlock ${spec.name}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("${spec.unlockCost} Coins", style = MaterialTheme.typography.labelLarge, color = TrophyGold)
                            }
                            ArcadeButton(
                                text = stringResource(R.string.action_unlock),
                                onClick = { onUnlockVehicle(spec) },
                                enabled = !isBusy && profile.coins >= spec.unlockCost,
                                topColor = TrophyGold,
                                bottomColor = TrophyGoldDark,
                                icon = Icons.Filled.MonetizationOn,
                                tag = "unlock_vehicle_${spec.id}"
                            )
                        }
                    }
                }
            }
        }

        // 3. 4 Core Stat Upgrades with real asset27 icons + asset07/08 mechanical tier hardware previews
        if (vehProg.unlocked) {
            item {
                Text("PERFORMANCE UPGRADES", style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            item {
                val engineHardware = when {
                    vehProg.engineLevel >= 14L -> R.drawable.part_engine_3
                    vehProg.engineLevel >= 7L -> R.drawable.part_engine_2
                    else -> R.drawable.part_engine_1
                }
                val gripHardware = when (spec.bodyStyle) {
                    VehicleBodyStyle.SPORTS_CAR -> R.drawable.wheel_sport_carbon
                    VehicleBodyStyle.MONSTER_TRUCK -> R.drawable.wheel_mud
                    VehicleBodyStyle.DUNE_BUGGY -> R.drawable.wheel_sand
                    VehicleBodyStyle.MOTOCROSS -> R.drawable.wheel_lunar_mesh
                    VehicleBodyStyle.JEEP -> R.drawable.wheel_rally
                }
                val shockHardware = when {
                    vehProg.suspensionLevel >= 14L -> R.drawable.part_shock_gold
                    vehProg.suspensionLevel >= 7L -> R.drawable.part_shock_cyan
                    else -> R.drawable.part_shock_orange
                }
                val drivetrainHardware = when {
                    vehProg.drivetrainLevel >= 15L -> R.drawable.part_exhaust_3
                    vehProg.drivetrainLevel >= 10L -> R.drawable.part_exhaust_2
                    vehProg.drivetrainLevel >= 6L -> R.drawable.part_diff
                    spec.bodyStyle == VehicleBodyStyle.JEEP -> R.drawable.part_bumper_1
                    spec.bodyStyle == VehicleBodyStyle.MONSTER_TRUCK -> R.drawable.part_bumper_2
                    else -> R.drawable.part_exhaust_1
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        UpgradeStatCard(
                            label = "Engine",
                            level = vehProg.engineLevel,
                            iconRes = R.drawable.ui_icon_engine,
                            hardwareRes = engineHardware,
                            accent = RacingRed,
                            coins = profile.coins,
                            busy = isBusy,
                            onUpgrade = { onUpgradeStat(spec.id, UpgradeStat.ENGINE) },
                            modifier = Modifier.weight(1f),
                            tag = "upgrade_engine"
                        )
                        UpgradeStatCard(
                            label = "Grip",
                            level = vehProg.gripLevel,
                            iconRes = R.drawable.ui_icon_grip,
                            hardwareRes = gripHardware,
                            accent = TurfGreenBright,
                            coins = profile.coins,
                            busy = isBusy,
                            onUpgrade = { onUpgradeStat(spec.id, UpgradeStat.GRIP) },
                            modifier = Modifier.weight(1f),
                            tag = "upgrade_grip"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        UpgradeStatCard(
                            label = "Suspension",
                            level = vehProg.suspensionLevel,
                            iconRes = R.drawable.ui_icon_suspension,
                            hardwareRes = shockHardware,
                            accent = TrophyGold,
                            coins = profile.coins,
                            busy = isBusy,
                            onUpgrade = { onUpgradeStat(spec.id, UpgradeStat.SUSPENSION) },
                            modifier = Modifier.weight(1f),
                            tag = "upgrade_suspension"
                        )
                        UpgradeStatCard(
                            label = spec.stat4Label,
                            level = vehProg.drivetrainLevel,
                            iconRes = R.drawable.ui_icon_drivetrain,
                            hardwareRes = drivetrainHardware,
                            accent = SkyBlueBright,
                            coins = profile.coins,
                            busy = isBusy,
                            onUpgrade = { onUpgradeStat(spec.id, UpgradeStat.DRIVETRAIN) },
                            modifier = Modifier.weight(1f),
                            tag = "upgrade_drivetrain"
                        )
                    }
                }
            }
        }

        // 4. Tuning Parts Shelf with real sliced asset09 equipment artwork
        item {
            Text("TUNING PARTS", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(GameCatalog.tuningParts, key = { it.id }) { part ->
                    val unlocked = part.id == GameCatalog.PART_NONE || profile.unlockedParts.contains(part.id)
                    val equipped = profile.equippedPart == part.id
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (equipped) GarageSurfaceElevated else GarageSurface,
                        border = BorderStroke(
                            width = if (equipped) 2.dp else 1.dp,
                            color = if (equipped) part.badgeColor else GarageCardBorder
                        ),
                        modifier = Modifier.width(184.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = GarageDarkBg,
                                    border = BorderStroke(1.dp, part.badgeColor.copy(alpha = 0.55f)),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Image(
                                        painter = painterResource(GameSpriteAtlas.tuningPartIconRes(part.id)),
                                        contentDescription = part.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(5.dp)
                                    )
                                }
                                Text(
                                    text = part.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = part.badgeColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                part.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                minLines = 2
                            )
                            Spacer(Modifier.height(10.dp))
                            ArcadeButton(
                                text = when {
                                    equipped -> stringResource(R.string.action_equipped)
                                    unlocked -> stringResource(R.string.action_equip)
                                    else -> "${part.cost}"
                                },
                                onClick = { onUnlockOrEquipPart(part) },
                                enabled = !equipped && !isBusy && (unlocked || profile.coins >= part.cost),
                                topColor = if (unlocked) TurfGreenBright else TrophyGold,
                                bottomColor = if (unlocked) TurfGreen else TrophyGoldDark,
                                modifier = Modifier.fillMaxWidth(),
                                tag = "tuning_part_${part.id}"
                            )
                        }
                    }
                }
            }
        }

        // 5. Vehicle Paint & Driver Suit/Helmet Customizer (asset10 + asset11!)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = GarageSurface,
                border = BorderStroke(1.5.dp, GarageCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Palette, null, tint = TrophyGold, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("PAINT & DRIVER LOOKS", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                        Image(
                            painter = painterResource(R.drawable.driver_full),
                            contentDescription = "Driver Profile",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    ColorSwatchRow(
                        label = "Vehicle Livery & Paint",
                        colors = VehiclePaintColors,
                        selectedIndex = vehProg.paintIndex.toInt(),
                        onSelect = { idx -> onSetVehiclePaint(spec.id, idx) }
                    )

                    SpritePickerRow(
                        label = "Driver Racing Suit",
                        spriteResList = (0 until 5).map { GameSpriteAtlas.driverSuitRes(it) },
                        selectedIndex = profile.driverColorIndex.toInt().coerceIn(0, 4),
                        onSelect = { idx -> onSetDriverStyle(idx, profile.driverHelmetIndex.toInt()) }
                    )

                    SpritePickerRow(
                        label = "Racing Helmet",
                        spriteResList = (0 until 6).map { GameSpriteAtlas.driverHelmetRes(it) },
                        selectedIndex = profile.driverHelmetIndex.toInt().coerceIn(0, 5),
                        onSelect = { idx -> onSetDriverStyle(profile.driverColorIndex.toInt(), idx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UpgradeStatCard(
    label: String,
    level: Long,
    @DrawableRes iconRes: Int,
    @DrawableRes hardwareRes: Int,
    accent: Color,
    coins: Long,
    busy: Boolean,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    val isMax = level >= 20L
    val cost = GameCatalog.upgradeCost(level)
    val canAfford = !isMax && coins >= cost

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GarageSurface,
        border = BorderStroke(1.5.dp, GarageCardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Image(
                        painter = painterResource(hardwareRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(24.dp)
                    )
                    Text("Lv $level/20", style = MaterialTheme.typography.labelMedium, color = accent)
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedSteelUpgradeBar(
                level = level.toInt(),
                maxLevel = 20,
                accent = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            )
            Spacer(Modifier.height(10.dp))
            ArcadeButton(
                text = if (isMax) "MAXED" else "$cost",
                onClick = onUpgrade,
                enabled = canAfford && !busy,
                topColor = TurfGreenBright,
                bottomColor = TurfGreen,
                icon = if (isMax) Icons.Filled.Check else Icons.Filled.Upgrade,
                modifier = Modifier.fillMaxWidth(),
                tag = tag
            )
        }
    }
}

@Composable
private fun SegmentedSteelUpgradeBar(
    level: Int,
    maxLevel: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Image(
            painter = painterResource(R.drawable.ui_upgrade_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.32f)
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = size.width * 0.045f
            val padY = size.height * 0.18f
            val innerW = size.width - padX * 2f
            val innerH = size.height - padY * 2f
            val segments = 10
            val litCount = ((level.toFloat() / maxLevel.coerceAtLeast(1)) * segments).toInt().coerceIn(0, segments)
            val gap = 2.5f
            val segW = (innerW - gap * (segments - 1)) / segments
            val slant = innerH * 0.28f

            for (i in 0 until segments) {
                val x0 = padX + i * (segW + gap)
                val x1 = x0 + segW
                val path = Path().apply {
                    moveTo(x0 + slant, padY)
                    lineTo(x1 + slant * 0.4f, padY)
                    lineTo(x1 - slant * 0.4f, padY + innerH)
                    lineTo(x0 - slant * 0.2f, padY + innerH)
                    close()
                }
                drawPath(
                    path = path,
                    color = if (i < litCount) accent else Color(0xCC16202C)
                )
            }
        }
    }
}

@Composable
private fun SpritePickerRow(
    label: String,
    spriteResList: List<Int>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(spriteResList) { index, resId ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) GarageSurfaceElevated else GarageDarkBg)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) TrophyGold else GarageCardBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelect(index) }
                        .padding(5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(resId),
                        contentDescription = "$label ${index + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    colors: List<Color>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(colors) { index, swatch ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 3.dp else 1.5.dp,
                            color = if (selected) Color.White else GarageCardBorder,
                            shape = CircleShape
                        )
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = if (swatch == Color.White) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RecordsTab(
    gameData: PlayerGameData,
    onSignOut: () -> Unit
) {
    val profile = gameData.profile
    val rank = GameCatalog.rankForTrophies(profile.trophies)
    val nextRank = GameCatalog.nextRankForTrophies(profile.trophies)
    val unlockedCount = GameCatalog.vehicles.count { gameData.progressForVehicle(it.id).unlocked }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Driver Rank Card backed by sliced asset27 panel frame + rank medal + victory pose
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(R.drawable.ui_frame_panel),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize()
                )
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(GameSpriteAtlas.rankMedalRes(profile.trophies)),
                                contentDescription = rank.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(profile.driverName, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                                Text("Rank: ${rank.title}", style = MaterialTheme.typography.titleMedium, color = rank.badgeColor)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = rank.badgeColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.5.dp, rank.badgeColor)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.item_trophy_gold),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("${profile.trophies}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            }
                        }
                    }

                    if (nextRank != null) {
                        Spacer(Modifier.height(12.dp))
                        val progress = ((profile.trophies - rank.minTrophies).toFloat() /
                            (nextRank.minTrophies - rank.minTrophies).coerceAtLeast(1L)).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = rank.badgeColor,
                            trackColor = GarageDarkBg
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${nextRank.minTrophies - profile.trophies} trophies to ${nextRank.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Career Stats Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CareerStatTile("Cups Won", "${profile.cupsWon}", TrophyGold, Modifier.weight(1f))
                CareerStatTile("Distance", "${profile.totalDistanceMeters}m", GemCyan, Modifier.weight(1f))
                CareerStatTile("Vehicles", "$unlockedCount/${GameCatalog.vehicles.size}", TurfGreenBright, Modifier.weight(1f))
            }
        }

        // 3. Recent Races Header
        item {
            Text("RECENT RACES", style = MaterialTheme.typography.titleLarge, color = Color.White)
        }

        if (gameData.raceHistory.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GarageSurface,
                    border = BorderStroke(1.dp, GarageCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(R.drawable.driver_pose_7),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("No races logged yet!", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "Hit RACE in Cups or DRIVE in Adventure to record your first cloud run.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(gameData.raceHistory, key = { it.docId.ifBlank { "${it.stageId}_${it.distanceMeters}_${it.coinsCollected}" } }) { entry ->
                RaceHistoryCard(entry)
            }
        }

        // 4. Sign Out Action
        item {
            Spacer(Modifier.height(6.dp))
            ArcadeButton(
                text = stringResource(R.string.action_sign_out),
                onClick = onSignOut,
                topColor = RacingRed,
                bottomColor = RacingRedDark,
                icon = Icons.AutoMirrored.Filled.Logout,
                modifier = Modifier.fillMaxWidth(),
                tag = "sign_out_button"
            )
        }
    }
}

@Composable
private fun CareerStatTile(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GarageSurface,
        border = BorderStroke(1.dp, GarageCardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RaceHistoryCard(entry: RaceHistoryEntry) {
    val stage = GameCatalog.stageById(entry.stageId)
    val vehicle = GameCatalog.vehicleById(entry.vehicleId)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GarageSurface,
        border = BorderStroke(1.dp, GarageCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(
                        if (entry.mode == "cup") GameSpriteAtlas.podiumTrophyRes(entry.cupPosition.toInt())
                        else R.drawable.item_coin_gold
                    ),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "${stage.name} • ${if (entry.mode == "cup") "Cup #${entry.cupPosition}" else "Adventure"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "${vehicle.name} • ${entry.distanceMeters}m • ${entry.flipsCount} flips",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("+${entry.coinsCollected}", style = MaterialTheme.typography.titleSmall, color = TrophyGold)
                val sign = if (entry.trophiesDelta >= 0) "+" else ""
                Text(
                    text = "$sign${entry.trophiesDelta}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.trophiesDelta >= 0) TurfGreenBright else FuelOrange
                )
            }
        }
    }
}
