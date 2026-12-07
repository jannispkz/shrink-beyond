package shrinkbeyond.depth.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A one or a zero that changes its mind now and then. Every kind does that at other times. */
public class NumberBlock extends Block {
	public static final int KINDS = 6;
	public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, KINDS - 1);

	public NumberBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(KIND);
	}
}
