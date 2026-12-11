package shrinkbeyond.play;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/** A little cake, which whoever is its size eats bite by bite, as a big one. */
final class LittleCakes {
	private LittleCakes() {
	}

	/** A click on a little cake. False when there is nothing to do with it, and what is held may. */
	static boolean use(Player player, BlockHitResult hit, PixelRegion region, BlockState state) {
		Level level = player.level();
		if (state.getBlock() instanceof CandleCakeBlock) {
			ItemStack held = TinyItem.grow(player.getMainHandItem());
			// These light the candle.
			if (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE)) {
				return false;
			}
			boolean onCandle = hit.getLocation().y * 16 - region.first().getY() > 0.5;
			if (onCandle && state.getValue(CandleCakeBlock.LIT) && held.isEmpty()) {
				put(level, region, state.setValue(CandleCakeBlock.LIT, false));
				Vec3 at = region.box().getCenter();
				level.playSound(player, at.x, at.y, at.z, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.4F);
				return true;
			}
		}
		if (!player.canEat(false)) {
			return false;
		}
		if (level instanceof ServerLevel server) {
			player.awardStat(Stats.EAT_CAKE_SLICE);
			player.getFoodData().eat(2, 0.1F);
			Vec3 at = region.box().getCenter();
			Circuits.hear(level, at, GameEvent.EAT, GameEvent.Context.of(player));
			if (state.getBlock() instanceof CandleCakeBlock) {
				List<ItemStack> candle = Block.getDrops(state, server, region.pos(), null).stream().map(TinyItem::shrink).toList();
				put(level, region, Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 1));
				TinyDrops.drop(server, region, candle);
			} else {
				int bites = state.getValue(CakeBlock.BITES);
				put(level, region, bites < CakeBlock.MAX_BITES ? state.setValue(CakeBlock.BITES, bites + 1) : Blocks.AIR.defaultBlockState());
			}
		}
		return true;
	}

	private static void put(Level level, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(region.first(), Pixel.built(state));
		pixels.updateNeighbours();
		pixels.write();
	}
}
