package shrinkbeyond.microbe;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A purple corkscrew that drills into players. */
public class SpiralBacterium extends Microbe {
	private static final double SIGHT = 18.0;
	private static final double CHARGE = 2.2;

	private int restFor;

	public SpiralBacterium(EntityType<? extends SpiralBacterium> type, Level level) {
		super(type, level);
	}

	@Override
	protected Vec3 chooseDirection() {
		Player player = this.level().getNearestPlayer(this, SIGHT);
		if (--this.restFor > 0 || player == null || !this.canReach(player)) {
			return this.wander();
		}
		return this.towards(player.getBoundingBox().getCenter()).scale(CHARGE);
	}

	private boolean canReach(Player player) {
		return this.canAttack(player) && this.hasLineOfSight(player);
	}

	@Override
	public void playerTouch(Player player) {
		if (this.level() instanceof ServerLevel level && this.isAlive() && this.restFor <= 0 && this.canReach(player)
			&& player.hurtServer(level, this.damageSources().mobAttack(this), 3.0F)) {
			this.restFor = 50 + this.random.nextInt(30);
			this.setDeltaMovement(this.towards(player.getBoundingBox().getCenter()).scale(-0.6).add(0.0, Mth.nextDouble(this.random, -0.2, 0.2), 0.0));
		}
	}
}
