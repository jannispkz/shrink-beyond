package shrinkbeyond.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Copper grates and spawners built out of little cubes, made by tools/cages.py. Each is over a thousand faces and trial
 * chambers have hundreds of them, so they are only for close up.
 */
final class Cages {
	private Cages() {
	}

	/** The detailed model of a cage, or null for anything else. */
	@Nullable
	static ExtraModels of(BlockState state) {
		if (state.is(Blocks.SPAWNER)) {
			return ExtraModels.SPAWNER;
		}
		// The only blocks of this class are the copper grates.
		if (state.getBlock() instanceof WaterloggedTransparentBlock) {
			return named(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("waxed_", ""));
		}
		if (!(state.getBlock() instanceof TrialSpawnerBlock)) {
			return null;
		}
		boolean ominous = state.getValue(TrialSpawnerBlock.OMINOUS);
		TrialSpawnerState now = state.getValue(TrialSpawnerBlock.STATE);
		String look = switch (now) {
			case INACTIVE, COOLDOWN -> ominous ? "_inactive" : "";
			case WAITING_FOR_PLAYERS, ACTIVE, WAITING_FOR_REWARD_EJECTION -> "_active";
			case EJECTING_REWARD -> "_ejecting_reward";
		};
		return named("trial_spawner" + look + (ominous ? "_ominous" : ""));
	}

	@Nullable
	private static ExtraModels named(String name) {
		for (ExtraModels look : ExtraModels.values()) {
			if (look.getSerializedName().equals(name)) {
				return look;
			}
		}
		return null;
	}
}
