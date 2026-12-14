package shrinkbeyond.mixin;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.KeyframeTrack;
import net.minecraft.util.KeyframeTrackSampler;
import net.minecraft.world.attribute.LerpFunction;
import net.minecraft.world.attribute.modifier.AttributeModifier;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.giant.SkyBodies;

/** While someone has taken the sun, it stays as dark as at midnight. */
@Mixin(AttributeTrackSampler.class)
abstract class DaylightMixin {
	@Unique
	private static final int shrinkbeyond$DAY = 24000;
	@Unique
	private static final long shrinkbeyond$MIDNIGHT = 18000L;

	@Unique
	private boolean shrinkbeyond$daily;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void shrinkbeyond$goesByTheSun(
		Holder<WorldClock> clock, Optional<Integer> period, AttributeModifier<?, ?> modifier, KeyframeTrack<?> track, LerpFunction<?> lerp, ClockManager clocks, CallbackInfo info
	) {
		this.shrinkbeyond$daily = period.filter(ticks -> ticks == shrinkbeyond$DAY).isPresent();
	}

	/** Villagers go about their day by the clock, all the same. */
	@Redirect(method = {"sampleArgument", "applyTimeBased"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/KeyframeTrackSampler;sample(J)Ljava/lang/Object;"))
	private Object shrinkbeyond$night(KeyframeTrackSampler<?> sampler, long time) {
		if (this.shrinkbeyond$daily && SkyBodies.isGone(true)) {
			Object dark = sampler.sample(shrinkbeyond$MIDNIGHT);
			if (!(dark instanceof Activity)) {
				return dark;
			}
		}
		return sampler.sample(time);
	}
}
