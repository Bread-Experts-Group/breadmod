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