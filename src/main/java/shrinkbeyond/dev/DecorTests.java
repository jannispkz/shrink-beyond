package shrinkbeyond.dev;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundContainerSlotStateChangedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.little.Hangings;
import shrinkbeyond.little.LittleFrame;
import shrinkbeyond.little.LittlePainting;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;

/** Little flower pots, jukeboxes and bells, and that what goes into them comes out once. */
@GameTestNamespace(ShrinkBeyond.ID)
public class DecorTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper) {
		BlockPos origin = helper.absolutePos(BLOCK);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper).offset(x, y, z), Pixel.built(state));
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static BlockState at(GameTestHelper helper, int x) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, 0, 8);
	}

	private static LittleContainer inside(GameTestHelper helper, int x, int y) {
		PixelBlockEntity pixels = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
		return pixels.container(PixelGrid.index(x, y, 8));
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	/** How many of these tiny things lie around or are carried. */
	private static int found(GameTestHelper helper, ServerPlayer player, Item item) {
		ItemStack wanted = tiny(item, 1);
		int lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).stream()
			.map(ItemEntity::getItem).filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
		return lying + player.getInventory().getNonEquipmentItems().stream()
			.filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
	}

	private static void place(GameTestHelper helper, ServerPlayer player, Item item, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(item, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x + 0.5, 16, 8.5));
	}

	/** Uses what is held on top of the little thing there. */
	private static void click(GameTestHelper helper, ServerPlayer player, ItemStack held, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, x + 0.5, 0.3, 8.5));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, int x) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, 0, 8), 1));
	}

	@GameTest(structure = EMPTY)
	public static void aLittlePotTakesAPlantAndGivesItBack(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.FLOWER_POT, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.FLOWER_POT), "no pot");

		ItemStack flowers = tiny(Items.POPPY, 3);
		click(helper, player, flowers, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.POTTED_POPPY), "not planted");
		helper.assertValueEqual(flowers.getCount(), 2, "flowers left");
		click(helper, player, flowers, 4);
		helper.assertValueEqual(flowers.getCount(), 2, "flowers after clicking a full pot");

		player.getInventory().clearContent();
		click(helper, player, ItemStack.EMPTY, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.FLOWER_POT), "pot not emptied");
		helper.assertValueEqual(found(helper, player, Items.POPPY), 1, "flower back");

		player.getInventory().clearContent();
		click(helper, player, tiny(Items.CACTUS, 1), 4);
		helper.assertTrue(at(helper, 4).is(Blocks.POTTED_CACTUS), "no cactus");
		player.getInventory().clearContent();
		dig(helper, player, 4);
		helper.assertValueEqual(found(helper, player, Items.FLOWER_POT), 1, "pots");
		helper.assertValueEqual(found(helper, player, Items.CACTUS), 1, "cacti");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleJukeboxTakesADiscAndGivesItBack(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.JUKEBOX, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.JUKEBOX), "no jukebox");

		click(helper, player, new ItemStack(Items.MUSIC_DISC_CAT), 4);
		helper.assertTrue(inside(helper, 4, 0).isEmpty(), "took a normal disc");

		ItemStack disc = tiny(Items.MUSIC_DISC_CAT, 1);
		click(helper, player, disc, 4);
		helper.assertTrue(disc.isEmpty(), "disc still in hand");
		helper.assertTrue(at(helper, 4).getValue(JukeboxBlock.HAS_RECORD), "not playing");
		helper.assertTrue(TinyItem.grow(inside(helper, 4, 0).getItem(0)).is(Items.MUSIC_DISC_CAT), "disc not in");

		click(helper, player, ItemStack.EMPTY, 4);
		helper.assertTrue(inside(helper, 4, 0).isEmpty(), "disc stuck");
		helper.assertFalse(at(helper, 4).getValue(JukeboxBlock.HAS_RECORD), "still playing");
		helper.assertValueEqual(found(helper, player, Items.MUSIC_DISC_CAT), 1, "discs out");

		helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).forEach(ItemEntity::discard);
		player.getInventory().clearContent();
		click(helper, player, tiny(Items.MUSIC_DISC_CAT, 1), 4);
		player.getInventory().clearContent();
		dig(helper, player, 4);
		helper.assertValueEqual(found(helper, player, Items.MUSIC_DISC_CAT), 1, "discs after digging");
		helper.assertValueEqual(found(helper, player, Items.JUKEBOX), 1, "jukeboxes");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleHoppersAndComparatorsWorkALittleJukebox(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.JUKEBOX.defaultBlockState());
		build(helper, 5, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
		build(helper, 6, 0, 8, Blocks.REDSTONE_WIRE.defaultBlockState());
		build(helper, 4, 1, 8, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		inside(helper, 4, 1).setItem(0, tiny(Items.STICK, 1));
		inside(helper, 4, 1).setItem(1, tiny(Items.MUSIC_DISC_WARD, 1));
		inside(helper, 4, 1).setItem(2, tiny(Items.MUSIC_DISC_CAT, 1));
		helper.startSequence()
			// A disc that plays "ward" reads as ten, however full the jukebox is.
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 6).getValue(RedstoneWireBlock.POWER), 10, "signal"))
			.thenIdle(30)
			.thenExecute(() -> {
				helper.assertTrue(at(helper, 4).getValue(JukeboxBlock.HAS_RECORD), "not playing");
				helper.assertFalse(inside(helper, 4, 1).getItem(0).isEmpty(), "a stick went in");
				helper.assertFalse(inside(helper, 4, 1).getItem(2).isEmpty(), "a second disc went in");
			})
			.thenSucceed();
	}

	/** Where bells were heard, real ones only: what sounds in the hidden world is cancelled there. */
	private static final List<Vec3> RINGS = new CopyOnWriteArrayList<>();

	static {
		PlayLevelSoundEvent.AtPosition.BUS.addListener(Priority.LOWEST, event -> {
			if (event.getSound() != null && event.getSound().value() == SoundEvents.BELL_BLOCK) {
				RINGS.add(event.getPosition());
			}
		});
	}

	private static long rings(GameTestHelper helper) {
		AABB around = new AABB(helper.absolutePos(BLOCK)).inflate(0.5);
		return RINGS.stream().filter(around::contains).count();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleBellRingsByHandAndByRedstone(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.BELL, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.BELL), "no bell");
		helper.assertValueEqual(at(helper, 4).getValue(BellBlock.ATTACHMENT), BellAttachType.FLOOR, "standing");
		helper.assertValueEqual(at(helper, 4).getValue(BellBlock.FACING), Direction.SOUTH, "facing");
		Stat<?> rung = Stats.CUSTOM.get(Stats.BELL_RING);
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				// A bell on the floor rings from the front or the back.
				Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 4.5, 0.5, 8));
				helper.assertValueEqual(player.getStats().getValue(rung), 1, "rung by hand");
			})
			.thenWaitUntil(() -> helper.assertValueEqual(rings(helper), 1L, "heard"))
			.thenExecute(() -> build(helper, 3, 0, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> {
				helper.assertTrue(at(helper, 4).getValue(BellBlock.POWERED), "not powered");
				helper.assertValueEqual(rings(helper), 2L, "heard by redstone");
			})
			.thenExecute(() -> {
				player.getInventory().clearContent();
				// As with a big one, only a pickaxe gets a bell back.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
				dig(helper, player, 4);
				helper.assertValueEqual(found(helper, player, Items.BELL), 1, "bells");
			})
			.thenSucceed();
	}

	private static List<ArmorStand> stands(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ArmorStand.class, new AABB(helper.absolutePos(BLOCK)).inflate(0.5));
	}

	private static ArmorStand stand(GameTestHelper helper, ServerPlayer player) {
		place(helper, player, Items.ARMOR_STAND, 4);
		helper.assertValueEqual(stands(helper).size(), 1, "stands");
		return stands(helper).getFirst();
	}

	/** Clicks the stand this many pixels of a big stand above its feet, as the game tells the server. */
	private static void use(ServerPlayer player, ArmorStand stand, ItemStack held, double height) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		player.interactOn(stand, InteractionHand.MAIN_HAND, new Vec3(0.0, height * stand.getScale(), 0.0));
	}

	@GameTest(structure = EMPTY)
	public static void aLittleArmourStandWearsTinyThings(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		ArmorStand stand = stand(helper, player);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "stand still in hand");
		helper.assertTrue(stand.getBbHeight() < 0.13F, "too tall: " + stand.getBbHeight());

		use(player, stand, new ItemStack(Items.IRON_CHESTPLATE), 1.2);
		helper.assertTrue(stand.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "put on a normal one");
		use(player, stand, tiny(Items.IRON_CHESTPLATE, 1), 1.2);
		helper.assertTrue(stand.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "not wearing it");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "still in hand");
		use(player, stand, tiny(Items.CARVED_PUMPKIN, 3), 1.8);
		helper.assertTrue(stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN), "no pumpkin head");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "pumpkins left");

		use(player, stand, ItemStack.EMPTY, 1.2);
		helper.assertTrue(stand.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "not taken off");
		helper.assertTrue(ItemStack.isSameItemSameComponents(player.getMainHandItem(), tiny(Items.IRON_CHESTPLATE, 1)), "not tiny again");

		player.getInventory().clearContent();
		// Two punches take it down.
		stand.hurt(player.damageSources().playerAttack(player), 1.0F);
		stand.hurt(player.damageSources().playerAttack(player), 1.0F);
		helper.assertTrue(stand.isRemoved(), "still standing");
		helper.assertValueEqual(found(helper, player, Items.ARMOR_STAND), 1, "stands back");
		helper.assertValueEqual(found(helper, player, Items.CARVED_PUMPKIN), 1, "pumpkins back");
		helper.assertTrue(
			helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.5)).stream()
				.allMatch(item -> TinyItem.isTiny(item.getItem())),
			"something normal fell out"
		);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void anExplosionLeavesTinyThingsOfALittleArmourStand(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		ArmorStand stand = stand(helper, player);
		use(player, stand, tiny(Items.GOLDEN_BOOTS, 1), 0.2);
		player.getInventory().clearContent();
		stand.hurt(player.damageSources().explosion(null, null), 10.0F);
		helper.assertTrue(stand.isRemoved(), "still standing");
		helper.assertValueEqual(found(helper, player, Items.GOLDEN_BOOTS), 1, "boots");
		helper.succeed();
	}

	/** A stand has no place for what animals wear, so that stays in the hand. */
	@GameTest(structure = EMPTY)
	public static void anArmourStandKeepsNothingMadeForAnimals(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		ArmorStand stand = helper.spawn(EntityTypes.ARMOR_STAND, new Vec3(1.5, 2.0, 1.5));
		for (Item item : new Item[] {Items.IRON_HORSE_ARMOR, Items.WOLF_ARMOR, Items.CARPET.pick(DyeColor.RED)}) {
			use(player, stand, tiny(item, 1), 1.2);
			helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left of " + item);
		}
		use(player, stand, tiny(Items.IRON_CHESTPLATE, 1), 1.2);
		helper.assertTrue(player.getMainHandItem().isEmpty() && !stand.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "armour does not go on");
		helper.succeed();
	}

	private static <T extends Entity> List<T> hanging(GameTestHelper helper, Class<T> kind) {
		return helper.getLevel().getEntitiesOfClass(kind, new AABB(helper.absolutePos(BLOCK)).inflate(0.5));
	}

	/** A little wall of stone, a pixel thick, facing north. */
	private static void wall(GameTestHelper helper, int width, int height) {
		for (int x = 2; x < 2 + width; x++) {
			for (int y = 0; y < height; y++) {
				build(helper, x, y, 9, Blocks.STONE.defaultBlockState());
			}
		}
	}

	/** Hangs what is held on the north face of the wall at this pixel. */
	private static void hang(GameTestHelper helper, ServerPlayer player, Item item, int x, int y) {
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(item, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, x + 0.5, y + 0.5, 9));
	}

	/** Or it would end up behind a wall across from them. */
	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleFramesAndPaintingsDropThingsRightThere(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		wall(helper, 9, 3);
		hang(helper, player, Items.ITEM_FRAME, 3, 1);
		hang(helper, player, Items.PAINTING, 8, 1);
		List<HangingEntity> all = hanging(helper, HangingEntity.class);
		helper.assertValueEqual(all.size(), 2, "hanging");
		for (HangingEntity one : all) {
			ItemEntity item = one.spawnAtLocation(helper.getLevel(), new ItemStack(Items.DIAMOND));
			Vec3 away = item.position().subtract(one.position()).scale(16);
			helper.assertTrue(away.horizontalDistance() < 0.5, "fell " + away + " pixels away from " + one);
			helper.assertTrue(helper.getLevel().noCollision(item), "in the wall");
			item.discard();
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleItemFrameShowsAndGivesBackATinyThing(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		wall(helper, 5, 3);
		hang(helper, player, Items.ITEM_FRAME, 4, 1);
		helper.assertValueEqual(hanging(helper, LittleFrame.class).size(), 1, "frames");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "frame still in hand");
		LittleFrame frame = hanging(helper, LittleFrame.class).getFirst();
		AABB box = frame.getBoundingBox();
		helper.assertTrue(box.getXsize() < 1.0 / 16 && box.getYsize() < 1.0 / 16, "too big: " + box);
		Vec3 inPixels = box.getCenter().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16);
		helper.assertTrue(Math.abs(inPixels.x - 4.5) < 0.01 && Math.abs(inPixels.y - 1.5) < 0.01 && inPixels.z > 8.9 && inPixels.z < 9, "at " + inPixels);
		helper.assertTrue(frame.survives(), "does not hold");

		hang(helper, player, Items.ITEM_FRAME, 4, 1);
		helper.assertValueEqual(hanging(helper, LittleFrame.class).size(), 1, "two in one place");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
		frame.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(frame.getItem().isEmpty(), "took a normal diamond");
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.DIAMOND, 2));
		frame.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(frame.getItem().is(Items.DIAMOND), "nothing in it");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "diamonds left");
		frame.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(frame.getRotation(), 1, "turned");

		// What is saved comes back where it was.
		CompoundTag saved = Testing.saved(frame);
		LittleFrame again = new LittleFrame(Hangings.FRAME.get(), helper.getLevel());
		again.load(Testing.read(helper, saved));
		helper.assertTrue(again.getBoundingBox().getCenter().distanceTo(box.getCenter()) < 1.0E-6, "moved on loading");

		player.getInventory().clearContent();
		// With the wall gone it falls down, frame and diamond.
		helper.startSequence()
			.thenExecute(() -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE)))
			.thenExecute(() -> PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 1, 9), 1)))
			.thenWaitUntil(() -> helper.assertTrue(frame.isRemoved(), "still hanging"))
			.thenExecute(() -> {
				helper.assertValueEqual(found(helper, player, Items.ITEM_FRAME), 1, "frames back");
				helper.assertValueEqual(found(helper, player, Items.DIAMOND), 1, "diamonds back");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleGlowFrameGlowsAndComesBackAsOne(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		wall(helper, 5, 3);
		hang(helper, player, Items.GLOW_ITEM_FRAME, 4, 1);
		hang(helper, player, Items.ITEM_FRAME, 2, 1);
		helper.assertValueEqual(hanging(helper, LittleFrame.class).size(), 2, "frames");
		LittleFrame frame = hanging(helper, LittleFrame.class).stream().filter(LittleFrame::isGlowing).findFirst().orElseThrow();
		LittleFrame again = new LittleFrame(Hangings.FRAME.get(), helper.getLevel());
		again.load(Testing.read(helper, Testing.saved(frame)));
		helper.assertTrue(again.isGlowing(), "went out on loading");
		helper.assertFalse(again.isCurrentlyGlowing(), "seen through walls after loading");
		for (LittleFrame hanging : hanging(helper, LittleFrame.class)) {
			hanging.hurt(player.damageSources().playerAttack(player), 1.0F);
		}
		helper.assertValueEqual(found(helper, player, Items.GLOW_ITEM_FRAME), 1, "glow frames back");
		helper.assertValueEqual(found(helper, player, Items.ITEM_FRAME), 1, "plain frames back");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittlePaintingFillsTheWallItHasAndComesBackTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		wall(helper, 4, 2);
		hang(helper, player, Items.PAINTING, 3, 0);
		helper.assertValueEqual(hanging(helper, LittlePainting.class).size(), 1, "paintings");
		LittlePainting painting = hanging(helper, LittlePainting.class).getFirst();
		int width = painting.getVariant().value().width();
		int height = painting.getVariant().value().height();
		helper.assertTrue(width <= 4 && height <= 2 && width * height >= 2, "picture " + width + " by " + height);
		AABB box = painting.getBoundingBox();
		helper.assertTrue(Math.abs(box.getXsize() * 16 - width) < 0.01 && Math.abs(box.getYsize() * 16 - height) < 0.01, "box " + box);
		helper.assertTrue(painting.survives(), "does not hold");
		LittlePainting again = new LittlePainting(Hangings.PAINTING.get(), helper.getLevel());
		again.load(Testing.read(helper, Testing.saved(painting)));
		helper.assertTrue(again.getBoundingBox().getCenter().distanceTo(box.getCenter()) < 1.0E-6, "moved on loading");

		player.getInventory().clearContent();
		painting.hurt(player.damageSources().playerAttack(player), 0.0F);
		helper.assertTrue(painting.isRemoved(), "still hanging");
		helper.assertValueEqual(found(helper, player, Items.PAINTING), 1, "paintings back");
		helper.succeed();
	}

	private static PixelBlockEntity pixels(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	private static String line(LittleSigns.Writing writing, boolean front, int line) {
		return writing.side(front).getMessages(false).get(line).getString();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleSignIsWrittenDyedAndWaxed(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.OAK_SIGN, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.OAK_SIGN), "no sign");
		helper.assertValueEqual(at(helper, 4).getValue(StandingSignBlock.ROTATION), 8, "turned to the writer");
		PixelRegion region = new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 0, 8), 1);
		int index = region.corner();

		// The player stands north of it, in front of it.
		LittleSigns.write(player, region, true, List.of("Tiny", "\u00a7cHouse", "", ""));
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 0), "Tiny", "first line");
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 1), "House", "colour codes taken out");
		LittleSigns.write(player, region, true, List.of("Again", "", "", ""));
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 0), "Tiny", "wrote without opening it");

		click(helper, player, ItemStack.EMPTY, 4);
		LittleSigns.write(player, region, true, List.of("Home", "", "", ""));
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 0), "Home", "second go");

		ItemStack dye = tiny(Items.DYE.pick(DyeColor.RED), 2);
		click(helper, player, dye, 4);
		helper.assertValueEqual(pixels(helper).writing(index).front().getColor(), DyeColor.RED, "colour");
		helper.assertValueEqual(dye.getCount(), 1, "dye left");

		// Words stay through saving and loading, as they do for whoever comes near.
		PixelBlockEntity copy = new PixelBlockEntity(helper.absolutePos(BLOCK), Pixels.BLOCK.get().defaultBlockState());
		copy.loadWithComponents(Testing.read(helper, pixels(helper).getUpdateTag(helper.getLevel().registryAccess())));
		helper.assertValueEqual(line(copy.writing(index), true, 0), "Home", "words after loading");

		click(helper, player, tiny(Items.HONEYCOMB, 1), 4);
		helper.assertTrue(pixels(helper).writing(index).waxed(), "not waxed");
		click(helper, player, ItemStack.EMPTY, 4);
		LittleSigns.write(player, region, true, List.of("Changed", "", "", ""));
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 0), "Home", "wrote on a waxed sign");

		player.getInventory().clearContent();
		dig(helper, player, 4);
		helper.assertValueEqual(found(helper, player, Items.OAK_SIGN), 1, "signs");
		build(helper, 4, 0, 8, Blocks.OAK_SIGN.defaultBlockState());
		helper.assertValueEqual(line(pixels(helper).writing(index), true, 0), "", "a new sign is blank");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleSignHangsOnALittleWall(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		wall(helper, 4, 2);
		hang(helper, player, Items.SPRUCE_SIGN, 3, 1);
		BlockState sign = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(3, 1, 8);
		helper.assertTrue(sign.is(Blocks.SPRUCE_WALL_SIGN), "no wall sign but " + sign);
		helper.assertValueEqual(sign.getValue(WallSignBlock.FACING), Direction.NORTH, "facing");
		helper.succeed();
	}

	private static void slot(ServerPlayer player, int slot, boolean open) {
		player.connection.handleContainerSlotStateChanged(new ServerboundContainerSlotStateChangedPacket(slot, player.containerMenu.containerId, open));
	}

	private static BlockState pixel(GameTestHelper helper, int x, int y) {
		return Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(x, y, 8);
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleCrafterCraftsTinyThingsWhenPowered(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		build(helper, 4, 0, 8, Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.ORIENTATION, FrontAndTop.EAST_UP));
		build(helper, 5, 0, 8, Blocks.CHEST.defaultBlockState());
		click(helper, player, ItemStack.EMPTY, 4);
		helper.assertTrue(player.containerMenu instanceof CrafterMenu, "it did not open");
		CrafterMenu menu = (CrafterMenu) player.containerMenu;
		helper.assertTrue(menu.stillValid(player), "shuts at once");
		helper.assertFalse(menu.getSlot(0).mayPlace(new ItemStack(Items.OAK_LOG)), "took a big thing");

		slot(player, 8, false);
		menu.broadcastChanges();
		helper.assertTrue(menu.isSlotDisabled(8), "slot not shut");
		helper.assertFalse(menu.getSlot(8).mayPlace(tiny(Items.OAK_LOG, 1)), "a shut slot took something");
		menu.getSlot(4).set(tiny(Items.OAK_LOG, 2));
		menu.broadcastChanges();
		ItemStack shown = menu.getSlot(45).getItem();
		helper.assertTrue(ItemStack.isSameItemSameComponents(shown, tiny(Items.OAK_PLANKS, 1)), "shows " + shown);
		helper.assertValueEqual(inside(helper, 4, 0).getItem(4).getCount(), 2, "logs in the crafter");
		helper.assertFalse(inside(helper, 4, 0).canPlaceItem(4, tiny(Items.OAK_LOG, 1)), "a hopper would stack before spreading");
		player.closeContainer();

		build(helper, 4, 0, 9, Blocks.REDSTONE_BLOCK.defaultBlockState());
		helper.startSequence().thenWaitUntil(() -> {
			ItemStack planks = inside(helper, 5, 0).getItem(0);
			helper.assertTrue(ItemStack.isSameItemSameComponents(planks, tiny(Items.OAK_PLANKS, 1)) && planks.getCount() == 4, "no planks yet, but " + planks);
		}).thenWaitUntil(() -> helper.assertFalse(pixel(helper, 4, 0).getValue(BlockStateProperties.CRAFTING), "stays lit"))
		.thenExecute(() -> {
			helper.assertValueEqual(inside(helper, 4, 0).getItem(4).getCount(), 1, "logs left, one craft per signal");
			player.getInventory().clearContent();
			dig(helper, player, 4);
			helper.assertValueEqual(found(helper, player, Items.OAK_LOG), 1, "log out of the dug crafter");
			helper.assertValueEqual(found(helper, player, Items.CRAFTER), 1, "the crafter itself");
		}).thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aComparatorCountsTheFilledAndShutSlotsOfALittleCrafter(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.CRAFTER, 4);
		helper.assertTrue(at(helper, 4).is(Blocks.CRAFTER), "no crafter");
		helper.assertValueEqual(at(helper, 4).getValue(BlockStateProperties.ORIENTATION), FrontAndTop.NORTH_UP, "mouth back at the builder");
		build(helper, 5, 0, 8, Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
		build(helper, 6, 0, 8, Blocks.REDSTONE_WIRE.defaultBlockState());
		click(helper, player, ItemStack.EMPTY, 4);
		slot(player, 0, false);
		slot(player, 1, false);
		player.containerMenu.getSlot(2).set(tiny(Items.STICK, 1));
		player.closeContainer();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(pixel(helper, 6, 0).getValue(RedstoneWireBlock.POWER), 3, "signal"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void anExplosionSpillsWhatIsInALittleChestOnce(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		build(helper, 4, 0, 8, Blocks.CHEST.defaultBlockState());
		build(helper, 8, 0, 8, Blocks.CRAFTER.defaultBlockState());
		inside(helper, 4, 0).setItem(5, tiny(Items.DIAMOND, 3));
		inside(helper, 8, 0).setItem(0, tiny(Items.EMERALD, 2));
		player.getInventory().clearContent();
		BlockPos target = helper.absolutePos(BLOCK);
		// Only this block, so that the tests next door are left alone.
		helper.getLevel().explode(null, null, new ExplosionDamageCalculator() {
			@Override
			public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power) {
				return pos.equals(target);
			}

			@Override
			public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
				return false;
			}
		}, Vec3.atCenterOf(target), 3.0F, false, Level.ExplosionInteraction.BLOCK);
		helper.assertTrue(helper.getLevel().getBlockState(target).isAir(), "still there");
		helper.assertValueEqual(found(helper, player, Items.DIAMOND), 3, "diamonds");
		helper.assertValueEqual(found(helper, player, Items.EMERALD), 2, "emeralds");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleSignComesOffOnceWhenTheFloorGoes(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper);
		place(helper, player, Items.OAK_SIGN, 4);
		player.getInventory().clearContent();
		helper.setBlock(BLOCK.below(), Blocks.AIR);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(found(helper, player, Items.OAK_SIGN), 1, "signs"))
			.thenIdle(20)
			.thenExecute(() -> helper.assertValueEqual(found(helper, player, Items.OAK_SIGN), 1, "signs a second later"))
			.thenSucceed();
	}
}

