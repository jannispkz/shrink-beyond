package shrinkbeyond.client;

import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.interact.Holes;
import shrinkbeyond.net.Network;

/** Takes in where the holes are and draws the block again. */
public final class HoleView {
	private HoleView() {
	}

	public static void receive(Network.HoleChange change) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		Holes.receive(level, change.pos(), BuiltInRegistries.BLOCK.byId(change.block()), BitSet.valueOf(change.pixels()));
		BlockState state = level.getBlockState(change.pos());
		level.sendBlockUpdated(change.pos(), state, state, Block.UPDATE_IMMEDIATE);
	}
}
