package shrinkbeyond.interact;

import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Where the holes are in blocks that have nowhere of their own to keep them, like levers, doors, rails and cauldrons.
 * Both the server and every game keep them with their world. See {@link Fixtures} for what the holes mean.
 */
public final class Holes {
	private static final String NAME = "shrinkbeyond_holes";

	/**
	 * The holes of one block. Never changed in place, since chunks are drawn on other threads.
	 *
	 * @param left what is left of it for every way it has been turned or switched, worked out when needed
	 */
	public record Dug(Block block, BitSet pixels, Map<BlockState, PixelGrid> left) {
		public Dug(Block block, BitSet pixels) {
			this(block, pixels, new ConcurrentHashMap<>());
		}
	}

	/** Added to every world. */
	public interface Holder {
		Map<Long, Dug> shrinkbeyond$holes();
	}

	/** Blocks that broke this tick, because the game only works out what they drop once they are gone. */
	private static final Map<ServerLevel, Map<Long, Dug>> GONE = new WeakHashMap<>();
	/** Cauldrons with holes that may be running out, and for how many ticks each has been. */
	private static final Map<ServerLevel, Map<BlockPos, Integer>> POURING = new WeakHashMap<>();

	private Holes() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
			if (event.getLevel() instanceof ServerLevel level) {
				load(level);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ChunkWatchEvent.Watch event) -> {
			ChunkPos chunk = event.getPos();
			all(event.getLevel()).forEach((pos, dug) -> {
				if (chunk.equals(new ChunkPos(BlockPos.of(pos)))) {
					Network.sendTo(event.getPlayer(), message(pos, dug));
				}
			});
		});
		// A game forgets them with the chunk, and hears about them again when it comes back.
		MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
			if (event.getLevel() instanceof Level level && level.isClientSide) {
				ChunkPos chunk = event.getChunk().getPos();
				all(level).keySet().removeIf(pos -> chunk.equals(new ChunkPos(BlockPos.of(pos))));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> {
			GONE.clear();
			pour();
		});
	}

	private static void mayPour(ServerLevel level, BlockPos pos) {
		POURING.computeIfAbsent(level, key -> new HashMap<>()).putIfAbsent(pos.immutable(), 0);
	}

	/** Lets the cauldrons run. Copies, since a block that changes can add to what is being gone through. */
	private static void pour() {
		for (ServerLevel level : List.copyOf(POURING.keySet())) {
			Map<BlockPos, Integer> spots = POURING.get(level);
			for (BlockPos pos : List.copyOf(spots.keySet())) {
				if (!level.isLoaded(pos)) {
					continue;
				}
				int ticks = Fixtures.pour(level, pos, spots.get(pos));
				if (ticks < 0) {
					spots.remove(pos);
				} else {
					spots.put(pos, ticks);
				}
			}
		}
	}

	/**
	 * The block holes are kept for: a cauldron or flower pot stays the same one whatever is in it, and copper the
	 * same door or trapdoor as it weathers, is scraped or is waxed.
	 */
	public static Block kind(Block block) {
		return block instanceof AbstractCauldronBlock ? Blocks.CAULDRON : block instanceof FlowerPotBlock ? Blocks.FLOWER_POT
			: WeatheringCopper.getFirst(HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(block, block));
	}

	private static Map<Long, Dug> all(Level level) {
		return ((Holder) level).shrinkbeyond$holes();
	}

	/** The holes of the block at this spot, or null when it has none. */
	@Nullable
	public static Dug at(BlockGetter level, BlockPos pos, BlockState state) {
		Level world = level instanceof Level own ? own : level instanceof LevelChunk chunk ? chunk.getLevel() : null;
		if (world == null) {
			return null;
		}
		Dug dug = all(world).get(pos.asLong());
		return dug != null && dug.block() == kind(state.getBlock()) ? dug : null;
	}

	/** Like {@link #at}, also for a block that just broke. */
	@Nullable
	public static Dug last(ServerLevel level, BlockPos pos, BlockState state) {
		Dug dug = at(level, pos, state);
		if (dug == null) {
			dug = GONE.getOrDefault(level, Map.of()).get(pos.asLong());
		}
		return dug != null && dug.block() == kind(state.getBlock()) ? dug : null;
	}

	/** Gives the block at this spot these holes, and tells everyone who can see it. */
	public static void set(ServerLevel level, BlockPos pos, Block block, BitSet pixels) {
		Dug dug = new Dug(kind(block), pixels);
		if (pixels.isEmpty()) {
			all(level).remove(pos.asLong());
		} else {
			all(level).put(pos.asLong(), dug);
		}
		saved(level).setDirty();
		tell(level, pos, dug);
		if (dug.block() == Blocks.CAULDRON) {
			mayPour(level, pos);
		}
	}

	/** Called before a block changes. Holes belong to the block they are in, and go with it. */
	public static void changing(ServerLevel level, BlockPos pos, BlockState to) {
		Map<Long, Dug> holes = all(level);
		if (holes.isEmpty()) {
			return;
		}
		Dug dug = holes.get(pos.asLong());
		if (dug != null && to.getBlock() instanceof AbstractCauldronBlock && to.getBlock() != Blocks.CAULDRON) {
			mayPour(level, pos);
		}
		if (dug != null && dug.block() != kind(to.getBlock())) {
			holes.remove(pos.asLong());
			GONE.computeIfAbsent(level, key -> new HashMap<>()).put(pos.asLong(), dug);
			saved(level).setDirty();
			tell(level, pos, new Dug(dug.block(), new BitSet()));
		}
	}

	/** A message from the server arrived in this world. */
	public static void receive(Level level, BlockPos pos, Block block, BitSet pixels) {
		if (pixels.isEmpty()) {
			all(level).remove(pos.asLong());
		} else {
			all(level).put(pos.asLong(), new Dug(block, pixels));
		}
	}

	private static void tell(ServerLevel level, BlockPos pos, Dug dug) {
		Network.HoleChange message = message(pos.asLong(), dug);
		level.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false).forEach(player -> Network.sendTo(player, message));
	}

	private static Network.HoleChange message(long pos, Dug dug) {
		return new Network.HoleChange(BlockPos.of(pos), BuiltInRegistries.BLOCK.getId(dug.block()), dug.pixels().toLongArray());
	}

	private static SavedData saved(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(factory(level), NAME);
	}

	private static void load(ServerLevel level) {
		saved(level);
		// Whatever was still running out when the world was left.
		all(level).forEach((pos, dug) -> {
			if (dug.block() == Blocks.CAULDRON) {
				mayPour(level, BlockPos.of(pos));
			}
		});
	}

	private static SavedData.Factory<Saved> factory(ServerLevel level) {
		Map<Long, Dug> holes = all(level);
		return new SavedData.Factory<>(() -> new Saved(holes), (tag, registries) -> Saved.read(holes, tag), null);
	}

	/** Writes the holes of a world to its save. */
	private static final class Saved extends SavedData {
		private final Map<Long, Dug> holes;

		Saved(Map<Long, Dug> holes) {
			this.holes = holes;
		}

		static Saved read(Map<Long, Dug> holes, CompoundTag tag) {
			ListTag list = tag.getList("blocks", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag one = list.getCompound(i);
				BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(one.getString("block")))
					.ifPresent(block -> holes.put(one.getLong("pos"), new Dug(kind(block), Shells.unpack(one.getIntArray("pixels")))));
			}
			return new Saved(holes);
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			ListTag list = new ListTag();
			this.holes.forEach((pos, dug) -> {
				CompoundTag one = new CompoundTag();
				one.putLong("pos", pos);
				one.putString("block", BuiltInRegistries.BLOCK.getKey(dug.block()).toString());
				one.putIntArray("pixels", dug.pixels().stream().toArray());
				list.add(one);
			});
			tag.put("blocks", list);
			return tag;
		}
	}
}
