package com.example.engine3d

import android.opengl.Matrix
import com.example.data.AssetImporter
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

data class GltfPrimitiveData(
    val mesh: RawMesh,
    val baseColorFactor: FloatArray = floatArrayOf(1f, 1f, 1f, 1f),
    val metallicFactor: Float = 1f,
    val roughnessFactor: Float = 1f,
    val baseColorImageBytes: ByteArray? = null
)

object GltfParser {

    fun parseModelAsset(mimeType: String, dataUrl: String): List<GltfPrimitiveData> {
        val rawBytes = AssetImporter.decodeDataUrl(dataUrl) ?: return emptyList()
        return if (mimeType == "model/gltf-binary" || isGlbHeader(rawBytes)) {
            parseGlb(rawBytes)
        } else {
            val json = runCatching { JSONObject(rawBytes.toString(Charsets.UTF_8)) }.getOrNull() ?: return emptyList()
            parseGltfJson(json, null)
        }
    }

    private fun isGlbHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val bb = ByteBuffer.wrap(bytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
        return bb.int == 0x46546C67 // "glTF"
    }

    private fun parseGlb(bytes: ByteArray): List<GltfPrimitiveData> {
        if (bytes.size < 12) return emptyList()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        val version = bb.int
        val totalLen = bb.int
        if (magic != 0x46546C67 || version != 2 || totalLen > bytes.size) return emptyList()

        var jsonText: String? = null
        var binChunk: ByteArray? = null
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkLen = bb.getInt(offset)
            val chunkType = bb.getInt(offset + 4)
            offset += 8
            if (offset + chunkLen > bytes.size) break
            when (chunkType) {
                0x4E4F534A -> jsonText = String(bytes, offset, chunkLen, Charsets.UTF_8)
                0x004E4942 -> binChunk = bytes.copyOfRange(offset, offset + chunkLen)
            }
            offset += chunkLen
        }
        val json = jsonText?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyList()
        return parseGltfJson(json, binChunk)
    }

    private fun parseGltfJson(json: JSONObject, glbBin: ByteArray?): List<GltfPrimitiveData> {
        val buffersArr = json.optJSONArray("buffers") ?: return emptyList()
        val buffers = ArrayList<ByteArray>(buffersArr.length())
        for (i in 0 until buffersArr.length()) {
            val bObj = buffersArr.optJSONObject(i) ?: continue
            val uri = bObj.optString("uri")
            val data = when {
                uri.isEmpty() && i == 0 && glbBin != null -> glbBin
                uri.startsWith("data:", ignoreCase = true) -> AssetImporter.decodeDataUrl(uri)
                else -> null
            } ?: ByteArray(0)
            buffers.add(data)
        }

        val bufferViews = json.optJSONArray("bufferViews")
        val accessors = json.optJSONArray("accessors")
        val meshes = json.optJSONArray("meshes") ?: return emptyList()
        val materials = json.optJSONArray("materials")
        val textures = json.optJSONArray("textures")
        val images = json.optJSONArray("images")
        val nodes = json.optJSONArray("nodes")

        fun extractBufferViewBytes(viewIndex: Int): ByteArray? {
            val view = bufferViews?.optJSONObject(viewIndex) ?: return null
            val bufIdx = view.optInt("buffer", 0)
            val buf = buffers.getOrNull(bufIdx) ?: return null
            val byteOffset = view.optInt("byteOffset", 0)
            val byteLength = view.optInt("byteLength", 0)
            if (byteOffset < 0 || byteOffset + byteLength > buf.size) return null
            return buf.copyOfRange(byteOffset, byteOffset + byteLength)
        }

        fun extractImageBytes(texIndex: Int): ByteArray? {
            if (texIndex < 0) return null
            val tex = textures?.optJSONObject(texIndex) ?: return null
            val srcIdx = tex.optInt("source", -1)
            val img = images?.optJSONObject(srcIdx) ?: return null
            val uri = img.optString("uri")
            if (uri.startsWith("data:", ignoreCase = true)) {
                return AssetImporter.decodeDataUrl(uri)
            }
            val viewIdx = img.optInt("bufferView", -1)
            if (viewIdx >= 0) return extractBufferViewBytes(viewIdx)
            return null
        }

        fun readFloatAccessor(accIndex: Int, expectedComps: Int): FloatArray? {
            val acc = accessors?.optJSONObject(accIndex) ?: return null
            val viewIdx = acc.optInt("bufferView", -1)
            if (viewIdx < 0) return null
            val view = bufferViews?.optJSONObject(viewIdx) ?: return null
            val buf = buffers.getOrNull(view.optInt("buffer", 0)) ?: return null
            val compType = acc.optInt("componentType", 5126)
            if (compType != 5126) return null // FLOAT
            val count = acc.optInt("count", 0)
            val typeStr = acc.optString("type")
            val comps = when (typeStr) {
                "SCALAR" -> 1
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                else -> expectedComps
            }
            val baseOffset = view.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val stride = max(view.optInt("byteStride", 0), comps * 4)
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            val out = FloatArray(count * expectedComps)
            val copyComps = min(comps, expectedComps)
            for (i in 0 until count) {
                val off = baseOffset + i * stride
                if (off + comps * 4 > buf.size) break
                for (c in 0 until copyComps) {
                    out[i * expectedComps + c] = bb.getFloat(off + c * 4)
                }
            }
            return out
        }

        fun readIndexAccessor(accIndex: Int, vertexCount: Int): IntArray {
            if (accIndex < 0) return IntArray(vertexCount) { it }
            val acc = accessors?.optJSONObject(accIndex) ?: return IntArray(vertexCount) { it }
            val viewIdx = acc.optInt("bufferView", -1)
            if (viewIdx < 0) return IntArray(vertexCount) { it }
            val view = bufferViews?.optJSONObject(viewIdx) ?: return IntArray(vertexCount) { it }
            val buf = buffers.getOrNull(view.optInt("buffer", 0)) ?: return IntArray(vertexCount) { it }
            val compType = acc.optInt("componentType", 5123)
            val count = acc.optInt("count", 0)
            val baseOffset = view.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            val out = IntArray(count)
            when (compType) {
                5121 -> { // UNSIGNED_BYTE
                    val stride = max(view.optInt("byteStride", 0), 1)
                    for (i in 0 until count) {
                        val off = baseOffset + i * stride
                        if (off < buf.size) out[i] = buf[off].toInt() and 0xFF
                    }
                }
                5123 -> { // UNSIGNED_SHORT
                    val stride = max(view.optInt("byteStride", 0), 2)
                    for (i in 0 until count) {
                        val off = baseOffset + i * stride
                        if (off + 2 <= buf.size) out[i] = bb.getShort(off).toInt() and 0xFFFF
                    }
                }
                5125 -> { // UNSIGNED_INT
                    val stride = max(view.optInt("byteStride", 0), 4)
                    for (i in 0 until count) {
                        val off = baseOffset + i * stride
                        if (off + 4 <= buf.size) out[i] = bb.getInt(off)
                    }
                }
            }
            return out
        }

        // Compute world matrices for mesh-bearing nodes
        val meshTransforms = HashMap<Int, FloatArray>()
        if (nodes != null) {
            val localMats = Array(nodes.length()) { idx -> nodeLocalMatrix(nodes.optJSONObject(idx)) }
            val worldMats = Array(nodes.length()) { FloatArray(16).apply { Matrix.setIdentityM(this, 0) } }
            val visited = BooleanArray(nodes.length())

            fun traverse(nodeIdx: Int, parentWorld: FloatArray) {
                if (nodeIdx !in 0 until nodes.length() || visited[nodeIdx]) return
                visited[nodeIdx] = true
                Matrix.multiplyMM(worldMats[nodeIdx], 0, parentWorld, 0, localMats[nodeIdx], 0)
                val nodeObj = nodes.optJSONObject(nodeIdx)
                val meshIdx = nodeObj?.optInt("mesh", -1) ?: -1
                if (meshIdx >= 0 && !meshTransforms.containsKey(meshIdx)) {
                    meshTransforms[meshIdx] = worldMats[nodeIdx].copyOf()
                }
                val children = nodeObj?.optJSONArray("children")
                if (children != null) {
                    for (c in 0 until children.length()) {
                        traverse(children.optInt(c, -1), worldMats[nodeIdx])
                    }
                }
            }
            val scenes = json.optJSONArray("scenes")
            val activeSceneIdx = json.optInt("scene", 0)
            val rootNodes = scenes?.optJSONObject(activeSceneIdx)?.optJSONArray("nodes")
            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            if (rootNodes != null) {
                for (i in 0 until rootNodes.length()) traverse(rootNodes.optInt(i, -1), identity)
            } else {
                for (i in 0 until nodes.length()) traverse(i, identity)
            }
        }

        val result = mutableListOf<GltfPrimitiveData>()
        for (mIdx in 0 until meshes.length()) {
            val meshObj = meshes.optJSONObject(mIdx) ?: continue
            val primitives = meshObj.optJSONArray("primitives") ?: continue
            val nodeMatrix = meshTransforms[mIdx]

            for (pIdx in 0 until primitives.length()) {
                val prim = primitives.optJSONObject(pIdx) ?: continue
                val mode = prim.optInt("mode", 4)
                if (mode != 4) continue // TRIANGLES only
                val attrs = prim.optJSONObject("attributes") ?: continue
                val posIdx = attrs.optInt("POSITION", -1)
                if (posIdx < 0) continue
                val rawPos = readFloatAccessor(posIdx, 3) ?: continue
                val vertCount = rawPos.size / 3
                val rawNorm = attrs.optInt("NORMAL", -1).let {
                    if (it >= 0) readFloatAccessor(it, 3) else null
                } ?: FloatArray(vertCount * 3).apply {
                    for (k in indices step 3) this[k + 1] = 1f
                }
                val rawUv = attrs.optInt("TEXCOORD_0", -1).let {
                    if (it >= 0) readFloatAccessor(it, 2) else null
                } ?: FloatArray(vertCount * 2)
                val indices = readIndexAccessor(prim.optInt("indices", -1), vertCount)

                // Bake node transform into vertex positions & normals if present
                val finalPos = FloatArray(rawPos.size)
                val finalNorm = FloatArray(rawNorm.size)
                if (nodeMatrix != null) {
                    val tmpP = FloatArray(4)
                    val tmpN = FloatArray(4)
                    for (v in 0 until vertCount) {
                        val vo = v * 3
                        Matrix.multiplyMV(tmpP, 0, nodeMatrix, 0, floatArrayOf(rawPos[vo], rawPos[vo + 1], rawPos[vo + 2], 1f), 0)
                        finalPos[vo] = tmpP[0]; finalPos[vo + 1] = tmpP[1]; finalPos[vo + 2] = tmpP[2]
                        Matrix.multiplyMV(tmpN, 0, nodeMatrix, 0, floatArrayOf(rawNorm[vo], rawNorm[vo + 1], rawNorm[vo + 2], 0f), 0)
                        val nVec = floatArrayOf(tmpN[0], tmpN[1], tmpN[2])
                        Math3D.normalize3(nVec)
                        finalNorm[vo] = nVec[0]; finalNorm[vo + 1] = nVec[1]; finalNorm[vo + 2] = nVec[2]
                    }
                } else {
                    rawPos.copyInto(finalPos)
                    rawNorm.copyInto(finalNorm)
                }

                val (minB, maxB) = MeshBuilders.computeBounds(finalPos)
                val matIdx = prim.optInt("material", -1)
                val matObj = if (matIdx >= 0) materials?.optJSONObject(matIdx) else null
                val pbr = matObj?.optJSONObject("pbrMetallicRoughness")
                val baseFactorArr = pbr?.optJSONArray("baseColorFactor")
                val baseColorFactor = if (baseFactorArr != null && baseFactorArr.length() == 4) {
                    floatArrayOf(
                        baseFactorArr.optDouble(0, 1.0).toFloat(),
                        baseFactorArr.optDouble(1, 1.0).toFloat(),
                        baseFactorArr.optDouble(2, 1.0).toFloat(),
                        baseFactorArr.optDouble(3, 1.0).toFloat()
                    )
                } else floatArrayOf(1f, 1f, 1f, 1f)
                val metallicFactor = pbr?.optDouble("metallicFactor", 1.0)?.toFloat() ?: 1f
                val roughnessFactor = pbr?.optDouble("roughnessFactor", 1.0)?.toFloat() ?: 1f
                val baseColorTexIdx = pbr?.optJSONObject("baseColorTexture")?.optInt("index", -1) ?: -1
                val imgBytes = extractImageBytes(baseColorTexIdx)

                result.add(
                    GltfPrimitiveData(
                        mesh = RawMesh(finalPos, finalNorm, rawUv, indices, minB, maxB),
                        baseColorFactor = baseColorFactor,
                        metallicFactor = metallicFactor,
                        roughnessFactor = roughnessFactor,
                        baseColorImageBytes = imgBytes
                    )
                )
            }
        }
        return result
    }

    private fun nodeLocalMatrix(node: JSONObject?): FloatArray {
        val mat = FloatArray(16)
        Matrix.setIdentityM(mat, 0)
        if (node == null) return mat
        val mArr: JSONArray? = node.optJSONArray("matrix")
        if (mArr != null && mArr.length() == 16) {
            for (i in 0..15) mat[i] = mArr.optDouble(i, 0.0).toFloat()
            return mat
        }
        val tArr = node.optJSONArray("translation")
        val rArr = node.optJSONArray("rotation")
        val sArr = node.optJSONArray("scale")

        val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
        val sx = sArr?.optDouble(0, 1.0)?.toFloat() ?: 1f
        val sy = sArr?.optDouble(1, 1.0)?.toFloat() ?: 1f
        val sz = sArr?.optDouble(2, 1.0)?.toFloat() ?: 1f

        val qx = rArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val qy = rArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val qz = rArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
        val qw = rArr?.optDouble(3, 1.0)?.toFloat() ?: 1f

        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        mat[0] = (1f - 2f * (yy + zz)) * sx
        mat[1] = (2f * (xy + wz)) * sx
        mat[2] = (2f * (xz - wy)) * sx
        mat[3] = 0f

        mat[4] = (2f * (xy - wz)) * sy
        mat[5] = (1f - 2f * (xx + zz)) * sy
        mat[6] = (2f * (yz + wx)) * sy
        mat[7] = 0f

        mat[8] = (2f * (xz + wy)) * sz
        mat[9] = (2f * (yz - wx)) * sz
        mat[10] = (1f - 2f * (xx + yy)) * sz
        mat[11] = 0f

        mat[12] = tx; mat[13] = ty; mat[14] = tz; mat[15] = 1f
        return mat
    }
}
