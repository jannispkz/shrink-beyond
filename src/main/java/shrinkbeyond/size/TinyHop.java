package shrinkbeyond.size;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import shrinkbeyond.giant.GiantTravel;

/** Chorus fruit takes someone tiny as far for their size as anyone else. */
public final class TinyHop {
	/** How far down it looks for something to stand on, in blocks of someone's own size. */
	private static final double DEEPEST = 16.0;

	private TinyHop() {
	}

	/** Jumps towards the spot the game picked for someone big, if there is a place to stand there. */
	public static boolean teleport(LivingEntity eater, double x, double y, double z, boolean particles) {
		double scale = TinySize.scaleOf(eater);
		if (scale >= 1.0) {
			// A giant hops no further than anyone else: a normal fruit is weak on them, like all food.
			boolean moved = eater.randomTeleport(x, y, z, particles, BlockTags.CONSUMABLE_DOES_NOT_TELEPORT_TO);
			if (moved && eater instanceof ServerPlayer player) {
				GiantTravel.hopped(player);
			}
			return moved;
		}
		// The game's own search for the floor goes down a whole block at a time, which would be miles.
		Level level = eater.level();
		Vec3 from = eater.position();
		Vec3 to = from.add(new Vec3(x, y, z).subtract(from).scale(scale));
		AABB body = eater.getBoundingBox().move(to.subtract(from));
		double deepest = DEEPEST * scale;
		double drop = Shapes.collide(Direction.Axis.Y, body, level.getBlockCollisions(eater, body.expandTowards(0.0, -deepest, 0.0)), -deepest);
		// A hair smaller, so that touching the floor does not count as being in it.
		AABB landed = body.move(0.0, drop, 0.0).deflate(1.0E-7);
		if (drop <= -deepest || !level.noCollision(eater, landed) || level.containsAnyLiquid(landed)) {
			return false;
		}
		eater.teleportTo(to.x, to.y + drop, to.z);
		if (particles) {
			level.broadcastEntityEvent(eater, (byte) 46);
		}
		return true;
	}
}
