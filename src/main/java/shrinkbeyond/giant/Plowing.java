package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.Tags;
import shrinkbeyond.Sounds;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * One of the bigger giants walking into a mountain. What is too tall to step onto gives way, down to the height of their
 * feet. The rest stays, so strolling over the land never leaves a trench, and neither does what they stand on. Rock does
 * not break along a ruler: the edges come out uneven and the sides slope back, with loose stone where it broke.
 */
public final class Plowing {
	/** How far ahead gives way at once, and how long until more does. Pushing through rock is slower than walking. */
	private static final double AHEAD = 3.0;
	private static final int PAUSE = 4;
	private static final float TOO_HARD = 30.0F;
	/** The most that breaks off sideways beyond the room a 16 times giant needs, before the sides start to slope. */
	private static final double RAGGED = 5.0;
	/** How steeply the sides rise, curving up the further out they are. */
	private static final double SLOPE = 1.5;
	/** From the middle of a block to its corner. */
	private static final double CORNER = 0.71;
	/** The same bumps on every visit, so that one shove carries on where the last one broke off. */
	private static final SimplexNoise BUMPS = new SimplexNoise(new LegacyRandomSource(31L));

	private static final Map<UUID, Integer> LAST = new HashMap<>();

	private Plowing() {
	}

	/** The player is walking into something, the way given. */
	public static void shove(ServerPlayer giant, double x, double z) {
		Vec3 way = new Vec3(x, 0.0, z).normalize();
		if (!GiantSize.isHuge(giant) || GiantSize.isChanging(giant) || !giant.isAlive() || giant.isSpectator()
			|| !Stomping.isBreaking(giant) || Company.isCareful(giant) || !(way.lengthSqr() > 0.5) || Earthworks.isPlowing(giant)) {
			return;
		}
		int now = giant.level().getServer().getTickCount();
		Integer last = LAST.get(giant.getUUID());
		if (last != null && now >= last && now - last < PAUSE) {
			return;
		}
		LAST.put(giant.getUUID(), now);

		ServerLevel level = giant.level();
		double scale = GiantSize.scaleOf(giant);
		double feet = giant.getY();
		int floor = Mth.floor(feet + 0.01);
		// The biggest are drawn wider and taller than the part of them that bumps into things.
		double half = Math.max(giant.getBbWidth() * 0.5, scale * 0.25);
		int tall = Mth.ceil(1.8 * scale);
		// A mountain with its top this close comes down from the top. Deeper in, they leave a hole their own shape.
		int reach = (int) Math.min(128.0, scale * 4.0);
		// How far out the sides go on sloping. The biggest cut into higher mountains.
		double spread = scale > GiantSize.HUGE * 1.01 ? 9.0 : 6.0;
		// Half the way through, measured across it. Walking at a slant, their square body takes up more.
		double wide = half * (Math.abs(way.x) + Math.abs(way.z));
		double front = wide + AHEAD;
		// A bigger giant breaks off bigger pieces.
		double rough = Math.sqrt(scale / GiantSize.HUGE);
		double furthest = Math.max(front, wide) + RAGGED * rough + spread;

		double at = giant.getX();
		double over = giant.getZ();
		float step = giant.maxUpStep();
		boolean[] gone = {false};
		List<int[]> within = new ArrayList<>();
		for (int column = Mth.floor(at - furthest); column <= Mth.floor(at + furthest); column++) {
			for (int row = Mth.floor(over - furthest); row <= Mth.floor(over + furthest); row++) {
				within.add(new int[] {column, row});
			}
		}
		// The nearest first, so that the way ahead of their feet opens at once.
		within.sort(Comparator.comparingDouble(spot -> Mth.square(spot[0] + 0.5 - at) + Mth.square(spot[1] + 0.5 - over)));

		List<IntSupplier> columns = new ArrayList<>();
		for (int[] spot : within) {
			int column = spot[0];
			int row = spot[1];
			double coarse = BUMPS.get(column * 0.13 / rough, row * 0.13 / rough);
			double fine = BUMPS.get(column * 0.45 / rough + 40.0, row * 0.45 / rough);
			double x1 = column + 0.5 - at;
			double z1 = row + 0.5 - over;
			double along = x1 * way.x + z1 * way.z;
			double edge = Math.clamp(2.0 + 3.5 * coarse + 1.5 * fine, 0.0, RAGGED) * rough;
			// How far to the side of the broken edge this column is.
			double past = Math.max(0.0, Math.abs(x1 * way.z - z1 * way.x) - CORNER - wide - edge);
			// Ahead the break is uneven but never slanted: what is left there has to stay too tall to step onto.
			if (along < -wide - CORNER || along > front + edge || past > spread || past > 0.0 && along > front) {
				continue;
			}
			columns.add(() -> {
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(column, 0, row);
				if (!level.isLoaded(pos)) {
					return 1;
				}
				int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column, row);
				if (!isInTheWay(level, pos, floor, Math.min(surface, floor + tall), feet, step)) {
					return Math.max(1, Math.min(surface, floor + tall) - floor);
				}
				int slope = past > 0.0 ? Math.max(0, (int) Math.round(past * past * SLOPE + (4.0 * fine + 3.0 * coarse) * rough)) : 0;
				// Under a roof of bedrock there is no top to come down from, however close the roof is.
				boolean open = !level.dimensionType().hasCeiling() && surface - floor <= reach;
				// The sides never come down to something they could step onto, or the path would climb up there.
				int from = open && past > 0.0 ? floor + Mth.ceil(step) + 1 + slope : floor;
				int to = open ? surface : floor + tall + (int) Math.round(2.0 + 2.0 * coarse) - slope;

				// From the top down, so that sand does not fall into what has just been cleared.
				int lowest = Integer.MAX_VALUE;
				int work = Math.max(1, to - from);
				for (int y = to - 1; y >= from; y--) {
					pos.set(column, y, row);
					BlockState state = level.getBlockState(pos);
					if (!isBreakable(level, pos, state) || top(level, pos, state) <= feet + 0.01 || !Crushing.mayBreak(giant, pos)) {
						continue;
					}
					gone[0] = true;
					lowest = y;
					work += Earthworks.TAKEN;
					remove(giant, pos, state);
				}
				if (lowest != Integer.MAX_VALUE) {
					crumble(giant, pos.set(column, lowest - 1, row));
				}
				return work;
			});
		}
		Earthworks.start(giant, true, columns);
		if (gone[0]) {
			// Loud enough to reach their own ears, far above.
			level.playSound(null, giant.getX() + way.x * half, feet + 1.0, giant.getZ() + way.z * half, Sounds.of(SoundEvents.STONE.breakSound()),
				SoundSource.BLOCKS, (float) Math.max(4.0, scale / 6.0), 0.5F);
		}
	}

	private static void remove(ServerPlayer giant, BlockPos pos, BlockState state) {
		ServerLevel level = giant.level();
		if (state.is(Tags.Blocks.ORES) || state.hasBlockEntity() && !(state.getBlock() instanceof PixelBlock)) {
			// Nobody loses what was in the ground, or in a chest.
			level.destroyBlock(pos, true, giant);
			return;
		}
		// No flying rubble here. It would land in the way, and the path would go on top of it.
		if (level.getRandom().nextInt(40) == 0) {
			level.levelEvent(2001, pos, Block.getId(state));
		}
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
	}

	/** Some of what is left lies loose, so that the break does not look cut. Nothing gets higher or lower. */
	private static void crumble(ServerPlayer giant, BlockPos pos) {
		ServerLevel level = giant.level();
		BlockState state = level.getBlockState(pos);
		int roll = level.getRandom().nextInt(10);
		if (roll >= 4) {
			return;
		}
		Block loose = state.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE
			: state.is(BlockTags.BASE_STONE_OVERWORLD) ? roll == 0 ? Blocks.GRAVEL : Blocks.COBBLESTONE
			: state.is(Blocks.DIRT) ? Blocks.COARSE_DIRT : null;
		if (loose != null && Crushing.mayBreak(giant, pos)) {
			level.setBlock(pos, loose.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	/** Whether the ground or rock in this column reaches too high to step onto. Anything else they walk through anyway. */
	private static boolean isInTheWay(ServerLevel level, BlockPos.MutableBlockPos pos, int floor, int ceiling, double feet, float step) {
		for (int y = ceiling - 1; y >= floor; y--) {
			pos.setY(y);
			BlockState state = level.getBlockState(pos);
			if (isBreakable(level, pos, state) && !Crushing.isPassable(state, level, pos) && !state.getCollisionShape(level, pos).isEmpty()) {
				return top(level, pos, state) - feet > step;
			}
		}
		return false;
	}

	private static boolean isBreakable(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
			return false;
		}
		// What friends built tiny is left to the rules for buildings.
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().hasBuildings()) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0.0F && hardness < TOO_HARD;
	}

	private static double top(ServerLevel level, BlockPos pos, BlockState state) {
		VoxelShape shape = state.getCollisionShape(level, pos);
		return pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y));
	}
}
