package shrinkbeyond.play;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/** The little brewing stands, campfires and composters in one block of pixels, by the pixel they are. */
public final class PixelStations {
	private static final String KEY = "stations";

	private final Map<Integer, LittleStation> stations = new HashMap<>();
	private final Runnable changed;

	public PixelStations(Runnable changed) {
		this.changed = changed;
	}

	/** What the game's data asks about to tell how long something burns or brews in a station. */
	static LootContext context(ServerLevel level, PixelRegion pixel, BlockState state, Container inside) {
		return new LootContext.Builder(new LootParams.Builder(level)
			.withParameter(LootContextParams.BLOCK_STATE, state)
			.withParameter(LootContextParams.BLOCK_ENTITY, level.getBlockEntity(pixel.pos()))
			.withParameter(LootContextParams.CONTAINER, inside)
			.withParameter(LootContextParams.ORIGIN, pixel.box().getCenter())
			.create(LootContextParamSets.CONTAINER_PROCESS)).create(Optional.empty());
	}

	@Nullable
	private LittleStation create(Block block) {
		if (block == Blocks.BREWING_STAND) {
			return new TinyBrewing(this.changed);
		}
		if (block instanceof CampfireBlock) {
			return new LittleCampfire(block, this.changed);
		}
		return block == Blocks.COMPOSTER ? new LittleComposter() : null;
	}

	/** The inside of the station at this pixel, which looks like this, or null when it is none. */
	@Nullable
	LittleStation at(int index, BlockState state) {
		LittleStation station = this.stations.get(index);
		if (station != null && state.is(station.block())) {
			return station;
		}
		station = this.create(state.getBlock());
		if (station != null) {
			this.stations.put(index, station);
		}
		return station;
	}

	public void tick(ServerLevel level, BlockPos pos, PixelGrid grid) {
		if (this.stations.isEmpty()) {
			return;
		}
		// Changed after going over them all, as changing a pixel looks through them again.
		Map<Integer, BlockState> changes = new HashMap<>();
		this.stations.forEach((index, station) -> {
			BlockState state = grid.get(index);
			if (state.is(station.block())) {
				BlockState after = station.tick(level, new PixelRegion(pos, index, 1), state);
				if (after != state) {
					changes.put(index, after);
				}
			}
		});
		if (!changes.isEmpty()) {
			PixelLevel pixels = new PixelLevel(level);
			changes.forEach((index, state) -> pixels.set(new PixelRegion(pos, index, 1).first(), Pixel.built(state)));
			pixels.updateNeighbours();
			pixels.write();
		}
	}

	/** Empties the stations that are not there any more, or all of them. */
	public void spill(boolean all, Level level, BlockPos pos, PixelGrid grid) {
		this.stations.entrySet().removeIf(entry -> {
			if (!all && grid.get(entry.getKey()).is(entry.getValue().block())) {
				return false;
			}
			entry.getValue().spill(level, new PixelRegion(pos, entry.getKey(), 1));
			return true;
		});
	}

	public void clear() {
		this.stations.clear();
	}

	public void save(CompoundTag tag, HolderGetter.Provider registries) {
		ListTag list = new ListTag();
		this.stations.forEach((index, station) -> {
			CompoundTag saved = station.save(registries);
			saved.putInt("at", index);
			saved.putString("block", BuiltInRegistries.BLOCK.getKey(station.block()).toString());
			list.add(saved);
		});
		if (!list.isEmpty()) {
			tag.put(KEY, list);
		}
	}

	public void load(CompoundTag tag, HolderGetter.Provider registries) {
		this.stations.clear();
		for (Tag entry : tag.getListOrEmpty(KEY)) {
			CompoundTag saved = (CompoundTag) entry;
			LittleStation station = this.create(BuiltInRegistries.BLOCK.getValue(Identifier.parse(saved.getStringOr("block", ""))));
			if (station != null) {
				station.load(saved, registries);
				this.stations.put(saved.getIntOr("at", 0), station);
			}
		}
	}

	/** Goes over everything that lies on a campfire in here, with the pixel it is. */
	public void forEachFood(BiConsumer<Integer, List<ItemStack>> action) {
		this.stations.forEach((index, station) -> {
			if (station instanceof LittleCampfire campfire) {
				action.accept(index, campfire.food());
			}
		});
	}

	/** What lies on the campfire at this pixel, which players can see. */
	public List<ItemStack> foodOn(int index) {
		return this.stations.get(index) instanceof LittleCampfire campfire ? campfire.food() : List.of();
	}

	/** Takes out of what is sent to players everything they have no use for: they only see what cooks. */
	public void forClient(CompoundTag tag) {
		ListTag list = tag.getListOrEmpty(KEY);
		list.removeIf(saved -> !((CompoundTag) saved).getStringOr("block", "").endsWith("campfire"));
	}
}
