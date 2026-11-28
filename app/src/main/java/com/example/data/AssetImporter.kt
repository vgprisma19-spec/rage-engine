package com.example.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.model.AssetKind
import com.example.model.ProjectAsset
import com.example.model.createId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AssetImportResult(
    val assets: List<ProjectAsset>,
    val models: List<ProjectAsset>,
    val textures: List<ProjectAsset>
)

object AssetImporter {

    private val textureExts = setOf("png", "jpg", "jpeg", "webp", "avif")
    private val scriptExts = setOf("kt", "cs", "gd", "js", "jsx", "ts", "tsx", "mjs", "cjs", "css", "html", "py", "lua", "cpp", "h", "hpp", "glsl", "shader")
    private val audioExts = setOf("wav", "mp3", "ogg", "m4a", "aac", "flac")
    private val effectExts = setOf("ragefx", "particle", "particles")
    private val prefabExts = setOf("rageprefab", "prefab")
    private val sceneExts = setOf("ragescene")
    private val materialExts = setOf("ragemat", "material")

    suspend fun importFromUris(resolver: ContentResolver, uris: List<Uri>): AssetImportResult = withContext(Dispatchers.IO) {
        data class LoadedUri(val name: String, val mimeType: String, val bytes: ByteArray)

        val loaded = uris.map { uri ->
            val name = queryDisplayName(resolver, uri)
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Não foi possível ler $name")
            LoadedUri(name, mime, bytes)
        }

        val byNormalizedName = HashMap<String, LoadedUri>()
        for (item in loaded) {
            byNormalizedName[normalizePath(item.name)] = item
        }

        val newAssets = mutableListOf<ProjectAsset>()
        val models = mutableListOf<ProjectAsset>()
        val textures = mutableListOf<ProjectAsset>()

        for (item in loaded) {
            val ext = item.name.substringAfterLast('.', "").lowercase()
            when {
                ext == "glb" || ext == "gltf" -> {
                    val mimeType = if (ext == "glb") "model/gltf-binary" else "model/gltf+json"
                    val dataUrl = if (ext == "gltf") {
                        val json = JSONObject(item.bytes.toString(Charsets.UTF_8))
                        val buffers = json.optJSONArray("buffers")
                        if (buffers != null) {
                            for (i in 0 until buffers.length()) {
                                val buf = buffers.optJSONObject(i) ?: continue
                                val depUri = buf.optString("uri")
                                if (depUri.isNotEmpty() && !isExternalOrDataUri(depUri)) {
                                    val candidate = resolveDependency(depUri, byNormalizedName)
                                        ?: error("O arquivo dependente \"$depUri\" não foi selecionado junto com ${item.name}.")
                                    buf.put("uri", toDataUrl(candidate.mimeType, candidate.bytes))
                                }
                            }
                        }
                        val images = json.optJSONArray("images")
                        if (images != null) {
                            for (i in 0 until images.length()) {
                                val img = images.optJSONObject(i) ?: continue
                                val depUri = img.optString("uri")
                                if (depUri.isNotEmpty() && !isExternalOrDataUri(depUri)) {
                                    val candidate = resolveDependency(depUri, byNormalizedName)
                                        ?: error("O arquivo dependente \"$depUri\" não foi selecionado junto com ${item.name}.")
                                    img.put("uri", toDataUrl(guessMime(candidate.name, candidate.mimeType), candidate.bytes))
                                }
                            }
                        }
                        val rewritten = json.toString().toByteArray(Charsets.UTF_8)
                        toDataUrl("application/json", rewritten)
                    } else {
                        toDataUrl(mimeType, item.bytes)
                    }

                    val asset = ProjectAsset(
                        id = createId("asset"),
                        guid = createId("guid"),
                        importer = "gltf",
                        importerVersion = 1,
                        name = item.name,
                        folder = "Models",
                        kind = AssetKind.MODEL,
                        mimeType = mimeType,
                        dataUrl = dataUrl,
                        size = item.bytes.size.toLong()
                    )
                    newAssets.add(asset)
                    models.add(asset)
                }
                ext in textureExts -> {
                    val mime = guessMime(item.name, item.mimeType)
                    val asset = ProjectAsset(
                        id = createId("asset"),
                        guid = createId("guid"),
                        importer = "image",
                        importerVersion = 1,
                        name = item.name,
                        folder = "Textures",
                        kind = AssetKind.TEXTURE,
                        mimeType = mime,
                        dataUrl = toDataUrl(mime, item.bytes),
                        size = item.bytes.size.toLong()
                    )
                    newAssets.add(asset)
                    textures.add(asset)
                }
                ext != "bin" -> {
                    val kind = when (ext) {
                        in scriptExts -> AssetKind.SCRIPT
                        in audioExts -> AssetKind.AUDIO
                        in effectExts -> AssetKind.EFFECT
                        in prefabExts -> AssetKind.PREFAB
                        in sceneExts -> AssetKind.SCENE
                        in materialExts -> AssetKind.MATERIAL
                        else -> AssetKind.OTHER
                    }
                    val folder = when (kind) {
                        AssetKind.SCRIPT -> "Scripts"
                        AssetKind.AUDIO -> "Audio"
                        AssetKind.EFFECT -> "Effects"
                        AssetKind.PREFAB -> "Prefabs"
                        AssetKind.SCENE -> "Scenes"
                        AssetKind.MATERIAL -> "Materials"
                        else -> "Other"
                    }
                    val asset = ProjectAsset(
                        id = createId("asset"),
                        guid = createId("guid"),
                        importer = kind.wireName,
                        importerVersion = 1,
                        name = item.name,
                        folder = folder,
                        kind = kind,
                        mimeType = item.mimeType,
                        dataUrl = toDataUrl(item.mimeType, item.bytes),
                        size = item.bytes.size.toLong()
                    )
                    newAssets.add(asset)
                }
            }
        }

        AssetImportResult(newAssets, models, textures)
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "asset"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "asset"
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').removePrefix("./").lowercase()

    private fun isExternalOrDataUri(uri: String): Boolean =
        uri.startsWith("data:", ignoreCase = true) ||
            uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true) ||
            uri.startsWith("blob:", ignoreCase = true)

    private fun <T> resolveDependency(uri: String, map: Map<String, T>): T? {
        val cleaned = normalizePath(uri.substringBefore('?').substringBefore('#'))
        val base = cleaned.substringAfterLast('/')
        return map[cleaned] ?: map[base]
    }

    private fun guessMime(name: String, fallback: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "avif" -> "image/avif"
            "bin" -> "application/octet-stream"
            else -> fallback
        }
    }

    private fun toDataUrl(mimeType: String, bytes: ByteArray): String {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:$mimeType;base64,$b64"
    }

    fun decodeDataUrl(dataUrl: String): ByteArray? {
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        val header = dataUrl.substring(0, comma)
        val payload = dataUrl.substring(comma + 1)
        return if (header.contains(";base64", ignoreCase = true)) {
            runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
        } else {
            runCatching { java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8) }.getOrNull()
        }
    }
}
