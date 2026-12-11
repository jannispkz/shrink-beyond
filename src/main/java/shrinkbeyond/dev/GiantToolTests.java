package shrinkbeyond.dev;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.giant.Stomping;

/** A giant's tools, fishing line and leads. Not part of the finished mod. */
@GameTestHolder(ShrinkBeyond.ID)
public class GiantToolTests {
	private static final String YARD = "shrinkbeyond:yard";
	private static final int GROUND = 3;
	private static final int MIDDLE = 12;

	/** What a stand-in for a land claim mod keeps anyone from clicking on. */
	private static final Set<BlockPos> CLAIMS = new HashSet<>();
	private static boolean listening;

	private static void floor(GameTestHelper helper, Block block) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND - 1, z), block);
			}
		}
	}

	private static ServerPlayer player(GameTestHelper helper, double scale, Item item, int count) {
		ServerPlayer player = Testing.survivor(helper, new Vec3(MIDDLE + 0.5, GROUND, MIDDLE - 3.5), Items.AIR);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		if (scale > 1.0) {
			GiantSize.setScale(player, scale);
			player.refreshDimensions();
		}
		return player;
	}

	private static void clickTop(GameTestHelper helper, ServerPlayer player, int x, int y, int z) {
		Testing.rightClick(player, Testing.hit(helper, new BlockPos(x, y, z), Direction.UP, 8, 16, 8));
	}

	/** How many of the floor's spots, at this height, hold this block. */
	private static int count(GameTestHelper helper, int y, Block block) {
		int found = 0;
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				if (helper.getBlockState(new BlockPos(x, y, z)).is(block)) {
					found++;
				}
			}
		}
		return found;
	}

	@GameTest(template = YARD)
	public static void aGiantsHoeTillsAPatchAsWideAsTheirPunch(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer giant = player(helper, GiantSize.BIG, Items.IRON_HOE, 1);
		clickTop(helper, giant, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.FARMLAND), 16, "tilled at four times");
		for (int x = MIDDLE - 1; x <= MIDDLE + 2; x++) {
			for (int z = MIDDLE - 1; z <= MIDDLE + 2; z++) {
				helper.assertBlockPresent(Blocks.FARMLAND, new BlockPos(x, GROUND - 1, z));
			}
		}
		helper.assertValueEqual(giant.getMainHandItem().getDamageValue(), 4, "wear, by the width of the patch");

		floor(helper, Blocks.GRASS_BLOCK);
		giant.setShiftKeyDown(true);
		clickTop(helper, giant, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.FARMLAND), 1, "tilled crouching");

		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer huge = player(helper, GiantSize.HUGE, Items.IRON_HOE, 1);
		clickTop(helper, huge, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.FARMLAND), 256, "tilled at sixteen times");
		helper.assertValueEqual(huge.getMainHandItem().getDamageValue(), 16, "wear at sixteen times");

		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer normal = player(helper, 1.0, Items.IRON_HOE, 1);
		clickTop(helper, normal, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.FARMLAND), 1, "tilled by someone normal");
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void aGiantsShovelAndAxeWorkAPatchToo(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer digger = player(helper, GiantSize.BIG, Items.IRON_SHOVEL, 1);
		clickTop(helper, digger, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.DIRT_PATH), 16, "path");

		// A wall of logs, struck from the side.
		for (int x = MIDDLE - 4; x <= MIDDLE + 4; x++) {
			for (int y = GROUND; y <= GROUND + 5; y++) {
				helper.setBlock(new BlockPos(x, y, MIDDLE), Blocks.OAK_LOG);
			}
		}
		ServerPlayer feller = player(helper, GiantSize.BIG, Items.IRON_AXE, 1);
		Testing.rightClick(feller, Testing.hit(helper, new BlockPos(MIDDLE, GROUND + 2, MIDDLE), Direction.NORTH, 8, 8, 0));
		for (int x = MIDDLE - 4; x <= MIDDLE + 4; x++) {
			for (int y = GROUND; y <= GROUND + 5; y++) {
				boolean struck = x >= MIDDLE - 1 && x <= MIDDLE + 2 && y >= GROUND + 1 && y <= GROUND + 4;
				helper.assertBlockPresent(struck ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_LOG, new BlockPos(x, y, MIDDLE));
			}
		}
		helper.assertValueEqual(feller.getMainHandItem().getDamageValue(), 4, "wear on the axe");
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void aGiantSowsAPatch(GameTestHelper helper) {
		floor(helper, Blocks.FARMLAND);
		ServerPlayer sower = player(helper, GiantSize.BIG, Items.WHEAT_SEEDS, 64);
		clickTop(helper, sower, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND, Blocks.WHEAT), 16, "sown");
		helper.assertValueEqual(sower.getMainHandItem().getCount(), 48, "seeds left");

		// With only a few, those in the middle get them.
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND, z), Blocks.AIR);
			}
		}
		sower.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS, 5));
		clickTop(helper, sower, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND, Blocks.WHEAT), 5, "sown from five seeds");
		helper.assertTrue(sower.getMainHandItem().isEmpty(), "all used");

		// A seed is food as well. Where it does not take, a hungry giant does not start eating it.
		floor(helper, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(new BlockPos(x, GROUND, z), Blocks.AIR);
			}
		}
		helper.setBlock(new BlockPos(MIDDLE, GROUND - 1, MIDDLE), Blocks.FARMLAND);
		ServerPlayer hungry = player(helper, GiantSize.BIG, Items.CARROT, 64);
		hungry.getFoodData().setFoodLevel(5);
		clickTop(helper, hungry, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND, Blocks.CARROTS), 1, "planted");
		helper.assertValueEqual(hungry.getMainHandItem().getCount(), 63, "carrots left");
		helper.assertFalse(hungry.isUsingItem(), "not eating");
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void claimedSpotsInAPatchAreLeftAlone(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		if (!listening) {
			listening = true;
			MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
				if (CLAIMS.contains(event.getPos())) {
					event.setCanceled(true);
				}
			});
		}
		BlockPos claimed = new BlockPos(MIDDLE + 1, GROUND - 1, MIDDLE + 1);
		CLAIMS.add(helper.absolutePos(claimed));
		ServerPlayer giant = player(helper, GiantSize.BIG, Items.IRON_HOE, 1);
		clickTop(helper, giant, MIDDLE, GROUND - 1, MIDDLE);
		helper.assertValueEqual(count(helper, GROUND - 1, Blocks.FARMLAND), 15, "tilled around a claim");
		helper.assertBlockPresent(Blocks.GRASS_BLOCK, claimed);
		CLAIMS.remove(helper.absolutePos(claimed));
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void aGiantsFishingLineIsLonger(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		// The eyes of the biggest are a hundred blocks up, much further than a normal line reaches.
		FishingHook high = cast(helper, player(helper, GiantSize.COLOSSAL, Items.FISHING_ROD, 1));
		high.tick();
		helper.assertFalse(high.isRemoved(), "the line of the biggest holds");
		helper.assertTrue(high.shouldRenderAtSqrDistance(150.0 * 150.0), "and they can see the bobber");
		high.discard();

		ServerPlayer giant = player(helper, GiantSize.BIG, Items.FISHING_ROD, 1);
		FishingHook far = cast(helper, giant);
		far.setPos(giant.position().add(120.0, 0.0, 0.0));
		far.tick();
		helper.assertFalse(far.isRemoved(), "four times as long at four times");
		far.setPos(giant.position().add(140.0, 0.0, 0.0));
		far.tick();
		helper.assertTrue(far.isRemoved(), "but no longer than that");

		ServerPlayer normal = player(helper, 1.0, Items.FISHING_ROD, 1);
		FishingHook plain = cast(helper, normal);
		helper.assertFalse(plain.shouldRenderAtSqrDistance(70.0 * 70.0), "someone normal sees no further");
		plain.setPos(normal.position().add(40.0, 0.0, 0.0));
		plain.tick();
		helper.assertTrue(plain.isRemoved(), "a normal line is as it was");
		helper.succeed();
	}

	private static FishingHook cast(GameTestHelper helper, ServerPlayer player) {
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(player.fishing != null, "cast");
		return player.fishing;
	}

	@GameTest(template = YARD)
	public static void aGiantsLeadIsLonger(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer giant = player(helper, GiantSize.HUGE, Items.AIR, 1);
		Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(MIDDLE, GROUND, MIDDLE));
		cow.setLeashedTo(giant, true);
		pull(cow, giant, 80.0);
		helper.assertTrue(cow.getLeashHolder() == giant && cow.getDeltaMovement().x == 0.0, "slack at 80 blocks");
		pull(cow, giant, 120.0);
		helper.assertTrue(cow.getLeashHolder() == giant && cow.getDeltaMovement().x < -1.0, "tugged at 120: " + cow.getDeltaMovement());
		pull(cow, giant, 170.0);
		helper.assertTrue(cow.getLeashHolder() == null, "broken at 170");

		Boat boat = helper.spawn(EntityType.BOAT, new BlockPos(MIDDLE, GROUND, MIDDLE));
		boat.setLeashedTo(giant, true);
		pull(boat, giant, 100.0);
		helper.assertTrue(Math.abs(boat.getDeltaMovement().x + 0.8) < 0.05, "a boat just past the slack is nudged: " + boat.getDeltaMovement());
		boat.dropLeash(true, false);
		boat.discard();

		Wolf pet = helper.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(MIDDLE, GROUND, MIDDLE));
		pet.tame(giant);
		pet.setInSittingPose(true);
		pet.setLeashedTo(giant, true);
		pull(pet, giant, 100.0);
		helper.assertTrue(pet.getLeashHolder() == giant, "a sitting pet keeps its lead");

		ServerPlayer normal = player(helper, 1.0, Items.AIR, 1);
		Cow other = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(MIDDLE, GROUND, MIDDLE));
		other.setLeashedTo(normal, true);
		pull(other, normal, 12.0);
		helper.assertTrue(other.getLeashHolder() == null, "a normal lead is as it was");
		cow.discard();
		pet.discard();
		other.discard();
		helper.succeed();
	}

	private static <E extends net.minecraft.world.entity.Entity & Leashable> void pull(E led, ServerPlayer holder, double away) {
		led.setPos(holder.position().add(away, 0.0, 0.0));
		led.setDeltaMovement(Vec3.ZERO);
		Leashable.tickLeash(led);
	}

	@GameTest(template = YARD)
	public static void aGiantHoldsALeadInTheirHand(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		for (double scale : new double[] {GiantSize.BIG, GiantSize.HUGE, GiantSize.COLOSSAL}) {
			ServerPlayer giant = player(helper, scale, Items.AIR, 1);
			Vec3 hand = giant.getRopeHoldPosition(1.0F).subtract(giant.position());
			helper.assertTrue(Math.abs(hand.y - 0.8 * scale) < 0.01 * scale, "height of the hand at " + scale + ": " + hand);
			helper.assertTrue(Math.abs(Math.abs(hand.x) - 0.22 * scale) < 0.01 * scale, "to the side of the body at " + scale + ": " + hand);
		}
		helper.succeed();
	}

	@GameTest(template = YARD)
	public static void giantsDoNotStepOnWhatTheyLead(GameTestHelper helper) {
		floor(helper, Blocks.GRASS_BLOCK);
		ServerPlayer giant = player(helper, GiantSize.BIG, Items.AIR, 1);
		Cow led = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(MIDDLE, GROUND, MIDDLE - 4));
		Cow loose = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(MIDDLE, GROUND, MIDDLE - 4));
		led.setPos(giant.position());
		loose.setPos(giant.position());
		led.setLeashedTo(giant, true);
		Stomping.step(giant, true);
		Stomping.step(giant, false);
		helper.assertValueEqual(led.getHealth(), led.getMaxHealth(), "the one on the lead");
		helper.assertTrue(loose.getHealth() < loose.getMaxHealth(), "the loose one is stepped on");
		led.discard();
		loose.discard();
		helper.succeed();
	}
}
