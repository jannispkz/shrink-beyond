package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The full size cart that stands in for a little one while it is drawn. It takes every pixel for a block, so it knows
 * how the little rails under it run and leans along with them. It is never put in the world.
 */
public final class DrawnCart extends Minecart {
	DrawnCart(Level level) {
		super(EntityTypes.MINECART, level);
	}

	/** The rail at this pixel, or air when there is none. */
	public BlockState track(BlockPos pixel) {
		BlockState rail = LittleCart.railAt(this.level(), pixel);
		return rail == null ? Blocks.AIR.defaultBlockState() : rail;
	}
}
