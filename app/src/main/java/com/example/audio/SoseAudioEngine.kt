package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.opengl.Matrix
import com.example.engine3d.Math3D
import com.example.engine3d.Ray3
import com.example.model.*
import kotlin.concurrent.thread
import kotlin.math.*

data class SoseAcousticReport(
    val roomWidthMeters: Float = 0f,
    val roomDepthMeters: Float = 0f,
    val ceilingHeightMeters: Float = 0f,
    val isOpenSky: Boolean = true,
    val avgWallThicknessMeters: Float = 0f,
    val ceilingThicknessMeters: Float = 0f,
    val openingRatio: Float = 1f,
    val corridorFactor: Float = 0f,
    val speedOfSoundMps: Float = 343f,
    val maxTravelDistanceMeters: Float = 0f,
    val waveArrivalMs: Float = 0f,
    val activeWaveCount: Int = 0,
    val occlusionWallCount: Int = 0,
    val occlusionThicknessMeters: Float = 0f,
    val directGain: Float = 1f,
    val directionalGain: Float = 1f,
    val directionLabel: String = "Frente (normal)",
    val stereoPan: Float = 0f,
    val echoTriggered: Boolean = false,
    val echoDelayMs: Float = 0f,
    val echoDecay: Float = 0f,
    val reverbTailSeconds: Float = 0f,
    val obstacleCountRead: Int = 0
)

private data class SceneSolidCollider(
    val id: String,
    val worldMatrix: FloatArray,
    val invWorldMatrix: FloatArray,
    val scale: Vec3,
    val localMin: FloatArray,
    val localMax: FloatArray
)

/**
 * S-O-S-E (Spatial Acoustic & Geometry-Driven Echo Engine).
 * Operates automatically without manual activation: reads live scene geometry in real time
 * (room size, wall & ceiling thickness, ceiling height, openings, and corridors) and propagates
 * invisible 3D sound wavefronts with physical speed, dissipation distance, occlusion, and
 * listener-facing directional attenuation.
 */
object SoseAudioEngine {

    private const val SAMPLE_RATE = 22050

    fun analyzeSceneAcoustics(
        objects: List<SceneObject>,
        renderSettings: RenderSettings,
        listenerPos: Vec3,
        listenerForward: Vec3,
        sourceObj: SceneObject?
    ): SoseAcousticReport {
        val solids = buildSolidColliders(objects, excludeIds = setOfNotNull(sourceObj?.id))
        val sourcePos = sourceObj?.position ?: listenerPos
        val config = sourceObj?.soseConfig ?: SoseAudioConfig()

        // Cast 16 horizontal acoustic probe rays from source to measure room size, wall thickness, openings, corridors
        val horizontalRays = 16
        val wallDistances = mutableListOf<Float>()
        val wallThicknesses = mutableListOf<Float>()
        var escapedRays = 0

        for (i in 0 until horizontalRays) {
            val angle = (i.toFloat() / horizontalRays) * (2f * PI.toFloat())
            val dir = floatArrayOf(cos(angle), 0f, sin(angle))
            val ray = Ray3(sourcePos.toFloatArray(), dir)
            val hit = castClosestSolidHit(ray, solids, maxDist = 80f)
            if (hit == null) {
                escapedRays++
            } else {
                wallDistances.add(hit.distance)
                wallThicknesses.add(hit.thicknessMeters)
            }
        }

        // Measure ceiling height and ceiling thickness via upward ray
        val upHit = castClosestSolidHit(
            Ray3(sourcePos.toFloatArray(), floatArrayOf(0f, 1f, 0f)),
            solids,
            maxDist = 60f
        )
        val isOpenSky = upHit == null
        val ceilingHeight = upHit?.distance ?: 0f
        val ceilingThickness = upHit?.thicknessMeters ?: 0f

        // Compute room width & depth along X and Z axes
        val hitPosX = castClosestSolidHit(Ray3(sourcePos.toFloatArray(), floatArrayOf(1f, 0f, 0f)), solids, 80f)?.distance ?: 30f
        val hitNegX = castClosestSolidHit(Ray3(sourcePos.toFloatArray(), floatArrayOf(-1f, 0f, 0f)), solids, 80f)?.distance ?: 30f
        val hitPosZ = castClosestSolidHit(Ray3(sourcePos.toFloatArray(), floatArrayOf(0f, 0f, 1f)), solids, 80f)?.distance ?: 30f
        val hitNegZ = castClosestSolidHit(Ray3(sourcePos.toFloatArray(), floatArrayOf(0f, 0f, -1f)), solids, 80f)?.distance ?: 30f

        val roomWidth = hitPosX + hitNegX
        val roomDepth = hitPosZ + hitNegZ
        val minSpan = min(roomWidth, roomDepth).coerceAtLeast(0.5f)
        val maxSpan = max(roomWidth, roomDepth)
        val corridorFactor = ((maxSpan / minSpan - 1f) / 3f).coerceIn(0f, 1f)

        val openingRatio = escapedRays.toFloat() / horizontalRays.toFloat()
        val avgWallThickness = if (wallThicknesses.isEmpty()) 0f else wallThicknesses.average().toFloat()
        val enclosure = (1f - openingRatio) * (if (isOpenSky) 0.45f else 1f)

        // Speed of sound adapts automatically to environment temperature/weather density + corridor waveguiding
        val envSpeedOffset = when (renderSettings.environment) {
            EnvironmentPreset.NIGHT -> -6f
            EnvironmentPreset.SUNSET -> -2f
            EnvironmentPreset.DAYLIGHT -> 2f
            EnvironmentPreset.STUDIO -> 0f
        }
        val weatherSpeedOffset = when (renderSettings.weather) {
            WeatherPreset.FOG -> -4f
            WeatherPreset.STORM -> -8f
            WeatherPreset.OVERCAST -> -2f
            else -> 0f
        }
        val corridorWaveguide = 1f + corridorFactor * 0.08f
        val speedOfSound = (343f + envSpeedOffset + weatherSpeedOffset) *
            corridorWaveguide * config.speedScale.coerceIn(0.25f, 3f)

        // Propagation distance limit depends on source level (dB), openings/corridors, and wall absorption
        val corridorCarryBoost = 1f + corridorFactor * 0.48f
        val openAirFade = 1f - openingRatio * 0.28f
        val maxTravelDist = (config.maxRangeMeters * (config.sourceGainDb / 72f) * corridorCarryBoost * openAirFade)
            .coerceAtLeast(2f)

        // Trace invisible 3D acoustic wavefronts (azimuth + elevation rays with up to 3 geometric reflections)
        val waveStats = propagateInvisibleWaves(
            sourcePos = sourcePos.toFloatArray(),
            solids = solids,
            maxTravelDist = maxTravelDist,
            avgWallAbsorption = (0.18f + min(avgWallThickness, 2f) * 0.14f).coerceIn(0.15f, 0.72f)
        )

        // Occlusion along direct ray from source to listener
        val toListener = floatArrayOf(
            listenerPos.x - sourcePos.x,
            listenerPos.y - sourcePos.y,
            listenerPos.z - sourcePos.z
        )
        val listenerDist = sqrt(toListener[0] * toListener[0] + toListener[1] * toListener[1] + toListener[2] * toListener[2])
        val waveArrivalMs = if (listenerDist > 0.01f) (listenerDist / speedOfSound.coerceAtLeast(20f)) * 1000f else 0f
        val occlusionHits = if (config.occlusionEnabled && listenerDist > 0.05f) {
            val dir = floatArrayOf(toListener[0] / listenerDist, toListener[1] / listenerDist, toListener[2] / listenerDist)
            castAllSolidHits(Ray3(sourcePos.toFloatArray(), dir), solids, listenerDist)
        } else emptyList()

        val totalOcclusionThickness = occlusionHits.sumOf { it.thicknessMeters.toDouble() }.toFloat()

        // Distance attenuation (sound travels until vanishing at maxTravelDist) + wall thickness transmission loss
        val distanceRatio = (listenerDist / maxTravelDist).coerceIn(0f, 1f)
        val distanceGain = (1f - distanceRatio).pow(1.55f)
        val wallLoss = exp(-totalOcclusionThickness * 0.85f)
        val directGain = (distanceGain * wallLoss).coerceIn(0f, 1f)

        // Directional listener gain:
        // - Sound arriving in front of where the player is facing: normal clarity (1.0x)
        // - Sound arriving from sides: reduced (~0.62x)
        // - Sound arriving from behind: noticeably quieter (~0.28x)
        val fwd = floatArrayOf(listenerForward.x, listenerForward.y, listenerForward.z).also { Math3D.normalize3(it) }
        val toSourceDir = if (listenerDist > 0.001f) {
            floatArrayOf(-toListener[0] / listenerDist, -toListener[1] / listenerDist, -toListener[2] / listenerDist)
        } else fwd.copyOf()
        val facingDot = Math3D.dot3(fwd, toSourceDir).coerceIn(-1f, 1f)

        val right = Math3D.cross3(fwd, floatArrayOf(0f, 1f, 0f)).also { Math3D.normalize3(it) }
        val stereoPan = Math3D.dot3(right, toSourceDir).coerceIn(-1f, 1f)

        val baseDirectional = when {
            facingDot >= 0.55f -> 1.0f // Frente do jogador: volume normal
            facingDot >= 0f -> 0.62f + 0.38f * (facingDot / 0.55f) // Lateral -> Frente
            else -> 0.28f + 0.34f * (facingDot + 1f).coerceIn(0f, 1f) // Atrás -> Lateral
        }
        val directionalGain = (baseDirectional * config.directionalSensitivity).coerceIn(0.15f, 1.25f)
        val directionLabel = when {
            listenerDist <= 0.05f -> "Centro (normal)"
            facingDot >= 0.55f -> "Frente (normal)"
            facingDot >= -0.25f -> if (stereoPan < 0f) "Esquerda (reduzido)" else "Direita (reduzido)"
            else -> "Atrás (mais baixo)"
        }

        // Real-time echo trigger depends on sound height/level (dB) vs echo threshold & live bounce geometry
        val effectiveReflectionDist = when {
            waveStats.avgBounceDist > 0.5f -> waveStats.avgBounceDist
            wallDistances.isNotEmpty() -> wallDistances.average().toFloat()
            else -> 0f
        }
        val roomVolume = roomWidth * roomDepth * (if (isOpenSky) 12f else ceilingHeight.coerceAtLeast(1.5f))
        val echoEnergy = (config.sourceGainDb - config.echoThresholdDb) / 40f
        val echoTriggered = (enclosure > 0.14f || waveStats.bounceCount > 0) &&
            effectiveReflectionDist > 0.9f &&
            echoEnergy > 0.05f
        val echoDelayMs = if (echoTriggered) {
            ((2f * effectiveReflectionDist) / speedOfSound.coerceAtLeast(50f)) * 1000f
        } else 0f
        val echoDecay = if (echoTriggered) {
            (enclosure * (0.35f + 0.45f * (1f - openingRatio)) * (0.7f + min(avgWallThickness, 2f) * 0.15f))
                .coerceIn(0.08f, 0.88f)
        } else 0f
        val reverbTailSec = if (echoTriggered) {
            (0.049f * roomVolume.pow(0.35f) * max(enclosure, 0.22f) * (1f + corridorFactor * 0.4f)).coerceIn(0.12f, 4.5f)
        } else 0f

        return SoseAcousticReport(
            roomWidthMeters = roomWidth,
            roomDepthMeters = roomDepth,
            ceilingHeightMeters = ceilingHeight,
            isOpenSky = isOpenSky,
            avgWallThicknessMeters = avgWallThickness,
            ceilingThicknessMeters = ceilingThickness,
            openingRatio = openingRatio,
            corridorFactor = corridorFactor,
            speedOfSoundMps = speedOfSound,
            maxTravelDistanceMeters = maxTravelDist,
            waveArrivalMs = waveArrivalMs,
            activeWaveCount = waveStats.waveSegments,
            occlusionWallCount = occlusionHits.size,
            occlusionThicknessMeters = totalOcclusionThickness,
            directGain = directGain,
            directionalGain = directionalGain,
            directionLabel = directionLabel,
            stereoPan = stereoPan,
            echoTriggered = echoTriggered,
            echoDelayMs = echoDelayMs,
            echoDecay = echoDecay,
            reverbTailSeconds = reverbTailSec,
            obstacleCountRead = solids.size
        )
    }

    private data class WavePropagationStats(
        val waveSegments: Int,
        val bounceCount: Int,
        val avgBounceDist: Float
    )

    private fun propagateInvisibleWaves(
        sourcePos: FloatArray,
        solids: List<SceneSolidCollider>,
        maxTravelDist: Float,
        avgWallAbsorption: Float
    ): WavePropagationStats {
        if (solids.isEmpty()) {
            return WavePropagationStats(waveSegments = 24, bounceCount = 0, avgBounceDist = 0f)
        }
        val azimuthCount = 8
        val elevations = floatArrayOf(-0.18f, 0.12f, 0.48f)
        var waveSegments = 0
        var bounceCount = 0
        var bounceDistSum = 0f

        for (elev in elevations) {
            val horizScale = sqrt(max(0f, 1f - elev * elev))
            for (az in 0 until azimuthCount) {
                val angle = (az.toFloat() / azimuthCount) * (2f * PI.toFloat())
                var origin = sourcePos.copyOf()
                var dir = floatArrayOf(cos(angle) * horizScale, elev, sin(angle) * horizScale)
                    .also { Math3D.normalize3(it) }
                var remainingDist = maxTravelDist
                var waveEnergy = 1.0f

                for (bounce in 0..2) {
                    waveSegments++
                    if (remainingDist <= 0.4f || waveEnergy < 0.08f) break
                    val hit = castClosestSolidHit(Ray3(origin, dir), solids, remainingDist) ?: break
                    bounceCount++
                    bounceDistSum += hit.distance
                    remainingDist -= hit.distance
                    waveEnergy *= (1f - avgWallAbsorption)
                    origin = floatArrayOf(
                        origin[0] + dir[0] * hit.distance + hit.normal[0] * 0.03f,
                        origin[1] + dir[1] * hit.distance + hit.normal[1] * 0.03f,
                        origin[2] + dir[2] * hit.distance + hit.normal[2] * 0.03f
                    )
                    val dotNL = Math3D.dot3(dir, hit.normal)
                    dir = floatArrayOf(
                        dir[0] - 2f * dotNL * hit.normal[0],
                        dir[1] - 2f * dotNL * hit.normal[1],
                        dir[2] - 2f * dotNL * hit.normal[2]
                    ).also { Math3D.normalize3(it) }
                }
            }
        }
        val avgBounceDist = if (bounceCount > 0) bounceDistSum / bounceCount.toFloat() else 0f
        return WavePropagationStats(waveSegments, bounceCount, avgBounceDist)
    }

    /**
     * Synthesizes a real-time acoustic impulse using only the live geometry-computed
     * delay taps, wall-thickness low-pass filtering, directional panning, and speed of sound.
     */
    fun playRealTimeAcousticPulse(report: SoseAcousticReport, baseFreqHz: Float) {
        thread(isDaemon = true) {
            runCatching {
                val durationSec = (0.35f + report.reverbTailSeconds).coerceIn(0.45f, 2.8f)
                val totalSamples = (SAMPLE_RATE * durationSec).toInt()
                val stereo = ShortArray(totalSamples * 2)

                // Generate dry source pulse (55ms harmonic ping)
                val dryLen = (SAMPLE_RATE * 0.06f).toInt()
                val dry = FloatArray(totalSamples)
                val freq = baseFreqHz.coerceIn(110f, 1800f)
                for (i in 0 until dryLen.coerceAtMost(totalSamples)) {
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = exp(-t * 48f) * sin(min(1f, t / 0.004f) * PI.toFloat() * 0.5f)
                    dry[i] = (sin(2f * PI.toFloat() * freq * t) * 0.7f +
                        sin(2f * PI.toFloat() * freq * 1.5f * t) * 0.3f) * env
                }

                // Multi-tap real-time reflection synthesis from measured geometry & wave arrival delay
                val wet = FloatArray(totalSamples)
                val directDelaySamples = ((report.waveArrivalMs / 1000f) * SAMPLE_RATE).toInt().coerceIn(0, totalSamples / 3)
                val directAmp = (report.directGain * report.directionalGain).coerceIn(0.05f, 1f)
                for (i in 0 until dryLen) {
                    val idx = i + directDelaySamples
                    if (idx < totalSamples) {
                        wet[idx] += dry[i] * directAmp
                    }
                }

                if (report.echoTriggered && report.echoDelayMs > 2f) {
                    val delaySamples = ((report.echoDelayMs / 1000f) * SAMPLE_RATE).toInt().coerceAtLeast(32)
                    val tapCount = (3 + (report.reverbTailSeconds * 3f).toInt()).coerceIn(2, 10)
                    for (tap in 1..tapCount) {
                        val offset = directDelaySamples + (delaySamples * tap * (1f + report.corridorFactor * 0.15f)).toInt()
                        val amp = report.echoDecay.pow(tap.toFloat()) * report.directionalGain * 0.65f
                        if (amp < 0.01f) break
                        for (i in 0 until dryLen) {
                            val idx = i + offset
                            if (idx < totalSamples) {
                                wet[idx] += dry[i] * amp
                            }
                        }
                    }
                }

                // Low-pass filter proportional to wall occlusion thickness
                val lpAlpha = (1f / (1f + report.occlusionThicknessMeters * 1.8f)).coerceIn(0.08f, 1f)
                var prev = 0f
                val leftGain = sqrt(((1f - report.stereoPan) * 0.5f).coerceIn(0.05f, 1f))
                val rightGain = sqrt(((1f + report.stereoPan) * 0.5f).coerceIn(0.05f, 1f))

                for (i in 0 until totalSamples) {
                    prev += lpAlpha * (wet[i] - prev)
                    val clamped = (prev * 0.85f).coerceIn(-1f, 1f)
                    stereo[i * 2] = (clamped * leftGain * 32767f).toInt().toShort()
                    stereo[i * 2 + 1] = (clamped * rightGain * 32767f).toInt().toShort()
                }

                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(minBuf, stereo.size * 2))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(stereo, 0, stereo.size)
                track.play()
                Thread.sleep((durationSec * 1000f).toLong() + 120L)
                track.stop()
                track.release()
            }
        }
    }

    private data class SolidHit(
        val distance: Float,
        val thicknessMeters: Float,
        val normal: FloatArray
    )

    private fun buildSolidColliders(objects: List<SceneObject>, excludeIds: Set<String>): List<SceneSolidCollider> {
        val byId = objects.associateBy { it.id }
        val list = ArrayList<SceneSolidCollider>()
        for (obj in objects) {
            if (!obj.visible || obj.id in excludeIds) continue
            if (obj.type in setOf(
                    ObjectKind.GROUP, ObjectKind.LIGHT, ObjectKind.UI_ELEMENT,
                    ObjectKind.EFFECT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER
                )
            ) continue

            val world = composeWorld(obj, byId)
            val inv = FloatArray(16)
            if (!Matrix.invertM(inv, 0, world, 0)) continue
            val (lMin, lMax) = when (obj.type) {
                ObjectKind.PLANE, ObjectKind.CIRCLE, ObjectKind.SQUARE ->
                    floatArrayOf(-0.5f, -0.04f, -0.5f) to floatArrayOf(0.5f, 0.04f, 0.5f)
                ObjectKind.SQUARE_FORWARD ->
                    floatArrayOf(-0.5f, -0.5f, -0.04f) to floatArrayOf(0.5f, 0.5f, 0.04f)
                ObjectKind.TERRAIN ->
                    floatArrayOf(-12f, -(obj.terrainAmplitude ?: 1.35f), -12f) to
                        floatArrayOf(12f, obj.terrainAmplitude ?: 1.35f, 12f)
                else ->
                    floatArrayOf(-0.5f, -0.5f, -0.5f) to floatArrayOf(0.5f, 0.5f, 0.5f)
            }
            list.add(SceneSolidCollider(obj.id, world, inv, obj.scale, lMin, lMax))
        }
        return list
    }

    private fun composeWorld(obj: SceneObject, byId: Map<String, SceneObject>): FloatArray {
        val local = Math3D.composeMatrix(obj.position, obj.rotation, obj.scale)
        val pid = obj.parentId ?: return local
        val parent = byId[pid] ?: return local
        if (parent.type != ObjectKind.GROUP) return local
        val pMat = composeWorld(parent, byId)
        return FloatArray(16).also { Matrix.multiplyMM(it, 0, pMat, 0, local, 0) }
    }

    private fun intersectRayCollider(ray: Ray3, col: SceneSolidCollider): SolidHit? {
        val o4 = FloatArray(4)
        val d4 = FloatArray(4)
        Matrix.multiplyMV(o4, 0, col.invWorldMatrix, 0, floatArrayOf(ray.origin[0], ray.origin[1], ray.origin[2], 1f), 0)
        Matrix.multiplyMV(d4, 0, col.invWorldMatrix, 0, floatArrayOf(ray.dir[0], ray.dir[1], ray.dir[2], 0f), 0)

        var tmin = 0f
        var tmax = Float.MAX_VALUE
        var hitAxis = 1
        var hitSign = 1f
        for (i in 0..2) {
            if (abs(d4[i]) < 1e-6f) {
                if (o4[i] < col.localMin[i] || o4[i] > col.localMax[i]) return null
            } else {
                var t1 = (col.localMin[i] - o4[i]) / d4[i]
                var t2 = (col.localMax[i] - o4[i]) / d4[i]
                var s1 = -1f
                if (t1 > t2) {
                    val tmp = t1; t1 = t2; t2 = tmp
                    s1 = 1f
                }
                if (t1 > tmin) {
                    tmin = t1
                    hitAxis = i
                    hitSign = s1
                }
                tmax = min(tmax, t2)
                if (tmin > tmax) return null
            }
        }
        if (tmin <= 0.02f) return null
        val pEntryLocal = floatArrayOf(o4[0] + d4[0] * tmin, o4[1] + d4[1] * tmin, o4[2] + d4[2] * tmin, 1f)
        val pExitLocal = floatArrayOf(o4[0] + d4[0] * tmax, o4[1] + d4[1] * tmax, o4[2] + d4[2] * tmax, 1f)
        val localNormal = floatArrayOf(
            if (hitAxis == 0) hitSign else 0f,
            if (hitAxis == 1) hitSign else 0f,
            if (hitAxis == 2) hitSign else 0f,
            0f
        )
        val worldNormal4 = FloatArray(4)
        val pEntryW = FloatArray(4)
        val pExitW = FloatArray(4)
        Matrix.multiplyMV(pEntryW, 0, col.worldMatrix, 0, pEntryLocal, 0)
        Matrix.multiplyMV(pExitW, 0, col.worldMatrix, 0, pExitLocal, 0)
        Matrix.multiplyMV(worldNormal4, 0, col.worldMatrix, 0, localNormal, 0)
        val wNorm = floatArrayOf(worldNormal4[0], worldNormal4[1], worldNormal4[2]).also { Math3D.normalize3(it) }

        val dist = sqrt(
            (pEntryW[0] - ray.origin[0]).pow(2) +
                (pEntryW[1] - ray.origin[1]).pow(2) +
                (pEntryW[2] - ray.origin[2]).pow(2)
        )
        val thickness = sqrt(
            (pExitW[0] - pEntryW[0]).pow(2) +
                (pExitW[1] - pEntryW[1]).pow(2) +
                (pExitW[2] - pEntryW[2]).pow(2)
        )
        return SolidHit(dist, thickness, wNorm)
    }

    private fun castClosestSolidHit(ray: Ray3, solids: List<SceneSolidCollider>, maxDist: Float): SolidHit? {
        var best: SolidHit? = null
        for (col in solids) {
            val hit = intersectRayCollider(ray, col) ?: continue
            if (hit.distance <= maxDist && (best == null || hit.distance < best.distance)) {
                best = hit
            }
        }
        return best
    }

    private fun castAllSolidHits(ray: Ray3, solids: List<SceneSolidCollider>, maxDist: Float): List<SolidHit> {
        val hits = ArrayList<SolidHit>()
        for (col in solids) {
            val hit = intersectRayCollider(ray, col) ?: continue
            if (hit.distance < maxDist) hits.add(hit)
        }
        return hits
    }
}
