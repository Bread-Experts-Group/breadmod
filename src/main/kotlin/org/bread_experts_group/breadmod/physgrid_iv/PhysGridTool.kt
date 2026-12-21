package org.bread_experts_group.breadmod.physgrid_iv

import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import org.joml.Vector3d

// TODO: make me better!
class PhysGridTool : Item(Item.Properties().stacksTo(1)) {
	override fun use(level: Level, player: Player, usedHand: InteractionHand): InteractionResultHolder<ItemStack> {
		if (!level.isClientSide) return super.use(level, player, usedHand)
		val grid = PhysicsGrid(level)
		grid.setBlock(BlockPos.ZERO, Blocks.DIRT.defaultBlockState(), 0)
		PhysGridManager.grids.add(grid)
		grid.push(Vector3d(0.0, 1000.0, 0.0), Vector3d())
		val grid2 = PhysicsGrid(level)
		grid2.setBlock(BlockPos.ZERO, Blocks.IRON_BLOCK.defaultBlockState(), 0)
		PhysGridManager.grids.add(grid2)
		grid2.push(Vector3d(0.0, 1000.0, 0.0), Vector3d())
		val grid3 = PhysicsGrid(level)
		grid3.setBlock(BlockPos.ZERO, Blocks.ACACIA_STAIRS.defaultBlockState(), 0)
		PhysGridManager.grids.add(grid3)
		grid3.push(Vector3d(0.0, 1000.0, 0.0), Vector3d())

		return super.use(level, player, usedHand)
	}
}