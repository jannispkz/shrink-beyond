package shrinkbeyond.play;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.little.Hangings;
import shrinkbeyond.little.LittleCushion;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

/** What a tiny player holds out to a little flower pot or jukebox, or sets up, by the rules of the big ones. */
public final class LittleDecor {
	private LittleDecor() {
	}

	/** Someone tiny uses what they hold on a little thing that takes it, or stands or hangs something up. */
	static boolean use(Player player, InteractionHand hand, BlockHitResult hit) {
		boolean holding = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
		if (TinySize.isSpeck(player) || player.isSecondaryUseActive() && holding) {
			return false;
		}
		ItemStack inHand = player.getItemInHand(hand);
		if (LittleStands.isOne(inHand)) {
			return LittleStands.setUp(player, inHand, hit);
		}
		if (LittleCushion.isOne(inHand)) {
			return LittleCushion.place(player, inHand, hit);
		}
		if (Hangings.isOne(inHand)) {
			return Hangings.hang(player, inHand, hit);
		}
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		Pixel pixel = new PixelLevel(player.level()).pixel(region.first());
		if (!pixel.isBuilt() || !Protection.letsChange(player, region.pos())) {
			return false;
		}
		BlockState state = pixel.state();
		if (LittleSigns.isOne(state)) {
			return LittleSigns.use(player, hand, hit.getDirection(), region, state);
		}
		if (LittleKeepsakes.use(player, hand, hit, region, state)) {
			return true;
		}
		if (state.getBlock() instanceof FlowerPotBlock pot) {
			return usePot(player, hand, region, pot);
		}
		return state.getBlock() instanceof JukeboxBlock && useJukebox(player, hand, region, state);
	}

	private static boolean put(Level level, PixelRegion region, BlockState state) {
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(region.first(), Pixel.built(state));
		return pixels.write();
	}

	// Flower pots

	private static boolean usePot(Player player, InteractionHand hand, PixelRegion region, FlowerPotBlock pot) {
		ItemStack held = player.getItemInHand(hand);
		Block plant = TinyItem.blockOf(held);
		Supplier<? extends Block> full = plant == null ? null : pot.getEmptyPot().getFullPotsView().get(BuiltInRegistries.BLOCK.getKey(plant));
		if (full == null) {
			// Anything else takes the plant out again.
			if (hand != InteractionHand.MAIN_HAND || pot.getPotted() == Blocks.AIR) {
				return false;
			}
			if (put(player.level(), region, pot.getEmptyPot().defaultBlockState()) && player instanceof ServerPlayer server) {
				TinyInventory.give(server, List.of(TinyItem.shrink(new ItemStack(pot.getPotted()))));
			}
			return true;
		}
		if (pot.getPotted() != Blocks.AIR) {
			return true;
		}
		boolean free = player.hasInfiniteMaterials();
		if (!free && !TinyInventory.canPay(player, held, 1)) {
			return false;
		}
		if (!put(player.level(), region, full.get().defaultBlockState())) {
			return true;
		}
		if (!free) {
			TinyInventory.pay(player, held, 1);
		}
		player.awardStat(Stats.POT_FLOWER);
		return true;
	}

	// Jukeboxes

	private static boolean useJukebox(Player player, InteractionHand hand, PixelRegion region, BlockState state) {
		ItemStack held = player.getItemInHand(hand);
		boolean disc = TinyItem.isTiny(held) && held.has(DataComponents.JUKEBOX_PLAYABLE);
		boolean full = state.getValue(JukeboxBlock.HAS_RECORD);
		if (player.level() instanceof ServerLevel level && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels) {
			LittleContainer inside = pixels.container(region.corner());
			full = !inside.isEmpty();
			if (full) {
				ItemStack out = inside.removeItemNoUpdate(0);
				inside.setChanged();
				PixelActions.dropTiny(level, region.box().getCenter().add(0.0, region.box().getYsize(), 0.0), out);
			} else if (disc) {
				inside.setItem(0, held.consumeAndReturn(1, player));
				player.awardStat(Stats.PLAY_RECORD);
			}
			tickJukebox(level, region, state, inside);
		}
		return full || disc;
	}

	/** Starts and stops the music when a disc went in or came out, by hand or by a hopper. */
	public static void tickJukebox(ServerLevel level, PixelRegion region, BlockState state, LittleContainer inside) {
		boolean full = !inside.isEmpty();
		if (state.getValue(JukeboxBlock.HAS_RECORD) == full) {
			return;
		}
		put(level, region, state.setValue(JukeboxBlock.HAS_RECORD, full));
		Holder<JukeboxSong> song = song(level, inside);
		if (song == null) {
			stopMusic(level, region);
		} else {
			int id = level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).getId(song.value());
			level.levelEvent(null, LevelEvent.SOUND_PLAY_JUKEBOX_SONG, region.pos(), id);
		}
	}

	/** The game plays one song for each block, so little jukeboxes in the same one share it. */
	static void stopMusic(Level level, PixelRegion region) {
		level.levelEvent(LevelEvent.SOUND_STOP_JUKEBOX_SONG, region.pos(), 0);
	}

	@Nullable
	private static Holder<JukeboxSong> song(Level level, Container inside) {
		return JukeboxSong.fromStack(inside.getItem(0)).orElse(null);
	}

	/** What a comparator reads from a little container. A jukebox tells by the song, not by how full it is. */
	public static int signal(Level level, Container inside) {
		if (inside instanceof LittleContainer little && little.block() instanceof JukeboxBlock) {
			Holder<JukeboxSong> song = song(level, inside);
			return song == null ? 0 : song.value().comparatorOutput();
		}
		if (inside instanceof LittleContainer little && little.block() instanceof CrafterBlock) {
			return little.taken();
		}
		// A chiseled bookshelf tells which slot was used last.
		if (inside instanceof LittleContainer little && little.block() instanceof ChiseledBookShelfBlock) {
			return little.lastSlot + 1;
		}
		return AbstractContainerMenu.getRedstoneSignalFromContainer(inside);
	}
}
