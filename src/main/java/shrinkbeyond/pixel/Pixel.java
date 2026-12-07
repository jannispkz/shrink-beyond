package shrinkbeyond.pixel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One pixel of a block. Natural ones are a piece of the block they belong to. Built ones were placed by tiny players,
 * and each of them is a whole little block of its own. There is only one of each, so they can be compared directly.
 */
public final class Pixel {
	private static final Map<BlockState, Pixel> NATURAL = new ConcurrentHashMap<>();
	private static final Map<BlockState, Pixel> BUILT = new ConcurrentHashMap<>();
	public static final Pixel AIR = natural(Blocks.AIR.defaultBlockState());

	private final BlockState state;
	private final boolean built;
	private final VoxelShape shape;
	private final VoxelShape collision;
	private final boolean whole;

	private Pixel(BlockState state, boolean built) {
		this.state = state;
		this.built = built;
		VoxelShape whole = state.isAir() ? Shapes.empty() : Shapes.block();
		this.shape = built ? state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) : whole;
		this.collision = built ? state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) : whole;
		this.whole = !state.isAir() && Block.isShapeFullBlock(this.shape) && Block.isShapeFullBlock(this.collision);
	}

	public static Pixel natural(BlockState state) {
		return NATURAL.computeIfAbsent(state, key -> new Pixel(key, false));
	}

	public static Pixel built(BlockState state) {
		return state.isAir() ? AIR : BUILT.computeIfAbsent(state, key -> new Pixel(key, true));
	}

	public BlockState state() {
		return this.state;
	}

	public boolean isBuilt() {
		return this.built;
	}

	public boolean isAir() {
		return this.state.isAir();
	}

	/** Whether it fills its whole cube, unlike stairs or a torch. */
	public boolean isWhole() {
		return this.whole;
	}

	/** Whether nothing can be seen through it. */
	public boolean hidesOthers() {
		return this.whole && this.state.canOcclude();
	}

	/** What you can look at, as if it was a block of its own. */
	public VoxelShape shape() {
		return this.shape;
	}

	/** What you bump into, as if it was a block of its own. */
	public VoxelShape collision() {
		return this.collision;
	}
}
