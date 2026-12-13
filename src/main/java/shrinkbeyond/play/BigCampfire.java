package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;

/** Tiny food on a campfire of the normal size, and what becomes of food when the logs under it are dug away. */
public final class BigCampfire {
	/** The height of the logs, and how far from the middle the food lies on them. In pixels. */
	private static final int TOP = 7;
	private static final int ASIDE = 5;
	/** Half of what normal food covers. */
	private static final int HALF = 3;

	private BigCampfire() {
	}

	/** The corner of four pixels that the food in one of the four places lies on, from the west and from the north. */
	private static int[] place(BlockState campfire, int slot) {
		int turned = (slot + campfire.getValue(CampfireBlock.FACING).get2DDataValue()) % 4;
		Direction.AxisDirection east = turned == 1 || turned == 2 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE;
		Direction.AxisDirection south = turned >= 2 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE;
		return new int[] {PixelGrid.SIZE / 2 + ASIDE * east.getStep(), PixelGrid.SIZE / 2 + ASIDE * south.getStep()};
	}

	/** Takes tiny food off the fire when it is done, cooked and still tiny. */
	public static void serve(ServerLevel level, BlockPos pos, BlockState campfire, CampfireBlockEntity fire, int slot) {
		ItemStack raw = fire.getItems().get(slot);
		SingleRecipeInput input = new SingleRecipeInput(TinyItem.grow(raw));
		ItemStack done = level.getRecipeManager().getRecipeFor(RecipeType.CAMPFIRE_COOKING, input, level)
			.map(recipe -> TinyItem.shrink(recipe.value().assemble(input, level.registryAccess()))).orElse(raw);
		take(level, pos, campfire, fire, slot, done);
	}

	private static void take(ServerLevel level, BlockPos pos, BlockState campfire, CampfireBlockEntity fire, int slot, ItemStack off) {
		int[] place = place(campfire, slot);
		fire.getItems().set(slot, ItemStack.EMPTY);
		fire.setChanged();
		TinyDrops.scatter(level, new PixelRegion(pos, PixelGrid.index(place[0], TOP, place[1]), 1), List.of(off));
		level.sendBlockUpdated(pos, campfire, campfire, Block.UPDATE_ALL);
	}

	/** Food with no log left under it comes off. */
	public static void dropLoose(ServerLevel level, BlockPos pos) {
		BlockState campfire = level.getBlockState(pos);
		if (!(campfire.getBlock() instanceof CampfireBlock) || !(level.getBlockEntity(pos) instanceof CampfireBlockEntity fire)) {
			return;
		}
		PixelGrid left = Fixtures.pixels(level, pos, campfire);
		for (int slot = 0; slot < fire.getItems().size(); slot++) {
			ItemStack food = fire.getItems().get(slot);
			if (!food.isEmpty() && !isHeld(left, place(campfire, slot), TinyItem.isTiny(food) ? 1 : HALF)) {
				take(level, pos, campfire, fire, slot, food);
			}
		}
	}

	private static boolean isHeld(PixelGrid left, int[] place, int around) {
		for (int x = place[0] - around; x < place[0] + around; x++) {
			for (int z = place[1] - around; z < place[1] + around; z++) {
				if (left.isFilled(x, TOP - 1, z)) {
					return true;
				}
			}
		}
		return false;
	}
}
