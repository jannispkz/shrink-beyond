package shrinkbeyond.client;

import java.util.List;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;

/**
 * Copper grates and spawners built out of little cubes, made by tools/cages.py. Each is over a thousand faces and trial
 * chambers have hundreds of them, so they are only for close up.
 */
final class Cages {
	private static final List<String> MODELS = List.of(
		"copper_grate", "exposed_copper_grate", "weathered_copper_grate", "oxidized_copper_grate", "spawner", "trial_spawner", "trial_spawner_active",
		"trial_spawner_ejecting_reward", "trial_spawner_inactive_ominous", "trial_spawner_active_ominous", "trial_spawner_ejecting_reward_ominous"
	);

	private Cages() {
	}

	static void register(IEventBus bus) {
		bus.addListener((ModelEvent.RegisterAdditional event) -> MODELS.forEach(name -> event.register(location(name))));
	}

	private static ModelResourceLocation location(String name) {
		return new ModelResourceLocation(ShrinkBeyond.id("block/cage/" + name), "standalone");
	}

	/** The detailed model of a cage, or null for anything else. */
	@Nullable
	static ModelResourceLocation of(BlockState state) {
		if (state.is(Blocks.SPAWNER)) {
			return location("spawner");
		}
		// The only blocks of this class are the copper grates.
		if (state.getBlock() instanceof WaterloggedTransparentBlock) {
			String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("waxed_", "");
			return MODELS.contains(name) ? location(name) : null;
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
		return location("trial_spawner" + look + (ominous ? "_ominous" : ""));
	}
}
