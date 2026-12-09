package shrinkbeyond.depth;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import shrinkbeyond.net.Network;

/**
 * Whoever is between two pixels still sees the place above. What lives there keeps living, even when everyone has left,
 * and the games of those down there hear what it does.
 */
final class Watching {
	private static final int INTERVAL = 4;
	private static final int LOADED_CHUNKS = 4;
	private static final TicketType<ChunkPos> TICKET = TicketType.create("shrinkbeyond:watched", Comparator.comparingLong(ChunkPos::toLong), INTERVAL * 10);

	private Watching() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> {
			if (event.getServer().getTickCount() % INTERVAL == 0) {
				for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
					if (Depth.of(player.level()) == Depth.GAP) {
						watch(player);
					}
				}
			}
		});
	}

	private static void watch(ServerPlayer player) {
		CompoundTag saved = Journey.realSpot(player);
		ServerLevel level = Journey.level(player, saved);
		if (level == null) {
			return;
		}
		Vec3 spot = Journey.spot(saved);
		ChunkPos chunk = new ChunkPos(BlockPos.containing(spot));
		level.getChunkSource().addRegionTicket(TICKET, chunk, LOADED_CHUNKS, chunk);
		// A world without players stops moving after a while.
		level.resetEmptyTime();

		List<Entity> around = Creature.around(level, spot, null);
		for (Entity entity : around) {
			// Mobs stop wandering when no player has been close for a while.
			if (entity instanceof Mob mob) {
				mob.setNoActionTime(0);
			}
		}
		Network.sendTo(player, new Network.Creatures(around.stream().map(Creature::of).toList()));
	}
}
