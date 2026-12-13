package shrinkbeyond.mixin;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game only says to an eighth of a block where a sound comes from, which is two steps to the side for someone tiny.
 * The rest goes along in the seed, whose only use is to pick one of a few recordings. So the message stays the same.
 */
@Mixin(ClientboundSoundPacket.class)
abstract class ExactSoundMixin {
	@Unique
	private static final int BITS = 7;
	@Unique
	private static final int HALF = 1 << BITS - 1;

	@Shadow
	@Final
	private int x;
	@Shadow
	@Final
	private int y;
	@Shadow
	@Final
	private int z;
	@Shadow
	@Final
	@Mutable
	private long seed;

	@Inject(method = "<init>(Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;DDDFFJ)V", at = @At("RETURN"))
	private void shrinkbeyond$keepTheRest(
		Holder<SoundEvent> sound, SoundSource source, double x, double y, double z, float volume, float pitch, long seed, CallbackInfo info
	) {
		long rest = shrinkbeyond$rest(x, this.x) | shrinkbeyond$rest(y, this.y) << BITS | shrinkbeyond$rest(z, this.z) << 2 * BITS;
		this.seed = seed << 3 * BITS | rest;
	}

	@Inject(method = "getX", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$exactX(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(this.shrinkbeyond$exact(this.x, 0));
	}

	@Inject(method = "getY", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$exactY(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(this.shrinkbeyond$exact(this.y, BITS));
	}

	@Inject(method = "getZ", at = @At("HEAD"), cancellable = true)
	private void shrinkbeyond$exactZ(CallbackInfoReturnable<Double> info) {
		info.setReturnValue(this.shrinkbeyond$exact(this.z, 2 * BITS));
	}

	/** What is lost of a place, from just above -1 to just below 1 of an eighth of a block. */
	@Unique
	private static long shrinkbeyond$rest(double at, int kept) {
		return Math.clamp((long) Math.floor((at * ClientboundSoundPacket.LOCATION_ACCURACY - kept + 1.0) * HALF), 0, 2 * HALF - 1);
	}

	@Unique
	private double shrinkbeyond$exact(int kept, int shift) {
		double rest = ((this.seed >>> shift & 2 * HALF - 1) + 0.5) / HALF - 1.0;
		return (kept + rest) / ClientboundSoundPacket.LOCATION_ACCURACY;
	}
}
