package shrinkbeyond.dev;

import net.minecraft.server.network.FilteredText;
import net.minecraft.world.item.DyeColor;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.depth.Journey;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyClipContext;
import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

@GameTestNamespace(ShrinkBeyond.ID)
public class HideoutTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	/** A tiny player just north of the block, with empty hands. */
	private static ServerPlayer visitor(GameTestHelper helper) {
		return Testing.tiny(helper, pixel(BLOCK, 8, 0, -2), Items.AIR);
	}

	private static void sneakClick(GameTestHelper helper, ServerPlayer player) {
		player.setShiftKeyDown(true);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 4, 1));
	}

	private static List<InnerLadder> ladders(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(InnerLadder.class, new AABB(helper.absolutePos(BLOCK)));
	}

	/** Where someone is, in pixels from the corner of the block. */
	private static Vec3 inBlock(GameTestHelper helper, ServerPlayer player) {
		return player.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16);
	}

	/** Uses what is held on whatever the player looks at, the way the game finds it. */
	private static void useWhereLooking(GameTestHelper helper, ServerPlayer player, float yaw, float pitch) {
		player.setYRot(yaw);
		player.setYHeadRot(yaw);
		player.setXRot(pitch);
		HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
		helper.assertTrue(hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK, "should be looking at a block");
		Testing.rightClick(player, (BlockHitResult) hit);
	}

	@GameTest(structure = EMPTY)
	public static void everyHidingPlace(GameTestHelper helper) {
		for (BlockState state : List.of(
			Blocks.CHEST.defaultBlockState(), Blocks.TRAPPED_CHEST.defaultBlockState(), Blocks.ENDER_CHEST.defaultBlockState(),
			Blocks.BARREL.defaultBlockState(), Blocks.SHULKER_BOX.defaultBlockState(), Blocks.DYED_SHULKER_BOX.pick(DyeColor.LIME).defaultBlockState(),
			Blocks.DECORATED_POT.defaultBlockState(), Blocks.CRAFTER.defaultBlockState()
		)) {
			helper.setBlock(BLOCK, state);
			ServerPlayer player = visitor(helper);
			sneakClick(helper, player);
			helper.assertTrue(Hideouts.isHidden(player), "should hide in " + state.getBlock());
			helper.assertTrue(player.containerMenu == player.inventoryMenu, "hiding should not open it");
			helper.assertTrue(BlockPos.containing(player.position()).equals(helper.absolutePos(BLOCK)), "should be inside");
			helper.assertTrue(helper.getLevel().noCollision(player), "there is room inside " + state.getBlock());
		}
		helper.setBlock(BLOCK, Blocks.CHEST);
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 0, -8), Items.AIR);
		sneakClick(helper, big);
		helper.assertFalse(Hideouts.isHidden(big), "big players do not fit");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void clickingNeverGetsYouOut(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CHEST);
		ServerPlayer player = visitor(helper);
		sneakClick(helper, player);
		sneakClick(helper, player);
		helper.assertTrue(Hideouts.isHidden(player), "knocking from inside does nothing");
		player.setShiftKeyDown(false);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 4, 2));
		helper.assertTrue(Hideouts.isHidden(player), "a plain click keeps you in");
		helper.assertTrue(player.containerMenu == player.inventoryMenu, "and opens nothing from inside");
		helper.succeed();
	}

	/** Those who may not dig never get in by knocking, but a friend can open the lid they stand on. */
	@GameTest(structure = EMPTY)
	public static void aLidThatShutsOverAVisitorLetsThemOut(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(BLOCK, ChestBlockEntity.class);
		ServerPlayer friend = Testing.survivor(helper, pixel(BLOCK, 8, 0, -16), Items.AIR);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 14, 8), Items.AIR);
		player.setGameMode(GameType.ADVENTURE);
		tick(player, 5);
		helper.assertFalse(Hideouts.isHidden(player), "fell through a shut lid");
		chest.startOpen(friend);
		tick(player, 40);
		helper.assertTrue(Hideouts.isHidden(player), "should fall in, not stand at " + inBlock(helper, player));
		chest.stopOpen(friend);
		tick(player, 5);
		helper.assertTrue(Math.abs(inBlock(helper, player).y - 14) < 0.1, "should be back on the lid, not at " + inBlock(helper, player));

		// With something over it there is still room on the lid.
		helper.setBlock(BLOCK.above(), Blocks.STONE);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 2);
		helper.assertFalse(Hideouts.isHidden(player), "still in there");
		helper.assertTrue(helper.getLevel().noCollision(player), "in a wall at " + inBlock(helper, player));

		// With a hole in it, or for someone who can dig one, nothing happens.
		player.setGameMode(GameType.SURVIVAL);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 5);
		helper.assertTrue(Hideouts.isHidden(player), "thrown out of their own");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(100.0);
		// A hole up in the wall, or in the lid itself, is no way out for anyone.
		for (PixelRegion hole : List.of(
			new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 10, 1), 1), new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 13, 8), 1)
		)) {
			Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
			player.setGameMode(GameType.SURVIVAL);
			Testing.move(helper, player, pixel(BLOCK, 8, 9, 4));
			PixelActions.dig(player, hole);
			helper.assertTrue(Shells.dug(chest).get(hole.corner()), "no hole at " + hole.corner());
			Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
			tick(player, 5);
			helper.assertTrue(Hideouts.isHidden(player), "thrown out of their own with a hole in it");
			player.setGameMode(GameType.ADVENTURE);
			tick(player, 5);
			helper.assertFalse(Hideouts.isHidden(player), "still in there with a hole they cannot reach");
		}

		player.setGameMode(GameType.SURVIVAL);
		digDoor(helper, player, 1);
		player.setGameMode(GameType.ADVENTURE);
		tick(player, 5);
		helper.assertTrue(Hideouts.isHidden(player), "thrown out with the door open");
		helper.succeed();
	}

	/** Nobody digs through a locked one without its key, so it lets them out too. */
	@GameTest(structure = EMPTY)
	public static void aLockedChestKeepsNobodyIn(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CHEST);
		ChestBlockEntity chest = helper.getBlockEntity(BLOCK, ChestBlockEntity.class);
		CompoundTag tag = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
		CompoundTag name = new CompoundTag();
		name.putString("minecraft:custom_name", "key");
		CompoundTag lock = new CompoundTag();
		lock.put("components", name);
		tag.put("lock", lock);
		chest.loadWithComponents(Testing.read(helper, tag));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 14, 8), Items.AIR);
		tick(player, 5);
		ItemStack key = new ItemStack(Items.TRIPWIRE_HOOK);
		key.set(DataComponents.CUSTOM_NAME, Component.literal("key"));
		player.setItemInHand(InteractionHand.MAIN_HAND, key);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 5);
		helper.assertTrue(Hideouts.isHidden(player), "thrown out with the key in hand");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		tick(player, 5);
		helper.assertFalse(Hideouts.isHidden(player), "locked in");
		helper.succeed();
	}

	/** A barrel set into a floor with a torch on it. What is under the floor may be somebody else's. */
	@GameTest(structure = EMPTY)
	public static void aBarrelDropsNobodyThroughTheFloorItIsIn(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(BLOCK.offset(-1, 0, -1), BLOCK.offset(1, 0, 1))) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(BLOCK, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		helper.setBlock(BLOCK.above(), Blocks.TORCH);
		BarrelBlockEntity barrel = helper.getBlockEntity(BLOCK, BarrelBlockEntity.class);
		ServerPlayer friend = Testing.survivor(helper, pixel(BLOCK, 8, 16, -8), Items.AIR);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 4, 16, 8), Items.AIR);
		player.setGameMode(GameType.ADVENTURE);
		tick(player, 5);
		barrel.startOpen(friend);
		tick(player, 40);
		helper.assertTrue(Hideouts.isHidden(player), "should fall in, not stand at " + inBlock(helper, player));
		barrel.stopOpen(friend);
		tick(player, 5);
		helper.assertTrue(inBlock(helper, player).distanceTo(new Vec3(4, 16, 8)) < 0.1, "should be back where they stood, not at " + inBlock(helper, player));

		// When nobody knows where that was, there is still room next to the torch.
		forget(helper, player);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 1);
		helper.assertTrue(Math.abs(inBlock(helper, player).y - 16) < 0.1 && helper.getLevel().noCollision(player), "should be on the lid, not at " + inBlock(helper, player));

		// And when there is none, they stay until somebody makes some.
		helper.setBlock(BLOCK.above(), Blocks.STONE);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 5);
		helper.assertTrue(Hideouts.isHidden(player), "got out through something solid, to " + inBlock(helper, player));

		// A hole that only leads into rock is no way out, not even one that is two wide.
		helper.setBlock(BLOCK.above(), Blocks.AIR);
		for (int x = 7; x <= 8; x++) {
			for (int y = 1; y <= 2; y++) {
				Shells.dig(barrel, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, 0), 1));
			}
		}
		tick(player, 2);
		helper.assertFalse(Hideouts.isHidden(player), "still in there with a hole into rock");
		helper.succeed();
	}

	/** A barrel in the wall of a house, which opens to the outside. */
	@GameTest(structure = EMPTY)
	public static void aBarrelInAWallLetsNobodyIntoTheHouse(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.NORTH));
		for (BlockPos pos : List.of(BLOCK.above(), BLOCK.below(), BLOCK.east(), BLOCK.west(), BLOCK.north().below())) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(BLOCK.north(), Blocks.STONE_SLAB);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 4, 8, -6), Items.AIR);
		player.setGameMode(GameType.ADVENTURE);
		tick(player, 5);

		// Somebody who leaves the game in there still comes out where they went in.
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		PlayerEvent.PlayerLoggedOutEvent.BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
		PlayerEvent.PlayerLoggedInEvent.BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
		tick(player, 2);
		helper.assertTrue(inBlock(helper, player).distanceTo(new Vec3(4, 8, -6)) < 0.1, "should be back where they stood, not at " + inBlock(helper, player));

		forget(helper, player);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 10);
		Vec3 at = inBlock(helper, player);
		helper.assertTrue(at.z < 0 && Math.abs(at.y - 8) < 0.1, "should be on the slab in front, not at " + at);

		// There is room in the house, but that is not theirs.
		helper.setBlock(BLOCK.north(), Blocks.STONE);
		forget(helper, player);
		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		tick(player, 5);
		helper.assertTrue(Hideouts.isHidden(player), "got into the house, at " + inBlock(helper, player));
		helper.succeed();
	}

	/** Makes the game forget where they last stood outside, as when they came flying in. */
	private static void forget(GameTestHelper helper, ServerPlayer player) {
		Testing.move(helper, player, pixel(BLOCK, 8, 60, 8));
		PlayerEvent.PlayerLoggedOutEvent.BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
	}

	/** Walks north for a while. */
	private static void walkNorth(ServerPlayer player) {
		player.setYRot(180.0F);
		player.setYHeadRot(180.0F);
		for (int i = 0; i < 60; i++) {
			player.zza = 1.0F;
			player.doTick();
		}
	}

	/** Digs the two pixels of wall in front of someone standing on the floor. */
	private static void digDoor(GameTestHelper helper, ServerPlayer player, double wall) {
		Testing.move(helper, player, pixel(BLOCK, 8.5, 1, wall + 2));
		for (int y = 1; y <= 2; y++) {
			PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, y, (int) wall), 1));
		}
	}

	@GameTest(structure = EMPTY)
	public static void diggingYourWayOut(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(BLOCK.below().offset(-2, 0, -2), BLOCK.below().offset(2, 0, 2))) {
			helper.setBlock(pos, Blocks.STONE);
		}
		for (var block : List.of(Blocks.BARREL, Blocks.CHEST, Blocks.SHULKER_BOX, Blocks.DECORATED_POT, Blocks.CRAFTER)) {
			helper.setBlock(BLOCK, Blocks.AIR);
			helper.setBlock(BLOCK, block);
			if (helper.getBlockEntity(BLOCK, BlockEntity.class) instanceof Container container) {
				container.setItem(0, new ItemStack(Items.DIAMOND, 3));
			}
			// The wall is at the first pixel that is not part of the room.
			double wall = Hideouts.inside(block.defaultBlockState()).minZ - 1;
			ServerPlayer player = visitor(helper);
			sneakClick(helper, player);
			player.setShiftKeyDown(false);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
			// Quick enough that the server believes a whole doorway at once.
			player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(100.0);
			Testing.move(helper, player, pixel(BLOCK, 8.5, 1, wall + 2));
			walkNorth(player);
			helper.assertTrue(Hideouts.isHidden(player), "the wall of " + block + " is solid");
			digDoor(helper, player, wall);
			walkNorth(player);
			helper.assertFalse(Hideouts.isHidden(player), "should walk out of " + block + ", at " + inBlock(helper, player));
			helper.assertTrue(inBlock(helper, player).z < wall, "out through the hole of " + block + ", at " + inBlock(helper, player));
			helper.assertBlockPresent(block, BLOCK);
			if (helper.getBlockEntity(BLOCK, BlockEntity.class) instanceof Container container) {
				helper.assertValueEqual(container.getItem(0).getCount(), 3, "diamonds still in " + block);
			}
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void piecesDugInsideStayInside(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.BARREL);
		ServerPlayer player = visitor(helper);
		sneakClick(helper, player);
		player.setShiftKeyDown(false);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		AABB room = Hideouts.inside(Blocks.BARREL.defaultBlockState());
		Testing.move(helper, player, pixel(BLOCK, 8.5, room.minY, 8.5));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, (int) room.minY - 1, 9), 1));
		helper.runAfterDelay(40, () -> {
			ItemEntity piece = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0)).getFirst();
			Vec3 at = piece.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16);
			helper.assertTrue(new AABB(0.0, 0.0, 0.0, 16.0, 16.0, 16.0).contains(at), "the piece should still be in the barrel, not at " + at);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void holesAreSavedWithTheBlock(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.BARREL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8.5, 0, -2), Items.IRON_AXE);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 1, 0), 1));
		BlockEntity barrel = helper.getBlockEntity(BLOCK, BlockEntity.class);
		helper.assertValueEqual(Shells.dug(barrel).cardinality(), 1, "dug from outside");
		CompoundTag saved = barrel.saveWithFullMetadata(helper.getLevel().registryAccess());
		BlockEntity loaded = BlockEntity.loadStatic(barrel.getBlockPos(), barrel.getBlockState(), saved, helper.getLevel().registryAccess());
		helper.assertTrue(Shells.dug(loaded).equals(Shells.dug(barrel)), "the hole is still there after loading");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void growingBurstsTheBarrel(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(BLOCK.below().offset(-2, 0, -2), BLOCK.below().offset(2, 0, 2))) {
			helper.setBlock(pos, Blocks.STONE);
		}
		helper.setBlock(BLOCK, Blocks.BARREL);
		helper.getBlockEntity(BLOCK, BarrelBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 3));
		ServerPlayer player = visitor(helper);
		sneakClick(helper, player);
		helper.assertTrue(Journey.bigger(player), "there should be room to grow");
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertItemEntityPresent(Items.DIAMOND, BLOCK, 2.0);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void diggingASign(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.SPRUCE_SIGN);
		SignBlockEntity sign = helper.getBlockEntity(BLOCK, SignBlockEntity.class);
		List<Component> lines = List.of(Component.empty(), Component.literal("hello"), Component.empty(), Component.empty());
		sign.setText(new SignText(lines, lines, DyeColor.BLACK, false), SignTextSlot.FRONT);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8.5, 0, 5), Items.IRON_AXE);
		// The post is two pixels thick, and one dig takes one of them.
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(7, 1, 7), 1));
		helper.assertValueEqual(Shells.dug(sign).cardinality(), 1, "pixels gone");
		helper.assertValueEqual(Testing.tinyCount(player, Items.SPRUCE_PLANKS), 1, "one tiny plank for one pixel");
		helper.assertBlockPresent(Blocks.SPRUCE_SIGN, BLOCK);
		helper.assertTrue(sign.getText(SignTextSlot.FRONT).getMessages(false).get(1).getString().equals("hello"), "the text is kept");
		helper.assertTrue(sign.getUpdateTag(helper.getLevel().registryAccess()).getIntArray(Shells.SAVED).orElseThrow().length == 1, "and clients are told");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void reachingOutThroughAHole(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.BARREL);
		helper.setBlock(BLOCK.north(), Blocks.BARREL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8.5, 1, 8.5), Items.IRON_AXE);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 0, 7), 1));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK.below()), PixelGrid.index(8, 15, 7), 1));
		helper.assertTrue(helper.getBlockState(BLOCK.below()).getBlock() instanceof PixelBlock, "the stone under the barrel has a hole in it");

		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setShiftKeyDown(true);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.north(), Direction.SOUTH, 8, 4, 16));
		helper.assertTrue(helper.absolutePos(BLOCK).equals(Hideouts.around(player)), "clicking never takes you anywhere");
		player.setShiftKeyDown(false);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.north(), Direction.SOUTH, 8, 4, 16));
		helper.assertTrue(helper.getBlockState(BLOCK.north()).getValue(BarrelBlock.OPEN), "but you can use what you reach");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void barrelWallsGiveWood(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.BARREL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8.5, 0, -2), Items.IRON_AXE);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 0, 0), 4));
		int dug = Shells.dug(helper.getBlockEntity(BLOCK, BlockEntity.class)).cardinality();
		helper.assertTrue(dug > 1, "pixels dug: " + dug);
		helper.assertValueEqual(Testing.tinyCount(player, Items.SPRUCE_PLANKS), dug, "tiny planks, one for every pixel");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBarrelThatWasDugIntoKeepsItsHoles(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.BARREL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8.5, 0, -2), Items.IRON_AXE);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 1, 0), 1));
		BitSet holes = (BitSet) Shells.dug(helper.getBlockEntity(BLOCK, BlockEntity.class)).clone();
		helper.assertTrue(!holes.isEmpty(), "dug");
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 0, -8), Items.IRON_AXE);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertItemEntityCountIs(Items.BARREL, BLOCK, 3.0, 0);
		List<ItemStack> barrels = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0)).stream()
			.map(ItemEntity::getItem).filter(stack -> stack.is(DugBlock.ITEM.get())).toList();
		helper.assertValueEqual(barrels.size(), 1, "barrels with holes");

		big.setItemInHand(InteractionHand.MAIN_HAND, barrels.getFirst().copy());
		Testing.rightClick(big, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertBlockPresent(Blocks.BARREL, BLOCK);
		helper.assertTrue(Shells.dug(helper.getBlockEntity(BLOCK, BlockEntity.class)).equals(holes), "with the same hole");

		helper.setBlock(BLOCK, Blocks.AIR);
		helper.setBlock(BLOCK, Blocks.BARREL);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertItemEntityCountIs(Items.BARREL, BLOCK, 3.0, 1);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void anOpenBarrelIsReallyOpen(GameTestHelper helper) {
		BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
		helper.setBlock(BLOCK, barrel);
		ServerPlayer player = visitor(helper);
		sneakClick(helper, player);
		helper.assertFalse(sees(helper, player), "closed on top");

		ServerPlayer builder = Testing.survivor(helper, pixel(BLOCK, 8, 0, -8), Items.AIR);
		Testing.rightClick(builder, Testing.hit(helper, BLOCK, Direction.NORTH, 8, 8, 0));
		helper.assertTrue(helper.getBlockState(BLOCK).getValue(BarrelBlock.OPEN), "the big player opened it");
		helper.assertTrue(Hideouts.isHidden(player), "and you stay in there");
		helper.assertTrue(sees(helper, player), "looking up out of it");
		helper.succeed();
	}

	/** Whether there is nothing straight above someone, as far as the barrel goes. */
	private static boolean sees(GameTestHelper helper, ServerPlayer player) {
		Vec3 eyes = player.getEyePosition();
		return player.level().clip(new TinyClipContext(eyes, eyes.add(0, 1.2, 0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player))
			.getType() == HitResult.Type.MISS;
	}

	@GameTest(structure = EMPTY)
	public static void breakingPopsYouOut(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DECORATED_POT);
		ServerPlayer player = visitor(helper);
		sneakClick(helper, player);
		helper.setBlock(BLOCK, Blocks.AIR);
		helper.runAfterDelay(3, () -> {
			helper.assertFalse(Hideouts.isHidden(player), "the pot is gone");
			helper.succeed();
		});
	}

	private static ServerPlayer inHopper(GameTestHelper helper) {
		return Testing.tiny(helper, pixel(BLOCK, 5, 11, 5), Items.AIR);
	}

	private static void tick(ServerPlayer player, int ticks) {
		for (int i = 0; i < ticks; i++) {
			player.doTick();
		}
	}

	@GameTest(structure = EMPTY)
	public static void hopperSlidesIntoTheChestBelow(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.CHEST);
		helper.setBlock(BLOCK, Blocks.HOPPER);
		ServerPlayer player = inHopper(helper);
		tick(player, 20);
		helper.assertTrue(Hideouts.isHidden(player), "should be in the chest, not at " + inBlock(helper, player));
		helper.assertTrue(BlockPos.containing(player.position()).equals(helper.absolutePos(BLOCK.below())), "the chest below");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void hopperDropsYouOutUnderneath(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.HOPPER);
		ServerPlayer player = inHopper(helper);
		tick(player, 20);
		helper.assertTrue(inBlock(helper, player).y < 0, "should be under the hopper, not at " + inBlock(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void switchedOffHopperKeepsYou(GameTestHelper helper) {
		helper.setBlock(BLOCK.east(), Blocks.REDSTONE_BLOCK);
		helper.setBlock(BLOCK, Blocks.HOPPER);
		helper.assertFalse(helper.getBlockState(BLOCK).getValue(HopperBlock.ENABLED), "powered hopper");
		ServerPlayer player = inHopper(helper);
		tick(player, 30);
		helper.assertTrue(Math.abs(inBlock(helper, player).y - 11) < 0.1, "should still be in the bowl, not at " + inBlock(helper, player));
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void laddersInACauldron(GameTestHelper helper) {
		BlockState water = Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
		helper.setBlock(BLOCK, water);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 2.4, 4, 8.5), Items.AIR);
		Testing.hold(player, Items.LADDER, 16);

		// The first one by looking at the wall, the way a player does it.
		useWhereLooking(helper, player, 90.0F, 0.0F);
		helper.assertValueEqual(ladders(helper).size(), 1, "ladders after clicking the wall");
		helper.assertTrue(ladders(helper).getFirst().facing() == Direction.EAST, "on the west wall");
		for (int y = 4; y < 16; y++) {
			Testing.move(helper, player, pixel(BLOCK, 2.4, Math.max(4, y - 2), 8.5));
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.EAST, 2, y + 0.5, 8.5));
		}
		helper.assertValueEqual(ladders(helper).size(), 12, "ladders all the way up");
		helper.assertTrue(helper.getBlockState(BLOCK) == water, "still a cauldron with water");
		helper.assertValueEqual(Testing.tinyCount(player, Items.LADDER), 4, "ladders left");

		Testing.move(helper, player, pixel(BLOCK, 2.4, 4, 8.5));
		helper.assertTrue(player.onClimbable(), "should be able to climb here");
		player.setYRot(90.0F);
		player.setYHeadRot(90.0F);
		boolean out = false;
		for (int i = 0; i < 100 && !out; i++) {
			player.setJumping(true);
			player.zza = 1.0F;
			player.doTick();
			Vec3 at = inBlock(helper, player);
			out = at.y > 15.9 && at.x < 1.7;
		}
		helper.assertTrue(out, "should climb out over the rim, got to " + inBlock(helper, player));

		Testing.move(helper, player, pixel(BLOCK, 8, 4, 8));
		helper.assertFalse(player.onClimbable(), "nothing to climb in the middle");

		InnerLadder ladder = ladders(helper).getFirst();
		player.attack(ladder);
		helper.assertTrue(ladder.isRemoved(), "punching takes it down");
		helper.assertValueEqual(Testing.tinyCount(player, Items.LADDER), 5, "and gives it back");

		helper.setBlock(BLOCK, Blocks.AIR);
		helper.runAfterDelay(3, () -> {
			helper.assertValueEqual(ladders(helper).size(), 0, "ladders after breaking the cauldron");
			int dropped = helper.getLevel().getEntities(EntityTypes.ITEM, new AABB(helper.absolutePos(BLOCK)).inflate(1.5), item -> TinyItem.isTiny(item.getItem()))
				.stream().mapToInt(item -> item.getItem().getCount()).sum();
			helper.assertValueEqual(dropped, 11, "dropped ladders");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void ladderOnALadderMakesItLonger(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.CAULDRON);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 2.4, 12, 8.5), Items.AIR);
		Testing.hold(player, Items.LADDER, 16);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.EAST, 2, 13.5, 8.5));
		helper.assertValueEqual(ladders(helper).size(), 1, "first ladder");

		player.setXRot(60.0F);
		ladders(helper).getFirst().interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertValueEqual(ladders(helper).size(), 2, "one more");
		helper.assertTrue(ladders(helper).stream().anyMatch(ladder -> Math.abs(ladder.getY() - helper.absolutePos(BLOCK).getY() - 12.0 / 16) < 1.0E-6), "below");

		player.setXRot(-60.0F);
		ladders(helper).getFirst().interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(ladders(helper).stream().anyMatch(ladder -> Math.abs(ladder.getY() - helper.absolutePos(BLOCK).getY() - 14.0 / 16) < 1.0E-6), "and above");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void laddersInAComposterAndHopper(GameTestHelper helper) {
		BlockState compost = Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 6);
		helper.setBlock(BLOCK, compost);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 2.4, 2, 8.5), Items.AIR);
		Testing.hold(player, Items.LADDER, 16);
		useWhereLooking(helper, player, 90.0F, 70.0F);
		helper.assertValueEqual(ladders(helper).size(), 1, "ladder in the compost");
		helper.assertTrue(player.onClimbable(), "climbable");
		helper.assertTrue(helper.getBlockState(BLOCK) == compost, "the compost is still there");
		ladders(helper).getFirst().discard();

		helper.setBlock(BLOCK, Blocks.HOPPER);
		Testing.move(helper, player, pixel(BLOCK, 2.4, 11, 8.5));
		useWhereLooking(helper, player, 90.0F, 70.0F);
		helper.assertValueEqual(ladders(helper).size(), 1, "ladder in the hopper");
		helper.assertTrue(player.containerMenu == player.inventoryMenu, "the hopper stays shut");
		tick(player, 30);
		helper.assertTrue(inBlock(helper, player).y > 10.9, "holding on to a ladder keeps you from sliding, at " + inBlock(helper, player));
		ladders(helper).getFirst().discard();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void diggingCakeFeedsYou(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.CAKE);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 6, 8, 6), Items.IRON_PICKAXE);
		player.getFoodData().setFoodLevel(6);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(4, 4, 4), 4));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "cake turns into pixels");
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		helper.assertValueEqual(grid.count(), 14 * 14 * 8 - 64, "pixels of cake left");
		helper.assertTrue(grid.get(4, 3, 4).getBlock() instanceof CakeBlock, "cake all the way through");
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 10, "food after eating 64 pixels");
		PixelActions.undo(player);
		helper.assertValueEqual(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count(), 14 * 14 * 8 - 64, "eaten cake stays eaten");

		player.getFoodData().setFoodLevel(20);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 4, 4), 4));
		PixelActions.undo(player);
		helper.assertValueEqual(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count(), 14 * 14 * 8 - 64, "digging while full can be undone");
		helper.succeed();
	}
}
