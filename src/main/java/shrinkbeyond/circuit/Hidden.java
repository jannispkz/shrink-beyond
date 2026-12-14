package shrinkbeyond.circuit;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.PixelGrid;

/**
 * The hidden world, where every pixel of the other worlds is a block. A chunk there is a column of one block wide, and a
 * chunk section one block. It is neither as wide nor as high as it needs to be, so blocks a million apart would share a
 * place, which the one that was there first keeps. What is high up continues further to the east. The overworld, the
 * Nether and the End have a row each. Every other world is somewhere in one of those rows, far from where the others
 * are likely to be built.
 */
public final class Hidden {
	public static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, ShrinkBeyond.id("circuits"));

	private static final int HEIGHT = 4064;
	private static final int BOTTOM = -2032;
	/** The lowest pixel of the first stretch of height, where the overworld starts. */
	private static final int FIRST = -64 * PixelGrid.SIZE;
	/** How many blocks in a row fit before they start over. */
	private static final int ROUND = 1 << 20;
	/** The room each stretch of height and each world has to itself, in pixels. */
	private static final int APART = ROUND * PixelGrid.SIZE;

	/** Which block of which world each section of the hidden world stands for right now. */
	private static final Long2ObjectOpenHashMap<Owner> OWNERS = new Long2ObjectOpenHashMap<>();

	public record Owner(ResourceKey<Level> world, BlockPos block) {
	}

	private Hidden() {
	}

	private static boolean hasOwnRow(ResourceKey<Level> world) {
		return world == Level.OVERWORLD || world == Level.NETHER || world == Level.END;
	}

	/** Which row of the hidden world a world is in. */
	private static int row(ResourceKey<Level> world) {
		return world == Level.OVERWORLD ? 0 : world == Level.NETHER ? 1 : world == Level.END ? -1 : Math.floorMod(world.identifier().hashCode(), 3) - 1;
	}

	/** How far to the east of where it would be a world is, in blocks. */
	private static int shift(ResourceKey<Level> world) {
		return hasOwnRow(world) ? 0 : Math.floorMod(world.identifier().hashCode() * 0x9E3779B9, ROUND);
	}

	private static int stretch(BlockPos block) {
		return Math.floorDiv(block.getY() * PixelGrid.SIZE - FIRST, HEIGHT);
	}

	public static boolean has(Level level, BlockPos block) {
		return level.dimension() != WORLD && Math.abs(stretch(block)) <= 1 && !level.isOutsideBuildHeight(block);
	}

	private static int along(int block) {
		return (Math.floorMod(block + ROUND / 2, ROUND) - ROUND / 2) * PixelGrid.SIZE;
	}

	/** Where the first pixel of a block is. */
	public static BlockPos of(ResourceKey<Level> world, BlockPos block) {
		int stretch = stretch(block);
		int y = block.getY() * PixelGrid.SIZE - FIRST - stretch * HEIGHT;
		return new BlockPos(along(block.getX() + shift(world)) + stretch * APART, y + BOTTOM, along(block.getZ()) + row(world) * APART);
	}

	public static BlockPos of(ResourceKey<Level> world, BlockPos block, int index) {
		return of(world, block).offset(index & 15, index >> 8, index >> 4 & 15);
	}

	public static int index(BlockPos hidden) {
		return PixelGrid.index(hidden.getX() & 15, hidden.getY() & 15, hidden.getZ() & 15);
	}

	/** Takes the place of a block in the hidden world. False when another block has it. */
	static boolean claim(ResourceKey<Level> world, BlockPos block) {
		long section = SectionPos.asLong(of(world, block));
		Owner owner = OWNERS.get(section);
		if (owner == null) {
			OWNERS.put(section, new Owner(world, block.immutable()));
			return true;
		}
		return owner.world == world && owner.block.equals(block);
	}

	static void release(ResourceKey<Level> world, BlockPos block) {
		OWNERS.remove(SectionPos.asLong(of(world, block)));
	}

	static void clear() {
		OWNERS.clear();
	}

	@Nullable
	public static Owner owner(BlockPos hidden) {
		return OWNERS.get(SectionPos.asLong(hidden));
	}

	/** The world a spot of the hidden world stands for, and where in it. Null for spots that stand for nothing. */
	@Nullable
	public static Place real(Vec3 hidden) {
		BlockPos at = BlockPos.containing(hidden);
		Owner owner = owner(at);
		// What flies off a little way still belongs to the block next door.
		for (Direction direction : Direction.values()) {
			if (owner == null) {
				owner = owner(at.relative(direction, PixelGrid.SIZE));
			}
		}
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		ServerLevel level = owner == null || server == null ? null : server.getLevel(owner.world);
		if (level == null) {
			return null;
		}
		BlockPos origin = of(owner.world, owner.block);
		Vec3 inside = hidden.subtract(origin.getX(), origin.getY(), origin.getZ()).scale(1.0 / PixelGrid.SIZE);
		return new Place(level, Vec3.atLowerCornerOf(owner.block).add(inside));
	}

	public record Place(ServerLevel level, Vec3 at) {
	}
}
