package shrinkbeyond.giant;

import java.util.HashMap;
import java.util.Iterator;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;

/** Boot shaped dents in soft ground, made of pixels, where a giant lands from a jump. They fill up again after a few minutes. */
public final class Footprints extends SavedData {
	private static final long HEALS_AFTER = 20 * 60 * 3;
	private static final String NAME = "shrinkbeyond_footprints";
	/** Anything harder than this keeps its shape. */
	private static final float SOFT = 0.8F;
	private static final SavedData.Factory<Footprints> FACTORY = new SavedData.Factory<>(Footprints::new, Footprints::load, null);

	/** What was there before, and how many pixels were left, to notice when someone else changed it. */
	private record Print(BlockState before, int pixels, long healsAt) {
	}

	private final Map<BlockPos, Print> prints = new HashMap<>();

	private Footprints() {
	}

	/**
	 * @param yaw which way the toes point
	 * @param depth in pixels
	 */
	static void stamp(ServerPlayer giant, Vec3 foot, float yaw, double scale, int depth) {
		ServerLevel level = giant.serverLevel();
		double width = 0.25 * scale;
		double length = 0.36 * scale;
		double sin = Mth.sin(yaw * Mth.DEG_TO_RAD);
		double cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
		double reach = Math.max(width, length) * 0.75;
		int ground = Mth.floor(foot.y - 0.5);
		for (int x = Mth.floor(foot.x - reach); x <= Mth.floor(foot.x + reach); x++) {
			for (int z = Mth.floor(foot.z - reach); z <= Mth.floor(foot.z + reach); z++) {
				if (!isTouched(x, z, foot, sin, cos, width, length)) {
					continue;
				}
				BlockPos pos = surface(giant, new BlockPos(x, ground, z));
				if (pos != null) {
					press(giant, pos, foot, sin, cos, width, length, depth);
				}
			}
		}
	}

	/** The soft block that holds up this spot, or null. Snow lying on top of it is trodden flat. */
	private static BlockPos surface(ServerPlayer giant, BlockPos middle) {
		ServerLevel level = giant.serverLevel();
		for (int up = 1; up >= -1; up--) {
			BlockPos pos = middle.above(up);
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof SnowLayerBlock) {
				if (Crushing.mayBreak(giant, pos)) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
				continue;
			}
			if (!state.getCollisionShape(level, pos).isEmpty()) {
				return isSoft(level, pos, state) && Crushing.mayBreak(giant, pos) ? pos : null;
			}
		}
		return null;
	}

	private static boolean isSoft(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof PixelBlock) {
			return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels
				&& !pixels.grid().hasBuildings()
				&& isSoftKind(pixels.grid().mainMaterial());
		}
		return Pixels.isMaterial(state) && isSoftKind(state);
	}

	private static boolean isSoftKind(BlockState state) {
		// A field is not dented. Landing on it turns it back into dirt instead, see Stomping.
		return Crushing.isGround(state) && !state.is(BlockTags.ICE) && !state.is(Blocks.FARMLAND) && state.getBlock().defaultDestroyTime() <= SOFT;
	}

	/** Whether any part of this column of blocks is under the boot. */
	private static boolean isTouched(int x, int z, Vec3 foot, double sin, double cos, double width, double length) {
		for (int px = 0; px <= 4; px++) {
			for (int pz = 0; pz <= 4; pz++) {
				if (isUnderBoot(x + px / 4.0 - foot.x, z + pz / 4.0 - foot.z, sin, cos, width, length)) {
					return true;
				}
			}
		}
		return false;
	}

	/** A rounded front, a gap, and a heel. */
	static boolean isUnderBoot(double x, double z, double sin, double cos, double width, double length) {
		double forward = (z * cos - x * sin) / length;
		double sideways = (-x * cos - z * sin) / width;
		return rounded(sideways / 0.5, (forward - 0.23) / 0.27) || rounded(sideways / 0.43, (forward + 0.33) / 0.17);
	}

	private static boolean rounded(double x, double y) {
		return x * x * x * x + y * y * y * y <= 1.0;
	}

	private static void press(ServerPlayer giant, BlockPos pos, Vec3 foot, double sin, double cos, double width, double length, int depth) {
		ServerLevel level = giant.serverLevel();
		BlockState state = level.getBlockState(pos);
		PixelGrid grid = Pixels.read(level, pos);
		if (grid == null) {
			return;
		}
		PixelGrid.Editor edit = grid.edit();
		boolean changed = false;
		for (int x = 0; x < PixelGrid.SIZE; x++) {
			for (int z = 0; z < PixelGrid.SIZE; z++) {
				if (!isUnderBoot(pos.getX() + (x + 0.5) / PixelGrid.SIZE - foot.x, pos.getZ() + (z + 0.5) / PixelGrid.SIZE - foot.z, sin, cos, width, length)) {
					continue;
				}
				for (int y = PixelGrid.SIZE - depth; y < PixelGrid.SIZE; y++) {
					if (grid.isFilled(x, y, z)) {
						edit.set(PixelGrid.index(x, y, z), Blocks.AIR.defaultBlockState());
						changed = true;
					}
				}
			}
		}
		if (!changed) {
			return;
		}

		PixelGrid pressed = edit.build();
		Pixels.write(level, pos, pressed);
		of(level).remember(pos.immutable(), state, grid.count(), pressed.count(), level.getGameTime() + HEALS_AFTER);
		BlockPos above = pos.above();
		BlockState plant = level.getBlockState(above);
		if (!plant.isAir() && plant.getFluidState().isEmpty() && Crushing.isCrushable(plant, level, above) && plant.getCollisionShape(level, above).isEmpty()
			&& Crushing.mayBreak(giant, above)) {
			level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
		}
	}

	private void remember(BlockPos pos, BlockState state, int pixelsBefore, int pixelsAfter, long healsAt) {
		Print print = this.prints.get(pos);
		// Whatever someone dug or built themselves stays the way they left it.
		boolean untouched = print == null ? !(state.getBlock() instanceof PixelBlock) : print.pixels == pixelsBefore;
		if (untouched) {
			this.prints.put(pos, new Print(print == null ? state : print.before, pixelsAfter, healsAt));
		} else {
			this.prints.remove(pos);
		}
		this.setDirty();
	}

	/** What this block was before a giant trod it flat, or null when it is something else by now. */
	@Nullable
	public static BlockState before(ServerLevel level, BlockPos pos, PixelGrid grid) {
		Footprints footprints = level.getDataStorage().get(FACTORY, NAME);
		Print print = footprints == null ? null : footprints.prints.get(pos);
		return print != null && print.pixels == grid.count() && !grid.hasBuildings() ? print.before : null;
	}

	static void heal(ServerLevel level) {
		Footprints footprints = level.getDataStorage().get(FACTORY, NAME);
		if (footprints != null) {
			footprints.heal(level, level.getGameTime());
		}
	}

	/** Fills the footprints that are due at the given time. */
	public void heal(ServerLevel level, long time) {
		Iterator<Map.Entry<BlockPos, Print>> entries = this.prints.entrySet().iterator();
		while (entries.hasNext()) {
			Map.Entry<BlockPos, Print> entry = entries.next();
			BlockPos pos = entry.getKey();
			Print print = entry.getValue();
			// Not while someone small is standing in there.
			if (print.healsAt > time || !level.isLoaded(pos) || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) {
				continue;
			}
			if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().count() == print.pixels && !pixels.grid().hasBuildings()) {
				level.setBlock(pos, print.before, Block.UPDATE_ALL);
			}
			entries.remove();
			this.setDirty();
		}
	}

	public static Footprints of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	private static Footprints load(CompoundTag tag, HolderLookup.Provider registries) {
		Footprints footprints = new Footprints();
		HolderGetter<Block> blocks = registries.lookupOrThrow(Registries.BLOCK);
		for (Tag entry : tag.getList("prints", Tag.TAG_COMPOUND)) {
			CompoundTag print = (CompoundTag) entry;
			footprints.prints.put(
				BlockPos.of(print.getLong("pos")),
				new Print(NbtUtils.readBlockState(blocks, print.getCompound("before")), print.getInt("pixels"), print.getLong("heals_at"))
			);
		}
		return footprints;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		this.prints.forEach((pos, print) -> {
			CompoundTag saved = new CompoundTag();
			saved.putLong("pos", pos.asLong());
			saved.put("before", NbtUtils.writeBlockState(print.before));
			saved.putInt("pixels", print.pixels);
			saved.putLong("heals_at", print.healsAt);
			list.add(saved);
		});
		tag.put("prints", list);
		return tag;
	}
}
