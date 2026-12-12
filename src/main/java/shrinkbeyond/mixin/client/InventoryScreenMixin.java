package shrinkbeyond.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import shrinkbeyond.giant.GiantSize;

@Mixin(InventoryScreen.class)
abstract class InventoryScreenMixin {
	/** The biggest giants are far taller than the part of them the game centres the picture by. */
	@ModifyArg(
		method = "renderEntityInInventoryFollowsMouse",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphics;FFFLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V"
		),
		index = 4
	)
	private static Vector3f shrinkbeyond$centreGiants(
		GuiGraphics graphics, float x, float y, float scale, Vector3f middle, Quaternionf turned, Quaternionf camera, LivingEntity entity
	) {
		return GiantSize.isColossal(entity) ? new Vector3f(middle).add(0.0F, (float) (GiantSize.height(entity) - entity.getBbHeight()) / 2.0F, 0.0F) : middle;
	}
}
