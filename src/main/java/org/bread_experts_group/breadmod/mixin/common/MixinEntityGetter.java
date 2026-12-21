package org.bread_experts_group.breadmod.mixin.common;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EntityGetter.class)
public interface MixinEntityGetter {
	@Inject(method = "getEntityCollisions", at = @At("RETURN"), cancellable = true)
	private void breadmod$addGrids(Entity entity, AABB box, CallbackInfoReturnable<List<VoxelShape>> cir) {
		// TODO: Dirty
//		List<VoxelShape> grids = PhysicsGrid.collisionsFor((Level) ((Object) this), box);
//		if (grids.isEmpty()) return;
//
//		List<VoxelShape> result = new ArrayList<>(cir.getReturnValue());
//		result.addAll(grids);
//		cir.setReturnValue(result);
	}
}
