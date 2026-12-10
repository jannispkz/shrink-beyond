package shrinkbeyond.little;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;

/**
 * The full size cart that stands in for a little one for one step along the rails of the hidden world. It is never put
 * in that world, so only the one moving it and little detector rails know it is there.
 */
public final class RollingCart extends Minecart {
	private static RollingCart moving;

	private final boolean ridden;
	private boolean activated;

	RollingCart(ServerLevel hidden, boolean ridden) {
		super(EntityType.MINECART, hidden);
		this.ridden = ridden;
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

	boolean isActivated() {
		return this.activated;
	}

	@Override
	public boolean isVehicle() {
		return this.ridden;
	}

	/** A powered activator rail throws the rider out. */
	@Override
	public void activateMinecart(int x, int y, int z, boolean powered) {
		this.activated |= powered;
	}
}
