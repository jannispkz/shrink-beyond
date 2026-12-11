package shrinkbeyond.little;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import net.minecraftforge.event.ForgeEventFactory;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * A tiny snowball, egg, bottle, charge or rocket in the air. Each does what the normal one does, to what is small enough
 * to be bothered by it.
 */
public class LittleThrown extends ThrowableItemProjectile {
	private static final double SCALE = TinySize.TINY_SCALE;
	/** Shot by something big, so it flies as fast and far as a normal one, only it is small. */
	private static final EntityDataAccessor<Boolean> FAR = SynchedEntityData.defineId(LittleThrown.class, EntityDataSerializers.BOOLEAN);

	private int life;

	public LittleThrown(EntityType<? extends LittleThrown> type, Level level) {
		super(type, level);
	}

	/** Whether a dispenser shoots this, instead of dropping it. */
	public static boolean flies(Item item) {
		return item instanceof ArrowItem || item == Items.SNOWBALL || item == Items.EGG || item == Items.EXPERIENCE_BOTTLE
			|| item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.FIRE_CHARGE
			|| item == Items.WIND_CHARGE || item == Items.FIREWORK_ROCKET;
	}

	/**
	 * Shoots a tiny thing out of a dispenser. The stack is the tiny one for arrows, which can be picked up again, and
	 * the normal one for everything else.
	 */
	public static void shoot(ServerLevel level, Vec3 from, Vec3 way, ItemStack stack, boolean far) {
		Item item = stack.getItem();
		LittleThrown shot = new LittleThrown(Littles.THROWN.get(), level);
		shot.setItem(stack.copyWithCount(1));
		shot.entityData.set(FAR, far);
		shot.setPos(from);
		float power = 1.1F;
		float spread = 6.0F;
		if (item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.EXPERIENCE_BOTTLE) {
			power = 1.375F;
			spread = 3.0F;
		} else if (item == Items.FIRE_CHARGE || item == Items.WIND_CHARGE) {
			power = 1.0F;
			spread = 6.6667F;
		} else if (item == Items.FIREWORK_ROCKET) {
			power = 0.5F;
			spread = 1.0F;
		}
		double lift = shot.getGravity() > 0.0 ? 0.1 : 0.0;
		shot.shoot(way.x, way.y + lift, way.z, (float) (power * (far ? 1.0 : SCALE)), spread);
		level.addFreshEntity(shot);
	}

	/** Whether tiny players can throw this by hand. */
	public static boolean isThrowable(Item item) {
		return item == Items.SNOWBALL || item == Items.EGG || item == Items.EXPERIENCE_BOTTLE
			|| item == Items.SPLASH_POTION || item == Items.LINGERING_POTION;
	}

	/** A tiny player throws a tiny thing, the way anyone throws the normal one. */
	public static void throwBy(Player player, ItemStack normal) {
		Item item = normal.getItem();
		boolean bottle = item != Items.SNOWBALL && item != Items.EGG;
		LittleThrown thrown = new LittleThrown(Littles.THROWN.get(), player.level());
		thrown.setItem(normal.copyWithCount(1));
		thrown.setOwner(player);
		thrown.setPos(player.getX(), player.getEyeY() - 0.1 * TinySize.scaleOf(player), player.getZ());
		float power = item == Items.EXPERIENCE_BOTTLE ? 0.7F : bottle ? 0.5F : 1.5F;
		thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), bottle ? -20.0F : 0.0F, (float) (power * SCALE), 1.0F);
		player.level().addFreshEntity(thrown);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(FAR, false);
	}

	@Override
	protected Item getDefaultItem() {
		return Items.SNOWBALL;
	}

	@Override
	protected double getDefaultGravity() {
		Item item = this.getItem().getItem();
		double gravity = item == Items.SPLASH_POTION || item == Items.LINGERING_POTION ? 0.05
			: item == Items.EXPERIENCE_BOTTLE ? 0.07
			: item == Items.SNOWBALL || item == Items.EGG ? 0.03 : 0.0;
		return gravity * (this.entityData.get(FAR) ? 1.0 : SCALE);
	}

	@Override
	public void tick() {
		this.strike();
		if (this.isRemoved()) {
			return;
		}
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) {
			return;
		}
		Item item = this.getItem().getItem();
		this.life++;
		if (item == Items.FIREWORK_ROCKET) {
			level.sendParticles(ParticleTypes.FIREWORK, this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
			Fireworks rocket = this.getItem().get(DataComponents.FIREWORKS);
			if (this.life > 10 * (1 + (rocket == null ? 0 : rocket.flightDuration())) + 5) {
				this.burst(level);
				this.discard();
			}
		} else if (this.life > 200 && this.getGravity() == 0.0) {
			this.discard();
		}
	}

	/** Looks for who is in the way by itself, closer than the game does. */
	private void strike() {
		if (this.level().isClientSide) {
			return;
		}
		Vec3 from = this.position();
		Vec3 to = from.add(this.getDeltaMovement());
		HitResult wall = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (wall.getType() != HitResult.Type.MISS) {
			to = wall.getLocation();
		}
		EntityHitResult struck = Littles.entityInPath(this, from, to, super::canHitEntity);
		if (struck != null && !ForgeEventFactory.onProjectileImpact(this, struck)) {
			this.hitTargetOrDeflectSelf(struck);
		}
	}

	/** The game gives everything a third of a block of room to be hit in, which is a lot at this size. */
	@Override
	protected boolean canHitEntity(Entity entity) {
		return false;
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		Item item = this.getItem().getItem();
		Entity struck = hit.getEntity();
		if (item == Items.SNOWBALL || item == Items.EGG) {
			struck.hurt(this.damageSources().thrown(this, this.getOwner()), 0.0F);
		} else if (item == Items.FIRE_CHARGE && !this.level().isClientSide && TinySize.fitsInTinyPlaces(struck)) {
			struck.igniteForSeconds(5.0F);
			struck.hurt(this.damageSources().thrown(this, this.getOwner()), 5.0F);
		}
	}

	/** A fire charge lights little TNT. */
	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (this.level() instanceof ServerLevel level && this.getItem().is(Items.FIRE_CHARGE)) {
			BlockPos pixel = Littles.pixelHit(hit);
			Circuits.ignite(level, PixelLevel.blockOf(pixel), PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15));
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		Item item = this.getItem().getItem();
		if (item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
			this.smash(level, hit);
		} else if (item == Items.EXPERIENCE_BOTTLE) {
			this.pieces(level);
			this.sound(level, SoundEvents.SPLASH_POTION_BREAK);
			ExperienceOrb.award(level, this.position(), 3 + level.random.nextInt(5) + level.random.nextInt(5));
		} else if (item == Items.WIND_CHARGE) {
			// Just off the wall it hit, or the wall would take all of it.
			Vec3 off = hit instanceof BlockHitResult wall ? Vec3.atLowerCornerOf(wall.getDirection().getNormal()).scale(0.25 * SCALE) : Vec3.ZERO;
			this.gust(level, hit.getLocation().add(off));
		} else if (item == Items.FIREWORK_ROCKET) {
			this.burst(level);
		} else {
			this.pieces(level);
			if (item == Items.EGG) {
				TinyAnimals.hatch(level, this);
			}
		}
		this.discard();
	}

	private void pieces(ServerLevel level) {
		ParticleOptions pieces = new ItemParticleOption(ParticleTypes.ITEM, this.getItem());
		level.sendParticles(pieces, this.getX(), this.getY(), this.getZ(), 6, 0.01, 0.01, 0.01, 0.0);
	}

	private void sound(ServerLevel level, SoundEvent sound) {
		level.playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL, 0.35F, 1.6F);
	}

	/** A splash or a lingering cloud, a sixteenth of the size. Only what is tiny gets wet from a splash. */
	private void smash(ServerLevel level, HitResult hit) {
		PotionContents potion = this.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
		this.sound(level, SoundEvents.SPLASH_POTION_BREAK);
		level.sendParticles(
			ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | potion.getColor()),
			this.getX(), this.getY(), this.getZ(), 24, 2 * SCALE, SCALE, 2 * SCALE, 0.0
		);
		if (this.getItem().is(Items.LINGERING_POTION) && potion.hasEffects()) {
			AreaEffectCloud cloud = new AreaEffectCloud(level, this.getX(), this.getY(), this.getZ());
			if (this.getOwner() instanceof LivingEntity owner) {
				cloud.setOwner(owner);
			}
			// The game throws a cloud away once it shrinks under half a block, so this one keeps its size.
			cloud.setRadius((float) (3 * SCALE));
			cloud.setWaitTime(10);
			cloud.setPotionContents(potion);
			level.addFreshEntity(cloud);
			return;
		}
		Entity struck = hit instanceof EntityHitResult found ? found.getEntity() : null;
		double reach = 4 * SCALE;
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(reach), TinySize::fitsInTinyPlaces)) {
			double distance = near == struck ? 0.0 : Math.sqrt(this.distanceToSqr(near));
			if (distance >= reach) {
				continue;
			}
			if (potion.is(Potions.WATER)) {
				near.extinguishFire();
				continue;
			}
			double strength = 1.0 - distance / reach;
			for (MobEffectInstance effect : potion.getAllEffects()) {
				if (effect.getEffect().value().isInstantenous()) {
					effect.getEffect().value().applyInstantenousEffect(this, this.getOwner(), near, effect.getAmplifier(), strength);
				} else {
					int duration = effect.mapDuration(ticks -> (int) (strength * ticks + 0.5));
					MobEffectInstance part = new MobEffectInstance(effect.getEffect(), duration, effect.getAmplifier(), effect.isAmbient(), effect.isVisible());
					if (!part.endsWithin(20)) {
						near.addEffect(part, this.getEffectSource());
					}
				}
			}
		}
	}

	/** Blows tiny things about, and flicks little levers, buttons and doors. */
	private void gust(ServerLevel level, Vec3 at) {
		BlockPos pixel = BlockPos.containing(at.scale(PixelGrid.SIZE));
		BlockPos block = PixelLevel.blockOf(pixel);
		ServerLevel hidden = Circuits.ready(level, block, PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15));
		if (hidden != null) {
			Vec3 there = Vec3.atLowerCornerOf(Hidden.of(level.dimension(), block))
				.add(at.scale(PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(block).scale(PixelGrid.SIZE)));
			hidden.explode(
				null, null, new SimpleExplosionDamageCalculator(true, false, Optional.empty(), Optional.empty()),
				there.x, there.y, there.z, 1.2F, false, Level.ExplosionInteraction.TRIGGER,
				ParticleTypes.GUST_EMITTER_SMALL, ParticleTypes.GUST_EMITTER_LARGE, SoundEvents.WIND_CHARGE_BURST
			);
		}
		level.sendParticles(ParticleTypes.SMALL_GUST, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
		this.sound(level, SoundEvents.WIND_CHARGE_BURST.value());
		double reach = 2.4 * SCALE;
		AABB around = AABB.ofSize(at, 2 * reach, 2 * reach, 2 * reach);
		for (Entity near : level.getEntities(this, around, entity -> entity instanceof ItemEntity || TinySize.isTiny(entity))) {
			Vec3 away = near.getBoundingBox().getCenter().subtract(at);
			double strength = 1.0 - away.length() / (2 * reach);
			if (strength <= 0.0 || away.lengthSqr() < 1.0E-8) {
				continue;
			}
			// Twice as hard as a jump, which is how far the big one throws.
			double push = near instanceof LivingEntity living ? 2 * living.getAttributeValue(Attributes.JUMP_STRENGTH) : 0.4 * SCALE;
			near.setDeltaMovement(near.getDeltaMovement().add(away.normalize().scale(strength * push)));
			near.hurtMarked = true;
		}
	}

	/** A firework goes off in the colors of its stars, and hurts whoever is tiny and close when it has any. */
	private void burst(ServerLevel level) {
		Fireworks rocket = this.getItem().get(DataComponents.FIREWORKS);
		if (rocket == null || rocket.explosions().isEmpty()) {
			return;
		}
		for (FireworkExplosion star : rocket.explosions()) {
			IntList colors = star.colors();
			for (int i = 0; i < colors.size(); i++) {
				level.sendParticles(
					new DustParticleOptions(Vec3.fromRGB24(colors.getInt(i)).toVector3f(), 1.0F),
					this.getX(), this.getY(), this.getZ(), 40 / colors.size(), 2 * SCALE, 2 * SCALE, 2 * SCALE, 0.0
				);
			}
		}
		this.sound(level, SoundEvents.FIREWORK_ROCKET_BLAST);
		double reach = 5 * SCALE;
		float damage = 5.0F + 2.0F * rocket.explosions().size();
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(reach), TinySize::fitsInTinyPlaces)) {
			double distance = this.distanceTo(near);
			if (distance < reach) {
				near.hurt(this.damageSources().explosion(this, this.getOwner()), damage * (float) Math.sqrt((reach - distance) / reach));
			}
		}
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Far", this.entityData.get(FAR));
		tag.putInt("Life", this.life);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(FAR, tag.getBoolean("Far"));
		this.life = tag.getInt("Life");
	}
}
