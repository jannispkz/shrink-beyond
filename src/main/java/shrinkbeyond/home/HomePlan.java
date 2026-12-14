package shrinkbeyond.home;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;

/**
 * One block to build in, with places in it counted from 0 to 15. Everything is planned with the front to the south,
 * which is 15, and turned from there. What is in front of it goes on from 16 to 31.
 */
final class HomePlan {
	private final PixelLevel pixels;
	private final BlockPos block;
	private final Rotation rotation;
	private final boolean mirrored;
	/** Where the chest with the loot is, the way the block counts its pixels. */
	private int chest = -1;

	HomePlan(PixelLevel pixels, BlockPos block, Direction front, boolean mirrored) {
		this.pixels = pixels;
		this.block = block;
		this.mirrored = mirrored;
		this.rotation = switch (front) {
			case WEST -> Rotation.CLOCKWISE_90;
			case NORTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	/** Where in the world this place is, in pixels. */
	BlockPos at(int x, int y, int z) {
		int across = this.mirrored ? 15 - x : x;
		BlockPos corner = new BlockPos(this.block.getX() << 4, this.block.getY() << 4, this.block.getZ() << 4);
		return switch (this.rotation) {
			case CLOCKWISE_90 -> corner.offset(15 - z, y, across);
			case CLOCKWISE_180 -> corner.offset(15 - across, y, 15 - z);
			case COUNTERCLOCKWISE_90 -> corner.offset(z, y, 15 - across);
			case NONE -> corner.offset(across, y, z);
		};
	}

	/** The same place the way the block counts its pixels. */
	int index(int x, int y, int z) {
		BlockPos at = this.at(x, y, z);
		return PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15);
	}

	void put(int x, int y, int z, BlockState state) {
		this.pixels.set(this.at(x, y, z), Pixel.built((this.mirrored ? state.mirror(Mirror.FRONT_BACK) : state).rotate(this.rotation)));
	}

	void put(int x, int y, int z, Block block) {
		this.put(x, y, z, block.defaultBlockState());
	}

	BlockState get(int x, int y, int z) {
		return this.pixels.pixel(this.at(x, y, z)).state();
	}

	void chest(int x, int y, int z, Direction front) {
		this.put(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front));
		this.chest = this.index(x, y, z);
	}

	int chest() {
		return this.chest;
	}

	/** @param head which way the head of it points, which is at this place */
	void bed(int x, int y, int z, Direction head, Block bed) {
		BlockState half = bed.defaultBlockState().setValue(AbstractBedBlock.FACING, head);
		this.put(x, y, z, half.setValue(AbstractBedBlock.PART, BedPart.HEAD));
		this.put(x - head.getStepX(), y, z - head.getStepZ(), half.setValue(AbstractBedBlock.PART, BedPart.FOOT));
	}

	/** @param away which way someone on it looks away from the wall */
	void ladder(int x, int fromY, int toY, int z, Direction away) {
		for (int y = fromY; y <= toY; y++) {
			this.put(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, away));
		}
	}

	void torch(int x, int y, int z, Direction away) {
		this.put(x, y, z, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, away));
	}

	/** A lantern on a chain that comes down from the ceiling. */
	void hang(int x, int y, int z) {
		int ceiling = this.ceiling(x, y, z);
		for (int up = y + 1; up < ceiling; up++) {
			this.put(x, up, z, Blocks.IRON_CHAIN);
		}
		this.put(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	void candles(int x, int y, int z, Block candle, int count) {
		this.put(x, y, z, candle.defaultBlockState().setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true));
	}

	/** Half a block high, at the top, which makes a table or a shelf. */
	void board(int x, int y, int z, Block slab) {
		this.put(x, y, z, slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
	}

	/** A log that lies on its side. */
	void lying(int x, int y, int z, Block log, Direction.Axis along) {
		this.put(x, y, z, log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, along));
	}

	/** @param back which way the high side of it is: the back of a chair, or where stairs lead up to */
	void stairs(int x, int y, int z, Block stairs, Direction back) {
		this.put(x, y, z, stairs.defaultBlockState().setValue(StairBlock.FACING, back));
	}

	/** Something with a front, like a furnace. */
	void facing(int x, int y, int z, Block block, Direction front) {
		BlockState state = block.defaultBlockState();
		this.put(x, y, z, state.hasProperty(BlockStateProperties.FACING)
			? state.setValue(BlockStateProperties.FACING, front) : state.setValue(BlockStateProperties.HORIZONTAL_FACING, front));
	}

	/** One of two blocks, like on a board for chess. */
	void checkered(int fromX, int y, int fromZ, int toX, int toZ, Block one, Block other) {
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				this.put(x, y, z, (x + z & 1) == 0 ? one : other);
			}
		}
	}

	void fill(int fromX, int fromY, int fromZ, int toX, int toY, int toZ, Block block) {
		for (BlockPos spot : BlockPos.betweenClosed(fromX, fromY, fromZ, toX, toY, toZ)) {
			this.put(spot.getX(), spot.getY(), spot.getZ(), block);
		}
	}

	void dig(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
		for (BlockPos spot : BlockPos.betweenClosed(fromX, fromY, fromZ, toX, toY, toZ)) {
			this.pixels.set(this.at(spot.getX(), spot.getY(), spot.getZ()), Pixel.AIR);
		}
	}

	boolean isFree(int x, int y, int z) {
		return this.pixels.pixel(this.at(x, y, z)).isAir();
	}

	/** Whether somebody put a little block here, instead of it being a piece of the big one. */
	boolean isBuilt(int x, int y, int z) {
		return this.pixels.pixel(this.at(x, y, z)).isBuilt();
	}

	/** Changes the block that is here, the way it stands there already. */
	void change(int x, int y, int z, BlockState state) {
		this.pixels.set(this.at(x, y, z), Pixel.built(state));
	}

	/** Whether there is a roof above here. */
	boolean isCovered(int x, int y, int z) {
		return !this.isFree(x, this.ceiling(x, y, z), z);
	}

	/** The first place above this one that is not free. */
	int ceiling(int x, int y, int z) {
		int up = y + 1;
		while (up < 15 && this.isFree(x, up, z)) {
			up++;
		}
		return up;
	}

	/** Somewhere in the home with a floor and enough room around it for something with eight legs. */
	@Nullable
	BlockPos roomForSpider(RandomSource random) {
		List<BlockPos> free = new ArrayList<>();
		for (BlockPos spot : BlockPos.betweenClosed(2, 0, 2, 13, 13, 12)) {
			int x = spot.getX();
			int y = spot.getY();
			int z = spot.getZ();
			if (this.isFree(x, y - 1, z) || !this.get(x, y - 1, z).canOcclude()) {
				continue;
			}
			boolean fits = true;
			for (int i = 0; i < 9 && fits; i++) {
				// Fences reach further up than they look.
				fits = this.isFree(x - 1 + i % 3, y, z - 1 + i / 3) && !(this.get(x - 1 + i % 3, y - 1, z - 1 + i / 3).getBlock() instanceof FenceBlock);
			}
			if (fits && this.isCovered(x, y, z)) {
				free.add(this.at(x, y, z));
			}
		}
		return free.isEmpty() ? null : Util.getRandom(free, random);
	}

	/** @param in which way someone goes who comes in by it */
	void door(int x, int y, int z, Block door, Direction in) {
		BlockState half = door.defaultBlockState().setValue(DoorBlock.FACING, in);
		this.put(x, y, z, half.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		this.put(x, y + 1, z, half.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	/** Lets fences and panes reach for each other and for the walls, and puts it all in the world. */
	boolean build() {
		for (BlockPos at : List.copyOf(this.pixels.after().keySet())) {
			Pixel pixel = this.pixels.pixel(at);
			if (pixel.isBuilt()) {
				this.pixels.set(at, Pixel.built(Block.updateFromNeighbourShapes(pixel.state(), this.pixels, at)));
			}
		}
		this.pixels.updateNeighbours();
		return this.pixels.write();
	}
}
