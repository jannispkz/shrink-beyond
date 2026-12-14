package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelLight;

/** How bright every pixel of a room is drawn. */
@GameTestNamespace(ShrinkBeyond.ID)
public class LightTests {
	private static final BlockPos BLOCK = new BlockPos(2, 3, 2);
	private static final int TORCH = Blocks.WALL_TORCH.defaultBlockState().getLightEmission();

	private static BlockPos first(GameTestHelper helper, BlockPos block) {
		BlockPos pos = helper.absolutePos(block);
		return new BlockPos(pos.getX() * 16, pos.getY() * 16, pos.getZ() * 16);
	}

	private static void rock(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 5, 4)) {
			helper.setBlock(pos, Blocks.STONE);
		}
	}

	private static void fill(GameTestHelper helper, int fromX, int fromY, int fromZ, int toX, int toY, int toZ, BlockState state) {
		BlockPos first = first(helper, BLOCK);
		PixelLevel pixels = new PixelLevel(helper.getLevel());
		for (BlockPos at : BlockPos.betweenClosed(first.offset(fromX, fromY, fromZ), first.offset(toX, toY, toZ))) {
			pixels.set(at, state.isAir() ? Pixel.AIR : Pixel.built(state));
		}
		helper.assertTrue(pixels.write(), "pixels");
	}

	private static PixelLight light(GameTestHelper helper, BlockPos block) {
		return PixelLight.around(helper.getLevel(), helper.absolutePos(block));
	}

	@GameTest(structure = EMPTY)
	public static void aTorchFadesWithEveryPixel(GameTestHelper helper) {
		rock(helper);
		// A hall through two blocks, with a wall of one pixel across most of the second.
		fill(helper, 2, 2, 2, 13, 9, 29, Blocks.AIR.defaultBlockState());
		fill(helper, 2, 2, 20, 12, 9, 20, Blocks.STONE.defaultBlockState());
		fill(helper, 2, 5, 8, 2, 5, 8, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST));
		helper.runAfterDelay(5, () -> {
			PixelLight near = light(helper, BLOCK);
			helper.assertValueEqual(near.lampsAt(2, 5, 8), TORCH, "at the torch");
			helper.assertValueEqual(near.lampsAt(3, 5, 8), TORCH - 1, "a pixel on");
			helper.assertValueEqual(near.lampsAt(6, 5, 10), TORCH - 6, "six steps on");
			helper.assertValueEqual(near.lampsAt(1, 5, 8), 0, "in the wall");
			PixelLight next = light(helper, BLOCK.south());
			helper.assertValueEqual(next.lampsAt(2, 5, 0), TORCH - 8, "in the next block");
			helper.assertValueEqual(next.lampsAt(2, 5, 3), TORCH - 11, "in front of the wall");
			helper.assertValueEqual(next.lampsAt(2, 5, 5), 0, "behind the wall");
			helper.assertTrue(near.ambientLamps() < TORCH / 2.0F, "a lot less where it does not shine, " + near.ambientLamps());
			helper.assertValueEqual(next.lampsAt(2, 5, -1), near.lampsAt(2, 5, 15), "the same seen from both blocks");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void aBigLampStillLightsAllOfTheRoom(GameTestHelper helper) {
		rock(helper);
		helper.setBlock(BLOCK.north(), Blocks.GLOWSTONE);
		fill(helper, 2, 2, 0, 13, 9, 13, Blocks.AIR.defaultBlockState());
		fill(helper, 2, 5, 8, 2, 5, 8, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST));
		helper.runAfterDelay(5, () -> {
			PixelLight light = light(helper, BLOCK);
			helper.assertTrue(light.ambientLamps() >= 13.0F, "as bright as next to glowstone, not " + light.ambientLamps());
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, skyAccess = true)
	public static void daylightComesInThroughTheDoor(GameTestHelper helper) {
		rock(helper);
		for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 4, 5, 1)) {
			helper.setBlock(pos, Blocks.AIR);
		}
		// A door two wide and three high, and a hall of two blocks behind it.
		fill(helper, 2, 2, 1, 13, 9, 29, Blocks.AIR.defaultBlockState());
		fill(helper, 7, 2, 0, 8, 4, 0, Blocks.AIR.defaultBlockState());
		helper.runAfterDelay(10, () -> {
			PixelLight light = light(helper, BLOCK);
			int door = light.skyAt(7, 2, 0);
			helper.assertTrue(door > 10, "daylight in the door, " + door);
			helper.assertValueEqual(light.skyAt(7, 2, 2), door, "just as much right behind it");
			helper.assertTrue(light.skyAt(7, 2, 12) < door - 5, "a lot less further in, " + light.skyAt(7, 2, 12));
			helper.assertTrue(light.ambientSky() < door / 2.0F, "and little where none gets to, " + light.ambientSky());
			int seam = light.skyAt(7, 2, 15);
			int beyond = light(helper, BLOCK.south()).skyAt(7, 2, 0);
			helper.assertTrue(Math.abs(seam - beyond) <= 1, "no jump from one block to the next, from " + seam + " to " + beyond);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, skyAccess = true)
	public static void aShallowHoleIsAsBrightAsBefore(GameTestHelper helper) {
		rock(helper);
		for (BlockPos pos : BlockPos.betweenClosed(0, 4, 0, 4, 5, 4)) {
			helper.setBlock(pos, Blocks.AIR);
		}
		fill(helper, 6, 14, 6, 9, 15, 9, Blocks.AIR.defaultBlockState());
		helper.runAfterDelay(10, () -> {
			PixelLight light = light(helper, BLOCK);
			int all = helper.getLevel().getBrightness(LightLayer.SKY, helper.absolutePos(BLOCK));
			for (BlockPos at : BlockPos.betweenClosed(6, 14, 6, 9, 15, 9)) {
				helper.assertValueEqual(light.skyAt(at.getX(), at.getY(), at.getZ()), all, "daylight at " + at);
			}
			helper.succeed();
		});
	}
}
