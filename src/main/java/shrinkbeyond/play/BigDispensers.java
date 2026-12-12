package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RootedDirtBlock;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/**
 * A big dispenser does the tiny thing with a tiny thing, somewhere in the block in front of it. What it needs to find
 * there, like a little rail or little TNT, it finds as near to its mouth as there is one.
 */
public final class BigDispensers {
	private BigDispensers() {
	}

	/** What is left in the slot after doing it, or null when it only gets spat out. */
	@Nullable
	public static ItemStack dispense(BlockSource source, ItemStack stack) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos front = source.pos().relative(facing);
		BlockPos mouth = mouth(front, facing);
		Item item = TinyItem.grow(stack).getItem();
		if (item == Items.WATER_BUCKET || item == Items.LAVA_BUCKET) {
			return use(source, stack, facing, mouth);
		}
		if (item == Items.TNT) {
			// There may be nothing little around to have the hidden world look after the place already.
			Circuits.light(level, front);
			return use(source, stack, facing, mouth);
		}
		if (item == Items.BUCKET) {
			List<BlockPos> liquid = find(level, front, mouth, (pixels, index) -> Gardening.isScoopable(pixels.grid().pixel(index))
				|| Gardening.isLavaSource(pixels.grid().pixel(index)) || Gardening.isSoaked(pixels.grid().pixel(index)));
			return liquid.isEmpty() ? null : use(source, stack, facing, liquid.getFirst());
		}
		if (LittleCart.Kind.of(item) != null) {
			BiPredicate<PixelBlockEntity, Integer> rail = (pixels, index) -> pixels.grid().get(index).getBlock() instanceof BaseRailBlock;
			List<BlockPos> rails = find(level, front, mouth, rail);
			// Like a big one, it also reaches a rail that lies lower.
			if (rails.isEmpty()) {
				rails = find(level, front.below(), mouth, rail);
			}
			return rails.isEmpty() ? null : use(source, stack, facing, rails.getFirst());
		}
		if (item == Items.FLINT_AND_STEEL) {
			if (strike(level, front, mouth)) {
				stack.hurtAndBreak(1, level, null, broken -> {
				});
			}
			return stack;
		}
		if (item == Items.BONE_MEAL) {
			for (BlockPos plant : findAny(level, front, mouth, BigDispensers::takesBoneMeal)) {
				if (LittlePlants.giveBoneMeal(level, plant)) {
					stack.shrink(1);
					break;
				}
			}
			return stack;
		}
		return null;
	}

	/** Lights the nearest little thing that takes a light, or else makes a flame by the mouth, down on what is there. */
	private static boolean strike(ServerLevel level, BlockPos front, BlockPos mouth) {
		for (BlockPos target : find(level, front, mouth, (pixels, index) -> LittleFire.takesLight(pixels.grid().get(index)))) {
			if (LittleFire.catchLight(level, target)) {
				return true;
			}
		}
		for (int down = 0; down <= (mouth.getY() & 15); down++) {
			if (LittleFire.kindle(level, mouth.below(down))) {
				return true;
			}
		}
		return false;
	}

	/** The pixel right in front of the middle of the dispenser. */
	private static BlockPos mouth(BlockPos front, Direction facing) {
		BlockPos first = new BlockPos(front.getX() << 4, front.getY() << 4, front.getZ() << 4);
		int near = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : PixelGrid.SIZE - 1;
		return switch (facing.getAxis()) {
			case X -> first.offset(near, 7, 7);
			case Y -> first.offset(7, near, 7);
			case Z -> first.offset(7, 7, near);
		};
	}

	private static int index(BlockPos pixel) {
		return PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
	}

	/** Grass and the like also take it where they are what is left of a big block, as long as there is room for what grows. */
	private static boolean takesBoneMeal(PixelBlockEntity pixels, int index) {
		Pixel pixel = pixels.grid().pixel(index);
		if (pixel.isBuilt() || !(pixel.state().getBlock() instanceof BonemealableBlock)) {
			return pixel.state().getBlock() instanceof BonemealableBlock;
		}
		// Roots hang down from rooted dirt.
		int next = index + (pixel.state().getBlock() instanceof RootedDirtBlock ? -1 : 1) * (1 << 8);
		if (next < 0 || next >= PixelGrid.VOLUME || pixels.grid().pixel(next).isAir()) {
			return true;
		}
		// Netherrack takes it under a torch or the like too.
		return pixel.state().is(Blocks.NETHERRACK) && pixels.grid().get(next).propagatesSkylightDown(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	/** The little blocks of one kind in a block, nearest first, with positions that count pixels. */
	private static List<BlockPos> find(ServerLevel level, BlockPos block, BlockPos mouth, BiPredicate<PixelBlockEntity, Integer> wanted) {
		return findAny(level, block, mouth, (pixels, index) -> pixels.grid().pixel(index).isBuilt() && wanted.test(pixels, index));
	}

	/** The same with the pieces of big blocks. */
	private static List<BlockPos> findAny(ServerLevel level, BlockPos block, BlockPos mouth, BiPredicate<PixelBlockEntity, Integer> wanted) {
		List<BlockPos> found = new ArrayList<>();
		if (level.getBlockEntity(block) instanceof PixelBlockEntity pixels) {
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (wanted.test(pixels, i)) {
					found.add(new PixelRegion(block, i, 1).first());
				}
			}
		}
		found.sort(Comparator.comparingDouble(mouth::distSqr));
		return found;
	}

	/** Does what a little dispenser would do with it at this pixel. */
	@Nullable
	private static ItemStack use(BlockSource source, ItemStack stack, Direction facing, BlockPos pixel) {
		ServerLevel level = source.level();
		LittleContainer inside = new LittleContainer(Blocks.DISPENSER, null);
		inside.setItem(0, stack);
		BlockPos behind = pixel.relative(facing.getOpposite());
		PixelRegion region = new PixelRegion(PixelLevel.blockOf(behind), index(behind), 1);
		if (!LittleMachines.dispense(level, region, facing, pixel, inside, 0)) {
			return null;
		}
		// One bucket filled from a pile of them goes in another slot, or out when there is no room.
		for (int slot = 1; slot < inside.getContainerSize(); slot++) {
			ItemStack extra = inside.getItem(slot);
			if (!extra.isEmpty()) {
				ItemStack left = source.blockEntity().insertItem(extra);
				if (!left.isEmpty()) {
					DefaultDispenseItemBehavior.spawnItem(level, left, 6, facing, DispenserBlock.getDispensePosition(source));
				}
			}
		}
		return inside.getItem(0);
	}
}
