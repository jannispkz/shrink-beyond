package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.little.Littles;
import shrinkbeyond.play.BigCampfire;
import shrinkbeyond.play.TinyItem;

/** Tiny food cooks on a campfire of the normal size, and stays tiny. */
@Mixin(CampfireBlockEntity.class)
abstract class TinyCampfireMixin {
	@Shadow
	@Final
	private int[] cookingProgress;
	@Shadow
	@Final
	private int[] cookingTime;
	@Unique
	private static boolean shrinkbeyond$smokingTiny;

	@ModifyArg(
		method = "placeFood",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/SingleRecipeInput;<init>(Lnet/minecraft/world/item/ItemStack;)V")
	)
	private ItemStack shrinkbeyond$knowTinyFood(ItemStack food) {
		return TinyItem.grow(food);
	}

	@Inject(method = "cookTick", at = @At("HEAD"))
	private static void shrinkbeyond$serveTinyFood(
		ServerLevel level, BlockPos pos, BlockState state, CampfireBlockEntity campfire,
		RecipeManager.CachedCheck<SingleRecipeInput, CampfireCookingRecipe> recipes, CallbackInfo info
	) {
		TinyCampfireMixin fire = (TinyCampfireMixin) (Object) campfire;
		for (int slot = 0; slot < campfire.getItems().size(); slot++) {
			if (TinyItem.isTiny(campfire.getItems().get(slot)) && fire.cookingProgress[slot] + 1 >= fire.cookingTime[slot]) {
				BigCampfire.serve(level, pos, state, campfire, slot);
			}
		}
	}

	/** Looks which food the next puff of smoke comes from. */
	@Redirect(method = "particleTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z"))
	private static boolean shrinkbeyond$lookAtFood(ItemStack food) {
		shrinkbeyond$smokingTiny = TinyItem.isTiny(food);
		return food.isEmpty();
	}

	@ModifyArg(
		method = "particleTick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V")
	)
	private static ParticleOptions shrinkbeyond$smokeALittle(ParticleOptions smoke) {
		return shrinkbeyond$smokingTiny ? Littles.SMOKE.get() : smoke;
	}
}
