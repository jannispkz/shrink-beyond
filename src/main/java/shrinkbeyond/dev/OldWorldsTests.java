package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.serialization.Dynamic;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.util.filefix.fixes.DimensionStorageFileFix;
import net.minecraft.util.filefix.virtualfilesystem.CopyOnWriteFileSystem;
import net.minecraft.util.worldupdate.UpgradeProgress;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraftforge.gametest.GameTest;
import net.minecraftforge.gametest.GameTestNamespace;
import org.apache.commons.io.FileUtils;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.WorldData;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleFrame;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.TinyItem;

/** Worlds from before, as they were saved by version 2.2.0 of the mod in Minecraft 1.21.1. */
@GameTestNamespace(ShrinkBeyond.ID)
public class OldWorldsTests {
	private static final int OLD = 3955;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static final String SWORD = """
		{count:1,Slot:0b,components:{"minecraft:max_stack_size":1,"minecraft:attribute_modifiers":{modifiers:[
		{amount:5.0d,id:"minecraft:base_attack_damage",slot:"mainhand",type:"minecraft:generic.attack_damage",operation:"add_value"},
		{amount:-2.4000000953674316d,id:"minecraft:base_attack_speed",slot:"mainhand",type:"minecraft:generic.attack_speed",operation:"add_value"}]},
		"minecraft:tool":{damage_per_block:2,rules:[{blocks:"minecraft:cobweb",correct_for_drops:1b,speed:15.0f},{blocks:"#minecraft:sword_efficient",speed:1.5f}]},
		"minecraft:enchantments":{levels:{"minecraft:sharpness":3}},"minecraft:custom_name":'{"text":"Needle","color":"gold"}',"minecraft:damage":125,
		"shrinkbeyond:tiny":"minecraft:iron_sword","minecraft:max_damage":250},id:"shrinkbeyond:tiny"}""";
	private static final String CHAIN = "{count:7,Slot:1b,components:{\"shrinkbeyond:tiny\":\"minecraft:chain\"},id:\"shrinkbeyond:tiny\"}";
	private static final String BREAD = "{count:5,Slot:2b,components:{\"minecraft:food\":{saturation:6.0f,nutrition:5},\"shrinkbeyond:tiny\":\"minecraft:bread\"},id:\"shrinkbeyond:tiny\"}";
	private static final String ENTITY = "Motion:[0.0d,0.0d,0.0d],Rotation:[0.0f,0.0f],OnGround:1b,Air:300s,FallDistance:0.0f,Fire:-1s,";

	private static CompoundTag updated(GameTestHelper helper, TypeReference type, String saved) {
		int now = SharedConstants.getCurrentVersion().dataVersion().version();
		CompoundTag old = parse(helper, saved);
		CompoundTag before = old.copy();
		CompoundTag updated = (CompoundTag) DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, (Tag) old), OLD, now).getValue();
		helper.assertValueEqual(old, before, "what was read");
		return updated;
	}

	private static CompoundTag parse(GameTestHelper helper, String text) {
		try {
			return TagParser.parseCompoundFully(text);
		} catch (CommandSyntaxException e) {
			throw helper.assertionException(e.getMessage());
		}
	}

	private static ItemStack item(GameTestHelper helper, Tag tag) {
		return ItemStack.CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess()), tag)
			.getOrThrow(error -> helper.assertionException(error));
	}

	private static void assertSame(GameTestHelper helper, ItemStack found, ItemStack expected, String what) {
		if (!ItemStack.matches(found, expected)) {
			helper.fail(what + " is " + found + " " + found.getComponentsPatch() + " and not " + expected + " " + expected.getComponentsPatch());
		}
	}

	// Blocks

	/** A block entity of pixels as it comes out of an old chunk. */
	private static PixelBlockEntity pixels(GameTestHelper helper, String inside) {
		byte[] cells = new byte[PixelGrid.VOLUME];
		for (int i = 0; i < 16; i++) {
			cells[i] = (byte) (i % 4);
		}
		CompoundTag old = parse(helper, "{id:\"shrinkbeyond:pixels\",x:0,y:0,z:0,keepPacked:0b,grass_on_top:1b," + inside + "}");
		old.putByteArray("pixels", cells);
		CompoundTag chunk = updated(helper, References.CHUNK, "{xPos:0,zPos:0,Status:\"minecraft:full\",sections:[],block_entities:[" + old + ",{id:\"minecraft:chest\",x:1,y:0,z:0,Items:[" + CHAIN + "]}]}");
		CompoundTag updated = chunk.getListOrEmpty("block_entities").getCompoundOrEmpty(0);
		helper.assertValueEqual(updated.getStringOr("id", ""), "shrinkbeyond:pixels", "what it is");
		helper.setBlock(BLOCK, Pixels.BLOCK.get());
		PixelBlockEntity pixels = helper.getBlockEntity(BLOCK, PixelBlockEntity.class);
		pixels.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), updated));
		return pixels;
	}

	private static final String MATERIALS = """
		materials:[{Name:"minecraft:chain",Properties:{axis:"x",waterlogged:"false"},built:1b},{Name:"minecraft:oak_log",Properties:{axis:"z"},built:0b},
		{Name:"shrinkbeyond:grass",built:0b}]""";

	@GameTest(structure = EMPTY)
	public static void oldBuildsStand(GameTestHelper helper) {
		PixelGrid grid = pixels(helper, MATERIALS).grid();
		helper.assertValueEqual(grid.get(1), Blocks.IRON_CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.X), "chain");
		helper.assertTrue(grid.pixel(1).isBuilt(), "built");
		helper.assertValueEqual(grid.get(2), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), "log");
		helper.assertTrue(!grid.pixel(2).isBuilt(), "never built");
		helper.assertTrue(!grid.get(3).isAir(), "grass");
		helper.assertValueEqual(grid.count(), 12, "pixels");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void oldThingsInLittleBlocksAreKept(GameTestHelper helper) {
		PixelBlockEntity pixels = pixels(helper, """
			materials:[{Name:"minecraft:chest",Properties:{facing:"north",type:"single",waterlogged:"false"},built:1b},
			{Name:"minecraft:oak_sign",Properties:{rotation:"8",waterlogged:"false"},built:1b},{Name:"minecraft:lectern",Properties:{facing:"north",has_book:"true",powered:"false"},built:1b}],
			containers:[{at:1,last_slot:-1,cooldown:0,disabled:0,block:"minecraft:chest",name:'{"text":"Loot","color":"red"}',Items:[""" + SWORD + "," + CHAIN + "," + BREAD + """
			]}],
			signs:[{at:2,block:"minecraft:oak_sign",is_waxed:1b,front_text:{has_glowing_text:1b,color:"red",messages:['"Hello"','"tiny"','""','{"bold":true,"text":"world"}']},
			back_text:{has_glowing_text:0b,color:"black",messages:['""','""','""','""']}}],
			keepsakes:[{at:3,block:"minecraft:lectern",page:1,item:{count:1,id:"minecraft:written_book",components:{"minecraft:written_book_content":{title:{raw:"Diary"},author:"Dev",
			pages:[{raw:'"Page one"'},{raw:'"Page two"'}]}}}}]""");
		assertSame(helper, pixels.container(1).getItem(0), oldSword(helper), "sword");
		assertSame(helper, pixels.container(1).getItem(1), TinyItem.shrink(new ItemStack(Items.IRON_CHAIN, 7)), "chains");
		assertSame(helper, pixels.container(1).getItem(2), TinyItem.shrink(new ItemStack(Items.BREAD, 5)), "bread");
		helper.assertValueEqual(pixels.container(1).name().getString(), "Loot", "name");
		List<String> lines = pixels.writing(2).front().getMessages(false).stream().map(Component::getString).toList();
		helper.assertValueEqual(lines, List.of("Hello", "tiny", "", "world"), "writing");
		CompoundTag saved = pixels.saveWithoutMetadata(helper.getLevel().registryAccess());
		ItemStack book = item(helper, saved.getListOrEmpty("keepsakes").getCompoundOrEmpty(0).get("item"));
		helper.assertValueEqual(book.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().get(1).raw().getString(), "Page two", "book");
		helper.succeed();
	}

	// Items

	private static ItemStack oldSword(GameTestHelper helper) {
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 3);
		sword.setDamageValue(125);
		sword.set(DataComponents.CUSTOM_NAME, Component.literal("Needle").withColor(0xFFAA00));
		return TinyItem.shrink(sword);
	}

	@GameTest(structure = EMPTY)
	public static void oldTinyThingsAreLikeNewOnes(GameTestHelper helper) {
		CompoundTag player = updated(helper, References.PLAYER, "{DataVersion:3955,Inventory:[" + SWORD + "," + CHAIN + "," + BREAD + """
			,{count:1,Slot:3b,components:{"minecraft:max_stack_size":1,"minecraft:damage":0,"shrinkbeyond:tiny":"minecraft:shield","minecraft:banner_patterns":[],"minecraft:max_damage":336},id:"shrinkbeyond:tiny"}
			,{count:1,Slot:103b,components:{"minecraft:max_stack_size":1,"minecraft:damage":9,"shrinkbeyond:tiny":"minecraft:iron_helmet","minecraft:max_damage":165},id:"shrinkbeyond:tiny"}]}""");
		List<ItemStack> found = player.getListOrEmpty("Inventory").stream().map(tag -> item(helper, tag)).toList();
		assertSame(helper, found.get(0), oldSword(helper), "sword");
		assertSame(helper, found.get(1), TinyItem.shrink(new ItemStack(Items.IRON_CHAIN, 7)), "chains");
		assertSame(helper, found.get(2), TinyItem.shrink(new ItemStack(Items.BREAD, 5)), "bread");
		assertSame(helper, found.get(3), TinyItem.shrink(new ItemStack(Items.SHIELD)), "shield");
		ItemStack helmet = new ItemStack(Items.IRON_HELMET);
		helmet.setDamageValue(9);
		assertSame(helper, item(helper, player.getCompoundOrEmpty("equipment").get("head")), TinyItem.shrink(helmet), "helmet");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void oldDugBlocksKeepTheirHoles(GameTestHelper helper) {
		CompoundTag hotbar = updated(helper, References.PLAYER, """
			{Inventory:[{count:1,Slot:0b,id:"shrinkbeyond:dug",components:{"shrinkbeyond:dug":{into:"minecraft:chain",amount:4,block:{Name:"minecraft:chain",Properties:{axis:"z",waterlogged:"false"}},
			pixels:{grass_on_top:1b,materials:[{Name:"minecraft:chain",Properties:{axis:"z",waterlogged:"false"},built:0b}],details:[{at:5,disabled:0,name:'"Box"'}]}}}}]}""");
		DugBlock.Contents contents = DugBlock.contents(item(helper, hotbar.getListOrEmpty("Inventory").get(0)));
		BlockState chain = Blocks.IRON_CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Z);
		helper.assertValueEqual(contents.block(), chain, "block");
		helper.assertValueEqual(contents.into(), Items.IRON_CHAIN, "what it is crafted into");
		CompoundTag material = contents.pixels().getListOrEmpty("materials").getCompoundOrEmpty(0);
		helper.assertValueEqual(material.getStringOr("id", ""), "minecraft:iron_chain", "pixels");
		helper.assertValueEqual(contents.pixels().getListOrEmpty("details").getCompoundOrEmpty(0).getStringOr("name", ""), "Box", "name of a little box");
		helper.succeed();
	}

	// Entities

	private static Entity spawn(GameTestHelper helper, CompoundTag saved) {
		Entity entity = EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved), helper.getLevel(), new EntitySpawnRequest(EntitySpawnReason.LOAD, true))
			.orElseThrow(() -> helper.assertionException("Nothing came of " + saved));
		return entity;
	}

	@GameTest(structure = EMPTY)
	public static void oldLittleEntitiesAreKeptAndDoNotHoldBackOthers(GameTestHelper helper) {
		CompoundTag chunk = updated(helper, References.ENTITY_CHUNK, "{Position:[I;0,0],Entities:[" + """
			{id:"shrinkbeyond:little_frame",Facing:2b,Pixel:626,TileX:4,TileY:5,TileZ:6,ItemRotation:1b,Fixed:0b,Invisible:0b,GlowFrame:0b,ItemDropChance:1.0f,
			Item:{count:1,id:"minecraft:diamond_sword",components:{"minecraft:enchantments":{levels:{"minecraft:smite":2}}}},""" + ENTITY + """
			Pos:[4.15625d,5.15625d,6.498d]},
			{id:"shrinkbeyond:little_boat",Type:"cherry",CustomName:'"Boaty"',""" + ENTITY + """
			Pos:[1.0d,2.0d,3.0d]},
			{id:"shrinkbeyond:little_cart",Kind:"CHEST",Fuse:-1,Fuel:0,PushX:0.0d,PushZ:0.0d,Sucking:0b,
			Inside:{last_slot:-1,cooldown:0,disabled:0,block:"minecraft:chest",Items:[{count:2,Slot:3b,id:"minecraft:chain"}]},""" + ENTITY + """
			Pos:[1.0d,2.0d,3.0d]},
			{id:"shrinkbeyond:toy_car",Tiny:1b,Health:20.0f,GloveCompartment:[""" + CHAIN + "],attributes:[{id:\"minecraft:generic.movement_speed\",base:0.04d}]," + ENTITY + """
			Pos:[1.0d,2.0d,3.0d]},
			{id:"shrinkbeyond:falling_pixels",time:3,block:{grass_on_top:1b,materials:[{Name:"minecraft:chain",built:1b}]},""" + ENTITY + """
			Pos:[1.0d,2.0d,3.0d]},
			{id:"minecraft:zombie",Health:20.0f,HandItems:[""" + SWORD + ",{}],ArmorItems:[{},{},{},{}],attributes:[{id:\"minecraft:generic.scale\",base:1.0d," + """
			modifiers:[{id:"shrinkbeyond:tiny",amount:-0.9375d,operation:"add_multiplied_total"}]}],""" + ENTITY + """
			Pos:[1.0d,2.0d,3.0d]}]}""");
		List<CompoundTag> saved = chunk.getListOrEmpty("Entities").compoundStream().toList();
		LittleFrame frame = (LittleFrame) spawn(helper, saved.get(0));
		helper.assertValueEqual(frame.getPos(), new BlockPos(4, 5, 6), "where the frame hangs");
		helper.assertValueEqual(frame.getDirection(), Direction.NORTH, "where it faces");
		helper.assertTrue(frame.getItem().is(Items.DIAMOND_SWORD) && frame.getItem().isEnchanted(), "The frame lost what is in it");
		LittleBoat boat = (LittleBoat) spawn(helper, saved.get(1));
		helper.assertValueEqual(boat.getCustomName().getString(), "Boaty", "name of the boat");
		helper.assertValueEqual(boat.wood(), Items.CHERRY_BOAT, "wood");
		ItemStack carried = item(helper, saved.get(2).getCompoundOrEmpty("Inside").getListOrEmpty("Items").get(0));
		assertSame(helper, carried, new ItemStack(Items.IRON_CHAIN, 2), "what the cart carries");
		assertSame(helper, item(helper, saved.get(3).getListOrEmpty("GloveCompartment").get(0)), TinyItem.shrink(new ItemStack(Items.IRON_CHAIN, 7)), "what is in the car");
		CompoundTag falling = saved.get(4).getCompoundOrEmpty("block").getListOrEmpty("materials").getCompoundOrEmpty(0);
		helper.assertValueEqual(falling.getStringOr("id", ""), "minecraft:iron_chain", "what falls");
		LivingEntity zombie = (LivingEntity) spawn(helper, saved.get(5));
		assertSame(helper, zombie.getItemBySlot(EquipmentSlot.MAINHAND), oldSword(helper), "what the zombie holds");
		helper.assertValueEqual(zombie.getAttributeValue(Attributes.SCALE), 0.0625, "size of the zombie");
		for (CompoundTag entity : saved) {
			spawn(helper, entity);
			helper.assertTrue(!entity.contains("shrinkbeyond:real"), "A trace is left in " + entity);
		}
		helper.succeed();
	}

	// The world

	@GameTest(structure = EMPTY)
	public static void oldRulesStay(GameTestHelper helper) {
		CompoundTag level = updated(helper, References.LEVEL, """
			{GameRules:{tinyMonsters:"false",giantStomping:"true",keepInventory:"true"},Player:{Inventory:[{count:1,Slot:0b,id:"minecraft:chain"}]},
			WorldGenSettings:{seed:5L,dimensions:{"shrinkbeyond:crumbs":{},"shrinkbeyond:gap":{}}}}""");
		CompoundTag rules = level.getCompoundOrEmpty("game_rules");
		helper.assertValueEqual(rules.getBooleanOr("shrinkbeyond:tiny_monsters", true), false, "tiny monsters");
		helper.assertValueEqual(rules.getBooleanOr("shrinkbeyond:giant_stomping", false), true, "giant stomping");
		helper.assertValueEqual(rules.getBooleanOr("minecraft:keep_inventory", false), true, "keep inventory");
		helper.assertTrue(!rules.contains("tinyMonsters") && !rules.contains("giantStomping"), "The old names are still there");
		helper.succeed();
	}

	private static final class Remembered extends WorldData {
		private static final SavedDataType<Remembered> TYPE = type("test", () -> new Remembered(new CompoundTag()), Remembered::new);
		private final CompoundTag tag;

		private Remembered(CompoundTag tag) {
			this.tag = tag;
		}

		@Override
		protected CompoundTag save(CompoundTag to) {
			return to.merge(this.tag);
		}
	}

	@GameTest(structure = EMPTY)
	public static void oldNotesAreUpdatedOnce(GameTestHelper helper) {
		CompoundTag old = parse(helper, "{frozen:[{pos:5L,before:{Name:\"minecraft:chain\",Properties:{axis:\"x\"}}}],blocks:[{pos:6L,block:\"minecraft:chain\",pixels:[I;1,2]}]}");
		Remembered remembered = Remembered.TYPE.codec().parse(NbtOps.INSTANCE, old).getOrThrow();
		CompoundTag before = remembered.tag.getListOrEmpty("frozen").getCompoundOrEmpty(0).getCompoundOrEmpty("before");
		helper.assertValueEqual(before, parse(helper, "{id:\"minecraft:iron_chain\",properties:{axis:\"x\"}}"), "block");
		helper.assertValueEqual(remembered.tag.getListOrEmpty("blocks").getCompoundOrEmpty(0).getStringOr("block", ""), "minecraft:iron_chain", "name of a block");
		// What is saved now is left alone from then on.
		CompoundTag saved = (CompoundTag) Remembered.TYPE.codec().encodeStart(NbtOps.INSTANCE, new Remembered(old)).getOrThrow();
		CompoundTag again = Remembered.TYPE.codec().parse(NbtOps.INSTANCE, (Tag) saved).getOrThrow().tag;
		helper.assertValueEqual(again.get("frozen"), old.get("frozen"), "what was saved in this version");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void oldFilesMoveAlong(GameTestHelper helper) {
		try {
			Path world = Files.createTempDirectory("shrinkbeyond");
			Consumer<String> write = name -> {
				try {
					Files.createDirectories(world.resolve(name).getParent());
					Files.writeString(world.resolve(name), name);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			};
			List.of("data/shrinkbeyond_portals.dat", "DIM-1/data/shrinkbeyond_portals.dat", "DIM1/data/shrinkbeyond_holes.dat", "dimensions/shrinkbeyond/gap/data/shrinkbeyond_materials.dat").forEach(write);
			try (CopyOnWriteFileSystem files = CopyOnWriteFileSystem.create("test", world, world.resolveSibling(world.getFileName() + "-upgrade"), path -> false)) {
				new DimensionStorageFileFix(DataFixers.getDataFixer().getSchema(4772)).runFixOperations(files.rootPath(), new UpgradeProgress());
				for (String name : List.of(
					"minecraft/overworld/data/shrinkbeyond/portals", "minecraft/the_nether/data/shrinkbeyond/portals",
					"minecraft/the_end/data/shrinkbeyond/holes", "shrinkbeyond/gap/data/shrinkbeyond/materials"
				)) {
					helper.assertTrue(Files.exists(files.rootPath().resolve("dimensions/" + name + ".dat")), "There is no " + name);
				}
			}
			FileUtils.deleteDirectory(world.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		helper.succeed();
	}
}
