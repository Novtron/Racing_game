package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.GameCatalog
import com.example.data.VehicleBodyStyle
import com.example.ui.theme.TrophyGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val InkBlack = Color(0xFF0B111A)
private val TireRubber = Color(0xFF1A2029)
private val RimSilver = Color(0xFFB8C7D4)
private val HoloCyan = Color(0xFF38BDF8)
private val HoloBright = Color(0xFF99F6FF)
private val AmberVisor = Color(0xFFFF9800)

private data class VehicleSpriteLayout(
    val widthFactor: Float,
    val centerOffsetYFactor: Float,
    val driverSeatXFactor: Float,
    val driverSeatYFactor: Float,
    val driverScale: Float,
    val drawDriverInFrontOfBody: Boolean,
    val enclosedCabin: Boolean = false,
    val headlightXNorm: Float, // relative to drawW from center
    val headlightYNorm: Float, // relative to drawH from sprite center
    val exhaustXNorm: Float,
    val exhaustYNorm: Float,
    val wingXNorm: Float,
    val wingYNorm: Float,
    val magnetXNorm: Float,
    val magnetYNorm: Float,
    val cageXNorm: Float,
    val cageYNorm: Float
)

private fun layoutForStyle(style: VehicleBodyStyle): VehicleSpriteLayout = when (style) {
    VehicleBodyStyle.JEEP -> VehicleSpriteLayout(
        widthFactor = 1.18f,
        centerOffsetYFactor = -0.26f,
        driverSeatXFactor = -0.07f,
        driverSeatYFactor = -0.22f,
        driverScale = 0.72f,
        drawDriverInFrontOfBody = false,
        enclosedCabin = false,
        headlightXNorm = 0.46f,
        headlightYNorm = 0.02f,
        exhaustXNorm = -0.49f,
        exhaustYNorm = 0.28f,
        wingXNorm = -0.43f,
        wingYNorm = -0.48f,
        magnetXNorm = -0.26f,
        magnetYNorm = -0.48f,
        cageXNorm = -0.06f,
        cageYNorm = -0.34f
    )
    VehicleBodyStyle.MOTOCROSS -> VehicleSpriteLayout(
        widthFactor = 1.24f,
        centerOffsetYFactor = -0.28f,
        driverSeatXFactor = -0.08f,
        driverSeatYFactor = -0.58f,
        driverScale = 0.96f,
        drawDriverInFrontOfBody = true,
        enclosedCabin = false,
        headlightXNorm = 0.30f,
        headlightYNorm = -0.25f,
        exhaustXNorm = -0.42f,
        exhaustYNorm = -0.06f,
        wingXNorm = -0.40f,
        wingYNorm = -0.26f,
        magnetXNorm = -0.24f,
        magnetYNorm = -0.24f,
        cageXNorm = -0.04f,
        cageYNorm = -0.62f
    )
    VehicleBodyStyle.DUNE_BUGGY -> VehicleSpriteLayout(
        widthFactor = 1.16f,
        centerOffsetYFactor = -0.24f,
        driverSeatXFactor = -0.01f,
        driverSeatYFactor = -0.18f,
        driverScale = 0.72f,
        drawDriverInFrontOfBody = false,
        enclosedCabin = false,
        headlightXNorm = 0.47f,
        headlightYNorm = 0.08f,
        exhaustXNorm = -0.47f,
        exhaustYNorm = -0.02f,
        wingXNorm = -0.40f,
        wingYNorm = -0.38f,
        magnetXNorm = -0.18f,
        magnetYNorm = -0.50f,
        cageXNorm = -0.02f,
        cageYNorm = -0.36f
    )
    VehicleBodyStyle.SPORTS_CAR -> VehicleSpriteLayout(
        widthFactor = 1.15f,
        centerOffsetYFactor = -0.08f,
        driverSeatXFactor = -0.04f,
        driverSeatYFactor = -0.10f,
        driverScale = 0.50f,
        drawDriverInFrontOfBody = false,
        enclosedCabin = true,
        headlightXNorm = 0.46f,
        headlightYNorm = 0.08f,
        exhaustXNorm = -0.49f,
        exhaustYNorm = 0.25f,
        wingXNorm = -0.44f,
        wingYNorm = -0.46f,
        magnetXNorm = -0.10f,
        magnetYNorm = -0.48f,
        cageXNorm = -0.04f,
        cageYNorm = -0.30f
    )
    VehicleBodyStyle.MONSTER_TRUCK -> VehicleSpriteLayout(
        widthFactor = 1.16f,
        centerOffsetYFactor = -0.34f,
        driverSeatXFactor = 0.02f,
        driverSeatYFactor = -0.30f,
        driverScale = 0.72f,
        drawDriverInFrontOfBody = false,
        enclosedCabin = false,
        headlightXNorm = 0.46f,
        headlightYNorm = 0.03f,
        exhaustXNorm = -0.49f,
        exhaustYNorm = 0.22f,
        wingXNorm = -0.42f,
        wingYNorm = -0.32f,
        magnetXNorm = -0.24f,
        magnetYNorm = -0.34f,
        cageXNorm = 0.02f,
        cageYNorm = -0.42f
    )
}

private fun DrawScope.drawBitmapCentered(
    bmp: ImageBitmap,
    center: Offset,
    widthPx: Float,
    heightPx: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null
) {
    val w = widthPx.roundToInt().coerceAtLeast(1)
    val h = heightPx.roundToInt().coerceAtLeast(1)
    drawImage(
        image = bmp,
        dstOffset = IntOffset((center.x - w * 0.5f).roundToInt(), (center.y - h * 0.5f).roundToInt()),
        dstSize = IntSize(w, h),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = colorFilter
    )
}

/**
 * Draws a concentric rotating wheel sprite (plus high-speed blue motion-blur crossfade or hologram mode).
 */
fun DrawScope.drawWheel(
    center: Offset,
    radiusPx: Float,
    angleRad: Float,
    isMonster: Boolean = false,
    isGhostHologram: Boolean = false,
    sprite: ImageBitmap? = null,
    spinBlurSprite: ImageBitmap? = null,
    angularSpeedRadPerSec: Float = 0f,
    alpha: Float = 1f
) {
    val deg = (-angleRad * 180f / PI.toFloat())
    if (sprite != null) {
        // Slight 1.07x scale compensates for outer tire lug reliefs so tread kisses ground cleanly
        val diameter = radiusPx * 2.14f
        withTransform({
            rotate(degrees = deg, pivot = center)
        }) {
            drawBitmapCentered(
                bmp = sprite,
                center = center,
                widthPx = diameter,
                heightPx = diameter,
                alpha = if (isGhostHologram) 0.72f * alpha else alpha
            )
            // High-speed motion blur wheel crossfade when spinning fast!
            val spinAlpha = ((abs(angularSpeedRadPerSec) - 20f) / 26f).coerceIn(0f, 0.78f)
            if (!isGhostHologram && spinBlurSprite != null && spinAlpha > 0.04f) {
                drawBitmapCentered(
                    bmp = spinBlurSprite,
                    center = center,
                    widthPx = diameter * 1.04f,
                    heightPx = diameter * 1.04f,
                    alpha = spinAlpha * alpha
                )
            }
        }
        return
    }

    // Procedural fallback when no atlas is bound
    val rubberColor = if (isGhostHologram) HoloCyan.copy(alpha = 0.28f) else TireRubber
    val outlineColor = if (isGhostHologram) HoloBright.copy(alpha = 0.72f) else InkBlack
    withTransform({ rotate(degrees = deg, pivot = center) }) {
        drawCircle(color = rubberColor, radius = radiusPx, center = center)
        drawCircle(color = outlineColor, radius = radiusPx, center = center, style = Stroke(width = (radiusPx * 0.12f).coerceAtLeast(2f)))
        drawCircle(color = if (isGhostHologram) HoloCyan.copy(alpha = 0.36f) else RimSilver, radius = radiusPx * 0.48f, center = center)
        drawCircle(color = if (isGhostHologram) HoloBright else TrophyGold, radius = radiusPx * 0.10f, center = center)
    }
}

/**
 * Purely visual per-vehicle suspension anchor & proportion configuration.
 * Coordinates are in chassis-local meters (+X forward, +Y UP in world space)
 * so shocks sit cleanly inside wheel arches without poking out of fenders or hiding behind tires.
 */
data class VehicleSuspensionVisualSpec(
    val rearInwardOffsetX: Float,   // shifts rear upper shock tower slightly forward/inboard
    val frontInwardOffsetX: Float,  // shifts front upper shock tower slightly rearward/inboard
    val rearMountLocalY: Float,     // world +Y relative to chassis center
    val frontMountLocalY: Float,    // world +Y relative to chassis center
    val minShockWidthMeters: Float,
    val maxShockWidthMeters: Float,
    val lengthOverscan: Float,
    val showWishbone: Boolean,
    val wishboneHeightMeters: Float,
    val wishboneInnerReachMeters: Float
)

fun suspensionVisualSpecFor(style: VehicleBodyStyle): VehicleSuspensionVisualSpec = when (style) {
    VehicleBodyStyle.JEEP -> VehicleSuspensionVisualSpec(
        rearInwardOffsetX = 0.08f,
        frontInwardOffsetX = 0.08f,
        rearMountLocalY = 0.06f,
        frontMountLocalY = 0.05f,
        minShockWidthMeters = 0.20f,
        maxShockWidthMeters = 0.28f,
        lengthOverscan = 1.04f,
        showWishbone = true,
        wishboneHeightMeters = 0.28f,
        wishboneInnerReachMeters = 0.44f
    )
    VehicleBodyStyle.MOTOCROSS -> VehicleSuspensionVisualSpec(
        // Slim, proportionate motorcycle rear monoshock & front fork tube tucked under fenders
        rearInwardOffsetX = 0.22f,
        frontInwardOffsetX = 0.22f,
        rearMountLocalY = 0.12f,
        frontMountLocalY = 0.20f,
        minShockWidthMeters = 0.11f,
        maxShockWidthMeters = 0.16f,
        lengthOverscan = 1.00f,
        showWishbone = false,
        wishboneHeightMeters = 0f,
        wishboneInnerReachMeters = 0f
    )
    VehicleBodyStyle.DUNE_BUGGY -> VehicleSuspensionVisualSpec(
        rearInwardOffsetX = 0.22f,
        frontInwardOffsetX = 0.22f,
        rearMountLocalY = 0.14f,
        frontMountLocalY = 0.12f,
        minShockWidthMeters = 0.24f,
        maxShockWidthMeters = 0.36f,
        lengthOverscan = 1.04f,
        showWishbone = true,
        wishboneHeightMeters = 0.30f,
        wishboneInnerReachMeters = 0.48f
    )
    VehicleBodyStyle.SPORTS_CAR -> VehicleSuspensionVisualSpec(
        // Visible low-profile racing coilover inside wheel wells without protruding above hood/fender
        rearInwardOffsetX = 0.06f,
        frontInwardOffsetX = 0.06f,
        rearMountLocalY = 0.12f,
        frontMountLocalY = 0.12f,
        minShockWidthMeters = 0.17f,
        maxShockWidthMeters = 0.24f,
        lengthOverscan = 1.02f,
        showWishbone = true,
        wishboneHeightMeters = 0.20f,
        wishboneInnerReachMeters = 0.36f
    )
    VehicleBodyStyle.MONSTER_TRUCK -> VehicleSuspensionVisualSpec(
        // Tall heavy-duty lifted off-road shocks & heavy control arms visible in lifted wheel wells
        rearInwardOffsetX = 0.14f,
        frontInwardOffsetX = 0.14f,
        rearMountLocalY = 0.14f,
        frontMountLocalY = 0.14f,
        minShockWidthMeters = 0.24f,
        maxShockWidthMeters = 0.36f,
        lengthOverscan = 1.05f,
        showWishbone = true,
        wishboneHeightMeters = 0.34f,
        wishboneInnerReachMeters = 0.52f
    )
}

/**
 * Shared visual suspension renderer used in both live races ([WorldRenderer]) and garage previews
 * ([VehiclePreviewStage]) so all 5 vehicles display consistent, well-proportioned shocks.
 */
fun DrawScope.drawVehicleSuspension(
    chassisCenterPx: Offset,
    thetaRad: Float,
    bodyStyle: VehicleBodyStyle,
    wheelbaseMeters: Float,
    comOffsetXMeters: Float,
    rearWheelPx: Offset,
    frontWheelPx: Offset,
    rearCompressionRatio: Float,
    frontCompressionRatio: Float,
    suspensionLevel: Int,
    ppm: Float,
    atlas: GameSpriteAtlas?,
    alpha: Float = 1f,
    isGhostHologram: Boolean = false
) {
    val vis = suspensionVisualSpecFor(bodyStyle)
    val cosT = cos(thetaRad)
    val sinT = sin(thetaRad)
    val halfWB = wheelbaseMeters * 0.5f

    // Chassis-local (+X forward, +Y UP) -> Screen (+X right, +Y DOWN)
    fun localToScreen(localX: Float, localY: Float): Offset {
        val worldDx = localX * cosT - localY * sinT
        val worldDy = localX * sinT + localY * cosT
        return Offset(
            x = chassisCenterPx.x + worldDx * ppm,
            y = chassisCenterPx.y - worldDy * ppm
        )
    }

    val rearMountPx = localToScreen(
        localX = -halfWB - comOffsetXMeters + vis.rearInwardOffsetX,
        localY = vis.rearMountLocalY
    )
    val frontMountPx = localToScreen(
        localX = +halfWB - comOffsetXMeters - vis.frontInwardOffsetX,
        localY = vis.frontMountLocalY
    )

    val wishboneSprite = if (vis.showWishbone && !isGhostHologram) atlas?.wishboneArm else null
    val rearShock = atlas?.vehicleShock(bodyStyle, rearCompressionRatio, suspensionLevel)
    val frontShock = atlas?.vehicleShock(bodyStyle, frontCompressionRatio, suspensionLevel)

    drawSuspensionStrut(
        mountPx = rearMountPx,
        wheelPx = rearWheelPx,
        ppm = ppm,
        isGhostHologram = isGhostHologram,
        shockSprite = rearShock,
        wishboneSprite = wishboneSprite,
        isFront = false,
        alpha = alpha,
        minWidthMeters = vis.minShockWidthMeters,
        maxWidthMeters = vis.maxShockWidthMeters,
        lengthOverscan = vis.lengthOverscan,
        wishboneHeightMeters = vis.wishboneHeightMeters,
        wishboneInnerReachMeters = vis.wishboneInnerReachMeters
    )
    drawSuspensionStrut(
        mountPx = frontMountPx,
        wheelPx = frontWheelPx,
        ppm = ppm,
        isGhostHologram = isGhostHologram,
        shockSprite = frontShock,
        wishboneSprite = wishboneSprite,
        isFront = true,
        alpha = alpha,
        minWidthMeters = vis.minShockWidthMeters,
        maxWidthMeters = vis.maxShockWidthMeters,
        lengthOverscan = vis.lengthOverscan,
        wishboneHeightMeters = vis.wishboneHeightMeters,
        wishboneInnerReachMeters = vis.wishboneInnerReachMeters
    )
}

/**
 * Draws a real telescoping coilover / fork suspension strut stretched cleanly between chassis mount and wheel hub.
 */
fun DrawScope.drawSuspensionStrut(
    mountPx: Offset,
    wheelPx: Offset,
    ppm: Float,
    isGhostHologram: Boolean = false,
    shockSprite: ImageBitmap? = null,
    wishboneSprite: ImageBitmap? = null,
    isFront: Boolean = false,
    alpha: Float = 1f,
    minWidthMeters: Float = 0.18f,
    maxWidthMeters: Float = 0.34f,
    lengthOverscan: Float = 1.04f,
    wishboneHeightMeters: Float = 0.28f,
    wishboneInnerReachMeters: Float = 0.42f
) {
    val dx = wheelPx.x - mountPx.x
    val dy = wheelPx.y - mountPx.y
    val len = hypot(dx, dy).coerceAtLeast(6f)
    val angleDeg = (atan2(dy, dx) * 180f / PI.toFloat()) - 90f
    val mid = Offset((mountPx.x + wheelPx.x) * 0.5f, (mountPx.y + wheelPx.y) * 0.5f)

    // Optional lower wishbone / A-arm linkage connecting inner subframe to wheel hub
    if (!isGhostHologram && wishboneSprite != null && wishboneHeightMeters > 0f) {
        val innerAnchor = Offset(
            x = mountPx.x + (if (isFront) -ppm * wishboneInnerReachMeters else ppm * wishboneInnerReachMeters),
            y = wheelPx.y - ppm * 0.12f
        )
        val armDx = wheelPx.x - innerAnchor.x
        val armDy = wheelPx.y - innerAnchor.y
        val armLen = hypot(armDx, armDy).coerceAtLeast(8f)
        val armDeg = atan2(armDy, armDx) * 180f / PI.toFloat()
        val armMid = Offset((innerAnchor.x + wheelPx.x) * 0.5f, (innerAnchor.y + wheelPx.y) * 0.5f)
        withTransform({
            translate(armMid.x, armMid.y)
            rotate(armDeg, Offset.Zero)
            if (!isFront) scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawBitmapCentered(
                bmp = wishboneSprite,
                center = Offset.Zero,
                widthPx = armLen * 1.02f,
                heightPx = (ppm * wishboneHeightMeters).coerceAtLeast(8f),
                alpha = 0.90f * alpha
            )
        }
    }

    if (shockSprite != null && !isGhostHologram) {
        val aspect = shockSprite.width.toFloat() / shockSprite.height.toFloat().coerceAtLeast(1f)
        val drawH = (len * lengthOverscan).coerceAtLeast(ppm * 0.30f)
        val minW = (ppm * minWidthMeters).coerceAtLeast(5f)
        val maxW = (ppm * maxWidthMeters).coerceAtLeast(minW)
        val drawW = (drawH * aspect).coerceIn(minW, maxW)
        withTransform({
            translate(mid.x, mid.y)
            rotate(angleDeg, Offset.Zero)
        }) {
            drawBitmapCentered(
                bmp = shockSprite,
                center = Offset.Zero,
                widthPx = drawW,
                heightPx = drawH,
                alpha = alpha
            )
        }
        return
    }

    // Fallback metallic strut + coil
    drawLine(
        color = if (isGhostHologram) HoloBright.copy(alpha = 0.55f) else Color(0xFF94A3B8),
        start = mountPx,
        end = wheelPx,
        strokeWidth = (ppm * 0.08f).coerceAtLeast(2.0f),
        cap = StrokeCap.Round
    )
    val nx = -dy / len
    val ny = dx / len
    val coils = 4
    val coilWidth = (ppm * minWidthMeters * 0.55f).coerceAtLeast(2.4f)
    val path = Path().apply {
        moveTo(mountPx.x, mountPx.y)
        for (i in 1 until coils * 2) {
            val t = i.toFloat() / (coils * 2)
            val side = if (i % 2 == 1) 1f else -1f
            lineTo(mountPx.x + dx * t + nx * coilWidth * side, mountPx.y + dy * t + ny * coilWidth * side)
        }
        lineTo(wheelPx.x, wheelPx.y)
    }
    drawPath(
        path = path,
        color = if (isGhostHologram) HoloCyan.copy(alpha = 0.7f) else TrophyGold,
        style = Stroke(width = (ppm * 0.055f).coerceAtLeast(1.6f), join = StrokeJoin.Round)
    )
}

/**
 * Draws the complete glowing cyan hologram ghost rival using asset06 sprites!
 */
fun DrawScope.drawGhostHologramVehicle(
    centerPx: Offset,
    rearWheelPx: Offset,
    frontWheelPx: Offset,
    thetaRad: Float,
    wheelAngleRad: Float,
    bodyStyle: VehicleBodyStyle,
    chassisWidthMeters: Float,
    chassisHeightMeters: Float,
    wheelRadiusMeters: Float,
    ppm: Float,
    atlas: GameSpriteAtlas?
) {
    val ghostBody = atlas?.ghostBody(bodyStyle)
    val ghostWheel = atlas?.ghostWheel(bodyStyle)
    if (ghostBody != null) {
        val w = chassisWidthMeters * ppm * 1.15f
        val aspect = ghostBody.width.toFloat() / ghostBody.height.toFloat().coerceAtLeast(1f)
        val h = w / aspect
        withTransform({
            translate(centerPx.x, centerPx.y)
            rotate(degrees = -thetaRad * 180f / PI.toFloat(), pivot = Offset.Zero)
        }) {
            drawCircle(
                color = HoloCyan.copy(alpha = 0.14f),
                radius = w * 0.56f,
                center = Offset(0f, -h * 0.12f)
            )
            drawBitmapCentered(
                bmp = ghostBody,
                center = Offset(0f, -h * 0.08f),
                widthPx = w,
                heightPx = h,
                alpha = 0.72f
            )
        }
        // Subtle spinning hologram wheel highlights synced to rival wheel rotation
        if (ghostWheel != null) {
            drawWheel(
                center = rearWheelPx,
                radiusPx = wheelRadiusMeters * ppm * 0.92f,
                angleRad = wheelAngleRad,
                isGhostHologram = true,
                sprite = ghostWheel,
                alpha = 0.45f
            )
            drawWheel(
                center = frontWheelPx,
                radiusPx = wheelRadiusMeters * ppm * 0.92f,
                angleRad = wheelAngleRad,
                isGhostHologram = true,
                sprite = ghostWheel,
                alpha = 0.45f
            )
        }
        return
    }

    // Fallback procedural ghost
    drawVehicleChassisAndDriver(
        centerPx = centerPx,
        thetaRad = thetaRad,
        bodyStyle = bodyStyle,
        chassisWidthMeters = chassisWidthMeters,
        chassisHeightMeters = chassisHeightMeters,
        ppm = ppm,
        paintIndex = 0,
        paintColor = HoloCyan,
        driverSuitIndex = 0,
        driverHelmetIndex = 0,
        driverHeadTilt = 0f,
        driverDown = false,
        equippedPart = GameCatalog.PART_NONE,
        rollcageHitsLeft = 0,
        turboActive = false,
        alpha = 0.48f,
        showHeadlight = false,
        isGhostHologram = true
    )
    drawWheel(rearWheelPx, wheelRadiusMeters * ppm, wheelAngleRad, isGhostHologram = true)
    drawWheel(frontWheelPx, wheelRadiusMeters * ppm, wheelAngleRad, isGhostHologram = true)
}

/**
 * Draws the vehicle chassis sprite, modular/animated driver, mounted tuning parts,
 * volumetric headlight beam, turbo plasma flame, magnet aura, and rollcage shield!
 */
fun DrawScope.drawVehicleChassisAndDriver(
    centerPx: Offset,
    thetaRad: Float,
    bodyStyle: VehicleBodyStyle,
    chassisWidthMeters: Float,
    chassisHeightMeters: Float,
    ppm: Float,
    paintIndex: Int = 0,
    paintColor: Color,
    driverSuitIndex: Int = 0,
    driverHelmetIndex: Int = 0,
    driverHeadTilt: Float,
    driverDown: Boolean,
    equippedPart: String,
    rollcageHitsLeft: Int,
    turboActive: Boolean,
    alpha: Float = 1f,
    showHeadlight: Boolean = false,
    isGhostHologram: Boolean = false,
    atlas: GameSpriteAtlas? = null,
    animTimeSeconds: Float = 0f,
    isAirborne: Boolean = false,
    isVictory: Boolean = false,
    wheelieStrength: Float = 0f,
    accelStrength: Float = 0f,
    impactStrength: Float = 0f
) {
    val w = chassisWidthMeters * ppm
    val h = chassisHeightMeters * ppm
    val layout = layoutForStyle(bodyStyle)

    val useVariantB = (paintIndex % 2) == 1
    val bodySprite = if (!isGhostHologram) atlas?.vehicleBody(bodyStyle, useVariantB) else null

    val drawW = w * layout.widthFactor
    val bodyAspect = if (bodySprite != null) {
        bodySprite.width.toFloat() / bodySprite.height.toFloat().coerceAtLeast(1f)
    } else {
        2.5f
    }
    val drawH = drawW / bodyAspect
    val bodyCenterY = h * layout.centerOffsetYFactor

    // Apply subtle color tint only for custom paint indices >= 2 so original A/B liveries stay 100% pristine!
    val bodyTint: ColorFilter? = if (paintIndex >= 2) {
        ColorFilter.tint(
            color = Color(
                red = 0.60f + paintColor.red * 0.40f,
                green = 0.60f + paintColor.green * 0.40f,
                blue = 0.60f + paintColor.blue * 0.40f,
                alpha = 1f
            ),
            blendMode = BlendMode.Modulate
        )
    } else null

    withTransform({
        translate(left = centerPx.x, top = centerPx.y)
        rotate(degrees = -thetaRad * 180f / PI.toFloat(), pivot = Offset.Zero)
    }) {
        // 1. Volumetric Headlight Beam (asset16 fx_headlight_beam) projecting ahead!
        if (showHeadlight && !isGhostHologram) {
            val lampX = drawW * layout.headlightXNorm
            val lampY = bodyCenterY + drawH * layout.headlightYNorm
            val beamBmp = atlas?.headlightBeam
            if (beamBmp != null) {
                val beamW = (w * 3.15f).coerceAtLeast(1f)
                val beamH = (beamW * (beamBmp.height.toFloat() / beamBmp.width.toFloat().coerceAtLeast(1f)) * 1.35f).coerceAtLeast(1f)
                drawImage(
                    image = beamBmp,
                    dstOffset = IntOffset((lampX - beamW * 0.08f).roundToInt(), (lampY - beamH * 0.48f).roundToInt()),
                    dstSize = IntSize(beamW.roundToInt().coerceAtLeast(1), beamH.roundToInt().coerceAtLeast(1)),
                    alpha = 0.78f * alpha
                )
            } else {
                val beamLen = w * 3.0f
                val beamPath = Path().apply {
                    moveTo(lampX, lampY - h * 0.12f)
                    lineTo(lampX + beamLen, lampY - h * 0.90f)
                    lineTo(lampX + beamLen, lampY + h * 1.10f)
                    lineTo(lampX, lampY + h * 0.14f)
                    close()
                }
                drawPath(
                    path = beamPath,
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0xFFFFF8DC).copy(alpha = 0.52f),
                        0.4f to Color(0xFFFFE4A8).copy(alpha = 0.22f),
                        1.0f to Color.Transparent,
                        startX = lampX,
                        endX = lampX + beamLen
                    )
                )
            }
        }

        // 2. Magnet Golden Aura Ring (asset16 fx_magnet_aura)
        if (equippedPart == GameCatalog.PART_MAGNET && !isGhostHologram && alpha > 0.85f) {
            val aura = atlas?.magnetAura
            val pulse = 1.0f + sin(animTimeSeconds * 5.2f) * 0.06f
            if (aura != null) {
                val auraW = w * 1.72f * pulse
                val auraH = auraW * (aura.height.toFloat() / aura.width.toFloat())
                drawBitmapCentered(
                    bmp = aura,
                    center = Offset(0f, bodyCenterY * 0.4f),
                    widthPx = auraW,
                    heightPx = auraH,
                    alpha = 0.72f
                )
            } else {
                drawCircle(color = TrophyGold.copy(alpha = 0.35f), radius = w * 0.9f, center = Offset.Zero, style = Stroke(2.5f))
            }
        }

        // 3. Monster Truck heavy undercarriage sway bar (asset05 veh_monster_swaybar)
        if (bodyStyle == VehicleBodyStyle.MONSTER_TRUCK && !isGhostHologram) {
            atlas?.monsterSwaybar?.let { bar ->
                val barW = w * 0.56f
                val barH = barW * (bar.height.toFloat() / bar.width.toFloat())
                drawBitmapCentered(
                    bmp = bar,
                    center = Offset(0f, h * 0.28f),
                    widthPx = barW,
                    heightPx = barH,
                    alpha = alpha
                )
            }
        }

        // 4. Mounted Flight Wings (asset09 tuning_wings) behind rear deck
        if (equippedPart == GameCatalog.PART_WINGS && !isGhostHologram) {
            atlas?.tuningPartMounted(GameCatalog.PART_WINGS)?.let { wingBmp ->
                val wingW = ppm * 1.18f
                val wingH = wingW * (wingBmp.height.toFloat() / wingBmp.width.toFloat())
                drawBitmapCentered(
                    bmp = wingBmp,
                    center = Offset(drawW * layout.wingXNorm, bodyCenterY + drawH * layout.wingYNorm),
                    widthPx = wingW,
                    heightPx = wingH,
                    alpha = alpha
                )
            }
        }

        // 5. Mounted Coin Magnet (asset09 tuning_magnet)
        if (equippedPart == GameCatalog.PART_MAGNET && !isGhostHologram) {
            atlas?.tuningPartMounted(GameCatalog.PART_MAGNET)?.let { magBmp ->
                val magW = ppm * 0.68f
                val magH = magW * (magBmp.height.toFloat() / magBmp.width.toFloat())
                drawBitmapCentered(
                    bmp = magBmp,
                    center = Offset(drawW * layout.magnetXNorm, bodyCenterY + drawH * layout.magnetYNorm),
                    widthPx = magW,
                    heightPx = magH,
                    alpha = alpha
                )
            }
        }

        // 6. Mounted Overcharged Turbo Jet (asset09 tuning_turbo_rear) + Animated Blue Plasma Flame (asset13 fx_turbo_0..3)
        val exhaustX = drawW * layout.exhaustXNorm
        val exhaustY = bodyCenterY + drawH * layout.exhaustYNorm
        if (equippedPart == GameCatalog.PART_TURBO && !isGhostHologram) {
            atlas?.tuningPartMounted(GameCatalog.PART_TURBO)?.let { turboBmp ->
                val tw = ppm * 0.88f
                val th = tw * (turboBmp.height.toFloat() / turboBmp.width.toFloat())
                drawBitmapCentered(
                    bmp = turboBmp,
                    center = Offset(exhaustX - tw * 0.10f, exhaustY - th * 0.08f),
                    widthPx = tw,
                    heightPx = th,
                    alpha = alpha
                )
            }
        }
        if (turboActive && !isGhostHologram) {
            val frame = ((animTimeSeconds * 24f).toInt()) % 4
            val flameBmp = atlas?.turboFlame(frame)
            if (flameBmp != null) {
                val flameW = (ppm * (1.85f + sin(animTimeSeconds * 38f) * 0.16f)).coerceAtLeast(1f)
                val flameH = (flameW * (flameBmp.height.toFloat() / flameBmp.width.toFloat().coerceAtLeast(1f))).coerceAtLeast(1f)
                drawImage(
                    image = flameBmp,
                    dstOffset = IntOffset(
                        (exhaustX - flameW * 0.98f).roundToInt(),
                        (exhaustY - flameH * 0.50f).roundToInt()
                    ),
                    dstSize = IntSize(flameW.roundToInt().coerceAtLeast(1), flameH.roundToInt().coerceAtLeast(1)),
                    alpha = 0.96f * alpha
                )
            }
        }

        val seatCenter = Offset(w * layout.driverSeatXFactor, h * layout.driverSeatYFactor)

        // Draw rider inside open cab/rollcage frames (Jeep, Buggy, Monster Truck);
        // keep enclosed-roof Sports Car driver safely hidden inside the closed cockpit!
        if (!layout.drawDriverInFrontOfBody && !(layout.enclosedCabin && bodySprite != null)) {
            drawSpriteDriver(
                seatCenter = seatCenter,
                ppm = ppm * layout.driverScale,
                suitIndex = driverSuitIndex,
                helmetIndex = driverHelmetIndex,
                headTilt = driverHeadTilt,
                driverDown = driverDown,
                isAirborne = isAirborne,
                isVictory = isVictory,
                wheelieStrength = wheelieStrength,
                accelStrength = accelStrength,
                impactStrength = impactStrength,
                thetaRad = thetaRad,
                isMotocross = false,
                alpha = alpha,
                atlas = atlas
            )
        }

        // 7. Real Painted Vehicle Chassis Sprite (asset01..05)
        if (bodySprite != null) {
            drawBitmapCentered(
                bmp = bodySprite,
                center = Offset(0f, bodyCenterY),
                widthPx = drawW,
                heightPx = drawH,
                alpha = alpha,
                colorFilter = bodyTint
            )
        } else {
            // Simple fallback silhouette if atlas is null (headless test)
            drawRect(
                color = paintColor.copy(alpha = alpha),
                topLeft = Offset(-w * 0.48f, -h * 0.35f),
                size = Size(w * 0.96f, h * 0.7f)
            )
        }

        // Draw motocross rider straddling in front of the dirt bike frame
        if (layout.drawDriverInFrontOfBody) {
            drawSpriteDriver(
                seatCenter = seatCenter,
                ppm = ppm * layout.driverScale,
                suitIndex = driverSuitIndex,
                helmetIndex = driverHelmetIndex,
                headTilt = driverHeadTilt,
                driverDown = driverDown,
                isAirborne = isAirborne,
                isVictory = isVictory,
                wheelieStrength = wheelieStrength,
                accelStrength = accelStrength,
                impactStrength = impactStrength,
                thetaRad = thetaRad,
                isMotocross = true,
                alpha = alpha,
                atlas = atlas
            )
        }

        // 8. Mounted Orange Steel Rollcage (asset09 tuning_rollcage) + Energy Shield Dome (asset15 fx_rollcage_shield)
        if (rollcageHitsLeft > 0 && equippedPart == GameCatalog.PART_ROLLCAGE && !isGhostHologram) {
            val cageCenter = Offset(drawW * layout.cageXNorm, bodyCenterY + drawH * layout.cageYNorm)
            atlas?.tuningPartMounted(GameCatalog.PART_ROLLCAGE)?.let { cageBmp ->
                val cw = w * 0.56f
                val ch = cw * (cageBmp.height.toFloat() / cageBmp.width.toFloat())
                drawBitmapCentered(
                    bmp = cageBmp,
                    center = cageCenter,
                    widthPx = cw,
                    heightPx = ch,
                    alpha = 0.94f * alpha
                )
            }
            atlas?.rollcageShield?.let { shieldBmp ->
                val sw = w * 0.86f
                val sh = sw * (shieldBmp.height.toFloat() / shieldBmp.width.toFloat())
                val shieldAlpha = (0.34f + 0.10f * sin(animTimeSeconds * 4.5f)).coerceIn(0.22f, 0.52f)
                drawBitmapCentered(
                    bmp = shieldBmp,
                    center = Offset(cageCenter.x, cageCenter.y - sh * 0.14f),
                    widthPx = sw,
                    heightPx = sh,
                    alpha = shieldAlpha * alpha
                )
            }
        }
    }
}

private fun DrawScope.drawSpriteDriver(
    seatCenter: Offset,
    ppm: Float,
    suitIndex: Int,
    helmetIndex: Int,
    headTilt: Float,
    driverDown: Boolean,
    isAirborne: Boolean,
    isVictory: Boolean,
    wheelieStrength: Float,
    accelStrength: Float,
    impactStrength: Float,
    thetaRad: Float,
    isMotocross: Boolean,
    alpha: Float,
    atlas: GameSpriteAtlas?
) {
    if (atlas == null) {
        drawTacticalHelmetIcon(
            center = Offset(seatCenter.x, seatCenter.y - ppm * 0.55f),
            radius = ppm * 0.25f
        )
        return
    }

    // Use dynamic full-body animation poses (asset12) for dramatic racing states:
    // victory, driver down, inverted flip, hard landing impact, or full air tuck!
    val dynamicPoseIdx: Int? = when {
        isVictory -> 7
        driverDown -> 6
        abs(thetaRad) > 1.75f -> 5
        impactStrength > 0.72f -> 4
        isAirborne && abs(headTilt) > 0.28f -> 3
        isMotocross && wheelieStrength > 0.65f -> 2
        isMotocross && accelStrength > 0.75f -> 1
        else -> null
    }

    if (dynamicPoseIdx != null) {
        val poseBmp = atlas.driverPose(dynamicPoseIdx)
        if (poseBmp != null) {
            val poseH = ppm * (if (isMotocross) 1.48f else 1.15f)
            val poseW = poseH * (poseBmp.width.toFloat() / poseBmp.height.toFloat())
            drawBitmapCentered(
                bmp = poseBmp,
                center = Offset(seatCenter.x + ppm * 0.08f, seatCenter.y - poseH * 0.20f),
                widthPx = poseW,
                heightPx = poseH,
                alpha = alpha
            )
            return
        }
    }

    // Standard customizable modular rider: legs (on motocross) + suit (asset11 suit_0..4) + bobbling helmet (asset11 helmet_0..5)
    if (isMotocross) {
        atlas.driverLeg?.let { legBmp ->
            val legH = ppm * 0.80f
            val legW = legH * (legBmp.width.toFloat() / legBmp.height.toFloat())
            drawBitmapCentered(
                bmp = legBmp,
                center = Offset(seatCenter.x + ppm * 0.14f, seatCenter.y + ppm * 0.34f),
                widthPx = legW,
                heightPx = legH,
                alpha = alpha
            )
        }
    }

    val suitBmp = atlas.driverSuit(suitIndex)
    val helmetBmp = atlas.driverHelmet(helmetIndex)
    val suitW = ppm * 0.88f
    val suitH = if (suitBmp != null) suitW * (suitBmp.height.toFloat() / suitBmp.width.toFloat()) else ppm * 0.84f

    val leanDeg = (headTilt * 16f + accelStrength * 8f - wheelieStrength * 10f).coerceIn(-18f, 18f)
    val hipPivot = Offset(seatCenter.x - ppm * 0.04f, seatCenter.y + ppm * 0.12f)

    withTransform({
        rotate(degrees = leanDeg, pivot = hipPivot)
    }) {
        if (suitBmp != null) {
            drawBitmapCentered(
                bmp = suitBmp,
                center = Offset(seatCenter.x + ppm * 0.12f, seatCenter.y - suitH * 0.24f),
                widthPx = suitW,
                heightPx = suitH,
                alpha = alpha
            )
        }

        // Bobbling helmet anchored directly at the suit collar!
        val neckPivot = Offset(seatCenter.x - ppm * 0.03f, seatCenter.y - suitH * 0.62f)
        val headDeg = (headTilt * 42f + if (driverDown) 34f else 0f).coerceIn(-45f, 45f)
        if (helmetBmp != null) {
            val helmW = ppm * 0.60f
            val helmH = helmW * (helmetBmp.height.toFloat() / helmetBmp.width.toFloat())
            withTransform({
                rotate(degrees = headDeg, pivot = neckPivot)
            }) {
                drawBitmapCentered(
                    bmp = helmetBmp,
                    center = Offset(neckPivot.x + ppm * 0.06f, neckPivot.y - helmH * 0.38f),
                    widthPx = helmW,
                    heightPx = helmH,
                    alpha = alpha
                )
            }
        }
    }
}

/**
 * Fallback vector helmet icon used only when bitmap atlas is unavailable.
 */
fun DrawScope.drawTacticalHelmetIcon(
    center: Offset,
    radius: Float,
    helmetColor: Color = Color(0xFF1F2A36),
    visorColor: Color = AmberVisor,
    outlineColor: Color = InkBlack
) {
    val strokeW = (radius * 0.16f).coerceAtLeast(1.8f)
    val shell = Path().apply {
        moveTo(center.x - radius * 0.92f, center.y + radius * 0.42f)
        cubicTo(
            center.x - radius * 1.15f, center.y - radius * 0.85f,
            center.x + radius * 0.55f, center.y - radius * 1.20f,
            center.x + radius * 0.92f, center.y - radius * 0.20f
        )
        lineTo(center.x + radius * 1.18f, center.y + radius * 0.38f)
        lineTo(center.x + radius * 0.45f, center.y + radius * 0.82f)
        lineTo(center.x - radius * 0.72f, center.y + radius * 0.78f)
        close()
    }
    drawPath(shell, color = helmetColor)
    drawPath(shell, color = outlineColor, style = Stroke(width = strokeW, join = StrokeJoin.Round))
    val visor = Path().apply {
        moveTo(center.x + radius * 0.12f, center.y - radius * 0.25f)
        lineTo(center.x + radius * 0.94f, center.y - radius * 0.18f)
        lineTo(center.x + radius * 0.74f, center.y + radius * 0.28f)
        lineTo(center.x + radius * 0.14f, center.y + radius * 0.18f)
        close()
    }
    drawPath(visor, color = visorColor)
}
