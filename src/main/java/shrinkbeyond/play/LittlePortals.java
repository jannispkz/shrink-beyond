package shrinkbeyond.play;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;

/**
 * Little Nether portals, which take whoever fits in. They are lit, fall apart and take as long as big ones do, and lead
 * to the nearest little portal on the other side. Where there is none, one is built, as small as the one it came from.
 */
public final class LittlePortals implements Portal {
	private static final LittlePortals LITTLE = new LittlePortals();
	/** How far the game looks for a portal that is already there, in the Nether and everywhere else. */
	private static final int NEAR_IN_NETHER = 16;
	private static final int NEAR = 128;
	/** How far it looks for a place to build one. */
	private static final int BUILDS_WITHIN = 16;
	private static final int WIDE = 2;
	private static final int HIGH = 3;

	private LittlePortals() {
	}

	private static boolean isPortal(BlockState state) {
		return state.is(Blocks.NETHER_PORTAL);
	}

	/** Fills a little frame around this pixel, the way a flame in a big one does. False when there is none. */
	static boolean open(Level level, PixelLevel pixels, BlockPos at) {
		if (level.dimension() != Level.OVERWORLD && level.dimension() != Level.NETHER) {
			return false;
		}
		Optional<PortalShape> frame = PortalShape.findEmptyPortalShape(pixels, at, Direction.Axis.X);
		frame.ifPresent(PortalShape::createPortalBlocks);
		return frame.isPresent();
	}

	/** @param at the pixel of it they are in */
	public static void enter(Entity entity, BlockPos at) {
		if (entity.canUsePortal(false)) {
			entity.setAsInsidePortal(LITTLE, at);
		}
	}

	/** Remembers where there are little portals, to find them from the other side. */
	public static void remember(ServerLevel level, BlockPos pos, PixelGrid grid) {
		if (grid.hasBuilt(LittlePortals::isPortal)) {
			Known known = Known.of(level);
			if (known.blocks.add(pos.asLong())) {
				known.setDirty();
			}
		}
	}

	@Override
	public int getPortalTransitionTime(ServerLevel level, Entity entity) {
		return ((Portal) Blocks.NETHER_PORTAL).getPortalTransitionTime(level, entity);
	}

	@Override
	public Transition getLocalTransition() {
		return Transition.CONFUSION;
	}

	@Nullable
	@Override
	public DimensionTransition getPortalDestination(ServerLevel level, Entity entity, BlockPos at) {
		ServerLevel other = level.getServer().getLevel(level.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
		if (other == null) {
			return null;
		}
		double scale = DimensionType.getTeleportationScale(level.dimensionType(), other.dimensionType());
		BlockPos there = other.getWorldBorder().clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
		Direction.Axis axis = new PixelLevel(level).getBlockState(at).getOptionalValue(NetherPortalBlock.AXIS).orElse(Direction.Axis.X);
		BlockPos found = nearest(other, there);
		BlockPos portal = found == null ? build(other, there, axis) : found;
		if (portal == null) {
			return null;
		}

		PixelLevel pixels = new PixelLevel(other);
		BlockState state = pixels.getBlockState(portal);
		Direction.Axis way = state.getValue(NetherPortalBlock.AXIS);
		BlockUtil.FoundRectangle opening = BlockUtil.getLargestRectangleAround(
			portal, way, PortalShape.MAX_WIDTH, Direction.Axis.Y, PortalShape.MAX_HEIGHT, pixel -> pixels.getBlockState(pixel) == state
		);
		double middle = opening.axis1Size / 2.0;
		Vec3 spot = Vec3.atLowerCornerOf(opening.minCorner).add(way == Direction.Axis.X ? middle : 0.5, 0.0, way == Direction.Axis.X ? 0.5 : middle);
		Vec3 movement = entity.getDeltaMovement();
		return new DimensionTransition(
			other, spot.scale(1.0 / PixelGrid.SIZE), way == axis ? movement : new Vec3(movement.z, movement.y, -movement.x),
			entity.getYRot() + (way == axis ? 0.0F : 90.0F), entity.getXRot(),
			DimensionTransition.PLAY_PORTAL_SOUND.then(arrived -> arrived.placePortalTicket(PixelLevel.blockOf(portal)))
		);
	}

	/** The lowest pixel of the little portal nearest to this block, or null when there is none near. */
	@Nullable
	private static BlockPos nearest(ServerLevel level, BlockPos near) {
		int within = level.dimension() == Level.NETHER ? NEAR_IN_NETHER : NEAR;
		Known known = Known.of(level);
		List<BlockPos> blocks = known.blocks.longStream().mapToObj(BlockPos::of)
			.filter(pos -> Math.abs(pos.getX() - near.getX()) <= within && Math.abs(pos.getZ() - near.getZ()) <= within && level.getWorldBorder().isWithinBounds(pos))
			.sorted(Comparator.<BlockPos>comparingDouble(pos -> pos.distSqr(near)).thenComparingInt(BlockPos::getY))
			.toList();
		for (BlockPos pos : blocks) {
			// Looking loads the land there, as it does for a big one.
			if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
				for (int i = 0; i < PixelGrid.VOLUME; i++) {
					if (isPortal(pixels.grid().get(i))) {
						return first(pos).offset(i & 15, i >> 8, i >> 4 & 15);
					}
				}
			}
			known.blocks.remove(pos.asLong());
			known.setDirty();
		}
		return null;
	}

	private static BlockPos first(BlockPos pos) {
		return new BlockPos(pos.getX() * PixelGrid.SIZE, pos.getY() * PixelGrid.SIZE, pos.getZ() * PixelGrid.SIZE);
	}

	/**
	 * Builds a portal of the smallest size on the ground, as near as there is any. Where there is none it goes on a ledge
	 * of its own, in the air or in the rock.
	 *
	 * @return the lowest pixel of it, or null when it fits nowhere
	 */
	@Nullable
	private static BlockPos build(ServerLevel level, BlockPos near, Direction.Axis axis) {
		BlockPos ground = ground(level, near);
		PixelLevel pixels = new PixelLevel(level);
		BlockPos pos = ground == null ? ledge(level, pixels, near) : ground;
		if (pos == null) {
			return null;
		}
		Direction along = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
		Direction out = along.getClockWise();
		int middle = PixelGrid.SIZE / 2;
		BlockPos corner = first(pos).offset(middle, 1, middle).relative(along, -1);
		if (ground == null) {
			for (int deep = -1; deep <= 1; deep++) {
				for (int across = 0; across < WIDE; across++) {
					for (int up = -1; up < HIGH; up++) {
						pixels.set(corner.relative(along, across).relative(out, deep).above(up), up < 0 ? Pixel.built(Blocks.OBSIDIAN.defaultBlockState()) : Pixel.AIR);
					}
				}
			}
		}
		BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis);
		for (int across = -1; across <= WIDE; across++) {
			for (int up = -1; up <= HIGH; up++) {
				boolean frame = across < 0 || across == WIDE || up < 0 || up == HIGH;
				pixels.set(corner.relative(along, across).above(up), Pixel.built(frame ? Blocks.OBSIDIAN.defaultBlockState() : portal));
			}
		}
		pixels.updateNeighbours();
		return pixels.write() ? corner : null;
	}

	/** The nearest free block on solid ground, or null. */
	@Nullable
	private static BlockPos ground(ServerLevel level, BlockPos near) {
		int roof = level.getMinBuildHeight() + Math.min(level.getHeight(), level.getLogicalHeight()) - 1;
		BlockPos best = null;
		double nearest = Double.MAX_VALUE;
		for (BlockPos column : BlockPos.spiralAround(near, BUILDS_WITHIN, Direction.EAST, Direction.SOUTH)) {
			if (!level.getWorldBorder().isWithinBounds(column)) {
				continue;
			}
			int top = Math.min(roof, level.getChunk(column).getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 1);
			for (int y = top; y > level.getMinBuildHeight(); y--) {
				BlockPos pos = column.atY(y);
				double distance = pos.distSqr(near);
				if (distance < nearest && isFree(level, pos)) {
					best = pos;
					nearest = distance;
				}
			}
		}
		return best;
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		BlockState below = level.getBlockState(pos.below());
		return below.isFaceSturdy(level, pos.below(), Direction.UP) && !below.is(Blocks.MAGMA_BLOCK) && level.isEmptyBlock(pos)
			&& Direction.stream().allMatch(side -> !level.getFluidState(pos.relative(side)).is(FluidTags.LAVA));
	}

	/** Where the game puts a portal that has no ground to stand on: not down in the lava, and not up in the roof. */
	@Nullable
	private static BlockPos ledge(ServerLevel level, PixelLevel pixels, BlockPos near) {
		int lowest = Math.max(level.getMinBuildHeight() + 1, 70);
		int highest = level.getMinBuildHeight() + Math.min(level.getHeight(), level.getLogicalHeight()) - 10;
		for (int y = Mth.clamp(near.getY(), lowest, Math.max(lowest, highest)); y <= highest; y++) {
			if (pixels.canChange(first(near.atY(y)))) {
				return near.atY(y);
			}
		}
		return null;
	}

	/** The blocks with little portals in them. Some may be gone by now. */
	private static final class Known extends SavedData {
		private static final String NAME = "shrinkbeyond_portals";
		private static final String BLOCKS = "blocks";
		private static final SavedData.Factory<Known> FACTORY = new SavedData.Factory<>(Known::new, Known::load, null);

		private final LongSet blocks = new LongOpenHashSet();

		private static Known of(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
		}

		private static Known load(CompoundTag tag, HolderLookup.Provider registries) {
			Known known = new Known();
			for (long pos : tag.getLongArray(BLOCKS)) {
				known.blocks.add(pos);
			}
			return known;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			tag.putLongArray(BLOCKS, this.blocks.toLongArray());
			return tag;
		}
	}
}
