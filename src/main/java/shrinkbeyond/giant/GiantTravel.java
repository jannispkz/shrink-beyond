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
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/** Portals, ender pearls and shrinking: a giant goes where their body fits, and never ends up stuck at the other end. */
public final class GiantTravel {
	private static final int ASIDE = 16;
	private static final int BELOW = 24;
	private static final int ABOVE = 40;
	/** Where to look for room on arriving, closest first. */
	private static final List<Vec3> AROUND = offsets(ASIDE, 1, -BELOW, ABOVE);
	/** Where to look for open ground after shrinking, closest first. */
	private static final List<Vec3> CLEAR = offsets(32, 2, -6, 6);
	/** Further off to the sides, for worlds with a roof. Any height does there. */
	private static final List<Vec3> FAR = offsets(64, 4, 0, 0);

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
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player) {
				stepIn(player);
			}
		});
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
			BlockUtil.FoundRectangle opening = BlockUtil.getLargestRectangleAround(pos, Direction.Axis.X, 21, Direction.Axis.Z, 21, at -> isOpening(level, at));
			return opening.axis1Size >= entity.getBbWidth() && opening.axis2Size >= entity.getBbWidth();
		}
		// A gateway is one block wide.
		return !state.is(Blocks.END_GATEWAY);
	}

	/** Part of an End portal. The pillar in the way home is a post standing in the opening, not the edge of it. */
	private static boolean isOpening(Level level, BlockPos at) {
		return level.getBlockState(at).is(Blocks.END_PORTAL)
			|| Direction.Plane.HORIZONTAL.stream().allMatch(way -> level.getBlockState(at.relative(way)).is(Blocks.END_PORTAL));
	}

	/**
	 * A giant's feet are too big to sink into an End portal with a rim or a pillar to stand on. Standing with the middle of
	 * them over one that is big enough is as good as being in it.
	 */
	public static void stepIn(ServerPlayer player) {
		if (!GiantSize.isGiant(player) || player.isSpectator() || !player.onGround()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		BlockPos under = BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
		BlockState state = level.getBlockState(under);
		if (!state.is(Blocks.END_PORTAL) || !player.canUsePortal(false) || !fits(state, level, under, player)) {
			return;
		}
		if (level.dimension() == Level.END && !player.seenCredits) {
			player.showEndCredits();
		} else {
			player.setAsInsidePortal((Portal) state.getBlock(), under);
		}
	}

	/**
	 * Moves a giant who has arrived inside something to the closest place they can stand. With none near, they burst out
	 * the way growing does, and where they may not break anything they come out on top. Under a roof of bedrock there is no
	 * top: there they look further off, and failing that come out smaller.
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
		if (climbOut(player, size, at, base.y + ABOVE) || !level.dimensionType().hasCeiling()) {
			return;
		}
		for (Vec3 offset : FAR) {
			for (double y = Math.floor(top - size.height()); y > level.getMinBuildHeight(); y--) {
				Vec3 spot = new Vec3(base.x + offset.x, y, base.z + offset.z);
				if (canStand(player, size, spot)) {
					player.teleportTo(spot.x, spot.y, spot.z);
					return;
				}
			}
		}
		GiantSize.setScale(player, GiantSize.previousSize(GiantSize.scaleOf(player)));
		player.refreshDimensions();
		arrive(player);
	}

	/** Moves straight up to the first room there is, never through a roof of bedrock. */
	private static boolean climbOut(ServerPlayer player, EntityDimensions size, Vec3 at, double from) {
		ServerLevel level = player.serverLevel();
		double highest = level.dimensionType().hasCeiling()
			? level.getMinBuildHeight() + level.dimensionType().logicalHeight()
			: level.getMaxBuildHeight() + 1.0;
		for (double y = from; y < highest; y++) {
			if (Crushing.hasRoom(player, box(size, new Vec3(at.x, y, at.z)), false)) {
				player.teleportTo(at.x, y, at.z);
				return true;
			}
		}
		return false;
	}

	/**
	 * A giant who has just shrunk can be standing right over a house, which the smaller size would flatten, or inside
	 * what it may not break. They step aside to the closest open ground.
	 */
	public static void stepClear(ServerPlayer player) {
		if (!GiantSize.isGiant(player) || player.isSpectator()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		EntityDimensions size = body(player);
		Vec3 at = player.position();
		boolean flattening = GiantSize.isHuge(player) && Stomping.isBreaking(player);
		if (isOpen(level, size, at, flattening)) {
			return;
		}
		Vec3 base = new Vec3(at.x, Math.floor(at.y + 0.01), at.z);
		for (Vec3 offset : CLEAR) {
			Vec3 spot = base.add(offset);
			if (isOpen(level, size, spot, flattening) && canStand(player, size, spot) && isOnLand(level, box(size, spot), spot.y)) {
				player.teleportTo(spot.x, spot.y, spot.z);
				Stomping.forget(player);
				return;
			}
		}
		// Nowhere free nearby. Rather up on top of what holds them than stuck inside it.
		if (isStuck(player, reached(size, at, -0.01))) {
			climbOut(player, size, at, base.y + 1.0);
			Stomping.forget(player);
		}
	}

	/** Whether a giant standing here is inside nothing, and about to flatten nothing. */
	private static boolean isOpen(Level level, EntityDimensions size, Vec3 at, boolean flattening) {
		// A size that breaks what it touches also takes what is built right next to it. A cliff there does no harm.
		return Crushing.isClear(level, reached(size, at, -0.01), false) && (!flattening || Crushing.isClear(level, reached(size, at, 0.3), true));
	}

	/** What a giant standing here touches, apart from what they stand on. */
	private static AABB reached(EntityDimensions size, Vec3 at, double around) {
		AABB body = size.makeBoundingBox(at);
		return new AABB(body.minX - around, body.minY + 0.01, body.minZ - around, body.maxX + around, body.maxY + around, body.maxZ + around);
	}

	/** Whether it is the land itself they would stand on, and not somebody's roof. */
	private static boolean isOnLand(Level level, AABB body, double y) {
		return BlockPos.betweenClosedStream(new AABB(body.minX, y - 0.5, body.minZ, body.maxX, y - 0.01, body.maxZ))
			.anyMatch(pos -> Crushing.isGround(level.getBlockState(pos), level, pos));
	}

	/** Whether something in the box would not give way to them. */
	private static boolean isStuck(ServerPlayer player, AABB box) {
		Level level = player.level();
		boolean breaking = Stomping.isBreaking(player) && !Company.isCareful(player);
		return BlockPos.betweenClosedStream(box).anyMatch(pos -> {
			BlockState state = level.getBlockState(pos);
			return !state.getCollisionShape(level, pos).isEmpty() && !(breaking && Crushing.givesWay(player, state, level, pos));
		});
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

	private static List<Vec3> offsets(int aside, int step, int below, int above) {
		List<Vec3> offsets = new ArrayList<>();
		for (int x = -aside; x <= aside; x += step) {
			for (int y = below; y <= above; y++) {
				for (int z = -aside; z <= aside; z += step) {
					offsets.add(new Vec3(x, y, z));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return offsets;
	}
}
