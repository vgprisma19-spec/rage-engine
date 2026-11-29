package com.example.engine3d

import com.example.model.CloudFormation
import com.example.model.RenderSettings
import com.example.model.WeatherPreset
import kotlin.math.*

/**
 * Guerrilla Nubis / Nubis3-inspired Weather Map 2D + Low-Detail 3D Voxel Grid generator.
 * - Weather Map 2D (128x128 RGBA8): R = Coverage, G = CloudType (0 Stratus, 0.5 Cumulus, 1.0 Cumulonimbus),
 *   B = Precipitation/Absorption, A = Top Height / Anvil scale.
 * - Voxel Grid 3D (32x8x32 RGBA8): R = Macro Voxel Density, G = Compressed Empty-Space SDF Distance,
 *   B = Pre-integrated Voxel Light Grid, A = Height/Turbulence bias.
 */
class NubisAtmosphereSystem(private val seed: Float) {

    companion object {
        const val WEATHER_SIZE = 128
        const val VOXEL_X = 32
        const val VOXEL_Y = 8
        const val VOXEL_Z = 32
    }

    var weatherMapTexId: Int = 0
        private set
    var voxelGridTexId: Int = 0
        private set

    private var lastSignature: String = ""

    /** Called after EGL recreates the GL context; the old texture names are no longer valid. */
    fun onGlContextLost() {
        weatherMapTexId = 0
        voxelGridTexId = 0
        lastSignature = ""
    }

    fun syncTexturesIfNeeded(settings: RenderSettings, cloudType: Int) {
        val sig = "${settings.weather.wireName}|${settings.cloudFormation.wireName}|$cloudType|" +
            "${(settings.cloudCoverage * 100).toInt()}|${settings.cloudDensity.toBits()}|" +
            "${(settings.precipitation * 100).toInt()}"
        if (sig == lastSignature && weatherMapTexId != 0 && voxelGridTexId != 0) return
        lastSignature = sig

        val weatherBytes = generateWeatherMapBytes(settings, cloudType)
        weatherMapTexId = GlTextureUtils.uploadRgba2DTexture(
            weatherMapTexId,
            WEATHER_SIZE,
            WEATHER_SIZE,
            weatherBytes
        )

        val voxelBytes = generateVoxelGridBytes(weatherBytes, settings, cloudType)
        voxelGridTexId = GlTextureUtils.uploadRgba3DTexture(
            voxelGridTexId,
            VOXEL_X,
            VOXEL_Y,
            VOXEL_Z,
            voxelBytes
        )
    }

    fun computeStormLightning(settings: RenderSettings, elapsedSec: Float): Float {
        if (settings.weather != WeatherPreset.STORM && settings.cloudFormation != CloudFormation.CUMULONIMBUS) {
            return 0f
        }
        val bucket = floor(elapsedSec * 1.4f)
        val trigger = fract(sin(bucket * 127.1f + seed * 0.01f) * 43758.5453f)
        if (trigger < 0.84f) return 0f
        val localT = elapsedSec * 1.4f - bucket
        val pulse1 = exp(-localT * 14f)
        val pulse2 = exp(-max(0f, localT - 0.14f) * 18f) * 0.7f
        return (pulse1 + pulse2).coerceIn(0f, 1.2f)
    }

    private fun generateWeatherMapBytes(settings: RenderSettings, cloudType: Int): ByteArray {
        val out = ByteArray(WEATHER_SIZE * WEATHER_SIZE * 4)
        val sX = fract(seed * 0.1031f) * 17f
        val sZ = fract(seed * 0.11369f) * 23f
        val baseCov = settings.cloudCoverage.coerceIn(0f, 1f)
        val basePrecip = settings.precipitation.coerceIn(0f, 1f)

        val targetType = when (cloudType) {
            1 -> 0.05f // Stratus
            3 -> 0.96f // Cumulonimbus
            2 -> 0.25f // Cirrus
            else -> 0.52f // Cumulus
        }

        var idx = 0
        for (y in 0 until WEATHER_SIZE) {
            val v = y.toFloat() / WEATHER_SIZE
            for (x in 0 until WEATHER_SIZE) {
                val u = x.toFloat() / WEATHER_SIZE
                // Tileable multi-octave harmonic weather fronts
                val macro = tileableFbm2D(u, v, 3f, sX, sZ)
                val meso = tileableFbm2D(u, v, 7f, sX + 4.1f, sZ + 9.2f)
                val front = macro * 0.68f + meso * 0.32f

                // Coverage shaped around user slider so 0.5 produces crisp isolated cloud fronts with blue sky gaps
                val covRaw = clamp01((front - (0.58f - baseCov * 0.44f)) * 2.65f + baseCov * 0.30f)
                val cov = covRaw * covRaw * (3f - 2f * covRaw)

                // Cloud type varies organically across meteorological fronts when AUTO
                val typeMix = if (settings.cloudFormation == CloudFormation.AUTO) {
                    val stormBoost = if (settings.weather == WeatherPreset.STORM) 0.38f else 0f
                    clamp01(targetType * 0.65f + macro * 0.35f + stormBoost)
                } else {
                    clamp01(targetType * 0.88f + (meso - 0.5f) * 0.18f)
                }

                // Precipitation concentrates in dense cloud cores
                val precip = clamp01(basePrecip * (0.35f + 0.95f * cov * macro))
                // Height/anvil scale
                val topScale = clamp01(0.42f + 0.42f * typeMix + 0.28f * cov)

                out[idx++] = (cov * 255f).toInt().coerceIn(0, 255).toByte()
                out[idx++] = (typeMix * 255f).toInt().coerceIn(0, 255).toByte()
                out[idx++] = (precip * 255f).toInt().coerceIn(0, 255).toByte()
                out[idx++] = (topScale * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    private fun generateVoxelGridBytes(weatherBytes: ByteArray, settings: RenderSettings, cloudType: Int): ByteArray {
        val total = VOXEL_X * VOXEL_Y * VOXEL_Z
        val densityGrid = FloatArray(total)
        val lightGrid = FloatArray(total)
        val sdfGrid = FloatArray(total)
        val turbGrid = FloatArray(total)

        // Step 1: Populate low-detail macro cloud voxel density from Weather Map + vertical profile
        for (z in 0 until VOXEL_Z) {
            val wz = ((z + 0.5f) / VOXEL_Z * WEATHER_SIZE).toInt().coerceIn(0, WEATHER_SIZE - 1)
            for (x in 0 until VOXEL_X) {
                val wx = ((x + 0.5f) / VOXEL_X * WEATHER_SIZE).toInt().coerceIn(0, WEATHER_SIZE - 1)
                val wIdx = (wz * WEATHER_SIZE + wx) * 4
                val cov = (weatherBytes[wIdx].toInt() and 0xFF) / 255f
                val cType = (weatherBytes[wIdx + 1].toInt() and 0xFF) / 255f
                val topScale = (weatherBytes[wIdx + 3].toInt() and 0xFF) / 255f

                for (y in 0 until VOXEL_Y) {
                    val h = (y + 0.5f) / VOXEL_Y
                    val vIdx = (z * VOXEL_Y + y) * VOXEL_X + x

                    val baseFade = smoothstep(0.02f, 0.16f, h)
                    val maxH = when {
                        cloudType == 1 -> 0.62f
                        cloudType == 2 -> 0.94f
                        cloudType == 3 -> 0.96f
                        else -> 0.48f + topScale * 0.46f
                    }
                    val topFade = 1f - smoothstep(maxH - 0.18f, maxH + 0.04f, h)
                    val anvilBoost = if (cType > 0.72f && h > 0.68f) 0.25f * (1f - smoothstep(0.86f, 1.0f, h)) else 0f
                    val d = clamp01((cov * baseFade * topFade + anvilBoost * cov) * settings.cloudDensity.coerceIn(0.25f, 1.6f))
                    densityGrid[vIdx] = d
                    turbGrid[vIdx] = clamp01(0.35f + 0.65f * h * (0.5f + 0.5f * cType))
                }
            }
        }

        // Step 2: Pre-integrate Nubis3 voxel light column attenuation (top-down + sun bias)
        for (z in 0 until VOXEL_Z) {
            for (x in 0 until VOXEL_X) {
                var accumOptical = 0f
                for (y in (VOXEL_Y - 1) downTo 0) {
                    val vIdx = (z * VOXEL_Y + y) * VOXEL_X + x
                    val d = densityGrid[vIdx]
                    val energy = exp(-accumOptical * 1.15f)
                    lightGrid[vIdx] = clamp01(energy)
                    accumOptical += d * 0.34f
                }
            }
        }

        // Step 3: Compute compressed empty-space SDF bound in neighborhood
        for (z in 0 until VOXEL_Z) {
            for (y in 0 until VOXEL_Y) {
                for (x in 0 until VOXEL_X) {
                    val vIdx = (z * VOXEL_Y + y) * VOXEL_X + x
                    if (densityGrid[vIdx] > 0.015f) {
                        sdfGrid[vIdx] = 0f
                    } else {
                        var minDist = 3.0f
                        for (dz in -2..2) {
                            val nz = (z + dz + VOXEL_Z) % VOXEL_Z
                            for (dy in -2..2) {
                                val ny = y + dy
                                if (ny !in 0 until VOXEL_Y) continue
                                for (dx in -2..2) {
                                    val nx = (x + dx + VOXEL_X) % VOXEL_X
                                    val nIdx = (nz * VOXEL_Y + ny) * VOXEL_X + nx
                                    if (densityGrid[nIdx] > 0.015f) {
                                        val dist = sqrt((dx * dx + dy * dy + dz * dz).toFloat())
                                        if (dist < minDist) minDist = dist
                                    }
                                }
                            }
                        }
                        sdfGrid[vIdx] = clamp01((minDist - 0.65f) / 2.5f)
                    }
                }
            }
        }

        val out = ByteArray(total * 4)
        var byteIdx = 0
        for (i in 0 until total) {
            out[byteIdx++] = (densityGrid[i] * 255f).toInt().coerceIn(0, 255).toByte()
            out[byteIdx++] = (sdfGrid[i] * 255f).toInt().coerceIn(0, 255).toByte()
            out[byteIdx++] = (lightGrid[i] * 255f).toInt().coerceIn(0, 255).toByte()
            out[byteIdx++] = (turbGrid[i] * 255f).toInt().coerceIn(0, 255).toByte()
        }
        return out
    }

    private fun tileableFbm2D(u: Float, v: Float, period: Float, offX: Float, offY: Float): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var p = period
        for (oct in 0 until 4) {
            sum += tileableNoise2D(u * p, v * p, p, offX + oct * 3.1f, offY + oct * 5.7f) * amp
            norm += amp
            amp *= 0.5f
            p *= 2f
        }
        return sum / norm
    }

    private fun tileableNoise2D(x: Float, y: Float, period: Float, offX: Float, offY: Float): Float {
        val xi = floor(x)
        val yi = floor(y)
        val xf = x - xi
        val yf = y - yi
        val ux = xf * xf * (3f - 2f * xf)
        val uy = yf * yf * (3f - 2f * yf)

        val x0 = ((xi % period) + period) % period
        val x1 = (((xi + 1f) % period) + period) % period
        val y0 = ((yi % period) + period) % period
        val y1 = (((yi + 1f) % period) + period) % period

        val n00 = hash2(x0 + offX, y0 + offY)
        val n10 = hash2(x1 + offX, y0 + offY)
        val n01 = hash2(x0 + offX, y1 + offY)
        val n11 = hash2(x1 + offX, y1 + offY)

        val nx0 = n00 + (n10 - n00) * ux
        val nx1 = n01 + (n11 - n01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    private fun hash2(x: Float, y: Float): Float {
        return fract(sin(x * 127.1f + y * 311.7f) * 43758.5453123f)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp01((x - edge0) / max(edge1 - edge0, 1e-5f))
        return t * t * (3f - 2f * t)
    }

    private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)
    private fun fract(v: Float): Float = v - floor(v)
}
