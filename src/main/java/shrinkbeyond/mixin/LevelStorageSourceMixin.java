package shrinkbeyond.mixin;

import com.mojang.serialization.Dynamic;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LevelStorageSource.class)
abstract class LevelStorageSourceMixin {
	/** There used to be another small world. The game does not open saves that still mention it. */
	@ModifyVariable(method = "getLevelDataAndDimensions", at = @At("HEAD"), argsOnly = true)
	private static Dynamic<?> shrinkbeyond$forgetCrumbs(Dynamic<?> data) {
		return data.update("WorldGenSettings", settings -> settings.update("dimensions", worlds -> worlds.remove("shrinkbeyond:crumbs")));
	}
}
