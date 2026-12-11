package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinyNameTag;
import shrinkbeyond.size.TinySize;

/** Makes a name as big as whoever wears it, see {@link TinyNameTag}. */
public final class NameTags {
	private NameTags() {
	}

	/** Changes what is drawn from here on, so that the name the game draws at its own size comes out right. */
	public static void fit(Entity wearer, PoseStack pose, float partialTick) {
		Vec3 head = wearer.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, wearer.getViewYRot(partialTick));
		if (head == null) {
			return;
		}
		double size = sizeOf(wearer);
		// Someone on their own shoulder is close enough to read at their own size.
		Entity reader = Minecraft.getInstance().getCameraEntity();
		double letters = wearer.getVehicle() == reader && reader != null ? size : letters(size);
		if (size == 1.0 && letters == 1.0) {
			return;
		}
		pose.translate(0.0, TinyNameTag.height(head.y, size, letters), 0.0);
		pose.scale((float) letters, (float) letters, (float) letters);
		// The game moves up this far itself.
		pose.translate(0.0, -(head.y + TinyNameTag.ABOVE_HEAD), 0.0);
	}

	/** How big the letters over someone of this size are, for whoever is looking right now. */
	static double letters(double wearer) {
		Entity reader = Minecraft.getInstance().getCameraEntity();
		return TinyNameTag.letters(wearer, reader == null ? 1.0 : sizeOf(reader));
	}

	private static double sizeOf(Entity entity) {
		// One of the two is always 1.
		return GiantSize.scaleOf(entity) * TinySize.scaleOf(entity);
	}
}
