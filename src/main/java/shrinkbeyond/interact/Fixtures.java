package shrinkbeyond.interact;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.BigCampfire;

/**
 * Levers, buttons, pressure plates, doors, trapdoors, fence gates, rails, cauldrons, campfires and flower pots as pixels. Tiny players
 * dig into them while they stay what they are and keep working, until the part that does the work is gone. A cauldron
 * lets out whatever is above a hole through it, a campfire goes out without its embers, and a plant falls out of a pot
 * without soil.
 *
 * <p>Which pixels are gone is kept for the block turned one standard way and switched off, so that holes move along when
 * a door swings or a lever flips. {@link Holes} keeps them.
 */
public final class Fixtures {
	/** Metal, wood, redstone and stone of the rails, the way their textures have them. Rows run from north to south. */
	private static final String PLAIN = "..MM........MM..";
	private static final String SLEEPER = ".wMMwwwwwwwwMMw.";
	private static final String[] RAIL = {
		PLAIN, SLEEPER, SLEEPER, PLAIN, PLAIN, SLEEPER, SLEEPER, PLAIN, PLAIN, SLEEPER, SLEEPER, PLAIN, PLAIN, SLEEPER, SLEEPER, PLAIN
	};
	private static final String[] CORNER = {
		"................",
		"...........ww...",
		"...........wMMMM",
		"..........MMMMMM",
		"........MMMMww..",
		".....wwMMM..ww..",
		".....wMM....ww..",
		".....MMww....ww.",
		"....MM.www...ww.",
		"....MM..www..ww.",
		"...MM....www..ww",
		".wwMM.....www.ww",
		".wMMwww....wwwMM",
		"..MMwwwwww..wMMM",
		"..MM...wwwwwMMww",
		"..MM......wwMMw.",
	};
	private static final String[] POWERED = rows("..MMM......MMM..", "..MMM..RR..MMM..", ".wMMMRwwwwRMMMw.");
	private static final String[] ACTIVATOR = rows("..MM........MM..", "..MM...RR...MM..", ".wMMRRwwwwRRMMw.");
	private static final String[] DETECTOR = {
		PLAIN, SLEEPER, SLEEPER, PLAIN, PLAIN,
		".wMMwRRRRRRwMMw.", ".wMMwRSSSSRwMMw.", "..MM.RSSSSR.MM..", "..MM.RSSSSR.MM..", ".wMMwRSSSSRwMMw.", ".wMMwRRRRRRwMMw.",
		PLAIN, PLAIN, SLEEPER, SLEEPER, PLAIN
	};

	/**
	 * The block turned the standard way.
	 *
	 * @param looks what each pixel is made of, or null where there is nothing
	 * @param working the pixels that do the work, such as the handle of a lever
	 * @param hinge what it hangs from, and for a gate also the other side
	 */
	private record Parts(BlockState[] looks, BitSet working, BitSet hinge, BitSet otherHinge) {
	}

	/** One way the block can be turned or switched: what it looks like whole, and which standard pixel is where. */
	private record Layout(PixelGrid whole, int[] standard) {
	}

	private static final Map<BlockState, Parts> PARTS = new ConcurrentHashMap<>();
	private static final Map<BlockState, Layout> LAYOUTS = new ConcurrentHashMap<>();

	private Fixtures() {
	}

	private static String[] rows(String ends, String between, String sleeper) {
		String[] rows = new String[16];
		for (int z = 0; z < 16; z++) {
			rows[z] = z == 0 || z == 15 ? ends : z % 4 == 1 || z % 4 == 2 ? sleeper : between;
		}
		return rows;
	}

	public static boolean is(BlockState state) {
		Block block = state.getBlock();
		return block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof BasePressurePlateBlock || block instanceof DoorBlock
			|| block instanceof TrapDoorBlock || block instanceof FenceGateBlock || block instanceof BaseRailBlock || block instanceof AbstractCauldronBlock
			|| block instanceof CampfireBlock || block instanceof FlowerPotBlock;
	}

	/** What is left of it. */
	public static PixelGrid pixels(BlockGetter level, BlockPos pos, BlockState state) {
		Holes.Dug dug = Holes.at(level, pos, state);
		return dug == null ? whole(state) : dug.left().computeIfAbsent(state, key -> without(key, dug.pixels()));
	}

	/** All of it, as if nothing was ever dug. */
	public static PixelGrid whole(BlockState state) {
		return layout(state).whole;
	}

	private static PixelGrid without(BlockState state, BitSet dug) {
		Layout layout = layout(state);
		PixelGrid.Editor editor = layout.whole.edit();
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (layout.standard[i] >= 0 && dug.get(layout.standard[i])) {
				editor.set(i, air);
			}
		}
		return editor.build();
	}

	/**
	 * What a tiny player bumps into when it has holes, or null to leave it as it is. Rails and open gates are walked
	 * through, holes or not.
	 */
	@Nullable
	static VoxelShape collision(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BaseRailBlock || state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.OPEN)
			|| Holes.at(level, pos, state) == null) {
			return null;
		}
		return pixels(level, pos, state).collision();
	}

	/**
	 * Takes the pixels of this region out.
	 *
	 * @return what each of the ones that were there is made of
	 */
	public static List<BlockState> dig(ServerLevel level, PixelRegion region, @Nullable Entity digger) {
		BlockPos pos = region.pos();
		BlockState state = level.getBlockState(pos);
		Layout layout = layout(state);
		PixelGrid left = pixels(level, pos, state);
		BitSet dug = holes(level, pos, state);
		BitSet taken = new BitSet();
		List<BlockState> gone = new ArrayList<>();
		region.forEach(index -> {
			if (left.isFilled(index)) {
				taken.set(layout.standard[index]);
				gone.add(left.get(index));
			}
		});
		if (gone.isEmpty()) {
			return gone;
		}
		dug.or(taken);
		Holes.set(level, pos, state.getBlock(), dug);

		if (state.getBlock() instanceof FlowerPotBlock) {
			dropPlant(level, pos, state);
		}

		Parts parts = parts(state);
		boolean cutHinge = taken.intersects(parts.hinge) || taken.intersects(parts.otherHinge);
		boolean empty = pixels(level, pos, state).count() == 0;
		if (state.getBlock() instanceof DoorBlock) {
			// A door hangs from both of its halves, and falls as one.
			BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
			if (empty || cutHinge && isUnhinged(level, lower) && isUnhinged(level, lower.above())) {
				level.destroyBlock(lower, true, digger);
			}
		} else if (state.getBlock() instanceof FenceGateBlock || state.getBlock() instanceof TrapDoorBlock) {
			if (cutHinge && isUnhinged(level, pos)) {
				level.destroyBlock(pos, true, digger);
			}
		} else if (empty) {
			level.removeBlock(pos, false);
		} else {
			update(level, pos, state);
		}
		return gone;
	}

	/** Without any soil left, a plant falls out of its pot. */
	private static void dropPlant(ServerLevel level, BlockPos pos, BlockState state) {
		Block plant = ((FlowerPotBlock) state.getBlock()).getPotted();
		if (plant != Blocks.AIR && isDead(level, pos, state)) {
			level.setBlockAndUpdate(pos, Blocks.FLOWER_POT.defaultBlockState());
			Block.popResource(level, pos, new ItemStack(plant));
		}
	}

	/** Puts pixels that were dug out back. */
	public static void mend(ServerLevel level, BlockPos pos, List<Integer> indices) {
		BlockState state = level.getBlockState(pos);
		Layout layout = layout(state);
		BitSet dug = holes(level, pos, state);
		indices.forEach(index -> dug.clear(layout.standard[index]));
		Holes.set(level, pos, state.getBlock(), dug);
		update(level, pos, state);
	}

	/** The pixels of this region that were dug out, with what they were made of. */
	public static Map<Integer, BlockState> missing(BlockGetter level, PixelRegion region) {
		BlockState state = level.getBlockState(region.pos());
		PixelGrid whole = whole(state);
		PixelGrid left = pixels(level, region.pos(), state);
		Map<Integer, BlockState> missing = new LinkedHashMap<>();
		region.forEach(index -> {
			if (whole.isFilled(index) && !left.isFilled(index)) {
				missing.put(index, whole.get(index));
			}
		});
		return missing;
	}

	/**
	 * For a pixel of the stick of a lever, the column and row of its colour on the texture of the stick, or null for
	 * everything else.
	 */
	@Nullable
	public static int[] onStick(BlockState state, int index) {
		int at = state.getBlock() instanceof LeverBlock ? layout(state).standard[index] : -1;
		if (at < 0 || !parts(state).working.get(at)) {
			return null;
		}
		// The stick leans, so how far along it a pixel is goes both up and south. Its texture ends five rows from the top.
		double along = ((at >> 8) - 0.5 + (at >> 4 & 15) - 7.5) * Math.sqrt(0.5);
		return new int[] {at & 15, Math.max(6, 15 - (int) along)};
	}

	/** A copy of the holes, turned the standard way. */
	private static BitSet holes(ServerLevel level, BlockPos pos, BlockState state) {
		Holes.Dug dug = Holes.at(level, pos, state);
		return dug == null ? new BitSet() : (BitSet) dug.pixels().clone();
	}

	/**
	 * Lets what is in a cauldron run out through its holes for one tick. The level drops a step at a time, down to the
	 * lowest hole that goes right through.
	 *
	 * @param ticks how long it has been running out
	 * @return how long it has been now, or -1 when nothing runs out
	 */
	static int pour(ServerLevel level, BlockPos pos, int ticks) {
		BlockState state = level.getBlockState(pos);
		Holes.Dug dug = Holes.at(level, pos, state);
		if (dug == null || !(state.getBlock() instanceof AbstractCauldronBlock) || state.is(Blocks.CAULDRON)) {
			return -1;
		}
		boolean layered = state.hasProperty(LayeredCauldronBlock.LEVEL);
		// Lava only comes full or not at all.
		int full = layered ? state.getValue(LayeredCauldronBlock.LEVEL) : 3;
		// Its surface is this many pixels up.
		List<Vec3i> ways = waysOut(parts(state), dug.pixels(), 6 + 3 * full);
		if (ways.isEmpty()) {
			return -1;
		}
		boolean lava = state.is(Blocks.LAVA_CAULDRON);
		boolean snow = state.is(Blocks.POWDER_SNOW_CAULDRON);
		if (ticks == 0) {
			SoundEvent sound = lava ? SoundEvents.BUCKET_EMPTY_LAVA : snow ? SoundEvents.BUCKET_EMPTY_POWDER_SNOW.value() : SoundEvents.BUCKET_EMPTY;
			level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
		ParticleOptions drop = lava ? ParticleTypes.FALLING_LAVA : snow ? ParticleTypes.SNOWFLAKE : ParticleTypes.FALLING_WATER;
		for (int i = Math.min(4, ways.size()); i > 0; i--) {
			Vec3i way = ways.get(level.getRandom().nextInt(ways.size()));
			level.sendParticles(drop, pos.getX() + (way.getX() + 0.5) / 16, pos.getY() + (way.getY() + 0.5) / 16, pos.getZ() + (way.getZ() + 0.5) / 16, 1, 0.01, 0.01, 0.01, 0.0);
		}
		// The bigger the way out, the faster.
		if (ticks < Math.max(10, 100 / ways.size())) {
			return ticks + 1;
		}
		level.setBlockAndUpdate(pos, layered && full > 1 ? state.setValue(LayeredCauldronBlock.LEVEL, full - 1) : Blocks.CAULDRON.defaultBlockState());
		return 1;
	}

	/** The pixels just outside a cauldron where something filled in up to this height gets out. */
	private static List<Vec3i> waysOut(Parts parts, BitSet dug, int surface) {
		List<Vec3i> ways = new ArrayList<>();
		Set<Vec3i> seen = new HashSet<>();
		Deque<Vec3i> next = new ArrayDeque<>();
		for (int y = 4; y < surface; y++) {
			for (int z = 2; z < 14; z++) {
				for (int x = 2; x < 14; x++) {
					next.add(new Vec3i(x, y, z));
				}
			}
		}
		while (!next.isEmpty()) {
			Vec3i at = next.poll();
			int x = at.getX();
			int y = at.getY();
			int z = at.getZ();
			if (y >= surface || !seen.add(at)) {
				continue;
			}
			if (x < 0 || x > 15 || y < 0 || z < 0 || z > 15) {
				ways.add(at);
				continue;
			}
			int index = PixelGrid.index(x, y, z);
			if (parts.looks[index] != null && !dug.get(index)) {
				continue;
			}
			// Open space that is not the basin is outside, like the room under the floor.
			if (parts.looks[index] == null && !(x >= 2 && x < 14 && y >= 4 && z >= 2 && z < 14)) {
				ways.add(at);
				continue;
			}
			for (Direction side : Direction.values()) {
				next.add(at.relative(side));
			}
		}
		return ways;
	}

	/** A campfire without embers, which nothing can light. Returns every other block as it is. */
	public static BlockState putOut(BlockGetter level, BlockPos pos, BlockState state) {
		return state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT) && isDead(level, pos, state)
			? state.setValue(CampfireBlock.LIT, false) : state;
	}

	/** Lets redstone notice that a working part is gone or back, and a fire that there is nothing left to burn. */
	public static void update(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BasePressurePlateBlock || state.getBlock() instanceof DetectorRailBlock) {
			level.scheduleTick(pos, state.getBlock(), 1);
		} else if (state.getBlock() instanceof PoweredRailBlock) {
			level.neighborChanged(pos, state.getBlock(), null);
		} else if (state.getBlock() instanceof CampfireBlock) {
			BlockState after = putOut(level, pos, state);
			if (after != state) {
				level.levelEvent(null, LevelEvent.SOUND_EXTINGUISH_FIRE, pos, 0);
				CampfireBlock.douse(null, level, pos, state);
				level.setBlockAndUpdate(pos, after);
			}
			BigCampfire.dropLoose(level, pos);
		}
	}

	/** Whether the part that does the work is gone: the handle, the knob, most of a plate, the redstone of a rail, or the soil in a pot. */
	public static boolean isDead(BlockGetter level, BlockPos pos, BlockState state) {
		Holes.Dug dug = Holes.at(level, pos, state);
		if (dug == null) {
			return false;
		}
		Parts parts = parts(state);
		if (state.getBlock() instanceof BasePressurePlateBlock) {
			return dug.pixels().cardinality() * 2 > whole(state).count();
		}
		return !parts.working.isEmpty() && contains(dug.pixels(), parts.working);
	}

	/** Whether these are all of the embers of a campfire. */
	public static boolean isBurntOut(BlockState campfire, BitSet dug) {
		return contains(dug, parts(campfire).working);
	}

	/** Whether a rail was cut through, so that no metal leads from one end to the other. */
	public static boolean hasGap(BlockGetter level, BlockPos pos, BlockState state) {
		Holes.Dug dug = state.getBlock() instanceof BaseRailBlock ? Holes.at(level, pos, state) : null;
		if (dug == null) {
			return false;
		}
		BlockState[] looks = parts(state).looks;
		boolean corner = isCorner(shape(state));
		BitSet reached = new BitSet();
		Deque<int[]> next = new ArrayDeque<>();
		// A straight rail goes from north to south, a corner from south to east.
		for (int x = 0; x < 16; x++) {
			next.add(new int[] {x, corner ? 15 : 0});
		}
		while (!next.isEmpty()) {
			int[] at = next.poll();
			int x = at[0];
			int z = at[1];
			if (x < 0 || x > 15 || z < 0 || z > 15) {
				continue;
			}
			int index = PixelGrid.index(x, 0, z);
			if (reached.get(index) || dug.pixels().get(index) || !isMetal(looks[index])) {
				continue;
			}
			if (corner ? x == 15 : z == 15) {
				return false;
			}
			reached.set(index);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					next.add(new int[] {x + dx, z + dz});
				}
			}
		}
		return true;
	}

	/** Whether nothing is left of what a door, trapdoor or gate hangs from. */
	private static boolean isUnhinged(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		Holes.Dug dug = Holes.at(level, pos, state);
		if (dug == null) {
			return false;
		}
		Parts parts = parts(state);
		return contains(dug.pixels(), parts.hinge) || !parts.otherHinge.isEmpty() && contains(dug.pixels(), parts.otherHinge);
	}

	private static boolean contains(BitSet all, BitSet some) {
		BitSet missing = (BitSet) some.clone();
		missing.andNot(all);
		return missing.isEmpty();
	}

	private static boolean isMetal(@Nullable BlockState look) {
		return look != null && (look.is(Blocks.IRON_BLOCK) || look.is(Blocks.GOLD_BLOCK));
	}

	// Geometry

	private static Parts parts(BlockState state) {
		return PARTS.computeIfAbsent(standard(state), Fixtures::makeParts);
	}

	private static Layout layout(BlockState state) {
		return LAYOUTS.computeIfAbsent(state, key -> {
			Parts parts = parts(key);
			PixelGrid.Editor editor = PixelGrid.EMPTY.edit();
			int[] standard = new int[PixelGrid.VOLUME];
			Arrays.fill(standard, -1);
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (parts.looks[i] != null) {
					int at = place(key, i & 15, i >> 8, i >> 4 & 15);
					if (at >= 0) {
						editor.set(at, parts.looks[i]);
						standard[at] = i;
					}
				}
			}
			return new Layout(editor.build(), standard);
		});
	}

	/** The same block turned the standard way and switched off. */
	private static BlockState standard(BlockState state) {
		Block block = state.getBlock();
		BlockState plain = block.defaultBlockState();
		if (block instanceof LeverBlock || block instanceof ButtonBlock) {
			return plain.setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
		}
		if (block instanceof DoorBlock) {
			return plain.setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.HALF, state.getValue(DoorBlock.HALF));
		}
		if (block instanceof TrapDoorBlock) {
			return plain.setValue(TrapDoorBlock.FACING, Direction.NORTH);
		}
		if (block instanceof FenceGateBlock) {
			return plain.setValue(FenceGateBlock.FACING, Direction.SOUTH);
		}
		if (block instanceof CampfireBlock) {
			return plain.setValue(CampfireBlock.FACING, Direction.SOUTH);
		}
		if (block instanceof BaseRailBlock rail) {
			return plain.setValue(rail.getShapeProperty(), isCorner(shape(state)) ? RailShape.SOUTH_EAST : RailShape.NORTH_SOUTH);
		}
		return plain;
	}

	private static Parts makeParts(BlockState state) {
		Block block = state.getBlock();
		Parts parts = new Parts(new BlockState[PixelGrid.VOLUME], new BitSet(), new BitSet(), new BitSet());
		if (block instanceof LeverBlock) {
			lever(parts);
		} else if (block instanceof ButtonBlock) {
			BlockState material = material(block);
			forBox(5, 0, 6, 11, 2, 10, (x, y, z) -> {
				parts.looks[PixelGrid.index(x, y, z)] = material;
				if (y == 1) {
					parts.working.set(PixelGrid.index(x, y, z));
				}
			});
		} else if (block instanceof BasePressurePlateBlock) {
			BlockState material = material(block);
			forBox(1, 0, 1, 15, 1, 15, (x, y, z) -> parts.looks[PixelGrid.index(x, y, z)] = material);
		} else if (block instanceof BaseRailBlock) {
			rail(state, parts);
		} else if (block instanceof AbstractCauldronBlock) {
			PixelGrid shape = PixelGrid.of(Blocks.CAULDRON.defaultBlockState(), TinyShapes.normal(Blocks.CAULDRON.defaultBlockState()));
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				if (shape.isFilled(i)) {
					parts.looks[i] = Blocks.CAULDRON.defaultBlockState();
				}
			}
		} else if (block instanceof CampfireBlock) {
			campfire(block, parts);
		} else if (block instanceof FlowerPotBlock) {
			pot(block, parts);
		} else {
			panel(state, parts);
		}
		return parts;
	}

	/** Two logs lying across two others, with the embers on the ground between them. */
	private static void campfire(Block block, Parts parts) {
		BlockState wood = Blocks.OAK_PLANKS.defaultBlockState();
		for (int from : new int[] {1, 11}) {
			forBox(from, 0, 0, from + 4, 4, 16, (x, y, z) -> parts.looks[PixelGrid.index(x, y, z)] = wood);
			forBox(0, 3, from, 16, 7, from + 4, (x, y, z) -> parts.looks[PixelGrid.index(x, y, z)] = wood);
		}
		BlockState embers = (block == Blocks.SOUL_CAMPFIRE ? Blocks.SOUL_SOIL : Blocks.COAL_BLOCK).defaultBlockState();
		forBox(5, 0, 0, 11, 1, 16, (x, y, z) -> {
			parts.looks[PixelGrid.index(x, y, z)] = embers;
			parts.working.set(PixelGrid.index(x, y, z));
		});
	}

	/** Soil with a rim around it. A cactus fills the pot, so there the soil goes all the way up. */
	private static void pot(Block block, Parts parts) {
		BlockState clay = Blocks.FLOWER_POT.defaultBlockState();
		forBox(5, 0, 5, 11, 6, 11, (x, y, z) -> {
			int index = PixelGrid.index(x, y, z);
			if (x == 5 || x == 10 || z == 5 || z == 10) {
				parts.looks[index] = clay;
			} else if (y < 4 || block == Blocks.POTTED_CACTUS) {
				parts.looks[index] = Blocks.DIRT.defaultBlockState();
				parts.working.set(index);
			}
		});
	}

	/** A cobblestone foot with a stick leaning south out of it, drawn like the model. */
	private static void lever(Parts parts) {
		double half = Math.sqrt(0.5);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			if (x >= 5 && x < 11 && y < 3 && z >= 4 && z < 12) {
				parts.looks[i] = Blocks.COBBLESTONE.defaultBlockState();
				continue;
			}
			// Turned back upright, the stick runs from 1 to 11 and is 2 thick.
			double along = (y + 0.5 - 1) * half + (z + 0.5 - 8) * half;
			double across = (z + 0.5 - 8) * half - (y + 0.5 - 1) * half;
			if (x >= 7 && x < 9 && along >= 0 && along <= 10 && Math.abs(across) <= 1) {
				parts.looks[i] = Blocks.OAK_PLANKS.defaultBlockState();
				parts.working.set(i);
			}
		}
	}

	private static void rail(BlockState state, Parts parts) {
		Block block = state.getBlock();
		String[] rows = block == Blocks.POWERED_RAIL ? POWERED : block == Blocks.ACTIVATOR_RAIL ? ACTIVATOR
			: block == Blocks.DETECTOR_RAIL ? DETECTOR : isCorner(shape(state)) ? CORNER : RAIL;
		BlockState metal = (block == Blocks.POWERED_RAIL ? Blocks.GOLD_BLOCK : Blocks.IRON_BLOCK).defaultBlockState();
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int index = PixelGrid.index(x, 0, z);
				parts.looks[index] = switch (rows[z].charAt(x)) {
					case 'M' -> metal;
					case 'w' -> Blocks.OAK_PLANKS.defaultBlockState();
					case 'R' -> Blocks.REDSTONE_BLOCK.defaultBlockState();
					case 'S' -> Blocks.STONE.defaultBlockState();
					default -> null;
				};
				if (rows[z].charAt(x) == 'R') {
					parts.working.set(index);
				}
			}
		}
	}

	/** Doors, trapdoors and gates, with the gaps they have from the start. */
	private static void panel(BlockState state, Parts parts) {
		PixelGrid holed = TinyShapes.pixels(state);
		VoxelShape normal = TinyShapes.normal(state);
		PixelGrid shape = holed != null ? holed : PixelGrid.of(state, normal);
		BlockState material = material(state.getBlock());
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (!shape.isFilled(i)) {
				continue;
			}
			parts.looks[i] = material;
			int x = i & 15;
			int z = i >> 4 & 15;
			if (state.getBlock() instanceof DoorBlock ? z == 0 : state.getBlock() instanceof TrapDoorBlock ? z == 15 : x < 2) {
				parts.hinge.set(i);
			} else if (state.getBlock() instanceof FenceGateBlock && x >= 14) {
				parts.otherHinge.set(i);
			}
		}
	}

	/** What a button, plate, door or gate is made of. */
	private static BlockState material(Block block) {
		String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
		if (name.startsWith("iron_") || name.equals("heavy_weighted_pressure_plate")) {
			return Blocks.IRON_BLOCK.defaultBlockState();
		}
		if (name.equals("light_weighted_pressure_plate")) {
			return Blocks.GOLD_BLOCK.defaultBlockState();
		}
		if (name.contains("copper")) {
			return Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState();
		}
		String kind = name.replaceAll("_(door|trapdoor|fence_gate|button|pressure_plate)$", "");
		return BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(kind + "_planks"))
			.or(() -> BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(kind)))
			.orElse(Blocks.OAK_PLANKS)
			.defaultBlockState();
	}

	/** Where a pixel of the standard block is when it is turned and switched like this, or -1 when it is out of sight. */
	private static int place(BlockState state, int x, int y, int z) {
		Block block = state.getBlock();
		if (block instanceof LeverBlock || block instanceof ButtonBlock) {
			boolean on = state.getValue(BlockStateProperties.POWERED);
			if (block instanceof ButtonBlock && on && y == 1) {
				return -1;
			}
			// Only the stick moves, the foot is the same both ways.
			if (block instanceof LeverBlock && on && parts(state).working.get(PixelGrid.index(x, y, z))) {
				z = 15 - z;
			}
			AttachFace face = state.getValue(BlockStateProperties.ATTACH_FACE);
			int[] at = face == AttachFace.CEILING ? new int[] {15 - x, 15 - y, z} : face == AttachFace.WALL ? new int[] {x, z, 15 - y} : new int[] {x, y, z};
			return turned(at[0], at[1], at[2], Direction.NORTH, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
		}
		if (block instanceof DoorBlock) {
			boolean right = state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
			Direction facing = state.getValue(DoorBlock.FACING);
			if (state.getValue(DoorBlock.OPEN)) {
				return turned(z, y, right ? 13 + x : 2 - x, Direction.EAST, facing);
			}
			return turned(x, y, right ? 15 - z : z, Direction.EAST, facing);
		}
		if (block instanceof TrapDoorBlock) {
			boolean top = state.getValue(TrapDoorBlock.HALF) == Half.TOP;
			Direction facing = state.getValue(TrapDoorBlock.FACING);
			if (state.getValue(TrapDoorBlock.OPEN)) {
				return turned(x, top ? z : 15 - z, 13 + y, Direction.NORTH, facing);
			}
			return turned(x, top ? 15 - y : y, z, Direction.NORTH, facing);
		}
		if (block instanceof FenceGateBlock) {
			// Each side swings around its own post.
			if (state.getValue(FenceGateBlock.OPEN) && x >= 2 && x < 14) {
				int across = x < 8 ? 8 - z : z + 7;
				z = x < 8 ? x + 7 : 22 - x;
				x = across;
			}
			return turned(x, state.getValue(FenceGateBlock.IN_WALL) ? y - 3 : y, z, Direction.SOUTH, state.getValue(FenceGateBlock.FACING));
		}
		if (block instanceof BaseRailBlock) {
			return switch (shape(state)) {
				case NORTH_SOUTH, SOUTH_EAST -> PixelGrid.index(x, y, z);
				case EAST_WEST, SOUTH_WEST -> PixelGrid.index(15 - z, y, x);
				case NORTH_WEST -> PixelGrid.index(15 - x, y, 15 - z);
				case NORTH_EAST -> PixelGrid.index(z, y, 15 - x);
				case ASCENDING_NORTH -> PixelGrid.index(x, 15 - z, z);
				case ASCENDING_SOUTH -> PixelGrid.index(x, z, z);
				case ASCENDING_EAST -> PixelGrid.index(15 - z, 15 - z, x);
				case ASCENDING_WEST -> PixelGrid.index(15 - z, z, x);
			};
		}
		if (block instanceof CampfireBlock) {
			return turned(x, y, z, Direction.SOUTH, state.getValue(CampfireBlock.FACING));
		}
		return PixelGrid.index(x, y, z);
	}

	/** Turns a pixel of a block that faces one way so that it faces another. */
	private static int turned(int x, int y, int z, Direction from, Direction to) {
		for (int turns = (to.get2DDataValue() - from.get2DDataValue() + 4) % 4; turns > 0; turns--) {
			int east = 15 - z;
			z = x;
			x = east;
		}
		return PixelGrid.index(x, y, z);
	}

	private static RailShape shape(BlockState state) {
		return state.getValue(((BaseRailBlock) state.getBlock()).getShapeProperty());
	}

	private static boolean isCorner(RailShape shape) {
		return shape == RailShape.SOUTH_EAST || shape == RailShape.SOUTH_WEST || shape == RailShape.NORTH_WEST || shape == RailShape.NORTH_EAST;
	}

	private interface At {
		void at(int x, int y, int z);
	}

	private static void forBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, At pixel) {
		for (int y = minY; y < maxY; y++) {
			for (int z = minZ; z < maxZ; z++) {
				for (int x = minX; x < maxX; x++) {
					pixel.at(x, y, z);
				}
			}
		}
	}
}
