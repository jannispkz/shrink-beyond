package shrinkbeyond.mixin;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.ShrinkBeyond;

/** The world game tests run in leaves out the worlds of mods, and tiny circuits need theirs, as do some tests of further down. */
@Mixin(GameTestServer.class)
abstract class CircuitTestServerMixin {
	@Redirect(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
	private static WorldDimensions.Complete shrinkbeyond$withHiddenWorld(
		WorldDimensions dimensions, Registry<LevelStem> none, LevelSettings settings, WorldLoader.DataLoadContext context
	) {
		MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
		for (String world : new String[] {"circuits", "gap", "microbes"}) {
			ResourceKey<LevelStem> key = ResourceKey.create(Registries.LEVEL_STEM, ShrinkBeyond.id(world));
			context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM).getOptional(key)
				.ifPresent(stem -> stems.register(key, stem, RegistrationInfo.BUILT_IN));
		}
		return dimensions.bake(stems.freeze());
	}
}
