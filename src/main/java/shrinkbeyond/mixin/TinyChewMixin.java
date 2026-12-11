package shrinkbeyond.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** The last bite and the burp after it are played for everyone at once, so they need seeing to on their own. */
@Mixin({LivingEntity.class, Player.class})
abstract class TinyChewMixin {
	@Redirect(
		method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"
		)
	)
	private void shrinkbeyond$munchTheirSize(Level level, Player except, double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch) {
		Entity self = (Entity) (Object) this;
		if (level instanceof ServerLevel server && (TinySize.isTiny(self) || GiantSize.isGiant(self))) {
			TinyVoices.play(server, self, except, sound, source, volume, pitch);
		} else {
			level.playSound(except, x, y, z, sound, source, volume, pitch);
		}
	}
}
