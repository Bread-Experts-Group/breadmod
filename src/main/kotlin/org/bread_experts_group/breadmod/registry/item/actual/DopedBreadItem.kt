package org.bread_experts_group.breadmod.registry.item.actual

import net.minecraft.ChatFormatting
import net.minecraft.ChatFormatting.GRAY
import net.minecraft.ChatFormatting.ITALIC
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.food.FoodProperties
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters
import net.minecraft.world.item.CreativeModeTab.Output
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Rarity
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.alchemy.Potion
import net.minecraft.world.item.alchemy.PotionContents
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.level.Level
import net.neoforged.neoforge.registries.DeferredHolder
import org.bread_experts_group.breadmod.registry.item.IRegisterSpecialCreativeTab
import org.bread_experts_group.breadmod.registry.item.ModItems
import org.bread_experts_group.breadmod.registry.menu.ModCreativeTabs
import org.bread_experts_group.breadmod.util.effectTooltip
import org.bread_experts_group.breadmod.util.itemTooltip
import org.bread_experts_group.breadmod.util.optional
import java.util.function.Supplier

class DopedBreadItem : Item(
	Properties()
		.food(FoodProperties.Builder().nutrition(6).alwaysEdible().build())
		.component(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
		.rarity(Rarity.RARE)
), IRegisterSpecialCreativeTab {
	override fun finishUsingItem(stack: ItemStack, level: Level, livingEntity: LivingEntity): ItemStack {
		stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
			.forEachEffect(livingEntity::addEffect)
		return super.finishUsingItem(stack, level, livingEntity)
	}

	override fun appendHoverText(
		stack: ItemStack,
		context: TooltipContext,
		tooltipComponents: MutableList<Component>,
		tooltipFlag: TooltipFlag
	) {
		val potionContents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
		val translation = Potion.getName(potionContents.potion, "item.minecraft.potion.effect.")
		val color = PotionContents.getColor(potionContents.allEffects)
		val potionName =
			Component.literal(" [")
				.append(Component.translatable(translation))
				.append(Component.literal("]"))
				.withStyle { style -> style.withColor(color) }

		tooltipComponents.addAll(
			arrayOf(
				this.itemTooltip().withStyle(ChatFormatting.GOLD),
				Component.empty(),
				this.itemTooltip(1).withStyle(ITALIC, GRAY).append(potionName)
			)
		)

		potionContents.allEffects.forEach { tooltipComponents.add(effectTooltip(it, 1f, context.tickRate())) }
	}

	override val creativeModeTabs: List<Supplier<CreativeModeTab>> = listOf(ModCreativeTabs.MAIN_TAB, ModCreativeTabs.SPECIALS_TAB)

	override fun displayInCreativeTab(
		supplier: DeferredHolder<CreativeModeTab, CreativeModeTab>,
		parameters: ItemDisplayParameters,
		output: Output
	): Boolean {
		if (supplier == ModCreativeTabs.SPECIALS_TAB) {
			parameters.holders.lookupOrThrow(Registries.POTION)
				.filterElements { potion -> potion.effects.isNotEmpty() }
				.listElements()
				.forEach { potion ->
					val dopedBread = ModItems.DOPED_BREAD.toStack()
					val color = PotionContents.getColor(potion.value().effects)
					dopedBread.set(
						DataComponents.POTION_CONTENTS,
						PotionContents(potion.optional(), color.optional(), listOf())
					)
					dopedBread.set(DataComponents.DYED_COLOR, DyedItemColor(color, false))
					output.accept(dopedBread)
				}
		}
		return supplier == ModCreativeTabs.MAIN_TAB
	}
}