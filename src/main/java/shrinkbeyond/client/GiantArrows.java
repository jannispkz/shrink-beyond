package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import shrinkbeyond.giant.StuckArrows;

/** Where on a giant each arrow in them hit, in the player's own game, and how to get there on the model. */
public final class GiantArrows {
	/** The model of a player is drawn this much smaller than what they bump into. */
	private static final float MODEL = 0.9375F;
	/** How far above the feet the model hangs from, which is where its y starts counting downwards. */
	private static final float NECK = 1.501F;

	private static final Map<Integer, List<StuckArrows.Spot>> STUCK = new HashMap<>();

	private GiantArrows() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> STUCK.clear());
	}

	public static void update(int entity, List<StuckArrows.Spot> spots) {
		STUCK.put(entity, spots);
	}

	public static boolean hasSpots(Entity player) {
		return STUCK.containsKey(player.getId());
	}

	/** Where the arrow with this number in this player hit, or null when nobody knows. */
	@Nullable
	public static StuckArrows.Spot spot(Entity player, int arrow) {
		List<StuckArrows.Spot> spots = STUCK.get(player.getId());
		return spots == null || arrow >= spots.size() ? null : spots.get(arrow);
	}

	/**
	 * Moves from the middle of the model to the part that was hit, so that the arrow moves along with an arm or a leg.
	 * Returns which way the arrow points from there.
	 */
	public static Vector3f place(PlayerModel<?> model, PoseStack pose, StuckArrows.Spot spot) {
		// In the model's own sixteenths of a block, where left and right and up and down are the other way around.
		float x = (float) -spot.at().x / MODEL * 16.0F;
		float y = (NECK - (float) spot.at().y / MODEL) * 16.0F;
		float z = (float) spot.at().z / MODEL * 16.0F;

		ModelPart nearest = model.body;
		Vector3f onIt = new Vector3f();
		float closest = Float.MAX_VALUE;
		for (ModelPart part : new ModelPart[] {model.body, model.head, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) {
			// Each of these is a single box.
			ModelPart.Cube box = part.getRandomCube(RandomSource.create(0));
			PartPose rest = part.getInitialPose();
			Vector3f touched = new Vector3f(
				Mth.clamp(x - rest.x, box.minX, box.maxX), Mth.clamp(y - rest.y, box.minY, box.maxY), Mth.clamp(z - rest.z, box.minZ, box.maxZ)
			);
			float distance = touched.distanceSquared(x - rest.x, y - rest.y, z - rest.z);
			if (distance < closest) {
				closest = distance;
				nearest = part;
				onIt = touched;
			}
		}
		nearest.translateAndRotate(pose);
		pose.translate(onIt.x / 16.0F, onIt.y / 16.0F, onIt.z / 16.0F);
		return new Vector3f((float) -spot.way().x, (float) -spot.way().y, (float) spot.way().z);
	}
}
