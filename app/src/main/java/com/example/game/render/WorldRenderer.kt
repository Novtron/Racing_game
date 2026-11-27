package com.example.game.render

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.GameCatalog
import com.example.data.VehicleBodyStyle
import com.example.game.CollectibleType
import com.example.game.FinishReason
import com.example.game.HillClimbEngine
import com.example.game.ParticleKind
import com.example.game.PropType
import com.example.game.RaceMode
import com.example.game.TerrainObstacle
import com.example.ui.theme.TrophyGold
import com.example.ui.theme.VehiclePaintColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

fun DrawScope.drawHillClimbWorld(
    engine: HillClimbEngine,
    paintIndex: Int,
    driverColorIndex: Int,
    driverHelmetIndex: Int,
    animTimeSeconds: Float,
    atlas: GameSpriteAtlas? = null
) {
    val stage = engine.stage
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val basePpm = (minOf(w, h) / 9.2f).coerceIn(30f, 76f)
    val ppm = basePpm * engine.cameraZoom

    val camX = engine.cameraX
    val camY = engine.cameraY
    val screenOriginX = w * 0.42f
    val screenOriginY = h * 0.56f

    fun worldToScreen(wx: Float, wy: Float): Offset = Offset(
        x = screenOriginX + (wx - camX) * ppm,
        y = screenOriginY - (wy - camY) * ppm
    )

    // 1. Dedicated High-Res Panoramic Backdrop per Biome (asset17..21)
    val bgBitmap: ImageBitmap? = atlas?.stageBackground(stage.id)
    if (bgBitmap != null) {
        val imgAspect = bgBitmap.width.toFloat() / bgBitmap.height.toFloat().coerceAtLeast(1f)
        val drawH = h * 1.04f
        val drawW = maxOf(w * 1.42f, drawH * imgAspect)
        val panRange = (drawW - w).coerceAtLeast(0f)
        val panFrac = (0.5f + sin(camX * 0.0075f) * 0.46f).coerceIn(0f, 1f)
        val leftPx = -(panRange * panFrac).roundToInt()

        drawImage(
            image = bgBitmap,
            dstOffset = IntOffset(leftPx, 0),
            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
        )
    } else {
        drawRect(
            brush = Brush.verticalGradient(listOf(stage.skyTop, stage.skyBottom)),
            size = size
        )
    }

    // 2. Subtle Parallax Ridge Layer bridging sky into terrain
    drawParallaxRidge(
        width = w,
        height = h,
        scrollX = camX * 0.22f,
        baseY = h * 0.72f,
        amplitude = h * 0.085f,
        freq = 0.0065f,
        color = stage.mountainColor.copy(alpha = 0.40f)
    )

    val minWorldX = camX - (screenOriginX / ppm) - 4.0f
    val maxWorldX = camX + ((w - screenOriginX) / ppm) + 4.0f

    // 3. Scenery Props (asset24: pines, trees, cacti, moon flags, barns, distance signs)
    val props = engine.terrain.propsInRange(minWorldX, maxWorldX)
    for (prop in props) {
        val gy = engine.terrain.heightAt(prop.x)
        val basePt = worldToScreen(prop.x, gy)
        drawTerrainProp(prop.type, basePt, ppm * prop.scale, prop.label, stage.hasSnow, atlas)
    }

    // Cup Finish Arch (asset24 prop_finish_arch)
    if (engine.mode == RaceMode.CUP) {
        val finishX = engine.stage.cupLengthMeters + 2f
        if (finishX in (minWorldX - 4f)..(maxWorldX + 4f)) {
            val fg = engine.terrain.heightAt(finishX)
            drawFinishArch(worldToScreen(finishX, fg), ppm, atlas)
        }
    }

    // 4. Multi-Layer Rocky Cliff Terrain + Real Textured Surface Strips (asset22 + asset23)
    val stepMeters = 0.42f
    val firstX = floor(minWorldX / stepMeters) * stepMeters
    val deepGroundPath = Path()
    val rockBandPath = Path()
    val crustPath = Path()
    val rockDepthPx = (ppm * 1.52f).coerceAtLeast(38f)

    val topWorldX = mutableListOf<Float>()
    val topPoints = mutableListOf<Offset>()
    var wx = firstX
    while (wx <= maxWorldX + stepMeters) {
        val wy = engine.terrain.heightAt(wx)
        topWorldX.add(wx)
        topPoints.add(worldToScreen(wx, wy))
        wx += stepMeters
    }

    if (topPoints.size >= 2) {
        deepGroundPath.moveTo(topPoints.first().x, h + 64f)
        for (pt in topPoints) deepGroundPath.lineTo(pt.x, pt.y)
        deepGroundPath.lineTo(topPoints.last().x, h + 64f)
        deepGroundPath.close()

        rockBandPath.moveTo(topPoints.first().x, topPoints.first().y)
        for (pt in topPoints) rockBandPath.lineTo(pt.x, pt.y)
        for (i in topPoints.lastIndex downTo 0) {
            val pt = topPoints[i]
            val jag = sin(i * 1.65f) * (ppm * 0.22f) + cos(i * 0.85f) * (ppm * 0.15f)
            rockBandPath.lineTo(pt.x, pt.y + rockDepthPx + jag)
        }
        rockBandPath.close()

        crustPath.moveTo(topPoints.first().x, topPoints.first().y)
        for (i in 1 until topPoints.size) crustPath.lineTo(topPoints[i].x, topPoints[i].y)

        // Deep underground gradient fill
        drawPath(
            path = deepGroundPath,
            brush = Brush.verticalGradient(
                listOf(stage.groundDirtColor, stage.groundDeepColor),
                startY = h * 0.40f,
                endY = h
            )
        )

        // Jagged faceted rock strata cliff band using asset22 tex_rock_tile BitmapShader!
        val rockPaint = atlas?.preparedRockPaint(
            offsetX = screenOriginX - camX * ppm,
            offsetY = screenOriginY + camY * ppm,
            scale = (ppm / 145f).coerceIn(0.24f, 0.56f)
        )
        if (rockPaint != null) {
            drawContext.canvas.nativeCanvas.drawPath(rockBandPath.asAndroidPath(), rockPaint)
            // Subtle biome tinting over rock strata so desert/forest/countryside rock matches the earth
            val rockTint = when (stage.id) {
                GameCatalog.STAGE_DESERT -> Color(0x408A3C10)
                GameCatalog.STAGE_COUNTRYSIDE -> Color(0x344A3423)
                GameCatalog.STAGE_FOREST -> Color(0x3C1F3328)
                else -> Color.Transparent
            }
            if (rockTint != Color.Transparent) {
                drawPath(path = rockBandPath, color = rockTint)
            }
            drawPath(
                path = rockBandPath,
                color = Color(0xFF0E1722).copy(alpha = 0.60f),
                style = Stroke(width = 3.2f, join = StrokeJoin.Round)
            )
        } else {
            drawPath(path = rockBandPath, color = Color(0xFF3E5366))
        }

        // Real Textured Ground Surface Strips hugging every hill slope (asset23: snow, black ice, grass, sand, moon)!
        val baseStrip = atlas?.stageStrip(stage.id)
        val iceStrip = atlas?.iceStrip
        if (baseStrip != null) {
            val stripThickPx = (ppm * 0.50f).coerceIn(18f, 40f)
            val stripWorldTile = 5.4f
            for (i in 0 until topPoints.lastIndex) {
                val p0 = topPoints[i]
                val p1 = topPoints[i + 1]
                val midWx = (topWorldX[i] + topWorldX[i + 1]) * 0.5f
                val isIcePatch = stage.id == GameCatalog.STAGE_WINTER &&
                    engine.terrain.materialAt(midWx).name == "black_ice"
                val stripBmp = if (isIcePatch && iceStrip != null) iceStrip else baseStrip

                val dx = p1.x - p0.x
                val dy = p1.y - p0.y
                val segLen = hypot(dx, dy)
                if (segLen < 1f) continue
                val segDeg = atan2(dy, dx) * 180f / PI.toFloat()

                val uStart = (((topWorldX[i] % stripWorldTile) + stripWorldTile) % stripWorldTile) / stripWorldTile
                val maxSrcX = (stripBmp.width - 8).coerceAtLeast(0)
                val srcX = (uStart * stripBmp.width).toInt().coerceIn(0, maxSrcX)
                val remainingSrcW = (stripBmp.width - srcX).coerceAtLeast(1)
                val desiredSrcW = ((stepMeters / stripWorldTile) * stripBmp.width).roundToInt().coerceAtLeast(1)
                val srcW = desiredSrcW.coerceAtMost(remainingSrcW).coerceAtLeast(1)

                withTransform({
                    translate(p0.x, p0.y)
                    rotate(segDeg, Offset.Zero)
                }) {
                    drawImage(
                        image = stripBmp,
                        srcOffset = IntOffset(srcX, 0),
                        srcSize = IntSize(srcW, stripBmp.height.coerceAtLeast(1)),
                        dstOffset = IntOffset(-2, (-stripThickPx * 0.24f).roundToInt()),
                        dstSize = IntSize((segLen + 4f).roundToInt().coerceAtLeast(1), stripThickPx.roundToInt().coerceAtLeast(1))
                    )
                }
            }
        } else {
            drawPath(
                path = crustPath,
                color = stage.groundCrustColor,
                style = Stroke(width = (ppm * 0.28f).coerceAtLeast(7f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    // 4b. Solid Physical Obstacles embedded in terrain (asset24: snow rocks, log, ramp)
    val obstacles = engine.terrain.obstaclesInRange(minWorldX - 2f, maxWorldX + 2f)
    for (obs in obstacles) {
        drawObstacleSprite(obs, worldToScreen(obs.x, obs.y), ppm, stage.id, atlas)
    }

    // 5. Collectibles (asset25: bronze/silver/gold/glowing coins & red fuel canister)
    for (item in engine.collectibles) {
        if (item.collected || item.x < minWorldX - 1.5f || item.x > maxWorldX + 1.5f) continue
        val bob = sin(animTimeSeconds * 4.5f + item.id) * 0.10f
        val pt = worldToScreen(item.x, item.y + bob)
        when (item.type) {
            CollectibleType.COIN -> drawCoinItem(pt, ppm * 0.40f, item.value, animTimeSeconds + item.id * 0.35f, atlas)
            CollectibleType.FUEL -> drawFuelCanister(pt, ppm * 0.50f, animTimeSeconds + item.id, atlas)
        }
    }

    // 6. Glowing Cyan Hologram Ghost Rivals (asset06)
    if (engine.mode == RaceMode.CUP) {
        for (rival in engine.rivals) {
            if (rival.x < minWorldX - 4f || rival.x > maxWorldX + 4f) continue
            val center = worldToScreen(rival.x, rival.y)
            val cosT = cos(rival.theta)
            val sinT = sin(rival.theta)
            val halfWB = rival.wheelbase * 0.5f
            val wyOffset = -rival.chassisHeight * 0.52f
            val rRear = worldToScreen(
                rival.x - halfWB * cosT - wyOffset * sinT,
                rival.y - halfWB * sinT + wyOffset * cosT
            )
            val rFront = worldToScreen(
                rival.x + halfWB * cosT - wyOffset * sinT,
                rival.y + halfWB * sinT + wyOffset * cosT
            )
            drawGhostHologramVehicle(
                centerPx = center,
                rearWheelPx = rRear,
                frontWheelPx = rFront,
                thetaRad = rival.theta,
                wheelAngleRad = rival.wheelAngle,
                bodyStyle = rival.bodyStyle,
                chassisWidthMeters = rival.chassisWidth,
                chassisHeightMeters = rival.chassisHeight,
                wheelRadiusMeters = rival.wheelRadius,
                ppm = ppm,
                atlas = atlas
            )
        }
    }

    // 7. Player Vehicle + Telescoping Shocks + Wishbones + Concentric Wheels + Animated Rider
    val v = engine.vehicle
    val spec = engine.vehicleSpec
    val vehProg = engine.vehicleProgress
    val cosT = cos(v.theta)
    val sinT = sin(v.theta)
    val halfWB = spec.wheelbase * 0.5f
    val comOffX = engine.physicsSolver.comOffsetX
    val mountY = engine.physicsSolver.mountOffsetY

    val rearMountXLocal = -halfWB - comOffX
    val frontMountXLocal = +halfWB - comOffX
    val rearMountPx = worldToScreen(
        v.x + rearMountXLocal * cosT - mountY * sinT,
        v.y + rearMountXLocal * sinT + mountY * cosT
    )
    val frontMountPx = worldToScreen(
        v.x + frontMountXLocal * cosT - mountY * sinT,
        v.y + frontMountXLocal * sinT + mountY * cosT
    )
    val rearWheelPx = worldToScreen(v.rearWheel.worldX, v.rearWheel.worldY)
    val frontWheelPx = worldToScreen(v.frontWheel.worldX, v.frontWheel.worldY)
    val chassisPx = worldToScreen(v.x, v.y)

    val maxTrav = spec.maxSuspensionTravel.coerceAtLeast(0.1f)
    val rearCompRatio = (v.rearWheel.compression / maxTrav).coerceIn(0f, 1f)
    val frontCompRatio = (v.frontWheel.compression / maxTrav).coerceIn(0f, 1f)
    val suspLvl = vehProg.suspensionLevel.toInt()
    val gripLvl = vehProg.gripLevel.toInt()

    val showWishbone = spec.bodyStyle == VehicleBodyStyle.DUNE_BUGGY ||
        spec.bodyStyle == VehicleBodyStyle.JEEP ||
        spec.bodyStyle == VehicleBodyStyle.MONSTER_TRUCK
    val wishboneSprite = if (showWishbone) atlas?.wishboneArm else null

    drawSuspensionStrut(
        mountPx = rearMountPx,
        wheelPx = rearWheelPx,
        ppm = ppm,
        shockSprite = atlas?.vehicleShock(spec.bodyStyle, rearCompRatio, suspLvl),
        wishboneSprite = wishboneSprite,
        isFront = false
    )
    drawSuspensionStrut(
        mountPx = frontMountPx,
        wheelPx = frontWheelPx,
        ppm = ppm,
        shockSprite = atlas?.vehicleShock(spec.bodyStyle, frontCompRatio, suspLvl),
        wishboneSprite = wishboneSprite,
        isFront = true
    )

    val isAirborne = !v.rearWheel.grounded && !v.frontWheel.grounded
    val wheelieStrength = if (v.rearWheel.grounded && !v.frontWheel.grounded) (v.theta * 1.4f).coerceIn(0f, 1f) else 0f
    val impactStrength = maxOf(rearCompRatio, frontCompRatio)
    val isVictory = engine.finished && engine.finishReason == FinishReason.FINISHED

    drawVehicleChassisAndDriver(
        centerPx = chassisPx,
        thetaRad = v.theta,
        bodyStyle = spec.bodyStyle,
        chassisWidthMeters = spec.chassisWidth,
        chassisHeightMeters = spec.chassisHeight,
        ppm = ppm,
        paintIndex = paintIndex,
        paintColor = VehiclePaintColors[paintIndex.coerceIn(0, VehiclePaintColors.lastIndex)],
        driverSuitIndex = driverColorIndex,
        driverHelmetIndex = driverHelmetIndex,
        driverHeadTilt = v.driverHeadTilt,
        driverDown = v.driverDown,
        equippedPart = engine.equippedPart,
        rollcageHitsLeft = v.rollcageHitsLeft,
        turboActive = v.turboActiveTime > 0f,
        alpha = 1f,
        showHeadlight = true,
        atlas = atlas,
        animTimeSeconds = animTimeSeconds,
        isAirborne = isAirborne,
        isVictory = isVictory,
        wheelieStrength = wheelieStrength,
        accelStrength = v.throttleSmoothed,
        impactStrength = impactStrength
    )

    val spinFrame = ((animTimeSeconds * 22f).toInt()) % 4
    val spinBlurBmp = atlas?.spinWheel(spinFrame)
    val isMonster = spec.wheelRadius >= 0.7f
    val rearWheelBmp = atlas?.vehicleWheel(spec.bodyStyle, isRear = true, stage.id, engine.equippedPart, gripLvl)
    val frontWheelBmp = atlas?.vehicleWheel(spec.bodyStyle, isRear = false, stage.id, engine.equippedPart, gripLvl)

    drawWheel(
        center = rearWheelPx,
        radiusPx = spec.wheelRadius * ppm,
        angleRad = v.rearWheel.angle,
        isMonster = isMonster,
        sprite = rearWheelBmp,
        spinBlurSprite = spinBlurBmp,
        angularSpeedRadPerSec = v.rearWheel.omega
    )
    drawWheel(
        center = frontWheelPx,
        radiusPx = spec.wheelRadius * ppm,
        angleRad = v.frontWheel.angle,
        isMonster = isMonster,
        sprite = frontWheelBmp,
        spinBlurSprite = spinBlurBmp,
        angularSpeedRadPerSec = v.frontWheel.omega
    )

    // 8. Sprite Particles (asset14 dust/snow/smoke puffs + asset15 sparks/explosions/shockwaves/coin glints)
    for (p in engine.particles) {
        val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
        val alpha = (1f - progress * progress).coerceIn(0f, 1f)
        val pt = worldToScreen(p.x, p.y)
        val frame = (progress * 3.99f).toInt().coerceIn(0, 3)

        val sprite: ImageBitmap? = when (p.kind) {
            ParticleKind.DIRT -> when {
                stage.hasSnow -> atlas?.snowPuff(frame)
                stage.id == GameCatalog.STAGE_FOREST || stage.id == GameCatalog.STAGE_MOON -> atlas?.smokePuff(frame)
                else -> atlas?.dustPuff(frame)
            }
            ParticleKind.SMOKE -> atlas?.smokePuff(frame)
            ParticleKind.TURBO_FLAME -> if (progress < 0.45f) atlas?.shockwave else atlas?.turboFlame(frame)
            ParticleKind.SPARK -> if (v.driverDown && frame <= 3) atlas?.explosion(frame) else atlas?.sparkBurst
            ParticleKind.COIN_GLINT -> atlas?.coinGlint
            ParticleKind.SNOW -> null // Keep delicate falling snowflakes crisp & tiny
        }

        if (sprite != null && pt.x.isFinite() && pt.y.isFinite()) {
            val scaleMul = when (p.kind) {
                ParticleKind.DIRT, ParticleKind.SMOKE -> 4.6f + progress * 2.2f
                ParticleKind.SPARK -> 5.2f + progress * 1.8f
                ParticleKind.COIN_GLINT -> 3.8f + progress * 1.4f
                ParticleKind.TURBO_FLAME -> 3.4f
                ParticleKind.SNOW -> 2.0f
            }
            val drawW = (p.size * ppm * scaleMul).coerceIn(14f, 110f)
            val drawH = (drawW * (sprite.height.toFloat() / sprite.width.toFloat().coerceAtLeast(1f))).coerceAtLeast(1f)
            drawImage(
                image = sprite,
                dstOffset = IntOffset((pt.x - drawW * 0.5f).roundToInt(), (pt.y - drawH * 0.5f).roundToInt()),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                alpha = alpha * 0.92f
            )
        } else if (pt.x.isFinite() && pt.y.isFinite()) {
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = (p.size * ppm).coerceAtLeast(2f),
                center = pt
            )
        }
    }

    // 8b. High-Speed / Turbo Cyan Wind Speed Lines along upper/lower screen edges (asset16 fx_speed_lines)
    val speedKmh = hypot(v.vx, v.vy) * 3.6f
    val speedLineAlpha = when {
        v.turboActiveTime > 0f -> 0.52f
        speedKmh > 78f -> ((speedKmh - 78f) / 65f).coerceIn(0f, 0.42f)
        else -> 0f
    }
    if (speedLineAlpha > 0.02f) {
        atlas?.speedLines?.let { linesBmp ->
            val slideX = -((animTimeSeconds * 950f) % (w * 0.35f))
            val lineW = (w * 1.40f).roundToInt().coerceAtLeast(1)
            val lineH = (h * 0.16f).roundToInt().coerceAtLeast(1)
            drawImage(
                image = linesBmp,
                dstOffset = IntOffset(slideX.roundToInt(), (h * 0.08f).roundToInt()),
                dstSize = IntSize(lineW, lineH),
                alpha = speedLineAlpha
            )
            drawImage(
                image = linesBmp,
                dstOffset = IntOffset((slideX * 1.25f).roundToInt(), (h * 0.72f).roundToInt()),
                dstSize = IntSize(lineW, lineH),
                alpha = speedLineAlpha * 0.8f
            )
        }
    }

    // 9. Floating Stunt Popups
    for (pop in engine.popups) {
        val t = (pop.age / pop.duration).coerceIn(0f, 1f)
        val pt = worldToScreen(pop.worldX, pop.worldY + t * 2.1f)
        val alpha = (1f - t * t).coerceIn(0f, 1f)
        drawCanvasLabel(
            text = pop.text,
            x = pt.x,
            y = pt.y,
            textSizePx = (ppm * 0.52f).coerceIn(26f, 46f),
            color = pop.color.copy(alpha = alpha)
        )
        if (pop.subText.isNotBlank()) {
            drawCanvasLabel(
                text = pop.subText,
                x = pt.x,
                y = pt.y + (ppm * 0.44f).coerceIn(22f, 38f),
                textSizePx = (ppm * 0.38f).coerceIn(20f, 34f),
                color = Color.White.copy(alpha = alpha)
            )
        }
    }
}

private fun DrawScope.drawParallaxRidge(
    width: Float,
    height: Float,
    scrollX: Float,
    baseY: Float,
    amplitude: Float,
    freq: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(0f, height)
        var x = 0f
        val step = 22f
        while (x <= width + step) {
            val worldSample = x + scrollX * 36f
            val y = baseY -
                abs(sin(worldSample * freq)) * amplitude -
                cos(worldSample * freq * 2.3f) * amplitude * 0.28f
            lineTo(x, y)
            x += step
        }
        lineTo(width, height)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawGroundedSprite(
    bmp: ImageBitmap,
    base: Offset,
    targetHeightPx: Float,
    sinkFraction: Float = 0.06f
) {
    val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
    val hPx = targetHeightPx.coerceAtLeast(16f)
    val wPx = (hPx * aspect).coerceAtLeast(1f)
    drawImage(
        image = bmp,
        dstOffset = IntOffset(
            (base.x - wPx * 0.5f).roundToInt(),
            (base.y - hPx * (1f - sinkFraction)).roundToInt()
        ),
        dstSize = IntSize(wPx.roundToInt().coerceAtLeast(1), hPx.roundToInt().coerceAtLeast(1))
    )
}

private fun DrawScope.drawTerrainProp(
    type: PropType,
    base: Offset,
    ppm: Float,
    label: String,
    snowy: Boolean,
    atlas: GameSpriteAtlas?
) {
    when (type) {
        PropType.SIGNPOST -> {
            val isMajor = label.endsWith("00m") || label.endsWith("500m")
            val signBmp = if (isMajor) atlas?.propSignLg else atlas?.propSignSm
            if (signBmp != null) {
                val hPx = ppm * (if (isMajor) 1.95f else 1.68f)
                drawGroundedSprite(signBmp, base, hPx, sinkFraction = 0.04f)
                drawCanvasLabel(
                    text = label,
                    x = base.x,
                    y = base.y - hPx * 0.56f,
                    textSizePx = (ppm * (if (isMajor) 0.34f else 0.29f)).coerceIn(15f, 30f),
                    color = TrophyGold,
                    withOutline = true
                )
            }
        }
        PropType.PINE -> {
            val bmp = if (snowy) atlas?.propPineSnow else atlas?.propTree
            bmp?.let { drawGroundedSprite(it, base, ppm * 2.85f, sinkFraction = 0.05f) }
        }
        PropType.TREE -> {
            atlas?.propTree?.let { drawGroundedSprite(it, base, ppm * 2.75f, sinkFraction = 0.05f) }
        }
        PropType.BARN -> {
            atlas?.propBarn?.let { drawGroundedSprite(it, base, ppm * 3.15f, sinkFraction = 0.06f) }
        }
        PropType.CACTUS -> {
            atlas?.propCactus?.let { drawGroundedSprite(it, base, ppm * 2.35f, sinkFraction = 0.07f) }
        }
        PropType.ROCK -> {
            atlas?.obsRockSm?.let { drawGroundedSprite(it, base, ppm * 0.85f, sinkFraction = 0.14f) }
        }
        PropType.CRATER_FLAG -> {
            atlas?.propMoonFlag?.let { drawGroundedSprite(it, base, ppm * 2.25f, sinkFraction = 0.04f) }
        }
    }
}

private fun DrawScope.drawObstacleSprite(
    obs: TerrainObstacle,
    center: Offset,
    ppm: Float,
    stageId: String,
    atlas: GameSpriteAtlas?
) {
    val rPx = obs.radius * ppm
    val bmp: ImageBitmap? = when {
        stageId == GameCatalog.STAGE_FOREST && (obs.id % 2 == 0) -> atlas?.obsLog
        stageId == GameCatalog.STAGE_DESERT && (obs.id % 3 == 0) -> atlas?.obsRamp
        obs.radius < 0.38f -> atlas?.obsRockSm
        obs.radius < 0.52f -> atlas?.obsRockMd
        else -> atlas?.obsRockLg
    }
    if (bmp != null) {
        val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val drawH = (rPx * 2.15f).coerceAtLeast(18f)
        val drawW = (drawH * aspect).coerceAtLeast(1f)
        drawImage(
            image = bmp,
            dstOffset = IntOffset(
                (center.x - drawW * 0.5f).roundToInt(),
                (center.y - drawH * 0.56f).roundToInt()
            ),
            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
        )
    } else {
        drawCircle(color = Color(0xFF2B3D4E), radius = rPx, center = center)
        drawCircle(color = Color(0xFF0E1722), radius = rPx, center = center, style = Stroke(2.5f))
    }
}

private fun DrawScope.drawFinishArch(base: Offset, ppm: Float, atlas: GameSpriteAtlas?) {
    val archBmp = atlas?.propFinishArch
    if (archBmp != null) {
        drawGroundedSprite(archBmp, base, ppm * 4.15f, sinkFraction = 0.03f)
        return
    }
    val poleH = ppm * 4.0f
    drawRect(
        color = Color(0xFFCBD5E1),
        topLeft = Offset(base.x - ppm * 0.14f, base.y - poleH),
        size = androidx.compose.ui.geometry.Size(ppm * 0.28f, poleH)
    )
}

private fun DrawScope.drawCoinItem(
    center: Offset,
    radius: Float,
    value: Int,
    phase: Float,
    atlas: GameSpriteAtlas?
) {
    val coinBmp = atlas?.coinSprite(value)
    val scaleX = (0.62f + 0.38f * abs(cos(phase * 2.3f))).coerceIn(0.55f, 1f)
    if (coinBmp != null) {
        val sizePx = radius * (if (value >= 150) 2.35f else 2.0f)
        val drawW = (sizePx * scaleX).roundToInt().coerceAtLeast(10)
        val drawH = sizePx.roundToInt().coerceAtLeast(10)
        drawImage(
            image = coinBmp,
            dstOffset = IntOffset((center.x - drawW * 0.5f).roundToInt(), (center.y - drawH * 0.5f).roundToInt()),
            dstSize = IntSize(drawW, drawH)
        )
        if (scaleX > 0.78f && value >= 25) {
            drawCanvasLabel(
                text = value.toString(),
                x = center.x,
                y = center.y + radius * 0.26f,
                textSizePx = (radius * 0.72f).coerceIn(11f, 20f),
                color = Color(0xFF3A1C00),
                withOutline = false
            )
        }
        return
    }
    drawCircle(color = TrophyGold, radius = radius, center = center)
}

private fun DrawScope.drawFuelCanister(
    center: Offset,
    sizePx: Float,
    phase: Float,
    atlas: GameSpriteAtlas?
) {
    val pulse = 1.0f + sin(phase * 4.5f) * 0.06f
    val fuelBmp = atlas?.fuelSprite
    if (fuelBmp != null) {
        val hPx = sizePx * 2.05f * pulse
        val wPx = hPx * (fuelBmp.width.toFloat() / fuelBmp.height.toFloat())
        drawCircle(
            color = Color(0x38FF5252),
            radius = sizePx * 1.15f * pulse,
            center = center
        )
        drawImage(
            image = fuelBmp,
            dstOffset = IntOffset((center.x - wPx * 0.5f).roundToInt(), (center.y - hPx * 0.5f).roundToInt()),
            dstSize = IntSize(wPx.roundToInt(), hPx.roundToInt())
        )
        return
    }
    drawCircle(color = Color.Red, radius = sizePx * 0.6f, center = center)
}

private fun DrawScope.drawCanvasLabel(
    text: String,
    x: Float,
    y: Float,
    textSizePx: Float,
    color: Color,
    withOutline: Boolean = true
) {
    val canvas = drawContext.canvas.nativeCanvas
    if (withOutline) {
        val strokePaint = Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            textSize = textSizePx
            textLocale = java.util.Locale.US
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = textSizePx * 0.18f
            this.color = android.graphics.Color.argb(
                (color.alpha * 255).toInt().coerceIn(0, 255),
                10, 18, 28
            )
        }
        canvas.drawText(text, x, y, strokePaint)
    }
    val fillPaint = Paint().apply {
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        textSize = textSizePx
        textLocale = java.util.Locale.US
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.FILL
        this.color = color.toArgb()
    }
    canvas.drawText(text, x, y, fillPaint)
}
