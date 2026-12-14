package shrinkbeyond.play;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BonemealableFeaturePlacerBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.FireflyBushBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.MossyCarpetBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.NetherFungusBlock;
import net.minecraft.world.level.block.NetherrackBlock;
import net.minecraft.world.level.block.NyliumBlock;
import net.minecraft.world.level.block.RootedDirtBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.ShelfMushroomBlock;
import net.minecraft.world.level.block.ShortDryGrassBlock;
import net.minecraft.world.level.block.SmallDripleafBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.GrowingPlantBodyBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.TallDryGrassBlock;
import net.minecraft.world.level.block.TallFlowerBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;

/** The little plants of the wild: what bone meal makes of them, and what is left of them when they are broken. */
final class LittlePlants {
	private LittlePlants() {
	}

	/**
	 * Whether breaking a little one of these gives what the game gives for the big one, which for most of them is
	 * something only shears get. The two halves of a tall one come up together, so only the lower one gives anything.
	 */
	static boolean dropsAsTheGameDoes(BlockState state) {
		Block block = state.getBlock();
		return block instanceof VineBlock || block instanceof GlowLichenBlock || block instanceof SeagrassBlock
			|| block instanceof TallSeagrassBlock && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
			|| block instanceof TallGrassBlock || broken(state) != state || block instanceof GrowingPlantHeadBlock || block instanceof GrowingPlantBodyBlock || block instanceof HugeMushroomBlock
			|| block instanceof ChorusPlantBlock;
	}

	/** Kelp and seagrass go into still water and nowhere else. */
	static boolean needsWater(BlockState state) {
		return state.is(Blocks.KELP) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS);
	}

	/** Bamboo starts as a shoot. On top of bamboo it is as thick as what is there. */
	static BlockState bamboo(BlockState stalk, PixelLevel pixels, BlockPos at) {
		BlockState below = pixels.getBlockState(at.below());
		BlockState above = pixels.getBlockState(at.above());
		if (below.is(Blocks.BAMBOO_SAPLING)) {
			return stalk;
		}
		if (below.is(Blocks.BAMBOO)) {
			return stalk.setValue(BambooStalkBlock.AGE, Math.min(1, below.getValue(BambooStalkBlock.AGE)));
		}
		return above.is(Blocks.BAMBOO) ? stalk.setValue(BambooStalkBlock.AGE, above.getValue(BambooStalkBlock.AGE)) : Blocks.BAMBOO_SAPLING.defaultBlockState();
	}

	/** Which little plant breaking this one is like: the lower half of tall grass gives what short grass does. */
	static BlockState broken(BlockState state) {
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
			return state.is(Blocks.TALL_GRASS) ? Blocks.SHORT_GRASS.defaultBlockState() : state.is(Blocks.LARGE_FERN) ? Blocks.FERN.defaultBlockState() : state;
		}
		return state;
	}

	/**
	 * Bone meal on little grass, moss, azaleas, flowers and the like that the hidden world does not look after, by the
	 * rules of the game. Returns false when it does nothing for the one here.
	 */
	static boolean feed(PixelRegion region, PixelLevel pixels, Level level) {
		BlockPos at = region.first();
		Pixel pixel = pixels.pixel(at);
		BlockState state = pixel.state();
		Block block = state.getBlock();
		boolean roomAbove = pixels.canChange(at.above()) && pixels.pixel(at.above()).isAir();
		// Grass and moss take it also as a piece of a big block.
		if (block instanceof GrassBlock) {
			if (roomAbove && level instanceof ServerLevel server) {
				overgrow(server, pixels, at);
			}
			return roomAbove;
		}
		if (block instanceof BonemealableFeaturePlacerBlock) {
			return roomAbove && (!(level instanceof ServerLevel server) || Circuits.bonemealOnce(server, region.pos(), region.corner()));
		}
		// So do the grounds of the Nether and rooted dirt.
		boolean ground = block instanceof NyliumBlock || block instanceof NetherrackBlock || block instanceof RootedDirtBlock;
		if (!pixel.isBuilt() && !ground) {
			return false;
		}
		if (ground || block instanceof AzaleaBlock || block instanceof NetherFungusBlock || block instanceof SmallDripleafBlock
			|| block instanceof BigDripleafBlock || block instanceof BigDripleafStemBlock || block instanceof SeaPickleBlock
			|| block instanceof BushBlock || block instanceof FireflyBushBlock || block instanceof ShortDryGrassBlock || block instanceof TallDryGrassBlock
			|| block instanceof HangingMossBlock || block instanceof MossyCarpetBlock || block instanceof ShelfMushroomBlock) {
			// The game does these in the hidden world.
			return takesBoneMeal((BonemealableBlock) block, pixels, at, state)
				&& (!(level instanceof ServerLevel server) || Circuits.bonemealOnce(server, region.pos(), region.corner()));
		}
		if (block instanceof TallGrassBlock) {
			BlockState tall = (state.is(Blocks.FERN) ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).defaultBlockState();
			return roomAbove && putUpTall(pixels, at, tall);
		}
		boolean petals = block instanceof FlowerBedBlock;
		if (petals && state.getValue(FlowerBedBlock.AMOUNT) < 4) {
			pixels.set(at, Pixel.built(state.cycle(FlowerBedBlock.AMOUNT)));
			return true;
		}
		if (petals || block instanceof TallFlowerBlock) {
			if (level instanceof ServerLevel server) {
				TinyDrops.drop(server, region, List.of(TinyItem.shrink(new ItemStack(block))));
			}
			return true;
		}
		if (block instanceof GlowLichenBlock lichen) {
			if (!lichen.isValidBonemealTarget(pixels, at, state, BonemealSource.INTERACTION)) {
				return false;
			}
			if (!level.isClientSide()) {
				lichen.getSpreader().spreadFromRandomFaceTowardRandomDirection(state, pixels, at, level.getRandom());
			}
			return true;
		}
		// Seagrass grows tall when there is water for it above.
		if (state.is(Blocks.SEAGRASS) && pixels.getBlockState(at.relative(Direction.UP)).is(Blocks.WATER)) {
			BlockState tall = Blocks.TALL_SEAGRASS.defaultBlockState();
			pixels.set(at, Pixel.built(tall));
			pixels.set(at.above(), Pixel.built(tall.setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.UPPER)));
			return true;
		}
		return false;
	}

	/** Whether bone meal does something here. The game only answers that for trees and mushrooms in a world of its own, so the hidden one has the last word. */
	static boolean takesBoneMeal(BonemealableBlock plant, PixelLevel pixels, BlockPos at, BlockState state) {
		if (plant instanceof MushroomBlock || plant instanceof SaplingBlock) {
			return true;
		}
		if (plant instanceof AzaleaBlock) {
			return pixels.getFluidState(at.above()).isEmpty();
		}
		return plant.isValidBonemealTarget(pixels, at, state, BonemealSource.INTERACTION);
	}

	/** Bone meal out of a dispenser on whatever is at this pixel. Returns false when it does nothing there. */
	static boolean giveBoneMeal(ServerLevel level, BlockPos at) {
		PixelRegion region = new PixelRegion(PixelLevel.blockOf(at), PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15), 1);
		PixelLevel pixels = new PixelLevel(level);
		Pixel pixel = pixels.pixel(at);
		if (pixel.isBuilt() && Working.grows(pixel.state())) {
			return Circuits.bonemeal(level, region.pos(), region.corner());
		}
		if (!feed(region, pixels, level)) {
			return false;
		}
		pixels.updateNeighbours();
		return pixels.write();
	}

	/** Grass and flowers come up around where the bone meal went, as {@link GrassBlock#performBonemeal} does it. */
	private static void overgrow(ServerLevel level, PixelLevel pixels, BlockPos ground) {
		RandomSource random = level.getRandom();
		BlockPos above = ground.above();
		attempts:
		for (int i = 0; i < 128; i++) {
			BlockPos at = above;
			for (int step = 0; step < i / 16; step++) {
				at = at.offset(random.nextInt(3) - 1, (random.nextInt(3) - 1) * random.nextInt(3) / 2, random.nextInt(3) - 1);
				if (!pixels.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) || pixels.getBlockState(at).isCollisionShapeFullBlock(pixels, at)) {
					continue attempts;
				}
			}
			if (!pixels.canChange(at)) {
				continue;
			}
			Pixel there = pixels.pixel(at);
			if (there.state().is(Blocks.SHORT_GRASS) && random.nextInt(10) == 0) {
				if (pixels.canChange(at.above()) && pixels.pixel(at.above()).isAir()) {
					putUpTall(pixels, at, Blocks.TALL_GRASS.defaultBlockState());
				}
			}
			if (!there.isAir()) {
				continue;
			}
			BlockState plant = random.nextInt(8) == 0 ? flower(level, pixels, at) : Blocks.SHORT_GRASS.defaultBlockState();
			if (plant == null || !plant.canSurvive(pixels, at)) {
				continue;
			}
			if (!(plant.getBlock() instanceof DoublePlantBlock)) {
				pixels.set(at, Pixel.built(plant));
			} else if (pixels.canChange(at.above()) && pixels.pixel(at.above()).isAir()) {
				putUpTall(pixels, at, plant);
			}
		}
	}

	/** One of the flowers that grow in this biome, or null when none do. */
	@Nullable
	private static BlockState flower(ServerLevel level, PixelLevel pixels, BlockPos at) {
		List<Feature> flowers = level.getBiome(PixelLevel.blockOf(at)).value().getGenerationSettings().getBoneMealFeatures();
		return !flowers.isEmpty() && Util.getRandom(flowers, level.getRandom()) instanceof SimpleBlockFeature one
			? one.toPlace().value().getOptionalState(pixels, level.getRandom(), at)
			: null;
	}

	private static boolean putUpTall(PixelLevel pixels, BlockPos at, BlockState lower) {
		if (!lower.canSurvive(pixels, at)) {
			return false;
		}
		pixels.set(at, Pixel.built(lower.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER)));
		pixels.set(at.above(), Pixel.built(lower.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER)));
		return true;
	}
}
