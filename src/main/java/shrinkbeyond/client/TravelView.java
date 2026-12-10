package shrinkbeyond.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.depth.Trip;
import shrinkbeyond.giant.Orbit;
import shrinkbeyond.mixin.client.LivingEntityAccessor;
import shrinkbeyond.net.Network;

/**
 * Some sizes are worlds of their own, but nobody should notice when they get there. There is no loading screen. The old
 * surroundings stay where they are, and the new ones grow out from under the player's feet.
 */
public final class TravelView {
	private static final long GROWING = 2000;
	/** Leaving the planet goes quicker: the picture that takes over looks the same, and the player is already moving. */
	private static final long LEAPING = 900;
	/** The eyes only start moving once the old pictures are gone from close by, because those do not move with them. */
	private static final long SINKING_AFTER = 500;
	private static final long SINKING = 1400;
	private static final long LONGEST_WAIT = 5000;
	private static final int NEEDED_CHUNKS = 1;
	/** The old surroundings hide everything that is still missing further away than this. */
	private static final double NEEDED_BLOCKS = 12.0;
	/** How far to the side of the crosshair the new world has to be there, in degrees. */
	private static final int[] NEEDED_ANGLES = {-25, 0, 25};
	/** How much higher up the eyes are before they come down to the new size, and lower down before they come up. */
	private static final double FROM_ABOVE = 3.0;
	private static final double FROM_BELOW = -0.75;

	/** What was around the player before. Null when they are not between two worlds. */
	@Nullable
	private static Panorama before;
	private static Trip trip;
	@Nullable
	private static ClientLevel left;
	/** Where the player is in the new world. Null while they are still in the old one. */
	@Nullable
	private static Vec3 spot;
	private static long startedAt;
	private static long arrivedAt;
	private static int readyTicks;
	private static double height;
	private static float yaw;
	private static float pitch;
	private static float goalPitch;

	private TravelView() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone event) -> {
			if (isWaiting()) {
				keepBelongings(event.getOldPlayer(), event.getNewPlayer());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((MovementInputUpdateEvent event) -> {
			if (isWaiting()) {
				Input input = event.getInput();
				input.forwardImpulse = 0.0F;
				input.leftImpulse = 0.0F;
				input.jumping = false;
			}
		});
		MinecraftForge.EVENT_BUS.addListener((RenderLivingEvent.Pre<?, ?> event) -> {
			Entity entity = event.getEntity();
			Minecraft client = Minecraft.getInstance();
			// The giants in the old pictures are not part of the new world.
			if (before != null && !Giants.isDrawing() && entity != client.player && entity.position().distanceTo(client.gameRenderer.getMainCamera().getPosition()) > reach() * 0.6F) {
				event.setCanceled(true);
			}
		});
	}

	/** Whether the new world is not there yet. */
	public static boolean isWaiting() {
		return before != null && arrivedAt == 0;
	}

	public static void start(Trip trip) {
		Minecraft client = Minecraft.getInstance();
		stop();
		if (client.level == null || client.player == null) {
			return;
		}
		if (Depth.of(client.level) == null && !Orbit.isIn(client.level) && trip != Trip.LEAP) {
			OldPlace.remember(client);
			before = OldPlace.pictures();
		} else {
			before = Panorama.take(client);
		}
		TravelView.trip = trip;
		left = client.level;
		spot = null;
		startedAt = Util.getMillis();
		arrivedAt = 0;
		readyTicks = 0;
		height = 0.0;
	}

	private static void stop() {
		if (before != null && before != OldPlace.pictures()) {
			before.close();
		}
		before = null;
		left = null;
	}

	/** The game makes a new player for every world. Without this, the hand and the hunger bar would be empty for a moment. */
	private static void keepBelongings(LocalPlayer old, LocalPlayer player) {
		player.getInventory().replaceWith(old.getInventory());
		player.getFoodData().setFoodLevel(old.getFoodData().getFoodLevel());
		player.getFoodData().setSaturation(old.getFoodData().getSaturationLevel());
		player.setExperienceValues(old.experienceProgress, old.totalExperience, old.experienceLevel);
		((LivingEntityAccessor) player).shrinkbeyond$setAttackStrength(((LivingEntityAccessor) old).shrinkbeyond$attackStrength());
		rememberLook(old);
	}

	/** Called right before the game turns the player's head. */
	public static void rememberLook(LocalPlayer player) {
		if (isWaiting()) {
			yaw = player.getYRot();
			pitch = player.getXRot();
		}
	}

	/** Called right after that. */
	public static void restoreLook(LocalPlayer player, boolean moved) {
		if (!isWaiting() || spot != null) {
			return;
		}
		if (moved && client().level != left) {
			spot = player.position();
			goalPitch = player.getXRot();
			if (Depth.of(client().level) == Depth.GAP && trip == Trip.SMALLER) {
				PixelShades.arrive(player.position());
			}
		}
		player.setYRot(yaw);
		player.yRotO = yaw;
		player.setXRot(pitch);
		player.xRotO = pitch;
	}

	private static Minecraft client() {
		return Minecraft.getInstance();
	}

	static void tick(Minecraft client) {
		if (before == null) {
			return;
		}
		long now = Util.getMillis();
		if (client.player == null || client.level == null || arrivedAt != 0 && now - arrivedAt > growing()) {
			stop();
			return;
		}
		if (arrivedAt != 0) {
			return;
		}
		if (trip == Trip.HOME && spot != null) {
			client.player.setXRot(Mth.lerp(0.2F, client.player.getXRot(), goalPitch));
		}
		// Nobody should fall while they cannot see anything yet.
		client.player.setDeltaMovement(Vec3.ZERO);
		if (spot != null) {
			client.player.moveTo(spot);
		}
		readyTicks = spot != null && isWorldReady(client) ? readyTicks + 1 : 0;
		if (readyTicks > 2 || now - startedAt > LONGEST_WAIT) {
			arrivedAt = now;
			double eyes = client.player.getEyeHeight();
			height = trip == Trip.BIGGER ? eyes * FROM_BELOW : trip == Trip.SMALLER ? Math.min(eyes * FROM_ABOVE, freeHeight(client, eyes * FROM_ABOVE)) : 0.0;
			Network.sendToServer(new Network.Arrived());
		}
	}

	/** How far the eyes can go up without getting close to the ceiling. */
	private static double freeHeight(Minecraft client, double highest) {
		Vec3 eyes = client.player.getEyePosition();
		BlockHitResult hit = client.level.clip(new ClipContext(eyes, eyes.add(0.0, highest * 1.3, 0.0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
		return hit.getLocation().distanceTo(eyes) / 1.3;
	}

	/** Whether everything the player is about to look at can be drawn. */
	private static boolean isWorldReady(Minecraft client) {
		// Whoever falls home or comes back from space sees everything at once.
		boolean fromAbove = trip == Trip.HOME || trip == Trip.LAND;
		if (fromAbove && !client.levelRenderer.hasRenderedAllSections()) {
			return false;
		}
		int chunks = fromAbove ? NEEDED_CHUNKS * 3 : NEEDED_CHUNKS;
		for (int x = -chunks; x <= chunks; x++) {
			for (int z = -chunks; z <= chunks; z++) {
				if (!client.level.getChunkSource().hasChunk(client.player.chunkPosition().x + x, client.player.chunkPosition().z + z)) {
					return false;
				}
			}
		}
		Vec3 eyes = client.player.getEyePosition();
		double range = fromAbove ? client.options.getEffectiveRenderDistance() * 14.0 : NEEDED_BLOCKS * client.player.getScale();
		for (int yaw : NEEDED_ANGLES) {
			for (int pitch : NEEDED_ANGLES) {
				Vec3 direction = Vec3.directionFromRotation(client.player.getXRot() + pitch, client.player.getYRot() + yaw);
				BlockHitResult hit = client.level.clip(new ClipContext(eyes, eyes.add(direction.scale(range)), ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, client.player));
				if (hit.getType() != HitResult.Type.MISS && !client.levelRenderer.isSectionCompiled(hit.getBlockPos())) {
					return false;
				}
			}
		}
		return true;
	}

	/** How much of the new world has grown, from 0 to 1. */
	static float progress() {
		return before == null ? 1.0F : arrivedAt == 0 ? 0.0F : Mth.clamp((float) (Util.getMillis() - arrivedAt) / growing(), 0.0F, 1.0F);
	}

	private static long growing() {
		return trip == Trip.LEAP ? LEAPING : GROWING;
	}

	/** Beyond this many blocks, the old surroundings hide the new ones. */
	static float reach() {
		float near = client().player.getEyeHeight() * 0.5F;
		float far = client().gameRenderer.getRenderDistance() * 2.5F;
		return near * (float) Math.pow(far / near, Math.min(1.0F, progress() / 0.6F));
	}

	/** Whether the eyes are exactly as high as they should be. Usually they take a moment when a player changes size. */
	public static boolean isActive() {
		return before != null;
	}

	/** The pictures that hide the new world, or null. */
	@Nullable
	static Panorama before() {
		return before;
	}

	/** How much wider the gaps between pixels are than usual, because the player comes out of one. */
	static float gapWidth() {
		return before != null && trip == Trip.BIGGER ? 1.0F - progress() : 0.0F;
	}

	/** Whether the old sky can still be seen. */
	public static boolean isSkyHidden() {
		return progress() < 0.7F;
	}

	/** Whether dust and other particles stay out of the picture. They would hang in the old sky for good. */
	public static boolean isDustHidden() {
		return isSkyHidden() || Panorama.isPhotographing();
	}

	static void drawSky(Matrix4f view) {
		if (before != null) {
			before.draw(view, 1.0F, 1.0F - (float) Mth.smoothstep(Mth.clamp((progress() - 0.4F) / 0.6F, 0.0F, 1.0F)));
		}
	}

	/** How much higher the camera is than the eyes of the player. */
	public static double cameraHeight() {
		if (before == null) {
			return 0.0;
		}
		double time = arrivedAt == 0 ? 0.0 : Mth.clamp((double) (Util.getMillis() - arrivedAt - SINKING_AFTER) / SINKING, 0.0, 1.0);
		return height * (1.0 - Mth.smoothstep(time));
	}
}
