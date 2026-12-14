package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Fortune on single pixels: each gives one piece, which Fortune multiplies by the odds it has for a whole block. */
final class Fortune {
	private Fortune() {
	}

	/** How many times as much of this item a pixel gives with this tool as without its Fortune. */
	static double times(ServerLevel level, BlockPos pos, BlockState material, @Nullable Entity digger, ItemStack tool, Item item) {
		Holder<Enchantment> fortune = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
		if (EnchantmentHelper.getItemEnchantmentLevel(fortune, tool) <= 0) {
			return 1.0;
		}
		ItemStack plain = tool.copy();
		EnchantmentHelper.updateEnchantments(plain, enchantments -> enchantments.removeIf(enchantment -> enchantment.is(Enchantments.FORTUNE)));
		// The same luck both times, so that the only difference is what Fortune adds. Zero would mean any luck.
		long seed = level.getRandom().nextLong() | 1L;
		int with = count(level, pos, material, digger, tool, item, seed);
		int without = count(level, pos, material, digger, plain, item, seed);
		return without > 0 && with > without ? (double) with / without : 1.0;
	}

	private static int count(
		ServerLevel level, BlockPos pos, BlockState material, @Nullable Entity digger, ItemStack tool, Item item, long seed
	) {
		if (material.getBlock().getLootTable().isEmpty()) {
			return 0;
		}
		LootTable table = level.getServer().reloadableRegistries().getLootTable(material.getBlock().getLootTable().get());
		LootParams params = new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
			.withParameter(LootContextParams.TOOL, tool)
			.withOptionalParameter(LootContextParams.THIS_ENTITY, digger)
			.withParameter(LootContextParams.BLOCK_STATE, material)
			.create(LootContextParamSets.BLOCK);
		return table.getRandomItems(params, seed).stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
	}
}
