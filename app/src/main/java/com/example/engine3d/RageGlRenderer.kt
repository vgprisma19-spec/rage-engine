package com.example.engine3d

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.AssetImporter
import com.example.model.*
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class TransformSnapshot(
    val position: Vec3,
    val rotation: Vec3,
    val scale: Vec3
)

private data class CachedModelPart(
    val mesh: GpuMesh,
    val baseColorFactor: FloatArray,
    val metallicFactor: Float,
    val roughnessFactor: Float,
    val embeddedTexId: Int?
)

class RageGlRenderer(
    context: Context,
    private val onSelectObject: (String?) -> Unit,
    private val onTransformObject: (String, TransformSnapshot) -> Unit,
    private val onRendererError: (String?) -> Unit
) : GLSurfaceView.Renderer {

    private val appContext = context.applicationContext

    // Live state snapshots pushed from UI thread
    @Volatile var objects: List<SceneObject> = emptyList()
    @Volatile var assets: List<ProjectAsset> = emptyList()
    @Volatile var selectedId: String? = null
    @Volatile var tool: TransformTool = TransformTool.SELECT
    @Volatile var showGrid: Boolean = true
    @Volatile var renderSettings: RenderSettings = RenderSettings()
    @Volatile var playing: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                playTransitionPending = true
            }
        }
    // Camera state
    private var camTarget = floatArrayOf(0f, 0f, 0f)
    private var camYaw = 0.66f
    private var camPitch = 0.24f
    private var camDistance = 11.8f
    private val camPos = floatArrayOf(7f, 2.8f, 9f)
    private var savedCamSnapshot: Pair<FloatArray, FloatArray>? = null

    private var cameraFov = 55f
    private var cameraNear = 0.1f
    private var cameraFar = 220f
    @Volatile private var playTransitionPending = false

    // Matrices & viewport
    private var viewportW = 1
    private var viewportH = 1
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val invViewProjMatrix = FloatArray(16)
    private val prevViewProjMatrix = FloatArray(16)
    private val lightSpaceMatrix = FloatArray(16)

    // Programs & GPU geometry
    private var cloudRayProgram: GlProgram? = null
    private var cloudTemporalProgram: GlProgram? = null
    private var cloudCompositeProgram: GlProgram? = null
    private var shadowProgram: GlProgram? = null
    private var pbrProgram: GlProgram? = null
    private var unlitProgram: GlProgram? = null
    private var shadowFbo: ShadowFbo? = null
    private var cloudLowResFbo: ColorFbo? = null
    private var cloudHistoryFboA: ColorFbo? = null
    private var cloudHistoryFboB: ColorFbo? = null
    private var fullscreenQuad: FullscreenQuad? = null

    private var cubeMesh: GpuMesh? = null
    private var sphereMesh: GpuMesh? = null
    private var cylinderMesh: GpuMesh? = null
    private var coneMesh: GpuMesh? = null
    private var circleMesh: GpuMesh? = null
    private var torusMesh: GpuMesh? = null
    private var capsuleMesh: GpuMesh? = null
    private var halfCapsuleMesh: GpuMesh? = null
    private var squareMesh: GpuMesh? = null
    private var squareForwardMesh: GpuMesh? = null
    private var planeMesh: GpuMesh? = null
    private var lightMarkerMesh: GpuMesh? = null
    private var gridLines: GpuLines? = null
    private var axesLines: GpuLines? = null
    private var gizmoAxisLines: Array<GpuLines>? = null
    private var windEffectLines: GpuLines? = null
    private var uiFrameLines: GpuLines? = null

    @Volatile var liveListenerPos: Vec3 = Vec3(0f, 1.5f, 4f)
        private set
    @Volatile var liveListenerForward: Vec3 = Vec3(0f, 0f, -1f)
        private set

    // Nubis cloud textures & temporal history
    private var cloudBaseTexId = 0
    private var cloudDetailTexId = 0
    private var cloudBlueNoiseTexId = 0
    private var cloudTexturesReady = false
    private val cloudSeed = (Math.random() * 65536.0).toFloat()
    private val nubisSystem = NubisAtmosphereSystem(cloudSeed)
    private var hasValidCloudHistory = false
    private var historyIndex = 0
    private var frameCounter = 0

    // Caches
    private val terrainCache = ConcurrentHashMap<String, Pair<String, GpuMesh>>()
    private val textureCache = ConcurrentHashMap<String, Int>()
    private val modelCache = ConcurrentHashMap<String, List<CachedModelPart>>()
    private val worldMatrixCache = HashMap<String, FloatArray>()

    // Timing
    private var startTimeNs = System.nanoTime()
    private var lastFrameNs = System.nanoTime()

    // Gizmo dragging state
    private var activeGizmoAxis = -1 // 0=X, 1=Y, 2=Z
    private var gizmoDragStartParam = 0f
    private var gizmoInitialTransform: TransformSnapshot? = null
    private var physicsWorld: RagePhysicsWorld? = null

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            // EGL may recreate the context; names from the previous context must not be reused.
            textureCache.clear()
            modelCache.clear()
            terrainCache.clear()
            worldMatrixCache.clear()
            cloudBaseTexId = 0
            cloudDetailTexId = 0
            cloudBlueNoiseTexId = 0
            cloudTexturesReady = false
            nubisSystem.onGlContextLost()
            hasValidCloudHistory = false
            historyIndex = 0
            lastFrameNs = System.nanoTime()
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthFunc(GLES30.GL_LEQUAL)
            GLES30.glClearColor(0.082f, 0.114f, 0.137f, 1f)

            cloudRayProgram = GlProgram(RageShaders.QUAD_VERTEX, RageShaders.NUBIS_CLOUD_FRAGMENT)
            cloudTemporalProgram = GlProgram(RageShaders.QUAD_VERTEX, RageShaders.CLOUD_TEMPORAL_FRAGMENT)
            cloudCompositeProgram = GlProgram(RageShaders.QUAD_VERTEX, RageShaders.CLOUD_COMPOSITE_FRAGMENT)
            shadowProgram = GlProgram(RageShaders.SHADOW_VERTEX, RageShaders.SHADOW_FRAGMENT)
            pbrProgram = GlProgram(RageShaders.PBR_VERTEX, RageShaders.PBR_FRAGMENT)
            unlitProgram = GlProgram(RageShaders.UNLIT_VERTEX, RageShaders.UNLIT_FRAGMENT)

            shadowFbo = ShadowFbo(1024)
            cloudLowResFbo = ColorFbo(320, 180)
            cloudHistoryFboA = ColorFbo(320, 180)
            cloudHistoryFboB = ColorFbo(320, 180)
            fullscreenQuad = FullscreenQuad()

            cubeMesh = GpuMesh(MeshBuilders.buildCube())
            sphereMesh = GpuMesh(MeshBuilders.buildSphere())
            cylinderMesh = GpuMesh(MeshBuilders.buildCylinder())
            coneMesh = GpuMesh(MeshBuilders.buildCone())
            circleMesh = GpuMesh(MeshBuilders.buildCircle())
            torusMesh = GpuMesh(MeshBuilders.buildTorus())
            capsuleMesh = GpuMesh(MeshBuilders.buildCapsule(0.28f, 0.9f, 16))
            halfCapsuleMesh = GpuMesh(MeshBuilders.buildHalfCapsule())
            squareMesh = GpuMesh(MeshBuilders.buildSquare())
            squareForwardMesh = GpuMesh(MeshBuilders.buildSquareForward())
            planeMesh = GpuMesh(MeshBuilders.buildPlane())
            lightMarkerMesh = GpuMesh(MeshBuilders.buildSphere(0.14f, 16, 12))

            val (gPos, gCol) = MeshBuilders.buildGridLines(15)
            gridLines = GpuLines(gPos, gCol)
            axesLines = GpuLines(
                floatArrayOf(0f, 0f, 0f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f, 1.5f),
                floatArrayOf(0.95f, 0.35f, 0.35f, 0.95f, 0.35f, 0.35f, 0.45f, 0.92f, 0.45f, 0.45f, 0.92f, 0.45f, 0.38f, 0.65f, 0.98f, 0.38f, 0.65f, 0.98f)
            )
            gizmoAxisLines = arrayOf(
                GpuLines(floatArrayOf(0f, 0f, 0f, 1.6f, 0f, 0f), floatArrayOf(1f, 0.32f, 0.32f, 1f, 0.32f, 0.32f)),
                GpuLines(floatArrayOf(0f, 0f, 0f, 0f, 1.6f, 0f), floatArrayOf(0.55f, 0.95f, 0.42f, 0.55f, 0.95f, 0.42f)),
                GpuLines(floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.6f), floatArrayOf(0.35f, 0.68f, 1f, 0.35f, 0.68f, 1f))
            )
            windEffectLines = GpuLines(
                floatArrayOf(
                    -0.6f, 0.2f, -0.5f, -0.6f, 0.2f, 0.6f,
                    0.0f, 0.0f, -0.7f, 0.0f, 0.0f, 0.7f,
                    0.6f, -0.2f, -0.5f, 0.6f, -0.2f, 0.6f,
                    0.0f, 0.0f, 0.7f, -0.18f, 0.0f, 0.45f,
                    0.0f, 0.0f, 0.7f, 0.18f, 0.0f, 0.45f
                ),
                floatArrayOf(
                    0.58f, 0.92f, 0.85f, 0.58f, 0.92f, 0.85f,
                    0.64f, 0.95f, 0.72f, 0.64f, 0.95f, 0.72f,
                    0.58f, 0.92f, 0.85f, 0.58f, 0.92f, 0.85f,
                    0.64f, 0.95f, 0.72f, 0.64f, 0.95f, 0.72f,
                    0.64f, 0.95f, 0.72f, 0.64f, 0.95f, 0.72f
                )
            )
            uiFrameLines = GpuLines(
                floatArrayOf(
                    -0.5f, -0.5f, 0f,  0.5f, -0.5f, 0f,
                     0.5f, -0.5f, 0f,  0.5f,  0.5f, 0f,
                     0.5f,  0.5f, 0f, -0.5f,  0.5f, 0f,
                    -0.5f,  0.5f, 0f, -0.5f, -0.5f, 0f
                ),
                FloatArray(24) { idx ->
                    when (idx % 3) {
                        0 -> 0.45f
                        1 -> 0.78f
                        else -> 1.0f
                    }
                }
            )

            // Load pre-generated 3D Perlin-Worley / Detail / Blue Noise textures
            val baseTex = GlTextureUtils.loadVolume3DFromAsset(appContext.assets, "cloudNoiseBase.bin", 64)
            val detailTex = GlTextureUtils.loadVolume3DFromAsset(appContext.assets, "cloudNoiseDetail.bin", 32)
            val blueTex = GlTextureUtils.loadBlueNoiseFromAsset(appContext.assets, "cloudBlueNoise64.bin", 64)
            if (baseTex != null && detailTex != null && blueTex != null) {
                cloudBaseTexId = baseTex
                cloudDetailTexId = detailTex
                cloudBlueNoiseTexId = blueTex
                cloudTexturesReady = true
            }
            onRendererError(null)
        } catch (t: Throwable) {
            onRendererError("Erro ao compilar shader OpenGL ES 3.0: ${t.message}")
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        hasValidCloudHistory = false
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val frameIntervalNs = 1_000_000_000L / renderSettings.targetFps.coerceIn(15, 60)
        val remainingNs = frameIntervalNs - (System.nanoTime() - lastFrameNs)
        if (remainingNs > 0L) {
            runCatching { Thread.sleep(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt()) }
        }
        val nowNs = System.nanoTime()
        val delta = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNs = nowNs
        val elapsed = ((nowNs - startTimeNs) / 1_000_000_000.0).toFloat()

        val sceneObjects = objects
        val liveAssets = assets
        val liveSettings = renderSettings
        val liveSelected = selectedId

        handlePlayModeTransition(sceneObjects)
        val liveObjects = if (playing) {
            physicsWorld?.step(sceneObjects, delta)?.objects ?: sceneObjects
        } else {
            sceneObjects
        }
        computeWorldMatrices(liveObjects)
        if (!updateCameraMatrices(liveObjects)) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewportW, viewportH)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            hasValidCloudHistory = false
            return
        }
        syncDynamicTerrains(liveObjects)
        updateLiveListenerPose(liveObjects)

        val envParams = computeAtmosphereParams(liveSettings, liveObjects)
        val (effWindX, effWindZ) = computeEffectiveWind(liveSettings, liveObjects)
        val lightning = nubisSystem.computeStormLightning(liveSettings, elapsed)
        nubisSystem.syncTexturesIfNeeded(liveSettings, envParams.cloudType)

        // 1. Shadow depth pass
        val shadowSize = when (liveSettings.quality) {
            RenderQuality.PERFORMANCE, RenderQuality.BALANCED -> 1024
            RenderQuality.HIGH, RenderQuality.ULTRA, RenderQuality.EXTREME -> 2048
        }
        val fbo = shadowFbo
        if (fbo != null && liveSettings.shadows) {
            fbo.ensureSize(shadowSize)
            renderShadowPass(fbo, liveObjects, envParams.sunPos, liveAssets)
        } else {
            Matrix.setIdentityM(lightSpaceMatrix, 0)
        }

        // 2. Low-res Nubis Volumetric Clouds + God Rays pass & Temporal Reprojection TAA
        val cloudScaleBase = when (liveSettings.quality) {
            RenderQuality.PERFORMANCE -> 0.35f
            RenderQuality.BALANCED -> 0.50f
            RenderQuality.HIGH -> 0.60f
            RenderQuality.ULTRA -> 0.75f
            RenderQuality.EXTREME -> 1.0f
        }
        val cloudScale = cloudScaleBase * if (liveSettings.optimizeClouds) 0.82f else 1f
        val cloudW = (viewportW * cloudScale).toInt().coerceAtLeast(64)
        val cloudH = (viewportH * cloudScale).toInt().coerceAtLeast(64)
        val cloudTexId = renderNubisAndTemporalClouds(
            liveSettings, envParams, effWindX, effWindZ, elapsed, lightning, cloudW, cloudH
        )

        // 3. Main render pass (Hillaire Sky + Upscaled Nubis Clouds -> PBR Geometry -> Helpers)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        GLES30.glDepthMask(true)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glClearColor(0.082f, 0.114f, 0.137f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        renderSkyAndCloudsComposite(liveSettings, envParams, lightning, cloudTexId)
        renderPbrObjects(
            liveObjects, liveAssets, liveSettings, liveSelected, envParams,
            effWindX, effWindZ, elapsed, lightning
        )

        if (!playing && showGrid) {
            renderGridAndAxes()
        }
        if (!playing && liveSelected != null && tool != TransformTool.SELECT) {
            renderTransformGizmo(liveSelected)
        }

        System.arraycopy(viewProjMatrix, 0, prevViewProjMatrix, 0, 16)
        hasValidCloudHistory = true
        historyIndex = 1 - historyIndex
        frameCounter = (frameCounter + 1) and 0xFFFF
    }

    private fun updateLiveListenerPose(liveObjects: List<SceneObject>) {
        val listenerObj = liveObjects.firstOrNull { it.visible && it.type == ObjectKind.AUDIO_LISTENER }
        if (listenerObj != null) {
            val world = worldMatrixCache[listenerObj.id]
            if (world != null) {
                val fwd4 = FloatArray(4)
                Matrix.multiplyMV(fwd4, 0, world, 0, floatArrayOf(0f, 0f, 1f, 0f), 0)
                val f3 = floatArrayOf(fwd4[0], fwd4[1], fwd4[2]).also { Math3D.normalize3(it) }
                liveListenerPos = Vec3(world[12], world[13], world[14])
                liveListenerForward = Vec3(f3[0], f3[1], f3[2])
                return
            }
        }
        val dir = floatArrayOf(camTarget[0] - camPos[0], camTarget[1] - camPos[1], camTarget[2] - camPos[2])
            .also { Math3D.normalize3(it) }
        liveListenerPos = Vec3(camPos[0], camPos[1], camPos[2])
        liveListenerForward = Vec3(dir[0], dir[1], dir[2])
    }

    private fun handlePlayModeTransition(sceneObjects: List<SceneObject>) {
        if (!playTransitionPending) return
        playTransitionPending = false
        if (playing) {
            savedCamSnapshot = camPos.copyOf() to camTarget.copyOf()
            physicsWorld = RagePhysicsWorld().also { it.initialize(sceneObjects) }
        } else {
            // Runtime body poses are transient; the authored editor scene was never mutated.
            physicsWorld = null
            savedCamSnapshot?.let { (savedPos, savedTarget) ->
                camTarget = savedTarget.copyOf()
                val dx = savedPos[0] - savedTarget[0]
                val dy = savedPos[1] - savedTarget[1]
                val dz = savedPos[2] - savedTarget[2]
                camDistance = sqrt(dx * dx + dy * dy + dz * dz).coerceIn(2f, 80f)
                camPitch = asin((dy / camDistance).coerceIn(-0.98f, 0.98f))
                camYaw = atan2(dx, dz)
                savedCamSnapshot = null
            }
        }
    }

    private fun updateCameraMatrices(liveObjects: List<SceneObject>): Boolean {
        if (!playing) {
            val cosPitch = cos(camPitch)
            camPos[0] = camTarget[0] + camDistance * cosPitch * sin(camYaw)
            camPos[1] = camTarget[1] + camDistance * sin(camPitch)
            camPos[2] = camTarget[2] + camDistance * cosPitch * cos(camYaw)
            cameraFov = 55f
            cameraNear = 0.1f
            cameraFar = 220f
        } else {
            val sceneCamera = liveObjects.firstOrNull {
                it.visible && it.type == ObjectKind.CAMERA && it.camera?.primary == true
            } ?: return false
            val world = worldMatrixCache[sceneCamera.id] ?: return false
            camPos[0] = world[12]
            camPos[1] = world[13]
            camPos[2] = world[14]
            val forward4 = FloatArray(4)
            Matrix.multiplyMV(forward4, 0, world, 0, floatArrayOf(0f, 0f, -1f, 0f), 0)
            val forward = floatArrayOf(forward4[0], forward4[1], forward4[2])
            Math3D.normalize3(forward)
            camTarget = floatArrayOf(
                camPos[0] + forward[0] * 10f,
                camPos[1] + forward[1] * 10f,
                camPos[2] + forward[2] * 10f
            )
            val settings = sceneCamera.camera ?: CameraSettings()
            cameraFov = settings.fieldOfView.coerceIn(20f, 120f)
            cameraNear = settings.nearClip.coerceIn(0.01f, 2f)
            cameraFar = settings.farClip.coerceAtLeast(cameraNear + 0.1f)
        }

        Matrix.setLookAtM(
            viewMatrix, 0,
            camPos[0], camPos[1], camPos[2],
            camTarget[0], camTarget[1], camTarget[2],
            0f, 1f, 0f
        )
        val aspect = viewportW.toFloat() / viewportH.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, cameraFov, aspect, cameraNear, cameraFar)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.invertM(invViewProjMatrix, 0, viewProjMatrix, 0)
        if (!hasValidCloudHistory) {
            System.arraycopy(viewProjMatrix, 0, prevViewProjMatrix, 0, 16)
        }
        return true
    }

    private fun computeEffectiveWind(settings: RenderSettings, liveObjects: List<SceneObject>): Pair<Float, Float> {
        var wx = settings.windX
        var wz = settings.windZ
        for (obj in liveObjects) {
            if (obj.visible && obj.type == ObjectKind.EFFECT && obj.effectKind == EffectKind.WIND_EFFECT) {
                val world = worldMatrixCache[obj.id] ?: continue
                val dir = FloatArray(4)
                Matrix.multiplyMV(dir, 0, world, 0, floatArrayOf(0f, 0f, 1f, 0f), 0)
                val len = sqrt(dir[0] * dir[0] + dir[2] * dir[2]).coerceAtLeast(0.001f)
                val str = (obj.effectStrength ?: 1.5f).coerceIn(0.1f, 5f) * 0.4f
                wx += (dir[0] / len) * str
                wz += (dir[2] / len) * str
            }
        }
        return wx to wz
    }

    private fun computeWorldMatrices(liveObjects: List<SceneObject>) {
        worldMatrixCache.clear()
        val byId = liveObjects.associateBy { it.id }
        val localCache = HashMap<String, FloatArray>(liveObjects.size)
        for (obj in liveObjects) {
            localCache[obj.id] = Math3D.composeMatrix(obj.position, obj.rotation, obj.scale)
        }

        fun resolveWorld(id: String, visited: MutableSet<String>): FloatArray {
            worldMatrixCache[id]?.let { return it }
            val obj = byId[id] ?: return FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            val local = localCache[id] ?: return FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            val parentId = obj.parentId
            val world = if (parentId != null && parentId in byId && visited.add(id)) {
                val pWorld = resolveWorld(parentId, visited)
                FloatArray(16).also { Matrix.multiplyMM(it, 0, pWorld, 0, local, 0) }
            } else {
                local.copyOf()
            }
            worldMatrixCache[id] = world
            return world
        }

        for (obj in liveObjects) {
            resolveWorld(obj.id, HashSet())
        }
    }

    private fun syncDynamicTerrains(liveObjects: List<SceneObject>) {
        val activeIds = HashSet<String>()
        for (obj in liveObjects) {
            if (obj.type != ObjectKind.TERRAIN) continue
            activeIds.add(obj.id)
            val amp = obj.terrainAmplitude ?: 1.35f
            val freq = obj.terrainFrequency ?: 0.28f
            val seed = obj.terrainSeed ?: 7
            val sig = "$amp|$freq|$seed"
            val existing = terrainCache[obj.id]
            if (existing == null || existing.first != sig) {
                existing?.second?.dispose()
                terrainCache[obj.id] = sig to GpuMesh(MeshBuilders.buildTerrain(amp, freq, seed))
            }
        }
        val toRemove = terrainCache.keys.filter { it !in activeIds }
        for (id in toRemove) {
            terrainCache.remove(id)?.second?.dispose()
        }
    }

    private data class AtmosphereParams(
        val sunPos: FloatArray,
        val sunDir: FloatArray,
        val sunColor: FloatArray,
        val sunIntensity: Float,
        val skyTop: FloatArray,
        val skyHorizon: FloatArray,
        val cloudTint: FloatArray,
        val hemiSky: FloatArray,
        val hemiGround: FloatArray,
        val hemiIntensity: Float,
        val ambientIntensity: Float,
        val fogColor: FloatArray,
        val fogNear: Float,
        val fogFar: Float,
        val storm: Float,
        val coverage: Float,
        val density: Float,
        val cloudType: Int,
        val cloudBase: Float,
        val cloudTop: Float
    )

    private fun computeAtmosphereParams(settings: RenderSettings, liveObjects: List<SceneObject>): AtmosphereParams {
        val hour = settings.timeOfDay
        val daylight = max(0f, sin(((hour - 6f) / 12f) * PI.toFloat()))
        val dawn = max(0f, 1f - abs(hour - 6f) / 3f)
        val dusk = max(0f, 1f - abs(hour - 18f) / 3f)
        val dawnDusk = max(0f, 1f - min(abs(hour - 6f), abs(hour - 18f)) / 3f)

        val sunElevation = sin(((hour - 6f) / 12f) * PI.toFloat())
        val sunAzimuth = ((hour - 12f) / 12f) * PI.toFloat() * 0.78f
        val sunHeight = if (settings.environment == EnvironmentPreset.NIGHT) -5f else sunElevation * 24f + 1.5f
        val sunObj = liveObjects.firstOrNull { it.visible && it.type == ObjectKind.LIGHT && it.lightType == LightType.SUN }
        val sunPos = if (sunObj != null) {
            val lw = worldMatrixCache[sunObj.id]
            if (lw != null) {
                val p = floatArrayOf(lw[12], lw[13], lw[14])
                val len = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
                if (len > 0.1f) floatArrayOf(p[0] / len * 28f, p[1] / len * 28f, p[2] / len * 28f)
                else floatArrayOf(cos(sunAzimuth) * 28f, sunHeight, sin(sunAzimuth) * 28f)
            } else {
                floatArrayOf(cos(sunAzimuth) * 28f, sunHeight, sin(sunAzimuth) * 28f)
            }
        } else {
            floatArrayOf(cos(sunAzimuth) * 28f, sunHeight, sin(sunAzimuth) * 28f)
        }
        val sunDir = sunPos.copyOf().also { Math3D.normalize3(it) }

        val weather = settings.weather
        val storm = when (weather) {
            WeatherPreset.STORM -> 1f
            WeatherPreset.OVERCAST -> 0.58f
            WeatherPreset.FOG -> 0.28f
            else -> 0f
        }
        val weatherLighting = when (weather) {
            WeatherPreset.STORM -> 0.44f
            WeatherPreset.OVERCAST -> 0.68f
            WeatherPreset.FOG -> 0.58f
            else -> 1f
        }

        val (baseSkyTop, baseSkyHor) = when (settings.environment) {
            EnvironmentPreset.STUDIO -> Math3D.parseHexColor("#536474") to Math3D.parseHexColor("#aab3b9")
            EnvironmentPreset.DAYLIGHT -> Math3D.parseHexColor(if (daylight > 0.05f) "#347ab9" else "#172a46") to
                Math3D.parseHexColor(if (daylight > 0.05f) "#b4d4e4" else "#56647c")
            EnvironmentPreset.SUNSET -> Math3D.parseHexColor("#543e58") to Math3D.parseHexColor("#efa16f")
            EnvironmentPreset.NIGHT -> Math3D.parseHexColor("#091329") to Math3D.parseHexColor("#263b5c")
        }

        val sunsetTint = Math3D.parseHexColor("#ffad7a")
        var skyTop = Math3D.lerpColor(baseSkyTop, Math3D.parseHexColor("#16253e"), storm * 0.58f)
        var skyHor = Math3D.lerpColor(baseSkyHor, Math3D.parseHexColor("#68717d"), storm * 0.55f)
        if (settings.environment == EnvironmentPreset.DAYLIGHT) {
            skyTop = Math3D.lerpColor(skyTop, sunsetTint, dawnDusk * 0.48f)
            skyHor = Math3D.lerpColor(skyHor, sunsetTint, dawnDusk * 0.48f)
        }

        val baseSunHex = if (settings.environment == EnvironmentPreset.NIGHT) "#91aee8" else "#fff0d6"
        val sunColor = if (sunObj != null) {
            Math3D.parseHexColor(sunObj.color)
        } else {
            Math3D.lerpColor(Math3D.parseHexColor(baseSunHex), sunsetTint, dawnDusk * 0.82f)
        }
        val cloudTint = Math3D.lerpColor(Math3D.parseHexColor("#f5f6f4"), Math3D.parseHexColor("#858d9a"), storm * 0.62f)

        data class EnvPalette(
            val hemiSky: String,
            val hemiGround: String,
            val sunInt: Float,
            val hemiInt: Float,
            val fill: Float,
            val fogNear: Float,
            val fogFar: Float,
            val fogHex: String
        )
        val ep = when (settings.environment) {
            EnvironmentPreset.STUDIO -> EnvPalette("#cbd5df", "#343a40", 2.2f, 1.25f, 0.35f, 30f, 90f, "#20272d")
            EnvironmentPreset.DAYLIGHT -> EnvPalette("#d7eaff", "#465344", 3.1f, 1.65f, 0.18f, 45f, 140f, "#8ba7b8")
            EnvironmentPreset.SUNSET -> EnvPalette("#ffb47c", "#40312f", 2.6f, 0.9f, 0.12f, 35f, 110f, "#75564e")
            EnvironmentPreset.NIGHT -> EnvPalette("#344e82", "#101827", 0.65f, 0.42f, 0.08f, 25f, 85f, "#101a2b")
        }

        val sunIntensity = (if (sunObj != null) {
            (sunObj.lightIntensity ?: 3.1f).coerceIn(0f, 10f)
        } else if (settings.environment == EnvironmentPreset.DAYLIGHT) {
            ep.sunInt * (0.06f + daylight * 0.94f)
        } else {
            ep.sunInt
        }) * weatherLighting

        val hemiIntensity = (if (settings.environment == EnvironmentPreset.DAYLIGHT) {
            0.25f + daylight * 1.45f
        } else {
            ep.hemiInt
        }) * weatherLighting

        val fogNear = when (weather) {
            WeatherPreset.FOG -> 8f
            WeatherPreset.STORM -> 16f
            WeatherPreset.OVERCAST -> ep.fogNear * 0.82f
            else -> ep.fogNear
        }
        val fogFar = when (weather) {
            WeatherPreset.FOG -> 48f
            WeatherPreset.STORM -> 72f
            WeatherPreset.OVERCAST -> ep.fogFar * 0.78f
            else -> ep.fogFar
        }

        val cloudType = when (settings.cloudFormation) {
            CloudFormation.CUMULUS -> 0
            CloudFormation.STRATUS -> 1
            CloudFormation.CIRRUS -> 2
            CloudFormation.CUMULONIMBUS -> 3
            CloudFormation.AUTO -> when (weather) {
                WeatherPreset.STORM -> 3
                WeatherPreset.OVERCAST, WeatherPreset.FOG -> 1
                WeatherPreset.CLEAR -> 2
                WeatherPreset.PARTLY_CLOUDY -> 0
            }
        }
        val (cloudBase, cloudTop) = when {
            weather == WeatherPreset.FOG && settings.cloudFormation == CloudFormation.AUTO -> 5f to 16f
            cloudType == 1 -> 10f to 24f
            cloudType == 2 -> 38f to 60f
            cloudType == 3 -> 9f to 68f
            else -> 12f to 36f
        }

        val fogRgb = if (settings.environment == EnvironmentPreset.DAYLIGHT) {
            Math3D.hslToRgb(0.58f - 0.12f * (dusk + dawn), 0.24f + 0.25f * daylight, 0.18f + 0.36f * daylight)
        } else {
            Math3D.parseHexColor(ep.fogHex)
        }

        return AtmosphereParams(
            sunPos = sunPos,
            sunDir = sunDir,
            sunColor = sunColor,
            sunIntensity = sunIntensity,
            skyTop = skyTop,
            skyHorizon = skyHor,
            cloudTint = cloudTint,
            hemiSky = Math3D.parseHexColor(ep.hemiSky),
            hemiGround = Math3D.parseHexColor(ep.hemiGround),
            hemiIntensity = hemiIntensity,
            ambientIntensity = ep.fill * weatherLighting * 0.35f,
            fogColor = fogRgb,
            fogNear = fogNear,
            fogFar = fogFar,
            storm = storm,
            coverage = if (!settings.clouds) 0f else settings.cloudCoverage,
            density = settings.cloudDensity * if (weather == WeatherPreset.STORM) 1.22f else 1f,
            cloudType = cloudType,
            cloudBase = cloudBase,
            cloudTop = cloudTop
        )
    }

    private fun renderShadowPass(
        fbo: ShadowFbo,
        liveObjects: List<SceneObject>,
        sunPos: FloatArray,
        liveAssets: List<ProjectAsset>
    ) {
        val prog = shadowProgram ?: return
        val sunDir = sunPos.copyOf().also { Math3D.normalize3(it) }
        val lightView = FloatArray(16)
        val lightProj = FloatArray(16)
        val focus = camTarget
        val eye = floatArrayOf(
            focus[0] + sunDir[0] * 45f,
            focus[1] + max(sunDir[1], 0.18f) * 45f,
            focus[2] + sunDir[2] * 45f
        )
        Matrix.setLookAtM(lightView, 0, eye[0], eye[1], eye[2], focus[0], focus[1], focus[2], 0f, 1f, 0f)
        val orthoExtent = 32f
        Matrix.orthoM(lightProj, 0, -orthoExtent, orthoExtent, -orthoExtent, orthoExtent, 1f, 120f)
        Matrix.multiplyMM(lightSpaceMatrix, 0, lightProj, 0, lightView, 0)

        fbo.bind()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_FRONT)
        prog.use()
        val mvpLoc = prog.loc("uLightMVP")
        val lightMvp = FloatArray(16)

        for (obj in liveObjects) {
            if (!obj.visible || obj.type in setOf(
                    ObjectKind.GROUP, ObjectKind.LIGHT, ObjectKind.UI_ELEMENT,
                    ObjectKind.EFFECT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER, ObjectKind.CAMERA
                )
            ) continue
            val world = worldMatrixCache[obj.id] ?: continue
            Matrix.multiplyMM(lightMvp, 0, lightSpaceMatrix, 0, world, 0)
            GLES30.glUniformMatrix4fv(mvpLoc, 1, false, lightMvp, 0)
            drawObjectGeometry(obj, liveAssets)
        }
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        fbo.unbind(viewportW, viewportH)
    }

    private fun renderNubisAndTemporalClouds(
        settings: RenderSettings,
        env: AtmosphereParams,
        windX: Float,
        windZ: Float,
        elapsed: Float,
        lightning: Float,
        cloudW: Int,
        cloudH: Int
    ): Int {
        val rayProg = cloudRayProgram ?: return 0
        val tempProg = cloudTemporalProgram ?: return 0
        val quad = fullscreenQuad ?: return 0
        val lowFbo = cloudLowResFbo ?: return 0
        val histA = cloudHistoryFboA ?: return 0
        val histB = cloudHistoryFboB ?: return 0

        lowFbo.ensureSize(cloudW, cloudH)
        histA.ensureSize(cloudW, cloudH)
        histB.ensureSize(cloudW, cloudH)
        if (!lowFbo.isComplete || !histA.isComplete || !histB.isComplete) {
            return 0
        }

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)

        // Pass 1: Low-res Nubis Raymarch + Voxel SDF + God Rays
        lowFbo.bind()
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        rayProg.use()

        GLES30.glUniformMatrix4fv(rayProg.loc("uInvViewProj"), 1, false, invViewProjMatrix, 0)
        GLES30.glUniform3fv(rayProg.loc("uCameraPosition"), 1, camPos, 0)
        GLES30.glUniform3fv(rayProg.loc("uSunDirection"), 1, env.sunDir, 0)
        GLES30.glUniform3fv(rayProg.loc("uSunColor"), 1, env.sunColor, 0)
        GLES30.glUniform3fv(rayProg.loc("uSkyTop"), 1, env.skyTop, 0)
        GLES30.glUniform3fv(rayProg.loc("uSkyHorizon"), 1, env.skyHorizon, 0)
        GLES30.glUniform3fv(rayProg.loc("uCloudTint"), 1, env.cloudTint, 0)
        GLES30.glUniform1f(rayProg.loc("uTime"), elapsed)
        GLES30.glUniform1f(rayProg.loc("uCloudSeed"), cloudSeed)
        GLES30.glUniform1f(rayProg.loc("uCoverage"), env.coverage)
        GLES30.glUniform1f(rayProg.loc("uDensity"), env.density)
        GLES30.glUniform1f(rayProg.loc("uPrecipitation"), settings.precipitation)
        GLES30.glUniform1f(rayProg.loc("uWindX"), windX)
        GLES30.glUniform1f(rayProg.loc("uWindZ"), windZ)
        GLES30.glUniform1f(rayProg.loc("uCloudBase"), env.cloudBase)
        GLES30.glUniform1f(rayProg.loc("uCloudTop"), env.cloudTop)
        GLES30.glUniform1f(rayProg.loc("uStorm"), env.storm)
        GLES30.glUniform1f(rayProg.loc("uStormLightning"), lightning)
        GLES30.glUniform1f(rayProg.loc("uRayleighScale"), settings.atmosphereRayleigh)
        GLES30.glUniform1f(rayProg.loc("uMieScale"), settings.atmosphereMie)
        GLES30.glUniform1i(rayProg.loc("uCloudType"), env.cloudType)

        val baseSteps = when (settings.quality) {
            RenderQuality.PERFORMANCE -> 24
            RenderQuality.BALANCED -> 32
            RenderQuality.HIGH -> 40
            RenderQuality.ULTRA -> 48
            RenderQuality.EXTREME -> 56
        }
        val baseLightSteps = when (settings.quality) {
            RenderQuality.PERFORMANCE -> 1
            RenderQuality.BALANCED -> 2
            RenderQuality.HIGH -> 2
            RenderQuality.ULTRA -> 3
            RenderQuality.EXTREME -> 4
        }
        val steps = if (settings.optimizeClouds) (baseSteps * 0.82f).toInt().coerceAtLeast(16) else baseSteps
        val lightSteps = if (settings.optimizeClouds) (baseLightSteps - 1).coerceAtLeast(1) else baseLightSteps
        GLES30.glUniform1i(rayProg.loc("uSteps"), steps)
        GLES30.glUniform1i(rayProg.loc("uLightSteps"), lightSteps)
        GLES30.glUniform1i(rayProg.loc("uGodRaysEnabled"), if (settings.godRays) 1 else 0)
        GLES30.glUniform1i(rayProg.loc("uFrameMod"), frameCounter % 64)
        GLES30.glUniform1f(rayProg.loc("uNoiseReady"), if (cloudTexturesReady) 1f else 0f)
        GLES30.glUniform1f(rayProg.loc("uVoxelReady"), if (nubisSystem.voxelGridTexId != 0) 1f else 0f)

        if (cloudTexturesReady) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, cloudBaseTexId)
            GLES30.glUniform1i(rayProg.loc("uShapeTexture"), 0)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, cloudDetailTexId)
            GLES30.glUniform1i(rayProg.loc("uDetailTexture"), 1)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, cloudBlueNoiseTexId)
            GLES30.glUniform1i(rayProg.loc("uBlueNoise"), 2)
        }

        if (nubisSystem.weatherMapTexId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, nubisSystem.weatherMapTexId)
            GLES30.glUniform1i(rayProg.loc("uWeatherMap"), 3)
        }
        if (nubisSystem.voxelGridTexId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, nubisSystem.voxelGridTexId)
            GLES30.glUniform1i(rayProg.loc("uVoxelGrid"), 4)
        }

        quad.draw()

        // Pass 2: Temporal Reprojection TAA ping-pong
        val writeHist = if (historyIndex == 0) histA else histB
        val readHist = if (historyIndex == 0) histB else histA

        writeHist.bind()
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        tempProg.use()

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, lowFbo.colorTexId)
        GLES30.glUniform1i(tempProg.loc("uCurrCloudTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, readHist.colorTexId)
        GLES30.glUniform1i(tempProg.loc("uPrevCloudTex"), 1)

        GLES30.glUniformMatrix4fv(tempProg.loc("uInvViewProj"), 1, false, invViewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(tempProg.loc("uPrevViewProj"), 1, false, prevViewProjMatrix, 0)
        GLES30.glUniform3fv(tempProg.loc("uCameraPosition"), 1, camPos, 0)
        GLES30.glUniform2f(tempProg.loc("uTexelSize"), 1f / cloudW.toFloat(), 1f / cloudH.toFloat())
        GLES30.glUniform1f(tempProg.loc("uCloudBase"), env.cloudBase)
        GLES30.glUniform1f(tempProg.loc("uCloudTop"), env.cloudTop)
        GLES30.glUniform1f(tempProg.loc("uHistoryValid"), if (hasValidCloudHistory) 1f else 0f)
        GLES30.glUniform1i(tempProg.loc("uTemporalEnabled"), if (settings.temporalClouds) 1 else 0)

        quad.draw()
        writeHist.unbind(viewportW, viewportH)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        return writeHist.colorTexId
    }

    private fun renderSkyAndCloudsComposite(
        settings: RenderSettings,
        env: AtmosphereParams,
        lightning: Float,
        cloudTexId: Int
    ) {
        val compProg = cloudCompositeProgram ?: return
        val quad = fullscreenQuad ?: return

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)

        compProg.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, cloudTexId)
        GLES30.glUniform1i(compProg.loc("uCloudHistoryTex"), 0)
        GLES30.glUniform1i(compProg.loc("uHasCloudTex"), if (cloudTexId != 0) 1 else 0)

        GLES30.glUniformMatrix4fv(compProg.loc("uInvViewProj"), 1, false, invViewProjMatrix, 0)
        GLES30.glUniform3fv(compProg.loc("uCameraPosition"), 1, camPos, 0)
        GLES30.glUniform3fv(compProg.loc("uSunDirection"), 1, env.sunDir, 0)
        GLES30.glUniform3fv(compProg.loc("uSunColor"), 1, env.sunColor, 0)
        GLES30.glUniform3fv(compProg.loc("uSkyTop"), 1, env.skyTop, 0)
        GLES30.glUniform3fv(compProg.loc("uSkyHorizon"), 1, env.skyHorizon, 0)
        GLES30.glUniform1f(compProg.loc("uRayleighScale"), settings.atmosphereRayleigh)
        GLES30.glUniform1f(compProg.loc("uMieScale"), settings.atmosphereMie)
        GLES30.glUniform1f(compProg.loc("uStorm"), env.storm)
        GLES30.glUniform1f(compProg.loc("uStormLightning"), lightning)
        GLES30.glUniform1f(compProg.loc("uExposure"), settings.exposure)

        quad.draw()

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
    }

    private fun renderPbrObjects(
        liveObjects: List<SceneObject>,
        liveAssets: List<ProjectAsset>,
        settings: RenderSettings,
        liveSelected: String?,
        env: AtmosphereParams,
        windX: Float,
        windZ: Float,
        elapsed: Float,
        lightning: Float
    ) {
        val prog = pbrProgram ?: return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        prog.use()

        GLES30.glUniformMatrix4fv(prog.loc("uViewProj"), 1, false, viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(prog.loc("uLightSpaceMatrix"), 1, false, lightSpaceMatrix, 0)
        GLES30.glUniform3fv(prog.loc("uCameraPos"), 1, camPos, 0)
        GLES30.glUniform3fv(prog.loc("uSunDir"), 1, env.sunDir, 0)
        GLES30.glUniform3fv(prog.loc("uSunColor"), 1, env.sunColor, 0)
        GLES30.glUniform1f(prog.loc("uSunIntensity"), env.sunIntensity)
        GLES30.glUniform3fv(prog.loc("uHemiSky"), 1, env.hemiSky, 0)
        GLES30.glUniform3fv(prog.loc("uHemiGround"), 1, env.hemiGround, 0)
        GLES30.glUniform1f(prog.loc("uHemiIntensity"), env.hemiIntensity)
        GLES30.glUniform1f(prog.loc("uAmbientIntensity"), env.ambientIntensity)
        val envInt = when (settings.quality) {
            RenderQuality.HIGH, RenderQuality.ULTRA, RenderQuality.EXTREME -> 1.0f
            RenderQuality.PERFORMANCE -> 0.48f
            RenderQuality.BALANCED -> 0.72f
        }
        GLES30.glUniform1f(prog.loc("uEnvIntensity"), envInt)
        GLES30.glUniform1f(prog.loc("uExposure"), settings.exposure)

        GLES30.glUniform1i(prog.loc("uShadowsEnabled"), if (settings.shadows && shadowFbo != null) 1 else 0)
        val shadowTex = shadowFbo?.depthTexId ?: 0
        GLES30.glActiveTexture(GLES30.GL_TEXTURE5)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glUniform1i(prog.loc("uShadowMap"), 5)
        GLES30.glUniform1f(prog.loc("uShadowMapSize"), (shadowFbo?.size ?: 1024).toFloat())

        GLES30.glUniform1f(prog.loc("uCloudTime"), elapsed)
        GLES30.glUniform1f(prog.loc("uCloudCoverage"), env.coverage)
        GLES30.glUniform1f(prog.loc("uCloudDensity"), env.density)
        GLES30.glUniform1f(prog.loc("uCloudBase"), env.cloudBase)
        GLES30.glUniform2f(prog.loc("uCloudWind"), windX, windZ)
        GLES30.glUniform1i(
            prog.loc("uCloudShadowsEnabled"),
            if (settings.cloudShadows && nubisSystem.weatherMapTexId != 0) 1 else 0
        )
        GLES30.glActiveTexture(GLES30.GL_TEXTURE6)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, nubisSystem.weatherMapTexId)
        GLES30.glUniform1i(prog.loc("uWeatherMap"), 6)

        GLES30.glUniform3fv(prog.loc("uSkyTop"), 1, env.skyTop, 0)
        GLES30.glUniform3fv(prog.loc("uSkyHorizon"), 1, env.skyHorizon, 0)
        GLES30.glUniform1f(prog.loc("uRayleighScale"), settings.atmosphereRayleigh)
        GLES30.glUniform1f(prog.loc("uMieScale"), settings.atmosphereMie)
        GLES30.glUniform1f(prog.loc("uStormLightning"), lightning)

        GLES30.glUniform3fv(prog.loc("uFogColor"), 1, env.fogColor, 0)
        GLES30.glUniform1f(prog.loc("uFogNear"), env.fogNear)
        GLES30.glUniform1f(prog.loc("uFogFar"), env.fogFar)

        // Upload up to 4 visible local lights (POINT / SPOT — SUN drives main directional sun)
        val localLights = liveObjects.filter {
            it.visible && it.type == ObjectKind.LIGHT && it.lightType != LightType.SUN
        }.take(4)
        GLES30.glUniform1i(prog.loc("uLocalLightCount"), localLights.size)
        for ((idx, light) in localLights.withIndex()) {
            val lw = worldMatrixCache[light.id] ?: continue
            val lPos = floatArrayOf(lw[12], lw[13], lw[14])
            val lCol = Math3D.parseHexColor(light.color)
            GLES30.glUniform3fv(prog.loc("uLocalLightPos[$idx]"), 1, lPos, 0)
            GLES30.glUniform3fv(prog.loc("uLocalLightColor[$idx]"), 1, lCol, 0)
            GLES30.glUniform1f(prog.loc("uLocalLightIntensity[$idx]"), light.lightIntensity ?: 45f)
            GLES30.glUniform1f(prog.loc("uLocalLightDistance[$idx]"), light.lightDistance ?: 18f)
            GLES30.glUniform1i(prog.loc("uLocalLightType[$idx]"), if (light.lightType == LightType.SPOT) 1 else 0)
            val downDir = FloatArray(4)
            Matrix.multiplyMV(downDir, 0, lw, 0, floatArrayOf(0f, -1f, 0f, 0f), 0)
            val d3 = floatArrayOf(downDir[0], downDir[1], downDir[2]).also { Math3D.normalize3(it) }
            GLES30.glUniform3fv(prog.loc("uLocalLightDir[$idx]"), 1, d3, 0)
            val angleRad = Math.toRadians((light.lightAngle ?: 38f).toDouble()).toFloat()
            GLES30.glUniform1f(prog.loc("uLocalLightCosAngle[$idx]"), cos(angleRad))
        }

        val modelLoc = prog.loc("uModel")
        val baseColorLoc = prog.loc("uBaseColor")
        val roughLoc = prog.loc("uRoughness")
        val metalLoc = prog.loc("uMetalness")
        val emissiveLoc = prog.loc("uEmissive")
        val emissiveIntLoc = prog.loc("uEmissiveIntensity")

        for (obj in liveObjects) {
            if (!obj.visible || obj.type == ObjectKind.GROUP) continue
            val world = worldMatrixCache[obj.id] ?: continue

            if (obj.type == ObjectKind.CAMERA) {
                if (!playing) renderHelperNode(obj, world, elapsed)
                prog.use()
                continue
            }
            if (obj.type in setOf(ObjectKind.LIGHT, ObjectKind.EFFECT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER, ObjectKind.UI_ELEMENT)) {
                renderHelperNode(obj, world, elapsed)
                prog.use()
                continue
            }

            GLES30.glUniformMatrix4fv(modelLoc, 1, false, world, 0)

            val selected = obj.id == liveSelected && !playing
            if (selected) {
                val sel = Math3D.parseHexColor("#263b20")
                GLES30.glUniform3fv(emissiveLoc, 1, sel, 0)
                GLES30.glUniform1f(emissiveIntLoc, 0.75f)
            } else {
                GLES30.glUniform3f(emissiveLoc, 0f, 0f, 0f)
                GLES30.glUniform1f(emissiveIntLoc, 0f)
            }

            bindTextureSlot(prog, "uHasNormalMap", "uNormalMap", 1, obj.normalMapAssetId, liveAssets)
            bindTextureSlot(prog, "uHasRoughnessMap", "uRoughnessMap", 2, obj.roughnessMapAssetId, liveAssets)
            bindTextureSlot(prog, "uHasMetalnessMap", "uMetalnessMap", 3, obj.metalnessMapAssetId, liveAssets)
            bindTextureSlot(prog, "uHasAoMap", "uAoMap", 4, obj.aoMapAssetId, liveAssets)

            if (obj.type == ObjectKind.MODEL) {
                val parts = getOrLoadModelParts(obj.assetId, liveAssets)
                for (part in parts) {
                    val col = if (obj.materialColor != null) {
                        Math3D.parseHexColor(obj.materialColor)
                    } else {
                        floatArrayOf(part.baseColorFactor[0], part.baseColorFactor[1], part.baseColorFactor[2])
                    }
                    GLES30.glUniform3fv(baseColorLoc, 1, col, 0)
                    GLES30.glUniform1f(roughLoc, obj.roughness ?: part.roughnessFactor)
                    GLES30.glUniform1f(metalLoc, obj.metalness ?: part.metallicFactor)

                    val overrideTex = resolveTextureId(obj.textureAssetId, liveAssets)
                    val activeBaseTex = overrideTex ?: part.embeddedTexId
                    if (activeBaseTex != null) {
                        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, activeBaseTex)
                        GLES30.glUniform1i(prog.loc("uBaseMap"), 0)
                        GLES30.glUniform1i(prog.loc("uHasBaseMap"), 1)
                    } else {
                        GLES30.glUniform1i(prog.loc("uHasBaseMap"), 0)
                    }
                    part.mesh.draw()
                }
            } else {
                val col = Math3D.parseHexColor(obj.materialColor ?: obj.color)
                GLES30.glUniform3fv(baseColorLoc, 1, col, 0)
                GLES30.glUniform1f(roughLoc, obj.roughness ?: 0.72f)
                GLES30.glUniform1f(metalLoc, obj.metalness ?: 0.05f)
                bindTextureSlot(prog, "uHasBaseMap", "uBaseMap", 0, obj.textureAssetId, liveAssets)
                drawObjectGeometry(obj, liveAssets)
            }
        }

    }

    private fun renderHelperNode(obj: SceneObject, world: FloatArray, elapsed: Float) {
        val uProg = unlitProgram ?: return
        uProg.use()
        val mvp = FloatArray(16)
        val col = Math3D.parseHexColor(obj.color)

        when (obj.type) {
            ObjectKind.LIGHT -> {
                Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, world, 0)
                GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                if (obj.lightType == LightType.SPOT) {
                    coneMesh?.draw()
                } else {
                    lightMarkerMesh?.draw()
                }
            }
            ObjectKind.UI_ELEMENT -> {
                Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, world, 0)
                GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                GLES30.glUniform4f(uProg.loc("uColor"), col[0] * 0.35f, col[1] * 0.45f, col[2] * 0.55f, 0.85f)
                squareForwardMesh?.draw()
                GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 0f)
                GLES30.glLineWidth(3f)
                uiFrameLines?.draw(GLES30.GL_LINES)
            }
            ObjectKind.EFFECT -> {
                when (obj.effectKind ?: EffectKind.PARTICLE_EMITTER) {
                    EffectKind.PARTICLE_EMITTER -> {
                        val count = ((obj.effectRate ?: 24f) / 3f).toInt().coerceIn(5, 16)
                        val strength = (obj.effectStrength ?: 1.5f).coerceIn(0.2f, 4f)
                        for (i in 0 until count) {
                            val phase = ((elapsed * 0.85f + i.toFloat() / count) % 1f)
                            val angle = i * 2.399f + elapsed * 0.8f
                            val rad = phase * 0.65f * strength
                            val px = cos(angle) * rad
                            val py = phase * 1.4f * strength
                            val pz = sin(angle) * rad
                            val pLocal = FloatArray(16).apply {
                                Matrix.setIdentityM(this, 0)
                                Matrix.translateM(this, 0, px, py, pz)
                                val sc = (1f - phase * 0.7f) * 0.45f
                                Matrix.scaleM(this, 0, sc, sc, sc)
                            }
                            val pWorld = FloatArray(16)
                            Matrix.multiplyMM(pWorld, 0, world, 0, pLocal, 0)
                            Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, pWorld, 0)
                            GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                            GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                            GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                            lightMarkerMesh?.draw()
                        }
                    }
                    EffectKind.TRAIL_RENDERER -> {
                        val strength = (obj.effectStrength ?: 1.5f).coerceIn(0.2f, 4f)
                        for (i in 0 until 8) {
                            val t = elapsed * 2.2f - i * 0.22f
                            val pLocal = FloatArray(16).apply {
                                Matrix.setIdentityM(this, 0)
                                Matrix.translateM(this, 0, sin(t) * 0.6f * strength, cos(t * 0.7f) * 0.2f, -i * 0.24f)
                                val sc = (1f - i / 9f) * 0.7f
                                Matrix.scaleM(this, 0, sc, sc, sc)
                            }
                            val pWorld = FloatArray(16)
                            Matrix.multiplyMM(pWorld, 0, world, 0, pLocal, 0)
                            Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, pWorld, 0)
                            GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                            GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                            GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                            lightMarkerMesh?.draw()
                        }
                    }
                    EffectKind.WIND_EFFECT -> {
                        Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, world, 0)
                        GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                        GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 0f)
                        GLES30.glLineWidth(4f)
                        windEffectLines?.draw(GLES30.GL_LINES)
                    }
                }
            }
            ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER -> {
                Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, world, 0)
                GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                lightMarkerMesh?.draw()
                // Pulsing acoustic wave ring
                val pulse = ((elapsed * 0.9f) % 1f)
                val ringScale = 0.5f + pulse * 1.4f
                val ringLocal = FloatArray(16).apply {
                    Matrix.setIdentityM(this, 0)
                    Matrix.scaleM(this, 0, ringScale, ringScale, ringScale)
                }
                val ringWorld = FloatArray(16)
                Matrix.multiplyMM(ringWorld, 0, world, 0, ringLocal, 0)
                Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, ringWorld, 0)
                GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                torusMesh?.draw()
            }
            ObjectKind.CAMERA -> {
                if (playing) return
                Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, world, 0)
                GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
                GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 1f)
                GLES30.glUniform4f(uProg.loc("uColor"), col[0], col[1], col[2], 1f)
                cubeMesh?.draw()
            }
            else -> Unit
        }
    }

    private fun drawObjectGeometry(obj: SceneObject, liveAssets: List<ProjectAsset>) {
        when (obj.type) {
            ObjectKind.CUBE -> cubeMesh?.draw()
            ObjectKind.SPHERE -> sphereMesh?.draw()
            ObjectKind.CYLINDER -> cylinderMesh?.draw()
            ObjectKind.CONE -> coneMesh?.draw()
            ObjectKind.CIRCLE -> circleMesh?.draw()
            ObjectKind.TORUS -> torusMesh?.draw()
            ObjectKind.CAPSULE -> capsuleMesh?.draw()
            ObjectKind.HALF_CAPSULE -> halfCapsuleMesh?.draw()
            ObjectKind.SQUARE -> squareMesh?.draw()
            ObjectKind.SQUARE_FORWARD -> squareForwardMesh?.draw()
            ObjectKind.PLANE -> planeMesh?.draw()
            ObjectKind.TERRAIN -> terrainCache[obj.id]?.second?.draw()
            ObjectKind.MODEL -> {
                val parts = getOrLoadModelParts(obj.assetId, liveAssets)
                for (p in parts) p.mesh.draw()
            }
            ObjectKind.GROUP, ObjectKind.LIGHT, ObjectKind.UI_ELEMENT,
            ObjectKind.EFFECT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER, ObjectKind.CAMERA -> Unit
        }
    }

    private fun bindTextureSlot(
        prog: GlProgram,
        hasUniform: String,
        samplerUniform: String,
        unit: Int,
        assetId: String?,
        liveAssets: List<ProjectAsset>
    ) {
        val texId = resolveTextureId(assetId, liveAssets)
        if (texId != null) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glUniform1i(prog.loc(samplerUniform), unit)
            GLES30.glUniform1i(prog.loc(hasUniform), 1)
        } else {
            GLES30.glUniform1i(prog.loc(hasUniform), 0)
        }
    }

    private fun resolveTextureId(assetId: String?, liveAssets: List<ProjectAsset>): Int? {
        if (assetId.isNullOrBlank()) return null
        val resolutionLimit = textureResolutionLimit()
        val cacheKey = "$assetId@$resolutionLimit"
        textureCache[cacheKey]?.let { return it }
        val asset = liveAssets.firstOrNull { it.id == assetId && it.kind == AssetKind.TEXTURE } ?: return null
        val bytes = AssetImporter.decodeDataUrl(asset.dataUrl) ?: return null
        val texId = GlTextureUtils.load2DTextureFromBytes(bytes, resolutionLimit) ?: return null
        textureCache[cacheKey] = texId
        return texId
    }

    private fun textureResolutionLimit(): Int {
        val hardwareLimit = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, hardwareLimit, 0)
        val deviceLimit = hardwareLimit[0].takeIf { it > 0 } ?: 4096
        return renderSettings.maxTextureResolution.coerceIn(1024, 4096).coerceAtMost(deviceLimit)
    }

    private fun getOrLoadModelParts(assetId: String?, liveAssets: List<ProjectAsset>): List<CachedModelPart> {
        if (assetId.isNullOrBlank()) return emptyList()
        val resolutionLimit = textureResolutionLimit()
        val cacheKey = "$assetId@$resolutionLimit"
        modelCache[cacheKey]?.let { return it }
        val asset = liveAssets.firstOrNull { it.id == assetId && it.kind == AssetKind.MODEL } ?: return emptyList()
        val parsed = GltfParser.parseModelAsset(asset.mimeType, asset.dataUrl)
        val built = parsed.map { prim ->
            val texId = prim.baseColorImageBytes?.let { GlTextureUtils.load2DTextureFromBytes(it, resolutionLimit) }
            CachedModelPart(
                mesh = GpuMesh(prim.mesh),
                baseColorFactor = prim.baseColorFactor,
                metallicFactor = prim.metallicFactor,
                roughnessFactor = prim.roughnessFactor,
                embeddedTexId = texId
            )
        }
        modelCache[cacheKey] = built
        return built
    }

    private fun findCachedModelParts(assetId: String?): List<CachedModelPart>? {
        if (assetId.isNullOrBlank()) return null
        val prefix = "$assetId@"
        return modelCache.entries.firstOrNull { it.key.startsWith(prefix) }?.value
    }

    private fun renderGridAndAxes() {
        val uProg = unlitProgram ?: return
        uProg.use()
        GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, viewProjMatrix, 0)
        GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 0f)
        GLES30.glLineWidth(1.5f)
        gridLines?.draw(GLES30.GL_LINES)
        GLES30.glLineWidth(3.0f)
        axesLines?.draw(GLES30.GL_LINES)
    }

    private fun renderTransformGizmo(selectedId: String) {
        val uProg = unlitProgram ?: return
        val axes = gizmoAxisLines ?: return
        val world = worldMatrixCache[selectedId] ?: return
        val pos = floatArrayOf(world[12], world[13], world[14])

        val gizmoModel = FloatArray(16).apply {
            Matrix.setIdentityM(this, 0)
            Matrix.translateM(this, 0, pos[0], pos[1], pos[2])
        }
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, viewProjMatrix, 0, gizmoModel, 0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        uProg.use()
        GLES30.glUniformMatrix4fv(uProg.loc("uMVP"), 1, false, mvp, 0)
        GLES30.glUniform1f(uProg.loc("uUseUniformColor"), 0f)
        GLES30.glLineWidth(6f)
        axes.forEach { it.draw(GLES30.GL_LINES) }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    // --- Touch / Camera / Gizmo Interaction ---

    fun onOrbitDrag(dx: Float, dy: Float) {
        if (playing) return
        camYaw -= dx * 0.006f
        camPitch = (camPitch + dy * 0.006f).coerceIn(-1.45f, 1.45f)
    }

    fun onPanDrag(dx: Float, dy: Float) {
        if (playing) return
        val right = floatArrayOf(cos(camYaw), 0f, -sin(camYaw))
        val forward = floatArrayOf(sin(camYaw), 0f, cos(camYaw))
        val speed = camDistance * 0.0014f
        camTarget[0] -= (right[0] * dx - forward[0] * dy) * speed
        camTarget[2] -= (right[2] * dx - forward[2] * dy) * speed
    }

    fun onPinchZoom(scaleFactor: Float) {
        if (playing || scaleFactor <= 0f) return
        camDistance = (camDistance / scaleFactor).coerceIn(2f, 90f)
    }

    fun tryBeginGizmoDrag(x: Float, y: Float): Boolean {
        if (playing || tool == TransformTool.SELECT) return false
        val id = selectedId ?: return false
        val obj = objects.firstOrNull { it.id == id } ?: return false
        val world = worldMatrixCache[id] ?: return false
        val origin = floatArrayOf(world[12], world[13], world[14])
        val ray = Math3D.screenToRay(x, y, viewportW, viewportH, viewMatrix, projMatrix)

        val axisDirs = arrayOf(
            floatArrayOf(1f, 0f, 0f),
            floatArrayOf(0f, 1f, 0f),
            floatArrayOf(0f, 0f, 1f)
        )
        var bestAxis = -1
        var bestDist = 0.42f
        var bestParam = 0f
        for (a in 0..2) {
            val (t, dist) = Math3D.closestAxisParam(ray, origin, axisDirs[a])
            if (t in -0.2f..2.1f && dist < bestDist) {
                bestDist = dist
                bestAxis = a
                bestParam = t
            }
        }
        if (bestAxis < 0) return false
        activeGizmoAxis = bestAxis
        gizmoDragStartParam = bestParam
        gizmoInitialTransform = TransformSnapshot(obj.position, obj.rotation, obj.scale)
        return true
    }

    fun onGizmoDrag(x: Float, y: Float) {
        val axis = activeGizmoAxis
        val init = gizmoInitialTransform ?: return
        val id = selectedId ?: return
        if (axis !in 0..2) return
        val world = worldMatrixCache[id] ?: return
        val origin = floatArrayOf(world[12], world[13], world[14])
        val axisDir = when (axis) {
            0 -> floatArrayOf(1f, 0f, 0f)
            1 -> floatArrayOf(0f, 1f, 0f)
            else -> floatArrayOf(0f, 0f, 1f)
        }
        val ray = Math3D.screenToRay(x, y, viewportW, viewportH, viewMatrix, projMatrix)
        val (param, _) = Math3D.closestAxisParam(ray, origin, axisDir)
        val delta = param - gizmoDragStartParam

        val next = when (tool) {
            TransformTool.MOVE -> {
                val p = init.position
                val updated = when (axis) {
                    0 -> p.copy(x = p.x + delta)
                    1 -> p.copy(y = p.y + delta)
                    else -> p.copy(z = p.z + delta)
                }
                init.copy(position = updated)
            }
            TransformTool.ROTATE -> {
                val r = init.rotation
                val degDelta = delta * 45f
                val updated = when (axis) {
                    0 -> r.copy(x = r.x + degDelta)
                    1 -> r.copy(y = r.y + degDelta)
                    else -> r.copy(z = r.z + degDelta)
                }
                init.copy(rotation = updated)
            }
            TransformTool.SCALE -> {
                val s = init.scale
                val factor = (1f + delta * 0.6f).coerceAtLeast(0.05f)
                val updated = when (axis) {
                    0 -> s.copy(x = (s.x * factor).coerceAtLeast(0.05f))
                    1 -> s.copy(y = (s.y * factor).coerceAtLeast(0.05f))
                    else -> s.copy(z = (s.z * factor).coerceAtLeast(0.05f))
                }
                init.copy(scale = updated)
            }
            TransformTool.SELECT -> init
        }
        onTransformObject(id, next)
    }

    fun onGizmoEnd() {
        activeGizmoAxis = -1
        gizmoInitialTransform = null
    }

    fun onTap(x: Float, y: Float) {
        if (playing) return
        val ray = Math3D.screenToRay(x, y, viewportW, viewportH, viewMatrix, projMatrix)
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE

        for (obj in objects) {
            if (!obj.visible || obj.type == ObjectKind.GROUP) continue
            val world = worldMatrixCache[obj.id] ?: continue
            val bounds = when (obj.type) {
                ObjectKind.CUBE -> cubeMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.SPHERE -> sphereMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.CYLINDER -> cylinderMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.CONE -> coneMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.CIRCLE -> circleMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.TORUS -> torusMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.CAPSULE -> capsuleMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.HALF_CAPSULE -> halfCapsuleMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.SQUARE -> squareMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.SQUARE_FORWARD, ObjectKind.UI_ELEMENT -> squareForwardMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.PLANE -> planeMesh?.let { it.minBounds to it.maxBounds }
                ObjectKind.TERRAIN -> terrainCache[obj.id]?.second?.let { it.minBounds to it.maxBounds }
                ObjectKind.LIGHT, ObjectKind.EFFECT, ObjectKind.AUDIO_SOURCE, ObjectKind.AUDIO_LISTENER, ObjectKind.CAMERA ->
                    floatArrayOf(-0.35f, -0.35f, -0.35f) to floatArrayOf(0.35f, 0.35f, 0.35f)
                ObjectKind.MODEL -> {
                    val parts = findCachedModelParts(obj.assetId)
                    if (!parts.isNullOrEmpty()) {
                        parts.first().mesh.minBounds to parts.first().mesh.maxBounds
                    } else null
                }
                ObjectKind.GROUP -> null
            } ?: continue

            val dist = Math3D.intersectRayAabb(ray, world, bounds.first, bounds.second)
            if (dist != null && dist < bestDist) {
                bestDist = dist
                bestId = obj.id
            }
        }
        onSelectObject(bestId)
    }
}
