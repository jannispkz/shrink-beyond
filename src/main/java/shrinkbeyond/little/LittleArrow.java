package shrinkbeyond.little;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.play.TinyDrops;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A tiny arrow, from a dispenser or a tiny bow. To someone tiny it is as bad as a normal one, to anyone else it is a pinprick. */
public class LittleArrow extends Arrow {
	private static final double SCALE = TinySize.TINY_SCALE;
	/** Shot by something big, so it flies as fast and far as a normal one, only it is small. */
	private static final EntityDataAccessor<Boolean> FAR = SynchedEntityData.defineId(LittleArrow.class, EntityDataSerializers.BOOLEAN);

	/** Whether it is a spectral one, for how it looks. */
	private static final EntityDataAccessor<Boolean> SPECTRAL = SynchedEntityData.defineId(LittleArrow.class, EntityDataSerializers.BOOLEAN);

	public LittleArrow(EntityType<? extends LittleArrow> type, Level level) {
		super(type, level);
	}

	public static void shoot(ServerLevel level, Vec3 from, Direction direction, ItemStack arrow, boolean far) {
		LittleArrow shot = new LittleArrow(Littles.ARROW.get(), level);
		shot.entityData.set(FAR, far);
		shot.setPickupItemStack(arrow.copyWithCount(1));
		shot.pickup = Pickup.ALLOWED;
		shot.setPos(from);
		shot.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(), (float) (1.1F * (far ? 1.0 : SCALE)), 6.0F);
		level.addFreshEntity(shot);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(FAR, false);
		data.define(SPECTRAL, false);
	}

	@Override
	protected double getDefaultGravity() {
		return super.getDefaultGravity() * (this.entityData.get(FAR) ? 1.0 : SCALE);
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return TinyItem.shrink(new ItemStack(Items.ARROW));
	}

	/** A tipped one that loses its potion in the ground is still a tiny arrow. */
	@Override
	protected void setPickupItemStack(ItemStack stack) {
		super.setPickupItemStack(TinyItem.shrink(stack));
		this.entityData.set(SPECTRAL, TinyItem.grow(stack).is(Items.SPECTRAL_ARROW));
	}

	@Override
	public void playerTouch(Player player) {
		if (!TinyDrops.isOverlooked(this.getPickupItemStackOrigin(), player)) {
			super.playerTouch(player);
		}
	}

	public boolean isSpectral() {
		return this.entityData.get(SPECTRAL);
	}

	/** Looks for who is in the way by itself, closer than the game does. */
	@Nullable
	@Override
	protected EntityHitResult findHitEntity(Vec3 from, Vec3 to) {
		return Littles.entityInPath(this, from, to, this::canHitEntity);
	}

	@Override
	protected Collection<EntityHitResult> findHitEntities(Vec3 from, Vec3 to) {
		EntityHitResult first = this.findHitEntity(from, to);
		return first == null ? List.of() : List.of(first);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		// The game works out damage from speed, and these may fly a sixteenth as fast.
		double slow = this.entityData.get(FAR) ? 1.0 : SCALE;
		if (!TinySize.fitsInTinyPlaces(hit.getEntity())) {
			this.setBaseDamage(0.5);
			// So small a flame does not catch on someone this much bigger.
			this.clearFire();
			super.onHitEntity(hit);
			return;
		}
		// So for someone tiny it counts as the speed of a big one, or what Power adds would count for next to nothing.
		this.setBaseDamage(2.0);
		this.setDeltaMovement(this.getDeltaMovement().scale(1.0 / slow));
		super.onHitEntity(hit);
		this.setDeltaMovement(this.getDeltaMovement().scale(slow));
	}

	/** Punch has nothing to throw someone big with. */
	@Override
	protected void doKnockback(LivingEntity target, DamageSource source) {
		if (TinySize.fitsInTinyPlaces(target)) {
			super.doKnockback(target, source);
		}
	}

	@Override
	protected void doPostHurtEffects(LivingEntity target) {
		// A tip's worth of potion is nothing in a big body. A glow is only a mark on them.
		if (TinySize.fitsInTinyPlaces(target)) {
			super.doPostHurtEffects(target);
		}
		if (TinyItem.grow(this.getPickupItemStackOrigin()).is(Items.SPECTRAL_ARROW)) {
			target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0), this.getEffectSource());
		}
	}

	@Override
	public void addAdditionalSaveData(ValueOutput tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Far", this.entityData.get(FAR));
	}

	@Override
	public void readAdditionalSaveData(ValueInput tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(FAR, tag.getBooleanOr("Far", false));
	}
}
