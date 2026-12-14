package shrinkbeyond.little;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.IceBall;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraftforge.event.ForgeEventFactory;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.LittleFire;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A tiny snowball, egg, bottle, pearl, charge or rocket in the air. Each does what the normal one does, to what is small
 * enough to be bothered by it.
 */
public class LittleThrown extends ThrowableItemProjectile {
	private static final double SCALE = TinySize.TINY_SCALE;
	/** How much of what a tiny bottle holds is felt by someone far bigger than it. */
	public static final double WEAK = 1.0 / 8.0;
	/** Shot by something big, so it flies as fast and far as a normal one, only it is small. */
	private static final EntityDataAccessor<Boolean> FAR = SynchedEntityData.defineId(LittleThrown.class, EntityDataSerializers.BOOLEAN);
	/** A rocket set off from the ground, which climbs ever faster. One shot out of something keeps its speed. */
	private static final EntityDataAccessor<Boolean> LAUNCHED = SynchedEntityData.defineId(LittleThrown.class, EntityDataSerializers.BOOLEAN);

	private int life;

	public LittleThrown(EntityType<? extends LittleThrown> type, Level level) {
		super(type, level);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		// The game would stop drawing something this small a few blocks away.
		return distance < 32.0 * 32.0;
	}

	/** Whether a dispenser shoots this, instead of dropping it. */
	public static boolean flies(Item item) {
		return item instanceof ArrowItem || item == Items.SNOWBALL || item == Items.ICE_BALL || item instanceof EggItem || item == Items.EXPERIENCE_BOTTLE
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
		return item == Items.SNOWBALL || item == Items.ICE_BALL || item instanceof EggItem || item == Items.EXPERIENCE_BOTTLE
			|| item == Items.SPLASH_POTION || item == Items.LINGERING_POTION;
	}

	/** A tiny player sets a rocket down, and up it goes. */
	static void launch(ServerLevel level, Player player, ItemStack normal, Vec3 from) {
		if (Depth.of(level) != null) {
			level.addFreshEntity(new FireworkRocketEntity(level, player, from.x, from.y, from.z, normal.copyWithCount(1)));
			return;
		}
		LittleThrown rocket = new LittleThrown(Littles.THROWN.get(), level);
		rocket.setItem(normal.copyWithCount(1));
		rocket.setOwner(player);
		rocket.entityData.set(LAUNCHED, true);
		rocket.setPos(from);
		rocket.setDeltaMovement(
			level.getRandom().triangle(0.0, 0.002297 * SCALE), 0.05 * SCALE, level.getRandom().triangle(0.0, 0.002297 * SCALE)
		);
		level.addFreshEntity(rocket);
		TinyVoices.little(level, null, from, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** Shot out of a tiny crossbow, straight to where it was aimed. */
	static void shootRocket(ServerLevel level, Player player, ItemStack normal, Vec3 way, float speed) {
		if (Depth.of(level) != null) {
			FireworkRocketEntity big = new FireworkRocketEntity(level, normal.copyWithCount(1), player, player.getX(), player.getEyeY() - 0.15, player.getZ(), true);
			big.shoot(way.x, way.y, way.z, speed, 1.0F);
			level.addFreshEntity(big);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
			return;
		}
		LittleThrown rocket = new LittleThrown(Littles.THROWN.get(), level);
		rocket.setItem(normal.copyWithCount(1));
		rocket.setOwner(player);
		rocket.setPos(player.getX(), player.getEyeY() - 0.15 * SCALE, player.getZ());
		rocket.shoot(way.x, way.y, way.z, speed, 1.0F);
		level.addFreshEntity(rocket);
		TinyVoices.little(level, null, player.position(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** A tiny player throws a tiny thing, the way anyone throws the normal one. */
	public static void throwBy(Player player, ItemStack normal) {
		Item item = normal.getItem();
		boolean bottle = item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.EXPERIENCE_BOTTLE;
		float power = item == Items.EXPERIENCE_BOTTLE ? 0.7F : bottle ? 0.5F : 1.5F;
		// Further down it is the player's own size, so it is thrown as the normal one is.
		if (Depth.of(player.level()) != null) {
			Projectile big = fullSize(player, normal.copyWithCount(1));
			big.shootFromRotation(player, player.getXRot(), player.getYRot(), bottle ? -20.0F : 0.0F, power, 1.0F);
			player.level().addFreshEntity(big);
			return;
		}
		LittleThrown thrown = new LittleThrown(Littles.THROWN.get(), player.level());
		thrown.setItem(normal.copyWithCount(1));
		thrown.setOwner(player);
		thrown.setPos(player.getX(), player.getEyeY() - 0.1 * TinySize.scaleOf(player), player.getZ());
		thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), bottle ? -20.0F : 0.0F, (float) (power * SCALE), 1.0F);
		player.level().addFreshEntity(thrown);
	}

	/** The game's own for what someone throws, not on its way yet. */
	private static Projectile fullSize(Player player, ItemStack normal) {
		Level level = player.level();
		Item item = normal.getItem();
		if (item == Items.WIND_CHARGE) {
			return new WindCharge(player, level, player.getX(), player.getEyeY(), player.getZ());
		}
		return item == Items.ENDER_PEARL ? new ThrownEnderpearl(level, player, normal)
			: item == Items.ICE_BALL ? new IceBall(level, player, normal)
			: item instanceof EggItem ? new ThrownEgg(level, player, normal)
			: item == Items.EXPERIENCE_BOTTLE ? new ThrownExperienceBottle(level, player, normal)
			: item == Items.SPLASH_POTION ? new ThrownSplashPotion(level, player, normal)
			: item == Items.LINGERING_POTION ? new ThrownLingeringPotion(level, player, normal)
			: new Snowball(level, player, normal);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(FAR, false);
		data.define(LAUNCHED, false);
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
			: item == Items.SNOWBALL || item == Items.ICE_BALL || item instanceof EggItem || item == Items.ENDER_PEARL ? 0.03 : 0.0;
		return gravity * (this.entityData.get(FAR) ? 1.0 : SCALE);
	}

	@Override
	public void tick() {
		if (this.entityData.get(LAUNCHED)) {
			this.setDeltaMovement(this.getDeltaMovement().multiply(1.15, 1.0, 1.15).add(0.0, 0.04 * SCALE, 0.0));
		}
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
				burst(level, this, this.getItem(), this.getOwner());
				this.discard();
			}
		} else if (this.life > 200 && this.getGravity() == 0.0) {
			this.discard();
		}
	}

	/** Looks for who is in the way by itself, closer than the game does. */
	private void strike() {
		if (this.level().isClientSide()) {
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
		if (item == Items.SNOWBALL || item instanceof EggItem || item == Items.ENDER_PEARL) {
			struck.hurt(this.damageSources().thrown(this, this.getOwner()), 0.0F);
		} else if (item == Items.ICE_BALL) {
			// The faster it goes the more it hurts, by the speed it has for someone its size.
			double speed = this.getDeltaMovement().length() / (this.entityData.get(FAR) ? 1.0 : SCALE);
			struck.hurt(this.damageSources().thrown(this, this.getOwner()), Mth.ceil(speed * 1.3));
		} else if (item == Items.FIRE_CHARGE && !this.level().isClientSide() && TinySize.fitsInTinyPlaces(struck)) {
			struck.igniteForSeconds(5.0F);
			struck.hurt(this.damageSources().thrown(this, this.getOwner()), 5.0F);
		}
	}

	/** A fire charge lights what is little where it lands, or else leaves a flame against it. A bottle of water puts it out. */
	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (this.level() instanceof ServerLevel level && this.isPotion()
			&& this.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER)) {
			BlockPos pixel = Littles.pixelHit(hit);
			BlockPos before = pixel.relative(hit.getDirection());
			LittleFire.douse(level, pixel);
			LittleFire.douse(level, before);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				LittleFire.douse(level, before.relative(side));
			}
		}
		if (this.level() instanceof ServerLevel level && this.getItem().is(Items.FIRE_CHARGE)) {
			BlockPos pixel = Littles.pixelHit(hit);
			if (!LittleFire.catchLight(level, pixel)) {
				LittleFire.kindle(level, pixel.relative(hit.getDirection()));
			}
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (this.entityData.get(FAR)) {
			// It covers more than a block in a moment, so what it does has to happen where it hit and not where it was.
			this.setPos(hit.getLocation().subtract(this.getDeltaMovement().normalize().scale(0.25 * SCALE)));
		}
		Item item = this.getItem().getItem();
		if (this.isPotion()) {
			this.smash(level, hit);
		} else if (item == Items.EXPERIENCE_BOTTLE) {
			this.pieces(level);
			this.sound(level, SoundEvents.SPLASH_POTION_BREAK);
			TinyOrbs.award(level, this.position(), 3 + level.getRandom().nextInt(5) + level.getRandom().nextInt(5));
		} else if (item == Items.WIND_CHARGE) {
			// Just off the wall it hit, or the wall would take all of it.
			Vec3 off = hit instanceof BlockHitResult wall ? Vec3.atLowerCornerOf(wall.getDirection().getUnitVec3i()).scale(0.25 * SCALE) : Vec3.ZERO;
			this.gust(level, hit.getLocation().add(off));
		} else if (item == Items.FIREWORK_ROCKET) {
			burst(level, this, this.getItem(), this.getOwner());
		} else if (item == Items.ENDER_PEARL) {
			this.takeOwnerHere(level, hit);
		} else {
			this.pieces(level);
			if (item == Items.ICE_BALL) {
				TinyVoices.little(level, null, hit.getLocation(), SoundEvents.ICE_BALL_BREAK, SoundSource.NEUTRAL, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
			}
			if (item instanceof EggItem) {
				TinyAnimals.hatch(level, this, this.getItem());
			}
		}
		this.discard();
	}

	/** Where the pearl comes down, its thrower is. It hurts them as much as a big one does. */
	private void takeOwnerHere(ServerLevel level, HitResult hit) {
		if (!(this.getOwner() instanceof ServerPlayer player) || !player.isAlive() || player.isSleeping() || player.level() != level
			|| !player.connection.isAcceptingMessages()) {
			return;
		}
		Vec3 spot = hit.getLocation();
		if (hit instanceof BlockHitResult wall) {
			// Out of what it hit by enough to stand there, or under it when that was a ceiling.
			Direction face = wall.getDirection();
			double half = player.getBbWidth() / 2 + 1.0E-4;
			spot = spot.add(face.getStepX() * half, face == Direction.DOWN ? -player.getBbHeight() : 0.0, face.getStepZ() * half);
		}
		// Someone who grew while it flew needs room for all of them, and stays where they are without it.
		double size = TinySize.scaleAfterChanging(player);
		if (size > TinySize.TINY_SCALE) {
			EntityDimensions body = TinySize.isChanging(player)
				? player.getDefaultDimensions(Pose.STANDING).scale((float) size)
				: player.getDimensions(player.getPose());
			spot = roomNear(player, body, hit, spot);
			if (spot == null) {
				return;
			}
		}
		player.stopRiding();
		player.teleportTo(spot.x, spot.y, spot.z);
		player.resetFallDistance();
		player.hurt(this.damageSources().fall(), 5.0F);
		level.sendParticles(ParticleTypes.PORTAL, spot.x, spot.y, spot.z, 12, SCALE / 2, SCALE, SCALE / 2, 0.02);
		TinyVoices.little(level, null, spot, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** The closest spot near where a pearl hit that a body fits in, with nothing in between, or null. */
	@Nullable
	private static Vec3 roomNear(ServerPlayer player, EntityDimensions body, HitResult hit, Vec3 spot) {
		Vec3 from = hit instanceof BlockHitResult wall
			? hit.getLocation().add(Vec3.atLowerCornerOf(wall.getDirection().getUnitVec3i()).scale(1.0E-3))
			: hit.getLocation();
		int aside = (int) Math.ceil(body.width() * 4) + 2;
		int down = (int) Math.ceil(body.height() * 4);
		Vec3 closest = null;
		double distance = Double.MAX_VALUE;
		for (int x = -aside; x <= aside; x++) {
			for (int y = -down; y <= 4; y++) {
				for (int z = -aside; z <= aside; z++) {
					Vec3 offset = new Vec3(x * 0.25, y * 0.25, z * 0.25);
					Vec3 at = spot.add(offset);
					if (offset.lengthSqr() < distance && player.level().noCollision(player, body.makeBoundingBox(at).deflate(1.0E-5))
						&& player.level().clip(new ClipContext(from, at.add(0.0, body.height() / 2, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
							.getType() == HitResult.Type.MISS) {
						closest = at;
						distance = offset.lengthSqr();
					}
				}
			}
		}
		return closest;
	}

	private boolean isPotion() {
		return this.getItem().is(Items.SPLASH_POTION) || this.getItem().is(Items.LINGERING_POTION);
	}

	private void pieces(ServerLevel level) {
		ParticleOptions pieces = new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(this.getItem()));
		level.sendParticles(pieces, this.getX(), this.getY(), this.getZ(), 6, 0.01, 0.01, 0.01, 0.0);
	}

	private void sound(ServerLevel level, SoundEvent sound) {
		TinyVoices.little(level, null, this.position(), sound, SoundSource.NEUTRAL, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
	}

	/** A splash or a lingering cloud, a sixteenth of the size. */
	private void smash(ServerLevel level, HitResult hit) {
		PotionContents potion = this.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
		this.sound(level, SoundEvents.SPLASH_POTION_BREAK);
		level.sendParticles(
			ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | potion.getColor()),
			this.getX(), this.getY(), this.getZ(), 24, 2 * SCALE, SCALE, 2 * SCALE, 0.0
		);
		Entity struck = hit instanceof EntityHitResult found ? found.getEntity() : null;
		double reach = 4 * SCALE;
		// Someone big only gets a few drops on them.
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(reach),
			entity -> !TinySize.fitsInTinyPlaces(entity) && entity.isAffectedByPotions())) {
			this.douse(level, potion, near, WEAK);
		}
		if (this.getItem().is(Items.LINGERING_POTION) && potion.hasEffects()) {
			AreaEffectCloud cloud = new AreaEffectCloud(level, this.getX(), this.getY(), this.getZ());
			if (this.getOwner() instanceof LivingEntity owner) {
				cloud.setOwner(owner);
			}
			// The game throws a cloud away once it shrinks under half a block, so this one keeps its size.
			cloud.setRadius((float) (3 * SCALE));
			cloud.setDuration(600);
			cloud.setWaitTime(10);
			// So whoever steps in it uses it up, which the big cloud does by shrinking.
			cloud.setDurationOnUse(-100);
			cloud.applyComponentsFromItemStack(this.getItem());
			level.addFreshEntity(cloud);
			return;
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(reach), TinySize::fitsInTinyPlaces)) {
			double distance = near == struck ? 0.0 : Math.sqrt(this.distanceToSqr(near));
			if (distance >= reach) {
				continue;
			}
			if (potion.is(Potions.WATER)) {
				near.extinguishFire();
				continue;
			}
			this.douse(level, potion, near, 1.0 - distance / reach);
		}
	}

	private void douse(ServerLevel level, PotionContents potion, LivingEntity wet, double strength) {
		float lasting = this.getItem().getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F);
		for (MobEffectInstance effect : potion.getAllEffects()) {
			if (effect.getEffect().value().isInstantaneous()) {
				effect.getEffect().value().applyInstantaneousEffect(level, this, this.getOwner(), wet, effect.getAmplifier(), strength);
			} else {
				int duration = effect.mapDuration(ticks -> (int) (strength * ticks * lasting + 0.5));
				MobEffectInstance part = new MobEffectInstance(effect.getEffect(), duration, effect.getAmplifier(), effect.isAmbient(), effect.isVisible());
				if (!part.endsWithin(20)) {
					wet.addEffect(part, this.getEffectSource());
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
				ParticleTypes.GUST_EMITTER_SMALL, ParticleTypes.GUST_EMITTER_LARGE, WeightedList.of(), SoundEvents.WIND_CHARGE_BURST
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
			near.syncVelocity = true;
		}
	}

	/** A firework goes off in the colors of its stars, and hurts whoever is tiny and close when it has any. */
	public static void burst(ServerLevel level, Entity shot, ItemStack stack, @Nullable Entity owner) {
		Fireworks rocket = stack.get(DataComponents.FIREWORKS);
		if (rocket == null || rocket.explosions().isEmpty()) {
			return;
		}
		for (FireworkExplosion star : rocket.explosions()) {
			IntList colors = star.colors();
			for (int i = 0; i < colors.size(); i++) {
				level.sendParticles(
					new DustParticleOptions(colors.getInt(i), 1.0F),
					shot.getX(), shot.getY(), shot.getZ(), 40 / colors.size(), 2 * SCALE, 2 * SCALE, 2 * SCALE, 0.0
				);
			}
		}
		TinyVoices.little(level, null, shot.position(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 2.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
		double reach = 5 * SCALE;
		float damage = 5.0F + 2.0F * rocket.explosions().size();
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, shot.getBoundingBox().inflate(reach), TinySize::fitsInTinyPlaces)) {
			double distance = shot.distanceTo(near);
			if (distance < reach && isInTheOpen(level, shot, near)) {
				near.hurt(shot.damageSources().explosion(shot, owner), damage * (float) Math.sqrt((reach - distance) / reach));
			}
		}
	}

	/** A wall keeps the sparks out, when neither the feet nor the middle can be seen from there, as with a big rocket. */
	private static boolean isInTheOpen(ServerLevel level, Entity shot, LivingEntity near) {
		for (double up : new double[] {0.0, 0.5}) {
			Vec3 to = new Vec3(near.getX(), near.getY(up), near.getZ());
			if (level.clip(new ClipContext(shot.position(), to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shot)).getType() == HitResult.Type.MISS) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void addAdditionalSaveData(ValueOutput tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Far", this.entityData.get(FAR));
		tag.putInt("Life", this.life);
		tag.putBoolean("Launched", this.entityData.get(LAUNCHED));
	}

	@Override
	public void readAdditionalSaveData(ValueInput tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(FAR, tag.getBooleanOr("Far", false));
		this.life = tag.getIntOr("Life", 0);
		this.entityData.set(LAUNCHED, tag.getBooleanOr("Launched", false));
	}
}
