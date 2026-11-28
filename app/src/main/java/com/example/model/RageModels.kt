package com.example.model

import java.util.UUID

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    fun toFloatArray(): FloatArray = floatArrayOf(x, y, z)
}

enum class ObjectKind(val wireName: String, val labelPt: String) {
    CUBE("cube", "Cube"),
    SPHERE("sphere", "Sphere"),
    CYLINDER("cylinder", "Cylinder"),
    CONE("cone", "Cone"),
    CIRCLE("circle", "Circle"),
    TORUS("torus", "Torus"),
    CAPSULE("capsule", "Capsule"),
    HALF_CAPSULE("half_capsule", "Half capsule"),
    SQUARE("square", "Square"),
    SQUARE_FORWARD("square_forward", "Square forward"),
    PLANE("plane", "Plane"),
    TERRAIN("terrain", "Terrain"),
    LIGHT("light", "Light"),
    GROUP("group", "Group"),
    MODEL("model", "Model"),
    UI_ELEMENT("ui_element", "UI Element"),
    EFFECT("effect", "Effect"),
    AUDIO_SOURCE("audio_source", "Audio Source"),
    AUDIO_LISTENER("audio_listener", "Audio Listener"),
    CAMERA("camera", "Câmera");

    companion object {
        fun fromWire(value: String?): ObjectKind? = entries.firstOrNull { it.wireName == value }
    }
}

enum class AssetKind(val wireName: String) {
    MODEL("model"),
    TEXTURE("texture"),
    SCRIPT("script"),
    AUDIO("audio"),
    EFFECT("effect"),
    PREFAB("prefab"),
    SCENE("scene"),
    MATERIAL("material"),
    OTHER("other");

    companion object {
        fun fromWire(value: String?): AssetKind? = entries.firstOrNull { it.wireName == value }
    }
}

enum class LightType(val wireName: String, val labelPt: String) {
    SUN("sun", "Sun"),
    POINT("point", "Point"),
    SPOT("spot", "Spot");

    companion object {
        fun fromWire(value: String?): LightType = entries.firstOrNull { it.wireName == value } ?: POINT
    }
}

enum class ScriptLanguage(val label: String, val ext: String, val template: (String) -> String) {
    KOTLIN("Kotlin", "kt", { name ->
        "class $name {\n    fun onStart() {}\n    fun onUpdate(delta: Float) {}\n}\n"
    }),
    CSHARP("C#", "cs", { name ->
        "public class $name {\n    public void OnStart() {}\n    public void OnUpdate(float delta) {}\n}\n"
    }),
    JAVASCRIPT("JavaScript", "js", { name ->
        "export function onStart(entity) {}\nexport function onUpdate(entity, delta) {}\n"
    }),
    TYPESCRIPT("TypeScript", "ts", { name ->
        "export function onStart(entity: any): void {}\nexport function onUpdate(entity: any, delta: number): void {}\n"
    }),
    LUA("Lua", "lua", { name ->
        "-- $name\nfunction on_start(self)\nend\n\nfunction on_update(self, dt)\nend\n"
    }),
    PYTHON("Python", "py", { name ->
        "# $name\ndef on_start(entity):\n    pass\n\ndef on_update(entity, dt):\n    pass\n"
    }),
    GDSCRIPT("GDScript", "gd", { name ->
        "extends Node3D\n# $name\nfunc _ready():\n\tpass\n\nfunc _process(delta):\n\tpass\n"
    }),
    CPP("C++", "cpp", { name ->
        "// $name\nvoid onStart() {}\nvoid onUpdate(float dt) {}\n"
    }),
    GLSL("GLSL", "glsl", { name ->
        "// $name shader\nvoid mainImage(out vec4 fragColor, in vec2 uv) {\n    fragColor = vec4(uv, 0.5, 1.0);\n}\n"
    });

    companion object {
        fun fromExtension(ext: String): ScriptLanguage =
            entries.firstOrNull { it.ext.equals(ext, ignoreCase = true) } ?: LUA
    }
}

enum class UiComponentKind(val wireName: String, val label: String) {
    WIDGETS("widgets", "Widgets"),
    SCROLL_VIEW("scroll_view", "Scroll View"),
    LAYOUTS("layouts", "Layouts"),
    CONTROLLER("controller", "Controller"),
    UI_3D("ui_3d", "3D UI");

    companion object {
        fun fromWire(value: String?): UiComponentKind = entries.firstOrNull { it.wireName == value } ?: WIDGETS
    }
}

enum class EffectKind(val wireName: String, val label: String) {
    PARTICLE_EMITTER("particle_emitter", "Particle Emitter"),
    TRAIL_RENDERER("trail_renderer", "Trail Renderer"),
    WIND_EFFECT("wind_effect", "Wind Effect");

    companion object {
        fun fromWire(value: String?): EffectKind = entries.firstOrNull { it.wireName == value } ?: PARTICLE_EMITTER
    }
}

enum class SoseNodeKind(val wireName: String, val label: String) {
    SOURCE("source", "Fonte Sonora (S-O-S-E)"),
    LISTENER("listener", "Ouvinte Espacial (S-O-S-E)");

    companion object {
        fun fromWire(value: String?): SoseNodeKind = entries.firstOrNull { it.wireName == value } ?: SOURCE
    }
}

data class AttachedScript(
    val assetId: String,
    val name: String,
    val language: String,
    val enabled: Boolean = true
)

data class SoseAudioConfig(
    val sourceGainDb: Float = 72f,
    val baseFrequencyHz: Float = 440f,
    val echoThresholdDb: Float = 45f,
    val speedScale: Float = 1.0f,
    val maxRangeMeters: Float = 60f,
    val occlusionEnabled: Boolean = true,
    val directionalSensitivity: Float = 1.0f,
    val audioAssetId: String? = null
)

enum class RenderQuality(val wireName: String, val labelPt: String) {
    PERFORMANCE("performance", "Desempenho (mobile)"),
    BALANCED("balanced", "Equilibrado"),
    HIGH("high", "Alta qualidade"),
    ULTRA("ultra", "Ultra (alta resolução)"),
    EXTREME("extreme", "Extrema (máxima resolução)");

    companion object {
        fun fromWire(value: String?): RenderQuality = entries.firstOrNull { it.wireName == value } ?: BALANCED
    }
}

enum class ColliderShape(val wireName: String, val labelPt: String) {
    BOX("box", "Caixa"), SPHERE("sphere", "Esfera"), CAPSULE("capsule", "Cápsula"), MESH("mesh", "Malha exata");
    companion object { fun fromWire(value: String?): ColliderShape = entries.firstOrNull { it.wireName == value } ?: BOX }
}

enum class PhysicsBodyType(val wireName: String, val labelPt: String) {
    STATIC("static", "Estático"), KINEMATIC("kinematic", "Cinemático"), DYNAMIC("dynamic", "Dinâmico");
    companion object { fun fromWire(value: String?): PhysicsBodyType = entries.firstOrNull { it.wireName == value } ?: STATIC }
}

enum class AppLanguage(val tag: String, val label: String) {
    PT_BR("pt-BR", "Português (Brasil)"), EN_US("en-US", "English (US)");
    companion object { fun fromTag(value: String?): AppLanguage = entries.firstOrNull { it.tag == value } ?: PT_BR }
}

data class ColliderComponent(
    val shape: ColliderShape = ColliderShape.BOX,
    val center: Vec3 = Vec3(),
    val dimensions: Vec3 = Vec3(1f, 1f, 1f),
    val radius: Float = 0.5f,
    val height: Float = 1.8f,
    val enabled: Boolean = true,
    val isTrigger: Boolean = false,
    val fitToGeometry: Boolean = true,
    val convex: Boolean = true,
    val friction: Float = 0.6f,
    val restitution: Float = 0.05f,
    val layer: Int = 1,
    val collisionMask: Int = -1
)

data class PhysicsBodyComponent(
    val bodyType: PhysicsBodyType = PhysicsBodyType.STATIC,
    val mass: Float = 1f,
    val useGravity: Boolean = true,
    val linearDamping: Float = 0.05f,
    val angularDamping: Float = 0.05f,
    val continuousCollision: Boolean = false,
    val freezeRotation: Boolean = false
)

data class CameraSettings(
    val fieldOfView: Float = 60f,
    val nearClip: Float = 0.1f,
    val farClip: Float = 1000f,
    val primary: Boolean = true
)

enum class EnvironmentPreset(val wireName: String, val labelPt: String) {
    STUDIO("studio", "Estúdio neutro"),
    DAYLIGHT("daylight", "Dia claro"),
    SUNSET("sunset", "Pôr do sol"),
    NIGHT("night", "Noite");

    companion object {
        fun fromWire(value: String?): EnvironmentPreset = entries.firstOrNull { it.wireName == value } ?: DAYLIGHT
    }
}

enum class WeatherPreset(val wireName: String, val labelPt: String) {
    CLEAR("clear", "Céu limpo"),
    PARTLY_CLOUDY("partly-cloudy", "Parcialmente nublado"),
    OVERCAST("overcast", "Nublado"),
    STORM("storm", "Tempestade"),
    FOG("fog", "Neblina");

    companion object {
        fun fromWire(value: String?): WeatherPreset = entries.firstOrNull { it.wireName == value } ?: PARTLY_CLOUDY
    }
}

enum class CloudFormation(val wireName: String, val labelPt: String) {
    AUTO("auto", "Automática (conforme o clima)"),
    CUMULUS("cumulus", "Cúmulos — tufos e topo arredondado"),
    STRATUS("stratus", "Estratos — camadas horizontais"),
    CIRRUS("cirrus", "Cirros — fios altos e finos"),
    CUMULONIMBUS("cumulonimbus", "Cumulonimbus — torres e bigorna");

    companion object {
        fun fromWire(value: String?): CloudFormation = entries.firstOrNull { it.wireName == value } ?: AUTO
    }
}

enum class TransformTool(val labelPt: String, val glyph: String) {
    SELECT("Selecionar", "↖"),
    MOVE("Mover", "✥"),
    ROTATE("Girar", "⟳"),
    SCALE("Escalar", "□")
}

enum class EditorCategory(val label: String) {
    OBJETOS("OBJETOS"),
    SCRIPTS("SCRIPTS"),
    CENARIO("CENÁRIO"),
    LUZES("LUZES"),
    UI("UI"),
    EFEITOS("EFEITOS"),
    SONS("SONS")
}

enum class InspectorTab(val label: String) {
    MOVIMENTO("MOVIMENTO"),
    OPCOES("OPÇÕES")
}

enum class BottomFileTab(val label: String, val folderName: String) {
    TEXTURAS("TEXTURAS", "Textures"),
    MODELOS("MODELOS", "Models"),
    SCRIPTS("SCRIPTS", "Scripts"),
    PRESETS("PRESETS", "Presets")
}

data class SceneObject(
    val id: String,
    val name: String,
    val type: ObjectKind,
    val position: Vec3 = Vec3(),
    val rotation: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val color: String = "#83aeb2",
    val visible: Boolean = true,
    val parentId: String? = null,
    val assetId: String? = null,
    val roughness: Float? = null,
    val metalness: Float? = null,
    val textureAssetId: String? = null,
    val materialColor: String? = null,
    val normalMapAssetId: String? = null,
    val roughnessMapAssetId: String? = null,
    val metalnessMapAssetId: String? = null,
    val aoMapAssetId: String? = null,
    val terrainAmplitude: Float? = null,
    val terrainFrequency: Float? = null,
    val terrainSeed: Int? = null,
    val lightType: LightType? = null,
    val lightIntensity: Float? = null,
    val lightDistance: Float? = null,
    val lightAngle: Float? = null,
    val attachedScripts: List<AttachedScript> = emptyList(),
    val uiKind: UiComponentKind? = null,
    val uiLabel: String? = null,
    val effectKind: EffectKind? = null,
    val effectRate: Float? = null,
    val effectStrength: Float? = null,
    val soseConfig: SoseAudioConfig? = null,
    val collider: ColliderComponent? = null,
    val physicsBody: PhysicsBodyComponent? = null,
    val camera: CameraSettings? = null
)

data class ProjectAsset(
    val id: String,
    val folder: String? = null,
    val name: String,
    val kind: AssetKind,
    val guid: String? = null,
    val importer: String? = null,
    val importerVersion: Int? = null,
    val sourceHash: String? = null,
    val mimeType: String,
    val dataUrl: String,
    val size: Long
)

data class SceneDocument(
    val format: String = "rage-scene",
    val version: Int = 1,
    val id: String = createId("scene"),
    val name: String,
    val objects: List<SceneObject>,
    val assets: List<ProjectAsset>? = null
)

data class RenderSettings(
    val quality: RenderQuality = RenderQuality.BALANCED,
    val environment: EnvironmentPreset = EnvironmentPreset.DAYLIGHT,
    val exposure: Float = 1.15f,
    val shadows: Boolean = true,
    val timeOfDay: Float = 14f,
    val clouds: Boolean = true,
    val cloudCoverage: Float = 0.56f,
    val cloudDensity: Float = 0.82f,
    val cloudFormation: CloudFormation = CloudFormation.AUTO,
    val windX: Float = 0.65f,
    val windZ: Float = 0.22f,
    val weather: WeatherPreset = WeatherPreset.PARTLY_CLOUDY,
    val temporalClouds: Boolean = true,
    val godRays: Boolean = true,
    val cloudShadows: Boolean = true,
    val precipitation: Float = 0.08f,
    val atmosphereRayleigh: Float = 1.0f,
    val atmosphereMie: Float = 1.0f,
    val targetFps: Int = 60,
    val maxTextureResolution: Int = 4096,
    val optimizeClouds: Boolean = true
)

data class ExportSettings(
    val target: String = "web",
    val startSceneId: String
)

data class RageProject(
    val format: String = "rage-project",
    val version: Int = 1,
    val id: String,
    val name: String,
    val createdAt: String,
    val updatedAt: String,
    val activeSceneId: String,
    val scenes: List<SceneDocument>,
    val assets: List<ProjectAsset>,
    val assetFolders: List<String> = DEFAULT_FOLDERS,
    val renderSettings: RenderSettings = RenderSettings(),
    val exportSettings: ExportSettings
)

val DEFAULT_FOLDERS = listOf(
    "Textures", "Models", "Scripts", "Presets", "Audio", "Effects", "Prefabs", "Scenes", "Materials", "Other"
)

fun createId(prefix: String = "rage"): String = "$prefix-${UUID.randomUUID()}"

fun nowIsoUtc(): String = java.time.Instant.now().toString()

fun starterObjects(): List<SceneObject> = listOf(
    SceneObject(
        id = "ground",
        name = "Ground",
        type = ObjectKind.PLANE,
        position = Vec3(0f, -0.55f, 0f),
        rotation = Vec3(0f, 0f, 0f),
        scale = Vec3(12f, 1f, 12f),
        color = "#536b5b",
        visible = true
    ),
    SceneObject(
        id = "starter-cube",
        name = "Cube",
        type = ObjectKind.CUBE,
        position = Vec3(0f, 0.5f, 0f),
        rotation = Vec3(0f, 0f, 0f),
        scale = Vec3(1f, 1f, 1f),
        color = "#83aeb2",
        visible = true
    ),
    SceneObject(
        id = "sun-light",
        name = "Sun Light",
        type = ObjectKind.LIGHT,
        position = Vec3(3f, 5f, 3f),
        rotation = Vec3(0f, 0f, 0f),
        scale = Vec3(1f, 1f, 1f),
        color = "#fff0cf",
        visible = true,
        lightType = LightType.SUN,
        lightIntensity = 3.1f,
        lightDistance = 50f,
        lightAngle = 45f
    )
)

fun makeObject(
    type: ObjectKind,
    n: Int,
    assetId: String? = null,
    lightTypeOverride: LightType? = null,
    uiKindOverride: UiComponentKind? = null,
    effectKindOverride: EffectKind? = null
): SceneObject {
    val name = when (type) {
        ObjectKind.MODEL -> "Modelo $n"
        ObjectKind.GROUP -> "Grupo $n"
        ObjectKind.LIGHT -> "${(lightTypeOverride ?: LightType.POINT).labelPt} $n"
        ObjectKind.UI_ELEMENT -> "${(uiKindOverride ?: UiComponentKind.WIDGETS).label} $n"
        ObjectKind.EFFECT -> "${(effectKindOverride ?: EffectKind.PARTICLE_EMITTER).label} $n"
        ObjectKind.AUDIO_SOURCE -> "S-O-S-E Source $n"
        ObjectKind.AUDIO_LISTENER -> "S-O-S-E Listener $n"
        ObjectKind.CAMERA -> "Câmera $n"
        else -> "${type.labelPt} $n"
    }
    val lt = lightTypeOverride ?: LightType.POINT
    return SceneObject(
        id = createId("object"),
        name = name,
        type = type,
        position = Vec3(0f, if (type == ObjectKind.PLANE || type == ObjectKind.GROUP || type == ObjectKind.CIRCLE || type == ObjectKind.SQUARE) 0f else 0.5f, 0f),
        rotation = Vec3(),
        scale = if (type == ObjectKind.PLANE) Vec3(3f, 1f, 3f) else Vec3(1f, 1f, 1f),
        color = when (type) {
            ObjectKind.LIGHT -> "#fff0cf"
            ObjectKind.EFFECT -> "#9dde6d"
            ObjectKind.UI_ELEMENT -> "#6eb5ff"
            ObjectKind.AUDIO_SOURCE -> "#f0b34b"
            ObjectKind.AUDIO_LISTENER -> "#a4df79"
            ObjectKind.CAMERA -> "#87c8ff"
            else -> "#83aeb2"
        },
        visible = true,
        assetId = assetId,
        terrainAmplitude = if (type == ObjectKind.TERRAIN) 1.35f else null,
        terrainFrequency = if (type == ObjectKind.TERRAIN) 0.28f else null,
        terrainSeed = if (type == ObjectKind.TERRAIN) 7 else null,
        lightType = if (type == ObjectKind.LIGHT) lt else null,
        lightIntensity = if (type == ObjectKind.LIGHT) (if (lt == LightType.SUN) 3.1f else 45f) else null,
        lightDistance = if (type == ObjectKind.LIGHT) 18f else null,
        lightAngle = if (type == ObjectKind.LIGHT) 38f else null,
        uiKind = if (type == ObjectKind.UI_ELEMENT) (uiKindOverride ?: UiComponentKind.WIDGETS) else null,
        uiLabel = if (type == ObjectKind.UI_ELEMENT) name else null,
        effectKind = if (type == ObjectKind.EFFECT) (effectKindOverride ?: EffectKind.PARTICLE_EMITTER) else null,
        effectRate = if (type == ObjectKind.EFFECT) 24f else null,
        effectStrength = if (type == ObjectKind.EFFECT) 1.5f else null,
        soseConfig = if (type == ObjectKind.AUDIO_SOURCE || type == ObjectKind.AUDIO_LISTENER) SoseAudioConfig() else null,
        camera = if (type == ObjectKind.CAMERA) CameraSettings() else null
    )
}

fun createScene(name: String = "Nova Cena", objects: List<SceneObject> = emptyList()): SceneDocument {
    return SceneDocument(
        format = "rage-scene",
        version = 1,
        id = createId("scene"),
        name = name,
        objects = objects
    )
}

fun createProject(name: String = "Meu Projeto"): RageProject {
    val scene = createScene("Main Scene", starterObjects())
    val now = nowIsoUtc()
    return RageProject(
        format = "rage-project",
        version = 1,
        id = createId("project"),
        name = name,
        createdAt = now,
        updatedAt = now,
        activeSceneId = scene.id,
        scenes = listOf(scene),
        assets = emptyList(),
        assetFolders = DEFAULT_FOLDERS,
        renderSettings = RenderSettings(),
        exportSettings = ExportSettings(target = "web", startSceneId = scene.id)
    )
}

fun normalizeScene(scene: SceneDocument): SceneDocument {
    val objectIds = scene.objects.map { it.id }.toSet()
    val rawParents = scene.objects.associate { it.id to it.parentId }

    fun hasParentCycle(objectId: String, candidateParent: String): Boolean {
        val visited = HashSet<String>().apply { add(objectId) }
        var current: String? = candidateParent
        while (current != null) {
            if (!visited.add(current)) return true
            current = rawParents[current]
        }
        return false
    }

    return scene.copy(
        id = scene.id.ifBlank { createId("scene") },
        objects = scene.objects.map { obj ->
            val validParent = obj.parentId?.takeIf { it in objectIds && !hasParentCycle(obj.id, it) }
            obj.copy(parentId = validParent)
        }
    )
}

fun normalizeProject(project: RageProject): RageProject {
    val scenes = project.scenes.map(::normalizeScene).ifEmpty { listOf(createScene("Main Scene", starterObjects())) }
    val activeSceneId = if (scenes.any { it.id == project.activeSceneId }) project.activeSceneId else scenes.first().id
    val startSceneId = if (scenes.any { it.id == project.exportSettings.startSceneId }) project.exportSettings.startSceneId else scenes.first().id
    val rs = project.renderSettings
    val normalizedRender = RenderSettings(
        quality = rs.quality,
        environment = rs.environment,
        exposure = rs.exposure.coerceIn(0.5f, 2.0f),
        shadows = rs.shadows,
        timeOfDay = rs.timeOfDay.coerceIn(0f, 24f),
        clouds = rs.clouds,
        cloudCoverage = rs.cloudCoverage.coerceIn(0f, 1f),
        cloudDensity = rs.cloudDensity.coerceIn(0f, 2f),
        cloudFormation = rs.cloudFormation,
        windX = rs.windX.coerceIn(-2f, 2f),
        windZ = rs.windZ.coerceIn(-2f, 2f),
        weather = rs.weather,
        temporalClouds = rs.temporalClouds,
        godRays = rs.godRays,
        cloudShadows = rs.cloudShadows,
        precipitation = rs.precipitation.coerceIn(0f, 1f),
        atmosphereRayleigh = rs.atmosphereRayleigh.coerceIn(0.2f, 2.5f),
        atmosphereMie = rs.atmosphereMie.coerceIn(0.1f, 3.0f),
        targetFps = rs.targetFps.coerceIn(15, 60),
        maxTextureResolution = listOf(1024, 2048, 4096).minByOrNull { kotlin.math.abs(it - rs.maxTextureResolution) } ?: 4096,
        optimizeClouds = rs.optimizeClouds
    )
    val assets = project.assets.map { asset ->
        asset.copy(
            guid = asset.guid?.takeIf { it.isNotBlank() } ?: createId("guid"),
            importer = asset.importer ?: when (asset.kind) {
                AssetKind.MODEL -> "gltf"
                AssetKind.TEXTURE -> "image"
                else -> "generic"
            },
            importerVersion = asset.importerVersion ?: 1
        )
    }
    val folders = LinkedHashSet<String>().apply {
        addAll(DEFAULT_FOLDERS)
        addAll(project.assetFolders.filter { it.isNotBlank() })
        assets.mapNotNull { it.folder?.takeIf { f -> f.isNotBlank() } }.forEach(::add)
    }.toList()

    return project.copy(
        scenes = scenes,
        activeSceneId = activeSceneId,
        assets = assets,
        assetFolders = folders,
        renderSettings = normalizedRender,
        exportSettings = ExportSettings(target = "web", startSceneId = startSceneId)
    )
}

fun safeFileName(value: String): String {
    val cleaned = value.trim().replace(Regex("[^a-zA-Z0-9-_]+"), "-").trim('-').lowercase()
    return cleaned.ifEmpty { "rage-project" }
}

fun formatBytes(size: Long): String {
    return when {
        size < 1024L -> "$size B"
        size < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", size / 1024.0)
        else -> String.format(java.util.Locale.US, "%.1f MB", size / (1024.0 * 1024.0))
    }
}
