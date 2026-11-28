package com.example.data

import com.example.model.*
import org.json.JSONArray
import org.json.JSONObject

object RageJsonCodec {

    private val hexColorRegex = Regex("^#[0-9a-fA-F]{6}$")

    fun serializeProject(project: RageProject): String {
        val root = JSONObject().apply {
            put("format", "rage-project")
            put("version", 1)
            put("id", project.id)
            put("name", project.name)
            put("createdAt", project.createdAt)
            put("updatedAt", project.updatedAt)
            put("activeSceneId", project.activeSceneId)
            put("scenes", JSONArray().apply {
                project.scenes.forEach { put(sceneToJson(it, includeAssets = false)) }
            })
            put("assets", JSONArray().apply {
                project.assets.forEach { put(assetToJson(it)) }
            })
            put("assetFolders", JSONArray().apply {
                project.assetFolders.forEach { put(it) }
            })
            put("renderSettings", renderSettingsToJson(project.renderSettings))
            put("exportSettings", JSONObject().apply {
                put("target", project.exportSettings.target)
                put("startSceneId", project.exportSettings.startSceneId)
            })
        }
        return root.toString(2)
    }

    fun serializeStandaloneScene(scene: SceneDocument, projectAssets: List<ProjectAsset>): String {
        val requiredIds = scene.objects.flatMap { obj ->
            listOfNotNull(
                obj.assetId,
                obj.textureAssetId,
                obj.normalMapAssetId,
                obj.roughnessMapAssetId,
                obj.metalnessMapAssetId,
                obj.aoMapAssetId,
                obj.soseConfig?.audioAssetId
            ) + obj.attachedScripts.map { it.assetId }
        }.toSet()
        val standaloneAssets = projectAssets.filter { it.id in requiredIds }
        val sceneWithAssets = scene.copy(format = "rage-scene", version = 1, assets = standaloneAssets)
        return sceneToJson(sceneWithAssets, includeAssets = true).toString(2)
    }

    fun serializeBuildManifest(project: RageProject): String {
        val root = JSONObject().apply {
            put("format", "rage-build-manifest")
            put("version", 1)
            put("engine", "RAGE Engine")
            put("projectId", project.id)
            put("projectName", project.name)
            put("target", project.exportSettings.target)
            put("startSceneId", project.exportSettings.startSceneId)
            put("renderSettings", renderSettingsToJson(project.renderSettings))
            put("assetFolders", JSONArray(project.assetFolders))
            put("scenes", JSONArray().apply {
                project.scenes.forEach { scene ->
                    put(JSONObject().apply {
                        put("id", scene.id)
                        put("name", scene.name)
                        put("path", "scenes/${scene.id}-${safeFileName(scene.name)}.ragescene")
                        put("objectCount", scene.objects.size)
                    })
                }
            })
            put("assets", JSONArray().apply {
                project.assets.forEach { asset ->
                    put(JSONObject().apply {
                        put("id", asset.id)
                        put("name", asset.name)
                        put("kind", asset.kind.wireName)
                        put("folder", asset.folder ?: "Unsorted")
                        put("mimeType", asset.mimeType)
                        put("path", "assets/${asset.id}-${safeFileName(asset.name)}")
                    })
                }
            })
            put("plannedLayout", JSONArray(listOf("project.rageproj", "scenes/", "assets/", "runtime/", "build/")))
            put("note", "Manifesto de preparação.")
        }
        return root.toString(2)
    }

    fun parseProject(raw: String): RageProject? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (root.optString("format") != "rage-project" || root.optInt("version", -1) != 1) return null
        val id = root.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val name = root.optString("name").takeIf { it.isNotEmpty() } ?: return null
        val createdAt = root.optString("createdAt").takeIf { it.isNotEmpty() } ?: return null
        val updatedAt = root.optString("updatedAt").takeIf { it.isNotEmpty() } ?: return null
        val activeSceneId = root.optString("activeSceneId").takeIf { it.isNotEmpty() } ?: return null
        val scenesArr = root.optJSONArray("scenes") ?: return null
        val assetsArr = root.optJSONArray("assets") ?: return null

        val scenes = mutableListOf<SceneDocument>()
        val sceneIds = HashSet<String>()
        for (i in 0 until scenesArr.length()) {
            val sObj = scenesArr.optJSONObject(i) ?: return null
            val scene = parseSceneObject(sObj) ?: return null
            if (!sceneIds.add(scene.id)) return null
            scenes.add(scene)
        }
        if (scenes.isEmpty()) return null

        val assets = mutableListOf<ProjectAsset>()
        val assetIds = HashSet<String>()
        for (i in 0 until assetsArr.length()) {
            val aObj = assetsArr.optJSONObject(i) ?: return null
            val asset = parseAssetObject(aObj) ?: return null
            if (!assetIds.add(asset.id)) return null
            assets.add(asset)
        }

        val foldersArr = root.optJSONArray("assetFolders")
        val folders = buildList {
            if (foldersArr != null) {
                for (i in 0 until foldersArr.length()) {
                    val f = foldersArr.optString(i)
                    if (f.isNotBlank()) add(f)
                }
            }
        }

        val exportObj = root.optJSONObject("exportSettings") ?: return null
        if (exportObj.optString("target") != "web") return null
        val startSceneId = exportObj.optString("startSceneId").takeIf { it.isNotEmpty() } ?: return null

        val renderSettings = parseRenderSettings(root.optJSONObject("renderSettings"))

        return normalizeProject(
            RageProject(
                format = "rage-project",
                version = 1,
                id = id,
                name = name,
                createdAt = createdAt,
                updatedAt = updatedAt,
                activeSceneId = activeSceneId,
                scenes = scenes,
                assets = assets,
                assetFolders = folders.ifEmpty { DEFAULT_FOLDERS },
                renderSettings = renderSettings,
                exportSettings = ExportSettings(target = "web", startSceneId = startSceneId)
            )
        )
    }

    fun parseScene(raw: String): SceneDocument? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return parseSceneObject(root)?.let(::normalizeScene)
    }

    private fun parseSceneObject(doc: JSONObject): SceneDocument? {
        if (doc.optString("format") != "rage-scene" || doc.optInt("version", -1) != 1) return null
        val name = doc.optString("name").takeIf { it.isNotEmpty() } ?: return null
        val id = doc.optString("id").takeIf { it.isNotBlank() } ?: createId("scene")
        val objectsArr = doc.optJSONArray("objects") ?: return null

        val objects = mutableListOf<SceneObject>()
        val objIds = HashSet<String>()
        for (i in 0 until objectsArr.length()) {
            val o = objectsArr.optJSONObject(i) ?: return null
            val obj = parseSceneEntity(o) ?: return null
            if (!objIds.add(obj.id)) return null
            objects.add(obj)
        }

        val assetsArr = doc.optJSONArray("assets")
        val assets = if (assetsArr != null) {
            ArrayList<ProjectAsset>(assetsArr.length()).apply {
                for (i in 0 until assetsArr.length()) {
                    val aObj = assetsArr.optJSONObject(i) ?: return null
                    val asset = parseAssetObject(aObj) ?: return null
                    add(asset)
                }
            }
        } else null

        return SceneDocument(
            format = "rage-scene",
            version = 1,
            id = id,
            name = name,
            objects = objects,
            assets = assets
        )
    }

    private fun parseSceneEntity(item: JSONObject): SceneObject? {
        val id = item.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val name = item.optString("name").takeIf { it.isNotEmpty() } ?: return null
        val kind = ObjectKind.fromWire(item.optString("type")) ?: return null
        val position = parseVec3(item.optJSONArray("position")) ?: return null
        val rotation = parseVec3(item.optJSONArray("rotation")) ?: return null
        val scale = parseVec3(item.optJSONArray("scale")) ?: return null
        val color = item.optString("color").takeIf { hexColorRegex.matches(it) } ?: return null
        if (!item.has("visible")) return null
        val visible = item.optBoolean("visible")

        val roughness = if (item.has("roughness") && !item.isNull("roughness")) {
            item.optDouble("roughness").toFloat().takeIf { it in 0f..1f } ?: return null
        } else null
        val metalness = if (item.has("metalness") && !item.isNull("metalness")) {
            item.optDouble("metalness").toFloat().takeIf { it in 0f..1f } ?: return null
        } else null
        val materialColor = if (item.has("materialColor") && !item.isNull("materialColor")) {
            item.optString("materialColor").takeIf { hexColorRegex.matches(it) } ?: return null
        } else null

        val lightType = if (item.has("lightType") && !item.isNull("lightType")) {
            LightType.fromWire(item.optString("lightType"))
        } else null

        val scriptsArr = item.optJSONArray("attachedScripts")
        val attachedScripts = buildList {
            if (scriptsArr != null) {
                for (i in 0 until scriptsArr.length()) {
                    val s = scriptsArr.optJSONObject(i) ?: continue
                    val aid = s.optString("assetId").takeIf { it.isNotEmpty() } ?: continue
                    val sName = s.optString("name").ifEmpty { "script" }
                    val lang = s.optString("language").ifEmpty { "Lua" }
                    add(AttachedScript(aid, sName, lang, s.optBoolean("enabled", true)))
                }
            }
        }

        val soseObj = item.optJSONObject("soseConfig")
        val soseConfig = if (soseObj != null) {
            SoseAudioConfig(
                sourceGainDb = soseObj.optDouble("sourceGainDb", 72.0).toFloat(),
                baseFrequencyHz = soseObj.optDouble("baseFrequencyHz", 440.0).toFloat(),
                echoThresholdDb = soseObj.optDouble("echoThresholdDb", 45.0).toFloat(),
                speedScale = soseObj.optDouble("speedScale", 1.0).toFloat(),
                maxRangeMeters = soseObj.optDouble("maxRangeMeters", 60.0).toFloat(),
                occlusionEnabled = soseObj.optBoolean("occlusionEnabled", true),
                directionalSensitivity = soseObj.optDouble("directionalSensitivity", 1.0).toFloat(),
                audioAssetId = soseObj.optStringOrNull("audioAssetId")
            )
        } else null
        val colliderObj = item.optJSONObject("collider")
        val collider = colliderObj?.let { c ->
            ColliderComponent(
                shape = ColliderShape.fromWire(c.optStringOrNull("shape")),
                center = parseVec3(c.optJSONArray("center")) ?: Vec3(),
                dimensions = parseVec3(c.optJSONArray("dimensions")) ?: Vec3(1f, 1f, 1f),
                radius = c.optDouble("radius", 0.5).toFloat().coerceIn(0.01f, 1000f),
                height = c.optDouble("height", 1.8).toFloat().coerceIn(0.02f, 1000f),
                enabled = c.optBoolean("enabled", true),
                isTrigger = c.optBoolean("isTrigger", false),
                fitToGeometry = c.optBoolean("fitToGeometry", true),
                convex = c.optBoolean("convex", true),
                friction = c.optDouble("friction", 0.6).toFloat().coerceIn(0f, 1.5f),
                restitution = c.optDouble("restitution", 0.05).toFloat().coerceIn(0f, 1f),
                layer = c.optInt("layer", 1).coerceIn(1, 32),
                collisionMask = c.optInt("collisionMask", -1)
            )
        }
        val bodyObj = item.optJSONObject("physicsBody")
        val physicsBody = bodyObj?.let { b ->
            PhysicsBodyComponent(
                bodyType = PhysicsBodyType.fromWire(b.optStringOrNull("bodyType")),
                mass = b.optDouble("mass", 1.0).toFloat().coerceIn(0.01f, 100000f),
                useGravity = b.optBoolean("useGravity", true),
                linearDamping = b.optDouble("linearDamping", 0.05).toFloat().coerceIn(0f, 10f),
                angularDamping = b.optDouble("angularDamping", 0.05).toFloat().coerceIn(0f, 10f),
                continuousCollision = b.optBoolean("continuousCollision", false),
                freezeRotation = b.optBoolean("freezeRotation", false)
            )
        }
        val cameraObj = item.optJSONObject("camera")
        val camera = cameraObj?.let { c ->
            CameraSettings(
                fieldOfView = c.optDouble("fieldOfView", 60.0).toFloat().coerceIn(20f, 120f),
                nearClip = c.optDouble("nearClip", 0.1).toFloat().coerceIn(0.01f, 10f),
                farClip = c.optDouble("farClip", 1000.0).toFloat().coerceIn(10f, 10000f),
                primary = c.optBoolean("primary", true)
            )
        }

        return SceneObject(
            id = id,
            name = name,
            type = kind,
            position = position,
            rotation = rotation,
            scale = scale,
            color = color,
            visible = visible,
            parentId = item.optStringOrNull("parentId"),
            assetId = item.optStringOrNull("assetId"),
            roughness = roughness,
            metalness = metalness,
            textureAssetId = item.optStringOrNull("textureAssetId"),
            materialColor = materialColor,
            normalMapAssetId = item.optStringOrNull("normalMapAssetId"),
            roughnessMapAssetId = item.optStringOrNull("roughnessMapAssetId"),
            metalnessMapAssetId = item.optStringOrNull("metalnessMapAssetId"),
            aoMapAssetId = item.optStringOrNull("aoMapAssetId"),
            terrainAmplitude = item.optFloatOrNull("terrainAmplitude"),
            terrainFrequency = item.optFloatOrNull("terrainFrequency"),
            terrainSeed = if (item.has("terrainSeed") && !item.isNull("terrainSeed")) item.optInt("terrainSeed") else null,
            lightType = lightType,
            lightIntensity = item.optFloatOrNull("lightIntensity")?.coerceIn(0f, 500f),
            lightDistance = item.optFloatOrNull("lightDistance")?.coerceIn(0f, 500f),
            lightAngle = item.optFloatOrNull("lightAngle")?.coerceIn(5f, 85f),
            attachedScripts = attachedScripts,
            uiKind = item.optStringOrNull("uiKind")?.let { UiComponentKind.fromWire(it) },
            uiLabel = item.optStringOrNull("uiLabel"),
            effectKind = item.optStringOrNull("effectKind")?.let { EffectKind.fromWire(it) },
            effectRate = item.optFloatOrNull("effectRate"),
            effectStrength = item.optFloatOrNull("effectStrength"),
            soseConfig = soseConfig,
            collider = collider,
            physicsBody = physicsBody,
            camera = camera
        )
    }

    private fun parseAssetObject(item: JSONObject): ProjectAsset? {
        val id = item.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val name = item.optString("name").takeIf { it.isNotEmpty() } ?: return null
        val kind = AssetKind.fromWire(item.optString("kind")) ?: return null
        val mimeType = item.optString("mimeType").takeIf { it.isNotEmpty() } ?: return null
        if (!item.has("dataUrl")) return null
        val dataUrl = item.optString("dataUrl")
        val size = item.optLong("size", -1L)
        if (size < 0L) return null
        return ProjectAsset(
            id = id,
            folder = item.optStringOrNull("folder"),
            name = name,
            kind = kind,
            guid = item.optStringOrNull("guid"),
            importer = item.optStringOrNull("importer"),
            importerVersion = if (item.has("importerVersion") && !item.isNull("importerVersion")) item.optInt("importerVersion") else null,
            sourceHash = item.optStringOrNull("sourceHash"),
            mimeType = mimeType,
            dataUrl = dataUrl,
            size = size
        )
    }

    private fun parseRenderSettings(obj: JSONObject?): RenderSettings {
        if (obj == null) return RenderSettings()
        return RenderSettings(
            quality = RenderQuality.fromWire(obj.optStringOrNull("quality")),
            environment = EnvironmentPreset.fromWire(obj.optStringOrNull("environment")),
            exposure = obj.optDouble("exposure", 1.15).toFloat().coerceIn(0.5f, 2.0f),
            shadows = if (obj.has("shadows")) obj.optBoolean("shadows", true) else true,
            timeOfDay = obj.optDouble("timeOfDay", 14.0).toFloat().coerceIn(0f, 24f),
            clouds = if (obj.has("clouds")) obj.optBoolean("clouds", true) else true,
            cloudCoverage = obj.optDouble("cloudCoverage", 0.56).toFloat().coerceIn(0f, 1f),
            cloudDensity = obj.optDouble("cloudDensity", 0.82).toFloat().coerceIn(0f, 2f),
            cloudFormation = CloudFormation.fromWire(obj.optStringOrNull("cloudFormation")),
            windX = obj.optDouble("windX", 0.65).toFloat().coerceIn(-2f, 2f),
            windZ = obj.optDouble("windZ", 0.22).toFloat().coerceIn(-2f, 2f),
            weather = WeatherPreset.fromWire(obj.optStringOrNull("weather")),
            temporalClouds = if (obj.has("temporalClouds")) obj.optBoolean("temporalClouds", true) else true,
            godRays = if (obj.has("godRays")) obj.optBoolean("godRays", true) else true,
            cloudShadows = if (obj.has("cloudShadows")) obj.optBoolean("cloudShadows", true) else true,
            precipitation = obj.optDouble("precipitation", 0.08).toFloat().coerceIn(0f, 1f),
            atmosphereRayleigh = obj.optDouble("atmosphereRayleigh", 1.0).toFloat().coerceIn(0.2f, 2.5f),
            atmosphereMie = obj.optDouble("atmosphereMie", 1.0).toFloat().coerceIn(0.1f, 3.0f),
            targetFps = obj.optInt("targetFps", 60).coerceIn(15, 60),
            maxTextureResolution = obj.optInt("maxTextureResolution", 4096).let { value ->
                listOf(1024, 2048, 4096).minByOrNull { kotlin.math.abs(it - value) } ?: 4096
            },
            optimizeClouds = if (obj.has("optimizeClouds")) obj.optBoolean("optimizeClouds", true) else true
        )
    }

    private fun parseVec3(arr: JSONArray?): Vec3? {
        if (arr == null || arr.length() != 3) return null
        val x = arr.optDouble(0, Double.NaN)
        val y = arr.optDouble(1, Double.NaN)
        val z = arr.optDouble(2, Double.NaN)
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
        return Vec3(x.toFloat(), y.toFloat(), z.toFloat())
    }

    private fun sceneToJson(scene: SceneDocument, includeAssets: Boolean): JSONObject = JSONObject().apply {
        put("format", "rage-scene")
        put("version", 1)
        put("id", scene.id)
        put("name", scene.name)
        put("objects", JSONArray().apply {
            scene.objects.forEach { put(sceneEntityToJson(it)) }
        })
        if (includeAssets && scene.assets != null) {
            put("assets", JSONArray().apply {
                scene.assets.forEach { put(assetToJson(it)) }
            })
        }
    }

    private fun sceneEntityToJson(o: SceneObject): JSONObject = JSONObject().apply {
        put("id", o.id)
        put("name", o.name)
        put("type", o.type.wireName)
        put("position", JSONArray(listOf(o.position.x.toDouble(), o.position.y.toDouble(), o.position.z.toDouble())))
        put("rotation", JSONArray(listOf(o.rotation.x.toDouble(), o.rotation.y.toDouble(), o.rotation.z.toDouble())))
        put("scale", JSONArray(listOf(o.scale.x.toDouble(), o.scale.y.toDouble(), o.scale.z.toDouble())))
        put("color", o.color)
        put("visible", o.visible)
        if (o.parentId != null) put("parentId", o.parentId)
        if (o.assetId != null) put("assetId", o.assetId)
        if (o.roughness != null) put("roughness", o.roughness.toDouble())
        if (o.metalness != null) put("metalness", o.metalness.toDouble())
        if (o.textureAssetId != null) put("textureAssetId", o.textureAssetId)
        if (o.materialColor != null) put("materialColor", o.materialColor)
        if (o.normalMapAssetId != null) put("normalMapAssetId", o.normalMapAssetId)
        if (o.roughnessMapAssetId != null) put("roughnessMapAssetId", o.roughnessMapAssetId)
        if (o.metalnessMapAssetId != null) put("metalnessMapAssetId", o.metalnessMapAssetId)
        if (o.aoMapAssetId != null) put("aoMapAssetId", o.aoMapAssetId)
        if (o.terrainAmplitude != null) put("terrainAmplitude", o.terrainAmplitude.toDouble())
        if (o.terrainFrequency != null) put("terrainFrequency", o.terrainFrequency.toDouble())
        if (o.terrainSeed != null) put("terrainSeed", o.terrainSeed)
        if (o.lightType != null) put("lightType", o.lightType.wireName)
        if (o.lightIntensity != null) put("lightIntensity", o.lightIntensity.toDouble())
        if (o.lightDistance != null) put("lightDistance", o.lightDistance.toDouble())
        if (o.lightAngle != null) put("lightAngle", o.lightAngle.toDouble())
        if (o.attachedScripts.isNotEmpty()) {
            put("attachedScripts", JSONArray().apply {
                o.attachedScripts.forEach { s ->
                    put(JSONObject().apply {
                        put("assetId", s.assetId)
                        put("name", s.name)
                        put("language", s.language)
                        put("enabled", s.enabled)
                    })
                }
            })
        }
        if (o.uiKind != null) put("uiKind", o.uiKind.wireName)
        if (o.uiLabel != null) put("uiLabel", o.uiLabel)
        if (o.effectKind != null) put("effectKind", o.effectKind.wireName)
        if (o.effectRate != null) put("effectRate", o.effectRate.toDouble())
        if (o.effectStrength != null) put("effectStrength", o.effectStrength.toDouble())
        if (o.soseConfig != null) {
            put("soseConfig", JSONObject().apply {
                put("sourceGainDb", o.soseConfig.sourceGainDb.toDouble())
                put("baseFrequencyHz", o.soseConfig.baseFrequencyHz.toDouble())
                put("echoThresholdDb", o.soseConfig.echoThresholdDb.toDouble())
                put("speedScale", o.soseConfig.speedScale.toDouble())
                put("maxRangeMeters", o.soseConfig.maxRangeMeters.toDouble())
                put("occlusionEnabled", o.soseConfig.occlusionEnabled)
                put("directionalSensitivity", o.soseConfig.directionalSensitivity.toDouble())
                if (o.soseConfig.audioAssetId != null) put("audioAssetId", o.soseConfig.audioAssetId)
            })
        }
        if (o.collider != null) {
            put("collider", JSONObject().apply {
                put("shape", o.collider.shape.wireName)
                put("center", JSONArray(listOf(o.collider.center.x.toDouble(), o.collider.center.y.toDouble(), o.collider.center.z.toDouble())))
                put("dimensions", JSONArray(listOf(o.collider.dimensions.x.toDouble(), o.collider.dimensions.y.toDouble(), o.collider.dimensions.z.toDouble())))
                put("radius", o.collider.radius.toDouble())
                put("height", o.collider.height.toDouble())
                put("enabled", o.collider.enabled)
                put("isTrigger", o.collider.isTrigger)
                put("fitToGeometry", o.collider.fitToGeometry)
                put("convex", o.collider.convex)
                put("friction", o.collider.friction.toDouble())
                put("restitution", o.collider.restitution.toDouble())
                put("layer", o.collider.layer)
                put("collisionMask", o.collider.collisionMask)
            })
        }
        if (o.physicsBody != null) {
            put("physicsBody", JSONObject().apply {
                put("bodyType", o.physicsBody.bodyType.wireName)
                put("mass", o.physicsBody.mass.toDouble())
                put("useGravity", o.physicsBody.useGravity)
                put("linearDamping", o.physicsBody.linearDamping.toDouble())
                put("angularDamping", o.physicsBody.angularDamping.toDouble())
                put("continuousCollision", o.physicsBody.continuousCollision)
                put("freezeRotation", o.physicsBody.freezeRotation)
            })
        }
        if (o.camera != null) {
            put("camera", JSONObject().apply {
                put("fieldOfView", o.camera.fieldOfView.toDouble())
                put("nearClip", o.camera.nearClip.toDouble())
                put("farClip", o.camera.farClip.toDouble())
                put("primary", o.camera.primary)
            })
        }
    }

    private fun assetToJson(a: ProjectAsset): JSONObject = JSONObject().apply {
        put("id", a.id)
        if (a.folder != null) put("folder", a.folder)
        put("name", a.name)
        put("kind", a.kind.wireName)
        if (a.guid != null) put("guid", a.guid)
        if (a.importer != null) put("importer", a.importer)
        if (a.importerVersion != null) put("importerVersion", a.importerVersion)
        if (a.sourceHash != null) put("sourceHash", a.sourceHash)
        put("mimeType", a.mimeType)
        put("dataUrl", a.dataUrl)
        put("size", a.size)
    }

    private fun renderSettingsToJson(rs: RenderSettings): JSONObject = JSONObject().apply {
        put("quality", rs.quality.wireName)
        put("environment", rs.environment.wireName)
        put("exposure", rs.exposure.toDouble())
        put("shadows", rs.shadows)
        put("timeOfDay", rs.timeOfDay.toDouble())
        put("clouds", rs.clouds)
        put("cloudCoverage", rs.cloudCoverage.toDouble())
        put("cloudDensity", rs.cloudDensity.toDouble())
        put("cloudFormation", rs.cloudFormation.wireName)
        put("windX", rs.windX.toDouble())
        put("windZ", rs.windZ.toDouble())
        put("weather", rs.weather.wireName)
        put("temporalClouds", rs.temporalClouds)
        put("godRays", rs.godRays)
        put("cloudShadows", rs.cloudShadows)
        put("precipitation", rs.precipitation.toDouble())
        put("atmosphereRayleigh", rs.atmosphereRayleigh.toDouble())
        put("atmosphereMie", rs.atmosphereMie.toDouble())
        put("targetFps", rs.targetFps)
        put("maxTextureResolution", rs.maxTextureResolution)
        put("optimizeClouds", rs.optimizeClouds)
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optFloatOrNull(key: String): Float? {
        if (!has(key) || isNull(key)) return null
        val d = optDouble(key, Double.NaN)
        return if (d.isFinite()) d.toFloat() else null
    }
}
