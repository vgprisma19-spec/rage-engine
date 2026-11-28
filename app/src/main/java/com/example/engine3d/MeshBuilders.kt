package com.example.engine3d

import kotlin.math.*

data class RawMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    val indices: IntArray,
    val minBounds: FloatArray,
    val maxBounds: FloatArray
)

object MeshBuilders {

    fun computeBounds(positions: FloatArray): Pair<FloatArray, FloatArray> {
        if (positions.isEmpty()) {
            return floatArrayOf(-0.5f, -0.5f, -0.5f) to floatArrayOf(0.5f, 0.5f, 0.5f)
        }
        val minB = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        val maxB = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        var i = 0
        while (i + 2 < positions.size) {
            minB[0] = min(minB[0], positions[i])
            minB[1] = min(minB[1], positions[i + 1])
            minB[2] = min(minB[2], positions[i + 2])
            maxB[0] = max(maxB[0], positions[i])
            maxB[1] = max(maxB[1], positions[i + 1])
            maxB[2] = max(maxB[2], positions[i + 2])
            i += 3
        }
        return minB to maxB
    }

    fun buildCube(): RawMesh {
        val p = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
            // Back (-Z)
             0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,
            // Top (+Y)
            -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,
            // Right (+X)
             0.5f, -0.5f,  0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f
        )
        val n = floatArrayOf(
             0f,  0f,  1f,  0f,  0f,  1f,  0f,  0f,  1f,  0f,  0f,  1f,
             0f,  0f, -1f,  0f,  0f, -1f,  0f,  0f, -1f,  0f,  0f, -1f,
             0f,  1f,  0f,  0f,  1f,  0f,  0f,  1f,  0f,  0f,  1f,  0f,
             0f, -1f,  0f,  0f, -1f,  0f,  0f, -1f,  0f,  0f, -1f,  0f,
             1f,  0f,  0f,  1f,  0f,  0f,  1f,  0f,  0f,  1f,  0f,  0f,
            -1f,  0f,  0f, -1f,  0f,  0f, -1f,  0f,  0f, -1f,  0f,  0f
        )
        val uv = FloatArray(24 * 2)
        for (f in 0 until 6) {
            val o = f * 8
            uv[o] = 0f; uv[o + 1] = 0f
            uv[o + 2] = 1f; uv[o + 3] = 0f
            uv[o + 4] = 1f; uv[o + 5] = 1f
            uv[o + 6] = 0f; uv[o + 7] = 1f
        }
        val idx = IntArray(36)
        for (f in 0 until 6) {
            val v = f * 4
            val o = f * 6
            idx[o] = v; idx[o + 1] = v + 1; idx[o + 2] = v + 2
            idx[o + 3] = v; idx[o + 4] = v + 2; idx[o + 5] = v + 3
        }
        return RawMesh(p, n, uv, idx, floatArrayOf(-0.5f, -0.5f, -0.5f), floatArrayOf(0.5f, 0.5f, 0.5f))
    }

    fun buildPlane(): RawMesh {
        val p = floatArrayOf(
            -0.5f, 0f,  0.5f,
             0.5f, 0f,  0.5f,
             0.5f, 0f, -0.5f,
            -0.5f, 0f, -0.5f
        )
        val n = floatArrayOf(
            0f, 1f, 0f,
            0f, 1f, 0f,
            0f, 1f, 0f,
            0f, 1f, 0f
        )
        val uv = floatArrayOf(
            0f, 0f,
            1f, 0f,
            1f, 1f,
            0f, 1f
        )
        val idx = intArrayOf(0, 1, 2, 0, 2, 3)
        return RawMesh(p, n, uv, idx, floatArrayOf(-0.5f, -0.05f, -0.5f), floatArrayOf(0.5f, 0.05f, 0.5f))
    }

    fun buildSphere(radius: Float = 0.5f, widthSegments: Int = 32, heightSegments: Int = 20): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()

        for (y in 0..heightSegments) {
            val v = y.toFloat() / heightSegments
            val phi = v * PI.toFloat()
            for (x in 0..widthSegments) {
                val u = x.toFloat() / widthSegments
                val theta = u * 2f * PI.toFloat()
                val nx = -cos(theta) * sin(phi)
                val ny = cos(phi)
                val nz = sin(theta) * sin(phi)
                pos.add(nx * radius); pos.add(ny * radius); pos.add(nz * radius)
                norm.add(nx); norm.add(ny); norm.add(nz)
                uv.add(u); uv.add(1f - v)
            }
        }
        val stride = widthSegments + 1
        for (y in 0 until heightSegments) {
            for (x in 0 until widthSegments) {
                val a = y * stride + x
                val b = a + stride
                val c = b + 1
                val d = a + 1
                if (y != 0) {
                    idx.add(a); idx.add(b); idx.add(d)
                }
                if (y != heightSegments - 1) {
                    idx.add(b); idx.add(c); idx.add(d)
                }
            }
        }
        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, -radius, -radius),
            floatArrayOf(radius, radius, radius)
        )
    }

    fun buildCylinder(radius: Float = 0.5f, height: Float = 1f, radialSegments: Int = 24): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        val halfH = height * 0.5f

        // Side vertices
        for (y in 0..1) {
            val vy = if (y == 0) halfH else -halfH
            val v = if (y == 0) 1f else 0f
            for (x in 0..radialSegments) {
                val u = x.toFloat() / radialSegments
                val theta = u * 2f * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)
                pos.add(radius * sinT); pos.add(vy); pos.add(radius * cosT)
                norm.add(sinT); norm.add(0f); norm.add(cosT)
                uv.add(u); uv.add(v)
            }
        }
        val stride = radialSegments + 1
        for (x in 0 until radialSegments) {
            val a = x
            val b = x + stride
            val c = b + 1
            val d = a + 1
            idx.add(a); idx.add(b); idx.add(d)
            idx.add(b); idx.add(c); idx.add(d)
        }

        // Top & bottom caps
        fun addCap(top: Boolean) {
            val y = if (top) halfH else -halfH
            val ny = if (top) 1f else -1f
            val centerIdx = pos.size / 3
            pos.add(0f); pos.add(y); pos.add(0f)
            norm.add(0f); norm.add(ny); norm.add(0f)
            uv.add(0.5f); uv.add(0.5f)
            val startRing = pos.size / 3
            for (x in 0..radialSegments) {
                val u = x.toFloat() / radialSegments
                val theta = u * 2f * PI.toFloat()
                val sinT = sin(theta)
                val cosT = cos(theta)
                pos.add(radius * sinT); pos.add(y); pos.add(radius * cosT)
                norm.add(0f); norm.add(ny); norm.add(0f)
                uv.add(sinT * 0.5f + 0.5f); uv.add(cosT * 0.5f + 0.5f)
            }
            for (x in 0 until radialSegments) {
                if (top) {
                    idx.add(centerIdx); idx.add(startRing + x); idx.add(startRing + x + 1)
                } else {
                    idx.add(centerIdx); idx.add(startRing + x + 1); idx.add(startRing + x)
                }
            }
        }
        addCap(true)
        addCap(false)

        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, -halfH, -radius),
            floatArrayOf(radius, halfH, radius)
        )
    }

    fun buildCapsule(radius: Float = 0.28f, length: Float = 0.9f, segments: Int = 16): RawMesh {
        val totalHeight = length + radius * 2f
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        val rings = 16
        val halfLen = length * 0.5f

        for (r in 0..rings) {
            val v = r.toFloat() / rings
            val phi = v * PI.toFloat()
            val ringY = cos(phi) * radius + (if (r <= rings / 2) halfLen else -halfLen)
            val ringR = sin(phi) * radius
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val theta = u * 2f * PI.toFloat()
                val nx = sin(phi) * cos(theta)
                val ny = cos(phi)
                val nz = sin(phi) * sin(theta)
                pos.add(ringR * cos(theta))
                pos.add(ringY)
                pos.add(ringR * sin(theta))
                norm.add(nx); norm.add(ny); norm.add(nz)
                uv.add(u); uv.add(1f - v)
            }
        }
        val stride = segments + 1
        for (r in 0 until rings) {
            for (s in 0 until segments) {
                val a = r * stride + s
                val b = a + stride
                val c = b + 1
                val d = a + 1
                idx.add(a); idx.add(b); idx.add(d)
                idx.add(b); idx.add(c); idx.add(d)
            }
        }
        val hh = totalHeight * 0.5f
        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, -hh, -radius),
            floatArrayOf(radius, hh, radius)
        )
    }

    fun buildCone(radius: Float = 0.5f, height: Float = 1f, radialSegments: Int = 24): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        val halfH = height * 0.5f
        val slopeY = radius / height

        // Side cone surface
        for (i in 0..radialSegments) {
            val u = i.toFloat() / radialSegments
            val theta = u * 2f * PI.toFloat()
            val cosT = cos(theta)
            val sinT = sin(theta)
            val nLen = sqrt(cosT * cosT + slopeY * slopeY + sinT * sinT).coerceAtLeast(1e-5f)
            val nx = cosT / nLen
            val ny = slopeY / nLen
            val nz = sinT / nLen

            // Apex vertex
            pos.add(0f); pos.add(halfH); pos.add(0f)
            norm.add(nx); norm.add(ny); norm.add(nz)
            uv.add(u); uv.add(1f)

            // Base ring vertex
            pos.add(radius * cosT); pos.add(-halfH); pos.add(radius * sinT)
            norm.add(nx); norm.add(ny); norm.add(nz)
            uv.add(u); uv.add(0f)
        }
        for (i in 0 until radialSegments) {
            val a = i * 2
            val b = a + 1
            val c = a + 3
            idx.add(a); idx.add(c); idx.add(b)
        }

        // Bottom cap
        val centerIdx = pos.size / 3
        pos.add(0f); pos.add(-halfH); pos.add(0f)
        norm.add(0f); norm.add(-1f); norm.add(0f)
        uv.add(0.5f); uv.add(0.5f)
        val ringStart = pos.size / 3
        for (i in 0..radialSegments) {
            val u = i.toFloat() / radialSegments
            val theta = u * 2f * PI.toFloat()
            val cosT = cos(theta)
            val sinT = sin(theta)
            pos.add(radius * cosT); pos.add(-halfH); pos.add(radius * sinT)
            norm.add(0f); norm.add(-1f); norm.add(0f)
            uv.add(cosT * 0.5f + 0.5f); uv.add(sinT * 0.5f + 0.5f)
        }
        for (i in 0 until radialSegments) {
            idx.add(centerIdx); idx.add(ringStart + i); idx.add(ringStart + i + 1)
        }

        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, -halfH, -radius),
            floatArrayOf(radius, halfH, radius)
        )
    }

    fun buildCircle(radius: Float = 0.5f, segments: Int = 32): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()

        // Double-sided disc in XZ plane so visible from above and below
        fun addFace(up: Boolean) {
            val ny = if (up) 1f else -1f
            val center = pos.size / 3
            pos.add(0f); pos.add(0f); pos.add(0f)
            norm.add(0f); norm.add(ny); norm.add(0f)
            uv.add(0.5f); uv.add(0.5f)
            val start = pos.size / 3
            for (i in 0..segments) {
                val theta = (i.toFloat() / segments) * 2f * PI.toFloat()
                val cx = cos(theta)
                val sz = sin(theta)
                pos.add(radius * cx); pos.add(0f); pos.add(radius * sz)
                norm.add(0f); norm.add(ny); norm.add(0f)
                uv.add(cx * 0.5f + 0.5f); uv.add(sz * 0.5f + 0.5f)
            }
            for (i in 0 until segments) {
                if (up) {
                    idx.add(center); idx.add(start + i + 1); idx.add(start + i)
                } else {
                    idx.add(center); idx.add(start + i); idx.add(start + i + 1)
                }
            }
        }
        addFace(true)
        addFace(false)

        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, -0.04f, -radius),
            floatArrayOf(radius, 0.04f, radius)
        )
    }

    fun buildTorus(majorRadius: Float = 0.38f, minorRadius: Float = 0.14f, radialSegments: Int = 18, tubularSegments: Int = 32): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()

        for (j in 0..radialSegments) {
            val v = j.toFloat() / radialSegments
            val phi = v * 2f * PI.toFloat()
            val cosPhi = cos(phi)
            val sinPhi = sin(phi)
            for (i in 0..tubularSegments) {
                val u = i.toFloat() / tubularSegments
                val theta = u * 2f * PI.toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)

                val x = (majorRadius + minorRadius * cosPhi) * cosT
                val y = minorRadius * sinPhi
                val z = (majorRadius + minorRadius * cosPhi) * sinT

                val nx = cosPhi * cosT
                val ny = sinPhi
                val nz = cosPhi * sinT

                pos.add(x); pos.add(y); pos.add(z)
                norm.add(nx); norm.add(ny); norm.add(nz)
                uv.add(u); uv.add(v)
            }
        }

        val stride = tubularSegments + 1
        for (j in 0 until radialSegments) {
            for (i in 0 until tubularSegments) {
                val a = j * stride + i
                val b = (j + 1) * stride + i
                val c = b + 1
                val d = a + 1
                idx.add(a); idx.add(b); idx.add(d)
                idx.add(b); idx.add(c); idx.add(d)
            }
        }
        val ext = majorRadius + minorRadius
        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-ext, -minorRadius, -ext),
            floatArrayOf(ext, minorRadius, ext)
        )
    }

    fun buildHalfCapsule(radius: Float = 0.32f, cylinderHeight: Float = 0.45f, segments: Int = 20): RawMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val uv = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        val hemiRings = 10
        val halfTotal = (cylinderHeight + radius) * 0.5f
        val baseY = -halfTotal
        val cylTopY = baseY + cylinderHeight

        // Dome rings from apex (phi = 0) to equator (phi = PI/2)
        for (r in 0..hemiRings) {
            val v = r.toFloat() / hemiRings
            val phi = v * (PI.toFloat() * 0.5f)
            val ringY = cylTopY + cos(phi) * radius
            val ringR = sin(phi) * radius
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val theta = u * 2f * PI.toFloat()
                val nx = sin(phi) * cos(theta)
                val ny = cos(phi)
                val nz = sin(phi) * sin(theta)
                pos.add(ringR * cos(theta)); pos.add(ringY); pos.add(ringR * sin(theta))
                norm.add(nx); norm.add(ny); norm.add(nz)
                uv.add(u); uv.add(1f - v * 0.5f)
            }
        }
        // Bottom cylinder ring at baseY
        for (s in 0..segments) {
            val u = s.toFloat() / segments
            val theta = u * 2f * PI.toFloat()
            val cx = cos(theta)
            val sz = sin(theta)
            pos.add(radius * cx); pos.add(baseY); pos.add(radius * sz)
            norm.add(cx); norm.add(0f); norm.add(sz)
            uv.add(u); uv.add(0f)
        }

        val stride = segments + 1
        val totalRings = hemiRings + 1
        for (r in 0 until totalRings) {
            for (s in 0 until segments) {
                val a = r * stride + s
                val b = a + stride
                val c = b + 1
                val d = a + 1
                idx.add(a); idx.add(b); idx.add(d)
                idx.add(b); idx.add(c); idx.add(d)
            }
        }

        // Flat bottom cap
        val centerIdx = pos.size / 3
        pos.add(0f); pos.add(baseY); pos.add(0f)
        norm.add(0f); norm.add(-1f); norm.add(0f)
        uv.add(0.5f); uv.add(0.5f)
        val capStart = pos.size / 3
        for (s in 0..segments) {
            val theta = (s.toFloat() / segments) * 2f * PI.toFloat()
            val cx = cos(theta)
            val sz = sin(theta)
            pos.add(radius * cx); pos.add(baseY); pos.add(radius * sz)
            norm.add(0f); norm.add(-1f); norm.add(0f)
            uv.add(cx * 0.5f + 0.5f); uv.add(sz * 0.5f + 0.5f)
        }
        for (s in 0 until segments) {
            idx.add(centerIdx); idx.add(capStart + s); idx.add(capStart + s + 1)
        }

        return RawMesh(
            pos.toFloatArray(),
            norm.toFloatArray(),
            uv.toFloatArray(),
            idx.toIntArray(),
            floatArrayOf(-radius, baseY, -radius),
            floatArrayOf(radius, cylTopY + radius, radius)
        )
    }

    fun buildSquare(): RawMesh {
        // Double-sided flat XZ square (1x1)
        val p = floatArrayOf(
            -0.5f, 0f,  0.5f,  0.5f, 0f,  0.5f,  0.5f, 0f, -0.5f, -0.5f, 0f, -0.5f,
            -0.5f, 0f, -0.5f,  0.5f, 0f, -0.5f,  0.5f, 0f,  0.5f, -0.5f, 0f,  0.5f
        )
        val n = floatArrayOf(
            0f,  1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f,
            0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f
        )
        val uv = floatArrayOf(
            0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f,
            0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f
        )
        val idx = intArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7)
        return RawMesh(p, n, uv, idx, floatArrayOf(-0.5f, -0.04f, -0.5f), floatArrayOf(0.5f, 0.04f, 0.5f))
    }

    fun buildSquareForward(): RawMesh {
        // Double-sided vertical XY square facing +Z / -Z (1x1)
        val p = floatArrayOf(
            -0.5f, -0.5f, 0f,  0.5f, -0.5f, 0f,  0.5f, 0.5f, 0f, -0.5f, 0.5f, 0f,
             0.5f, -0.5f, 0f, -0.5f, -0.5f, 0f, -0.5f, 0.5f, 0f,  0.5f, 0.5f, 0f
        )
        val n = floatArrayOf(
            0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,  1f, 0f, 0f,  1f,
            0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f
        )
        val uv = floatArrayOf(
            0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f,
            0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f
        )
        val idx = intArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7)
        return RawMesh(p, n, uv, idx, floatArrayOf(-0.5f, -0.5f, -0.04f), floatArrayOf(0.5f, 0.5f, 0.04f))
    }

    fun buildTerrain(amplitude: Float = 1.35f, frequency: Float = 0.28f, seed: Int = 7): RawMesh {
        val segments = 64
        val size = 24f
        val half = size * 0.5f
        val vertCount = (segments + 1) * (segments + 1)
        val pos = FloatArray(vertCount * 3)
        val norm = FloatArray(vertCount * 3)
        val uv = FloatArray(vertCount * 2)
        val phase = seed * 0.173f

        var vi = 0
        var ui = 0
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (iz in 0..segments) {
            val z = -half + (iz.toFloat() / segments) * size
            for (ix in 0..segments) {
                val x = -half + (ix.toFloat() / segments) * size
                val broad = sin(x * frequency + phase) * cos(z * frequency * 0.82f - phase) * 0.58f
                val ridge = max(0f, sin((x + z) * frequency * 0.68f + phase * 2f)) * 0.34f
                val detail = sin(x * frequency * 4.4f + z * frequency * 2.7f + phase) * cos(z * frequency * 3.8f - phase) * 0.055f
                val y = (broad + ridge + detail) * amplitude
                minY = min(minY, y)
                maxY = max(maxY, y)
                pos[vi] = x; pos[vi + 1] = y; pos[vi + 2] = z
                uv[ui] = ix.toFloat() / segments
                uv[ui + 1] = iz.toFloat() / segments
                vi += 3
                ui += 2
            }
        }

        val indices = IntArray(segments * segments * 6)
        var ii = 0
        val stride = segments + 1
        for (iz in 0 until segments) {
            for (ix in 0 until segments) {
                val a = iz * stride + ix
                val b = a + stride
                val c = b + 1
                val d = a + 1
                indices[ii++] = a; indices[ii++] = b; indices[ii++] = d
                indices[ii++] = b; indices[ii++] = c; indices[ii++] = d
            }
        }

        // Accumulate face normals for smooth vertex normals
        var tri = 0
        while (tri < indices.size) {
            val ia = indices[tri] * 3
            val ib = indices[tri + 1] * 3
            val ic = indices[tri + 2] * 3
            val abx = pos[ib] - pos[ia]
            val aby = pos[ib + 1] - pos[ia + 1]
            val abz = pos[ib + 2] - pos[ia + 2]
            val acx = pos[ic] - pos[ia]
            val acy = pos[ic + 1] - pos[ia + 1]
            val acz = pos[ic + 2] - pos[ia + 2]
            val nx = aby * acz - abz * acy
            val ny = abz * acx - abx * acz
            val nz = abx * acy - aby * acx
            for (k in intArrayOf(ia, ib, ic)) {
                norm[k] += nx; norm[k + 1] += ny; norm[k + 2] += nz
            }
            tri += 3
        }
        var ni = 0
        while (ni < norm.size) {
            val len = sqrt(norm[ni] * norm[ni] + norm[ni + 1] * norm[ni + 1] + norm[ni + 2] * norm[ni + 2])
            if (len > 1e-6f) {
                norm[ni] /= len; norm[ni + 1] /= len; norm[ni + 2] /= len
            } else {
                norm[ni + 1] = 1f
            }
            ni += 3
        }

        return RawMesh(
            pos, norm, uv, indices,
            floatArrayOf(-half, minY, -half),
            floatArrayOf(half, maxY, half)
        )
    }

    fun buildGridLines(halfSize: Int = 15): Pair<FloatArray, FloatArray> {
        val verts = mutableListOf<Float>()
        val colors = mutableListOf<Float>()
        for (i in -halfSize..halfSize) {
            val isCenter = i == 0
            val r = if (isCenter) 0.408f else 0.204f
            val g = if (isCenter) 0.514f else 0.271f
            val b = if (isCenter) 0.435f else 0.239f
            val coord = i.toFloat()
            val ext = halfSize.toFloat()
            // Z line
            verts.addAll(listOf(coord, 0.001f, -ext, coord, 0.001f, ext))
            repeat(2) { colors.addAll(listOf(r, g, b)) }
            // X line
            verts.addAll(listOf(-ext, 0.001f, coord, ext, 0.001f, coord))
            repeat(2) { colors.addAll(listOf(r, g, b)) }
        }
        return verts.toFloatArray() to colors.toFloatArray()
    }
}
