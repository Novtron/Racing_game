package com.example.game.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.data.GameCatalog
import com.example.data.VehicleBodyStyle

/**
 * Lazy-cached sprite atlas backed by the sliced nodpi drawable assets.
 * Safe in headless/Robolectric environments (missing decode falls back gracefully to null).
 */
class GameSpriteAtlas(private val context: Context) {
    private val imageCache = HashMap<Int, ImageBitmap?>()
    private val bitmapCache = HashMap<Int, Bitmap?>()

    private val rockTileBitmap: Bitmap? by lazy { decodeBitmap(R.drawable.tex_rock_tile) }
    private val rockShader: BitmapShader? by lazy {
        rockTileBitmap?.let { BitmapShader(it, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    }
    private val shaderMatrix = Matrix()
    private val rockPaint: Paint by lazy {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            style = Paint.Style.FILL
            shader = rockShader
        }
    }

    fun image(@DrawableRes resId: Int): ImageBitmap? {
        if (imageCache.containsKey(resId)) return imageCache[resId]
        val bmp = decodeBitmap(resId)?.asImageBitmap()
        imageCache[resId] = bmp
        return bmp
    }

    private fun decodeBitmap(@DrawableRes resId: Int): Bitmap? {
        if (bitmapCache.containsKey(resId)) return bitmapCache[resId]
        val bmp = runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
        bitmapCache[resId] = bmp
        return bmp
    }

    fun preparedRockPaint(offsetX: Float, offsetY: Float, scale: Float): Paint? {
        val sh = rockShader ?: return null
        shaderMatrix.reset()
        shaderMatrix.postScale(scale, scale)
        shaderMatrix.postTranslate(offsetX, offsetY)
        sh.setLocalMatrix(shaderMatrix)
        return rockPaint
    }

    // --- Backgrounds & Terrain Strips ---

    fun stageBackground(stageId: String): ImageBitmap? = image(stageBackgroundRes(stageId))

    fun stageStrip(stageId: String): ImageBitmap? = image(
        when (stageId) {
            GameCatalog.STAGE_WINTER -> R.drawable.strip_snow
            GameCatalog.STAGE_COUNTRYSIDE, GameCatalog.STAGE_FOREST -> R.drawable.strip_grass
            GameCatalog.STAGE_DESERT -> R.drawable.strip_sand
            GameCatalog.STAGE_MOON -> R.drawable.strip_moon
            else -> R.drawable.strip_grass
        }
    )

    val iceStrip: ImageBitmap? get() = image(R.drawable.strip_ice)

    // --- Vehicles, Wheels & Suspension ---

    fun vehicleBody(style: VehicleBodyStyle, useVariantB: Boolean): ImageBitmap? = image(
        when (style) {
            VehicleBodyStyle.JEEP -> if (useVariantB) R.drawable.veh_jeep_body_b else R.drawable.veh_jeep_body_a
            VehicleBodyStyle.MOTOCROSS -> if (useVariantB) R.drawable.veh_moto_body_b else R.drawable.veh_moto_body_a
            VehicleBodyStyle.DUNE_BUGGY -> if (useVariantB) R.drawable.veh_buggy_body_b else R.drawable.veh_buggy_body_a
            VehicleBodyStyle.SPORTS_CAR -> if (useVariantB) R.drawable.veh_sports_body_b else R.drawable.veh_sports_body_a
            VehicleBodyStyle.MONSTER_TRUCK -> if (useVariantB) R.drawable.veh_monster_body_b else R.drawable.veh_monster_body_a
        }
    )

    fun vehicleWheel(
        style: VehicleBodyStyle,
        isRear: Boolean,
        stageId: String,
        equippedPart: String,
        gripLevel: Int
    ): ImageBitmap? {
        if (equippedPart == GameCatalog.PART_WINTER_TIRES) {
            return image(R.drawable.wheel_snow_studded)
        }
        // Showcase specialized biome / upgraded wheels from asset07 naturally
        if (gripLevel >= 12) {
            when (stageId) {
                GameCatalog.STAGE_MOON -> return image(R.drawable.wheel_lunar_mesh)
                GameCatalog.STAGE_DESERT -> if (style != VehicleBodyStyle.MOTOCROSS) return image(R.drawable.wheel_sand)
                GameCatalog.STAGE_FOREST -> if (style != VehicleBodyStyle.MOTOCROSS) return image(R.drawable.wheel_mud)
                else -> when (style) {
                    VehicleBodyStyle.SPORTS_CAR -> return image(R.drawable.wheel_sport_carbon)
                    VehicleBodyStyle.JEEP -> return image(R.drawable.wheel_rally)
                    else -> Unit
                }
            }
        }
        return image(
            when (style) {
                VehicleBodyStyle.JEEP -> R.drawable.veh_jeep_wheel
                VehicleBodyStyle.MOTOCROSS -> R.drawable.veh_moto_wheel
                VehicleBodyStyle.DUNE_BUGGY -> if (isRear) R.drawable.veh_buggy_wheel_rear else R.drawable.veh_buggy_wheel_front
                VehicleBodyStyle.SPORTS_CAR -> R.drawable.veh_sports_wheel
                VehicleBodyStyle.MONSTER_TRUCK -> R.drawable.veh_monster_wheel
            }
        )
    }

    fun vehicleShock(style: VehicleBodyStyle, compressionRatio: Float, suspensionLevel: Int): ImageBitmap? {
        val compressed = compressionRatio > 0.58f
        if (suspensionLevel >= 14) {
            return image(if (compressed) R.drawable.part_shock_gold_comp else R.drawable.part_shock_gold)
        }
        if (suspensionLevel >= 8) {
            return image(if (compressed) R.drawable.part_shock_cyan_comp else R.drawable.part_shock_cyan)
        }
        return image(
            when (style) {
                VehicleBodyStyle.JEEP -> if (compressed) R.drawable.part_shock_orange_comp else R.drawable.veh_jeep_shock
                VehicleBodyStyle.MOTOCROSS -> if (compressed) R.drawable.part_shock_orange_comp else R.drawable.part_shock_orange
                VehicleBodyStyle.DUNE_BUGGY -> if (compressed) R.drawable.veh_buggy_shock_b else R.drawable.veh_buggy_shock_a
                VehicleBodyStyle.SPORTS_CAR -> if (compressed) R.drawable.part_shock_orange_comp else R.drawable.veh_sports_shock
                VehicleBodyStyle.MONSTER_TRUCK -> if (compressed) R.drawable.part_shock_gold_comp else R.drawable.veh_monster_shock
            }
        )
    }

    val monsterSwaybar: ImageBitmap? get() = image(R.drawable.veh_monster_swaybar)
    val wishboneArm: ImageBitmap? get() = image(R.drawable.part_wishbone)

    // --- Ghost Holograms ---

    fun ghostBody(style: VehicleBodyStyle): ImageBitmap? = image(
        when (style) {
            VehicleBodyStyle.MOTOCROSS -> R.drawable.ghost_moto
            VehicleBodyStyle.SPORTS_CAR -> R.drawable.ghost_sports
            else -> R.drawable.ghost_buggy
        }
    )

    fun ghostWheel(style: VehicleBodyStyle): ImageBitmap? = image(
        when (style) {
            VehicleBodyStyle.MOTOCROSS -> R.drawable.ghost_wheel_moto
            VehicleBodyStyle.SPORTS_CAR -> R.drawable.ghost_wheel_sports
            else -> R.drawable.ghost_wheel_buggy
        }
    )

    // --- Driver Modular Kit & Poses ---

    fun driverSuit(index: Int): ImageBitmap? = image(driverSuitRes(index))
    fun driverHelmet(index: Int): ImageBitmap? = image(driverHelmetRes(index))
    fun driverPose(poseIndex: Int): ImageBitmap? = image(
        when (poseIndex.coerceIn(0, 7)) {
            0 -> R.drawable.driver_pose_0
            1 -> R.drawable.driver_pose_1
            2 -> R.drawable.driver_pose_2
            3 -> R.drawable.driver_pose_3
            4 -> R.drawable.driver_pose_4
            5 -> R.drawable.driver_pose_5
            6 -> R.drawable.driver_pose_6
            else -> R.drawable.driver_pose_7
        }
    )

    val driverFull: ImageBitmap? get() = image(R.drawable.driver_full)
    val driverHead: ImageBitmap? get() = image(R.drawable.driver_head)
    val driverTorso: ImageBitmap? get() = image(R.drawable.driver_torso)
    val driverArm: ImageBitmap? get() = image(R.drawable.driver_arm)
    val driverLeg: ImageBitmap? get() = image(R.drawable.driver_leg)

    // --- Tuning Parts ---

    fun tuningPartMounted(partId: String): ImageBitmap? = when (partId) {
        GameCatalog.PART_WINGS -> image(R.drawable.tuning_wings)
        GameCatalog.PART_MAGNET -> image(R.drawable.tuning_magnet)
        GameCatalog.PART_TURBO -> image(R.drawable.tuning_turbo_rear)
        GameCatalog.PART_ROLLCAGE -> image(R.drawable.tuning_rollcage)
        GameCatalog.PART_WINTER_TIRES -> image(R.drawable.tuning_snow_tires)
        else -> null
    }

    // --- Spin Wheels, Turbo Flames, Particles & Optical VFX ---

    fun spinWheel(frame: Int): ImageBitmap? = image(
        when (frame.floorMod(4)) {
            0 -> R.drawable.wheel_spin_0
            1 -> R.drawable.wheel_spin_1
            2 -> R.drawable.wheel_spin_2
            else -> R.drawable.wheel_spin_3
        }
    )

    fun turboFlame(frame: Int): ImageBitmap? = image(
        when (frame.floorMod(4)) {
            0 -> R.drawable.fx_turbo_0
            1 -> R.drawable.fx_turbo_1
            2 -> R.drawable.fx_turbo_2
            else -> R.drawable.fx_turbo_3
        }
    )

    fun dustPuff(frame: Int): ImageBitmap? = image(
        when (frame.coerceIn(0, 3)) {
            0 -> R.drawable.fx_dust_0
            1 -> R.drawable.fx_dust_1
            2 -> R.drawable.fx_dust_2
            else -> R.drawable.fx_dust_3
        }
    )

    fun snowPuff(frame: Int): ImageBitmap? = image(
        when (frame.coerceIn(0, 3)) {
            0 -> R.drawable.fx_snow_0
            1 -> R.drawable.fx_snow_1
            2 -> R.drawable.fx_snow_2
            else -> R.drawable.fx_snow_3
        }
    )

    fun smokePuff(frame: Int): ImageBitmap? = image(
        when (frame.coerceIn(0, 3)) {
            0 -> R.drawable.fx_smoke_0
            1 -> R.drawable.fx_smoke_1
            2 -> R.drawable.fx_smoke_2
            else -> R.drawable.fx_smoke_3
        }
    )

    fun explosion(frame: Int): ImageBitmap? = image(
        when (frame.coerceIn(0, 3)) {
            0 -> R.drawable.fx_explosion_0
            1 -> R.drawable.fx_explosion_1
            2 -> R.drawable.fx_explosion_2
            else -> R.drawable.fx_explosion_3
        }
    )

    val sparkBurst: ImageBitmap? get() = image(R.drawable.fx_spark_burst)
    val rollcageShield: ImageBitmap? get() = image(R.drawable.fx_rollcage_shield)
    val shockwave: ImageBitmap? get() = image(R.drawable.fx_shockwave)
    val coinGlint: ImageBitmap? get() = image(R.drawable.fx_coin_glint)
    val headlightBeam: ImageBitmap? get() = image(R.drawable.fx_headlight_beam)
    val magnetAura: ImageBitmap? get() = image(R.drawable.fx_magnet_aura)
    val speedLines: ImageBitmap? get() = image(R.drawable.fx_speed_lines)

    // --- Props, Obstacles & Collectibles ---

    val propPineSnow: ImageBitmap? get() = image(R.drawable.prop_pine_snow)
    val propTree: ImageBitmap? get() = image(R.drawable.prop_tree)
    val propCactus: ImageBitmap? get() = image(R.drawable.prop_cactus)
    val propMoonFlag: ImageBitmap? get() = image(R.drawable.prop_moon_flag)
    val propBarn: ImageBitmap? get() = image(R.drawable.prop_barn)
    val propFinishArch: ImageBitmap? get() = image(R.drawable.prop_finish_arch)
    val propSignSm: ImageBitmap? get() = image(R.drawable.prop_sign_sm)
    val propSignLg: ImageBitmap? get() = image(R.drawable.prop_sign_lg)

    val obsRockSm: ImageBitmap? get() = image(R.drawable.obs_rock_sm)
    val obsRockMd: ImageBitmap? get() = image(R.drawable.obs_rock_md)
    val obsRockLg: ImageBitmap? get() = image(R.drawable.obs_rock_lg)
    val obsLog: ImageBitmap? get() = image(R.drawable.obs_log)
    val obsRamp: ImageBitmap? get() = image(R.drawable.obs_ramp)

    fun coinSprite(value: Int): ImageBitmap? = image(
        when {
            value >= 150 -> R.drawable.item_coin_glow
            value >= 50 -> R.drawable.item_coin_gold
            value >= 25 -> R.drawable.item_coin_silver
            else -> R.drawable.item_coin_bronze
        }
    )

    val fuelSprite: ImageBitmap? get() = image(R.drawable.item_fuel)

    companion object {
        @DrawableRes
        fun stageBackgroundRes(stageId: String): Int = when (stageId) {
            GameCatalog.STAGE_WINTER -> R.drawable.bg_alpine
            GameCatalog.STAGE_COUNTRYSIDE -> R.drawable.bg_countryside
            GameCatalog.STAGE_DESERT -> R.drawable.bg_desert
            GameCatalog.STAGE_FOREST -> R.drawable.bg_forest
            GameCatalog.STAGE_MOON -> R.drawable.bg_moon
            else -> R.drawable.bg_alpine
        }

        @DrawableRes
        fun vehicleThumbRes(style: VehicleBodyStyle): Int = when (style) {
            VehicleBodyStyle.JEEP -> R.drawable.veh_jeep_body_a
            VehicleBodyStyle.MOTOCROSS -> R.drawable.veh_moto_body_a
            VehicleBodyStyle.DUNE_BUGGY -> R.drawable.veh_buggy_body_a
            VehicleBodyStyle.SPORTS_CAR -> R.drawable.veh_sports_body_a
            VehicleBodyStyle.MONSTER_TRUCK -> R.drawable.veh_monster_body_a
        }

        @DrawableRes
        fun tuningPartIconRes(partId: String): Int = when (partId) {
            GameCatalog.PART_WINGS -> R.drawable.tuning_wings
            GameCatalog.PART_MAGNET -> R.drawable.tuning_magnet
            GameCatalog.PART_TURBO -> R.drawable.tuning_turbo
            GameCatalog.PART_ROLLCAGE -> R.drawable.tuning_rollcage
            GameCatalog.PART_WINTER_TIRES -> R.drawable.tuning_snow_tires
            else -> R.drawable.part_gear
        }

        @DrawableRes
        fun driverSuitRes(index: Int): Int = when (index.floorMod(5)) {
            0 -> R.drawable.suit_0
            1 -> R.drawable.suit_1
            2 -> R.drawable.suit_2
            3 -> R.drawable.suit_3
            else -> R.drawable.suit_4
        }

        @DrawableRes
        fun driverHelmetRes(index: Int): Int = when (index.floorMod(6)) {
            0 -> R.drawable.helmet_0
            1 -> R.drawable.helmet_1
            2 -> R.drawable.helmet_2
            3 -> R.drawable.helmet_3
            4 -> R.drawable.helmet_4
            else -> R.drawable.helmet_5
        }

        @DrawableRes
        fun rankMedalRes(trophies: Long): Int = when {
            trophies >= 1800L -> R.drawable.item_medal_diamond
            trophies >= 500L -> R.drawable.item_medal_gold
            else -> R.drawable.item_medal_bronze
        }

        @DrawableRes
        fun podiumTrophyRes(position: Int): Int = when (position) {
            1 -> R.drawable.item_trophy_gold
            2 -> R.drawable.item_trophy_silver
            else -> R.drawable.item_trophy_bronze
        }
    }
}

private fun Int.floorMod(m: Int): Int = ((this % m) + m) % m

@Composable
fun rememberGameSpriteAtlas(): GameSpriteAtlas {
    val context = LocalContext.current.applicationContext
    return remember(context) { GameSpriteAtlas(context) }
}
