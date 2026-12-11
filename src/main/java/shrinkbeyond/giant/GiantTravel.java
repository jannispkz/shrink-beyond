package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/** Portals and ender pearls: a giant goes where their body fits, and never ends up stuck at the other end. */
public final class GiantTravel {
	private static final int ASIDE = 16;
	private static final int BELOW = 24;
	private static final int ABOVE = 40;
	/** Where to look for room on arriving, closest first. */
	private static final List<Vec3> AROUND = offsets();

	private GiantTravel() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				arrive(player);
			}
		});
		// Going home from the End is not a change of dimension to the game, but a new start.
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
			if (event.isEndConquered() && event.getEntity() instanceof ServerPlayer player) {
				arrive(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((EntityTeleportEvent.EnderPearl event) -> pearl(event));
	}

	/** Chorus fruit moved them, so wherever they are now is not the end of a fall from where they were. */
	public static void hopped(ServerPlayer player) {
		Stomping.forget(player);
	}

	/** Whether the portal this block is part of is big enough for the whole body. Everyone else always fits. */
	public static boolean fits(BlockState state, Level level, BlockPos pos, Entity entity) {
		if (!GiantSize.isGiant(entity)) {
			return true;
		}
		if (state.is(Blocks.NETHER_PORTAL)) {
			Direction.Axis axis = state.getValue(NetherPortalBlock.AXIS);
			BlockUtil.FoundRectangle opening = BlockUtil.getLargestRectangleAround(pos, axis, 21, Direction.Axis.Y, 21, at -> level.getBlockState(at) == state);
			return opening.axis1Size >= entity.getBbWidth() && opening.axis2Size >= entity.getBbHeight();
		}
		if (state.is(Blocks.END_PORTAL)) {
			BlockUtil.FoundRectangle opening = BlockUtil.getLargestRectangleAround(pos, Direction.Axis.X, 21, Direction.Axis.Z, 21, at -> level.getBlockState(at) == state);
			return opening.axis1Size >= entity.getBbWidth() && opening.axis2Size >= entity.getBbWidth();
		}
		// A gateway is one block wide.
		return !state.is(Blocks.END_GATEWAY);
	}

	/**
	 * Moves a giant who has arrived inside something to the closest place they can stand. With none near, they burst out
	 * the way growing does, and where they may not break anything they come out on top.
	 */
	private static void arrive(ServerPlayer player) {
		if (!GiantSize.isGiant(player) || player.isSpectator()) {
			return;
		}
		Stomping.forget(player);
		ServerLevel level = player.serverLevel();
		EntityDimensions size = body(player);
		Vec3 at = player.position();
		if (Crushing.hasRoom(player, box(size, at), false)) {
			return;
		}
		Vec3 base = new Vec3(at.x, Math.floor(at.y + 0.01), at.z);
		double top = level.getMinBuildHeight() + level.dimensionType().logicalHeight();
		for (Vec3 offset : AROUND) {
			Vec3 spot = base.add(offset);
			if (spot.y > level.getMinBuildHeight() && spot.y < top && canStand(player, size, spot)) {
				player.teleportTo(spot.x, spot.y, spot.z);
				return;
			}
		}
		if (Stomping.isBreaking(player)) {
			Bursting.open(player, GiantSize.scaleOf(player), true);
			Crushing.crushAround(player);
			if (Crushing.hasRoom(player, box(size, at), true)) {
				return;
			}
		}
		for (double y = base.y + ABOVE; y < level.getMaxBuildHeight() + 1.0; y++) {
			if (Crushing.hasRoom(player, box(size, new Vec3(at.x, y, at.z)), false)) {
				player.teleportTo(at.x, y, at.z);
				return;
			}
		}
	}

	/** Room for the body, something to stand on, and no lava. */
	private static boolean canStand(ServerPlayer player, EntityDimensions size, Vec3 spot) {
		Level level = player.level();
		AABB box = box(size, spot);
		// The ground first: it is quick to look at, and over a lake of lava or a drop there is none.
		return !Crushing.hasRoom(player, new AABB(box.minX, spot.y - 0.5, box.minZ, box.maxX, spot.y, box.maxZ), false)
			&& Crushing.hasRoom(player, box, false)
			&& BlockPos.betweenClosedStream(box.expandTowards(0.0, -1.0, 0.0)).noneMatch(pos -> level.getFluidState(pos).is(FluidTags.LAVA));
	}

	/**
	 * A pearl takes a giant to the closest spot near where it hit that their body fits in, without going through
	 * anything on the way there. With no such spot they stay where they are.
	 */
	private static void pearl(EntityTeleportEvent.EnderPearl event) {
		ServerPlayer player = event.getPlayer();
		if (!GiantSize.isGiant(player)) {
			return;
		}
		Optional<Vec3> spot = landing(player, event.getTarget());
		if (spot.isEmpty()) {
			event.setCanceled(true);
			return;
		}
		event.setTargetX(spot.get().x);
		event.setTargetY(spot.get().y);
		event.setTargetZ(spot.get().z);
		// Wherever they were walking, this is not the end of a fall from there.
		Stomping.forget(player);
	}

	private static Optional<Vec3> landing(ServerPlayer player, Vec3 hit) {
		EntityDimensions size = body(player);
		// The biggest walk through walls anyway, so those cannot hold them.
		boolean breaking = GiantSize.breaksWalls(player) && Stomping.isBreaking(player);
		int aside = (int) Math.ceil(size.width()) + 1;
		int down = (int) Math.ceil(size.height()) + 1;
		List<Vec3> tries = new ArrayList<>();
		for (int x = -aside; x <= aside; x++) {
			for (int y = -down; y <= 4; y++) {
				for (int z = -aside; z <= aside; z++) {
					tries.add(new Vec3(x * 0.5, y, z * 0.5));
				}
			}
		}
		tries.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		Vec3 from = hit.add(0.0, 0.1, 0.0);
		for (Vec3 offset : tries) {
			Vec3 spot = hit.add(offset);
			if (Crushing.hasRoom(player, box(size, spot), breaking) && Crushing.isWayClear(player, from, spot.add(0.0, size.height() * 0.5, 0.0), breaking)) {
				return Optional.of(spot);
			}
		}
		return Optional.empty();
	}

	/** The body of a giant standing up, as far as it bumps into the world. */
	private static EntityDimensions body(ServerPlayer player) {
		return player.getDefaultDimensions(Pose.STANDING).scale((float) GiantSize.bodyScale(player));
	}

	private static AABB box(EntityDimensions size, Vec3 at) {
		return size.makeBoundingBox(at).deflate(0.01);
	}

	private static List<Vec3> offsets() {
		List<Vec3> offsets = new ArrayList<>();
		for (int x = -ASIDE; x <= ASIDE; x++) {
			for (int y = -BELOW; y <= ABOVE; y++) {
				for (int z = -ASIDE; z <= ASIDE; z++) {
					offsets.add(new Vec3(x, y, z));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return offsets;
	}
}
