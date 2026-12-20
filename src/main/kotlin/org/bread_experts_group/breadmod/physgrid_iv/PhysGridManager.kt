package org.bread_experts_group.breadmod.physgrid_iv

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexBuffer
import net.neoforged.neoforge.client.event.RenderLevelStageEvent
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f

object PhysGridManager {
	val grids: MutableList<PhysicsGrid> = mutableListOf()

	fun render(event: RenderLevelStageEvent) {
		if (event.stage != RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) return // TODO: filter this check by render types
		this.grids.forEach { grid ->
			grid.renderingBuffers.forEach { (renderType, buffer) ->
				renderType.setupRenderState()
				val viewMatrix = Matrix4f(event.modelViewMatrix)
				event.camera.position.apply {
					viewMatrix.translate(
						Vector3f(
							(grid.position.x - x).toFloat(),
							(grid.position.y - y).toFloat(),
							(grid.position.z - z).toFloat()
						)
					).rotate(Quaternionf(grid.rotation))
				}
				buffer.bind()
				buffer.drawWithShader(viewMatrix, event.projectionMatrix, RenderSystem.getShader())
				VertexBuffer.unbind()
				renderType.clearRenderState()
			}
		}
	}
}