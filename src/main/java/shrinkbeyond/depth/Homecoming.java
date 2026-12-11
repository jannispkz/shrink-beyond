package shrinkbeyond.depth;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** The way out of the last world: big again, high up in the sky above the spot where it all began. */
final class Homecoming {
	private static final String FALLING = "shrinkbeyond:falling_home";
	/** How high up the fall starts. The ground has to be close enough to be seen. */
	private static final int HIGHEST = 120;
	private static final int HEIGHT_PER_CHUNK_IN_SIGHT = 10;
	private static final float LOOK_DOWN = 55.0F;
	private static final int LOADED_CHUNKS = 10;
	private static final int LOADING_INTERVAL = 100;

	private Homecoming() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player && player.getPersistentData().contains(FALLING)) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player && player.getPersistentData().contains(FALLING) && !Journey.isBusy(player)
				&& (player.onGround() && player.fallDistance == 0.0F || player.isInWater() || player.getAbilities().flying)) {
				player.getPersistentData().remove(FALLING);
			}
		});
	}

	/** Loads the land around the spot to fall onto, so that it is there right away. */
	static void prepare(ServerPlayer player) {
		if (player.tickCount % LOADING_INTERVAL == 0) {
			ServerLevel level = sky(player);
			BlockPos spot = BlockPos.containing(spot(player, level));
			level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(spot), LOADED_CHUNKS, spot);
		}
	}

	static void start(ServerPlayer player) {
		ServerLevel level = sky(player);
		drop(player, level, spot(player, level));
	}

	/** Big again, high up in the sky above this spot. */
	static void drop(ServerPlayer player, ServerLevel level, Vec3 spot) {
		BlockPos ground = findGround(level, BlockPos.containing(spot));
		int height = Math.min(HIGHEST, player.requestedViewDistance() * HEIGHT_PER_CHUNK_IN_SIGHT);

		TinySize.setScale(player, 1.0);
		TinyItem.takeOffArmour(player);
		player.getPersistentData().putBoolean(FALLING, true);
		player.setXRot(LOOK_DOWN);
		Journey.travel(player, level, ground.above(height).getBottomCenter(), Trip.HOME);
	}

	/** Where the player got too small for the real world. There is no sky to fall from in the nether. */
	private static ServerLevel sky(ServerPlayer player) {
		ServerLevel left = Journey.level(player, Journey.realSpot(player));
		return left == null || left.dimensionType().hasCeiling() ? player.server.overworld() : left;
	}

	private static Vec3 spot(ServerPlayer player, ServerLevel sky) {
		CompoundTag saved = Journey.realSpot(player);
		ServerLevel left = Journey.level(player, saved);
		return left == null
			? sky.getSharedSpawnPos().getCenter()
			: Journey.spot(saved).scale(DimensionType.getTeleportationScale(left.dimensionType(), sky.dimensionType()));
	}

	/** Right below, unless that is lava or nothing at all. */
	private static BlockPos findGround(ServerLevel level, BlockPos spot) {
		BlockPos first = null;
		for (BlockPos column : BlockPos.spiralAround(spot, 16, Direction.EAST, Direction.SOUTH)) {
			level.getChunk(column);
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
			first = first == null ? ground : first;
			if (ground.getY() > level.getMinBuildHeight() && !level.getFluidState(ground.below()).is(FluidTags.LAVA)) {
				return ground;
			}
		}
		return first;
	}
}
