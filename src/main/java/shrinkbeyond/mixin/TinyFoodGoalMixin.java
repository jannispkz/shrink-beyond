package shrinkbeyond.mixin;

import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import shrinkbeyond.interact.TinyFood;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Animals that follow food. */
@Mixin(TemptGoal.class)
abstract class TinyFoodGoalMixin {
	@Shadow
	@Final
	protected PathfinderMob mob;

	@Shadow
	@Nullable
	protected Player player;

	@SuppressWarnings("unchecked")
	@Redirect(method = "shouldFollow", at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"))
	private boolean shrinkbeyond$smellTinyFood(Predicate<?> food, Object held) {
		return ((Predicate<ItemStack>) food).test(TinyFood.seenBy(this.mob, (ItemStack) held));
	}

	/** A tiny animal comes right up to someone tiny, not just to the couple of blocks that is close for anyone big. */
	@ModifyConstant(method = "tick", constant = @Constant(doubleValue = 6.25))
	private double shrinkbeyond$comeCloser(double gap) {
		double scale = this.shrinkbeyond$closeness();
		return gap * scale * scale;
	}

	/** Paths end a block short, which is a long way for both of them. The last bit is walked straight. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(Lnet/minecraft/world/entity/Entity;D)Z"))
	private boolean shrinkbeyond$walkUp(PathNavigation navigation, Entity to, double speed) {
		if (this.shrinkbeyond$closeness() < 1.0 && this.mob.distanceToSqr(to) < 4.0 && Math.abs(to.getY() - this.mob.getY()) < 0.5
			&& this.mob.hasLineOfSight(to)) {
			navigation.stop();
			this.mob.getMoveControl().setWantedPosition(to.getX(), to.getY(), to.getZ(), speed);
			return true;
		}
		return navigation.moveTo(to, speed);
	}

	@Unique
	private double shrinkbeyond$closeness() {
		return TinyAnimals.is(this.mob) ? TinySize.scaleOf(this.player) : 1.0;
	}
}
