package org.bread_experts_group.breadmod.physgrid_iv

import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexBuffer
import com.mojang.blaze3d.vertex.VertexBuffer.Usage
import com.mojang.blaze3d.vertex.VertexFormat.Mode
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderType
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.BlockAndTintGetter
import net.minecraft.world.level.ColorResolver
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelWriter
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.lighting.LevelLightEngine
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import org.bread_experts_group.breadmod.client.render.localClient
import org.bread_experts_group.breadmod.util.Color
import org.joml.Matrix3d
import org.joml.Quaterniond
import org.joml.Vector3d
import org.joml.Vector3dc
import kotlin.math.abs
import kotlin.math.max

// TODO: entity collisions, grid collisions
class PhysicsGrid(
	val parentLevel: Level
) : BlockAndTintGetter, LevelWriter {
	private val blocks = mutableMapOf<BlockPos, BlockState>() // TODO: use more efficient structure
	var shape: VoxelShape = Shapes.empty()
	var renderingBuffers: Map<RenderType, VertexBuffer> = mapOf()
	val position: Vector3d = Vector3d()
	val rotation: Quaterniond = Quaterniond().rotateLocalX(Math.toRadians(45.0))

	private fun updateRenderingBuffer() {
		this.shape = Shapes.empty()
		this.renderingBuffers.forEach { (_, buf) -> buf.close() }
		this.renderingBuffers = buildMap<RenderType, BufferBuilder> {
			val random = RandomSource.create(42)
			val poseStack = PoseStack()
			this@PhysicsGrid.blocks.forEach { (pos, state) ->
				val modelData = this@PhysicsGrid.getModelData(pos)
				this@PhysicsGrid.shape = Shapes.join(
					this@PhysicsGrid.shape, state.getCollisionShape(this@PhysicsGrid, pos),
					BooleanOp.OR
				)
				val types = localClient.blockRenderer.getBlockModel(state).getRenderTypes(state, random, modelData)
				types.forEach { type ->
					val builder = this.getOrPut(type) {
						Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.BLOCK)
					}
					Minecraft.getInstance().blockRenderer.renderBatched(
						state, pos, this@PhysicsGrid.parentLevel, poseStack, builder,
						true, random, modelData, type
					)
				}
			}
		}.mapValues { (_, builder) ->
			val buffer = VertexBuffer(Usage.STATIC)
			buffer.bind()
			buffer.upload(builder.buildOrThrow())
			VertexBuffer.unbind()
			buffer
		}
	}

	private var mass: Double = 0.0

	private val gravity = Vector3d(0.0, -(9.8 / 300), 0.0) // TODO: upd this by gravitational sources (SPACE!!)
	private val angularVelocity: Vector3d = Vector3d()
	private val linearVelocity: Vector3d = Vector3d()
	private val restitution = 0.8

	val centerOfMass: Vector3d = Vector3d()
	private val invInertiaLocal = Matrix3d()
	private val friction = 0.5

	private fun updateMassProperties() {
		var volume = 0.0
		mass = 0.0
		val boxes = blocks.flatMap { (pos, state) ->
			state.getCollisionShape(this, pos).toAabbs().map { shape ->
				val shapeVolume = shape.xsize * shape.ysize * shape.zsize
				val shapeMass = state.density() * shapeVolume
				volume += shapeVolume
				mass += shapeMass
				shape.move(pos) to shapeMass
			}
		}
		if (mass == 0.0 || volume == 0.0) return

		centerOfMass.zero()
		for ((shape, shapeMass) in boxes) centerOfMass.add(
			shape.center.x * shapeMass / mass,
			shape.center.y * shapeMass / mass,
			shape.center.z * shapeMass / mass
		)
		val inertia = Matrix3d().zero()
		for ((shape, shapeMass) in boxes) {
			val x = shape.center.x - centerOfMass.x
			val y = shape.center.y - centerOfMass.y
			val z = shape.center.z - centerOfMass.z
			val w = shape.xsize * shape.xsize / 12
			val h = shape.ysize * shape.ysize / 12
			val d = shape.zsize * shape.zsize / 12
			inertia.add(Matrix3d(
				shapeMass * (h + d + y*y + z*z), -shapeMass * x * y, -shapeMass * x * z,
				-shapeMass * x * y, shapeMass * (w + d + x*x + z*z), -shapeMass * y * z,
				-shapeMass * x * z, -shapeMass * y * z, shapeMass * (w + h + x*x + y*y)
			))
		}
		invInertiaLocal.set(inertia).invert()
	}


	// TODO: so a lot of this was written by claude. SORRY
	// TODO: i suck at linear algebra; in the future, make it more legible and clean it up
	private class Contact(val r: Vector3d, val normal: Vector3dc, val depth: Double) {
		var target = 0.0
		var impulse = 0.0
		val frictionImpulse = Vector3d()
	}

	private fun samplePoints() = blocks.flatMap { (pos, state) ->
		state.getCollisionShape(this, pos).toAabbs().flatMap { shapeBox ->
			val b = shapeBox.move(pos)
			(0 until 27).filter { it != 13 }.map { i -> // corners, edges, faces
				Vector3d(
					b.minX + b.xsize * (i % 3) / 2,
					b.minY + b.ysize * (i / 3 % 3) / 2,
					b.minZ + b.zsize * (i / 9) / 2
				)
			}
		}
	}.distinct()

	private fun worldContact(p: Vector3d, world: List<AABB>): Pair<Vector3d, Double>? {
		val box = world.firstOrNull { it.contains(p.x, p.y, p.z) } ?: return null
		var best: Pair<Vector3d, Double>? = null
		for (dir in Direction.entries) {
			val positive = dir.axisDirection == Direction.AxisDirection.POSITIVE
			val face = if (positive) box.max(dir.axis) else box.min(dir.axis)
			val depth = abs(face - dir.axis.choose(p.x, p.y, p.z))
			val n = Vector3d(dir.stepX.toDouble(), dir.stepY.toDouble(), dir.stepZ.toDouble())
			val out = Vector3d(p).fma(depth + 1e-4, n)
			if (world.any { it.contains(out.x, out.y, out.z) }) continue // hidden face
			if (best == null || depth < best.second) best = n to depth
		}
		return best
	}

	fun tick() {
		if (shape.isEmpty) return
		val points = samplePoints()
		repeat(4) { step(0.25, points) }
		angularVelocity.mul(0.99)
	}

	private fun step(dt: Double, points: List<Vector3d>) {
		val com = rotation.transform(centerOfMass, Vector3d()).add(position)
		linearVelocity.fma(dt, gravity)
		com.fma(dt, linearVelocity)
		val angle = angularVelocity.length() * dt
		if (angle > 1e-9) {
			Quaterniond().fromAxisAngleRad(angularVelocity.normalize(Vector3d()), angle)
				.mul(rotation, rotation).normalize()
		}
		position.set(com).sub(rotation.transform(centerOfMass, Vector3d()))

		val bounds = shape.bounds()
		val area = OrientedBoundingBox(
			rotation,
			Vector3d(bounds.center.x, bounds.center.y, bounds.center.z).rotate(rotation).add(position),
			Vector3d(bounds.xsize, bounds.ysize, bounds.zsize)
		).toAABB().inflate(1.0)
		val world = parentLevel.getBlockCollisions(null, area).flatMap { it.toAabbs() }

		val contacts = points.mapNotNull { local ->
			val p = rotation.transform(local, Vector3d()).add(position)
			worldContact(p, world)?.let { (normal, depth) -> Contact(p.sub(com), normal, depth) }
		}

		val invInertia = Matrix3d().set(rotation).mul(invInertiaLocal)
			.mul(Matrix3d().set(rotation).transpose())

		fun velocityAt(r: Vector3d) = angularVelocity.cross(r, Vector3d()).add(linearVelocity)
		fun applyImpulse(j: Vector3dc, r: Vector3d) {
			linearVelocity.fma(1 / mass, j)
			angularVelocity.add(invInertia.transform(r.cross(j, Vector3d())))
		}
		fun effectiveMass(r: Vector3d, dir: Vector3dc): Double {
			val rn = r.cross(dir, Vector3d())
			return 1 / (1 / mass + invInertia.transform(rn, Vector3d()).dot(rn))
		}

		for (c in contacts) {
			val vn = velocityAt(c.r).dot(c.normal)
			if (vn < -0.05) c.target = -restitution * vn
		}

		repeat(10) {
			for (c in contacts) {
				val vn = velocityAt(c.r).dot(c.normal)
				val total = max(0.0, c.impulse + (c.target - vn) * effectiveMass(c.r, c.normal))
				applyImpulse(c.normal.mul(total - c.impulse, Vector3d()), c.r)
				c.impulse = total

				val v = velocityAt(c.r)
				val vt = v.fma(-v.dot(c.normal), c.normal)
				if (vt.lengthSquared() < 1e-12) continue
				val dir = vt.normalize(Vector3d())
				val wanted = Vector3d(c.frictionImpulse).fma(-effectiveMass(c.r, dir) * vt.length(), dir)
				val limit = friction * c.impulse
				if (wanted.length() > limit) wanted.normalize(limit)
				applyImpulse(wanted.sub(c.frictionImpulse, Vector3d()), c.r)
				c.frictionImpulse.set(wanted)
			}
		}

		val correction = Vector3d()
		for (c in contacts) {
			val remaining = (c.depth - 0.005) * 0.4 - correction.dot(c.normal)
			if (remaining > 0) correction.fma(remaining, c.normal)
		}
		position.add(correction)
	}

	fun push(impulse: Vector3dc, worldPoint: Vector3dc) {
		if (mass == 0.0) return
		val com = rotation.transform(centerOfMass, Vector3d()).add(position)
		val r = worldPoint.sub(com, Vector3d())
		val invInertia = Matrix3d().set(rotation).mul(invInertiaLocal)
			.mul(Matrix3d().set(rotation).transpose())

		linearVelocity.fma(1 / mass, impulse)
		angularVelocity.add(invInertia.transform(r.cross(impulse, Vector3d())))
	}

	override fun getShade(p0: Direction, p1: Boolean): Float = this.parentLevel.getShade(p0, p1)
	override fun getLightEngine(): LevelLightEngine = this.parentLevel.lightEngine

	override fun getBlockTint(
		pos: BlockPos,
		p1: ColorResolver
	): Int = Color.WHITE

	override fun getBlockEntity(pos: BlockPos): BlockEntity? = null
	override fun getBlockState(pos: BlockPos): BlockState = this.blocks.getOrDefault(
		pos, Blocks.AIR.defaultBlockState()
	)

	override fun getFluidState(pos: BlockPos): FluidState = Fluids.EMPTY.defaultFluidState()
	override fun getHeight(): Int = Int.MAX_VALUE
	override fun getMinBuildHeight(): Int = Int.MIN_VALUE

	override fun setBlock(
		pos: BlockPos,
		state: BlockState,
		flags: Int,
		recursionLeft: Int
	): Boolean {
		// TODO: see level for a more complete impl
		val set = this.blocks.put(pos.immutable(), state) != state
		if (set) {
			this.updateRenderingBuffer()
			this.updateMassProperties() // TODO: Probably reversible in set block rather than doing a complete recompute
		}
		return set
	}

	override fun removeBlock(pos: BlockPos, drops: Boolean): Boolean {
		// TODO: see level for a more complete impl
		return this.setBlock(pos, Blocks.AIR.defaultBlockState(), 0, 512)
	}

	override fun destroyBlock(
		pos: BlockPos,
		drops: Boolean,
		entity: Entity?,
		recursionLeft: Int
	): Boolean {
		// TODO: see level for a more complete impl
		return this.removeBlock(pos, drops)
	}
}