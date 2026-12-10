package shrinkbeyond.giant;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the sun and the moon are made of once someone puts them down in the world: a ball of these, as big as the sun
 * and the moon are. Breaking any one of them takes the whole ball down again.
 */
public class SkyBlock extends Block {
	private static final int SUN_RADIUS = 48;
	private static final int MOON_RADIUS = 28;
	/** No ball has more blocks than this. Whatever else touches it is not part of it. */
	private static final int MOST = 60000;
	/** Tells nobody next to them, which would take a moment for this many. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private final boolean sun;

	public SkyBlock(boolean sun, Properties properties) {
		super(properties);
		this.sun = sun;
	}

	/** How many blocks from its middle the sun or the moon reaches. */
	public static int radius(boolean sun) {
		return sun ? SUN_RADIUS : MOON_RADIUS;
	}

	/** Puts a hollow ball of these around a spot, wherever there is nothing in the way. Returns how many blocks it took. */
	public int build(ServerLevel level, BlockPos middle, int radius) {
		int built = 0;
		double outside = (radius + 0.5) * (radius + 0.5);
		double inside = (radius - 0.9) * (radius - 0.9);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -radius; x <= radius; x++) {
			for (int y = -radius; y <= radius; y++) {
				for (int z = -radius; z <= radius; z++) {
					double distance = x * x + y * y + z * z;
					pos.set(middle.getX() + x, middle.getY() + y, middle.getZ() + z);
					if (distance > outside || distance < inside || level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).canBeReplaced()) {
						continue;
					}
					level.setBlock(pos, this.defaultBlockState(), QUIETLY);
					built++;
				}
			}
		}
		return built;
	}

	/** Whoever breaks a piece gets all of it back, as the one thing it is. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (level instanceof ServerLevel server) {
			takeDown(server, pos);
			Block.popResource(level, pos, new ItemStack(this));
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Removes every block of the ball this one is part of, apart from this one. */
	private void takeDown(ServerLevel level, BlockPos start) {
		Set<BlockPos> found = new HashSet<>();
		Queue<BlockPos> next = new ArrayDeque<>();
		found.add(start);
		next.add(start);
		while (!next.isEmpty() && found.size() < MOST) {
			BlockPos from = next.poll();
			for (BlockPos pos : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
				if (!found.contains(pos) && level.getBlockState(pos).is(this)) {
					BlockPos part = pos.immutable();
					found.add(part);
					next.add(part);
				}
			}
		}
		for (BlockPos pos : found) {
			if (!pos.equals(start)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			}
		}
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		// A whole ball of them would be nothing but sparks otherwise.
		if (random.nextInt(12) != 0) {
			return;
		}
		double x = (random.nextDouble() - 0.5) * 1.8;
		double y = (random.nextDouble() - 0.5) * 1.8;
		double z = (random.nextDouble() - 0.5) * 1.8;
		level.addParticle(
			this.sun ? ParticleTypes.FLAME : ParticleTypes.END_ROD,
			pos.getX() + 0.5 + x, pos.getY() + 0.5 + y, pos.getZ() + 0.5 + z,
			x * 0.02, y * 0.02, z * 0.02
		);
	}
}
