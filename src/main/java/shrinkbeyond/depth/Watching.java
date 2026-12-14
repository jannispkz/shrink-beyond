package shrinkbeyond.depth;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.net.Network;

/**
 * Whoever is between two pixels still sees the place above. What lives there keeps living, even when everyone has left,
 * and the games of those down there hear what it does.
 */
final class Watching {
	private static final int INTERVAL = 4;
	private static final int LOADED_CHUNKS = 4;
	private static final DeferredRegister<TicketType> TICKETS = DeferredRegister.create(Registries.TICKET_TYPE, ShrinkBeyond.ID);
	private static final RegistryObject<TicketType> TICKET = TICKETS.register("watched", () -> new TicketType(INTERVAL * 10, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));

	private Watching() {
	}

	static void register(BusGroup group) {
		TICKETS.register(group);
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> {
			if (event.server().getTickCount() % INTERVAL == 0) {
				for (ServerPlayer player : event.server().getPlayerList().getPlayers()) {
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
		ChunkPos chunk = ChunkPos.containing(BlockPos.containing(spot));
		level.getChunkSource().addTicketWithRadius(TICKET.get(), chunk, LOADED_CHUNKS);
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
