package shrinkbeyond.dev;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.PixelActions;

/** Nothing is taken from others, made out of nothing or lost on the way. Not part of the finished mod. */
@GameTestNamespace(ShrinkBeyond.ID)
public class FairPlayTests {
	private static final String EMPTY = "shrinkbeyond:empty";
	private static final String YARD = "shrinkbeyond:yard";
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static ServerPlayer digger(GameTestHelper helper, BlockPos on) {
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(on, 8.5, 16, 8.5), Items.IRON_PICKAXE);
		// Quick enough that the server believes one dig right after the other.
		player.getAttribute(Attributes.BLOCK_BREAK_SPEED).setBaseValue(100.0);
		return player;
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, BlockPos block, int index) {
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(block), index, 1));
	}

	@GameTest(structure = EMPTY)
	public static void claimedLandIsSafeFromTinyPlayers(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		helper.setBlock(BLOCK.east(), Blocks.STONE);
		GiantDigTests.claim(helper, BLOCK.east(), BLOCK.east().above());
		ServerPlayer player = digger(helper, BLOCK);
		Testing.move(helper, player, Testing.pixel(BLOCK, 14.5, 16, 8.5));
		dig(helper, player, BLOCK.east(), PixelGrid.index(1, 15, 8));
		helper.assertBlockPresent(Blocks.STONE, BLOCK.east());
		Testing.hold(player, Items.OAK_PLANKS, 4);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.east(), Direction.UP, 1.5, 16, 8.5));
		helper.assertBlockPresent(Blocks.AIR, BLOCK.east().above());
		helper.assertValueEqual(Testing.tinyCount(player, Items.OAK_PLANKS), 4, "planks left in hand");

		// Right next to it they are free to do what they like.
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.UP, 12.5, 16, 8.5));
		helper.assertTrue(helper.getBlockState(BLOCK.above()).getBlock() instanceof PixelBlock, "nothing built outside the claim");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		dig(helper, player, BLOCK, PixelGrid.index(13, 15, 8));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "nothing dug outside the claim");
		helper.succeed();
	}

	/** Orbs of the same size can end up as one that counts for several. */
	private static int experience(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.map(Testing::saved).mapToInt(orb -> orb.getIntOr("Value", 0) * orb.getIntOr("Count", 0)).sum();
	}

	/** Wherever in the block it is. */
	private static void takeOut(GameTestHelper helper, ServerPlayer player, int index) {
		PixelActions.remove(player, new PixelRegion(helper.absolutePos(BLOCK), index, 1));
	}

	@GameTest(structure = EMPTY)
	public static void undoingADigDoesNotMakeExperience(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.DIAMOND_ORE);
		ServerPlayer player = digger(helper, BLOCK);
		PixelGrid ore = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		int last = -1;
		for (int i = PixelGrid.VOLUME - 1; i >= 0 && experience(helper) == 0; i--) {
			if (ore.get(i).is(Blocks.DIAMOND_ORE)) {
				takeOut(helper, player, i);
				last = i;
			}
		}
		helper.assertValueEqual(experience(helper), 1, "experience for the first few flecks");
		for (int i = 0; i < 20; i++) {
			PixelActions.undo(player);
			helper.assertTrue(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).get(last).is(Blocks.DIAMOND_ORE), "not undone");
			takeOut(helper, player, last);
		}
		helper.assertValueEqual(experience(helper), 1, "experience after digging the same fleck over and over");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void undoingTakesYouBeingThere(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		ServerPlayer player = digger(helper, BLOCK);
		dig(helper, player, BLOCK, PixelGrid.index(8, 15, 8));
		Vec3 here = player.position();
		player.setPos(here.add(20.0, 0.0, 0.0));
		PixelActions.undo(player);
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "undone from far away");
		player.setPos(here);
		player.setGameMode(GameType.SPECTATOR);
		PixelActions.undo(player);
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "undone by a spectator");
		player.setGameMode(GameType.SURVIVAL);
		// Walking a few steps back to look at it is fine.
		player.setPos(here.add(6.0, 0.0, 0.0));
		PixelActions.undo(player);
		helper.assertBlockPresent(Blocks.STONE, BLOCK);
		helper.succeed();
	}

	/** Digs a hole into the block there, breaks it and puts down what it gave. */
	private static <T extends BlockEntity> T pickUpAndPutDown(GameTestHelper helper, Item tool) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(BLOCK);
		BlockEntity entity = level.getBlockEntity(pos);
		Shells.dig(entity, new PixelRegion(pos, PixelGrid.index(8, 8, 1), 1));
		List<ItemStack> drops = Block.getDrops(level.getBlockState(pos), level, pos, entity, null, new ItemStack(tool));
		helper.assertTrue(drops.size() == 1 && drops.getFirst().is(DugBlock.ITEM.get()), "should come back with its hole, not as " + drops);
		helper.setBlock(BLOCK, Blocks.AIR);
		ServerPlayer player = Testing.survivor(helper, new Vec3(0.5, 2.0, 0.5), Items.AIR);
		player.setItemInHand(InteractionHand.MAIN_HAND, drops.getFirst());
		player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, Testing.hit(helper, BLOCK.below(), Direction.UP, 8, 16, 8));
		helper.assertFalse(Shells.dug(level.getBlockEntity(pos)).isEmpty(), "the hole is gone");
		return (T) level.getBlockEntity(pos);
	}

	@GameTest(structure = EMPTY)
	public static void aDugPotKeepsItsSherdsAndAChestItsName(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		PotDecorations sides = new PotDecorations(
			Optional.of(new ItemStackTemplate(Items.HEART_POTTERY_SHERD)), Optional.empty(), Optional.of(new ItemStackTemplate(Items.SKULL_POTTERY_SHERD)), Optional.of(new ItemStackTemplate(Items.BRICK))
		);
		helper.setBlock(BLOCK, Blocks.DECORATED_POT);
		ItemStack pot = DecoratedPotBlockEntity.createDecoratedPotInstance(sides);
		helper.getBlockEntity(BLOCK, DecoratedPotBlockEntity.class).applyComponentsFromItemStack(pot);
		DecoratedPotBlockEntity again = pickUpAndPutDown(helper, Items.AIR);
		helper.assertValueEqual(again.getDecorations(), sides, "sherds");

		helper.setBlock(BLOCK, Blocks.AIR);
		helper.setBlock(BLOCK, Blocks.CHEST);
		ItemStack named = new ItemStack(Items.CHEST);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Buttons"));
		helper.getBlockEntity(BLOCK, ChestBlockEntity.class).applyComponentsFromItemStack(named);
		ChestBlockEntity chest = pickUpAndPutDown(helper, Items.IRON_AXE);
		helper.assertValueEqual(chest.getDisplayName().getString(), "Buttons", "name");
		helper.assertFalse(chest.components().has(DataComponents.CONTAINER), "nothing else comes along");
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aGiantLeavingTheWorldSetsTheirFriendDown(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(23, 2, 23))) {
			helper.setBlock(pos, Blocks.GRASS_BLOCK);
		}
		for (double size : new double[] {GiantSize.HUGE, GiantSize.COLOSSAL}) {
			ServerPlayer giant = Testing.survivor(helper, new Vec3(12.5, 3.0, 12.5), Items.AIR);
			GiantSize.setScale(giant, size);
			giant.refreshDimensions();
			ServerPlayer friend = Testing.survivor(helper, new Vec3(12.5, 3.0, 14.5), Items.AIR);
			helper.assertTrue(friend.startRiding(giant, true, true), "could not get on the shoulder");
			giant.positionRider(friend);
			double up = friend.getY() - giant.getY();
			helper.assertTrue(up > 20.0, "not on the shoulder but " + up + " up");
			giant.ejectPassengers();
			helper.assertTrue(Math.abs(friend.getY() - giant.getY()) < 0.1, "dropped from " + (friend.getY() - giant.getY()) + " blocks up, by size " + size);
		}
		helper.succeed();
	}

	@GameTest(structure = YARD)
	public static void aBlackHoleLeavesOthersTheirThings(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = Testing.survivor(helper, new Vec3(4.5, 3.0, 4.5), Items.AIR);
		ServerPlayer friend = Testing.survivor(helper, new Vec3(20.5, 3.0, 20.5), Items.AIR);
		level.addNewPlayer(player);
		level.addNewPlayer(friend);
		Vec3 near = player.position().add(1.0, 0.0, 0.0);
		ItemEntity own = new ItemEntity(level, near.x, near.y, near.z, new ItemStack(Items.APPLE));
		ItemEntity thrown = new ItemEntity(level, near.x, near.y, near.z, new ItemStack(Items.APPLE));
		thrown.setThrower(friend);
		ItemEntity beside = new ItemEntity(level, friend.getX(), friend.getY(), friend.getZ(), new ItemStack(Items.APPLE));
		Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.COMMAND);
		wolf.setPos(near);
		wolf.setOwnerReference(EntityReference.of(UUID.randomUUID()));
		boolean takesOwn = !Orbit.isSomeoneElses(own, player);
		boolean leavesThrown = Orbit.isSomeoneElses(thrown, player);
		boolean leavesBeside = Orbit.isSomeoneElses(beside, player);
		boolean leavesWolf = Orbit.isSomeoneElses(wolf, player);
		player.discard();
		friend.discard();
		helper.assertTrue(takesOwn, "what drifts around them should go");
		helper.assertTrue(leavesThrown, "a friend threw that");
		helper.assertTrue(leavesBeside, "that is right next to a friend");
		helper.assertTrue(leavesWolf, "that is someone's wolf");
		helper.succeed();
	}
}
