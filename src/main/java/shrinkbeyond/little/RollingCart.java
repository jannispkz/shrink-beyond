package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The full size cart that stands in for a little one for one step along the rails of the hidden world. It is never put
 * in that world, so only the one moving it and little detector rails know it is there.
 */
public final class RollingCart extends Minecart {
	private static RollingCart moving;

	private final LittleCart little;
	/** Whether a powered or an unpowered activator rail is under it, or null when there is none. */
	@Nullable
	private Boolean activator;

	RollingCart(ServerLevel hidden, LittleCart little) {
		super(EntityTypes.MINECART, hidden);
		this.little = little;
		if (little.kind() == LittleCart.Kind.FURNACE) {
			this.setCurrentCartSpeedCapOnRail(0.2F);
		}
	}

	/** The one that is moving right now, or null. */
	public static RollingCart moving() {
		return moving;
	}

	void roll() {
		moving = this;
		try {
			this.tick();
		} finally {
			moving = null;
		}
	}

	@Nullable
	Boolean activator() {
		return this.activator;
	}

	@Override
	public boolean isVehicle() {
		return this.little.isVehicle();
	}

	@Override
	public int getComparatorLevel() {
		return this.little.getComparatorLevel();
	}

	/** Whoever sits in the little one gets it going by pushing forward. */
	@Nullable
	@Override
	public Entity getFirstPassenger() {
		return this.little.getFirstPassenger();
	}

	@Override
	public void activateMinecart(ServerLevel level, int x, int y, int z, boolean powered) {
		this.activator = powered || Boolean.TRUE.equals(this.activator);
	}

	@Override
	protected double getMaxSpeed(ServerLevel level) {
		double fastest = super.getMaxSpeed(level);
		return this.isFurnace() ? fastest * (this.isInWater() ? 0.75 : 0.5) : fastest;
	}

	@Override
	public boolean isFurnace() {
		return this.little.kind() == LittleCart.Kind.FURNACE;
	}

	/** Furnaces drive on, and carts with room in them roll further the emptier they are. */
	@Override
	protected Vec3 applyNaturalSlowdown(Vec3 movement) {
		if (this.little.container() != null) {
			double kept = (0.98 + (15 - this.little.getComparatorLevel()) * 0.001) * (this.isInWater() ? 0.95 : 1.0);
			return movement.multiply(kept, 0.0, kept);
		}
		if (this.isFurnace()) {
			Vec3 push = this.little.push;
			if (push.lengthSqr() > 1.0E-7) {
				// It turns its push along with the track.
				if (push.lengthSqr() > 1.0E-4 && movement.horizontalDistanceSqr() > 0.001) {
					push = push.projectedOn(movement).normalize().scale(push.length());
					this.little.push = push;
				}
				movement = movement.multiply(0.8, 0.0, 0.8).add(push).scale(this.isInWater() ? 0.1 : 1.0);
			} else {
				movement = movement.multiply(0.98, 0.0, 0.98);
			}
		}
		return super.applyNaturalSlowdown(movement);
	}

	/** A cart of TNT that blows up leaves the track it is on. */
	@Override
	public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power) {
		return !isTrack(level, pos, state) && super.shouldBlockExplode(explosion, level, pos, state, power);
	}

	@Override
	public float getBlockExplosionResistance(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid, float resistance) {
		return isTrack(level, pos, state) ? 0.0F : super.getBlockExplosionResistance(explosion, level, pos, state, fluid, resistance);
	}

	private static boolean isTrack(BlockGetter level, BlockPos pos, BlockState state) {
		return state.is(BlockTags.RAILS) || level.getBlockState(pos.above()).is(BlockTags.RAILS);
	}
}
