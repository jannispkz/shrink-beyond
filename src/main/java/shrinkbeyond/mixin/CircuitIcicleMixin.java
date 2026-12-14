package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.IcicleBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;

/** Little icicles melt by the light and the heat where they really are. */
@Mixin(IcicleBlock.class)
abstract class CircuitIcicleMixin {
	@Redirect(method = "isTooBright", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelReader;getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I"))
	private int shrinkbeyond$realLight(LevelReader level, LightLayer layer, BlockPos pos) {
		Hidden.Place place = Circuits.isHidden(level) ? Hidden.real(Vec3.atCenterOf(pos)) : null;
		return place != null ? place.level().getBrightness(layer, BlockPos.containing(place.at())) : level.getBrightness(layer, pos);
	}

	@Redirect(method = "wouldMelt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/attribute/EnvironmentAttributeReader;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/core/BlockPos;)Ljava/lang/Object;"))
	private Object shrinkbeyond$realHeat(EnvironmentAttributeReader here, EnvironmentAttribute<?> attribute, BlockPos at, LevelReader level, BlockPos pos) {
		Hidden.Place place = Circuits.isHidden(level) ? Hidden.real(Vec3.atCenterOf(pos)) : null;
		return place != null ? place.level().environmentAttributes().getValue(attribute, place.at()) : here.getValue(attribute, at);
	}
}
