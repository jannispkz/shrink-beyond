package shrinkbeyond.play;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;

/**
 * A spear says in blocks how far it reaches, how close is too close, and how fast a charge has to be. In the hands of
 * the tiny and of giants all of that goes with their size.
 */
public final class Spears {
	private Spears() {
	}

	/** How much longer than normal someone's arms, and with them their spear, are. */
	public static double length(Entity holder) {
		return TinySize.scaleOf(holder) * GiantSize.arms(holder);
	}

	/** How much faster than normal someone is when they do their best. */
	public static double pace(Entity holder) {
		return TinySize.scaleOf(holder) * GiantSize.pace(holder);
	}

	/** A giant's charge hits as much harder as their other blows do. */
	public static double weight(Entity holder) {
		return Math.sqrt(GiantSize.scaleOf(holder));
	}

	/** Whether this is a normal spear, which nobody tiny can lift for a charge. */
	public static boolean isTooBigToCharge(ItemStack stack) {
		return stack.has(DataComponents.KINETIC_WEAPON) && !TinyItem.isTiny(stack);
	}

	/** How hard a jab is. Like with any other weapon, one far too big for them is no better than their fist. */
	public static double jab(Player player) {
		return TinyGear.holdsSomethingTooBig(player) ? TinyGear.bareHanded(player) : player.getAttributeValue(Attributes.ATTACK_DAMAGE);
	}

	/**
	 * The room around someone in which a jab or an arrow still hits them. That goes with the smaller of the two, or it
	 * would be several widths of someone tiny.
	 */
	public static AABB withRoom(AABB body, Entity target, Entity by) {
		double length = length(by);
		double size = TinySize.scaleOf(target);
		return new Body(body, length > 1.0 ? length * size : Math.min(length, size));
	}

	private static final class Body extends AABB {
		private final double room;

		private Body(AABB body, double room) {
			super(body.minX, body.minY, body.minZ, body.maxX, body.maxY, body.maxZ);
			this.room = room;
		}

		@Override
		public AABB inflate(double more) {
			return super.inflate(more * this.room);
		}
	}
}
