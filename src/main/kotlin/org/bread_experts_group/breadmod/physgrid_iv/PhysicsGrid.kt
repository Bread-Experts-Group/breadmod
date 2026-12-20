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
import net.neoforged.neoforge.client.model.data.ModelData
import org.bread_experts_group.breadmod.client.render.localClient
import org.bread_experts_group.breadmod.util.Color

class PhysicsGrid(
	val parentLevel: Level
) : BlockAndTintGetter, LevelWriter {
	private val blocks = mutableMapOf<BlockPos, BlockState>() // TODO: use more efficient structure
	val pose = PoseStack()
	var renderingBuffers: Map<RenderType, VertexBuffer> = mapOf()

	private fun updateRenderingBuffer() {
		this.renderingBuffers.forEach { (_, buf) -> buf.close() }
		this.renderingBuffers = buildMap<RenderType, BufferBuilder> {
			val random = RandomSource.create(42)
			this@PhysicsGrid.blocks.forEach { (pos, state) ->
				val modelData = ModelData.EMPTY // TODO: grid model data ???
				val types = localClient.blockRenderer.getBlockModel(state).getRenderTypes(state, random, modelData)
				types.forEach { type ->
					val builder = this.getOrPut(type) {
						Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.BLOCK)
					}
					Minecraft.getInstance().blockRenderer.renderBatched(
						state, pos, this@PhysicsGrid.parentLevel, this@PhysicsGrid.pose, builder,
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