package shrinkbeyond.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.interact.Touching;

@Mixin(Entity.class)
abstract class TinyBodyEntityMixin {
	/** A player or a car riding a player sits on their shoulder, not on top of their head. */
	@Inject(
		method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void shrinkbeyond$sitOnShoulder(Entity rider, Entity.MoveFunction move, CallbackInfo info) {
		if ((Object) this instanceof Player carrier && (rider instanceof Player || rider instanceof ToyCar)) {
			Vec3 seat = Carrying.seat(carrier, rider);
			move.accept(rider, seat.x, seat.y, seat.z);
			info.cancel();
		}
	}

	@Inject(method = "addPassenger", at = @At("TAIL"))
	private void shrinkbeyond$showNewRider(Entity passenger, CallbackInfo info) {
		this.shrinkbeyond$tellCarrier();
	}

	@Inject(method = "removePassenger", at = @At("TAIL"))
	private void shrinkbeyond$showRiderGone(Entity passenger, CallbackInfo info) {
		this.shrinkbeyond$tellCarrier();
	}

	/** The game tells everyone who rides what, except the player being ridden. */
	@Unique
	private void shrinkbeyond$tellCarrier() {
		if ((Object) this instanceof ServerPlayer carrier && carrier.connection != null) {
			carrier.connection.send(new ClientboundSetPassengersPacket(carrier));
		}
	}

	@Inject(
		method = "checkFallDamage",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V"
		)
	)
	private void shrinkbeyond$landOnIt(double y, boolean onGround, BlockState state, BlockPos pos, CallbackInfo info) {
		Touching.landed((Entity) (Object) this, state, pos);
	}
}
