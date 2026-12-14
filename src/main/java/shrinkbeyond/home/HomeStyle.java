package shrinkbeyond.home;

import net.minecraft.world.item.DyeColor;
import java.util.List;
import net.minecraft.util.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What one home is furnished with, so that no two look the same. */
record HomeStyle(RandomSource random, Wood wood, Block bed, Block otherBed, Block rug, Block cloth, Block plant) {
	static final List<Wood> WOODS = List.of(
		new Wood("oak", Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_DOOR, Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.OAK_PRESSURE_PLATE, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_LEAVES),
		new Wood("spruce", Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_FENCE_GATE, Blocks.SPRUCE_PRESSURE_PLATE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
		new Wood("birch", Blocks.BIRCH_PLANKS, Blocks.BIRCH_STAIRS, Blocks.BIRCH_SLAB, Blocks.BIRCH_DOOR, Blocks.BIRCH_TRAPDOOR, Blocks.BIRCH_FENCE, Blocks.BIRCH_FENCE_GATE, Blocks.BIRCH_PRESSURE_PLATE, Blocks.STRIPPED_BIRCH_LOG, Blocks.BIRCH_LEAVES),
		new Wood("dark_oak", Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_FENCE_GATE, Blocks.DARK_OAK_PRESSURE_PLATE, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES),
		new Wood("acacia", Blocks.ACACIA_PLANKS, Blocks.ACACIA_STAIRS, Blocks.ACACIA_SLAB, Blocks.ACACIA_DOOR, Blocks.ACACIA_TRAPDOOR, Blocks.ACACIA_FENCE, Blocks.ACACIA_FENCE_GATE, Blocks.ACACIA_PRESSURE_PLATE, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_LEAVES),
		new Wood("cherry", Blocks.CHERRY_PLANKS, Blocks.CHERRY_STAIRS, Blocks.CHERRY_SLAB, Blocks.CHERRY_DOOR, Blocks.CHERRY_TRAPDOOR, Blocks.CHERRY_FENCE, Blocks.CHERRY_FENCE_GATE, Blocks.CHERRY_PRESSURE_PLATE, Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_LEAVES)
	);
	private static final List<Block> BEDS = List.of(
		Blocks.BED.pick(DyeColor.RED), Blocks.BED.pick(DyeColor.BLUE), Blocks.BED.pick(DyeColor.GREEN), Blocks.BED.pick(DyeColor.YELLOW), Blocks.BED.pick(DyeColor.WHITE), Blocks.BED.pick(DyeColor.ORANGE), Blocks.BED.pick(DyeColor.CYAN), Blocks.BED.pick(DyeColor.PINK), Blocks.BED.pick(DyeColor.PURPLE)
	);
	private static final List<Block> RUGS = List.of(
		Blocks.CARPET.pick(DyeColor.RED), Blocks.CARPET.pick(DyeColor.BLUE), Blocks.CARPET.pick(DyeColor.GREEN), Blocks.CARPET.pick(DyeColor.YELLOW), Blocks.CARPET.pick(DyeColor.LIGHT_GRAY), Blocks.CARPET.pick(DyeColor.BROWN), Blocks.CARPET.pick(DyeColor.PINK), Blocks.CARPET.pick(DyeColor.CYAN)
	);
	private static final List<Block> CLOTHS = List.of(
		Blocks.WOOL.pick(DyeColor.WHITE), Blocks.WOOL.pick(DyeColor.RED), Blocks.WOOL.pick(DyeColor.ORANGE), Blocks.WOOL.pick(DyeColor.GREEN), Blocks.WOOL.pick(DyeColor.LIGHT_BLUE), Blocks.WOOL.pick(DyeColor.YELLOW), Blocks.WOOL.pick(DyeColor.PURPLE)
	);
	private static final List<Block> PLANTS = List.of(
		Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_FERN, Blocks.POTTED_CACTUS, Blocks.POTTED_OAK_SAPLING, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_AZALEA
	);
	private static final List<Block> FLOWERS = List.of(
		Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.PINK_TULIP, Blocks.ORANGE_TULIP, Blocks.ALLIUM
	);

	record Wood(String name, Block planks, Block stairs, Block slab, Block door, Block trapdoor, Block fence, Block gate, Block plate, Block log, Block leaves) {
	}

	/**
	 * @param home the block it goes in
	 * @param same whether it is made of the wood of that tree. If not, it is made of something that stands out from it
	 */
	static HomeStyle pick(RandomSource random, BlockState home, boolean same) {
		String name = BuiltInRegistries.BLOCK.getKey(home.getBlock()).getPath().replace("stripped_", "");
		List<Wood> woods = WOODS.stream().filter(wood -> name.startsWith(wood.name() + "_") == same).toList();
		return new HomeStyle(
			random, Util.getRandom(woods.isEmpty() ? WOODS : woods, random), Util.getRandom(BEDS, random), Util.getRandom(BEDS, random), Util.getRandom(RUGS, random),
			Util.getRandom(CLOTHS, random), Util.getRandom(PLANTS, random)
		);
	}

	Block flower() {
		return Util.getRandom(FLOWERS, this.random);
	}

	boolean chance(int oneIn) {
		return this.random.nextInt(oneIn) == 0;
	}
}
