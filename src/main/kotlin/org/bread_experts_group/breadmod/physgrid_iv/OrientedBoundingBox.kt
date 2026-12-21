package org.bread_experts_group.breadmod.physgrid_iv

import net.minecraft.world.phys.AABB
import org.joml.Quaterniondc
import org.joml.Vector3d
import org.joml.Vector3dc
import kotlin.math.abs

data class OrientedBoundingBox(
	val rotation: Quaterniondc,
	val center: Vector3dc,
	val fullExtents: Vector3dc
) {
	val halfExtents: Vector3dc = this.fullExtents.div(2.0, Vector3d())
	val xAxis: Vector3dc = this.rotation.transformPositiveX(Vector3d())
	val yAxis: Vector3dc = this.rotation.transformPositiveY(Vector3d())
	val zAxis: Vector3dc = this.rotation.transformPositiveZ(Vector3d())

	fun toAABB(): AABB {
		val ex = radius(Vector3d(1.0, 0.0, 0.0))
		val ey = radius(Vector3d(0.0, 1.0, 0.0))
		val ez = radius(Vector3d(0.0, 0.0, 1.0))
		return AABB(
			center.x() - ex, center.y() - ey, center.z() - ez,
			center.x() + ex, center.y() + ey, center.z() + ez
		)
	}

	fun radius(axis: Vector3dc): Double {
		var sum = 0.0
		sum += this.halfExtents.x() * abs(this.xAxis.dot(axis))
		sum += this.halfExtents.y() * abs(this.yAxis.dot(axis))
		sum += this.halfExtents.z() * abs(this.zAxis.dot(axis))
		return sum
	}

	fun contains(p: Vector3dc, slop: Double = 0.01): Boolean {
		val d = p.sub(center, Vector3d())
		return abs(d.dot(xAxis)) <= halfExtents.x() + slop &&
				abs(d.dot(yAxis)) <= halfExtents.y() + slop &&
				abs(d.dot(zAxis)) <= halfExtents.z() + slop
	}
}