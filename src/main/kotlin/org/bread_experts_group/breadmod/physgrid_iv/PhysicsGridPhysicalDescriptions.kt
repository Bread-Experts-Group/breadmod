package org.bread_experts_group.breadmod.physgrid_iv

import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState

/**
 * @return The density of this [BlockState] in kg/m^3
 */
fun BlockState.density(): Int = when {
	this.`is`(Blocks.GOLD_BLOCK) -> 19283
	this.`is`(Blocks.NETHERITE_BLOCK) -> 19254
	this.`is`(Blocks.COPPER_BLOCK) -> 8935
	this.`is`(Blocks.IRON_BLOCK) -> 7874
	this.`is`(Blocks.DIAMOND_BLOCK) -> 3515
	this.`is`(Blocks.DIRT) -> 1250
	this.isEmpty -> 0
	else -> 1000
}

/**
 * @return The coefficient of restitution of this [BlockState] (0 is perfectly inelastic, 1 is perfectly elastic)
 */
fun BlockState.restitution(): Double = when {
	this.`is`(Blocks.SLIME_BLOCK) -> 1.0
	this.`is`(Blocks.DIRT) -> 0.25
	this.isEmpty -> 1.0
	else -> 0.35
}