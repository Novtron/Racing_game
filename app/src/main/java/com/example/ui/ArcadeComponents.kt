package com.example.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.StageSpec
import com.example.data.VehicleBodyStyle
import com.example.data.VehicleSpec
import com.example.game.render.GameSpriteAtlas
import com.example.game.render.drawSuspensionStrut
import com.example.game.render.drawVehicleChassisAndDriver
import com.example.game.render.drawWheel
import com.example.game.render.rememberGameSpriteAtlas
import com.example.ui.theme.GarageDarkBg
import com.example.ui.theme.GemCyan
import com.example.ui.theme.HudNumericTextStyle
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.TurfGreen
import com.example.ui.theme.TurfGreenBright
import com.example.ui.theme.VehiclePaintColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ArcadeButton(
    text: String,
    onClick: () -> Unit,
    topColor: Color,
    bottomColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    tag: String = "arcade_button"
) {
    val isGreen = topColor == TurfGreenBright || bottomColor == TurfGreen
    val isOrange = topColor == TrophyGold
    val plateRes = when {
        !enabled -> R.drawable.ui_btn_grey
        isGreen -> R.drawable.ui_btn_green
        isOrange -> R.drawable.ui_btn_orange
        else -> R.drawable.ui_btn_grey
    }
    val contentColor = when {
        !enabled -> Color(0xFFB4C3D4)
        isOrange -> Color(0xFF1E1100)
        else -> Color.White
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(plateRes),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .matchParentSize()
                .alpha(if (enabled) 1f else 0.72f)
        )
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CurrencyPill(
    icon: ImageVector,
    iconTint: Color,
    valueText: String,
    modifier: Modifier = Modifier
) {
    val pillRes = if (iconTint == GemCyan) R.drawable.ui_pill_gem else R.drawable.ui_pill_coin
    Box(
        modifier = modifier
            .height(32.dp)
            .widthIn(min = 102.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Image(
            painter = painterResource(pillRes),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize()
        )
        Text(
            text = valueText,
            style = HudNumericTextStyle.copy(fontSize = 13.sp),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(start = 36.dp, end = 12.dp)
        )
    }
}

/**
 * Live animated atmospheric showcase rendering any vehicle with real sliced sprites,
 * biome backdrop, terrain strip, volumetric headlight, and rolling concentric wheels.
 */
@Composable
fun VehiclePreviewStage(
    vehicleSpec: VehicleSpec,
    stageSpec: StageSpec,
    paintIndex: Int,
    driverColorIndex: Int,
    driverHelmetIndex: Int,
    equippedPart: String,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val atlas = rememberGameSpriteAtlas()
    val infinite = rememberInfiniteTransition(label = "vehicle_idle")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "idle_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Real painted biome backdrop from asset17..21
        val bgBitmap = atlas.stageBackground(stageSpec.id)
        if (bgBitmap != null) {
            val imgAspect = bgBitmap.width.toFloat() / bgBitmap.height.toFloat().coerceAtLeast(1f)
            val drawW = maxOf(w, h * imgAspect)
            val drawH = maxOf(h, w / imgAspect)
            val dx = ((w - drawW) * 0.5f).roundToInt()
            val dy = ((h - drawH) * 0.44f).roundToInt()
            drawImage(
                image = bgBitmap,
                dstOffset = IntOffset(dx, dy),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
            )
            drawRect(color = Color(0x16091522), size = size)
        } else {
            drawRect(
                brush = Brush.verticalGradient(listOf(stageSpec.skyTop, stageSpec.skyBottom)),
                size = size
            )
        }

        // 2. Foreground ground shelf + sliced biome terrain crust strip (asset23)
        val groundY = h * 0.80f
        drawRect(
            brush = Brush.verticalGradient(
                listOf(stageSpec.groundDirtColor, stageSpec.groundDeepColor),
                startY = groundY,
                endY = h
            ),
            topLeft = Offset(0f, groundY),
            size = Size(w, h - groundY)
        )
        val strip = atlas.stageStrip(stageSpec.id)
        if (strip != null) {
            val stripH = (h * 0.22f).coerceIn(22f, 44f)
            val stripAspect = strip.width.toFloat() / strip.height.toFloat().coerceAtLeast(1f)
            val tileW = (stripH * stripAspect).coerceAtLeast(80f)
            var tx = 0f
            while (tx < w + tileW) {
                drawImage(
                    image = strip,
                    dstOffset = IntOffset(tx.roundToInt(), (groundY - stripH * 0.22f).roundToInt()),
                    dstSize = IntSize(tileW.roundToInt().coerceAtLeast(1) + 2, stripH.roundToInt().coerceAtLeast(1))
                )
                tx += tileW * 0.94f
            }
        } else {
            drawLine(
                color = stageSpec.groundCrustColor,
                start = Offset(0f, groundY),
                end = Offset(w, groundY),
                strokeWidth = 10f,
                cap = StrokeCap.Round
            )
        }

        // 3. Animated suspension bounce, rolling wheels & mounted sprites
        val ppm = (minOf(w, h) / 4.25f).coerceIn(26f, 64f)
        val bounce = sin(phase * 2f) * ppm * 0.045f
        val pitch = cos(phase * 2f) * 0.025f
        val wheelRadiusPx = vehicleSpec.wheelRadius * ppm
        val halfWB = vehicleSpec.wheelbase * 0.5f * ppm

        val rearWheelCenter = Offset(w * 0.46f - halfWB, groundY - wheelRadiusPx)
        val frontWheelCenter = Offset(w * 0.46f + halfWB, groundY - wheelRadiusPx)
        val chassisCenter = Offset(
            w * 0.46f,
            groundY - wheelRadiusPx - vehicleSpec.chassisHeight * 0.56f * ppm + bounce
        )
        val rearMount = Offset(chassisCenter.x - halfWB, chassisCenter.y + vehicleSpec.chassisHeight * 0.24f * ppm)
        val frontMount = Offset(chassisCenter.x + halfWB, chassisCenter.y + vehicleSpec.chassisHeight * 0.24f * ppm)

        val alpha = if (locked) 0.48f else 1f
        val shockSprite = atlas.vehicleShock(vehicleSpec.bodyStyle, 0.35f, 4)
        val wishbone = if (vehicleSpec.bodyStyle != VehicleBodyStyle.MOTOCROSS) atlas.wishboneArm else null
        drawSuspensionStrut(rearMount, rearWheelCenter, ppm, shockSprite = shockSprite, wishboneSprite = wishbone, isFront = false, alpha = alpha)
        drawSuspensionStrut(frontMount, frontWheelCenter, ppm, shockSprite = shockSprite, wishboneSprite = wishbone, isFront = true, alpha = alpha)

        drawVehicleChassisAndDriver(
            centerPx = chassisCenter,
            thetaRad = pitch,
            bodyStyle = vehicleSpec.bodyStyle,
            chassisWidthMeters = vehicleSpec.chassisWidth,
            chassisHeightMeters = vehicleSpec.chassisHeight,
            ppm = ppm,
            paintIndex = paintIndex,
            paintColor = VehiclePaintColors[paintIndex.coerceIn(0, VehiclePaintColors.lastIndex)],
            driverSuitIndex = driverColorIndex,
            driverHelmetIndex = driverHelmetIndex,
            driverHeadTilt = -pitch * 2.2f,
            driverDown = false,
            equippedPart = equippedPart,
            rollcageHitsLeft = if (equippedPart == GameCatalog.PART_ROLLCAGE) 2 else 0,
            turboActive = equippedPart == GameCatalog.PART_TURBO && sin(phase) > 0.35f,
            alpha = alpha,
            showHeadlight = !locked,
            atlas = atlas,
            animTimeSeconds = phase * 0.35f
        )

        val isMonster = vehicleSpec.wheelRadius >= 0.7f
        val rearWheelSprite = atlas.vehicleWheel(vehicleSpec.bodyStyle, true, stageSpec.id, equippedPart, 4)
        val frontWheelSprite = atlas.vehicleWheel(vehicleSpec.bodyStyle, false, stageSpec.id, equippedPart, 4)
        drawWheel(rearWheelCenter, wheelRadiusPx, -phase * 1.5f, isMonster, sprite = rearWheelSprite, alpha = alpha)
        drawWheel(frontWheelCenter, wheelRadiusPx, -phase * 1.5f, isMonster, sprite = frontWheelSprite, alpha = alpha)

        if (locked) {
            drawRect(color = GarageDarkBg.copy(alpha = 0.42f), size = size)
        }
    }
}

@Composable
fun BiomePreviewBanner(
    stage: StageSpec,
    modifier: Modifier = Modifier
) {
    val atlas = rememberGameSpriteAtlas()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val bgBitmap = atlas.stageBackground(stage.id)
        if (bgBitmap != null) {
            val imgAspect = bgBitmap.width.toFloat() / bgBitmap.height.toFloat().coerceAtLeast(1f)
            val drawW = maxOf(w, h * imgAspect)
            val drawH = maxOf(h, w / imgAspect)
            val dx = ((w - drawW) * 0.5f).roundToInt()
            val dy = ((h - drawH) * 0.46f).roundToInt()
            drawImage(
                image = bgBitmap,
                dstOffset = IntOffset(dx, dy),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
            )
            drawRect(color = Color(0x16091522), size = size)
        } else {
            drawRect(
                brush = Brush.verticalGradient(listOf(stage.skyTop, stage.skyBottom)),
                size = size
            )
        }

        val pts = ArrayList<Offset>()
        var x = 0f
        while (x <= w + 28f) {
            val y = h * 0.78f - cos(x * 0.028f) * h * 0.09f
            pts.add(Offset(x, y))
            x += 26f
        }

        val fg = Path().apply {
            moveTo(0f, h)
            for (pt in pts) lineTo(pt.x, pt.y)
            lineTo(w, h)
            close()
        }
        drawPath(fg, color = stage.groundDirtColor)

        val strip = atlas.stageStrip(stage.id)
        if (strip != null && pts.size >= 2) {
            val stripH = (h * 0.24f).coerceIn(14f, 24f)
            for (i in 0 until pts.size - 1) {
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val segLen = hypot(p2.x - p1.x, p2.y - p1.y) + 4f
                val angleDeg = atan2(p2.y - p1.y, p2.x - p1.x) * 180f / PI.toFloat()
                val midX = (p1.x + p2.x) * 0.5f
                val midY = (p1.y + p2.y) * 0.5f
                withTransform({
                    translate(midX, midY)
                    rotate(angleDeg, Offset.Zero)
                }) {
                    drawImage(
                        image = strip,
                        dstOffset = IntOffset((-segLen * 0.5f).roundToInt(), (-stripH * 0.24f).roundToInt()),
                        dstSize = IntSize(segLen.roundToInt().coerceAtLeast(2), stripH.roundToInt().coerceAtLeast(1))
                    )
                }
            }
        } else {
            val crust = Path().apply {
                pts.forEachIndexed { i, pt ->
                    if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
            }
            drawPath(crust, color = stage.groundCrustColor, style = Stroke(width = 7f, cap = StrokeCap.Round))
        }
    }
}
