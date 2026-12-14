package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Little Nether portals, and the ones they lead to. Each in a batch of its own, as they build in the same Nether. */
@GameTestNamespace(ShrinkBeyond.ID)
public class PortalTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);
	/** How high the ground is in the Nether of these tests. */
	private static final int GROUND = 8;

	/** The first pixel of a block of the test area. */
	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos pos = helper.absolutePos(block);
		return new BlockPos(pos.getX() * 16, pos.getY() * 16, pos.getZ() * 16);
	}

	/** A frame with room for two by three in it. Returns the lower left pixel of that room. */
	private static BlockPos frame(GameTestHelper helper, BlockPos corner) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 1, 4)) {
			helper.setBlock(pos, Blocks.STONE);
		}
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (int x = -1; x <= 2; x++) {
			for (int y = -1; y <= 3; y++) {
				if (x < 0 || x == 2 || y < 0 || y == 3) {
					pixels.set(corner.offset(x, y, 0), Pixel.built(Blocks.OBSIDIAN.defaultBlockState()));
				}
			}
		}
		helper.assertTrue(pixels.write(), "a frame");
		return corner;
	}

	private static BlockState at(ServerLevel level, BlockPos pixel) {
		return new PixelLevel(level).getBlockState(pixel);
	}

	/** Lights the frame on its bottom, the way a player does it. */
	private static void strike(GameTestHelper helper, ServerPlayer player, BlockPos corner) {
		player.setItemInHand(InteractionHand.MAIN_HAND, TinyItem.shrink(new ItemStack(Items.FLINT_AND_STEEL)));
		Vec3 spot = new Vec3(corner.getX() + 0.5, corner.getY(), corner.getZ() + 0.5).scale(1.0 / 16);
		Testing.rightClick(player, new BlockHitResult(spot, Direction.UP, PixelLevel.blockOf(corner.below()), false));
	}

	private static void standIn(Entity entity, Level from, BlockPos corner) {
		entity.setPos(new Vec3(corner.getX() + 1.0, corner.getY(), corner.getZ() + 0.5).scale(1.0 / 16));
		for (int tick = 0; tick < 100 && entity.level() == from && entity.isAlive(); tick++) {
			entity.applyEffectsFromBlocks(entity.position(), entity.position());
			entity.baseTick();
		}
	}

	/** Takes away every block around there, to find the same Nether in each test. The tests are below its lowest ground. */
	private static ServerLevel nether(GameTestHelper helper, boolean ground) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		BlockPos middle = there(helper);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-17, -GROUND, -17), middle.offset(17, 122 - GROUND, 17))) {
			nether.setBlock(pos, (ground && pos.getY() < GROUND ? Blocks.NETHERRACK : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		return nether;
	}

	private static BlockPos there(GameTestHelper helper) {
		BlockPos pos = helper.absolutePos(BLOCK);
		return new BlockPos(Math.floorDiv(pos.getX(), 8), GROUND, Math.floorDiv(pos.getZ(), 8));
	}

	private static int count(ServerLevel level, BlockPos near, int within, Block kind) {
		int[] count = {0};
		for (BlockPos pos : BlockPos.betweenClosed(near.offset(-within, -4, -within), near.offset(within, 4, within))) {
			if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
				for (int i = 0; i < 4096; i++) {
					count[0] += pixels.grid().get(i).is(kind) ? 1 : 0;
				}
			}
		}
		return count[0];
	}

	private static ServerPlayer traveller(GameTestHelper helper, BlockPos corner) {
		ServerPlayer player = Testing.ready(helper.makeMockServerPlayerInLevel());
		TinySize.setScale(player, TinySize.TINY_SCALE);
		player.refreshDimensions();
		player.setPos(new Vec3(corner.getX() + 1.0, corner.getY(), corner.getZ() + 4.5).scale(1.0 / 16));
		return player;
	}

	@GameTest(structure = EMPTY)
	public static void aLittleFrameLightsUp(GameTestHelper helper) {
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(7, 1, 8));
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		for (int x = 0; x < 2; x++) {
			for (int y = 0; y < 3; y++) {
				BlockState state = at(helper.getLevel(), corner.offset(x, y, 0));
				helper.assertTrue(state.is(Blocks.NETHER_PORTAL) && state.getValue(NetherPortalBlock.AXIS) == Direction.Axis.X, "portal at " + x + " " + y + ", not " + state);
			}
		}
		// Takes one piece of the frame away.
		player.getAbilities().instabuild = true;
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), 4 << 8 | 8 << 4 | 8, 1));
		helper.assertTrue(at(helper.getLevel(), corner.offset(1, 3, 0)).isAir(), "dug the frame");
		helper.assertValueEqual(count(helper.getLevel(), helper.absolutePos(BLOCK), 1, Blocks.NETHER_PORTAL), 0, "left of a broken portal");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void aFrameAcrossBlocksLosesAllOfItsPortal(GameTestHelper helper) {
		// Two pixels to the left of the seam, and two to the right, half in the floor and half above it.
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(15, 14, 8));
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		helper.assertValueEqual(count(helper.getLevel(), helper.absolutePos(BLOCK), 1, Blocks.NETHER_PORTAL), 6, "pixels of portal in four blocks");
		helper.destroyBlock(BLOCK);
		helper.runAfterDelay(3, () -> {
			helper.assertValueEqual(count(helper.getLevel(), helper.absolutePos(BLOCK), 1, Blocks.NETHER_PORTAL), 0, "left after a big player broke one of them");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void twoPixelsHighIsNoPortal(GameTestHelper helper) {
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(7, 1, 8));
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		pixels.set(corner.above(2), Pixel.built(Blocks.OBSIDIAN.defaultBlockState()));
		pixels.write();
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		helper.assertTrue(at(helper.getLevel(), corner).is(Blocks.FIRE), "only a little flame, not " + at(helper.getLevel(), corner));
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "littleportal")
	public static void aLittlePortalLeadsToALittlePortalAndBack(GameTestHelper helper) {
		ServerLevel nether = nether(helper, true);
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(7, 1, 8));
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		Level home = player.level();
		standIn(player, home, corner);
		helper.assertTrue(player.level() == nether, "in the Nether, not in " + player.level().dimension().identifier());
		BlockPos middle = there(helper);
		helper.assertTrue(player.position().distanceTo(Vec3.atCenterOf(middle)) < 2.0, "right there, not " + player.position() + " for " + middle);
		helper.assertValueEqual(count(nether, middle, 18, Blocks.NETHER_PORTAL), 6, "pixels of portal over there");
		helper.assertValueEqual(count(nether, middle, 18, Blocks.OBSIDIAN), 14, "pixels of frame over there");
		helper.assertTrue(at(nether, BlockPos.containing(player.position().scale(16))).is(Blocks.NETHER_PORTAL), "they come out of it");
		helper.assertValueEqual(player.getScale(), (float) TinySize.TINY_SCALE, "size");

		// Back the same way, and once more: no portal is built twice.
		BlockPos over = BlockPos.containing(player.position().scale(16));
		BlockPos start = new PixelLevel(nether).getBlockState(over.west()).is(Blocks.NETHER_PORTAL) ? over.west() : over;
		player.setPortalCooldown(0);
		standIn(player, nether, start);
		helper.assertTrue(player.level() == home, "home again");
		helper.assertTrue(at(helper.getLevel(), BlockPos.containing(player.position().scale(16))).is(Blocks.NETHER_PORTAL), "out of the portal they built, not at " + player.position());
		helper.assertTrue(player.position().distanceTo(new Vec3(corner.getX() + 1.0, corner.getY(), corner.getZ() + 0.5).scale(1.0 / 16)) < 0.1, "that very one");
		player.setPortalCooldown(0);
		standIn(player, home, corner);
		helper.assertValueEqual(count(nether, middle, 18, Blocks.NETHER_PORTAL), 6, "still one portal over there");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "littleportalledge")
	public static void aPortalWithoutGroundGetsALedge(GameTestHelper helper) {
		ServerLevel nether = nether(helper, false);
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(7, 1, 8));
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		standIn(player, helper.getLevel(), corner);
		helper.assertTrue(player.level() == nether, "in the Nether");
		helper.assertTrue(at(nether, BlockPos.containing(player.position().scale(16))).is(Blocks.NETHER_PORTAL), "they come out of a portal");
		helper.assertTrue(nether.noCollision(player), "with room for them");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(structure = EMPTY, environment = "littleportalitem")
	public static void tinyThingsGoThroughAndBigOnesDoNot(GameTestHelper helper) {
		ServerLevel nether = nether(helper, true);
		BlockPos corner = frame(helper, first(helper, BLOCK).offset(7, 1, 8));
		ServerPlayer player = traveller(helper, corner);
		strike(helper, player, corner);
		Vec3 spot = new Vec3(corner.getX() + 1.0, corner.getY(), corner.getZ() + 0.5).scale(1.0 / 16);
		ItemEntity big = new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, new ItemStack(Items.APPLE));
		helper.getLevel().addFreshEntity(big);
		standIn(big, helper.getLevel(), corner);
		helper.assertTrue(big.isAlive(), "a big apple stays");
		big.discard();
		ItemEntity tiny = new ItemEntity(helper.getLevel(), spot.x, spot.y, spot.z, TinyItem.shrink(new ItemStack(Items.APPLE)));
		helper.getLevel().addFreshEntity(tiny);
		standIn(tiny, helper.getLevel(), corner);
		helper.assertFalse(tiny.isAlive(), "a tiny apple goes");
		AABB there = new AABB(there(helper)).inflate(4.0);
		helper.assertTrue(nether.getEntitiesOfClass(ItemEntity.class, there).stream().anyMatch(item -> item.getItem().is(Items.APPLE) || TinyItem.grow(item.getItem()).is(Items.APPLE)),
			"and is in the Nether");
		nether.getEntitiesOfClass(ItemEntity.class, there).forEach(Entity::discard);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
