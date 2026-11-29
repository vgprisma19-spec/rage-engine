package com.example.engine3d

import com.example.model.ColliderShape
import com.example.model.PhysicsBodyType
import com.example.model.SceneObject
import com.example.model.Vec3
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.exp

/**
 * Small CPU rigid-body runtime used by the editor Play mode.
 * Supports top-level, axis-aligned box and sphere colliders. Rotational dynamics,
 * mesh/capsule collision, joints, CCD and broad-phase acceleration are not implemented.
 */
class RagePhysicsWorld(
    private val gravity: Vec3 = Vec3(0f, -9.81f, 0f),
    val fixedTimeStep: Float = 1f / 60f,
    private val maxSubSteps: Int = 4
) {
    data class Contact(
        val objectA: String,
        val objectB: String,
        /** Contact normal points from A toward B. */
        val normal: Vec3,
        val penetration: Float,
        val isTrigger: Boolean
    )

    data class StepResult(
        val objects: List<SceneObject>,
        val contacts: List<Contact>,
        val simulatedSteps: Int,
        val droppedTimeSeconds: Float
    )

    private data class Body(
        val initial: SceneObject,
        val dynamic: Boolean,
        val inverseMass: Float,
        val damping: Float,
        val useGravity: Boolean,
        val collider: com.example.model.ColliderComponent,
        var position: V3,
        var velocity: V3 = V3.ZERO
    )

    private data class V3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(other: V3) = V3(x + other.x, y + other.y, z + other.z)
        operator fun minus(other: V3) = V3(x - other.x, y - other.y, z - other.z)
        operator fun times(scale: Float) = V3(x * scale, y * scale, z * scale)
        fun dot(other: V3) = x * other.x + y * other.y + z * other.z
        fun lengthSquared() = dot(this)
        fun length() = sqrt(lengthSquared())
        fun normalized(): V3 {
            val length = length()
            return if (length > EPSILON) this * (1f / length) else ZERO
        }
        fun model() = Vec3(x, y, z)

        companion object {
            val ZERO = V3(0f, 0f, 0f)
            fun from(value: Vec3) = V3(value.x, value.y, value.z)
        }
    }

    private sealed interface Shape {
        data class Box(val center: V3, val halfExtents: V3) : Shape
        data class Sphere(val center: V3, val radius: Float) : Shape
    }

    private data class Manifold(val normal: V3, val penetration: Float)

    private val bodies = LinkedHashMap<String, Body>()
    private var accumulator = 0f

    init {
        require(fixedTimeStep.isFinite() && fixedTimeStep > 0f) { "fixedTimeStep must be positive and finite" }
        require(maxSubSteps > 0) { "maxSubSteps must be positive" }
    }

    /** Build a transient simulation from the scene's authored component data. */
    fun initialize(sceneObjects: List<SceneObject>) {
        bodies.clear()
        accumulator = 0f
        for (obj in sceneObjects) {
            val collider = obj.collider?.takeIf { it.enabled } ?: continue
            if (obj.parentId != null || !isGeometryObject(obj) || shapeFor(obj, collider) == null) continue
            val body = obj.physicsBody
            val dynamic = body?.bodyType == PhysicsBodyType.DYNAMIC
            val mass = body?.mass?.takeIf { it.isFinite() && it > 0f } ?: 1f
            bodies[obj.id] = Body(
                initial = obj,
                dynamic = dynamic,
                inverseMass = if (dynamic) 1f / mass else 0f,
                damping = body?.linearDamping?.takeIf { it.isFinite() }?.coerceIn(0f, 10f) ?: 0f,
                useGravity = body?.useGravity ?: false,
                collider = collider,
                position = V3.from(obj.position)
            )
        }
    }

    /**
     * Advance using bounded fixed steps. Excess time after [maxSubSteps] is discarded
     * deliberately to prevent an unbounded catch-up spiral after a stalled frame.
     */
    fun step(sceneObjects: List<SceneObject>, frameDeltaSeconds: Float): StepResult {
        val frameDelta = if (frameDeltaSeconds.isFinite()) frameDeltaSeconds.coerceIn(0f, 0.25f) else 0f
        accumulator += frameDelta
        var steps = 0
        var latestContacts = emptyList<Contact>()
        while (accumulator + EPSILON >= fixedTimeStep && steps < maxSubSteps) {
            latestContacts = simulateFixedStep()
            accumulator = max(0f, accumulator - fixedTimeStep)
            steps++
        }
        var droppedTime = 0f
        if (accumulator >= fixedTimeStep) {
            val retained = accumulator % fixedTimeStep
            droppedTime = accumulator - retained
            accumulator = retained
        }

        val output = sceneObjects.map { obj ->
            val body = bodies[obj.id]
            if (body != null && body.dynamic) obj.copy(position = body.position.model()) else obj
        }
        return StepResult(output, latestContacts, steps, droppedTime)
    }

    private fun simulateFixedStep(): List<Contact> {
        for (body in bodies.values) {
            if (!body.dynamic) continue
            if (body.useGravity) {
                body.velocity += V3.from(gravity) * fixedTimeStep
            }
            body.velocity = body.velocity * exp(-body.damping * fixedTimeStep)
            body.position += body.velocity * fixedTimeStep
        }

        val allContacts = ArrayList<Contact>()
        val values = bodies.values.toList()
        for (i in 0 until values.size) {
            val a = values[i]
            for (j in i + 1 until values.size) {
                val b = values[j]
                if (a.inverseMass + b.inverseMass <= 0f) continue
                if (!layersAllow(a.collider.layer, a.collider.collisionMask, b.collider.layer, b.collider.collisionMask)) continue
                val manifold = collide(a, b) ?: continue
                val trigger = a.collider.isTrigger || b.collider.isTrigger
                allContacts += Contact(a.initial.id, b.initial.id, manifold.normal.model(), manifold.penetration, trigger)
                if (!trigger) resolve(a, b, manifold)
            }
        }
        return allContacts
    }

    private fun resolve(a: Body, b: Body, manifold: Manifold) {
        val invMassSum = a.inverseMass + b.inverseMass
        if (invMassSum <= 0f) return

        // Positional correction removes most overlap while retaining a small slop for stability.
        val correctionMagnitude = (manifold.penetration - POSITION_SLOP).coerceAtLeast(0f) * POSITION_CORRECTION / invMassSum
        val correction = manifold.normal * correctionMagnitude
        if (a.dynamic) a.position -= correction * a.inverseMass
        if (b.dynamic) b.position += correction * b.inverseMass

        val relativeVelocity = b.velocity - a.velocity
        val velocityAlongNormal = relativeVelocity.dot(manifold.normal)
        if (velocityAlongNormal >= 0f) return

        val restitution = max(a.collider.restitution, b.collider.restitution).coerceIn(0f, 1f)
        val impulseMagnitude = -(1f + restitution) * velocityAlongNormal / invMassSum
        val impulse = manifold.normal * impulseMagnitude
        if (a.dynamic) a.velocity -= impulse * a.inverseMass
        if (b.dynamic) b.velocity += impulse * b.inverseMass

        val afterNormalVelocity = b.velocity - a.velocity
        val tangentRaw = afterNormalVelocity - manifold.normal * afterNormalVelocity.dot(manifold.normal)
        val tangentLength = tangentRaw.length()
        if (tangentLength <= EPSILON) return
        val tangent = tangentRaw * (1f / tangentLength)
        val unconstrainedFriction = -afterNormalVelocity.dot(tangent) / invMassSum
        val friction = sqrt(
            a.collider.friction.coerceIn(0f, 1.5f) * b.collider.friction.coerceIn(0f, 1.5f)
        )
        val frictionImpulseMagnitude = unconstrainedFriction.coerceIn(-impulseMagnitude * friction, impulseMagnitude * friction)
        val frictionImpulse = tangent * frictionImpulseMagnitude
        if (a.dynamic) a.velocity -= frictionImpulse * a.inverseMass
        if (b.dynamic) b.velocity += frictionImpulse * b.inverseMass
    }

    private fun collide(a: Body, b: Body): Manifold? {
        val shapeA = shapeFor(a.initial, a.collider, a.position) ?: return null
        val shapeB = shapeFor(b.initial, b.collider, b.position) ?: return null
        return when {
            shapeA is Shape.Sphere && shapeB is Shape.Sphere -> sphereSphere(shapeA, shapeB)
            shapeA is Shape.Box && shapeB is Shape.Box -> boxBox(shapeA, shapeB)
            shapeA is Shape.Sphere && shapeB is Shape.Box -> sphereBox(shapeA, shapeB)
            shapeA is Shape.Box && shapeB is Shape.Sphere -> sphereBox(shapeB, shapeA)?.let { Manifold(it.normal * -1f, it.penetration) }
            else -> null
        }
    }

    private fun shapeFor(obj: SceneObject, collider: com.example.model.ColliderComponent, position: V3 = V3.from(obj.position)): Shape? {
        val sx = abs(obj.scale.x).coerceAtLeast(EPSILON)
        val sy = abs(obj.scale.y).coerceAtLeast(EPSILON)
        val sz = abs(obj.scale.z).coerceAtLeast(EPSILON)
        val center = position + V3(collider.center.x * sx, collider.center.y * sy, collider.center.z * sz)
        return when (collider.shape) {
            ColliderShape.BOX -> {
                val hx = abs(collider.dimensions.x) * sx * 0.5f
                val hy = abs(collider.dimensions.y) * sy * 0.5f
                val hz = abs(collider.dimensions.z) * sz * 0.5f
                if (hx <= EPSILON || hy <= EPSILON || hz <= EPSILON) null else Shape.Box(center, V3(hx, hy, hz))
            }
            ColliderShape.SPHERE -> {
                val radius = abs(collider.radius) * max(sx, max(sy, sz))
                if (radius <= EPSILON) null else Shape.Sphere(center, radius)
            }
            ColliderShape.CAPSULE, ColliderShape.MESH -> null
        }
    }

    private fun sphereSphere(a: Shape.Sphere, b: Shape.Sphere): Manifold? {
        val delta = b.center - a.center
        val distanceSquared = delta.lengthSquared()
        val radiusSum = a.radius + b.radius
        if (distanceSquared >= radiusSum * radiusSum) return null
        val distance = sqrt(distanceSquared)
        val normal = if (distance > EPSILON) delta * (1f / distance) else V3(1f, 0f, 0f)
        return Manifold(normal, radiusSum - distance)
    }

    private fun boxBox(a: Shape.Box, b: Shape.Box): Manifold? {
        val delta = b.center - a.center
        val overlapX = a.halfExtents.x + b.halfExtents.x - abs(delta.x)
        val overlapY = a.halfExtents.y + b.halfExtents.y - abs(delta.y)
        val overlapZ = a.halfExtents.z + b.halfExtents.z - abs(delta.z)
        if (overlapX <= 0f || overlapY <= 0f || overlapZ <= 0f) return null
        return when (min(overlapX, min(overlapY, overlapZ))) {
            overlapX -> Manifold(V3(if (delta.x >= 0f) 1f else -1f, 0f, 0f), overlapX)
            overlapY -> Manifold(V3(0f, if (delta.y >= 0f) 1f else -1f, 0f), overlapY)
            else -> Manifold(V3(0f, 0f, if (delta.z >= 0f) 1f else -1f), overlapZ)
        }
    }

    private fun sphereBox(sphere: Shape.Sphere, box: Shape.Box): Manifold? {
        val relative = sphere.center - box.center
        val closest = V3(
            relative.x.coerceIn(-box.halfExtents.x, box.halfExtents.x),
            relative.y.coerceIn(-box.halfExtents.y, box.halfExtents.y),
            relative.z.coerceIn(-box.halfExtents.z, box.halfExtents.z)
        )
        val fromSphereToBox = closest - relative
        val distanceSquared = fromSphereToBox.lengthSquared()
        if (distanceSquared > EPSILON) {
            val distance = sqrt(distanceSquared)
            if (distance >= sphere.radius) return null
            return Manifold(fromSphereToBox * (1f / distance), sphere.radius - distance)
        }

        // Sphere center is inside the box: choose the nearest face and expel it through that face.
        val faceX = box.halfExtents.x - abs(relative.x)
        val faceY = box.halfExtents.y - abs(relative.y)
        val faceZ = box.halfExtents.z - abs(relative.z)
        val outward = when (min(faceX, min(faceY, faceZ))) {
            faceX -> V3(if (relative.x >= 0f) 1f else -1f, 0f, 0f)
            faceY -> V3(0f, if (relative.y >= 0f) 1f else -1f, 0f)
            else -> V3(0f, 0f, if (relative.z >= 0f) 1f else -1f)
        }
        return Manifold(outward * -1f, sphere.radius + min(faceX, min(faceY, faceZ)))
    }

    private fun layersAllow(layerA: Int, maskA: Int, layerB: Int, maskB: Int): Boolean {
        val bitA = 1 shl (layerA.coerceIn(1, 32) - 1)
        val bitB = 1 shl (layerB.coerceIn(1, 32) - 1)
        return (maskA and bitB) != 0 && (maskB and bitA) != 0
    }

    private fun isGeometryObject(obj: SceneObject): Boolean = obj.visible && obj.type !in setOf(
        com.example.model.ObjectKind.GROUP,
        com.example.model.ObjectKind.LIGHT,
        com.example.model.ObjectKind.UI_ELEMENT,
        com.example.model.ObjectKind.EFFECT,
        com.example.model.ObjectKind.AUDIO_SOURCE,
        com.example.model.ObjectKind.AUDIO_LISTENER,
        com.example.model.ObjectKind.CAMERA
    )

    private companion object {
        const val EPSILON = 1e-6f
        const val POSITION_SLOP = 0.001f
        const val POSITION_CORRECTION = 0.8f
    }
}
