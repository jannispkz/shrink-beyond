package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.net.Network;

/**
 * The game draws an arrow that is stuck in a player somewhere random on them, and as big as they are. In a giant, an
 * arrow stays as small as arrows are and right where it hit, so where that was has to be remembered.
 */
public final class StuckArrows {
	/** No more spots are kept than this. Nobody looks that closely at a pincushion. */
	private static final int MOST = 64;

	/** Where the arrows in each giant hit, in the order they came. Null for those that were in them before. */
	private static final Map<UUID, List<Spot>> STUCK = new HashMap<>();

	/**
	 * A spot on a player and which way the arrow was flying, both seen from the player: x to the side, y up from their
	 * feet and z to their back, with the distances as if they were normal size.
	 */
	public record Spot(Vec3 at, Vec3 way) {
	}

	private StuckArrows() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((LivingDamageEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player && GiantSize.isGiant(player)
				&& event.getSource().getDirectEntity() instanceof AbstractArrow arrow
				&& !(arrow instanceof ThrownTrident) && arrow.getPierceLevel() <= 0) {
				remember(player, hit(player, arrow));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> {
			if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer && STUCK.containsKey(target.getUUID())) {
				Network.sendTo(viewer, new Network.Arrows(target.getId(), STUCK.get(target.getUUID())));
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> STUCK.remove(event.getEntity().getUUID()));
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> STUCK.clear());
	}

	/** Where an arrow that is flying at the giant right now is about to hit them. */
	public static Spot hit(Player giant, AbstractArrow arrow) {
		Vec3 from = arrow.position();
		Vec3 way = arrow.getDeltaMovement();
		// The game says no more than that it hit them, so this finds the spot again.
		Vec3 at = giant.getBoundingBox().inflate(0.3).clip(from, from.add(way)).orElse(from);
		float turn = (giant.yBodyRot - 180.0F) * Mth.DEG_TO_RAD;
		return new Spot(at.subtract(giant.position()).yRot(turn).scale(1.0 / GiantSize.bodyScale(giant)), way.normalize().yRot(turn));
	}

	/** Called before the arrow is counted as one more in them. */
	private static void remember(ServerPlayer giant, Spot spot) {
		List<Spot> spots = STUCK.computeIfAbsent(giant.getUUID(), id -> new ArrayList<>());
		int before = Math.min(giant.getArrowCount(), MOST - 1);
		// Arrows fall out again, the last one first.
		while (spots.size() > before) {
			spots.removeLast();
		}
		while (spots.size() < before) {
			spots.add(null);
		}
		spots.add(spot);
		Network.Arrows message = new Network.Arrows(giant.getId(), spots);
		Network.sendToWatching(giant, message);
	}

	/** Where the arrows in this giant hit. */
	public static List<@Nullable Spot> of(Player giant) {
		return STUCK.getOrDefault(giant.getUUID(), List.of());
	}
}
