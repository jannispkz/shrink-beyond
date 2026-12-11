package shrinkbeyond.mixin;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import shrinkbeyond.giant.GiantSize;

/** Giants cannot sleep, so the night is not made to wait for them. */
@Mixin(SleepStatus.class)
abstract class GiantSleepMixin {
	@ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true)
	private List<ServerPlayer> shrinkbeyond$leaveGiantsOut(List<ServerPlayer> players) {
		return players.stream().filter(player -> !GiantSize.isGiant(player)).toList();
	}
}
