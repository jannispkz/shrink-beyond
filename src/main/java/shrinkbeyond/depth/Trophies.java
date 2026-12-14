package shrinkbeyond.depth;

import net.minecraft.util.Prediction;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import shrinkbeyond.net.Network;

/** Small keepsakes for everyone who floats through a hoop with their eyes closed. */
public final class Trophies {
	private static final String COUNT = "shrinkbeyond:trophies";
	/** A hoop needs longer than this to arrive. */
	private static final int SHORTEST_WAIT = 60;

	private static final Map<UUID, Integer> LAST = new HashMap<>();

	private Trophies() {
	}

	private static ItemStack item(int number) {
		return new ItemStack(DepthBlocks.TROPHIES.get(number % DepthBlocks.TROPHIES.size()).get());
	}

	/** What the cabinet looks like after winning this many. */
	public static List<ItemStack> shelf(int count) {
		return IntStream.range(0, DepthBlocks.TROPHIES.size()).mapToObj(slot -> slot < count ? item(slot) : ItemStack.EMPTY).toList();
	}

	public static int newestSlot(int count) {
		return (count - 1) % DepthBlocks.TROPHIES.size();
	}

	/** What stays with a player when they die. Older worlds counted outside of it, which is moved over here. */
	static CompoundTag kept(ServerPlayer player) {
		CompoundTag data = player.getPersistentData();
		CompoundTag kept = data.getCompoundOrEmpty(ServerPlayer.PERSISTED_NBT_TAG);
		data.put(ServerPlayer.PERSISTED_NBT_TAG, kept);
		if (data.contains(COUNT)) {
			kept.putInt(COUNT, Math.max(kept.getIntOr(COUNT, 0), data.getIntOr(COUNT, 0)));
			data.remove(COUNT);
		}
		return kept;
	}

	public static void win(ServerPlayer player) {
		int now = player.level().getServer().getTickCount();
		if (Depth.of(player.level()) != Depth.INSIDE || now - LAST.getOrDefault(player.getUUID(), -SHORTEST_WAIT) < SHORTEST_WAIT) {
			return;
		}
		LAST.put(player.getUUID(), now);
		int count = kept(player).getIntOr(COUNT, 0) + 1;
		kept(player).putInt(COUNT, count);
		player.getInventory().placeItemBackInInventory(item(count - 1), Prediction.SERVER_ONLY);
		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7F, 1.0F);
		Network.sendTo(player, new Network.Trophy(count));
	}
}
