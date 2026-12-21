package org.bread_experts_group.breadmod.physgrid_iv

import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.ByteBufferBuilder
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexBuffer
import com.mojang.blaze3d.vertex.VertexBuffer.Usage
import com.mojang.blaze3d.vertex.VertexFormat.Mode
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderType
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.MoverType
import net.minecraft.world.entity.player.Player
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
import net.minecraft.world.phys.Vec3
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
import kotlin.math.min

// TODO: improve entity collisions (make visible to entity as objects in the world)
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
				val types = localClient.blockRenderer.getBlockModel(state).getRenderTypes(state, random, modelData)
				poseStack.pushPose()
				poseStack.translate(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
				types.forEach { type ->
					val builder = this.getOrPut(type) {
						BufferBuilder(
							ByteBufferBuilder(type.bufferSize()),
							Mode.QUADS, DefaultVertexFormat.BLOCK
						)
					}
					Minecraft.getInstance().blockRenderer.renderBatched(
						state, pos, this@PhysicsGrid.parentLevel, poseStack, builder,
						true, random, modelData, type
					)
				}
				poseStack.popPose()
			}
		}.mapValues { (_, builder) ->
			val buffer = VertexBuffer(Usage.STATIC)
			buffer.bind()
			buffer.upload(builder.buildOrThrow())
			builder.buffer.close()
			VertexBuffer.unbind()
			buffer
		}
	}

	private var mass: Double = 0.0

	private val gravity = Vector3d(0.0, -(9.8 / 300), 0.0) // TODO: upd this by gravitational sources (SPACE!!)
	private val angularVelocity: Vector3d = Vector3d()
	private val linearVelocity: Vector3d = Vector3d()

	// TODO: Dirty
	val centerOfMass: Vector3d = Vector3d()
	// TODO: Dirty
	private val invInertiaLocal = Matrix3d()
	// TODO: Dirty
	private val friction = 0.5

	private fun updateMassProperties() {
		var volume = 0.0
		mass = 0.0
		val boxes = blocks.flatMap { (pos, state) ->
			val shape = state.getCollisionShape(this, pos).move(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
			this.shape = Shapes.join(this.shape, shape, BooleanOp.OR)
			shape.toAabbs().map { shapeBox ->
				val shapeVolume = shapeBox.xsize * shapeBox.ysize * shapeBox.zsize
				val shapeMass = state.density() * shapeVolume
				volume += shapeVolume
				mass += shapeMass
				shapeBox to shapeMass
			}
		}
		if (mass == 0.0 || volume == 0.0) return

		// TODO: Dirty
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
	// TODO: Dirty
	private data class Sample(val point: Vector3d, val restitution: Double)

	// TODO: Dirty
	private fun samplePoints() = blocks.flatMap { (pos, state) ->
		state.getCollisionShape(this, pos).toAabbs().flatMap { shapeBox ->
			val b = shapeBox.move(pos)
			(0 until 27).filter { it != 13 }.map { i -> // corners, edges, faces
				Sample(
					Vector3d(
						b.minX + b.xsize * (i % 3) / 2,
						b.minY + b.ysize * (i / 3 % 3) / 2,
						b.minZ + b.zsize * (i / 9) / 2
					),
					state.restitution()
				)
			}
		}
	}.distinct()

	// TODO: Dirty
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

	// TODO: Dirty
	private class Contact(
		val a: PhysicsGrid, val b: PhysicsGrid?, // null = world
		val ra: Vector3d, val rb: Vector3d,
		val normal: Vector3dc,
		val depth: Double, val restitution: Double
	) {
		var target = 0.0
		var impulse = 0.0
		val frictionImpulse = Vector3d()

		fun relativeVelocity(): Vector3d {
			val v = a.velocityAt(ra)
			if (b != null) v.sub(b.velocityAt(rb))
			return v
		}
		fun apply(j: Vector3dc) {
			a.applyImpulse(j, ra)
			b?.applyImpulse(j.negate(Vector3d()), rb)
		}
		fun effectiveMass(dir: Vector3dc) =
			1 / (a.resistance(ra, dir) + (b?.resistance(rb, dir) ?: 0.0))
	}

	// TODO: Dirty
	private val worldSpaceInvInertia = Matrix3d()

	private fun worldCom() = rotation.transform(centerOfMass, Vector3d()).add(position)
	// TODO: Dirty
	private fun velocityAt(r: Vector3dc) = angularVelocity.cross(r, Vector3d()).add(linearVelocity)
	// TODO: Dirty
	private fun applyImpulse(j: Vector3dc, r: Vector3dc) {
		linearVelocity.fma(1 / mass, j)
		angularVelocity.add(worldSpaceInvInertia.transform(r.cross(j, Vector3d())))
	}
	// TODO: Dirty
	private fun resistance(r: Vector3dc, dir: Vector3dc): Double {
		val rn = r.cross(dir, Vector3d())
		return 1 / mass + worldSpaceInvInertia.transform(rn, Vector3d()).dot(rn)
	}
	// TODO: Dirty
	private fun refreshInertia() {
		val r = Matrix3d().set(rotation)
		worldSpaceInvInertia.set(r).mul(invInertiaLocal).mul(r.transpose())
	}

	// TODO: Dirty
	private fun integrate(dt: Double) {
		val com = worldCom()
		linearVelocity.fma(dt, gravity)
		com.fma(dt, linearVelocity)
		val angle = angularVelocity.length() * dt
		if (angle > 1e-9) {
			Quaterniond().fromAxisAngleRad(angularVelocity.normalize(Vector3d()), angle)
				.mul(rotation, rotation).normalize()
		}
		position.set(com).sub(rotation.transform(centerOfMass, Vector3d()))
		refreshInertia()
	}

	// TODO: Dirty
	private fun localBoxes() = blocks.flatMap { (pos, state) ->
		state.getCollisionShape(this, pos).toAabbs().map { it.move(pos) }
	}

	// TODO: Dirty
	private fun worldBounds(): AABB {
		val b = shape.bounds()
		return OrientedBoundingBox(
			rotation,
			Vector3d(b.center.x, b.center.y, b.center.z).rotate(rotation).add(position),
			Vector3d(b.xsize, b.ysize, b.zsize)
		).toAABB()
	}

	// TODO: Dirty
	private fun worldContacts(points: List<Sample>, out: MutableList<Contact>) {
		val world = parentLevel.getBlockCollisions(null, worldBounds().inflate(1.0))
			.flatMap { it.toAabbs() }
		val com = worldCom()
		for ((local, restitution) in points) {
			val p = rotation.transform(local, Vector3d()).add(position)
			val (normal, depth) = worldContact(p, world) ?: continue
			out += Contact(this, null, p.sub(com), Vector3d(), normal, depth, restitution)
		}
	}

	// TODO: Dirty
	private fun gridContacts(
		points: List<Sample>, other: PhysicsGrid, boxes: List<AABB>, out: MutableList<Contact>
	) {
		val toOther = other.rotation.conjugate(Quaterniond())
		val com = worldCom()
		val otherCom = other.worldCom()
		for ((local, restitution) in points) {
			val p = rotation.transform(local, Vector3d()).add(position)
			val q = toOther.transform(p.sub(other.position, Vector3d()))
			val (normal, depth) = worldContact(q, boxes) ?: continue
			other.rotation.transform(normal) // back to world space
			out += Contact(
				this, other, p.sub(com, Vector3d()), p.sub(otherCom, Vector3d()),
				normal, depth, restitution
			)
		}
	}

	// TODO: Dirty
	fun collideEntity(entity: Entity) {
		if (shape.isEmpty || entity.noPhysics || entity.isSpectator) return

		if (!entity.boundingBox.inflate(SKIN).intersects(worldBounds())) return
		val owns = if (entity is Player) entity.isLocalPlayer else !entity.level().isClientSide

		for (local in shape.toAabbs()) {
			// reach slightly below the feet so standing is stable
			val bb = entity.boundingBox.expandTowards(0.0, -SKIN, 0.0)
			val entityBox = OrientedBoundingBox(
				Quaterniond(),
				Vector3d(bb.center.x, bb.center.y, bb.center.z),
				Vector3d(bb.xsize, bb.ysize, bb.zsize)
			)
			val center = Vector3d(local.center.x, local.center.y, local.center.z)
				.rotate(rotation).add(position)
			val gridBox = OrientedBoundingBox(rotation, center, Vector3d(local.xsize, local.ysize, local.zsize))

			val hit = entityBox.intersects(gridBox) ?: continue
			val n = Vector3d(hit.normal)
			if (n.dot(entityBox.center.sub(center, Vector3d())) < 0) n.negate()

			val grounded = n.y > 0.7
			if (grounded) entity.resetFallDistance()
			if (!owns) continue

			val surface = velocityAt(Vector3d(entity.x, entity.y, entity.z).sub(worldCom()))
			val move = n.mul(max(hit.depth - SKIN * max(n.y, 0.0), 0.0), Vector3d())
			val v = Vector3d(entity.deltaMovement.x, entity.deltaMovement.y, entity.deltaMovement.z)
			if (grounded) {
				move.add(surface.x, min(surface.y, 0.0), surface.z) // ride the grid
				v.y = max(v.y, 0.0)
			} else {
				val closing = v.sub(surface, Vector3d()).dot(n)
				if (closing < 0) v.fma(-closing, n)
			}

			entity.move(MoverType.SHULKER, Vec3(move.x, move.y, move.z))
			entity.setDeltaMovement(v.x, v.y, v.z)
			if (grounded) entity.setOnGround(true)
		}
	}

	// TODO: Dirty
	fun push(impulse: Vector3dc, worldPoint: Vector3dc) {
		if (mass == 0.0) return
		refreshInertia()
		applyImpulse(impulse, worldPoint.sub(worldCom(), Vector3d()))
	}

	companion object {
		// TODO: Dirty
		private const val SKIN = 0.1
		// TODO: Dirty
		private const val STEPS = 4

		// TODO: Dirty
		fun tickAll(grids: List<PhysicsGrid>) {
			val active = grids.filter { !it.shape.isEmpty && it.mass > 0.0 }
			val points = active.associateWith { it.samplePoints() }
			val boxes = active.associateWith { it.localBoxes() }

			repeat(STEPS) {
				for (grid in active) grid.integrate(1.0 / STEPS)

				val contacts = mutableListOf<Contact>()
				for (a in active) {
					a.worldContacts(points.getValue(a), contacts)
					for (b in active) {
						if (a === b || a.parentLevel !== b.parentLevel) continue
						if (!a.worldBounds().intersects(b.worldBounds())) continue
						a.gridContacts(points.getValue(a), b, boxes.getValue(b), contacts)
					}
				}
				solve(contacts)
				separate(contacts)
			}
			for (grid in active) grid.angularVelocity.mul(0.99)
		}

		// TODO: Dirty
		private fun solve(contacts: List<Contact>) {
			for (c in contacts) {
				val vn = c.relativeVelocity().dot(c.normal)
				if (vn < -0.05) c.target = -c.restitution * vn
			}
			repeat(10) {
				for (c in contacts) {
					val vn = c.relativeVelocity().dot(c.normal)
					val total = max(0.0, c.impulse + (c.target - vn) * c.effectiveMass(c.normal))
					c.apply(c.normal.mul(total - c.impulse, Vector3d()))
					c.impulse = total

					val v = c.relativeVelocity()
					val vt = v.fma(-v.dot(c.normal), c.normal)
					if (vt.lengthSquared() < 1e-12) continue
					val dir = vt.normalize(Vector3d())
					val wanted = Vector3d(c.frictionImpulse)
						.fma(-c.effectiveMass(dir) * vt.length(), dir)
					val limit = c.a.friction * c.impulse
					if (wanted.length() > limit) wanted.normalize(limit)
					c.apply(wanted.sub(c.frictionImpulse, Vector3d()))
					c.frictionImpulse.set(wanted)
				}
			}
		}

		// TODO: Dirty
		private fun separate(contacts: List<Contact>) {
			for ((pair, group) in contacts.groupBy { it.a to it.b }) {
				val (a, b) = pair
				val rate = if (b == null) 0.4 else 0.2
				val correction = Vector3d()
				for (c in group) {
					val remaining = (c.depth - 0.005) * rate - correction.dot(c.normal)
					if (remaining > 0) correction.fma(remaining, c.normal)
				}
				val share = if (b == null) 1.0 else b.mass / (a.mass + b.mass)
				a.position.fma(share, correction)
				b?.position?.fma(share - 1, correction)
			}
		}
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