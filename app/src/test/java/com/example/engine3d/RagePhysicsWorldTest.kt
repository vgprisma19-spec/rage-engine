package com.example.engine3d

import com.example.model.ColliderComponent
import com.example.model.ColliderShape
import com.example.model.ObjectKind
import com.example.model.PhysicsBodyComponent
import com.example.model.PhysicsBodyType
import com.example.model.SceneObject
import com.example.model.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RagePhysicsWorldTest {
    @Test
    fun fixedStepProducesSameResultForEquivalentFrameGrouping() {
        val scene = listOf(floor(), dynamicBox("falling", Vec3(0f, 4f, 0f)))
        val sixtyHz = RagePhysicsWorld().apply { initialize(scene) }
        val thirtyHz = RagePhysicsWorld().apply { initialize(scene) }

        var resultA: RagePhysicsWorld.StepResult? = null
        var resultB: RagePhysicsWorld.StepResult? = null
        repeat(60) { resultA = sixtyHz.step(scene, 1f / 60f) }
        repeat(30) { resultB = thirtyHz.step(scene, 1f / 30f) }

        assertEquals(1, resultA?.simulatedSteps)
        assertEquals(2, resultB?.simulatedSteps)
        val yA = resultA!!.objects.first { it.id == "falling" }.position.y
        val yB = resultB!!.objects.first { it.id == "falling" }.position.y
        assertEquals(yA, yB, 0.0001f)
        assertTrue(yA < 4f)
    }

    @Test
    fun dynamicBoxFallsAndSettlesOnStaticBox() {
        val scene = listOf(floor(), dynamicBox("falling", Vec3(0f, 3f, 0f)))
        val world = RagePhysicsWorld().apply { initialize(scene) }

        var result: RagePhysicsWorld.StepResult? = null
        repeat(180) { result = world.step(scene, 1f / 60f) }

        val settledY = result!!.objects.first { it.id == "falling" }.position.y
        assertEquals(1f, settledY, 0.025f)
        assertTrue(result!!.contacts.any { it.objectA == "ground" && it.objectB == "falling" })
    }

    @Test
    fun sphereBoxContactCorrectsPenetrationAndReportsContact() {
        val floor = floor()
        val ball = dynamicBox("ball", Vec3(0f, 0.8f, 0f)).copy(
            collider = ColliderComponent(shape = ColliderShape.SPHERE, radius = 0.5f),
            physicsBody = PhysicsBodyComponent(bodyType = PhysicsBodyType.DYNAMIC, useGravity = false)
        )
        val scene = listOf(floor, ball)
        val world = RagePhysicsWorld().apply { initialize(scene) }

        val result = world.step(scene, 1f / 60f)
        val movedY = result.objects.first { it.id == "ball" }.position.y

        assertTrue(result.contacts.any { it.objectA == "ground" && it.objectB == "ball" })
        assertTrue("sphere should be moved out of the floor", movedY > 0.8f)
    }

    @Test
    fun triggerReportsOverlapWithoutResolvingIt() {
        val triggerFloor = floor().copy(collider = ColliderComponent(isTrigger = true))
        val ball = dynamicBox("ball", Vec3(0f, 0.8f, 0f)).copy(
            collider = ColliderComponent(shape = ColliderShape.SPHERE, radius = 0.5f),
            physicsBody = PhysicsBodyComponent(bodyType = PhysicsBodyType.DYNAMIC, useGravity = false)
        )
        val scene = listOf(triggerFloor, ball)
        val world = RagePhysicsWorld().apply { initialize(scene) }

        val result = world.step(scene, 1f / 60f)

        assertTrue(result.contacts.any { it.isTrigger })
        assertEquals(0.8f, result.objects.first { it.id == "ball" }.position.y, 0f)
    }

    @Test
    fun collisionRequiresBothLayerMasksToAllowThePair() {
        val ground = floor().copy(collider = ColliderComponent(layer = 1, collisionMask = -1))
        val falling = dynamicBox("falling", Vec3(0f, 0.8f, 0f)).copy(
            collider = ColliderComponent(layer = 2, collisionMask = 0),
            physicsBody = PhysicsBodyComponent(bodyType = PhysicsBodyType.DYNAMIC, useGravity = false)
        )
        val scene = listOf(ground, falling)
        val world = RagePhysicsWorld().apply { initialize(scene) }

        val result = world.step(scene, 1f / 60f)

        assertFalse(result.contacts.any { it.objectA == "ground" && it.objectB == "falling" })
        assertEquals(0.8f, result.objects.first { it.id == "falling" }.position.y, 0f)
    }

    @Test
    fun catchUpIsBoundedAndReportsDroppedTime() {
        val scene = listOf(dynamicBox("falling", Vec3(0f, 10f, 0f)))
        val world = RagePhysicsWorld(maxSubSteps = 2).apply { initialize(scene) }

        val result = world.step(scene, 0.2f)

        assertEquals(2, result.simulatedSteps)
        assertTrue(result.droppedTimeSeconds > 0f)
        assertTrue(result.droppedTimeSeconds < 0.2f)
    }

    private fun floor() = SceneObject(
        id = "ground",
        name = "Ground",
        type = ObjectKind.CUBE,
        position = Vec3(0f, 0f, 0f),
        scale = Vec3(10f, 1f, 10f),
        collider = ColliderComponent(shape = ColliderShape.BOX, dimensions = Vec3(1f, 1f, 1f))
    )

    private fun dynamicBox(id: String, position: Vec3) = SceneObject(
        id = id,
        name = id,
        type = ObjectKind.CUBE,
        position = position,
        collider = ColliderComponent(shape = ColliderShape.BOX, restitution = 0f),
        physicsBody = PhysicsBodyComponent(
            bodyType = PhysicsBodyType.DYNAMIC,
            mass = 1f,
            useGravity = true,
            linearDamping = 0f
        )
    )
}
