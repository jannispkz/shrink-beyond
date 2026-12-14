package shrinkbeyond.play;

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
import shrinkbeyond.size.TinyVoices;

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
				put(player, region, state.setValue(CandleCakeBlock.LIT, false));
				Vec3 at = region.box().getCenter();
				TinyVoices.little(level, player, at, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
				return true;
			}
		}
		if (!player.canEat(false)) {
			return false;
		}
		if (level instanceof ServerLevel server) {
			boolean candle = state.getBlock() instanceof CandleCakeBlock;
			int bites = candle ? 0 : state.getValue(CakeBlock.BITES);
			// What stands on the last slice may be on somebody else's land.
			if (!put(player, region, bites < CakeBlock.MAX_BITES ? Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, bites + 1) : Blocks.AIR.defaultBlockState())) {
				return true;
			}
			player.awardStat(Stats.EAT_CAKE_SLICE);
			player.getFoodData().eat(2, 0.1F);
			Circuits.hear(level, region.box().getCenter(), GameEvent.EAT, GameEvent.Context.of(player));
			if (candle) {
				TinyDrops.drop(server, region, Block.getDrops(state, server, region.pos(), null, player, ItemStack.EMPTY).stream().map(TinyItem::shrink).toList());
			}
		}
		return true;
	}

	private static boolean put(Player player, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(player.level());
		pixels.set(region.first(), Pixel.built(state));
		return Support.use(player.level(), pixels, player);
	}
}
