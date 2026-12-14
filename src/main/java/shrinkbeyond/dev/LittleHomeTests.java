package shrinkbeyond.dev;

import static shrinkbeyond.dev.Testing.EMPTY;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.gametest.GameTestNamespace;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.home.LittleHomes;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.wild.TinyMonsters;

/** The homes that somebody tiny left behind. */
@GameTestNamespace(ShrinkBeyond.ID)
public class LittleHomeTests {
	private static final BlockPos SPOT = new BlockPos(2, 2, 2);

	private static void ground(GameTestHelper helper, LittleHomes.Kind kind) {
		for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 4, 4)) {
			helper.setBlock(pos, pos.getY() == 1 ? Blocks.GRASS_BLOCK : Blocks.AIR);
		}
		Block block = switch (kind) {
			case TREE -> Blocks.BIRCH_LOG;
			case CAMP -> Blocks.AIR;
			default -> Blocks.COBBLESTONE;
		};
		for (int y = 2; y < (kind == LittleHomes.Kind.BED ? 3 : 5); y++) {
			helper.setBlock(new BlockPos(2, y, 2), block);
		}
		if (kind == LittleHomes.Kind.BED) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				helper.setBlock(SPOT.relative(side), Blocks.COBBLESTONE);
			}
		}
	}

	private static boolean build(GameTestHelper helper, LittleHomes.Kind kind, Direction front, int seed, boolean abandoned) {
		ground(helper, kind);
		return LittleHomes.build(
			helper.getLevel(), RandomSource.create(seed * 7919L), new LittleHomes.Place(helper.absolutePos(SPOT), front), kind, abandoned
		);
	}

	private static PixelGrid grid(GameTestHelper helper) {
		return helper.getBlockEntity(SPOT, PixelBlockEntity.class).grid();
	}

	private static long count(PixelGrid grid, Class<?> kind) {
		long found = 0;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (kind.isInstance(grid.get(i).getBlock())) {
				found++;
			}
		}
		return found;
	}

	private static int loot(GameTestHelper helper) {
		PixelBlockEntity home = helper.getBlockEntity(SPOT, PixelBlockEntity.class);
		int stacks = 0;
		int chests = 0;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (home.grid().get(i).getBlock() instanceof ChestBlock) {
				chests++;
				LittleContainer container = home.container(i);
				for (int slot = 0; slot < container.getContainerSize(); slot++) {
					if (!container.getItem(slot).isEmpty()) {
						helper.assertTrue(TinyItem.isTiny(container.getItem(slot)), "normal loot, " + container.getItem(slot));
						stacks++;
					}
				}
			}
		}
		helper.assertTrue(chests == 1, "one chest, not " + chests);
		return stacks;
	}

	@GameTest(structure = EMPTY)
	public static void everyHomeHoldsTogether(GameTestHelper helper) {
		for (LittleHomes.Kind kind : LittleHomes.Kind.values()) {
			for (int seed = 0; seed < 48; seed++) {
				Direction front = Direction.from2DDataValue(seed);
				String name = kind + " " + front + " " + seed;
				helper.assertTrue(build(helper, kind, front, seed, false), name + " should fit");
				PixelGrid grid = grid(helper);
				helper.assertTrue(loot(helper) >= 5, name + " has loot, " + loot(helper));
				long beds = count(grid, AbstractBedBlock.class);
				helper.assertTrue(beds >= 2 && beds % 2 == 0, name + " beds " + beds);
				helper.assertTrue(grid.light() > 5, name + " is lit");
				boolean garden = helper.getBlockState(SPOT.relative(front)).getBlock() instanceof PixelBlock;
				helper.assertTrue(
					kind == LittleHomes.Kind.TREE || kind == LittleHomes.Kind.OUTSIDE ? garden && count(grid, DoorBlock.class) == 2 : kind == LittleHomes.Kind.CAMP || !garden,
					name + " garden " + garden + " door " + count(grid, DoorBlock.class)
				);
				// There is nothing to see of a room from any side but the front, or from above when it is under a bed.
				for (Direction side : Direction.values()) {
					if (kind != LittleHomes.Kind.CAMP && side != (kind == LittleHomes.Kind.BED ? Direction.UP : front) && side != Direction.DOWN) {
						helper.assertTrue(grid.isSideSolid(side), name + " is open to the " + side);
					}
				}
				for (int i = 0; i < PixelGrid.VOLUME; i++) {
					Pixel pixel = grid.pixel(i);
					helper.assertTrue(!pixel.isBuilt() || Pixels.canBuildWith(pixel.state()), name + " has what nobody could build, " + pixel.state());
				}
			}
		}
		helper.succeed();
	}

	/** Goes everywhere someone tiny can get to on foot, from in front of the home. */
	@GameTest(structure = EMPTY)
	public static void everyChestAndBedCanBeReached(GameTestHelper helper) {
		for (LittleHomes.Kind kind : LittleHomes.Kind.values()) {
			for (int seed = 0; seed < 48; seed++) {
				Direction front = Direction.from2DDataValue(seed);
				build(helper, kind, front, seed, false);
				PixelLevel level = new PixelLevel(helper.getLevel());
				BlockPos corner = helper.absolutePos(SPOT).multiply(16);
				BlockPos start = corner.offset(8, kind == LittleHomes.Kind.BED ? 16 : 0, 8).relative(front, kind == LittleHomes.Kind.TREE || kind == LittleHomes.Kind.OUTSIDE || kind == LittleHomes.Kind.CAMP ? 25 : 9);
				Set<BlockPos> reached = walk(level, start);
				for (BlockPos at : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) {
					Block block = level.getBlockState(at).getBlock();
					if (block instanceof ChestBlock || block instanceof AbstractBedBlock) {
						helper.assertTrue(
							reached.stream().anyMatch(spot -> spot.distSqr(at) <= 4.0), kind + " " + front + " " + seed + ": no way to the " + block + " at " + at.subtract(corner)
						);
					}
				}
			}
		}
		helper.succeed();
	}

	private static Set<BlockPos> walk(PixelLevel level, BlockPos start) {
		BlockPos from = start;
		while (!isOpen(level, from)) {
			from = from.above();
		}
		Set<BlockPos> reached = new HashSet<>(Set.of(from));
		Deque<BlockPos> next = new ArrayDeque<>(reached);
		while (!next.isEmpty()) {
			BlockPos at = next.poll();
			List<BlockPos> steps = new ArrayList<>();
			if (level.getBlockState(at).getBlock() instanceof LadderBlock && isOpen(level, at.above())) {
				steps.add(at.above());
			}
			if (isOpen(level, at.below())) {
				steps.add(at.below());
			}
			if (!isOpen(level, at.below()) || level.getBlockState(at).getBlock() instanceof LadderBlock || level.getBlockState(at.below()).getBlock() instanceof LadderBlock) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					BlockPos beside = at.relative(side);
					if (isOpen(level, beside)) {
						steps.add(beside);
					} else if (top(level, beside) <= 1.0 && isOpen(level, at.above()) && isOpen(level, at.above(2)) && isOpen(level, beside.above())) {
						steps.add(beside.above());
					}
				}
			}
			for (BlockPos step : steps) {
				// Two high, and not further than next to the home.
				if (isOpen(level, step.above()) && step.closerThan(start, 60) && reached.add(step)) {
					next.add(step);
				}
			}
		}
		return reached;
	}

	private static boolean isOpen(PixelLevel level, BlockPos at) {
		Block block = level.getBlockState(at).getBlock();
		return block instanceof DoorBlock || block instanceof LadderBlock || top(level, at) <= 0.1;
	}

	private static double top(PixelLevel level, BlockPos at) {
		VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
		return shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y);
	}

	@GameTest(structure = EMPTY)
	public static void someoneTinyWalksInByTheHole(GameTestHelper helper) {
		build(helper, LittleHomes.Kind.WALL, Direction.SOUTH, 1, false);
		ServerPlayer player = Testing.tiny(helper, new Vec3(2.0 + 8.5 / 16.0, 2, 3.2), Items.AIR);
		player.setYRot(180.0F);
		helper.startSequence()
			.thenExecuteFor(60, () -> {
				player.zza = 1.0F;
				player.doTick();
			})
			.thenExecute(() -> {
				Vec3 at = helper.relativeVec(player.position());
				helper.assertTrue(at.z < 2.0 + 13.0 / 16.0 && Math.abs(at.y - 2.0 - 1.0 / 16.0) < 0.07, "inside on the floor, " + at);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY, environment = "abandoned")
	public static void anAbandonedHomeHasSomeoneInIt(GameTestHelper helper) {
		for (LittleHomes.Kind kind : LittleHomes.Kind.values()) {
			for (int seed = 0; seed < 24; seed++) {
				String name = kind + " " + seed;
				helper.assertTrue(build(helper, kind, Direction.EAST, seed, true), name + " should fit");
				List<Spider> spiders = helper.getLevel().getEntitiesOfClass(Spider.class, new AABB(helper.absolutePos(SPOT)));
				helper.assertTrue(spiders.size() == 1 && TinyMonsters.isSpider(spiders.get(0)) && spiders.get(0).isPersistenceRequired(), name + " spiders " + spiders);
				helper.assertTrue(helper.getLevel().noCollision(spiders.get(0)), name + " stuck at " + helper.relativeVec(spiders.get(0).position()));
				helper.assertTrue(grid(helper).light() <= 1, name + " in the dark, " + grid(helper).light());
				helper.assertTrue(loot(helper) >= 8, name + " more to find");
				spiders.forEach(Entity::discard);
			}
		}
		helper.succeed();
	}
}
