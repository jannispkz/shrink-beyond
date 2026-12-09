package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Machines;

@GameTestHolder(ShrinkBeyond.ID)
public class MachineTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	/** Whether a tiny player standing at this spot in the block is clear of everything. */
	private static boolean fits(GameTestHelper helper, ServerPlayer player, double x, double y, double z) {
		Testing.move(helper, player, pixel(BLOCK, x, y, z));
		return helper.getLevel().noCollision(player);
	}

	/** Holds forward and jump, facing the given way. */
	private static void walk(ServerPlayer player, Direction way, int ticks) {
		for (int tick = 0; tick < ticks; tick++) {
			player.setYRot(way.toYRot());
			player.setYHeadRot(way.toYRot());
			player.zza = 1.0F;
			player.setJumping(true);
			player.doTick();
		}
	}

	/** Where someone is, in pixels from the corner of the block. */
	private static Vec3 at(GameTestHelper helper, ServerPlayer player) {
		return player.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BLOCK))).scale(16.0);
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 5; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
	}

	/** New players cannot be hurt for a while. */
	private static ServerPlayer hurtable(GameTestHelper helper, Vec3 at) {
		ServerPlayer player = Testing.tiny(helper, at, Items.AIR);
		for (int tick = 0; tick < 65; tick++) {
			player.tick();
		}
		return player;
	}

	@GameTest(template = EMPTY)
	public static void walkIntoFurnacesAndNests(GameTestHelper helper) {
		floor(helper);
		for (Block block : new Block[] {Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.BEE_NEST}) {
			helper.setBlock(BLOCK, block);
			// The lower hole of a nest is to one side.
			double x = block == Blocks.BEE_NEST ? 12.5 : 7.5;
			ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, x, 0, -1), Items.AIR);
			walk(player, Direction.SOUTH, 30);
			helper.assertTrue(at(helper, player).z > 3, "should get into the " + block + ", not stop at " + at(helper, player));
			helper.assertTrue(helper.getLevel().noCollision(player), "clear of the walls of the " + block);
			helper.assertFalse(player.isInWall(), "there is air inside the " + block);
			walk(player, Direction.NORTH, 60);
			helper.assertTrue(at(helper, player).z < 0, "should get out of the " + block + " again, not stop at " + at(helper, player));

			ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 1, 8), Items.AIR);
			helper.assertFalse(helper.getLevel().noCollision(big), "big players should still bump into the " + block);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void onlyLitFurnacesBurn(GameTestHelper helper) {
		Vec3 inside = pixel(BLOCK, 8, 1, 8);
		for (Block block : new Block[] {Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER}) {
			helper.setBlock(BLOCK, block);
			ServerPlayer player = hurtable(helper, inside);
			player.doTick();
			helper.assertValueEqual(player.getHealth(), 20.0F, "health in a cold " + block);

			helper.setBlock(BLOCK, block.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true));
			Testing.move(helper, player, inside);
			player.doTick();
			helper.assertTrue(player.getHealth() < 20.0F, "a lit " + block + " should burn");

			ServerPlayer safe = hurtable(helper, inside);
			safe.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200));
			safe.doTick();
			helper.assertValueEqual(safe.getHealth(), 20.0F, "health with fire resistance in a lit " + block);
		}
		helper.succeed();
	}

	private static BlockState facing(Block block, Direction way) {
		return block.defaultBlockState().setValue(DispenserBlock.FACING, way);
	}

	private static Vec3 spotIn(Direction facing) {
		return switch (facing) {
			case UP -> pixel(BLOCK, 8, 14, 8);
			case DOWN -> pixel(BLOCK, 8, 1, 3.5);
			default -> pixel(BLOCK, 8, 4, 8);
		};
	}

	@GameTest(template = EMPTY)
	public static void dispensersShootOutEveryWay(GameTestHelper helper) {
		for (Block block : new Block[] {Blocks.DISPENSER, Blocks.DROPPER}) {
			for (Direction way : Direction.values()) {
				helper.setBlock(BLOCK, facing(block, way));
				ServerPlayer player = Testing.tiny(helper, spotIn(way), Items.AIR);
				helper.assertTrue(helper.getLevel().noCollision(player), "room inside a " + block + " facing " + way);
				helper.getLevel().addNewPlayer(player);
				Machines.shootOut(helper.getLevel(), helper.absolutePos(BLOCK), helper.getBlockState(BLOCK));
				Vec3 out = player.position().add(0, player.getBbHeight() / 2, 0).subtract(Vec3.atCenterOf(helper.absolutePos(BLOCK)));
				Vec3 speed = player.getDeltaMovement();
				helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
				helper.assertTrue(out.dot(Vec3.atLowerCornerOf(way.getNormal())) > 0.5, "out of the " + block + " facing " + way + ", not at " + out);
				helper.assertTrue(speed.dot(Vec3.atLowerCornerOf(way.getNormal())) > 0, "flying " + way + ", not " + speed);
				helper.assertTrue(helper.getLevel().noCollision(player), "not stuck outside a " + block + " facing " + way);
			}
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void redstoneShootsOutAndDispenses(GameTestHelper helper) {
		helper.setBlock(BLOCK, facing(Blocks.DISPENSER, Direction.NORTH));
		((DispenserBlockEntity) helper.getBlockEntity(BLOCK)).setItem(0, new ItemStack(Items.STICK));
		ServerPlayer player = Testing.tiny(helper, spotIn(Direction.NORTH), Items.AIR);
		helper.getLevel().addNewPlayer(player);
		helper.setBlock(BLOCK.above(), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(8, () -> {
			double z = at(helper, player).z;
			helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
			helper.assertTrue(z < 0, "shot out of the front, not at " + z);
			helper.assertTrue(((DispenserBlockEntity) helper.getBlockEntity(BLOCK)).getItem(0).isEmpty(), "and the stick came out as well");
			helper.succeed();
		});
	}

	@GameTest(template = EMPTY)
	public static void climbingBackOutOfDips(GameTestHelper helper) {
		BlockState[] blocks = {
			Blocks.FLOWER_POT.defaultBlockState(),
			Blocks.POTTED_POPPY.defaultBlockState(),
			Blocks.END_PORTAL_FRAME.defaultBlockState(),
			facing(Blocks.DISPENSER, Direction.UP),
			facing(Blocks.DROPPER, Direction.UP)
		};
		double[] floors = {4, 4, 11, 14, 14};
		double[] rims = {6, 6, 13, 16, 16};
		for (int i = 0; i < blocks.length; i++) {
			helper.setBlock(BLOCK, blocks[i]);
			for (Direction way : Direction.Plane.HORIZONTAL) {
				ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, floors[i], 8), Items.AIR);
				helper.assertTrue(helper.getLevel().noCollision(player), "room in " + blocks[i]);
				boolean out = false;
				for (int tick = 0; tick < 80 && !out; tick++) {
					walk(player, way, 1);
					Vec3 spot = at(helper, player);
					out = spot.y >= rims[i] - 0.01 && Math.max(Math.abs(spot.x - 8), Math.abs(spot.z - 8)) > 2.5;
				}
				helper.assertTrue(out, "should climb out of " + blocks[i] + " to the " + way + ", not stay at " + at(helper, player));
			}
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void hivesAndLanternsHaveOneWayIn(GameTestHelper helper) {
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		helper.setBlock(BLOCK, Blocks.BEEHIVE);
		helper.assertTrue(fits(helper, player, 8, 4, 8) && fits(helper, player, 8, 4, 1), "in through the slot of the hive");
		helper.assertFalse(fits(helper, player, 8, 8, 1), "the front above it is solid");

		for (Block lantern : new Block[] {Blocks.LANTERN, Blocks.SOUL_LANTERN}) {
			for (int floor = 1; floor <= 2; floor++) {
				helper.setBlock(BLOCK, lantern.defaultBlockState().setValue(LanternBlock.HANGING, floor == 2));
				helper.assertTrue(fits(helper, player, 8, floor, 8) && fits(helper, player, 8, floor, 10.5), "in through the glass of " + lantern);
				helper.assertFalse(fits(helper, player, 8, floor, 5.5), "the other panes of " + lantern + " are whole");
				helper.assertFalse(fits(helper, player, 8, floor - 0.5, 8), "and it has a floor");
			}
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void beesLeaveGuestsAlone(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.BEE_NEST);
		Bee bee = helper.spawn(EntityType.BEE, new BlockPos(1, 4, 1));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 1, -8), Items.AIR);
		bee.setTarget(player);
		helper.assertTrue(bee.getTarget() == player, "outside the nest bees may be angry");

		Testing.move(helper, player, pixel(BLOCK, 8, 1, 8));
		player.doTick();
		helper.assertTrue(bee.getTarget() == null, "going in should calm it");
		bee.setTarget(player);
		helper.assertTrue(bee.getTarget() == null, "and it should not get angry again");
		bee.discard();
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void standingInAShriekerSetsItOff(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.SCULK_SHRIEKER);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 8, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 8, 8, 1.5), "the way in between two horns");
		helper.assertFalse(fits(helper, player, 3, 8, 1.5), "the horns are solid");
		Testing.move(helper, player, pixel(BLOCK, 8, 8, 8));
		for (int tick = 0; tick < 3; tick++) {
			player.doTick();
		}
		helper.assertTrue(helper.getBlockState(BLOCK).getValue(SculkShriekerBlock.SHRIEKING), "it should shriek");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void jumpingIntoABellRingsIt(GameTestHelper helper) {
		floor(helper);
		helper.setBlock(BLOCK, Blocks.BELL);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 0, 8), Items.AIR);
		BellBlockEntity bell = (BellBlockEntity) helper.getBlockEntity(BLOCK);
		for (int tick = 0; tick < 5; tick++) {
			player.doTick();
		}
		helper.assertFalse(bell.shaking, "standing under it is quiet");
		for (int tick = 0; tick < 20; tick++) {
			player.setJumping(true);
			player.doTick();
		}
		helper.assertTrue(bell.shaking, "jumping up into it should ring it");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void anEyeLiftsWhoSatInTheSocket(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.END_PORTAL_FRAME);
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 11, 8), Items.AIR);
		helper.setBlock(BLOCK, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.HAS_EYE, true));
		player.doTick();
		helper.assertTrue(helper.getLevel().noCollision(player), "not stuck in the eye, but at " + at(helper, player));
		helper.assertTrue(at(helper, player).y > 15.9, "on top of it");
		helper.succeed();
	}
}
