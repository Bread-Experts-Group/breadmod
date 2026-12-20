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
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import org.bread_experts_group.breadmod.client.render.localClient
import org.bread_experts_group.breadmod.util.Color
import org.joml.Quaterniond
import org.joml.Vector3d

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

	val mass: Double = 5.0
	val gravity = Vector3d(0.0, -(9.8 / 20), 0.0)
	val angularVelocity: Vector3d = Vector3d()
	val linearVelocity: Vector3d = Vector3d()
	val coeffRes = 0.8

	// TODO: Grid mass, gravitational sources, SMOOTHNESS, world collisions, entity collisions
	fun tick() {
		linearVelocity.add(gravity)
		position.add(linearVelocity)
		if (position.y < -20) {
			position.y = -20.0
			//
			val normal = Vector3d(0.0, 1.0, 0.0)
			val relativeVelocity = (Vector3d(linearVelocity).sub(Vector3d())).mul(normal)
			val impulse = (relativeVelocity.mul(1.0 + coeffRes) / ((1 / Double.POSITIVE_INFINITY) + (1 / mass)))
				.negate()
			linearVelocity.add(impulse.mul(normal).div(mass))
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
		if (set) this.updateRenderingBuffer()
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