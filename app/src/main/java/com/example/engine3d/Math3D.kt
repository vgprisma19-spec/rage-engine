package com.example.engine3d

import android.opengl.Matrix
import com.example.model.Vec3
import kotlin.math.*

data class Ray3(val origin: FloatArray, val dir: FloatArray)

object Math3D {

    fun composeMatrix(pos: Vec3, rotDeg: Vec3, scale: Vec3, out: FloatArray = FloatArray(16)): FloatArray {
        val rx = Math.toRadians(rotDeg.x.toDouble()).toFloat()
        val ry = Math.toRadians(rotDeg.y.toDouble()).toFloat()
        val rz = Math.toRadians(rotDeg.z.toDouble()).toFloat()

        val cx = cos(rx); val sx = sin(rx)
        val cy = cos(ry); val sy = sin(ry)
        val cz = cos(rz); val sz = sin(rz)

        // Three.js Euler XYZ order: R = Rx * Ry * Rz
        val m00 = cy * cz
        val m01 = -cy * sz
        val m02 = sy

        val m10 = sx * sy * cz + cx * sz
        val m11 = -sx * sy * sz + cx * cz
        val m12 = -sx * cy

        val m20 = -cx * sy * cz + sx * sz
        val m21 = cx * sy * sz + sx * cz
        val m22 = cx * cy

        // Column-major OpenGL order
        out[0] = m00 * scale.x; out[4] = m01 * scale.y; out[8] = m02 * scale.z; out[12] = pos.x
        out[1] = m10 * scale.x; out[5] = m11 * scale.y; out[9] = m12 * scale.z; out[13] = pos.y
        out[2] = m20 * scale.x; out[6] = m21 * scale.y; out[10] = m22 * scale.z; out[14] = pos.z
        out[3] = 0f;            out[7] = 0f;            out[11] = 0f;            out[15] = 1f
        return out
    }

    fun screenToRay(
        touchX: Float,
        touchY: Float,
        width: Int,
        height: Int,
        viewMatrix: FloatArray,
        projMatrix: FloatArray
    ): Ray3 {
        val nx = (2f * touchX / width.coerceAtLeast(1)) - 1f
        val ny = 1f - (2f * touchY / height.coerceAtLeast(1))

        val vp = FloatArray(16)
        val invVp = FloatArray(16)
        Matrix.multiplyMM(vp, 0, projMatrix, 0, viewMatrix, 0)
        if (!Matrix.invertM(invVp, 0, vp, 0)) {
            return Ray3(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, -1f))
        }

        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invVp, 0, floatArrayOf(nx, ny, -1f, 1f), 0)
        Matrix.multiplyMV(farWorld, 0, invVp, 0, floatArrayOf(nx, ny, 1f, 1f), 0)

        for (i in 0..2) {
            if (abs(nearWorld[3]) > 1e-6f) nearWorld[i] /= nearWorld[3]
            if (abs(farWorld[3]) > 1e-6f) farWorld[i] /= farWorld[3]
        }

        val origin = floatArrayOf(nearWorld[0], nearWorld[1], nearWorld[2])
        val dir = floatArrayOf(
            farWorld[0] - nearWorld[0],
            farWorld[1] - nearWorld[1],
            farWorld[2] - nearWorld[2]
        )
        normalize3(dir)
        return Ray3(origin, dir)
    }

    fun normalize3(v: FloatArray) {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (len > 1e-6f) {
            v[0] /= len
            v[1] /= len
            v[2] /= len
        }
    }

    fun dot3(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    fun cross3(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )

    fun intersectRayAabb(
        ray: Ray3,
        worldMatrix: FloatArray,
        localMin: FloatArray,
        localMax: FloatArray
    ): Float? {
        val inv = FloatArray(16)
        if (!Matrix.invertM(inv, 0, worldMatrix, 0)) return null

        val o4 = FloatArray(4)
        val d4 = FloatArray(4)
        Matrix.multiplyMV(o4, 0, inv, 0, floatArrayOf(ray.origin[0], ray.origin[1], ray.origin[2], 1f), 0)
        Matrix.multiplyMV(d4, 0, inv, 0, floatArrayOf(ray.dir[0], ray.dir[1], ray.dir[2], 0f), 0)

        var tmin = 0f
        var tmax = Float.MAX_VALUE

        for (i in 0..2) {
            if (abs(d4[i]) < 1e-6f) {
                if (o4[i] < localMin[i] || o4[i] > localMax[i]) return null
            } else {
                var t1 = (localMin[i] - o4[i]) / d4[i]
                var t2 = (localMax[i] - o4[i]) / d4[i]
                if (t1 > t2) {
                    val tmp = t1; t1 = t2; t2 = tmp
                }
                tmin = max(tmin, t1)
                tmax = min(tmax, t2)
                if (tmin > tmax) return null
            }
        }
        val hitLocal = floatArrayOf(o4[0] + d4[0] * tmin, o4[1] + d4[1] * tmin, o4[2] + d4[2] * tmin, 1f)
        val hitWorld = FloatArray(4)
        Matrix.multiplyMV(hitWorld, 0, worldMatrix, 0, hitLocal, 0)
        val dx = hitWorld[0] - ray.origin[0]
        val dy = hitWorld[1] - ray.origin[1]
        val dz = hitWorld[2] - ray.origin[2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /**
     * Distance between a ray and a line segment in 3D, plus parameter s along the axis line.
     */
    fun closestAxisParam(ray: Ray3, axisOrigin: FloatArray, axisDir: FloatArray): Pair<Float, Float> {
        val w0 = floatArrayOf(
            ray.origin[0] - axisOrigin[0],
            ray.origin[1] - axisOrigin[1],
            ray.origin[2] - axisOrigin[2]
        )
        val a = dot3(ray.dir, ray.dir)
        val b = dot3(ray.dir, axisDir)
        val c = dot3(axisDir, axisDir)
        val d = dot3(ray.dir, w0)
        val e = dot3(axisDir, w0)
        val denom = a * c - b * b
        val sc: Float
        val tc: Float
        if (denom < 1e-5f) {
            sc = 0f
            tc = if (b > c) d / b else e / c
        } else {
            sc = ((b * e - c * d) / denom).coerceAtLeast(0f)
            tc = (a * e - b * d) / denom
        }
        val pRay = floatArrayOf(
            ray.origin[0] + ray.dir[0] * sc,
            ray.origin[1] + ray.dir[1] * sc,
            ray.origin[2] + ray.dir[2] * sc
        )
        val pAxis = floatArrayOf(
            axisOrigin[0] + axisDir[0] * tc,
            axisOrigin[1] + axisDir[1] * tc,
            axisOrigin[2] + axisDir[2] * tc
        )
        val dx = pRay[0] - pAxis[0]
        val dy = pRay[1] - pAxis[1]
        val dz = pRay[2] - pAxis[2]
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        return tc to dist
    }

    fun parseHexColor(hex: String, fallback: Int = 0xFF83AEB2.toInt()): FloatArray {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLongOrNull(16)?.toInt() ?: (fallback and 0xFFFFFF)
        val r = ((value shr 16) and 0xFF) / 255f
        val g = ((value shr 8) and 0xFF) / 255f
        val b = (value and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }

    fun lerpColor(a: FloatArray, b: FloatArray, t: Float): FloatArray {
        val k = t.coerceIn(0f, 1f)
        return floatArrayOf(
            a[0] + (b[0] - a[0]) * k,
            a[1] + (b[1] - a[1]) * k,
            a[2] + (b[2] - a[2]) * k
        )
    }

    fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
        val c = (1f - abs(2f * l - 1f)) * s
        val hp = (h % 1f + 1f) % 1f * 6f
        val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when {
            hp < 1f -> Triple(c, x, 0f)
            hp < 2f -> Triple(x, c, 0f)
            hp < 3f -> Triple(0f, c, x)
            hp < 4f -> Triple(0f, x, c)
            hp < 5f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c * 0.5f
        return floatArrayOf(r1 + m, g1 + m, b1 + m)
    }
}
