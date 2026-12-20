package org.bread_experts_group.breadmod.registry.menu

import net.minecraft.core.registries.Registries
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.neoforged.neoforge.registries.DeferredHolder
import net.neoforged.neoforge.registries.DeferredRegister
import org.bread_experts_group.breadmod.BreadMod
import org.bread_experts_group.breadmod.BreadMod.Companion.modTranslatable
import org.bread_experts_group.breadmod.datagen.lang.DataGenerateLanguage
import org.bread_experts_group.breadmod.registry.RegistryProvider
import org.bread_experts_group.breadmod.registry.block.ModBlocks
import org.bread_experts_group.breadmod.registry.item.IRegisterSpecialCreativeTab
import org.bread_experts_group.breadmod.registry.item.ModItems
import java.util.function.Supplier

object ModCreativeTabs : RegistryProvider(BreadMod.ID, Registries.CREATIVE_MODE_TAB) {
	private val registry: DeferredRegister<CreativeModeTab> = this.getRegistry(Registries.CREATIVE_MODE_TAB)
	private fun constructTab(
		name: String,
		icon: Supplier<ItemStack>
	): DeferredHolder<CreativeModeTab, CreativeModeTab> {
		val builder = CreativeModeTab.builder()
		val registryObject = this.registry.register(name, builder::build)
		builder
			.title(modTranslatable("itemGroup", name))
			.icon(icon)
			.displayItems { parameters, output ->
				for (deferredItem in ModItems.itemIterator()) {
					val item = deferredItem.get()
					if (item is IRegisterSpecialCreativeTab) {
						if (
							item.creativeModeTabs.contains(registryObject) &&
							item.displayInCreativeTab(registryObject, parameters, output)
						) output.accept(item.defaultInstance)
						continue
					} else if (registryObject == MAIN_TAB) output.accept(item.defaultInstance)
				}
			}
		return registryObject
	}

	@DataGenerateLanguage(name = "Bread Mod")
	val MAIN_TAB: DeferredHolder<CreativeModeTab, CreativeModeTab> =
		this.constructTab("main") {ModBlocks.BREAD_BLOCK.toStack() }

	@DataGenerateLanguage(name = "Bread Mod: Experimental(!!)")
	val EXPERIMENTAL_TAB: DeferredHolder<CreativeModeTab, CreativeModeTab> =
		this.constructTab("experimental") { Items.BARRIER.defaultInstance }

	@DataGenerateLanguage(name = "Bread Mod: Specials")
	val SPECIALS_TAB: DeferredHolder<CreativeModeTab, CreativeModeTab> =
		this.constructTab("specials") { ModBlocks.REINFORCED_BREAD_BLOCK.toStack() }
}