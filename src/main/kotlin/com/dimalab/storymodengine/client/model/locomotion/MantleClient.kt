package com.dimalab.storymodengine.client.model.locomotion

import com.dimalab.storymodengine.common.movement.LocomotionRules
import com.dimalab.storymodengine.common.movement.MantleGeometry
import com.dimalab.storymodengine.common.movement.MantleRequestPacket
import com.dimalab.storymodengine.common.network.Network
import net.minecraft.client.Minecraft
import net.minecraft.client.player.Input
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3

object MantleClient {

    private const val EXIT_SPEED = 0.12

    class Move(
        @JvmField val type: Int,
        @JvmField val yaw: Float,
        @JvmField val ticks: Int,
        @JvmField val edge: Vec3?,
        @JvmField val plan: MantleGeometry.Plan?,
        @JvmField val startY: Double,
        @JvmField val top: Double,
    ) {
        val height: Float
            get() = if (startY.isNaN() || top.isNaN()) nominalHeight(type) else (top - startY).toFloat()

        @JvmField var elapsed = 0
        @JvmField var entrySpeed = 0.0
        @JvmField val serial = ++serialCounter
    }

    private var serialCounter = 0
    private val moves = HashMap<Int, Move>()

    @JvmStatic
    var rules: LocomotionRules = LocomotionRules.DEFAULT
        private set

    @JvmStatic
    fun setRules(next: LocomotionRules) {
        rules = next
    }

    fun move(entityId: Int): Move? = moves[entityId]

    fun lockedYaw(entity: LivingEntity): Float? = moves[entity.id]?.yaw

    @JvmStatic
    fun phase(entity: LivingEntity, partialTick: Float): Float {
        val move = moves[entity.id] ?: return -1f
        return ((move.elapsed + partialTick) / move.ticks).coerceIn(0f, 1f)
    }

    @JvmStatic
    fun type(entity: LivingEntity): Int = moves[entity.id]?.type ?: 0

    @JvmStatic
    fun height(entity: LivingEntity): Float = moves[entity.id]?.height ?: 0f

    fun nominalHeight(type: Int): Float = when (type) {
        MantleGeometry.HIGH -> 2.0f
        else -> 1.0f
    }

    fun edge(entity: LivingEntity): Vec3? = moves[entity.id]?.edge

    @JvmStatic
    fun remote(entityId: Int, type: Int, yaw: Float, ticks: Int, edgeX: Double, top: Double, edgeZ: Double) {
        if (entityId == Minecraft.getInstance().player?.id) return
        val startY = Minecraft.getInstance().level?.getEntity(entityId)?.y ?: Double.NaN
        moves[entityId] = Move(type, yaw, ticks.coerceAtLeast(1), Vec3(edgeX, top, edgeZ), null, startY, top)
    }

    @JvmStatic
    fun replay(entityId: Int, type: Int, yaw: Float, ticks: Int) {
        val startY = Minecraft.getInstance().level?.getEntity(entityId)?.y ?: Double.NaN
        moves[entityId] = Move(type, yaw, ticks.coerceAtLeast(1), null, null, startY, Double.NaN)
    }

    @JvmStatic
    fun reject(entityId: Int) {
        moves.remove(entityId)
    }

    @JvmStatic
    fun onInput(player: LocalPlayer, input: Input) {
        val active = moves[player.id]
        if (active?.plan != null) {
            clearInput(input)
            drive(player, active, active.plan)
            return
        }
        if (!input.jumping || input.forwardImpulse <= 0f || !player.onGround()) return
        if (player.abilities.flying || player.isPassenger || player.isSwimming || player.isInWater || player.isCrouching) return
        if (!LocomotionConfig.active(player)) return
        val plan = MantleGeometry.find(player, rules) ?: return
        val move = Move(plan.type(), plan.yaw(), plan.ticks(), plan.edge(), plan, plan.start().y, plan.top())
        move.entrySpeed = Math.hypot(player.x - player.xo, player.z - player.zo)
        moves[player.id] = move
        Network.sendToServer(MantleRequestPacket.of(plan))
        player.isSprinting = false
        clearInput(input)
        drive(player, move, plan)
    }

    private fun drive(player: LocalPlayer, move: Move, plan: MantleGeometry.Plan) {
        move.elapsed++
        val progress = move.elapsed.toFloat() / move.ticks
        val wanted = MantleGeometry.at(plan, progress)
        player.deltaMovement = wanted.subtract(player.position())
        player.fallDistance = 0f
        if (progress >= 1f) {
            moves.remove(player.id)
            val forward = MantleGeometry.forward(plan.yaw())
            val exit = if (move.type == MantleGeometry.VAULT) maxOf(EXIT_SPEED, move.entrySpeed) else EXIT_SPEED
            player.deltaMovement = Vec3(forward.x * exit, 0.0, forward.z * exit)
        }
    }

    private fun clearInput(input: Input) {
        input.forwardImpulse = 0f
        input.leftImpulse = 0f
        input.jumping = false
        input.shiftKeyDown = false
        input.up = false
        input.down = false
        input.left = false
        input.right = false
    }

    @JvmStatic
    fun tick() {
        val local = Minecraft.getInstance().player?.id
        val iterator = moves.entries.iterator()
        while (iterator.hasNext()) {
            val (id, move) = iterator.next()
            if (id == local && move.plan != null) continue
            move.elapsed++
            if (move.elapsed >= move.ticks) iterator.remove()
        }
    }

    @JvmStatic
    fun active(entityId: Int): Boolean = moves.containsKey(entityId)

    @JvmStatic
    fun clear() {
        moves.clear()
        rules = LocomotionRules.DEFAULT
    }
}
