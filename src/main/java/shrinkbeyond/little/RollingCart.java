package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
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
		super(EntityType.MINECART, hidden);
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

	@Override
	public void activateMinecart(int x, int y, int z, boolean powered) {
		this.activator = powered || Boolean.TRUE.equals(this.activator);
	}

	@Override
	protected double getMaxSpeed() {
		return this.little.kind() == LittleCart.Kind.FURNACE ? 0.2 : super.getMaxSpeed();
	}

	/** A furnace turns its push along with the track. */
	@Override
	protected void moveAlongTrack(BlockPos pos, BlockState state) {
		super.moveAlongTrack(pos, state);
		Vec3 movement = this.getDeltaMovement();
		double speed = movement.horizontalDistance();
		double push = Math.hypot(this.little.pushX, this.little.pushZ);
		if (push * push > 1.0E-4 && speed * speed > 0.001) {
			this.little.pushX = movement.x / speed * push;
			this.little.pushZ = movement.z / speed * push;
		}
	}

	/** Furnaces drive on, and carts with room in them roll further the emptier they are. */
	@Override
	protected void applyNaturalSlowdown() {
		if (this.little.container() != null) {
			float kept = 0.98F + (15 - this.little.getComparatorLevel()) * 0.001F;
			this.setDeltaMovement(this.getDeltaMovement().multiply(kept, 0.0, kept));
			return;
		}
		if (this.little.kind() == LittleCart.Kind.FURNACE) {
			double push = Math.hypot(this.little.pushX, this.little.pushZ);
			if (push * push > 1.0E-7) {
				this.little.pushX /= push;
				this.little.pushZ /= push;
				this.setDeltaMovement(this.getDeltaMovement().multiply(0.8, 0.0, 0.8).add(this.little.pushX, 0.0, this.little.pushZ));
			} else {
				this.setDeltaMovement(this.getDeltaMovement().multiply(0.98, 0.0, 0.98));
			}
		}
		super.applyNaturalSlowdown();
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
