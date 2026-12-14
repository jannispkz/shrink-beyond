package shrinkbeyond.client;

import java.util.Locale;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraftforge.client.event.ModelEvent;
import shrinkbeyond.ShrinkBeyond;

/**
 * Looks that blocks of the game only have for us. The game loads models for blocks and nothing else, so these belong to
 * a block that does not exist, with a state for each of them.
 */
enum ExtraModels implements StringRepresentable {
	TURF_GRASS_BLOCK, TURF_PODZOL, TURF_MYCELIUM, TURF_CRIMSON_NYLIUM, TURF_WARPED_NYLIUM,
	COPPER_GRATE, EXPOSED_COPPER_GRATE, WEATHERED_COPPER_GRATE, OXIDIZED_COPPER_GRATE, SPAWNER, TRIAL_SPAWNER, TRIAL_SPAWNER_ACTIVE,
	TRIAL_SPAWNER_EJECTING_REWARD, TRIAL_SPAWNER_INACTIVE_OMINOUS, TRIAL_SPAWNER_ACTIVE_OMINOUS, TRIAL_SPAWNER_EJECTING_REWARD_OMINOUS;

	private static final EnumProperty<ExtraModels> LOOK = EnumProperty.create("look", ExtraModels.class);
	private static final StateDefinition<Block, BlockState> STATES =
		new StateDefinition.Builder<Block, BlockState>(Blocks.AIR).add(LOOK).create(Block::defaultBlockState, BlockState::new);

	static void register() {
		ModelEvent.RegisterModelStateDefinitions.BUS.addListener(event -> event.register(ShrinkBeyond.id("extra"), STATES));
	}

	/** The block that does not exist, with this look. */
	BlockState state() {
		return STATES.any().setValue(LOOK, this);
	}

	BlockStateModel model() {
		return Models.of(this.state());
	}

	@Override
	public String getSerializedName() {
		return this.name().toLowerCase(Locale.ROOT);
	}
}
