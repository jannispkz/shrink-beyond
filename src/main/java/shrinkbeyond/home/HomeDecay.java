package shrinkbeyond.home;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Lets a home stand empty for a long time: the lights go out, what grew is dead, and the spiders move in. */
final class HomeDecay {
	private static final int MOST_WEBS = 18;

	private HomeDecay() {
	}

	/** @param deep up to where from back to front, which is more than 15 with a garden */
	static void age(HomePlan plan, RandomSource random, int deep) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z <= deep; z++) {
				// From the top, so that what stands on something goes before it does.
				for (int y = 15; y >= 0; y--) {
					if (plan.isBuilt(x, y, z)) {
						age(plan, random, x, y, z);
					}
				}
			}
		}
		webs(plan, random);
	}

	private static void age(HomePlan plan, RandomSource random, int x, int y, int z) {
		BlockState state = plan.get(x, y, z);
		Block block = state.getBlock();
		boolean bare = y == 15 || plan.isFree(x, y + 1, z);
		if (state.is(Blocks.JACK_O_LANTERN)) {
			plan.change(x, y, z, Blocks.CARVED_PUMPKIN.withPropertiesOf(state));
		} else if (state.is(Blocks.CAMPFIRE)) {
			plan.change(x, y, z, state.setValue(BlockStateProperties.LIT, false));
		} else if (state.getLightEmission() > 1 || block instanceof DoorBlock || state.is(Blocks.IRON_CHAIN) && random.nextBoolean() || state.is(Blocks.CAKE)) {
			plan.dig(x, y, z, x, y, z);
		} else if (state.is(Blocks.WATER_CAULDRON)) {
			plan.put(x, y, z, Blocks.CAULDRON);
		} else if (state.is(Blocks.FARMLAND)) {
			plan.put(x, y, z, Blocks.COARSE_DIRT);
		} else if (block instanceof FlowerPotBlock) {
			plan.put(x, y, z, random.nextBoolean() ? Blocks.POTTED_DEAD_BUSH : Blocks.FLOWER_POT);
		} else if (block instanceof VegetationBlock && !state.is(Blocks.RED_MUSHROOM) && !state.is(Blocks.BROWN_MUSHROOM)) {
			Block weed = switch (random.nextInt(5)) {
				case 0, 1 -> Blocks.SHORT_GRASS;
				case 2 -> Blocks.DEAD_BUSH;
				case 3 -> Blocks.FERN;
				default -> Blocks.AIR;
			};
			plan.put(x, y, z, weed);
		} else if (bare && fallsApart(state) > random.nextFloat()) {
			plan.dig(x, y, z, x, y, z);
		} else if (bare && y > 1 && isFloor(state) && plan.isFree(x, y - 1, z) && random.nextInt(9) == 0) {
			plan.dig(x, y, z, x, y, z);
		}
	}

	private static float fallsApart(BlockState state) {
		Block block = state.getBlock();
		if (block instanceof IronBarsBlock) {
			return 0.6F;
		}
		return block instanceof CarpetBlock ? 0.35F
			: block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof TrapDoorBlock ? 0.25F
			: block instanceof LeavesBlock ? 0.5F : state.is(BlockTags.WOOL) ? 0.2F : 0.0F;
	}

	private static boolean isFloor(BlockState state) {
		return state.is(BlockTags.PLANKS);
	}

	/** Cobwebs go where two walls and a ceiling or a floor come together. */
	private static void webs(HomePlan plan, RandomSource random) {
		List<BlockPos> corners = new ArrayList<>();
		for (BlockPos spot : BlockPos.betweenClosed(1, 1, 1, 14, 14, 13)) {
			int x = spot.getX();
			int y = spot.getY();
			int z = spot.getZ();
			if (!plan.isFree(x, y, z) || !plan.isCovered(x, y, z)) {
				continue;
			}
			int walls = wall(plan, x - 1, y, z) + wall(plan, x + 1, y, z) + wall(plan, x, y, z - 1) + wall(plan, x, y, z + 1);
			boolean under = wall(plan, x, y + 1, z) == 1;
			if (under && walls >= 2 || under && walls == 1 && random.nextInt(8) == 0 || walls >= 2 && wall(plan, x, y - 1, z) == 1 && random.nextInt(4) == 0) {
				corners.add(spot.immutable());
			}
		}
		Util.shuffle(corners, random);
		int most = MOST_WEBS - random.nextInt(6);
		for (BlockPos corner : corners.subList(0, Math.min(corners.size() / 2, most))) {
			plan.put(corner.getX(), corner.getY(), corner.getZ(), Blocks.COBWEB);
		}
	}

	private static int wall(HomePlan plan, int x, int y, int z) {
		return !plan.isFree(x, y, z) && plan.get(x, y, z).canOcclude() ? 1 : 0;
	}
}
