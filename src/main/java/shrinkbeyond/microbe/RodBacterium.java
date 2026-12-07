package shrinkbeyond.microbe;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** A friendly green sausage. You can ride it, and it swims wherever you look. */
public class RodBacterium extends Microbe {
	private static final double RIDING_SPEED = 0.045;

	public RodBacterium(EntityType<? extends RodBacterium> type, Level level) {
		super(type, level);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.isVehicle() || player.isSecondaryUseActive()) {
			return super.mobInteract(player, hand);
		}
		if (!this.level().isClientSide) {
			player.startRiding(this);
		}
		return InteractionResult.sidedSuccess(this.level().isClientSide);
	}

	@Nullable
	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player player ? player : super.getControllingPassenger();
	}

	@Override
	protected void tickRidden(Player player, Vec3 input) {
		this.setRot(Mth.approachDegrees(this.getYRot(), player.getYRot(), 12.0F), Mth.approachDegrees(this.getXRot(), player.getXRot(), 8.0F));
		this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
		if (this.isControlledByLocalInstance() && this.isInWater()) {
			Vec3 push = player.getLookAngle().scale(input.z).add(player.getLookAngle().yRot(Mth.HALF_PI).multiply(1.0, 0.0, 1.0).scale(input.x * 0.4));
			this.setDeltaMovement(this.getDeltaMovement().add(push.scale(RIDING_SPEED)));
		}
	}

	@Override
	protected Vec3 getRiddenInput(Player player, Vec3 input) {
		return new Vec3(player.xxa, 0.0, player.zza > 0.0F ? player.zza : player.zza * 0.4F);
	}
}
