package org.bread_experts_group.breadmod.physgrid_iv

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexBuffer
import net.neoforged.neoforge.client.event.RenderLevelStageEvent
import org.joml.Matrix4f
import org.joml.Vector3f

object PhysGridManager {
	val grids: MutableList<PhysicsGrid> = mutableListOf()

	fun render(event: RenderLevelStageEvent) {
		if (event.stage != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) return // TODO: filter this check by render types
		this.grids.forEach { grid ->
			val position = grid.pose.last().pose().getTranslation(Vector3f())
			grid.renderingBuffers.forEach { (renderType, buffer) ->
				renderType.setupRenderState()
				val viewMatrix = Matrix4f(event.modelViewMatrix)
				event.camera.position.apply {
					viewMatrix.translate(
						(position.x - x).toFloat(),
						(position.y - y).toFloat(),
						(position.z - z).toFloat()
					)
				}
				buffer.bind()
				buffer.drawWithShader(viewMatrix, event.projectionMatrix, RenderSystem.getShader())
				VertexBuffer.unbind()
				renderType.clearRenderState()
			}
		}
	}
}