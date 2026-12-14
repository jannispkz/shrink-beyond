package shrinkbeyond.giant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import shrinkbeyond.Sounds;
import shrinkbeyond.pixel.Pixels;

/**
 * Growing while dug into the ground, or with earth or ice overhead. Instead of being moved to a free spot, they stay
 * where they are and come up through it: it opens around them as they get bigger, wider towards the top so they can walk
 * out, and some of it flies. Where nothing else would do, like deep in a cave, what is right around them goes as well,
 * however hard it is.
 */
public final class Bursting {
	/** How much wider the hole gets for every block it goes up. */
	private static final double FLARE = 0.7;
	/** Ground this far above the new head is still thrown off. Anyone deeper than that is not coming up. */
	private static final int OVER_THE_HEAD = 4;
	private static final float TOO_HARD = 30.0F;
	private static final int THROWN_AT_ONCE = 8;
	/** How wide the shaft is that the very biggest push up to the sky, to each side. */
	private static final int SHAFT = 9;
	private static final SimplexNoise BUMPS = new SimplexNoise(new LegacyRandomSource(47L));

	private Bursting() {
	}

	/** Whether growing to this size right here means coming up out of the ground. */
	public static boolean isBuried(Player player, double to) {
		Level level = player.level();
		if (!player.mayBuild() || !Crushing.isAllowed(level)) {
			return false;
		}
		double grown = Math.min(to, GiantSize.HUGE);
		AABB body = body(player, to);
		// With room for the new size anyway, there is nothing to burst.
		if (Crushing.hasRoom(player, body, true) || !canGiveWay(player, body)) {
			return false;
		}

		int floor = Mth.floor(player.getY() + 0.01);
		int tall = Mth.ceil(1.8 * grown);
		int reach = Mth.ceil(0.3 * grown) + 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				pos.set(player.getBlockX() + x, 0, player.getBlockZ() + z);
				for (int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1; y > floor + tall + OVER_THE_HEAD; y--) {
					if (isEarth(level, pos.setY(y))) {
						return false;
					}
				}
			}
		}

		// Anything overhead is something to come up through, whether it is the ground or the ice on a lake.
		// From the first block up: whoever swims under ice lies flat right below it.
		for (int up = 1; up <= tall; up++) {
			if (isEarth(level, pos.set(player.getBlockX(), floor + up, player.getBlockZ()))) {
				return true;
			}
		}
		// Under open sky, dug in means earth on most sides. One cliff next to them is not that.
		int sides = 0;
		for (Direction way : Direction.Plane.HORIZONTAL) {
			for (int far = 1; far <= reach; far++) {
				if (isEarth(level, pos.set(player.getBlockX() + way.getStepX() * far, floor + 1, player.getBlockZ() + way.getStepZ() * far))) {
					sides++;
					break;
				}
			}
		}
		return sides >= 3;
	}

	/**
	 * Whether they can break out right here, through anything but what nobody can break and what is not theirs. The very
	 * biggest need a sky to come out under.
	 */
	static boolean canForceOut(Player player, double to) {
		Level level = player.level();
		if (!player.mayBuild() || !Crushing.isAllowed(level) || to > GiantSize.HUGE && !SkyBodies.hasSky(level)) {
			return false;
		}
		AABB body = body(player, to);
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(body.minX), Mth.floor(body.minY), Mth.floor(body.minZ), Mth.floor(body.maxX), Mth.floor(body.maxY), Mth.floor(body.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (!state.getCollisionShape(level, pos).isEmpty() && (state.getDestroySpeed(level, pos) < 0.0F || !Protection.lets(player, pos))) {
				return false;
			}
		}
		return true;
	}

	private static AABB body(Player player, double scale) {
		return player.getDefaultDimensions(Pose.STANDING).scale((float) Math.min(scale, GiantSize.HUGE)).makeBoundingBox(player.position()).deflate(0.01);
	}

	/** Whether everything solid in the box is something a giant gets through. */
	private static boolean canGiveWay(Player player, AABB box) {
		Level level = player.level();
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (!state.getCollisionShape(level, pos).isEmpty() && !Crushing.givesWay(player, state, level, pos)
				&& !(isEarth(level, pos) && isSoftEnough(level, pos, state) && Protection.lets(player, pos))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isEarth(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return Crushing.isGround(state, level, pos) && !state.getCollisionShape(level, pos).isEmpty();
	}

	private static boolean isSoftEnough(Level level, BlockPos pos, BlockState state) {
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0.0F && hardness < TOO_HARD;
	}

	/** The first heave, before anything shows. */
	static void begin(ServerPlayer giant, double to) {
		ServerLevel level = giant.level();
		Vec3 at = giant.position();
		if (to > GiantSize.BIG * 1.01) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, (float) (Math.min(to, GiantSize.HUGE) / 4.0), 0.5F);
		} else {
			// The first size is heavy, but nothing blows up around it.
			level.playSound(null, at.x, at.y, at.z, SoundEvents.RAVAGER_STEP, SoundSource.PLAYERS, 2.0F, 0.5F);
			level.playSound(null, at.x, at.y, at.z, Sounds.of(SoundEvents.GRAVEL.breakSound()), SoundSource.BLOCKS, 2.0F, 0.5F);
		}
		double grown = Math.min(to, GiantSize.HUGE);
		Stomping.shake(level, giant, at, (float) (1.5 * grown / GiantSize.HUGE), grown * 4.0 + 8.0);
	}

	/**
	 * Opens the ground for a giant who has got this big.
	 *
	 * @param done whether this is the full size, which takes whatever is still left over their head
	 */
	static void open(ServerPlayer giant, double scale, boolean done) {
		ServerLevel level = giant.level();
		RandomSource random = level.getRandom();
		double grown = Math.min(scale, GiantSize.HUGE);
		Vec3 middle = giant.position();
		int floor = Mth.floor(middle.y + 0.01);
		// Wide enough at the bottom for the corners of their body.
		double narrowest = 0.45 * grown + 0.6;
		int height = Mth.ceil(1.8 * grown) + (done ? OVER_THE_HEAD : 0);
		int reach = Mth.ceil(narrowest + FLARE * height + 2.0);
		int centerX = Mth.floor(middle.x);
		int centerZ = Mth.floor(middle.z);

		if (scale > GiantSize.HUGE) {
			breakShaft(giant, floor + height, scale, done);
		}
		breakHard(giant, scale);
		int thrown = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		// From the top down, so that sand does not fall into what has just been cleared.
		for (int up = height; up >= 0; up--) {
			for (int x = centerX - reach; x <= centerX + reach; x++) {
				for (int z = centerZ - reach; z <= centerZ + reach; z++) {
					double aside = x + 0.5 - middle.x;
					double along = z + 0.5 - middle.z;
					double radius = Math.max(narrowest, narrowest + FLARE * up + 1.5 * BUMPS.get(x * 0.3, z * 0.3));
					if (aside * aside + along * along > radius * radius) {
						continue;
					}
					pos.set(x, floor + up, z);
					BlockState state = level.getBlockState(pos);
					// Earth and what grows on it. Buildings come down the way they do for any giant.
					boolean plant = !state.isAir() && state.getCollisionShape(level, pos).isEmpty() && Crushing.isCrushable(state, level, pos);
					if (!plant && !isEarth(level, pos) || !isSoftEnough(level, pos, state) || !Crushing.mayBreak(giant, pos)) {
						continue;
					}
					BlockState material = Pixels.mainMaterial(level, pos, state);
					if (material.is(Tags.Blocks.ORES)) {
						// Nobody loses what was in the ground.
						level.destroyBlock(pos, true, giant);
					} else if (!plant && thrown < THROWN_AT_ONCE && !state.hasBlockEntity() && state.isCollisionShapeFullBlock(level, pos)
						&& level.getBlockState(pos.above()).isAir() && random.nextInt(12) == 0) {
						thrown++;
						fling(level, pos.immutable(), state, middle);
					} else {
						if (random.nextInt(30) == 0) {
							level.levelEvent(2001, pos, Block.getId(material));
							Stomping.particles(level, new BlockParticleOption(ParticleTypes.BLOCK, material), Vec3.atCenterOf(pos), 12, 0.8, 0.3);
						}
						level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
					}
				}
			}
		}
	}

	/** What other giants would be stopped by goes too, as far as it is in the way of their body. Nobody loses it. */
	private static void breakHard(ServerPlayer giant, double scale) {
		ServerLevel level = giant.level();
		AABB body = body(giant, scale);
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(body.minX), Mth.floor(body.minY), Mth.floor(body.minZ), Mth.floor(body.maxX), Mth.floor(body.maxY), Mth.floor(body.maxZ))) {
			BlockState state = level.getBlockState(pos);
			if (!state.getCollisionShape(level, pos).isEmpty() && !Crushing.isPassable(state, level, pos) && state.getDestroySpeed(level, pos) >= 0.0F
				&& !(isEarth(level, pos) && isSoftEnough(level, pos, state)) && Crushing.mayBreak(giant, pos)) {
				level.destroyBlock(pos, true, giant);
			}
		}
	}

	/**
	 * The very biggest are far taller than the part of them that bumps into things, so what is above that has to open up
	 * for their head, all the way to the sky.
	 */
	private static void breakShaft(ServerPlayer giant, int from, double scale, boolean done) {
		ServerLevel level = giant.level();
		int head = done ? level.getMaxY() + 1 : Mth.ceil(giant.getY() + 1.8 * scale) + OVER_THE_HEAD;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -SHAFT; x <= SHAFT; x++) {
			for (int z = -SHAFT; z <= SHAFT; z++) {
				if (x * x + z * z > SHAFT * SHAFT) {
					continue;
				}
				pos.set(giant.getBlockX() + x, 0, giant.getBlockZ() + z);
				int top = Math.min(head, level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1);
				for (int y = top; y > from; y--) {
					BlockState state = level.getBlockState(pos.setY(y));
					if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getDestroySpeed(level, pos) < 0.0F || !Crushing.mayBreak(giant, pos)) {
						continue;
					}
					if (isEarth(level, pos) && isSoftEnough(level, pos, state) && !Pixels.mainMaterial(level, pos, state).is(Tags.Blocks.ORES)) {
						level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
					} else {
						level.destroyBlock(pos, true, giant);
					}
				}
			}
		}
	}

	/** Up and out, higher than rubble from anything that falls down. */
	private static void fling(ServerLevel level, BlockPos pos, BlockState state, Vec3 from) {
		RandomSource random = level.getRandom();
		Vec3 away = Vec3.atCenterOf(pos).subtract(from).multiply(1.0, 0.0, 1.0).normalize();
		double speed = 0.4 + random.nextDouble() * 0.5;
		FallingBlockEntity rubble = FallingBlockEntity.fall(level, pos, state);
		rubble.setDeltaMovement(away.x * speed, 0.6 + random.nextDouble() * 0.6, away.z * speed);
		rubble.syncVelocity = true;
	}
}
