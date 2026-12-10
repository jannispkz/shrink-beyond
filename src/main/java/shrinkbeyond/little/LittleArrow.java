package shrinkbeyond.little;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** An arrow from a little dispenser. To someone tiny it is as bad as a normal one, to anyone else it is a pinprick. */
public class LittleArrow extends Arrow {
	private static final double SCALE = TinySize.TINY_SCALE;

	public LittleArrow(EntityType<? extends LittleArrow> type, Level level) {
		super(type, level);
	}

	public static void shoot(ServerLevel level, Vec3 from, Direction direction, ItemStack arrow) {
		LittleArrow shot = new LittleArrow(Littles.ARROW.get(), level);
		shot.setPickupItemStack(arrow.copyWithCount(1));
		shot.pickup = Pickup.ALLOWED;
		shot.setPos(from);
		shot.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(), (float) (1.1F * SCALE), 6.0F);
		level.addFreshEntity(shot);
	}

	@Override
	protected double getDefaultGravity() {
		return super.getDefaultGravity() * SCALE;
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return TinyItem.shrink(new ItemStack(Items.ARROW));
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		// The game works out damage from speed, and these fly a sixteenth as fast.
		this.setBaseDamage(TinySize.fitsInTinyPlaces(hit.getEntity()) ? 2.0 / SCALE : 0.5);
		super.onHitEntity(hit);
	}

	@Override
	protected void doPostHurtEffects(LivingEntity target) {
		super.doPostHurtEffects(target);
		if (TinyItem.grow(this.getPickupItemStackOrigin()).is(Items.SPECTRAL_ARROW)) {
			target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0), this.getEffectSource());
		}
	}
}
