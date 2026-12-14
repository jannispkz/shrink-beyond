package shrinkbeyond.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.size.TinySize;

/**
 * Anything closer to the camera than this is not drawn. Small players need it to be very close, or they would see
 * straight through walls. But the closer it is, the more everything far away flickers.
 */
public final class NearPlane {
	private static final double CLOSER = 1.6;
	private static final double MARGIN = 1.15;

	private NearPlane() {
	}

	/**
	 * @param camera where it is
	 * @param normal what the game uses
	 */
	public static float find(Vec3 camera, float normal, double fov) {
		Minecraft client = Minecraft.getInstance();
		Entity entity = client.getCameraEntity();
		double scale = entity == null ? 1.0 : TinySize.scaleOf(entity);
		double closest = normal * scale * CLOSER;
		double farthest = normal * TinySize.TINY_SCALE * CLOSER;
		if (closest >= farthest) {
			return (float) Math.min(normal, closest);
		}
		// The corners of the screen are further away than its middle.
		double height = Math.tan(fov * Mth.DEG_TO_RAD / 2.0);
		double width = height * client.getWindow().getWidth() / client.getWindow().getHeight();
		double corner = Mth.length(1.0, height, width) * MARGIN;
		return (float) Math.clamp(freeSpace(client, entity, camera, farthest * corner) / corner, closest, farthest);
	}

	private static double freeSpace(Minecraft client, Entity entity, Vec3 camera, double most) {
		double free = most;
		for (BlockPos direction : BlockPos.betweenClosed(-1, -1, -1, 1, 1, 1)) {
			if (!direction.equals(BlockPos.ZERO)) {
				Vec3 end = camera.add(Vec3.atLowerCornerOf(direction).normalize().scale(free));
				BlockHitResult hit = client.level.clip(new ClipContext(camera, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
				free = hit.getType() == HitResult.Type.MISS ? free : Math.min(free, hit.getLocation().distanceTo(camera));
			}
		}
		return free;
	}
}
