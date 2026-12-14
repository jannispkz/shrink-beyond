package shrinkbeyond.mixin;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.size.TinyHop;

@Mixin(TeleportRandomlyConsumeEffect.class)
abstract class TinyChorusMixin {
	@Redirect(method = "apply", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;randomTeleport(DDDZLnet/minecraft/tags/TagKey;)Z"))
	private boolean shrinkbeyond$hopByHeight(LivingEntity eater, double x, double y, double z, boolean particles, TagKey<Block> notOnto) {
		return TinyHop.teleport(eater, x, y, z, particles);
	}
}
