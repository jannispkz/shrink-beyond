package shrinkbeyond.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;

/** A part of a block that we light ourselves, because the game's way takes too long or looks wrong. */
public interface OwnPart extends BlockStateModelPart {
	void draw(Canvas canvas);
}
