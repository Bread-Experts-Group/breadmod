package org.bread_experts_group.breadmod.physgrid_iv

import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks

// TODO: make me better!
class PhysGridTool : Item(Item.Properties().stacksTo(1)) {
	override fun use(level: Level, player: Player, usedHand: InteractionHand): InteractionResultHolder<ItemStack> {
		if (!level.isClientSide) return super.use(level, player, usedHand)
		val grid = PhysicsGrid(level)
		grid.setBlock(BlockPos.ZERO, Blocks.GLASS.defaultBlockState(), 0)
		grid.setBlock(BlockPos(0, 1, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 0)
		grid.setBlock(BlockPos(1, 1, 0), Blocks.ACACIA_STAIRS.defaultBlockState(), 0)
		PhysGridManager.grids.add(grid)

		return super.use(level, player, usedHand)
	}
}