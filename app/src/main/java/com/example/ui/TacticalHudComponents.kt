package com.example.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.RaceMode
import com.example.game.render.GameSpriteAtlas
import com.example.ui.theme.FuelOrange
import com.example.ui.theme.GemCyan
import com.example.ui.theme.HudNumericTextStyle
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TurboBlue
import com.example.ui.theme.TurfGreenBright
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val AmberGlow = Color(0xFFFF9800)
private val AmberBright = Color(0xFFFFCA61)

/**
 * Top-left riveted gunmetal stopwatch, PTS, GHOST indicator + integrated live fuel trough (asset26).
 */
@Composable
fun TacticalTimerScorePanel(
    raceTimeSeconds: Float,
    points: Long,
    isCupMode: Boolean,
    fuel: Float,
    lowFuelWarning: Boolean,
    lowFuelAlpha: Float,
    rollcageHitsLeft: Int,
    modifier: Modifier = Modifier
) {
    val totalCentis = (raceTimeSeconds * 100f).toInt().coerceAtLeast(0)
    val mins = totalCentis / 6000
    val secs = (totalCentis % 6000) / 100
    val centis = totalCentis % 100
    val timeFormatted = "%02d:%02d.%02d".format(Locale.US, mins, secs, centis)

    Box(
        modifier = modifier
            .width(166.dp)
            .height(90.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.hud_timer_fuel_frame),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // Live dynamic fuel bar aligned precisely inside the recessed lower steel trough
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val slotLeft = w * 0.222f
            val slotTop = h * 0.760f
            val slotW = w * 0.668f
            val slotH = h * 0.100f
            val clampedFuel = fuel.coerceIn(0f, 1f)
            val fillW = slotW * clampedFuel

            val fuelColor = when {
                clampedFuel < 0.25f -> RacingRed
                clampedFuel < 0.55f -> AmberGlow
                else -> TurfGreenBright
            }

            if (fillW > 2f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(fuelColor, fuelColor.copy(alpha = 0.85f), AmberBright.copy(alpha = 0.75f))
                    ),
                    topLeft = Offset(slotLeft, slotTop),
                    size = Size(fillW, slotH),
                    cornerRadius = CornerRadius(slotH * 0.45f, slotH * 0.45f)
                )
            }
            if (lowFuelWarning) {
                drawRoundRect(
                    color = RacingRed.copy(alpha = lowFuelAlpha),
                    topLeft = Offset(slotLeft - 1.5f, slotTop - 1.5f),
                    size = Size(slotW + 3f, slotH + 3f),
                    cornerRadius = CornerRadius(slotH * 0.5f, slotH * 0.5f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Upper dark screen readout (Stopwatch + PTS + Mode/Shield)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = timeFormatted,
                style = HudNumericTextStyle.copy(
                    fontSize = 18.sp,
                    letterSpacing = 1.sp
                ),
                color = Color.White,
                maxLines = 1
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PTS $points",
                    style = HudNumericTextStyle.copy(fontSize = 10.sp),
                    color = AmberGlow,
                    maxLines = 1
                )
                Text(
                    text = if (isCupMode) "GHOST" else if (rollcageHitsLeft > 0) "SHIELD $rollcageHitsLeft" else "SOLO",
                    style = HudNumericTextStyle.copy(fontSize = 10.sp),
                    color = GemCyan,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Top-center riveted gunmetal track progress bar (asset26) with live amber fill, ghost rival dots & equipped helmet marker!
 */
@Composable
fun TacticalTrackProgressBar(
    mode: RaceMode,
    progress: Float,
    distanceMeters: Int,
    cupPosition: Int,
    rivalProgresses: List<Pair<Color, Float>>,
    driverHelmetIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val barProgress = if (mode == RaceMode.CUP) {
        progress.coerceIn(0f, 1f)
    } else {
        ((distanceMeters % 500) / 500f).coerceIn(0f, 1f)
    }

    val barWidthDp = 250.dp
    val barHeightDp = 62.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(barWidthDp)
                .height(barHeightDp)
        ) {
            Image(
                painter = painterResource(R.drawable.hud_progress_bar_full),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            // Live amber fill + ghost rival markers inside the recessed track channel
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val trackLeft = w * 0.244f
                val trackW = w * 0.578f
                val trackTop = h * 0.395f
                val trackH = h * 0.215f
                val trackCenterY = trackTop + trackH * 0.5f

                val fillW = (trackW * barProgress).coerceAtLeast(0f)
                if (fillW > 2f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(FuelOrange, AmberBright)),
                        topLeft = Offset(trackLeft, trackTop),
                        size = Size(fillW, trackH),
                        cornerRadius = CornerRadius(trackH * 0.45f, trackH * 0.45f)
                    )
                }

                // Cyan hologram ghost rival dots
                if (mode == RaceMode.CUP) {
                    for ((_, rProg) in rivalProgresses) {
                        val rx = trackLeft + trackW * rProg.coerceIn(0f, 1f)
                        drawCircle(color = GemCyan.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = Offset(rx, trackCenterY))
                        drawCircle(color = GemCyan, radius = 3.2.dp.toPx(), center = Offset(rx, trackCenterY))
                    }
                }
            }

            // Sliding mini player helmet emblem tracking progress across the bar
            val markerX = 61.dp + (142.dp * barProgress) - 10.dp
            Image(
                painter = painterResource(GameSpriteAtlas.driverHelmetRes(driverHelmetIndex)),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = markerX, y = 18.dp)
                    .size(22.dp)
            )
        }

        val subtitle = if (mode == RaceMode.CUP) {
            val posLabel = when (cupPosition) {
                1 -> "1ST"
                2 -> "2ND"
                3 -> "3RD"
                else -> "4TH"
            }
            "$posLabel • ${distanceMeters}m"
        } else {
            "${distanceMeters}m"
        }
        Text(
            text = subtitle,
            style = HudNumericTextStyle.copy(fontSize = 11.sp),
            color = Color(0xFFE2EFFA)
        )
    }
}

/**
 * Top-right chamfered square riveted gunmetal button (Restart / Pause / Sound from asset26).
 */
@Composable
fun TacticalSpriteSquareButton(
    @DrawableRes spriteRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String,
    sizeDp: Dp = 48.dp,
    dimmed: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(sizeDp)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(spriteRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (dimmed) 0.48f else 1f)
        )
        if (dimmed) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = RacingRed,
                    start = Offset(size.width * 0.22f, size.height * 0.22f),
                    end = Offset(size.width * 0.78f, size.height * 0.78f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Bottom-left circular riveted gunmetal Tilt Back / Tilt Forward multi-touch button (asset26).
 */
@Composable
fun TacticalTiltButton(
    isForward: Boolean,
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    contentDescription: String,
    tag: String,
    diameter: Dp = 74.dp
) {
    val spriteRes = if (isForward) R.drawable.hud_btn_tilt_fwd else R.drawable.hud_btn_tilt_back
    Box(
        modifier = Modifier
            .size(diameter)
            .scale(if (pressed) 0.92f else 1f)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .pointerInput(tag) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        onPressedChange(event.changes.any { it.pressed })
                    }
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        if (pressed) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = AmberGlow.copy(alpha = 0.34f),
                    radius = size.minDimension * 0.54f
                )
            }
        }
        Image(
            painter = painterResource(spriteRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Bottom-center open-bottom riveted gunmetal speedometer dial (asset26) with live glowing sweep & digital KM/H.
 */
@Composable
fun TacticalSpeedometerDial(
    speedKmh: Int,
    rpmNormalized: Float,
    turboCharge: Float,
    turboActive: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(width = 116.dp, height = 106.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.hud_speedometer),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        // Dynamic glowing RPM pointer + Turbo charge inner arc synced cleanly to the speedometer ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.535f
            val r = minOf(size.width, size.height) * 0.36f
            val clampedRpm = rpmNormalized.coerceIn(0f, 1f)
            val sweepDeg = clampedRpm * 252f

            // Glowing live RPM progress arc hugging the inner edge of the dial ticks
            drawArc(
                color = when {
                    turboActive -> TurboBlue
                    clampedRpm > 0.85f -> RacingRed
                    else -> AmberBright
                }.copy(alpha = 0.85f),
                startAngle = 144f,
                sweepAngle = sweepDeg.coerceAtLeast(6f),
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Crisp indicator dot on the tip of the live RPM arc
            val tipRad = (144f + sweepDeg) * PI.toFloat() / 180f
            val tipPt = Offset(cx + cos(tipRad) * r, cy + sin(tipRad) * r)
            drawCircle(
                color = if (turboActive) GemCyan else Color.White,
                radius = 3.5.dp.toPx(),
                center = tipPt
            )

            // Inner cyan turbo charge bar when charging/boosting
            if (turboCharge > 0.04f || turboActive) {
                val tr = r * 0.78f
                drawArc(
                    color = if (turboActive) TurboBlue else GemCyan.copy(alpha = 0.8f),
                    startAngle = 152f,
                    sweepAngle = 236f * (if (turboActive) 1f else turboCharge.coerceIn(0f, 1f)),
                    useCenter = false,
                    topLeft = Offset(cx - tr, cy - tr),
                    size = Size(tr * 2f, tr * 2f),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Text(
                text = "$speedKmh",
                style = HudNumericTextStyle.copy(
                    fontSize = 22.sp,
                    lineHeight = 23.sp
                ),
                color = if (turboActive) TurboBlue else Color.White
            )
            Text(
                text = if (turboActive) "BOOST" else "KM/H",
                style = HudNumericTextStyle.copy(fontSize = 9.sp),
                color = if (turboActive) GemCyan else Color(0xFFB6C8DA)
            )
        }
    }
}

/**
 * Bottom-right side-by-side riveted gunmetal Brake & Gas foot pedals (asset26) with tactile depression.
 */
@Composable
fun TacticalFootPedal(
    isGas: Boolean,
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    contentDescription: String,
    tag: String
) {
    val pedalW = if (isGas) 60.dp else 68.dp
    val pedalH = if (isGas) 122.dp else 96.dp
    val spriteRes = if (isGas) R.drawable.hud_pedal_gas else R.drawable.hud_pedal_brake

    Box(
        modifier = Modifier
            .size(width = pedalW, height = pedalH)
            .offset(y = if (pressed) 4.dp else 0.dp)
            .scale(if (pressed) 0.95f else 1f)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .pointerInput(tag) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        onPressedChange(event.changes.any { it.pressed })
                    }
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        if (pressed) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = AmberGlow.copy(alpha = 0.28f),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )
            }
        }
        Image(
            painter = painterResource(spriteRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}
