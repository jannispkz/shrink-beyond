package shrinkbeyond.depth;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.block.FoamBlock;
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
		BlockBehaviour.Properties.of().replaceable().noCollission().noLootTable().noOcclusion().pushReaction(PushReaction.DESTROY)
	));
	/** All plants and leaves look like this from up close. Real leaves are see-through, which would be far too much to draw. */
	public static final RegistryObject<Block> LEAF = withItem("leaf", BLOCKS.register("leaf", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.2F).sound(SoundType.GRASS)
	)));
	/** Inside of one pixel of grass there is nothing but grass. */
	public static final RegistryObject<Block> GRASS = BLOCKS.register("grass", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.GRASS).strength(0.2F).noLootTable().sound(SoundType.GRASS)
	));
	public static final RegistryObject<Block> HOLE = BLOCKS.register("hole", () -> new HoleBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noCollission().noLootTable().noOcclusion()
			.isValidSpawn((state, level, pos, type) -> false).pushReaction(PushReaction.BLOCK)
	));
	public static final RegistryObject<Block> GOO = withItem("goo", BLOCKS.register("goo", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.CRIMSON_HYPHAE).strength(0.6F).sound(SoundType.SLIME_BLOCK).lightLevel(state -> 6)
	)));

	public static final RegistryObject<Block> RED_CELL = withItem("red_cell", BLOCKS.register("red_cell", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(0.5F).sound(SoundType.SLIME_BLOCK).lightLevel(state -> 4)
	)));
	public static final RegistryObject<Block> MEMBRANE = withItem("membrane", BLOCKS.register("membrane", () -> new WaterloggedTransparentBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).strength(0.3F).sound(SoundType.HONEY_BLOCK).noOcclusion()
			.isValidSpawn((state, level, pos, type) -> false).isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)
	)));
	public static final RegistryObject<Block> CORE = withItem("core", BLOCKS.register("core", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(0.8F).sound(SoundType.SHROOMLIGHT).lightLevel(state -> 14)
	)));
	/** What the floating balls among the atoms are made of. */
	public static final List<RegistryObject<Block>> SPONGES = Stream.of("ochre", "amber", "cream").map(colour -> withItem(colour + "_sponge", BLOCKS.register(colour + "_sponge", () -> new SpongeBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.6F).sound(SoundType.WOOL).jumpFactor(1.7F)
	)))).toList();

	public static final List<RegistryObject<Block>> MARBLES = Stream.of("red", "blue", "golden").map(colour -> withItem(colour + "_marble", BLOCKS.register(colour + "_marble", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(0.6F).sound(SoundType.GLASS).lightLevel(state -> 9)
	)))).toList();
	public static final RegistryObject<Block> STRING = withItem("string", BLOCKS.register("string", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(0.4F).sound(SoundType.AMETHYST).lightLevel(state -> 13)
	)));
	public static final RegistryObject<Block> FOAM = withItem("foam", BLOCKS.register("foam", () -> new FoamBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.2F).sound(SoundType.SLIME_BLOCK)
	)));
	public static final RegistryObject<Block> NUMBER = withItem("number", BLOCKS.register("number", () -> new NumberBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.COPPER_BULB)
	)));
	/** Nothing but white. Nobody can dig here, because below it there is really nothing. */
	public static final RegistryObject<Block> WHITE = BLOCKS.register("white", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.WOOL)
	));
	/** White floor with the light shining on its side. */
	public static final RegistryObject<Block> WHITE_EDGE = BLOCKS.register("white_edge", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.WOOL).lightLevel(state -> 15)
	));
	public static final RegistryObject<Block> LIGHT = BLOCKS.register("light", () -> new Block(
		BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(-1.0F, 3600000.0F).noLootTable().lightLevel(state -> 15)
	));

	public static final List<RegistryObject<Block>> TROPHIES = Stream.of("ring_trophy", "fish_trophy", "cup_trophy").map(name -> withItem(name, BLOCKS.register(name, () -> new TrophyBlock(
		BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(0.5F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY)
	)))).toList();

	private DepthBlocks() {
	}

	private static RegistryObject<Block> withItem(String name, RegistryObject<Block> block) {
		ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
		return block;
	}

	static void register(IEventBus bus) {
		BLOCKS.register(bus);
		ITEMS.register(bus);
	}
}
