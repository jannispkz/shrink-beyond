package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelGrid;

/**
 * Some blocks have holes that only someone tiny fits through. This is where such a block says what its shape is for
 * tiny players: what they bump into, look at and take apart. Everyone else keeps the normal shape.
 *
 * <p>A room is a block that is hollowed out. Its openings are really visible and it gets walls on the inside, drawn
 * wherever pixels of its normal outline were taken out. Gaps are for blocks that already look the part, like fences and
 * leaves, where only the shape changes. Blocks drawn by a block entity renderer, like chests and heads, are never
 * rooms: their models are not used.
 */
public final class TinyShapes {
	private record Rule(Predicate<BlockState> blocks, Function<BlockState, VoxelShape> shape, @Nullable Function<BlockState, BlockState> lining) {
	}

	private record Found(@Nullable VoxelShape shape, @Nullable BlockState lining, @Nullable PixelGrid pixels) {
		static final Found NOTHING = new Found(null, null, null);
	}

	private static final List<Rule> RULES = new ArrayList<>();
	private static final Map<BlockState, Found> FOUND = new ConcurrentHashMap<>();

	private TinyShapes() {
	}

	public static void register() {
		// Rules may pick their blocks by tag, and tags change with the world and its data packs.
		MinecraftForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> FOUND.clear());
	}

	/** Only the shape changes. The first rule that picks a block wins. */
	public static void gaps(Predicate<BlockState> blocks, Function<BlockState, VoxelShape> shape) {
		RULES.add(new Rule(blocks, shape, null));
	}

	/**
	 * A hollow block. Pick the blocks directly, not by tag, because models are made before tags are known. The lining
	 * is the block whose textures the inside walls show.
	 */
	public static void room(Predicate<BlockState> blocks, Function<BlockState, VoxelShape> shape, Function<BlockState, BlockState> lining) {
		RULES.add(new Rule(blocks, shape, lining));
	}

	/** A hollow block that looks the same inside as outside. */
	public static void room(Predicate<BlockState> blocks, Function<BlockState, VoxelShape> shape) {
		room(blocks, shape, Function.identity());
	}

	/** The shape for tiny players, or null when this block is the same for everyone. */
	@Nullable
	public static VoxelShape of(BlockState state) {
		return find(state).shape;
	}

	/** Like {@link #of(BlockState)}, with the holes dug into this very block and its lid taken into account. */
	@Nullable
	public static VoxelShape of(BlockState state, BlockGetter level, BlockPos pos) {
		VoxelShape dug = Fixtures.is(state) ? Fixtures.collision(level, pos, state) : null;
		if (dug != null) {
			return dug;
		}
		return Shells.isChanged(level, pos, state) ? Shells.shape(level, pos, state) : of(state);
	}

	/** The pixels of the tiny shape, or null when there is no tiny shape, nothing in it or nothing missing. */
	@Nullable
	public static PixelGrid pixels(BlockState state) {
		return find(state).pixels;
	}

	public static boolean isRoom(BlockState state) {
		return find(state).lining != null;
	}

	/** Whether a block's models need walls inside. Asked while models are made, so nothing is remembered. */
	public static boolean willBeRoom(BlockState state) {
		for (Rule rule : RULES) {
			if (rule.blocks.test(state)) {
				return rule.lining != null;
			}
		}
		return false;
	}

	/** What the inside walls of a block look like. */
	public static BlockState lining(BlockState state) {
		BlockState lining = find(state).lining;
		return lining == null ? state : lining;
	}

	/** Whether a room can be looked into from this side. */
	public static boolean opensOn(BlockState state, Direction side) {
		Found found = find(state);
		return found.lining != null && !Block.isFaceFull(found.shape, side);
	}

	private static Found find(BlockState state) {
		Found found = FOUND.get(state);
		if (found == null) {
			// Not computeIfAbsent: working out a shape may ask for the shape of this same block.
			found = Found.NOTHING;
			for (Rule rule : RULES) {
				if (rule.blocks.test(state)) {
					VoxelShape shape = rule.shape.apply(state).optimize();
					boolean normal = Block.isShapeFullBlock(shape)
						|| rule.lining == null && !Shapes.joinIsNotEmpty(shape, normal(state), BooleanOp.NOT_SAME);
					found = new Found(
						shape, rule.lining == null ? null : rule.lining.apply(state), shape.isEmpty() || normal ? null : PixelGrid.of(state, shape)
					);
					break;
				}
			}
			FOUND.put(state, found);
		}
		return found;
	}

	/** A full block with these parts taken out. Leave at least a pixel of wall wherever there is no opening, floor included. */
	public static VoxelShape carve(VoxelShape... holes) {
		VoxelShape shape = Shapes.block();
		for (VoxelShape hole : holes) {
			shape = Shapes.join(shape, hole, BooleanOp.ONLY_FIRST);
		}
		return shape.optimize();
	}

	/** A box in pixels, from 0 to 16. */
	public static VoxelShape box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		return Block.box(minX, minY, minZ, maxX, maxY, maxZ);
	}

	/** Turns a shape drawn with its front to the north so the front faces another way. */
	public static VoxelShape turn(VoxelShape north, Direction front) {
		VoxelShape[] turned = {Shapes.empty()};
		north.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
			VoxelShape box = switch (front) {
				case NORTH -> Shapes.box(x1, y1, z1, x2, y2, z2);
				case SOUTH -> Shapes.box(1 - x2, y1, 1 - z2, 1 - x1, y2, 1 - z1);
				case EAST -> Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2);
				case WEST -> Shapes.box(z1, y1, 1 - x2, z2, y2, 1 - x1);
				case UP -> Shapes.box(x1, 1 - z2, y1, x2, 1 - z1, y2);
				case DOWN -> Shapes.box(x1, z1, 1 - y2, x2, z2, 1 - y1);
			};
			turned[0] = Shapes.joinUnoptimized(turned[0], box, BooleanOp.OR);
		});
		return turned[0].optimize();
	}

	/** The normal shape of a block, for rules that only add or take away a little. */
	public static VoxelShape normal(BlockState state) {
		return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}
}
