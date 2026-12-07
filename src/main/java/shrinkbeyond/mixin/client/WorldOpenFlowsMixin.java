package shrinkbeyond.mixin.client;

import com.mojang.serialization.Lifecycle;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The game warns that a world might break every time it is made or opened, just because a mod added more worlds to it. */
@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
	@Redirect(
		method = "openWorldCheckWorldStemCompatibility",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/WorldData;worldGenSettingsLifecycle()Lcom/mojang/serialization/Lifecycle;")
	)
	private Lifecycle shrinkbeyond$noWarning(WorldData data) {
		return shrinkbeyond$withoutExperimental(data.worldGenSettingsLifecycle());
	}

	@ModifyVariable(method = "confirmWorldCreation", at = @At("HEAD"), argsOnly = true)
	private static Lifecycle shrinkbeyond$withoutExperimental(Lifecycle lifecycle) {
		return lifecycle == Lifecycle.experimental() ? Lifecycle.stable() : lifecycle;
	}
}
