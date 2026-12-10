package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Without the sun it freezes, also where it never snows: water turns to ice from the edges, and snow settles on
 * everything. What froze that way melts again once the sun is back, so nothing stays changed.
 */
public final class Frost extends SavedData {
	private static final int MELT_PER_TICK = 40;
	private static final String NAME = "shrinkbeyond_frost";
	private static final SavedData.Factory<Frost> FACTORY = new SavedData.Factory<>(Frost::new, Frost::load, null);

	/** What was where snow and ice are now. */
	private final Map<BlockPos, BlockState> frozen = new LinkedHashMap<>();

	private Frost() {
	}

	/**
	 * The game's look at one column of blocks for snow and ice, done here instead where it is normally too warm for
	 * either. Returns false where the game should do it itself.
	 */
	public static boolean precipitate(ServerLevel level, BlockPos column) {
		if (!SkyBodies.isSnowing(level)) {
			return false;
		}
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
		if (!level.getBiome(top).value().warmEnoughToRain(top)) {
			return false;
		}
		BlockPos below = top.below();
		if (!level.isAreaLoaded(below, 1)) {
			return true;
		}
		BlockState surface = level.getBlockState(below);
		if (surface.getBlock() instanceof LiquidBlock && level.getFluidState(below).getType() == Fluids.WATER
			&& level.getBrightness(LightLayer.BLOCK, below) < 10
			&& !(level.isWaterAt(below.west()) && level.isWaterAt(below.east()) && level.isWaterAt(below.north()) && level.isWaterAt(below.south()))) {
			freeze(level, below, Blocks.ICE.defaultBlockState());
		}
		if (level.getLevelData().isRaining() && level.getBlockState(top).isAir() && level.getBrightness(LightLayer.BLOCK, top) < 10
			&& Blocks.SNOW.defaultBlockState().canSurvive(level, top)) {
			freeze(level, top, Blocks.SNOW.defaultBlockState());
		}
		return true;
	}

	private static void freeze(ServerLevel level, BlockPos pos, BlockState into) {
		Frost frost = level.getDataStorage().computeIfAbsent(FACTORY, NAME);
		frost.frozen.put(pos.immutable(), level.getBlockState(pos));
		frost.setDirty();
		level.setBlockAndUpdate(pos, into);
	}

	/** Melts a bit of it, while the sun is up. */
	public static void thaw(ServerLevel level) {
		if (SkyBodies.isGone(true)) {
			return;
		}
		Frost frost = level.getDataStorage().get(FACTORY, NAME);
		if (frost == null || frost.frozen.isEmpty()) {
			return;
		}
		// What is not loaded right now goes to the back of the line.
		List<Map.Entry<BlockPos, BlockState>> later = new ArrayList<>();
		Iterator<Map.Entry<BlockPos, BlockState>> entries = frost.frozen.entrySet().iterator();
		for (int looked = 0; looked < MELT_PER_TICK && entries.hasNext(); looked++) {
			Map.Entry<BlockPos, BlockState> entry = entries.next();
			BlockPos pos = entry.getKey();
			if (!level.isLoaded(pos)) {
				later.add(Map.entry(pos, entry.getValue()));
			} else {
				BlockState now = level.getBlockState(pos);
				// Not what someone has built there since.
				if (now.is(Blocks.SNOW) || now.is(Blocks.ICE)) {
					level.setBlock(pos, entry.getValue(), Block.UPDATE_ALL);
				}
			}
			entries.remove();
		}
		later.forEach(entry -> frost.frozen.put(entry.getKey(), entry.getValue()));
		frost.setDirty();
	}

	private static Frost load(CompoundTag tag, HolderLookup.Provider registries) {
		Frost frost = new Frost();
		HolderGetter<Block> blocks = registries.lookupOrThrow(Registries.BLOCK);
		for (Tag entry : tag.getList("frozen", Tag.TAG_COMPOUND)) {
			CompoundTag saved = (CompoundTag) entry;
			frost.frozen.put(BlockPos.of(saved.getLong("pos")), NbtUtils.readBlockState(blocks, saved.getCompound("before")));
		}
		return frost;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		this.frozen.forEach((pos, before) -> {
			CompoundTag saved = new CompoundTag();
			saved.putLong("pos", pos.asLong());
			saved.put("before", NbtUtils.writeBlockState(before));
			list.add(saved);
		});
		tag.put("frozen", list);
		return tag;
	}
}
