package shrinkbeyond.depth;

import net.minecraft.world.level.block.sounds.BlockSoundSets;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.block.HoleBlock;
import shrinkbeyond.depth.block.NumberBlock;
import shrinkbeyond.depth.block.ShadeBlock;
import shrinkbeyond.depth.block.SpongeBlock;
import shrinkbeyond.depth.block.TrophyBlock;

/** What the small worlds are made of. */
public final class DepthBlocks {
	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ShrinkBeyond.ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ShrinkBeyond.ID);

	public static final RegistryObject<Block> SHADE = BLOCKS.register("shade", () -> new ShadeBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("shade")).replaceable().noCollision().noLootTable().noOcclusion().pushReaction(PushReaction.POPPED)
	));
	/** All plants and leaves look like this from up close. Real leaves are see-through, which would be far too much to draw. */
	public static final RegistryObject<Block> LEAF = withItem("leaf", BLOCKS.register("leaf", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("leaf")).mapColor(MapColor.PLANT).strength(0.2F).sound(BlockSoundSets.GRASS)
	)));
	/** Inside of one pixel of grass there is nothing but grass. */
	public static final RegistryObject<Block> GRASS = BLOCKS.register("grass", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("grass")).mapColor(MapColor.GRASS).strength(0.2F).noLootTable().sound(BlockSoundSets.GRASS)
	));
	public static final RegistryObject<Block> HOLE = BLOCKS.register("hole", () -> new HoleBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("hole")).mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noCollision().noLootTable().noOcclusion()
			.isValidSpawn((state, level, pos, type) -> false).pushReaction(PushReaction.IMMOVEABLE)
	));
	public static final RegistryObject<Block> GOO = withItem("goo", BLOCKS.register("goo", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("goo")).mapColor(MapColor.CRIMSON_HYPHAE).strength(0.6F).sound(BlockSoundSets.SLIME_BLOCK).lightLevel(state -> 6)
	)));

	public static final RegistryObject<Block> RED_CELL = withItem("red_cell", BLOCKS.register("red_cell", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("red_cell")).mapColor(MapColor.COLOR_RED).strength(0.5F).sound(BlockSoundSets.SLIME_BLOCK).lightLevel(state -> 4)
	)));
	public static final RegistryObject<Block> MEMBRANE = withItem("membrane", BLOCKS.register("membrane", () -> new WaterloggedTransparentBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("membrane")).mapColor(MapColor.COLOR_PINK).strength(0.3F).sound(BlockSoundSets.HONEY_BLOCK).noOcclusion()
			.isValidSpawn((state, level, pos, type) -> false).isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos, box) -> false)
	)));
	public static final RegistryObject<Block> CORE = withItem("core", BLOCKS.register("core", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("core")).mapColor(MapColor.COLOR_PURPLE).strength(0.8F).sound(BlockSoundSets.SHROOMLIGHT).lightLevel(state -> 14)
	)));
	/** What the floating balls among the atoms are made of. */
	public static final List<RegistryObject<Block>> SPONGES = Stream.of("ochre", "amber", "cream").map(colour -> withItem(colour + "_sponge", BLOCKS.register(colour + "_sponge", () -> new SpongeBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key(colour + "_sponge")).mapColor(MapColor.COLOR_ORANGE).strength(0.6F).sound(BlockSoundSets.WOOL).jumpFactor(1.7F).bounceRestitution(0.5F)
	)))).toList();

	public static final List<RegistryObject<Block>> MARBLES = Stream.of("red", "blue", "golden").map(colour -> withItem(colour + "_marble", BLOCKS.register(colour + "_marble", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key(colour + "_marble")).mapColor(MapColor.COLOR_RED).strength(0.6F).sound(BlockSoundSets.GLASS).lightLevel(state -> 9)
	)))).toList();
	public static final RegistryObject<Block> STRING = withItem("string", BLOCKS.register("string", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("string")).mapColor(MapColor.COLOR_MAGENTA).strength(0.4F).sound(BlockSoundSets.AMETHYST_BLOCK).lightLevel(state -> 13)
	)));
	public static final RegistryObject<Block> FOAM = withItem("foam", BLOCKS.register("foam", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("foam")).mapColor(MapColor.SNOW).strength(0.2F).sound(BlockSoundSets.SLIME_BLOCK).bounceRestitution(0.9F)
	)));
	public static final RegistryObject<Block> NUMBER = withItem("number", BLOCKS.register("number", () -> new NumberBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("number")).mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(BlockSoundSets.COPPER_BULB)
	)));
	/** Nothing but white. Nobody can dig here, because below it there is really nothing. */
	public static final RegistryObject<Block> WHITE = BLOCKS.register("white", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("white")).mapColor(MapColor.SNOW).strength(-1.0F, 3600000.0F).noLootTable().sound(BlockSoundSets.WOOL)
	));
	/** White floor with the light shining on its side. */
	public static final RegistryObject<Block> WHITE_EDGE = BLOCKS.register("white_edge", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("white_edge")).mapColor(MapColor.SNOW).strength(-1.0F, 3600000.0F).noLootTable().sound(BlockSoundSets.WOOL).lightLevel(state -> 15)
	));
	public static final RegistryObject<Block> LIGHT = BLOCKS.register("light", () -> new Block(
		BlockBehaviour.Properties.of().setId(BLOCKS.key("light")).mapColor(MapColor.GOLD).strength(-1.0F, 3600000.0F).noLootTable().lightLevel(state -> 15)
	));

	public static final List<RegistryObject<Block>> TROPHIES = Stream.of("ring_trophy", "fish_trophy", "cup_trophy").map(name -> withItem(name, BLOCKS.register(name, () -> new TrophyBlock(
		BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).mapColor(MapColor.GOLD).strength(0.5F).sound(BlockSoundSets.LANTERN).noOcclusion().pushReaction(PushReaction.POPPED)
	)))).toList();

	private DepthBlocks() {
	}

	private static RegistryObject<Block> withItem(String name, RegistryObject<Block> block) {
		ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix()));
		return block;
	}

	static void register(BusGroup group) {
		BLOCKS.register(group);
		ITEMS.register(group);
	}
}
