package shrinkbeyond.dev;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.item.DyeColor;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.LevelData;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestNamespace;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.car.ToyCars;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.Littles;
import shrinkbeyond.mixin.CircuitChunkMapAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyFurnace;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** What friends build, drop and own stays theirs, and nothing is lost or made out of nothing. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class SharedWorldTests {
	private static final String EMPTY = "shrinkbeyond:empty";
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	private static final int TIMEOUT = 1200;
	private static final Set<BlockPos> CLAIMS = new HashSet<>();
	private static boolean listening;

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos origin = helper.absolutePos(block);
		return new BlockPos(origin.getX() * 16, origin.getY() * 16, origin.getZ() * 16);
	}

	private static void set(GameTestHelper helper, BlockPos block, int x, int y, int z, Pixel pixel) {
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(first(helper, block).offset(x, y, z), pixel);
		pixels.updateNeighbours();
		helper.assertTrue(pixels.write(), "could not build");
	}

	private static void build(GameTestHelper helper, int x, int y, int z, BlockState state) {
		set(helper, BLOCK, x, y, z, Pixel.built(state));
	}

	private static BlockState at(GameTestHelper helper, BlockPos block, int x, int y, int z) {
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(block));
		return grid == null ? Blocks.BEDROCK.defaultBlockState() : grid.get(x, y, z);
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return at(helper, BLOCK, x, y, z);
	}

	private static PixelBlockEntity pixels(GameTestHelper helper) {
		return (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
	}

	private static LittleContainer inside(GameTestHelper helper, int x, int y, int z) {
		return pixels(helper).container(PixelGrid.index(x, y, z));
	}

	private static PixelRegion region(GameTestHelper helper, int x, int y, int z) {
		return new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(x, y, z), 1);
	}

	private static ItemStack tiny(Item item, int count) {
		return TinyItem.shrink(new ItemStack(item, count));
	}

	private static ItemStack named(Item item, String name) {
		ItemStack stack = tiny(item, 1);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return stack;
	}

	private static ServerPlayer player(GameTestHelper helper, double x, double z) {
		return Testing.tiny(helper, Testing.pixel(BLOCK, x, 0, z), Items.AIR);
	}

	private static void onFloor(GameTestHelper helper, ServerPlayer player, ItemStack held, double x, double z) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x, 16, z));
	}

	private static List<ItemEntity> lying(GameTestHelper helper, Item item) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0), there -> TinyItem.grow(there.getItem()).is(item));
	}

	private static int count(GameTestHelper helper, Item item) {
		return lying(helper, item).stream().mapToInt(there -> there.getItem().getCount()).sum();
	}

	/** Runs something while nobody may change this block. */
	private static void claimed(GameTestHelper helper, BlockPos block, Runnable test) {
		if (!listening) {
			listening = true;
			BlockEvent.BreakEvent.BUS.addListener(event -> {
				if (CLAIMS.contains(event.getPos())) {
					event.setResult(Result.DENY);
				}
			});
		}
		BlockPos claim = helper.absolutePos(block);
		CLAIMS.add(claim);
		try {
			test.run();
		} finally {
			CLAIMS.remove(claim);
		}
	}

	private static Chicken chicken(GameTestHelper helper, double x, double y, double z) {
		Chicken chicken = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, Testing.pixel(BLOCK, x, y, z));
		TinyAnimals.shrink(chicken);
		chicken.setPos(helper.absoluteVec(Testing.pixel(BLOCK, x, y, z)));
		return chicken;
	}

	private static void silkTouch(GameTestHelper helper, ServerPlayer player) {
		player.getMainHandItem().enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
	}

	// Building

	@GameTest(structure = EMPTY)
	public static void aWideBrushLeavesTheChestBesideItAlone(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, named(Items.CHEST, "Mine"), 8.5, 8.5);
		inside(helper, 8, 0, 8).setItem(0, tiny(Items.DIAMOND, 3));
		Brush.set(player, 2);
		onFloor(helper, player, tiny(Items.OAK_PLANKS, 64), 9.5, 9.5);
		Brush.set(player, 1);
		helper.assertTrue(at(helper, 9, 0, 9).is(Blocks.OAK_PLANKS) && at(helper, 8, 0, 8).is(Blocks.CHEST), "not built as meant");
		LittleContainer chest = inside(helper, 8, 0, 8);
		helper.assertValueEqual(chest.getItem(0).getCount(), 3, "diamonds");
		helper.assertTrue(chest.name() != null && chest.name().getString().equals("Mine"), "name " + chest.name());
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void undoLeavesWhatAFriendDropped(GameTestHelper helper) {
		floor(helper);
		for (int x = 6; x <= 7; x++) {
			build(helper, x, 0, 8, Blocks.OAK_PLANKS.defaultBlockState());
		}
		ServerPlayer player = player(helper, 6.5, 6.5);
		ServerPlayer friend = player(helper, 7.5, 6.5);
		PixelActions.remove(player, region(helper, 6, 0, 8));
		PixelActions.remove(friend, region(helper, 7, 0, 8));
		helper.runAfterDelay(50, () -> {
			helper.assertValueEqual(lying(helper, Items.OAK_PLANKS).size(), 2, "drops, which belong to two players");
			// The one their own digging gave them is gone for good.
			lying(helper, Items.OAK_PLANKS).stream().filter(item -> !Orbit.isSomeoneElses(item, player)).forEach(ItemEntity::discard);
			helper.assertValueEqual(count(helper, Items.OAK_PLANKS), 1, "left");
			PixelActions.undo(player);
			helper.assertTrue(at(helper, 6, 0, 8).isAir(), "undone with somebody else's plank");
			helper.assertValueEqual(count(helper, Items.OAK_PLANKS), 1, "the friend's plank");
			PixelActions.undo(friend);
			helper.assertTrue(at(helper, 7, 0, 8).is(Blocks.OAK_PLANKS), "the friend can undo");
			helper.assertValueEqual(count(helper, Items.OAK_PLANKS), 0, "planks left");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void silkTouchKeepsWhatIsBuiltOnASlab(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.STONE_SLAB);
		build(helper, 8, 8, 8, Blocks.OAK_PLANKS.defaultBlockState());
		build(helper, 9, 8, 8, Blocks.OAK_PLANKS.defaultBlockState());
		ServerPlayer plain = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.IRON_PICKAXE);
		ServerPlayer silk = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.IRON_PICKAXE);
		silkTouch(helper, silk);
		silk.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertValueEqual(count(helper, DugBlock.ITEM.get()), 1, "slabs with what is on them");
		helper.assertTrue(count(helper, Items.OAK_PLANKS) == 0 && count(helper, Items.STONE_SLAB) == 0, "fell apart");
		silk.setItemInHand(InteractionHand.MAIN_HAND, lying(helper, DugBlock.ITEM.get()).getFirst().getItem().copy());
		lying(helper, DugBlock.ITEM.get()).forEach(ItemEntity::discard);
		Testing.rightClick(silk, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertTrue(at(helper, 9, 8, 8).is(Blocks.OAK_PLANKS) && at(helper, 3, 7, 3).is(Blocks.STONE_SLAB), "not the same again");

		plain.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertTrue(count(helper, Items.OAK_PLANKS) == 2 && count(helper, Items.STONE_SLAB) == 1, "without silk touch it all comes off");
		helper.succeed();
	}

	// Other people's land

	@GameTest(structure = EMPTY)
	public static void halfABedOnClaimedLandStays(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 13.0, 8.5);
		player.setYRot(-90.0F);
		onFloor(helper, player, tiny(Items.BED.pick(DyeColor.RED), 1), 15.5, 8.5);
		BlockPos next = BLOCK.east();
		helper.assertTrue(at(helper, 15, 0, 8).is(Blocks.BED.pick(DyeColor.RED)) && at(helper, next, 0, 0, 8).is(Blocks.BED.pick(DyeColor.RED)), "no bed across the border");
		ServerPlayer stranger = player(helper, 13.0, 8.5);
		claimed(helper, next, () -> helper.assertFalse(PixelActions.remove(stranger, region(helper, 15, 0, 8)), "dug half of it"));
		helper.assertTrue(at(helper, 15, 0, 8).is(Blocks.BED.pick(DyeColor.RED)) && at(helper, next, 0, 0, 8).is(Blocks.BED.pick(DyeColor.RED)), "bed gone");
		helper.assertTrue(PixelActions.remove(stranger, region(helper, 15, 0, 8)), "should come off otherwise");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void anAnchorDoesNotBlowUpOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 2));
		ServerPlayer player = player(helper, 8.5, 6.0);
		claimed(helper, BLOCK, () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5)));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.RESPAWN_ANCHOR), "blew up");
		Testing.rightClick(player(helper, 8.5, 6.0), Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(at(helper, 8, 0, 8).isAir(), "does not blow up at all")).thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void whoMayNotBuildMayNotWrite(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 6.5, 4.5);
		onFloor(helper, player, tiny(Items.OAK_SIGN, 1), 6.5, 8.5);
		LittleSigns.write(player, region(helper, 6, 0, 8), true, List.of("Keep", "out", "", ""));
		ServerPlayer visitor = player(helper, 6.5, 4.5);
		visitor.setGameMode(GameType.ADVENTURE);
		for (ItemStack held : new ItemStack[] {tiny(Items.HONEYCOMB, 1), tiny(Items.DYE.pick(DyeColor.RED), 1), ItemStack.EMPTY}) {
			visitor.setItemInHand(InteractionHand.MAIN_HAND, held);
			Testing.rightClick(visitor, Testing.hit(helper, BLOCK, Direction.NORTH, 6.5, 0.5, 8.5));
		}
		LittleSigns.write(visitor, region(helper, 6, 0, 8), true, List.of("Come", "in", "", ""));
		LittleSigns.Writing writing = pixels(helper).writing(PixelGrid.index(6, 0, 8));
		helper.assertFalse(writing.waxed(), "waxed it");
		helper.assertValueEqual(writing.front().getMessages(false).get(0).getString(), "Keep", "first line");
		helper.assertFalse(writing.front().getColor() == net.minecraft.world.item.DyeColor.RED, "dyed it");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aSignOnClaimedLandKeepsWhatHoldsIt(GameTestHelper helper) {
		floor(helper);
		build(helper, 15, 2, 8, Blocks.OAK_PLANKS.defaultBlockState());
		BlockPos next = BLOCK.east();
		set(helper, next, 0, 2, 8, Pixel.built(Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)));
		ServerPlayer stranger = player(helper, 13.0, 8.5);
		claimed(helper, next, () -> helper.assertFalse(PixelActions.remove(stranger, region(helper, 15, 2, 8)), "dug away what the sign hangs on"));
		helper.assertTrue(at(helper, next, 0, 2, 8).is(Blocks.OAK_WALL_SIGN) && at(helper, 15, 2, 8).is(Blocks.OAK_PLANKS), "sign or wall gone");
		helper.assertTrue(PixelActions.remove(stranger, region(helper, 15, 2, 8)), "should come off otherwise");
		helper.assertTrue(at(helper, next, 0, 2, 8).isAir(), "sign left in the air");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void undoLeavesASignOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		BlockPos next = BLOCK.east();
		for (boolean claimed : new boolean[] {true, false}) {
			ServerPlayer player = player(helper, 13.0, 8.5);
			onFloor(helper, player, tiny(Items.OAK_PLANKS, 1), 15.5, 8.5);
			helper.assertTrue(at(helper, 15, 0, 8).is(Blocks.OAK_PLANKS), "no plank");
			set(helper, next, 0, 0, 8, Pixel.built(Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)));
			if (claimed) {
				claimed(helper, next, () -> PixelActions.undo(player));
				helper.assertTrue(at(helper, 15, 0, 8).is(Blocks.OAK_PLANKS), "took what the sign hangs on");
				set(helper, next, 0, 0, 8, Pixel.AIR);
				build(helper, 15, 0, 8, Blocks.AIR.defaultBlockState());
			} else {
				PixelActions.undo(player);
				helper.assertTrue(at(helper, 15, 0, 8).isAir(), "not undone otherwise");
			}
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void undoGivesBackWhatAFriendPutOnIt(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 6.5);
		onFloor(helper, player, tiny(Items.OAK_PLANKS, 1), 8.5, 8.5);
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.OAK_PLANKS), "no plank");
		ServerPlayer friend = player(helper, 8.5, 6.5);
		friend.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.TORCH, 1));
		Testing.rightClick(friend, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
		helper.assertTrue(at(helper, 8, 1, 8).is(Blocks.TORCH), "no torch on it");
		PixelActions.undo(player);
		helper.assertTrue(at(helper, 8, 0, 8).isAir(), "not undone");
		helper.assertTrue(at(helper, 8, 1, 8).isAir(), "torch left in the air");
		helper.assertValueEqual(count(helper, Items.TORCH), 1, "torches given back");
		helper.succeed();
	}

	/** What is put into the old one after that would be nowhere. */
	@GameTest(structure = EMPTY)
	public static void whatIsBrokenAndPutBackWhileOpenShuts(GameTestHelper helper) {
		floor(helper);
		for (Block block : new Block[] {Blocks.CHEST, Blocks.BARREL, Blocks.DISPENSER, Blocks.HOPPER, Blocks.CRAFTER, Blocks.FURNACE, Blocks.SMOKER, Blocks.BREWING_STAND}) {
			build(helper, 8, 0, 8, block.defaultBlockState());
			ServerPlayer player = player(helper, 8.5, 6.5);
			Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
			helper.assertTrue(player.containerMenu != player.inventoryMenu, "did not open: " + block);
			helper.assertTrue(player.containerMenu.stillValid(player), "shuts at once: " + block);
			ServerPlayer friend = player(helper, 8.5, 6.5);
			helper.assertTrue(PixelActions.remove(friend, region(helper, 8, 0, 8)), "could not dig: " + block);
			PixelActions.undo(friend);
			helper.assertTrue(at(helper, 8, 0, 8).is(block), "not put back: " + block);
			helper.assertFalse(player.containerMenu.stillValid(player), "still open: " + block);
			player.closeContainer();
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void undoNeedsWhatHeldIt(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.OAK_PLANKS.defaultBlockState());
		build(helper, 8, 1, 8, Blocks.TORCH.defaultBlockState());
		ServerPlayer player = player(helper, 8.5, 6.5);
		helper.assertTrue(PixelActions.remove(player, region(helper, 8, 1, 8)), "could not take the torch");
		build(helper, 8, 0, 8, Blocks.AIR.defaultBlockState());
		helper.assertValueEqual(count(helper, Items.TORCH), 1, "torches before");
		PixelActions.undo(player);
		helper.assertTrue(at(helper, 8, 1, 8).isAir(), "torch put back in the air");
		helper.assertValueEqual(count(helper, Items.TORCH), 1, "torches after");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aGolemTakesNothingFromClaimedLand(GameTestHelper helper) {
		floor(helper);
		BlockPos next = BLOCK.east();
		build(helper, 14, 1, 8, Blocks.IRON_BLOCK.defaultBlockState());
		build(helper, 15, 0, 8, Blocks.IRON_BLOCK.defaultBlockState());
		build(helper, 15, 1, 8, Blocks.IRON_BLOCK.defaultBlockState());
		set(helper, next, 0, 1, 8, Pixel.built(Blocks.IRON_BLOCK.defaultBlockState()));
		ServerPlayer stranger = player(helper, 15.5, 5.5);
		stranger.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CARVED_PUMPKIN, 2));
		claimed(helper, next, () -> Testing.rightClick(stranger, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 2, 8.5)));
		helper.assertTrue(at(helper, 15, 2, 8).is(Blocks.CARVED_PUMPKIN), "the pumpkin itself goes there");
		helper.assertTrue(at(helper, next, 0, 1, 8).is(Blocks.IRON_BLOCK) && at(helper, 14, 1, 8).is(Blocks.IRON_BLOCK), "iron gone");

		helper.assertTrue(PixelActions.remove(stranger, region(helper, 15, 2, 8)), "could not take the pumpkin off");
		Testing.rightClick(stranger, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 2, 8.5));
		helper.assertTrue(at(helper, next, 0, 1, 8).isAir() && at(helper, 15, 2, 8).isAir(), "no golem when nobody minds");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aGolemLeavesWhatHangsOnItOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		BlockPos next = BLOCK.east();
		build(helper, 15, 0, 8, Blocks.SNOW_BLOCK.defaultBlockState());
		build(helper, 15, 1, 8, Blocks.SNOW_BLOCK.defaultBlockState());
		set(helper, next, 0, 1, 8, Pixel.built(Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)));
		ServerPlayer stranger = player(helper, 15.5, 5.5);
		stranger.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CARVED_PUMPKIN, 2));
		claimed(helper, next, () -> Testing.rightClick(stranger, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 2, 8.5)));
		helper.assertTrue(at(helper, 15, 2, 8).is(Blocks.CARVED_PUMPKIN), "the pumpkin itself goes there");
		helper.assertTrue(at(helper, next, 0, 1, 8).is(Blocks.WALL_TORCH) && at(helper, 15, 1, 8).is(Blocks.SNOW_BLOCK), "torch or snow gone");

		ServerPlayer other = player(helper, 15.5, 5.5);
		helper.assertTrue(PixelActions.remove(other, region(helper, 15, 2, 8)), "could not take the pumpkin off");
		other.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CARVED_PUMPKIN, 1));
		Testing.rightClick(other, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 2, 8.5));
		helper.assertTrue(at(helper, next, 0, 1, 8).isAir() && at(helper, 15, 2, 8).isAir(), "no golem when nobody minds");
		helper.assertValueEqual(count(helper, Items.TORCH), 1, "torches on the floor");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void halfABedOnClaimedLandDoesNotBlowUp(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(helper.absolutePos(BLOCK).getX(), 140, helper.absolutePos(BLOCK).getZ());
		BlockPos foot = block.west();
		nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, true);
		nether.setChunkForced(foot.getX() >> 4, foot.getZ() >> 4, true);
		for (BlockPos pos : new BlockPos[] {block, foot}) {
			nether.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			nether.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
		}
		BlockPos head = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16 + 8);
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
		PixelLevel pixels = new PixelLevel(nether);
		pixels.set(head, Pixel.built(bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD)));
		pixels.set(head.west(), Pixel.built(bed));
		helper.assertTrue(pixels.write(), "could not build");

		ServerPlayer stranger = elsewhere(nether, new Vec3(block.getX() + 3.5 / 16, block.getY(), block.getZ() + 8.5 / 16));
		BlockHitResult click = new BlockHitResult(new Vec3(block.getX() + 0.5 / 16, block.getY() + 0.55 / 16, block.getZ() + 8.5 / 16), Direction.UP, block, false);
		CLAIMS.add(foot);
		try {
			claimed(helper, BLOCK, () -> Testing.rightClick(stranger, click));
		} finally {
			CLAIMS.remove(foot);
		}
		helper.assertTrue(new PixelLevel(nether).pixel(head).state().is(Blocks.BED.pick(DyeColor.RED)), "blew up with the foot on claimed land");
		Testing.rightClick(stranger, click);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(new PixelLevel(nether).pixel(head).isAir(), "does not blow up at all"))
			.thenExecute(() -> {
				nether.setChunkForced(block.getX() >> 4, block.getZ() >> 4, false);
				nether.setChunkForced(foot.getX() >> 4, foot.getZ() >> 4, false);
			})
			.thenSucceed();
	}

	/** Someone tiny in another world than the test, who is not added to it. */
	private static ServerPlayer elsewhere(ServerLevel level, Vec3 at) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "tester"), false);
		ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie);
		Testing.ready(player);
		player.setGameMode(GameType.SURVIVAL);
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		player.setPos(at);
		return player;
	}

	// Homes

	private static TeleportTransition comeBack(ServerPlayer player) {
		player.setHealth(0.0F);
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		player.setHealth(20.0F);
		return back;
	}

	@GameTest(structure = EMPTY)
	public static void everyoneHasTheirOwnBedInABlock(GameTestHelper helper) {
		floor(helper);
		ServerPlayer[] players = {player(helper, 2.5, 6.0), player(helper, 13.5, 6.0)};
		int[] beds = {2, 13};
		for (int i = 0; i < 2; i++) {
			onFloor(helper, players[i], tiny(Items.BED.pick(DyeColor.RED), 1), beds[i] + 0.5, 8.5);
			helper.assertTrue(at(helper, beds[i], 0, 9).is(Blocks.BED.pick(DyeColor.RED)), "no bed");
		}
		for (int i = 0; i < 2; i++) {
			players[i].setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			Testing.rightClick(players[i], Testing.hit(helper, BLOCK, Direction.UP, beds[i] + 0.5, 0.55, 8.5));
			helper.assertValueEqual(Testing.home(players[i]), helper.absolutePos(BLOCK), "home");
		}
		for (int i = 0; i < 2; i++) {
			Vec3 bed = helper.absoluteVec(Testing.pixel(BLOCK, beds[i] + 0.5, 0, 9.0));
			Vec3 back = comeBack(players[i]).position();
			helper.assertTrue(back.distanceTo(bed) < 3.0 / 16, "player " + i + " came back " + back.distanceTo(bed) * 16 + " pixels from their bed");
		}
		PixelActions.remove(players[0], region(helper, 2, 0, 8));
		helper.assertTrue(comeBack(players[0]).missingRespawnBlock(), "came back to somebody else's bed");
		helper.assertFalse(comeBack(players[1]).missingRespawnBlock(), "the other one still has theirs");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bigPlayersFromTheEndEndUpTinyWithoutRoom(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 5.5, 4.0);
		onFloor(helper, player, tiny(Items.BED.pick(DyeColor.RED), 1), 5.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 5.5, 0.55, 6.5));
		TinySize.setScale(player, 1.0);
		player.refreshDimensions();
		// The game asks like this for every way out of the End but the first.
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		back.postTeleportTransition().onTransition(player);
		helper.assertFalse(TinySize.isTiny(player), "there is room to stay big");

		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(4, 5, 4))) {
			if (!pos.equals(BLOCK)) {
				helper.setBlock(pos, Blocks.STONE);
			}
		}
		back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		player.setPos(back.position());
		back.postTeleportTransition().onTransition(player);
		helper.assertTrue(TinySize.isTiny(player), "big inside a little house");
		helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().deflate(1.0E-6)), "inside something");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aGiantFromTheEndIsOnlyTinyInALittleHouse(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 5.5, 4.0);
		onFloor(helper, player, tiny(Items.BED.pick(DyeColor.RED), 1), 5.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 5.5, 0.55, 6.5));
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(4, 5, 4))) {
			if (!pos.equals(BLOCK)) {
				helper.setBlock(pos, Blocks.STONE);
			}
		}
		TinySize.setScale(player, 1.0);
		GiantSize.setScale(player, GiantSize.BIG);
		player.refreshDimensions();
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		player.setPos(back.position());
		back.postTeleportTransition().onTransition(player);
		helper.assertFalse(GiantSize.isGiant(player), "still a giant as well");
		helper.assertTrue(Math.abs(player.getScale() - TinySize.TINY_SCALE) < 1.0E-6, "size " + player.getScale());
		helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().deflate(1.0E-6)), "inside something");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void bigPlayersStayBigByALittleAnchorWithRoom(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(helper.absolutePos(BLOCK).getX(), 160, helper.absolutePos(BLOCK).getZ());
		for (BlockPos pos : BlockPos.betweenClosed(block.offset(-2, -1, -2), block.offset(2, 3, 2))) {
			nether.setBlockAndUpdate(pos, (pos.getY() < block.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
		}
		PixelLevel pixels = new PixelLevel(nether);
		BlockPos anchor = new BlockPos(block.getX() * 16 + 8, block.getY() * 16, block.getZ() * 16 + 8);
		pixels.set(anchor, Pixel.built(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 1)));
		helper.assertTrue(pixels.write(), "could not build");
		ServerPlayer player = elsewhere(nether, new Vec3(block.getX() + 0.5, block.getY(), block.getZ() + 0.3));
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(Level.NETHER, block, 0.0F, 0.0F), false), false);
		TinySize.setScale(player, 1.0);
		player.refreshDimensions();
		TeleportTransition back = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		back.postTeleportTransition().onTransition(player);
		helper.assertFalse(back.missingRespawnBlock(), "no way home");
		helper.assertFalse(TinySize.isTiny(player), "there is room to stay big");
		helper.assertValueEqual(new PixelLevel(nether).pixel(anchor).state().getValue(RespawnAnchorBlock.CHARGE), 1, "charge, as nobody died");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aRoofOverAChewerStopsTheMeal(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 8.5);
		player.getFoodData().setFoodLevel(10);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.BROWN_MUSHROOM, 1));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "should start to eat");
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(4, 4, 4))) {
			if (!pos.equals(BLOCK)) {
				helper.setBlock(pos, Blocks.BEDROCK);
			}
		}
		for (int i = 0; i < 60; i++) {
			player.doTick();
		}
		helper.assertFalse(player.isUsingItem(), "still chewing");
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 10, "food");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "mushrooms");
		helper.succeed();
	}

	// Machines

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void loneTntGoesOffAndDoublesNothing(GameTestHelper helper) {
		floor(helper);
		for (int x = 4; x <= 12; x++) {
			if (x != 8) {
				set(helper, BLOCK, x, 0, 8, Pixel.natural(Blocks.DIAMOND_BLOCK.defaultBlockState()));
			}
		}
		build(helper, 8, 0, 8, Blocks.TNT.defaultBlockState());
		ServerPlayer player = player(helper, 8.5, 5.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.FLINT_AND_STEEL, 1));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5)))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 7, 0, 8).isAir() && at(helper, 9, 0, 8).isAir(), "no bang"))
			.thenIdle(5)
			.thenExecute(() -> {
				int gone = 0;
				for (int x = 4; x <= 12; x++) {
					gone += x != 8 && at(helper, x, 0, 8).isAir() ? 1 : 0;
				}
				helper.assertValueEqual(count(helper, Items.DIAMOND_BLOCK), 0, "whole blocks out of pieces");
				helper.assertValueEqual(count(helper, Items.DIAMOND), gone, "diamonds");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aCrushedPieceComesOffOnce(GameTestHelper helper) {
		floor(helper);
		build(helper, 4, 0, 8, Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
		set(helper, BLOCK, 5, 0, 8, Pixel.natural(Blocks.MELON.defaultBlockState()));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 3, 0, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 5, 0, 8).is(Blocks.PISTON_HEAD), "not pushed out: " + at(helper, 5, 0, 8)))
			.thenIdle(10)
			.thenExecute(() -> {
				helper.assertValueEqual(count(helper, Items.MELON), 0, "melons out of a piece");
				helper.assertValueEqual(count(helper, Items.MELON_SLICE), 1, "slices");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void pipesFillAComposterOneByOne(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 14, 8, Blocks.STONE.defaultBlockState());
		build(helper, 8, 15, 8, Blocks.COMPOSTER.defaultBlockState());
		IItemHandler pipe = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
		helper.assertValueEqual(pipe.insertItem(0, tiny(Items.PUMPKIN_PIE, 10), false).getCount(), 9, "pies given back");
		helper.assertValueEqual(at(helper, 8, 15, 8).getValue(ComposterBlock.LEVEL), 1, "level");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aLittleHopperGetsTheBoneMeal(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.HOPPER.defaultBlockState());
		build(helper, 8, 1, 8, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 8));
		build(helper, 7, 0, 8, Blocks.COMPARATOR.defaultBlockState());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 8, 1, 8).getValue(ComposterBlock.LEVEL), 0, "level"))
			.thenExecute(() -> helper.assertValueEqual(inside(helper, 8, 0, 8).countItem(tiny(Items.BONE_MEAL, 1).getItem()), 1, "bone meal in the hopper"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aPipeLosesNothingInACartThatIsGone(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 8, Blocks.RAIL.defaultBlockState());
		helper.assertTrue(LittleCart.place(helper.getLevel(), first(helper, BLOCK).offset(0, 0, 8), named(Items.CHEST_MINECART, "Cargo")), "no cart");
		LittleCart cart = helper.getLevel().getEntitiesOfClass(LittleCart.class, new AABB(helper.absolutePos(BLOCK))).getFirst();
		IItemHandler pipe = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
		helper.assertTrue(pipe.insertItem(0, tiny(Items.DIAMOND, 2), false).isEmpty(), "does not go in");
		cart.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
		helper.assertValueEqual(pipe.insertItem(0, tiny(Items.DIAMOND, 3), false).getCount(), 3, "given back");
		helper.assertTrue(pipe.extractItem(0, 1, false).isEmpty(), "something is still in it");
		helper.assertValueEqual(count(helper, Items.DIAMOND), 2, "diamonds that fell out");
		helper.assertValueEqual(lying(helper, Items.CHEST_MINECART).getFirst().getItem().getHoverName().getString(), "Cargo", "name");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleDispenserWetsAndDriesStairs(GameTestHelper helper) {
		floor(helper);
		BlockState dispenser = Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
		build(helper, 3, 0, 8, dispenser);
		build(helper, 4, 0, 8, Blocks.OAK_STAIRS.defaultBlockState());
		inside(helper, 3, 0, 8).setItem(0, tiny(Items.WATER_BUCKET, 1));
		for (boolean wet : new boolean[] {true, false}) {
			LittleMachines.fire(helper.getLevel(), region(helper, 3, 0, 8), dispenser, inside(helper, 3, 0, 8));
			helper.assertTrue(at(helper, 4, 0, 8).is(Blocks.OAK_STAIRS), "stairs gone");
			helper.assertValueEqual(at(helper, 4, 0, 8).getValue(BlockStateProperties.WATERLOGGED), wet, "wet");
			helper.assertTrue(TinyItem.grow(inside(helper, 3, 0, 8).getItem(0)).is(wet ? Items.BUCKET : Items.WATER_BUCKET), "wrong bucket");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aCrafterGivesAComposterOnlyOneThing(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 2, 8, Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.ORIENTATION, FrontAndTop.DOWN_SOUTH));
		build(helper, 8, 1, 8, Blocks.COMPOSTER.defaultBlockState());
		inside(helper, 8, 2, 8).setItem(0, tiny(Items.HAY_BLOCK, 1));
		helper.startSequence()
			.thenIdle(5)
			.thenExecute(() -> build(helper, 7, 2, 8, Blocks.REDSTONE_BLOCK.defaultBlockState()))
			.thenWaitUntil(() -> helper.assertValueEqual(at(helper, 8, 1, 8).getValue(ComposterBlock.LEVEL), 1, "level"))
			.thenExecute(() -> helper.assertValueEqual(count(helper, Items.WHEAT), 8, "wheat spat out"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aWholeStackSpreadsOverALittleCrafter(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 15, 8, Blocks.CRAFTER.defaultBlockState());
		IItemHandler pipe = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
		helper.assertTrue(ItemHandlerHelper.insertItem(pipe, tiny(Items.OAK_PLANKS, 4), false).isEmpty(), "not all went in");
		LittleContainer crafter = inside(helper, 8, 15, 8);
		for (int slot = 0; slot < 9; slot++) {
			helper.assertValueEqual(crafter.getItem(slot).getCount(), slot < 4 ? 1 : 0, "planks in slot " + slot);
		}
		helper.assertTrue(ItemHandlerHelper.insertItem(pipe, tiny(Items.OAK_PLANKS, 23), false).isEmpty(), "not all the others went in");
		helper.assertValueEqual(crafter.getItems().stream().mapToInt(ItemStack::getCount).sum(), 27, "planks");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleTntLeavesBedrockAndChestsAlone(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(4, 1, 4))) {
			helper.setBlock(pos, Blocks.BEDROCK);
		}
		helper.setBlock(BLOCK.east(), Blocks.CHEST);
		for (int z = 6; z <= 10; z += 2) {
			build(helper, 15, 0, z, Blocks.TNT.defaultBlockState());
		}
		build(helper, 14, 0, 8, Blocks.REDSTONE_BLOCK.defaultBlockState());
		build(helper, 14, 0, 6, Blocks.REDSTONE_BLOCK.defaultBlockState());
		build(helper, 14, 0, 10, Blocks.REDSTONE_BLOCK.defaultBlockState());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 14, 0, 8).isAir(), "no bang"))
			.thenIdle(20)
			.thenExecute(() -> {
				helper.assertBlockPresent(Blocks.BEDROCK, BLOCK.below());
				helper.assertBlockPresent(Blocks.CHEST, BLOCK.east());
				helper.assertTrue(count(helper, Items.COBBLESTONE) == 0 && count(helper, Items.STONE) == 0, "stone out of nothing");
				// It still holds what is put on it.
				build(helper, 14, 0, 8, Blocks.TORCH.defaultBlockState());
				build(helper, 14, 0, 9, Blocks.REDSTONE_WIRE.defaultBlockState());
			})
			.thenIdle(10)
			.thenExecute(() -> helper.assertTrue(at(helper, 14, 0, 8).is(Blocks.TORCH) && at(helper, 14, 0, 9).is(Blocks.REDSTONE_WIRE), "bedrock holds nothing up"))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = 800)
	public static void littleLavaRunsFurtherInTheNether(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos block = new BlockPos(40, 200, 40);
		nether.setChunkForced(2, 2, true);
		BlockPos origin = new BlockPos(block.getX() * 16, block.getY() * 16, block.getZ() * 16);
		long[] poured = new long[1];
		helper.startSequence()
			.thenIdle(10)
			.thenExecute(() -> {
				nether.setBlockAndUpdate(block.below(), Blocks.STONE.defaultBlockState());
				PixelLevel pixels = new PixelLevel(nether);
				for (int x = 0; x < 16; x++) {
					pixels.set(origin.offset(x, 0, 7), Pixel.built(Blocks.STONE.defaultBlockState()));
					pixels.set(origin.offset(x, 0, 9), Pixel.built(Blocks.STONE.defaultBlockState()));
				}
				// Or it would rather run off the near edge.
				pixels.set(origin.offset(0, 0, 8), Pixel.built(Blocks.STONE.defaultBlockState()));
				pixels.set(origin.offset(1, 0, 8), Pixel.built(Blocks.LAVA.defaultBlockState()));
				helper.assertTrue(pixels.write(), "could not build");
			})
			// That part of the Nether may still be loading.
			.thenWaitUntil(() -> helper.assertTrue(new PixelLevel(nether).pixel(origin.offset(2, 0, 8)).state().is(Blocks.LAVA), "does not run"))
			.thenExecute(() -> poured[0] = nether.getGameTime())
			.thenWaitUntil(() -> helper.assertTrue(new PixelLevel(nether).pixel(origin.offset(8, 0, 8)).state().is(Blocks.LAVA), "did not run 7 far: "
				+ IntStream.range(0, 16).mapToObj(x -> new PixelLevel(nether).pixel(origin.offset(x, 0, 8)).state().toString()).toList()))
			.thenExecute(() -> helper.assertTrue(nether.getGameTime() - poured[0] < 90, "took " + (nether.getGameTime() - poured[0]) + " ticks"))
			.thenIdle(30)
			.thenExecute(() -> {
				helper.assertTrue(new PixelLevel(nether).pixel(origin.offset(9, 0, 8)).isAir(), "ran on for ever");
				nether.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState());
				nether.setChunkForced(2, 2, false);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void littleLavaStopsShortInTheOverworld(GameTestHelper helper) {
		floor(helper);
		for (int x = 0; x < 16; x++) {
			build(helper, x, 0, 7, Blocks.STONE.defaultBlockState());
			build(helper, x, 0, 9, Blocks.STONE.defaultBlockState());
		}
		build(helper, 1, 0, 8, Blocks.LAVA.defaultBlockState());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(at(helper, 4, 0, 8).is(Blocks.LAVA), "did not run 3 far"))
			.thenIdle(50)
			.thenExecute(() -> helper.assertTrue(at(helper, 5, 0, 8).isAir(), "ran further than 3"))
			.thenSucceed();
	}

	// Items

	@GameTest(structure = EMPTY)
	public static void aBurntToyCarSpillsWhatIsInIt(GameTestHelper helper) {
		floor(helper);
		for (boolean small : new boolean[] {false, true}) {
			ItemStack car = new ItemStack(ToyCars.ITEM.get());
			car.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 3))));
			Vec3 at = helper.absoluteVec(Vec3.atCenterOf(BLOCK));
			ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, small ? TinyItem.shrink(car) : car);
			helper.getLevel().addFreshEntity(item);
			item.hurt(helper.getLevel().damageSources().lava(), 100.0F);
			helper.assertTrue(item.isRemoved(), "does not burn");
			helper.assertValueEqual(count(helper, Items.DIAMOND), 3, small ? "diamonds from a tiny one" : "diamonds");
			lying(helper, Items.DIAMOND).forEach(ItemEntity::discard);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void nothingIsLostAboveTheTopOfTheWorld(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos top = helper.absolutePos(BLOCK).atY(level.getMaxY());
		floor(helper);
		build(helper, 8, 0, 8, Blocks.OAK_PLANKS.defaultBlockState());
		level.setBlockAndUpdate(top, Blocks.STONE.defaultBlockState());
		ServerPlayer player = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.IRON_PICKAXE);
		silkTouch(helper, player);
		player.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		player.setPos(top.getX() + 0.5, top.getY() + 1.0, top.getZ() + 1.5);
		ItemStack build = lying(helper, DugBlock.ITEM.get()).getFirst().getItem().copy();
		player.setItemInHand(InteractionHand.MAIN_HAND, build);
		player.gameMode.useItemOn(player, level, build, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(top).add(0.0, 0.5, 0.0), Direction.UP, top, false));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "builds in hand");
		level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyTippedArrowStaysTinyWithoutItsPotion(GameTestHelper helper) {
		floor(helper);
		for (boolean small : new boolean[] {true, false}) {
			ItemStack tipped = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.SWIFTNESS);
			Vec3 at = helper.absoluteVec(Testing.pixel(BLOCK, 8, 4, 8));
			Arrow arrow = new Arrow(helper.getLevel(), at.x, at.y, at.z, small ? TinyItem.shrink(tipped) : tipped, null);
			arrow.setDeltaMovement(0.0, -0.5, 0.0);
			for (int i = 0; i < 640; i++) {
				arrow.tick();
			}
			ItemStack left = arrow.getPickupItemStackOrigin();
			helper.assertTrue(TinyItem.grow(left).is(Items.ARROW), "the potion does not wear off: " + left);
			helper.assertValueEqual(TinyItem.isTiny(left), small, "tiny");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void noBlastBreaksATinyNetherStar(GameTestHelper helper) {
		floor(helper);
		Vec3 at = helper.absoluteVec(Vec3.atCenterOf(BLOCK));
		for (Item item : new Item[] {Items.NETHER_STAR, Items.DIAMOND}) {
			ItemEntity lying = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, tiny(item, 1));
			helper.getLevel().addFreshEntity(lying);
			lying.hurt(helper.getLevel().damageSources().explosion(null, null), 100.0F);
			helper.assertValueEqual(lying.isRemoved(), item != Items.NETHER_STAR, "gone");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyAxeKnocksATinyShieldAside(GameTestHelper helper) {
		floor(helper);
		helper.assertTrue(knocksAside(helper, Items.IRON_AXE, player(helper, 8.5, 8.5), tiny(Items.SHIELD, 1)), "tiny shield");
		helper.assertFalse(knocksAside(helper, Items.IRON_AXE, Testing.survivor(helper, new Vec3(2.5, 2.0, 2.8), Items.AIR), new ItemStack(Items.SHIELD)), "big shield");
		helper.assertFalse(knocksAside(helper, Items.IRON_SWORD, player(helper, 8.5, 8.5), tiny(Items.SHIELD, 1)), "sword");
		helper.succeed();
	}

	/** Whether somebody loses hold of their shield when this tiny weapon hits it. */
	private static boolean knocksAside(GameTestHelper helper, Item weapon, ServerPlayer other, ItemStack shield) {
		ServerPlayer player = player(helper, 8.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(weapon, 1));
		// Newcomers cannot be hurt for the first three seconds.
		for (int tick = 0; tick < 80; tick++) {
			other.tick();
		}
		other.setItemInHand(InteractionHand.MAIN_HAND, shield);
		other.lookAt(EntityAnchorArgument.Anchor.EYES, player.position());
		other.startUsingItem(InteractionHand.MAIN_HAND);
		for (int tick = 0; tick < 10; tick++) {
			other.doTick();
		}
		helper.assertTrue(other.isBlocking(), "the shield is not up");
		Testing.pvp(helper.getLevel(), true);
		player.attack(other);
		Testing.pvp(helper.getLevel(), false);
		return other.getCooldowns().isOnCooldown(shield);
	}

	@GameTest(structure = EMPTY, maxTicks = 400)
	public static void theWaterOfATinySpongeFillsTheBucket(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.FURNACE.defaultBlockState());
		TinyFurnace furnace = pixels(helper).furnace(PixelGrid.index(8, 0, 8));
		furnace.setItem(0, tiny(Items.WET_SPONGE, 1));
		furnace.setItem(1, tiny(Items.LAVA_BUCKET, 1));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(TinyItem.grow(furnace.getItem(2)).is(Items.SPONGE), "not dry"))
			.thenExecute(() -> helper.assertTrue(
				TinyItem.isTiny(furnace.getItem(1)) && TinyItem.grow(furnace.getItem(1)).is(Items.WATER_BUCKET), "left with " + furnace.getItem(1)))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aTinyToyCarStaysTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(ToyCars.ITEM.get(), 1), 8.5, 8.5);
		ToyCar car = helper.getLevel().getEntitiesOfClass(ToyCar.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0)).getFirst();
		ServerPlayer big = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.AIR);
		big.interactOn(car, InteractionHand.MAIN_HAND, Vec3.ZERO);
		ItemStack taken = big.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
		helper.assertTrue(TinyItem.isTiny(taken) && TinyItem.grow(taken).is(ToyCars.ITEM.get()), "picked up " + taken);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aWallKeepsTinySparksOut(GameTestHelper helper) {
		floor(helper);
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(0, List.of(
			new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL, IntList.of(0xFF0000), IntList.of(), false, false))));
		LittleThrown shot = new LittleThrown(Littles.THROWN.get(), helper.getLevel());
		shot.setPos(helper.absoluteVec(Testing.pixel(BLOCK, 6.5, 0.5, 8.5)));
		Chicken chicken = chicken(helper, 9.5, 0, 8.5);
		for (int y = 0; y < 4; y++) {
			for (int z = 4; z < 13; z++) {
				build(helper, 8, y, z, Blocks.STONE.defaultBlockState());
			}
		}
		LittleThrown.burst(helper.getLevel(), shot, rocket, null);
		helper.assertValueEqual(chicken.getHealth(), chicken.getMaxHealth(), "health behind a wall");
		for (int y = 0; y < 4; y++) {
			for (int z = 4; z < 13; z++) {
				build(helper, 8, y, z, Blocks.AIR.defaultBlockState());
			}
		}
		LittleThrown.burst(helper.getLevel(), shot, rocket, null);
		helper.assertTrue(chicken.getHealth() < chicken.getMaxHealth(), "not hurt in the open");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void tinyPotionsFromBigDispensersHit(GameTestHelper helper) {
		floor(helper);
		Chicken chicken = chicken(helper, 8.5, 0, 8.5);
		ItemStack potion = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS);
		Vec3 above = helper.absoluteVec(Testing.pixel(BLOCK.above(2), 8.5, 8, 8.5));
		for (int i = 0; i < 4; i++) {
			LittleThrown.shoot(helper.getLevel(), above.add(0.0, i * 0.2, 0.0), new Vec3(0.0, -1.0, 0.0), potion, true);
		}
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(chicken.hasEffect(MobEffects.SPEED), "missed")).thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void tinyChorusFruitHasToWaitToo(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 8.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.CHORUS_FRUIT, 2));
		player.getCooldowns().addCooldown(new ItemStack(Items.CHORUS_FRUIT), 20);
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertFalse(player.isUsingItem(), "another one right away");
		player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(new ItemStack(Items.CHORUS_FRUIT)));
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(player.isUsingItem(), "should eat it later");
		player.stopUsingItem();
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleArmourStandIsSeenFromAfar(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = player(helper, 8.5, 4.5);
		onFloor(helper, player, tiny(Items.ARMOR_STAND, 1), 8.5, 8.5);
		ArmorStand stand = helper.getLevel().getEntitiesOfClass(ArmorStand.class, new AABB(helper.absolutePos(BLOCK)).inflate(1.0)).getFirst();
		helper.assertTrue(stand.shouldRenderAtSqrDistance(30 * 30), "not seen");
		helper.assertFalse(stand.shouldRenderAtSqrDistance(60 * 60), "not from everywhere");
		helper.succeed();
	}

	/** A server that stops must get to the end of the chunks to put away, also when one of them is still loading. */
	@GameTest(structure = EMPTY)
	public static void aChunkThatStillLoadsDoesNotKeepTheServerFromStopping(GameTestHelper helper) {
		ChunkMap chunks = helper.getLevel().getChunkSource().chunkMap;
		CircuitChunkMapAccessor access = (CircuitChunkMapAccessor) chunks;
		long pos = ChunkPos.containing(helper.absolutePos(BLOCK)).pack();
		GenerationChunkHolder loading = chunks.acquireGeneration(pos);
		access.shrinkbeyond$scheduleUnload(pos, (ChunkHolder) loading);
		long giveUp = Util.getMillis() + 2000;
		access.shrinkbeyond$processUnloads(() -> Util.getMillis() < giveUp);
		boolean done = Util.getMillis() < giveUp;
		chunks.releaseGeneration(loading);
		helper.assertTrue(done, "goes round and round");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aPathOrFieldDropsWhatHungOnTheDirt(GameTestHelper helper) {
		floor(helper);
		BlockPos next = BLOCK.east();
		Pixel torch = Pixel.built(Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
		int torches = 0;
		for (Item tool : new Item[] {Items.IRON_SHOVEL, Items.IRON_HOE}) {
			build(helper, 15, 0, 8, Blocks.DIRT.defaultBlockState());
			set(helper, next, 0, 0, 8, torch);
			ServerPlayer stranger = player(helper, 13.5, 6.5);
			stranger.setItemInHand(InteractionHand.MAIN_HAND, tiny(tool, 1));
			claimed(helper, next, () -> Testing.rightClick(stranger, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 1, 8.5)));
			helper.assertTrue(at(helper, 15, 0, 8).is(Blocks.DIRT) && at(helper, next, 0, 0, 8).is(Blocks.WALL_TORCH), "worked on a claim with " + tool);
			ServerPlayer owner = player(helper, 13.5, 6.5);
			owner.setItemInHand(InteractionHand.MAIN_HAND, tiny(tool, 1));
			Testing.rightClick(owner, Testing.hit(helper, BLOCK, Direction.UP, 15.5, 1, 8.5));
			helper.assertTrue(at(helper, 15, 0, 8).is(tool == Items.IRON_HOE ? Blocks.FARMLAND : Blocks.DIRT_PATH), "nothing done with " + tool);
			helper.assertTrue(at(helper, next, 0, 0, 8).isAir(), "a torch on nothing");
			helper.assertValueEqual(count(helper, Items.TORCH), ++torches, "torches on the floor");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aDoorWithHalfOfItOnClaimedLandStays(GameTestHelper helper) {
		floor(helper);
		BlockState door = Blocks.OAK_DOOR.defaultBlockState();
		helper.setBlock(BLOCK, door);
		helper.setBlock(BLOCK.above(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		PixelGrid upper = Fixtures.whole(helper.getBlockState(BLOCK.above()));
		int filled = IntStream.range(0, PixelGrid.SIZE).map(z -> PixelGrid.index(8, 0, z)).filter(upper::isFilled).findFirst().orElseThrow();
		PixelRegion piece = new PixelRegion(helper.absolutePos(BLOCK.above()), filled, 1);
		ServerPlayer stranger = Testing.tiny(helper, Testing.pixel(BLOCK.above(), 8, 0, 10), Items.AIR);
		stranger.setGameMode(GameType.CREATIVE);
		claimed(helper, BLOCK, () -> PixelActions.dig(stranger, piece));
		helper.assertTrue(Fixtures.pixels(helper.getLevel(), piece.pos(), helper.getBlockState(BLOCK.above())).isFilled(filled), "dug into a claimed door");
		ServerPlayer owner = Testing.tiny(helper, Testing.pixel(BLOCK.above(), 8, 0, 10), Items.AIR);
		owner.setGameMode(GameType.CREATIVE);
		PixelActions.dig(owner, piece);
		helper.assertFalse(Fixtures.pixels(helper.getLevel(), piece.pos(), helper.getBlockState(BLOCK.above())).isFilled(filled), "not dug otherwise");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void theLastSliceLeavesWhatStandsOnItOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 14, 8, Blocks.OAK_PLANKS.defaultBlockState());
		build(helper, 8, 15, 8, Blocks.CAKE.defaultBlockState().setValue(BlockStateProperties.BITES, 6));
		set(helper, BLOCK.above(), 8, 0, 8, Pixel.built(Blocks.CARPET.pick(DyeColor.RED).defaultBlockState()));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 14, 6.5), Items.AIR);
		player.getFoodData().setFoodLevel(10);
		claimed(helper, BLOCK.above(), () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.2, 15.3, 8)));
		helper.assertTrue(at(helper, BLOCK.above(), 8, 0, 8).is(Blocks.CARPET.pick(DyeColor.RED)) && at(helper, 8, 15, 8).is(Blocks.CAKE), "carpet or cake gone");
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 10, "food from a cake that stays");
		// The cake itself is for everyone.
		claimed(helper, BLOCK, () -> Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.2, 15.3, 8)));
		helper.assertTrue(at(helper, BLOCK.above(), 8, 0, 8).isAir() && at(helper, 8, 15, 8).isAir(), "should be eaten otherwise");
		helper.assertValueEqual(player.getFoodData().getFoodLevel(), 12, "food");
		helper.assertValueEqual(count(helper, Items.CARPET.pick(DyeColor.RED)), 1, "carpets on the floor");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aGiantLeavesABedWithHalfOfItOnClaimedLand(GameTestHelper helper) {
		floor(helper);
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
		helper.setBlock(BLOCK, bed);
		helper.setBlock(BLOCK.east(), bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
		ServerPlayer stranger = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);
		ServerPlayer owner = Testing.survivor(helper, new Vec3(2.5, 2.0, 1.5), Items.AIR);
		claimed(helper, BLOCK.east(), () -> helper.assertFalse(Protection.allows(stranger, helper.absolutePos(BLOCK)), "may take the half next to a claim"));
		helper.assertTrue(Protection.allows(owner, helper.absolutePos(BLOCK)), "should be free otherwise");
		helper.succeed();
	}

	/** Puts this many different things in the upper half of the block. */
	private static void crowd(GameTestHelper helper, int many) {
		List<BlockState> kinds = Stream.of(Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM)
			.flatMap(block -> block.getStateDefinition().getPossibleStates().stream()).toList();
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int i = 0; i < many; i++) {
			BlockState kind = kinds.get(i % kinds.size());
			pixels.set(first(helper, BLOCK).offset(i & 15, 8, i >> 4), i < kinds.size() ? Pixel.built(kind) : Pixel.natural(kind));
		}
		helper.assertTrue(pixels.write(), "could not fill the block");
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aComposterThatCannotBeEmptiedGivesNothing(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 1, 8, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, ComposterBlock.READY));
		build(helper, 8, 0, 8, Blocks.HOPPER.defaultBlockState());
		crowd(helper, 253);
		helper.startSequence()
			.thenIdle(60)
			.thenExecute(() -> {
				helper.assertTrue(inside(helper, 8, 0, 8).isEmpty(), "bone meal out of nothing");
				helper.assertValueEqual(at(helper, 8, 1, 8).getValue(ComposterBlock.LEVEL), ComposterBlock.READY, "what is in the composter");
				PixelLevel room = new PixelLevel(helper.getLevel());
				room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
				helper.assertTrue(room.write(), "could not make room");
			})
			.thenWaitUntil(() -> helper.assertFalse(inside(helper, 8, 0, 8).isEmpty(), "no bone meal with room for it"))
			.thenExecute(() -> helper.assertValueEqual(at(helper, 8, 1, 8).getValue(ComposterBlock.LEVEL), 0, "what is left in the composter"))
			.thenSucceed();
	}

	/** A pipe asks first what it would get, and a hopper adds that to what it has. */
	@GameTest(structure = EMPTY)
	public static void aComposterThatCannotBeEmptiedPromisesNothing(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, ComposterBlock.READY));
		crowd(helper, 254);
		helper.setBlock(BLOCK.below(), Blocks.HOPPER);
		HopperBlockEntity hopper = helper.getBlockEntity(BLOCK.below(), HopperBlockEntity.class);
		hopper.setItem(0, tiny(Items.BONE_MEAL, 1));
		for (int i = 0; i < 3; i++) {
			HopperBlockEntity.suckInItems(helper.getLevel(), hopper);
		}
		helper.assertValueEqual(hopper.getItem(0).getCount(), 1, "bone meal while the composter stays full");
		PixelLevel room = new PixelLevel(helper.getLevel());
		room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
		helper.assertTrue(room.write(), "could not make room");
		HopperBlockEntity.suckInItems(helper.getLevel(), hopper);
		helper.assertValueEqual(hopper.getItem(0).getCount(), 2, "bone meal with room for an empty composter");
		helper.assertValueEqual(at(helper, 8, 0, 8).getValue(ComposterBlock.LEVEL), 0, "what is left in the composter");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aComposterThatCannotBeFilledTakesNothing(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 15, 8, Blocks.COMPOSTER.defaultBlockState());
		crowd(helper, 254);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8.5, 14, 6.5), Items.AIR);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.PUMPKIN_PIE, 2));
		IItemHandler pipe = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 15.5, 8));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "pies in hand");
		helper.assertValueEqual(pipe.insertItem(0, tiny(Items.PUMPKIN_PIE, 1), false).getCount(), 1, "pies given back by a pipe");
		PixelLevel room = new PixelLevel(helper.getLevel());
		room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
		helper.assertTrue(room.write(), "could not make room");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 15.5, 8));
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "pies in hand after one went in");
		helper.assertValueEqual(at(helper, 8, 15, 8).getValue(ComposterBlock.LEVEL), 1, "level");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLecternThatCannotShowItTakesNoBook(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.LECTERN.defaultBlockState());
		crowd(helper, 254);
		ServerPlayer player = player(helper, 8.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.WRITABLE_BOOK, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertFalse(player.getMainHandItem().isEmpty(), "the book is gone");
		PixelLevel room = new PixelLevel(helper.getLevel());
		room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
		helper.assertTrue(room.write(), "could not make room");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertTrue(player.getMainHandItem().isEmpty() && at(helper, 8, 0, 8).getValue(BlockStateProperties.HAS_BOOK), "not put on with room for it");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void anAnchorThatCannotBeChargedTakesNoGlowstone(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.RESPAWN_ANCHOR.defaultBlockState());
		crowd(helper, 254);
		ServerPlayer player = player(helper, 8.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.GLOWSTONE, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertFalse(player.getMainHandItem().isEmpty(), "the glowstone is gone");
		PixelLevel room = new PixelLevel(helper.getLevel());
		room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
		helper.assertTrue(room.write(), "could not make room");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertTrue(player.getMainHandItem().isEmpty() && at(helper, 8, 0, 8).getValue(RespawnAnchorBlock.CHARGE) == 1, "not charged with room for it");
		helper.succeed();
	}

	/** A block takes 255 kinds of things. The water has to stay in the bucket when there is no room for another. */
	@GameTest(structure = EMPTY)
	public static void aBucketStaysFullWhenNothingMoreFitsInTheBlock(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.CAULDRON.defaultBlockState());
		crowd(helper, 254);
		ServerPlayer player = player(helper, 8.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.WATER_BUCKET, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.CAULDRON), "filled without room for it");
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.WATER_BUCKET), "the water is gone, " + player.getMainHandItem());
		PixelLevel room = new PixelLevel(helper.getLevel());
		room.set(first(helper, BLOCK).offset(0, 8, 0), Pixel.AIR);
		helper.assertTrue(room.write(), "could not make room");
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.5, 8));
		helper.assertTrue(at(helper, 8, 0, 8).is(Blocks.WATER_CAULDRON), "not filled with room for it");
		helper.assertTrue(TinyItem.grow(player.getMainHandItem()).is(Items.BUCKET), "the bucket is still full");
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = TIMEOUT)
	public static void aWetSignComesOffFallingSand(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 3, 8, Blocks.OAK_PLANKS.defaultBlockState());
		build(helper, 8, 4, 8, Blocks.SAND.defaultBlockState());
		build(helper, 8, 5, 8, Blocks.OAK_SIGN.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
		PixelActions.remove(player(helper, 8.5, 6.5), region(helper, 8, 3, 8));
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertFalse(at(helper, 8, 5, 8).is(Blocks.OAK_SIGN), "sign still there");
				helper.assertValueEqual(count(helper, Items.OAK_SIGN), 1, "signs on the floor");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY)
	public static void aTorchComesOffATrapdoorThatOpens(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP));
		build(helper, 8, 1, 8, Blocks.TORCH.defaultBlockState());
		Testing.rightClick(player(helper, 8.5, 6.5), Testing.hit(helper, BLOCK, Direction.NORTH, 8.5, 0.9, 8));
		helper.assertTrue(at(helper, 8, 0, 8).getValue(BlockStateProperties.OPEN), "did not open");
		helper.assertTrue(at(helper, 8, 1, 8).isAir(), "torch in the air");
		helper.assertValueEqual(count(helper, Items.TORCH), 1, "torches on the floor");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aLittleDripleafStandsInDeepWater(GameTestHelper helper) {
		floor(helper);
		build(helper, 8, 0, 8, Blocks.CLAY.defaultBlockState());
		BlockState water = Blocks.WATER.defaultBlockState();
		build(helper, 8, 1, 8, water);
		build(helper, 8, 2, 8, water);
		ServerPlayer player = player(helper, 8.5, 4.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, tiny(Items.SMALL_DRIPLEAF, 1));
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 8.5, 1, 8.5));
		for (int y = 1; y < 3; y++) {
			BlockState leaf = at(helper, 8, y, 8);
			helper.assertTrue(leaf.is(Blocks.SMALL_DRIPLEAF) && leaf.getValue(BlockStateProperties.WATERLOGGED), "at " + y + ": " + leaf);
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aBundleLeavesTinyBoxesWhereTheyAre(GameTestHelper helper) {
		ServerPlayer player = player(helper, 8.5, 8.5);
		for (Item box : new Item[] {Items.SHULKER_BOX, ToyCars.ITEM.get()}) {
			SimpleContainer chest = new SimpleContainer(tiny(box, 1));
			ItemStack bundle = new ItemStack(Items.BUNDLE);
			bundle.overrideStackedOnOther(new Slot(chest, 0, 0, 0, Slot.Section.CONTAINER), ClickAction.SECONDARY, player);
			helper.assertFalse(chest.getItem(0).isEmpty(), box + " is gone");
		}
		helper.succeed();
	}

	@GameTest(structure = EMPTY, maxTicks = 400)
	public static void aPipeBringsTheBucketForTheSponge(GameTestHelper helper) {
		floor(helper);
		build(helper, 0, 0, 8, Blocks.FURNACE.defaultBlockState());
		TinyFurnace furnace = pixels(helper).furnace(PixelGrid.index(0, 0, 8));
		furnace.setItem(0, tiny(Items.WET_SPONGE, 1));
		furnace.setItem(1, tiny(Items.COAL, 1));
		IItemHandler side = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
		IItemHandler below = pixels(helper).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElseThrow(IllegalStateException::new);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(furnace.getItem(1).isEmpty(), "not lit"))
			.thenExecute(() -> {
				helper.assertValueEqual(ItemHandlerHelper.insertItem(side, tiny(Items.BUCKET, 3), false).getCount(), 2, "buckets given back");
				helper.assertValueEqual(ItemHandlerHelper.insertItem(side, tiny(Items.BUCKET, 1), false).getCount(), 1, "a second bucket");
			})
			.thenWaitUntil(() -> helper.assertTrue(TinyItem.grow(furnace.getItem(2)).is(Items.SPONGE), "not dry"))
			.thenExecute(() -> {
				ItemStack water = below.extractItem(1, 1, false);
				helper.assertTrue(TinyItem.isTiny(water) && TinyItem.grow(water).is(Items.WATER_BUCKET), "got " + water + " out");
			})
			.thenSucceed();
	}
}
