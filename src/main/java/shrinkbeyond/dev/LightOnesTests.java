package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.IceBall;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.PotentSulfurBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTest;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.little.LittleCushion;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Thin ice, geysers, balls of ice and cushions, for those who weigh next to nothing. */
@GameTestNamespace(ShrinkBeyond.ID)
public class LightOnesTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	private static <T extends Entity> List<T> all(GameTestHelper helper, Class<T> type) {
		return helper.getLevel().getEntitiesOfClass(type, new AABB(helper.absolutePos(BLOCK)).inflate(3.0));
	}

	private static <T extends Mob> T tinied(T mob) {
		TinyAnimals.shrink(mob);
		mob.refreshDimensions();
		return mob;
	}

	// Thin ice

	private static boolean holds(GameTestHelper helper, Entity walker) {
		helper.setBlock(BLOCK, Blocks.BRITTLE_ICE);
		BlockPos at = helper.absolutePos(BLOCK);
		Blocks.BRITTLE_ICE.stepOn(helper.getLevel(), at, helper.getBlockState(BLOCK), walker);
		boolean held = helper.getBlockState(BLOCK).equals(Blocks.BRITTLE_ICE.defaultBlockState()) && !helper.getLevel().getBlockTicks().hasScheduledTick(at, Blocks.BRITTLE_ICE);
		helper.setBlock(BLOCK, Blocks.AIR);
		return held;
	}

	@GameTest(structure = EMPTY)
	public static void thinIceHoldsTheTiny(GameTestHelper helper) {
		floor(helper);
		helper.assertTrue(holds(helper, Testing.tiny(helper, Testing.pixel(BLOCK, 8, 16, 8), Items.AIR)), "someone tiny is too light to crack it");
		helper.assertTrue(holds(helper, tinied(helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new Vec3(2.5, 3.0, 2.5)))), "so is a tiny chicken");
		helper.assertFalse(holds(helper, Testing.survivor(helper, Testing.pixel(BLOCK, 8, 16, 8), Items.AIR)), "anyone else cracks it");
		helper.succeed();
	}

	// Geysers

	/** How fast this one goes up after one moment in the geyser, having gone this fast before. */
	private static double lifted(GameTestHelper helper, Entity in, double before) {
		in.setDeltaMovement(0.0, before, 0.0);
		BlockPos vent = BLOCK.below();
		PotentSulfurBlockEntity.LAUNCH_ENTITY_TICKER.tick(
			helper.getLevel(), helper.absolutePos(vent), helper.getBlockState(vent), helper.getBlockEntity(vent, PotentSulfurBlockEntity.class)
		);
		return in.getDeltaMovement().y - before;
	}

	@GameTest(structure = EMPTY)
	public static void geysersLiftTheTinyBySize(GameTestHelper helper) {
		floor(helper);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			helper.setBlock(BLOCK.relative(side), Blocks.STONE);
		}
		helper.setBlock(BLOCK.below(), Blocks.POTENT_SULFUR);
		helper.setBlock(BLOCK, Blocks.WATER);
		Chicken big = helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new Vec3(2.5, 2.2, 2.5));
		double usual = lifted(helper, big, 0.0);
		double usualFast = lifted(helper, big, 0.5);
		big.discard();
		Chicken small = tinied(helper.spawnWithNoFreeWill(EntityTypes.CHICKEN, new Vec3(2.5, 2.2, 2.5)));
		double little = lifted(helper, small, 0.0);
		double littleFast = lifted(helper, small, 0.5 * TinySize.TINY_SCALE);
		small.discard();
		helper.assertTrue(usual > 0.1, "the normal one was lifted by " + usual);
		helper.assertValueEqual(usualFast, 0.0, "push for a normal one that goes fast");
		helper.assertTrue(Math.abs(little - usual * TinySize.TINY_SCALE) < 1.0E-6, "the tiny one was lifted by " + little);
		helper.assertValueEqual(littleFast, 0.0, "push for a tiny one that goes fast");
		helper.succeed();
	}

	// Balls of ice

	@GameTest(structure = EMPTY)
	public static void tinyIceBallsHurt(GameTestHelper helper) {
		floor(helper);
		Pig pig = tinied(helper.spawnWithNoFreeWill(EntityTypes.PIG, Testing.pixel(BLOCK, 8, 0, 12)));
		float full = pig.getHealth();
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 7), Items.AIR);
		ItemStack balls = TinyItem.shrink(new ItemStack(Items.ICE_BALL, 3));
		player.setItemInHand(InteractionHand.MAIN_HAND, balls);
		player.setXRot(10.0F);
		player.gameMode.useItem(player, helper.getLevel(), balls, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "left in the hand");
		helper.assertTrue(all(helper, IceBall.class).isEmpty(), "threw a normal one");
		LittleThrown thrown = all(helper, LittleThrown.class).getFirst();
		for (int tick = 0; tick < 40 && !thrown.isRemoved(); tick++) {
			thrown.tick();
		}
		helper.assertTrue(thrown.isRemoved(), "still flying");
		// As much as the normal one takes off a normal pig.
		helper.assertValueEqual(full - pig.getHealth(), 2.0F, "hurt");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aNormalIceBallIsTooBigForTheTiny(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, 7), Items.ICE_BALL);
		player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
		helper.assertTrue(all(helper, IceBall.class).isEmpty(), "threw it");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "in the hand");
		helper.succeed();
	}

	// Cushions

	private static void lay(GameTestHelper helper, ServerPlayer player, ItemStack cushion, int x) {
		player.setItemInHand(InteractionHand.MAIN_HAND, cushion);
		Testing.rightClick(player, Testing.hit(helper, BLOCK.below(), Direction.UP, x + 0.3, 16, 8.6));
	}

	private static List<ItemStack> lying(GameTestHelper helper) {
		return all(helper, ItemEntity.class).stream().map(ItemEntity::getItem).toList();
	}

	private static void check(LittleCushion cushion) {
		for (int tick = 0; tick < 110 && !cushion.isRemoved(); tick++) {
			cushion.tick();
		}
	}

	@GameTest(structure = EMPTY)
	public static void theTinySitOnLittleCushions(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		Item red = Items.CUSHION.pick(DyeColor.RED);
		ItemStack held = new ItemStack(red, 2);
		held.set(DataComponents.CUSTOM_NAME, Component.literal("Throne"));
		lay(helper, player, TinyItem.shrink(held), 4);
		lay(helper, player, player.getMainHandItem(), 4);
		List<Cushion> laid = all(helper, Cushion.class);
		helper.assertValueEqual(laid.size(), 1, "cushions, with one on a pixel");
		helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "left in the hand");
		LittleCushion cushion = (LittleCushion) laid.getFirst();
		helper.assertValueEqual(cushion.getColor(), DyeColor.RED, "colour");
		helper.assertTrue(cushion.getBbWidth() < 0.07F && cushion.position().distanceTo(helper.absoluteVec(Testing.pixel(BLOCK, 4.5, 0, 8.5))) < 1.0E-3, "not on its pixel");

		ServerPlayer big = Testing.survivor(helper, new Vec3(1.5, 2.0, 1.5), Items.AIR);
		big.interactOn(cushion, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertFalse(big.isPassenger(), "someone big sat down on it");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.interactOn(cushion, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(player.getVehicle() == cushion, "not sitting");
		cushion.positionRider(player);
		double up = (player.getY() - cushion.getY()) * 16;
		helper.assertTrue(up > -0.7 && up < 0.3, "sits this many pixels up: " + up);
		check(cushion);
		helper.assertFalse(cushion.isRemoved(), "does not stay");
		player.stopRiding();
		helper.assertTrue(player.position().distanceTo(cushion.position()) < 0.1, "thrown far off it");

		player.attack(cushion);
		helper.assertTrue(cushion.isRemoved(), "a tiny fist does not take it");
		List<ItemStack> left = lying(helper);
		helper.assertValueEqual(left.size(), 1, "things left");
		ItemStack back = TinyItem.grow(left.getFirst());
		helper.assertTrue(TinyItem.isTiny(left.getFirst()) && back.is(red) && back.getHoverName().getString().equals("Throne"), "not the same one: " + left);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void littleCushionsNeedRoomAndGround(GameTestHelper helper) {
		floor(helper);
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 4.5, 0, 6.0), Items.AIR);
		ItemStack held = TinyItem.shrink(new ItemStack(Items.CUSHION.pick(DyeColor.BLUE), 3));
		lay(helper, player, held, 4);
		lay(helper, player, held, 6);
		List<LittleCushion> laid = all(helper, LittleCushion.class);
		helper.assertValueEqual(laid.size(), 2, "cushions");
		// A pixel of stone on all of the first one.
		BlockPos origin = helper.absolutePos(BLOCK);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(new BlockPos(origin.getX() * 16 + 4, origin.getY() * 16, origin.getZ() * 16 + 8), Pixel.built(Blocks.STONE.defaultBlockState()));
		helper.assertTrue(pixels.write(), "could not build");
		laid.forEach(LightOnesTests::check);
		helper.assertValueEqual(all(helper, LittleCushion.class).size(), 1, "cushions with one under a stone");
		// And no floor under the other.
		helper.setBlock(BLOCK.below(), Blocks.AIR);
		all(helper, LittleCushion.class).forEach(LightOnesTests::check);
		helper.assertTrue(all(helper, LittleCushion.class).isEmpty(), "one stays in the air");
		helper.assertValueEqual(lying(helper).stream().filter(TinyItem::isTiny).mapToInt(ItemStack::getCount).sum(), 2, "cushions back");
		helper.succeed();
	}

	/** A big cushion is a soft floor to them, which they can neither take nor be lost in. */
	@GameTest(structure = EMPTY)
	public static void tinyFistsLeaveBigCushions(GameTestHelper helper) {
		floor(helper);
		Cushion cushion = helper.spawn(EntityTypes.CUSHION, new Vec3(2.5, 2.0, 2.5));
		ServerPlayer player = Testing.tiny(helper, Testing.pixel(BLOCK, 8, 0, -1), Items.AIR);
		player.attack(cushion);
		helper.assertFalse(cushion.isRemoved(), "took it");
		player.interactOn(cushion, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(player.getVehicle() == cushion, "not sitting");
		cushion.positionRider(player);
		double up = (player.getY() - cushion.getY()) * 16;
		helper.assertTrue(up > 3.0, "sits inside it, this many pixels up: " + up);
		player.stopRiding();
		helper.succeed();
	}
}
