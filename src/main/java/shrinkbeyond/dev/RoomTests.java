package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;
import static shrinkbeyond.dev.Testing.pixel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.gametest.GameTestHolder;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

@GameTestHolder(ShrinkBeyond.ID)
public class RoomTests {
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static BlockState pumpkin(Direction front) {
		return Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front);
	}

	/** Whether a tiny player standing at this spot in the block is clear of everything. */
	private static boolean fits(GameTestHelper helper, ServerPlayer player, double x, double y, double z) {
		Testing.move(helper, player, pixel(BLOCK, x, y, z));
		return helper.getLevel().noCollision(player);
	}

	@GameTest(template = EMPTY)
	public static void onlyTinyPlayersFitInAPumpkin(GameTestHelper helper) {
		helper.setBlock(BLOCK, pumpkin(Direction.NORTH));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		helper.assertTrue(fits(helper, player, 8, 4, 8), "the middle should be hollow");
		helper.assertTrue(fits(helper, player, 8, 4, 1), "the mouth should be open");
		helper.assertFalse(fits(helper, player, 8, 12, 1), "the face between the eyes should be solid");
		helper.assertFalse(fits(helper, player, 8, 4, 15), "the back should be solid");

		Testing.move(helper, player, pixel(BLOCK, 8, 4, 8));
		helper.assertFalse(player.isInWall(), "there is air inside");
		Testing.move(helper, player, pixel(BLOCK, 8, 4, -0.1));
		helper.assertFalse(player.isInWall(), "nor half way through the mouth");
		Testing.move(helper, player, pixel(BLOCK, 8, 4, 15));
		helper.assertTrue(player.isInWall(), "the wall is not air");

		Testing.move(helper, player, pixel(BLOCK, 8, 4, 8));
		helper.assertTrue(TinySize.findRoomToGrow(player, 1.0).isEmpty(), "no growing inside a pumpkin");

		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		helper.assertFalse(helper.getLevel().noCollision(big), "big players should still bump into it");

		helper.setBlock(BLOCK, pumpkin(Direction.EAST));
		helper.assertTrue(fits(helper, player, 15, 4, 8), "turned, the mouth is on the east side");
		helper.assertFalse(fits(helper, player, 8, 4, 1), "and the north side is solid");
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void lookingFromInsideAPumpkin(GameTestHelper helper) {
		helper.setBlock(BLOCK, pumpkin(Direction.NORTH));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 8), Items.AIR);
		player.setYHeadRot(180.0F);
		helper.assertTrue(player.pick(1.5, 1.0F, false).getType() == HitResult.Type.MISS, "looking out of the mouth");
		player.setYHeadRot(0.0F);
		HitResult back = player.pick(1.5, 1.0F, false);
		helper.assertTrue(back instanceof BlockHitResult wall && wall.getType() == HitResult.Type.BLOCK, "looking at the back wall");
		double depth = back.getLocation().z - helper.absolutePos(BLOCK).getZ();
		helper.assertTrue(Math.abs(depth - 14.0 / 16) < 1.0E-4, "the wall should be 14 pixels deep, not " + depth * 16);
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void pumpkinsStayHollowInPixels(GameTestHelper helper) {
		BlockState carved = pumpkin(Direction.WEST);
		helper.setBlock(BLOCK, carved);
		PixelGrid hollow = TinyShapes.pixels(helper.getBlockState(BLOCK));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 11, 4, 8), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(14, 5, 8), 1));
		helper.assertTrue(helper.getBlockState(BLOCK).getBlock() instanceof PixelBlock, "a dug pumpkin turns into pixels");
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
		helper.assertValueEqual(grid.count(), hollow.count() - 1, "pixels left");
		helper.assertTrue(grid.get(8, 8, 8).isAir(), "still hollow");

		Testing.hold(player, Items.CARVED_PUMPKIN, 1);
		Testing.rightClick(player, Testing.hit(helper, BLOCK, Direction.WEST, 15, 5.5, 8.5));
		helper.assertTrue(helper.getBlockState(BLOCK) == carved, "putting the pixel back gives the same pumpkin, not " + helper.getBlockState(BLOCK));
		helper.succeed();
	}

	@GameTest(template = EMPTY)
	public static void aDugPumpkinIsOnlyPiecesForBigPlayers(GameTestHelper helper) {
		helper.setBlock(BLOCK, pumpkin(Direction.NORTH));
		ServerPlayer player = Testing.tiny(helper, pixel(BLOCK, 8, 4, 11), Items.AIR);
		PixelActions.dig(player, new PixelRegion(helper.absolutePos(BLOCK), PixelGrid.index(8, 5, 14), 1));
		ServerPlayer big = Testing.survivor(helper, pixel(BLOCK, 8, 16, 8), Items.AIR);
		big.gameMode.destroyBlock(helper.absolutePos(BLOCK));
		helper.assertBlockPresent(Blocks.AIR, BLOCK);
		helper.assertItemEntityCountIs(Items.CARVED_PUMPKIN, BLOCK, 2.0, 0);
		int pieces = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(2.0)).stream()
			.filter(entity -> TinyItem.isTiny(entity.getItem()) && TinyItem.grow(entity.getItem()).is(Items.CARVED_PUMPKIN)).mapToInt(entity -> entity.getItem().getCount()).sum();
		helper.assertTrue(pieces > 50, "tiny pumpkin from what is left: " + pieces);
		helper.succeed();
	}
}
