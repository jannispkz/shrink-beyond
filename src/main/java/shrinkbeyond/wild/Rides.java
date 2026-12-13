package shrinkbeyond.wild;

import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.mixin.JumpingAccessor;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * Rabbits, chickens and bees of normal size, which carry someone tiny. They have to be won over first, with what they
 * like to eat, and remember who did. A rabbit hops and leaps, a chicken glides down from anywhere, and a bee flies.
 */
public final class Rides {
	private static final String FRIENDS = "shrinkbeyond:friends";
	/** One bite in three wins them over, as it goes with wolves. */
	private static final int BITES = 3;
	private static final byte HEARTS = 18;
	private static final byte HOP = 1;

	private static final float RABBIT_SPEED = 0.3F;
	private static final double RABBIT_HOP = 0.2;
	private static final double RABBIT_LEAP = 0.62;
	private static final float CHICKEN_SPEED = 0.08F;
	private static final float CHICKEN_GLIDE = 0.27F;
	/** Just high enough to get up on a block. */
	private static final double STEP_UP = 0.45;
	private static final double BEE_SPEED = 0.028;
	private static final double BEE_LIFT = 0.02;

	private Rides() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
			InteractionResult result = use(event.getEntity(), event.getHand(), event.getTarget());
			if (result != null) {
				event.setCanceled(true);
				event.setCancellationResult(result);
			}
		});
		// Whoever carries someone lands on their feet. A rabbit leaps further than it could fall otherwise.
		MinecraftForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
			if (rider(event.getEntity()) != null) {
				event.setCanceled(true);
			}
		});
	}

	/** Whether this is one that carries tiny players. */
	private static boolean isRide(Entity entity) {
		return (entity instanceof Rabbit rabbit && rabbit.getVariant() != Rabbit.Variant.EVIL || entity instanceof Chicken || entity instanceof Bee)
			&& !((Animal) entity).isBaby() && !TinyAnimals.is(entity);
	}

	private static boolean isRider(Player player) {
		return TinySize.isTiny(player) && !TinySize.isSpeck(player) && !player.isSpectator();
	}

	/** Who steers this one, or null when nobody does. */
	@Nullable
	public static Player rider(Entity entity) {
		return entity.getFirstPassenger() instanceof Player player && isRide(entity) && isRider(player) ? player : null;
	}

	/** Null when this is none of our business. */
	@Nullable
	private static InteractionResult use(Player player, InteractionHand hand, Entity target) {
		if (!isRider(player) || !isRide(target) || !target.isAlive() || player.isPassenger()) {
			return null;
		}
		Animal animal = (Animal) target;
		ItemStack held = player.getItemInHand(hand);
		// Tiny food is nothing to them, as for all big animals.
		boolean food = !TinyItem.isTiny(held) && animal.isFood(held);
		if (player.level().isClientSide) {
			// Only the server knows who its friends are, so this is just the hand going out.
			return food ? InteractionResult.SUCCESS : null;
		}
		if (food && !isFriend(animal, player)) {
			feed(player, held, animal);
			return InteractionResult.SUCCESS;
		}
		// A friend with normal food may want to breed them.
		if (food && (animal.getAge() != 0 || animal.canFallInLove())
			|| hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive() || !isFriend(animal, player)
			|| held.is(Items.NAME_TAG) || held.is(Items.LEAD) || held.getItem() instanceof SpawnEggItem
			|| animal.isVehicle() || animal.isLeashed() && animal.getLeashHolder() == player || animal instanceof Bee bee && bee.isAngry()) {
			return null;
		}
		animal.getNavigation().stop();
		animal.setTarget(null);
		return player.startRiding(animal) ? InteractionResult.SUCCESS : null;
	}

	private static void feed(Player player, ItemStack held, Animal animal) {
		ServerLevel level = (ServerLevel) player.level();
		held.consume(1, player);
		animal.playSound(SoundEvents.GENERIC_EAT, 0.5F, 0.9F + level.random.nextFloat() * 0.2F);
		if (level.random.nextInt(BITES) == 0) {
			befriend(animal, player);
			level.broadcastEntityEvent(animal, HEARTS);
		} else {
			level.sendParticles(ParticleTypes.SMOKE, animal.getX(), animal.getY(0.8), animal.getZ(), 7, 0.15, 0.15, 0.15, 0.01);
		}
	}

	public static void befriend(Animal animal, Player player) {
		if (!isFriend(animal, player)) {
			ListTag friends = animal.getPersistentData().getList(FRIENDS, Tag.TAG_INT_ARRAY);
			friends.add(NbtUtils.createUUID(player.getUUID()));
			animal.getPersistentData().put(FRIENDS, friends);
		}
	}

	/** Whether this animal was won over by this player. Only the server knows. */
	public static boolean isFriend(Entity animal, Player player) {
		CompoundTag data = animal.getPersistentData();
		if (!data.contains(FRIENDS, Tag.TAG_LIST)) {
			return false;
		}
		IntArrayTag wanted = NbtUtils.createUUID(player.getUUID());
		return data.getList(FRIENDS, Tag.TAG_INT_ARRAY).contains(wanted);
	}

	/** Where someone sits, from the feet of the animal, or null to leave that to the game. On a rabbit that is its head, between the ears. */
	@Nullable
	public static Vec3 seat(Entity animal, Entity rider) {
		if (!(rider instanceof Player player) || !isRide(animal) || !isRider(player)) {
			return null;
		}
		Vec3 seat = animal instanceof Rabbit ? new Vec3(0.0, 0.454, 0.1)
			: animal instanceof Chicken ? new Vec3(0.0, 0.69, -0.1)
			: new Vec3(0.0, 0.565, 0.0);
		return seat.yRot(-((LivingEntity) animal).yBodyRot * Mth.DEG_TO_RAD);
	}

	/** What of the rider's keys moves the animal along the ground. */
	public static Vec3 input(LivingEntity animal, Player rider) {
		if (animal instanceof Bee) {
			return Vec3.ZERO;
		}
		return new Vec3(rider.xxa * 0.5F, 0.0, rider.zza > 0.0F ? rider.zza : rider.zza * 0.25F);
	}

	public static float speed(LivingEntity animal) {
		if (animal instanceof Chicken) {
			return animal.onGround() ? CHICKEN_SPEED : CHICKEN_GLIDE;
		}
		return RABBIT_SPEED;
	}

	/** Turns it to where the rider looks, and on the side that moves it also makes it hop and fly. */
	public static void steer(Mob animal, Player rider) {
		animal.setYRot(rider.getYRot());
		animal.setXRot(animal instanceof Rabbit ? 0.0F : rider.getXRot() * 0.5F);
		animal.yRotO = animal.yBodyRot = animal.yHeadRot = animal.getYRot();
		boolean jumps = ((JumpingAccessor) rider).shrinkbeyond$isJumping();
		if (animal instanceof Bee) {
			animal.setNoGravity(true);
		}
		if (animal instanceof Rabbit rabbit && !rabbit.level().isClientSide && rabbit.getJumpCompletion(0.0F) == 0.0F && (jumps || isPushed(rider))) {
			// The look and the sound of it. It would otherwise jump once more by itself.
			rabbit.startJumping();
			rabbit.setJumping(false);
			rabbit.level().broadcastEntityEvent(rabbit, HOP);
		}
		if (!animal.isControlledByLocalInstance()) {
			return;
		}

		Vec3 movement = animal.getDeltaMovement();
		if (animal instanceof Bee) {
			Vec3 look = rider.getLookAngle();
			Vec3 push = look.scale(rider.zza > 0.0F ? rider.zza : rider.zza * 0.4F).add(look.yRot(Mth.HALF_PI).multiply(1.0, 0.0, 1.0).scale(rider.xxa * 0.5));
			animal.setDeltaMovement(movement.add(push.scale(BEE_SPEED)).add(0.0, jumps ? BEE_LIFT : 0.0, 0.0));
		} else if (animal.getFluidHeight(FluidTags.WATER) > 0.2) {
			animal.setDeltaMovement(movement.add(0.0, 0.04, 0.0));
		} else if (animal.onGround()) {
			double up = animal.horizontalCollision && isPushed(rider) ? STEP_UP : 0.0;
			if (animal instanceof Rabbit) {
				up = jumps ? RABBIT_LEAP : isPushed(rider) ? Math.max(up, RABBIT_HOP) : 0.0;
			} else if (jumps) {
				up = STEP_UP;
			}
			if (up > 0.0) {
				animal.setDeltaMovement(movement.x, up, movement.z);
				animal.hasImpulse = true;
			}
		}
	}

	private static boolean isPushed(Player rider) {
		return Math.abs(rider.zza) > 0.01F || Math.abs(rider.xxa) > 0.01F;
	}
}
