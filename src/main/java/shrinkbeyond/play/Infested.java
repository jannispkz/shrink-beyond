package shrinkbeyond.play;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;

/**
 * Digging into infested stone, even a single pixel of it, breaks it open and lets out who lives there. All of it goes at
 * once, as when a silverfish wakes its friends, which also gives something that big the room to be there.
 */
final class Infested {
	private Infested() {
	}

	/** Returns whether digging this broke an infested block open. */
	static boolean burst(ServerPlayer player, PixelGrid grid, PixelRegion region) {
		ServerLevel level = player.serverLevel();
		BlockState infested = find(grid, region);
		// The same as when a whole one is broken: silk touch lets them sleep, and so does creative mode.
		if (infested == null || player.hasInfiniteMaterials() || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
			return false;
		}
		ItemStack tool = TinyItem.grow(player.getMainHandItem());
		if (EnchantmentHelper.hasTag(tool, EnchantmentTags.PREVENTS_INFESTED_SPAWNS)) {
			return false;
		}
		boolean dugAlready = level.getBlockState(region.pos()).getBlock() instanceof PixelBlock;
		level.destroyBlock(region.pos(), true, player);
		// A whole block lets its silverfish out by itself, one with holes only hands back what was built in it.
		if (dugAlready) {
			infested.spawnAfterBreak(level, region.pos(), ItemStack.EMPTY, false);
		}
		return true;
	}

	/** The infested stone among the pixels about to be dug. Little blocks somebody built hide nothing. */
	@Nullable
	private static BlockState find(PixelGrid grid, PixelRegion region) {
		BlockState[] found = {null};
		region.forEach(index -> {
			Pixel pixel = grid.pixel(index);
			if (!pixel.isBuilt() && pixel.state().getBlock() instanceof InfestedBlock) {
				found[0] = pixel.state();
			}
		});
		return found[0];
	}
}
