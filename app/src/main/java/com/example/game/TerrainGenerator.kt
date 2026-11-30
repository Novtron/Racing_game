package com.example.game

import com.example.data.EconomyConfig
import com.example.data.GameCatalog
import com.example.data.StageSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class PropType {
    TREE,
    PINE,
    BARN,
    CACTUS,
    ROCK,
    CRATER_FLAG,
    SIGNPOST
}

data class TerrainProp(
    val x: Float,
    val type: PropType,
    val scale: Float,
    val label: String = ""
)

class TerrainGenerator(
    val stage: StageSpec,
    private val seed: Int = stage.id.hashCode()
) : TerrainProfile {
    private val phase1 = ((seed and 0xFF) / 255f) * (2f * PI.toFloat())
    private val phase2 = (((seed shr 8) and 0xFF) / 255f) * (2f * PI.toFloat())
    private val phase3 = (((seed shr 16) and 0xFF) / 255f) * (2f * PI.toFloat())

    private val baseMaterial: SurfaceMaterial = when (stage.id) {
        GameCatalog.STAGE_WINTER -> SurfaceMaterial(
            name = "packed_snow",
            friction = 0.72f,
            rollingResistance = 0.022f,
            restitution = 0.10f
        )
        GameCatalog.STAGE_DESERT -> SurfaceMaterial(
            name = "desert_sand",
            friction = 0.86f,
            rollingResistance = 0.036f,
            restitution = 0.08f
        )
        GameCatalog.STAGE_FOREST -> SurfaceMaterial(
            name = "forest_mud",
            friction = 0.80f,
            rollingResistance = 0.032f,
            restitution = 0.10f
        )
        GameCatalog.STAGE_MOON -> SurfaceMaterial(
            name = "lunar_regolith",
            friction = 0.88f,
            rollingResistance = 0.018f,
            restitution = 0.14f
        )
        else -> SurfaceMaterial(
            name = "country_dirt",
            friction = 1.02f,
            rollingResistance = 0.020f,
            restitution = 0.12f
        )
    }

    /**
     * Continuous terrain elevation in world meters (+Y is UP).
     * Flat launch pad around x <= 10m, then progressively richer hills, bumps, and ramps.
     */
    override fun heightAt(x: Float): Float {
        if (x <= 10f) {
            return if (x < -12f) {
                val back = (-12f - x)
                back * back * 0.35f
            } else {
                0f
            }
        }

        val dist = x - 10f
        val rampIn = (dist / 26f).coerceIn(0f, 1f)
        val smoothRamp = rampIn * rampIn * (3f - 2f * rampIn)

        val progression = 1f + (dist / 900f).coerceIn(0f, 0.72f)
        val amp = stage.hillAmplitude * smoothRamp * progression
        val rough = stage.terrainRoughness * smoothRamp

        // Macro rolling hills
        val h1 = sin(dist * 0.052f + phase1) * 2.35f * amp
        // Medium rhythmic bumps & jumps
        val h2 = sin(dist * 0.135f + phase2) * 1.15f * amp
        // Technical crests & dips
        val h3 = cos(dist * 0.27f + phase3) * 0.42f * rough
        // Long-wavelength valley/climb contour
        val h4 = sin(dist * 0.019f) * 3.6f * smoothRamp
        // Subtle small high-frequency surface undulation for live suspension chatter
        val microBumps = sin(dist * 0.92f + phase2) * 0.06f * rough

        val biomeExtra = when (stage.id) {
            GameCatalog.STAGE_DESERT -> abs(sin(dist * 0.075f + 0.5f)) * 1.6f * amp
            GameCatalog.STAGE_MOON -> cos(dist * 0.11f + 1.2f) * 1.45f * amp
            GameCatalog.STAGE_FOREST -> sin(dist * 0.48f + phase1) * 0.22f * rough
            else -> 0f
        }

        return h1 + h2 + h3 + h4 + microBumps + biomeExtra
    }

    override fun slopeAt(x: Float): Float {
        val eps = 0.06f
        return (heightAt(x + eps) - heightAt(x - eps)) / (2f * eps)
    }

    override fun normalAt(x: Float): Pair<Float, Float> {
        val slope = slopeAt(x)
        val invLen = 1f / sqrt(1f + slope * slope)
        return Pair(-slope * invLen, invLen)
    }

    override fun tangentAt(x: Float): Pair<Float, Float> {
        val slope = slopeAt(x)
        val invLen = 1f / sqrt(1f + slope * slope)
        return Pair(invLen, slope * invLen)
    }

    override fun materialAt(x: Float): SurfaceMaterial {
        if (x < 18f) return baseMaterial
        // Localized surface variation (e.g., slick glacial ice patches in Alpine Night)
        return when (stage.id) {
            GameCatalog.STAGE_WINTER -> {
                val icePatch = sin(x * 0.09f + phase1)
                if (icePatch > 0.72f) {
                    SurfaceMaterial("black_ice", friction = 0.36f, rollingResistance = 0.010f, restitution = 0.14f)
                } else {
                    baseMaterial
                }
            }
            GameCatalog.STAGE_FOREST -> {
                val mudPit = sin(x * 0.08f + phase3)
                if (mudPit > 0.68f) {
                    SurfaceMaterial("deep_mud", friction = 0.56f, rollingResistance = 0.055f, restitution = 0.05f)
                } else {
                    baseMaterial
                }
            }
            else -> baseMaterial
        }
    }

    /**
     * Generates deterministic half-buried solid rocky bump obstacles every ~42m past x = 45m
     * so wheels and chassis experience real obstacle impacts without blocking progress.
     */
    override fun obstaclesInRange(minX: Float, maxX: Float): List<TerrainObstacle> {
        if (maxX < 40f) return emptyList()
        val spacing = 44
        val startSlot = floor(minX / spacing).toInt().coerceAtLeast(1)
        val endSlot = floor(maxX / spacing).toInt() + 1
        val result = mutableListOf<TerrainObstacle>()
        for (slot in startSlot..endSlot) {
            val hash = abs((slot * 19349663) xor seed)
            // Spawn solid embedded rock bump in ~45% of slots
            if (hash % 10 >= 5) continue
            val ox = slot * spacing + 10f + (hash % 17)
            if (ox < minX - 1f || ox > maxX + 1f) continue
            // Keep smooth clearance around fuel cans (105 + k*115)
            if (abs(((ox - 105f) % 115f + 115f) % 115f) < 6f) continue
            val radius = 0.24f + ((hash % 12) * 0.014f) // 0.24m..0.40m bump
            val groundY = heightAt(ox)
            // Embed lower 62% inside ground so it forms a driveable rock/root curb
            val oy = groundY - radius * 0.52f
            result.add(
                TerrainObstacle(
                    id = slot,
                    x = ox,
                    y = oy,
                    radius = radius,
                    friction = 0.85f,
                    restitution = 0.18f
                )
            )
        }
        return result
    }

    /** Generates collectibles (coins & fuel canisters) in [startX, endX] chunk */
    override fun generateCollectibles(startX: Float, endX: Float, startId: Int): List<CollectibleItem> {
        val items = mutableListOf<CollectibleItem>()
        var nextId = startId

        val fuelSpacing = 115f
        val firstFuelIdx = floor((startX - 105f) / fuelSpacing).toInt().coerceAtLeast(0)
        var fuelIdx = firstFuelIdx
        while (true) {
            val fx = 105f + fuelIdx * fuelSpacing
            if (fx > endX) break
            if (fx >= startX) {
                items.add(
                    CollectibleItem(
                        id = nextId++,
                        x = fx,
                        y = heightAt(fx) + 0.85f,
                        type = CollectibleType.FUEL,
                        value = 0
                    )
                )
            }
            fuelIdx++
        }

        val clusterSpacing = EconomyConfig.COIN_CLUSTER_SPACING_METERS
        val firstCluster = floor((startX - 20f) / clusterSpacing).toInt().coerceAtLeast(0)
        var cIdx = firstCluster
        while (true) {
            val baseX = 20f + cIdx * clusterSpacing
            if (baseX > endX) break
            if (baseX >= startX) {
                val count = EconomyConfig.COIN_CLUSTER_COUNT
                val isHighValue = (cIdx % 4 == 3)
                val coinValue = when {
                    baseX > EconomyConfig.COIN_MEGA_MIN_DISTANCE && isHighValue -> EconomyConfig.COIN_VALUE_MEGA
                    isHighValue -> EconomyConfig.COIN_VALUE_GOLD
                    cIdx % 2 == 0 -> EconomyConfig.COIN_VALUE_SILVER
                    else -> EconomyConfig.COIN_VALUE_BRONZE
                }
                val isJumpArc = (cIdx % 3 == 1)
                for (i in 0 until count) {
                    val cx = baseX + i * 2.1f
                    val nearFuel = abs((cx - 105f) % fuelSpacing) < 2.2f
                    if (!nearFuel) {
                        val arcLift = if (isJumpArc) {
                            sin((i.toFloat() / (count - 1)) * PI.toFloat()) * 1.45f
                        } else 0f
                        items.add(
                            CollectibleItem(
                                id = nextId++,
                                x = cx,
                                y = heightAt(cx) + 0.85f + arcLift,
                                type = CollectibleType.COIN,
                                value = coinValue
                            )
                        )
                    }
                }
            }
            cIdx++
        }
        return items
    }

    /** Generates decorative biome props and 100m distance signposts */
    override fun propsInRange(minX: Float, maxX: Float): List<TerrainProp> {
        val list = mutableListOf<TerrainProp>()

        val firstSign = ((floor(minX / 100f).toInt()) * 100).coerceAtLeast(100)
        var sx = firstSign
        while (sx <= maxX) {
            list.add(TerrainProp(x = sx.toFloat(), type = PropType.SIGNPOST, scale = 1f, label = "${sx}m"))
            sx += 100
        }

        val step = 18
        val startSlot = floor(minX / step).toInt()
        val endSlot = floor(maxX / step).toInt() + 1
        for (slot in startSlot..endSlot) {
            val hash = abs((slot * 73856093) xor seed)
            val px = slot * step + (hash % 11) - 5f
            if (px < -4f || px in -2f..10f) continue
            val scale = 0.82f + ((hash % 40) / 100f)
            val type = when (stage.id) {
                GameCatalog.STAGE_COUNTRYSIDE -> when (hash % 5) {
                    0 -> PropType.BARN
                    1, 2, 3 -> PropType.TREE
                    else -> PropType.ROCK
                }
                GameCatalog.STAGE_WINTER -> if (hash % 4 == 0) PropType.ROCK else PropType.PINE
                GameCatalog.STAGE_DESERT -> if (hash % 3 == 0) PropType.ROCK else PropType.CACTUS
                GameCatalog.STAGE_FOREST -> if (hash % 5 == 0) PropType.ROCK else PropType.PINE
                GameCatalog.STAGE_MOON -> if (hash % 4 == 0) PropType.CRATER_FLAG else PropType.ROCK
                else -> PropType.TREE
            }
            list.add(TerrainProp(x = px, type = type, scale = scale))
        }
        return list
    }
}
