package com.example.game

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Physical surface material properties governing tire traction, rolling resistance, and bounce.
 */
data class SurfaceMaterial(
    val name: String,
    val friction: Float,          // Coulomb / peak tire-surface friction coefficient mu
    val rollingResistance: Float, // Dimensionless rolling resistance coefficient C_rr
    val restitution: Float        // Impact restitution for chassis/wheel contact [0..1]
)

/**
 * Solid physical circular obstacle resting on or embedded in the terrain (e.g., boulder, curb, log).
 */
data class TerrainObstacle(
    val id: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val friction: Float = 0.85f,
    val restitution: Float = 0.18f
)

/**
 * Result of a geometric contact query between a circle/point and terrain or obstacle.
 */
data class SurfaceContact(
    val pointX: Float,
    val pointY: Float,
    val normalX: Float,
    val normalY: Float,
    val tangentX: Float,
    val tangentY: Float,
    val penetration: Float,
    val material: SurfaceMaterial,
    val isObstacle: Boolean = false
)

/**
 * Unified 2D terrain & obstacle collision interface implemented by procedural game stages
 * and deterministic physics test tracks.
 */
interface TerrainProfile {
    fun heightAt(x: Float): Float

    fun slopeAt(x: Float): Float {
        val eps = 0.06f
        return (heightAt(x + eps) - heightAt(x - eps)) / (2f * eps)
    }

    fun normalAt(x: Float): Pair<Float, Float> {
        val slope = slopeAt(x)
        val invLen = 1f / sqrt(1f + slope * slope)
        return Pair(-slope * invLen, invLen)
    }

    fun tangentAt(x: Float): Pair<Float, Float> {
        val slope = slopeAt(x)
        val invLen = 1f / sqrt(1f + slope * slope)
        return Pair(invLen, slope * invLen)
    }

    fun materialAt(x: Float): SurfaceMaterial

    fun obstaclesInRange(minX: Float, maxX: Float): List<TerrainObstacle> = emptyList()

    fun generateCollectibles(startX: Float, endX: Float, startId: Int): List<CollectibleItem> = emptyList()

    fun propsInRange(minX: Float, maxX: Float): List<TerrainProp> = emptyList()

    /**
     * Exact closest-point contact query between a wheel circle (cx, cy, radius) and the curved
     * terrain profile + solid obstacles. Handles steep slopes, sharp crests, and deep penetration
     * without vertical-projection distortion.
     */
    fun findCircleContact(cx: Float, cy: Float, radius: Float): SurfaceContact? {
        var bestContact: SurfaceContact? = null
        var bestPenetration = 0f

        // 1. Sample terrain curve across [cx - radius, cx + radius] to find closest point
        val samples = 11
        var bestDistSq = Float.POSITIVE_INFINITY
        var bestSampleX = cx
        var bestSampleY = heightAt(cx)
        val span = radius * 1.15f
        val step = (span * 2f) / (samples - 1)

        for (i in 0 until samples) {
            val sx = cx - span + i * step
            val sy = heightAt(sx)
            val dx = cx - sx
            val dy = cy - sy
            val dSq = dx * dx + dy * dy
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestSampleX = sx
                bestSampleY = sy
            }
        }

        // Local golden/secant refinement around best sample for smooth normal & exact penetration
        var refineStep = step * 0.45f
        repeat(3) {
            val lx = bestSampleX - refineStep
            val ly = heightAt(lx)
            val lDistSq = (cx - lx) * (cx - lx) + (cy - ly) * (cy - ly)
            if (lDistSq < bestDistSq) {
                bestDistSq = lDistSq
                bestSampleX = lx
                bestSampleY = ly
            } else {
                val rx = bestSampleX + refineStep
                val ry = heightAt(rx)
                val rDistSq = (cx - rx) * (cx - rx) + (cy - ry) * (cy - ry)
                if (rDistSq < bestDistSq) {
                    bestDistSq = rDistSq
                    bestSampleX = rx
                    bestSampleY = ry
                }
            }
            refineStep *= 0.45f
        }

        val centerTerrainY = heightAt(cx)
        val (surfNx, surfNy) = normalAt(bestSampleX)

        if (cy < centerTerrainY) {
            // Wheel center fell below terrain surface (deep impact): push strictly out along surface normal
            val (cNx, cNy) = normalAt(cx)
            val penetration = (centerTerrainY - cy) * cNy + radius
            bestPenetration = penetration
            bestContact = SurfaceContact(
                pointX = cx,
                pointY = centerTerrainY,
                normalX = cNx,
                normalY = cNy,
                tangentX = cNy,
                tangentY = -cNx,
                penetration = penetration,
                material = materialAt(cx),
                isObstacle = false
            )
        } else {
            val dist = sqrt(bestDistSq)
            val penetration = radius - dist
            if (penetration > 0f) {
                val nx: Float
                val ny: Float
                if (dist > 1e-4f) {
                    // Blend radial vector with surface normal slightly for crease stability
                    val rnx = (cx - bestSampleX) / dist
                    val rny = (cy - bestSampleY) / dist
                    val bx = rnx * 0.72f + surfNx * 0.28f
                    val by = rny * 0.72f + surfNy * 0.28f
                    val bLen = hypot(bx, by).coerceAtLeast(1e-5f)
                    nx = bx / bLen
                    ny = by / bLen
                } else {
                    nx = surfNx
                    ny = surfNy
                }
                // Tangent points generally +X: (ny, -nx)
                bestPenetration = penetration
                bestContact = SurfaceContact(
                    pointX = bestSampleX,
                    pointY = bestSampleY,
                    normalX = nx,
                    normalY = ny,
                    tangentX = ny,
                    tangentY = -nx,
                    penetration = penetration,
                    material = materialAt(bestSampleX),
                    isObstacle = false
                )
            }
        }

        // 2. Check solid physical obstacles in range
        val obstacles = obstaclesInRange(cx - radius - 1.5f, cx + radius + 1.5f)
        for (obs in obstacles) {
            val dx = cx - obs.x
            val dy = cy - obs.y
            val dist = hypot(dx, dy)
            val combinedR = radius + obs.radius
            val pen = combinedR - dist
            if (pen > bestPenetration) {
                val nx = if (dist > 1e-4f) dx / dist else 0f
                val ny = if (dist > 1e-4f) dy / dist else 1f
                bestPenetration = pen
                bestContact = SurfaceContact(
                    pointX = obs.x + nx * obs.radius,
                    pointY = obs.y + ny * obs.radius,
                    normalX = nx,
                    normalY = ny,
                    tangentX = ny,
                    tangentY = -nx,
                    penetration = pen,
                    material = SurfaceMaterial(
                        name = "rock_obstacle",
                        friction = obs.friction,
                        rollingResistance = 0.025f,
                        restitution = obs.restitution
                    ),
                    isObstacle = true
                )
            }
        }

        return bestContact
    }

    /**
     * Exact point-vs-terrain and point-vs-obstacle penetration query for chassis collision hull vertices.
     */
    fun findPointContact(px: Float, py: Float, pointRadius: Float = 0.06f): SurfaceContact? {
        var bestContact: SurfaceContact? = null
        var bestPen = 0f

        val ty = heightAt(px)
        val (nx, ny) = normalAt(px)
        val signedHeight = (py - ty) * ny
        val terrainPen = pointRadius - signedHeight
        if (terrainPen > 0f) {
            bestPen = terrainPen
            bestContact = SurfaceContact(
                pointX = px,
                pointY = ty,
                normalX = nx,
                normalY = ny,
                tangentX = ny,
                tangentY = -nx,
                penetration = terrainPen,
                material = materialAt(px),
                isObstacle = false
            )
        }

        val obstacles = obstaclesInRange(px - pointRadius - 1.5f, px + pointRadius + 1.5f)
        for (obs in obstacles) {
            val dx = px - obs.x
            val dy = py - obs.y
            val dist = hypot(dx, dy)
            val pen = (obs.radius + pointRadius) - dist
            if (pen > bestPen) {
                val onx = if (dist > 1e-4f) dx / dist else 0f
                val ony = if (dist > 1e-4f) dy / dist else 1f
                bestPen = pen
                bestContact = SurfaceContact(
                    pointX = obs.x + onx * obs.radius,
                    pointY = obs.y + ony * obs.radius,
                    normalX = onx,
                    normalY = ony,
                    tangentX = ony,
                    tangentY = -onx,
                    penetration = pen,
                    material = SurfaceMaterial(
                        name = "rock_obstacle",
                        friction = obs.friction,
                        rollingResistance = 0.025f,
                        restitution = obs.restitution
                    ),
                    isObstacle = true
                )
            }
        }

        return bestContact
    }
}
