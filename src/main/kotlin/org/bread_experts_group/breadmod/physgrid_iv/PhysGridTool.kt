package org.bread_experts_group.breadmod.physgrid_iv

import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks

class PhysGridTool : Item(Item.Properties().stacksTo(1)) {
	override fun use(level: Level, player: Player, usedHand: InteractionHand): InteractionResultHolder<ItemStack> {
		if (!level.isClientSide) return super.use(level, player, usedHand)
		val grid = PhysGridManager.grids.getOrNull(0).let {
			if (it == null) {
				val newGrid = PhysicsGrid(level)
				PhysGridManager.grids.add(0, newGrid)
				newGrid
			} else it
		}
		grid.setBlock(BlockPos.ZERO, Blocks.DIRT.defaultBlockState(), 0)
		return super.use(level, player, usedHand)
	}
}