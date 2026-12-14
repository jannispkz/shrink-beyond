package shrinkbeyond.dev;

import net.minecraft.world.item.DyeColor;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.DugBlock;
import shrinkbeyond.play.TinyItem;

/** A block with pixels dug out of it goes on behaving like what it is made of. */
@GameTestNamespace(ShrinkBeyond.ID)
public class MaterialTests {
	private static final String EMPTY = Testing.EMPTY;
	private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

	private static void edit(GameTestHelper helper, BlockPos at, Consumer<PixelGrid.Editor> change) {
		BlockPos pos = helper.absolutePos(at);
		PixelGrid.Editor editor = Pixels.read(helper.getLevel(), pos).edit();
		change.accept(editor);
		Pixels.write(helper.getLevel(), pos, editor.build());
	}

	/** Puts a block there and takes the first pixels out of it, from the bottom up. */
	private static void dig(GameTestHelper helper, BlockPos at, BlockState material, int pixels) {
		helper.setBlock(at, material);
		PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(at));
		edit(helper, at, editor -> {
			int left = pixels;
			for (int i = 0; i < PixelGrid.VOLUME && left > 0; i++) {
				if (grid.isFilled(i)) {
					editor.set(i, Pixel.AIR);
					left--;
				}
			}
		});
		helper.assertTrue(helper.getBlockState(at).getBlock() instanceof PixelBlock, "digging should have made pixels");
	}

	private static BlockState state(GameTestHelper helper, BlockPos at) {
		return helper.getLevel().getBlockState(helper.absolutePos(at));
	}

	private static int lying(GameTestHelper helper, Item item) {
		ItemStack wanted = TinyItem.shrink(new ItemStack(item));
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0)).stream()
			.map(ItemEntity::getItem).filter(stack -> ItemStack.isSameItemSameComponents(stack, wanted)).mapToInt(ItemStack::getCount).sum();
	}

	@GameTest(structure = EMPTY)
	public static void dugBlocksResistAndBurnLikeTheirMaterial(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		dig(helper, BLOCK.west(2), Blocks.OBSIDIAN.defaultBlockState(), 1);
		dig(helper, BLOCK, Blocks.STONE.defaultBlockState(), 1);
		dig(helper, BLOCK.east(2), Blocks.OAK_PLANKS.defaultBlockState(), 4000);
		BlockPos obsidian = helper.absolutePos(BLOCK.west(2));
		BlockPos stone = helper.absolutePos(BLOCK);
		BlockPos planks = helper.absolutePos(BLOCK.east(2));
		helper.assertValueEqual(state(helper, BLOCK.west(2)).getExplosionResistance(level, obsidian, null), 1200.0F, "obsidian");
		helper.assertValueEqual(state(helper, BLOCK).getExplosionResistance(level, stone, null), 6.0F, "stone");
		helper.assertTrue(state(helper, BLOCK.east(2)).isFlammable(level, planks, Direction.UP), "even a scrap of wood burns");
		helper.assertTrue(state(helper, BLOCK.east(2)).ignitedByLava(), "lava should light it");
		helper.assertTrue(!state(helper, BLOCK).isFlammable(level, stone, Direction.UP), "stone should not burn");

		// A few little planks somebody put in the air are not a block of anything.
		helper.setBlock(BLOCK.above(2), Blocks.AIR);
		edit(helper, BLOCK.above(2), editor -> editor.set(0, Pixel.built(Blocks.OAK_PLANKS.defaultBlockState())));
		BlockPos scraps = helper.absolutePos(BLOCK.above(2));
		helper.assertTrue(!state(helper, BLOCK.above(2)).isFlammable(level, scraps, Direction.UP), "a little plank is not a wooden block");
		helper.assertTrue(!state(helper, BLOCK.above(2)).isRedstoneConductor(level, scraps), "and carries no power");
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void fireTakesDugWoolButLeavesLittleStone(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		dig(helper, BLOCK, Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState(), 1);
		edit(helper, BLOCK, editor -> editor.set(0, Pixel.built(Blocks.COBBLESTONE.defaultBlockState())));
		BlockPos above = helper.absolutePos(BLOCK.above());
		// The test world keeps fire from spreading. Nothing else runs while this does.
		int before = level.getGameRules().get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER);
		level.getGameRules().set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, level.getServer());
		for (int i = 0; i < 1000 && state(helper, BLOCK).getBlock() instanceof PixelBlock; i++) {
			level.setBlock(above, Blocks.FIRE.defaultBlockState(), Block.UPDATE_CLIENTS);
			level.getBlockState(above).tick(level, above, level.getRandom());
		}
		level.getGameRules().set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, before, level.getServer());
		helper.assertTrue(!(state(helper, BLOCK).getBlock() instanceof PixelBlock), "the wool should have burnt");
		helper.assertValueEqual(lying(helper, Items.COBBLESTONE), 1, "little stone left behind");
		helper.setBlock(BLOCK, Blocks.AIR);
		helper.setBlock(BLOCK.above(), Blocks.AIR);
		helper.succeed();
	}

	@GameTest(structure = EMPTY)
	public static void dugStoneStillCarriesPower(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.STONE);
		edit(helper, BLOCK, editor -> editor.set(PixelGrid.index(8, 15, 8), Pixel.AIR));
		helper.setBlock(BLOCK.east(), Blocks.REDSTONE_LAMP);
		helper.setBlock(BLOCK.west(), Blocks.LEVER.defaultBlockState()
			.setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.WEST));
		helper.pullLever(BLOCK.west());
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(state(helper, BLOCK.east()).getValue(RedstoneLampBlock.LIT), "the lamp behind the stone should be lit");
			edit(helper, BLOCK, editor -> {
				for (int i = 0; i < PixelGrid.index(0, 9, 0); i++) {
					editor.set(i, Pixel.AIR);
				}
			});
			helper.assertTrue(!state(helper, BLOCK).isRedstoneConductor(helper.getLevel(), helper.absolutePos(BLOCK)), "most of it is gone");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void mobsStillAppearOnDugGround(GameTestHelper helper) {
		helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
		edit(helper, BLOCK, editor -> editor.set(PixelGrid.index(8, 15, 8), Pixel.AIR));
		helper.runAfterDelay(5, () -> {
			ServerLevel level = helper.getLevel();
			BlockPos pos = helper.absolutePos(BLOCK);
			helper.assertTrue(level.getBlockState(pos).isValidSpawn(level, pos, EntityTypes.ZOMBIE), "monsters");
			helper.assertTrue(Animal.checkAnimalSpawnRules(EntityTypes.COW, level, EntitySpawnReason.NATURAL, pos.above(), level.getRandom()), "animals");

			// Most of the top gone, and then most of the rest.
			edit(helper, BLOCK, editor -> {
				for (int i = PixelGrid.index(0, 15, 0); i < PixelGrid.index(0, 15, 9); i++) {
					editor.set(i, Pixel.AIR);
				}
			});
			helper.assertTrue(!level.getBlockState(pos).isValidSpawn(level, pos, EntityTypes.ZOMBIE), "nothing to stand on");
			helper.assertTrue(!Animal.checkAnimalSpawnRules(EntityTypes.COW, level, EntitySpawnReason.NATURAL, pos.above(), level.getRandom()), "nor for animals");
			helper.setBlock(BLOCK, Blocks.GRASS_BLOCK);
			edit(helper, BLOCK, editor -> {
				for (int i = 0; i < PixelGrid.index(0, 10, 0); i++) {
					editor.set(i, Pixel.AIR);
				}
			});
			helper.assertTrue(!level.getBlockState(pos).isValidSpawn(level, pos, EntityTypes.ZOMBIE), "most of it is gone");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void dugSandStillFalls(GameTestHelper helper) {
		BlockPos high = BLOCK.above(2);
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK.above(), Blocks.STONE);
		dig(helper, high, Blocks.SAND.defaultBlockState(), 100);
		// A little dispenser in it keeps what it holds on the way down.
		int corner = PixelGrid.index(0, 15, 0);
		edit(helper, high, editor -> editor.set(corner, Pixel.built(Blocks.DISPENSER.defaultBlockState())));
		PixelBlockEntity before = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(high));
		before.container(corner).setItem(0, new ItemStack(Items.DIAMOND, 3));
		PixelGrid grid = before.grid();
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(state(helper, high).getBlock() instanceof PixelBlock, "it is still held up");
			helper.setBlock(BLOCK.above(), Blocks.AIR);
		});
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(state(helper, high).isAir(), "it should have fallen");
			helper.assertTrue(helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK)) instanceof PixelBlockEntity, "and landed as pixels");
			PixelBlockEntity after = (PixelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(BLOCK));
			helper.assertValueEqual(after.grid().save(), grid.save(), "holes and all");
			helper.assertValueEqual(after.container(corner).getItem(0).getCount(), 3, "diamonds in the little dispenser");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void dugSandBreaksOnATorch(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.TORCH);
		dig(helper, BLOCK.above(2), Blocks.SAND.defaultBlockState(), 100);
		helper.runAfterDelay(60, () -> {
			helper.assertBlockPresent(Blocks.TORCH, BLOCK);
			helper.assertTrue(state(helper, BLOCK.above(2)).isAir(), "it should have fallen");
			long dug = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BLOCK)).inflate(3.0)).stream()
				.filter(item -> item.getItem().is(DugBlock.ITEM.get())).count();
			helper.assertValueEqual(dug, 1L, "the dug sand as an item");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void dugLeavesKeepTheTreeTogether(GameTestHelper helper) {
		BlockPos end = BLOCK.east();
		helper.setBlock(end, Blocks.OAK_LEAVES);
		helper.setBlock(BLOCK.west(), Blocks.OAK_LOG);
		dig(helper, BLOCK, Blocks.OAK_LEAVES.defaultBlockState(), 5);
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(state(helper, end).getValue(LeavesBlock.DISTANCE), 2, "distance past the dug leaves");
			state(helper, BLOCK).randomTick(helper.getLevel(), helper.absolutePos(BLOCK), helper.getLevel().getRandom());
			helper.assertTrue(state(helper, BLOCK).getBlock() instanceof PixelBlock, "leaves on a tree stay");
			helper.setBlock(BLOCK.west(), Blocks.AIR);
		});
		helper.runAfterDelay(80, () -> {
			BlockState far = state(helper, end);
			helper.assertTrue(far.isAir() || far.getValue(LeavesBlock.DISTANCE) == 7, "without a log the leaves know");
			if (state(helper, BLOCK).getBlock() instanceof PixelBlock) {
				state(helper, BLOCK).randomTick(helper.getLevel(), helper.absolutePos(BLOCK), helper.getLevel().getRandom());
			}
			helper.assertTrue(state(helper, BLOCK).isAir(), "the dug leaves should wither too");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY)
	public static void dugPlacedLeavesNeverWither(GameTestHelper helper) {
		dig(helper, BLOCK, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 5);
		helper.runAfterDelay(10, () -> {
			state(helper, BLOCK).randomTick(helper.getLevel(), helper.absolutePos(BLOCK), helper.getLevel().getRandom());
			helper.assertTrue(state(helper, BLOCK).getBlock() instanceof PixelBlock, "placed leaves stay");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY, maxTicks = 200)
	public static void littleThingsComeOffWithWhatHeldThem(GameTestHelper helper) {
		helper.setBlock(BLOCK.below(), Blocks.STONE);
		helper.setBlock(BLOCK.west(), Blocks.STONE);
		helper.setBlock(BLOCK, Blocks.AIR);
		int standing = PixelGrid.index(8, 0, 8);
		int hanging = PixelGrid.index(0, 8, 8);
		edit(helper, BLOCK, editor -> {
			editor.set(standing, Pixel.built(Blocks.TORCH.defaultBlockState()));
			editor.set(hanging, Pixel.built(Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST)));
		});
		helper.runAfterDelay(5, () -> helper.setBlock(BLOCK.below(), Blocks.COBBLESTONE));
		helper.runAfterDelay(15, () -> {
			helper.assertValueEqual(Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK)).count(), 2, "both still held");
			helper.setBlock(BLOCK.below(), Blocks.AIR);
		});
		helper.runAfterDelay(25, () -> {
			PixelGrid grid = Pixels.read(helper.getLevel(), helper.absolutePos(BLOCK));
			helper.assertTrue(!grid.isFilled(standing) && grid.isFilled(hanging), "only the standing torch comes off");
			helper.assertValueEqual(lying(helper, Items.TORCH), 1, "tiny torches");
			helper.setBlock(BLOCK.west(), Blocks.AIR);
		});
		helper.runAfterDelay(35, () -> {
			helper.assertTrue(state(helper, BLOCK).isAir(), "nothing is left");
			helper.assertValueEqual(lying(helper, Items.TORCH), 2, "tiny torches");
			helper.succeed();
		});
	}
}
