package org.bread_experts_group.breadmod.physgrid_iv

import com.mojang.blaze3d.vertex.VertexBuffer
import net.minecraft.core.BlockPos
import net.minecraft.world.level.LightLayer
import net.neoforged.neoforge.client.event.RenderLevelStageEvent
import org.bread_experts_group.breadmod.registry.shader.ModRenderType
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f

// TODO: Make the lighting better (and not only applicable to a a single block)
object PhysGridManager {
	val grids: MutableList<PhysicsGrid> = mutableListOf()
	internal val positions = mutableMapOf<PhysicsGrid, Pair<Vector3d, Quaternionf>>() // TODO: better way to do this!
	internal val lastPositions = mutableMapOf<PhysicsGrid, Pair<Vector3d, Quaternionf>>()
	private var positionsForTick = -1

	fun render(event: RenderLevelStageEvent) {
		if (event.stage != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) return // TODO: filter this check by render types
		if (positionsForTick != event.renderTick) {
			lastPositions.clear()
			lastPositions.putAll(positions)
			positions.clear()
			grids.forEach { grid ->
				positions[grid] = Vector3d(grid.position) to Quaternionf(grid.rotation)
			}
			positionsForTick = event.renderTick
		}
		this.grids.forEach { grid ->
			val (position, rotation) = (lastPositions[grid] ?: positions[grid]!!).let {
				val alpha = event.partialTick.getGameTimeDeltaPartialTick(true).toDouble()
				it.first.lerp(grid.position, alpha, Vector3d()) to
						it.second.slerp(Quaternionf(grid.rotation), alpha.toFloat(), Quaternionf())
			}
			grid.renderingBuffers.forEach { (renderType, buffer) ->
				renderType.setupRenderState()
				val viewMatrix = Matrix4f(event.modelViewMatrix)
				event.camera.position.apply {
					viewMatrix.translate(
						Vector3f(
							(position.x - x).toFloat(),
							(position.y - y).toFloat(),
							(position.z - z).toFloat()
						)
					).rotate(rotation)
				}

				buffer.bind()
				val p = rotation.transform(Vector3d(grid.centerOfMass)).add(position)
				val pos = BlockPos.containing(p.x, p.y, p.z)
				ModRenderType.PHYSGRID_INSTANCE.safeGetUniform("GridLight").set(
					grid.parentLevel.getBrightness(LightLayer.BLOCK, pos).toFloat(),
					grid.parentLevel.getBrightness(LightLayer.SKY, pos).toFloat()
				)
				ModRenderType.PHYSGRID_INSTANCE.safeGetUniform("GridRotation").set(Matrix3f().set(Quaternionf(grid.rotation)))
				buffer.drawWithShader(viewMatrix, event.projectionMatrix, ModRenderType.PHYSGRID_INSTANCE)
				VertexBuffer.unbind()
				renderType.clearRenderState()
			}
		}
	}
}