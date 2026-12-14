package shrinkbeyond.interact;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.size.TinyVoices;

/** Digging through a cake is eating it. */
public final class Cakes {
	/** A whole cake is a lot more than seven slices to someone tiny, so it feeds a crowd of them. */
	private static final int PIXELS_PER_FOOD = 16;
	private static final String EATEN = "shrinkbeyond:cake";

	private Cakes() {
	}

	/** Feeds the player what they dug out of a cake, unless they are full. Returns whether they ate any of it. */
	public static boolean eat(ServerPlayer player, List<BlockState> dug) {
		int cake = (int) dug.stream().filter(state -> state.getBlock() instanceof CakeBlock).count();
		if (cake == 0 || player.hasInfiniteMaterials() || !player.canEat(false)) {
			return false;
		}
		int eaten = player.getPersistentData().getIntOr(EATEN, 0) + cake;
		player.getPersistentData().putInt(EATEN, eaten % PIXELS_PER_FOOD);
		if (eaten >= PIXELS_PER_FOOD) {
			player.getFoodData().eat(eaten / PIXELS_PER_FOOD, 0.1F);
			TinyVoices.play(player.level(), player, null, SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 0.5F, 0.9F + player.getRandom().nextFloat() * 0.2F);
		}
		return true;
	}
}
