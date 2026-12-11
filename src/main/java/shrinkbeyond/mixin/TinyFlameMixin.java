package shrinkbeyond.mixin;

import java.util.stream.Stream;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.pixel.TinyFlames;
import shrinkbeyond.size.TinySize;

@Mixin(Entity.class)
abstract class TinyFlameMixin {
	/** The game only catches fire from what it finds among the blocks someone stands in. A little flame is one too. */
	@Redirect(method = "move", at = @At(
		value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockStatesIfLoaded(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"
	))
	private Stream<BlockState> shrinkbeyond$littleFlames(Level level, AABB box) {
		BlockState flame = TinySize.fitsInTinyPlaces((Entity) (Object) this) ? TinyFlames.in(level, box) : null;
		Stream<BlockState> states = level.getBlockStatesIfLoaded(box);
		return flame == null ? states : Stream.concat(states, Stream.of(flame));
	}
}
