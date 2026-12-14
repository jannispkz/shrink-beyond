package shrinkbeyond.giant;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerSpawnPhantomsEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.common.util.Result;

/** How giants get on with everyone else: the night, creatures, and what normal potions do to someone that big. */
public final class Company {
	/** Who is getting something this very moment that works on them in full, whatever their size. */
	private static LivingEntity inFull;

	private Company() {
	}

	public static void register() {
		// The game's own rule for coming down on a field, which a careful step down a ledge would set off.
		BlockEvent.FarmlandTrampleEvent.BUS.addListener(event -> {
			if (isCareful(event.getEntity())) {
				return true;
			}
			return false;
		});
		// A giant can never sleep, so nothing comes to punish them for it.
		PlayerSpawnPhantomsEvent.BUS.addListener(event -> {
			if (GiantSize.isGiant(event.getEntity())) {
				event.setResult(Result.DENY);
			}
		});
		// And the ones already out for someone else do not pick them either.
		LivingEvent.LivingVisibilityEvent.BUS.addListener(event -> {
			if (event.getLookingEntity() instanceof Phantom && GiantSize.isGiant(event.getEntity())) {
				event.modifyVisibility(0.0);
			}
		});
		EntityJoinLevelEvent.BUS.addListener(event -> {
			if (!event.getLevel().isClientSide() && (event.getEntity() instanceof Animal || event.getEntity() instanceof AbstractVillager)) {
				PathfinderMob mob = (PathfinderMob) event.getEntity();
				mob.goalSelector.addGoal(1, new FleeGiantGoal(mob));
			}
		});
	}

	/** A giant who crouches treads carefully. Holding the same key to fly down is not crouching. */
	public static boolean isCareful(Entity entity) {
		return entity instanceof Player player && GiantSize.isGiant(player) && player.isShiftKeyDown() && !player.getAbilities().flying;
	}

	/** Around giving someone what a totem or something they wear gives, which is not a sip of anything. */
	public static void giveInFull(LivingEntity target, boolean now) {
		if (!target.level().isClientSide()) {
			inFull = now ? target : null;
		}
	}

	/** Whether this animal or the like belongs to them. */
	public static boolean isPetOf(Entity entity, Player player) {
		return entity instanceof OwnableEntity pet && pet.getOwnerReference() != null && pet.getOwnerReference().matches(player);
	}

	/**
	 * What the world keeps renewing, like the light of a beacon or the dark around a warden. Cut short, it would only
	 * blink.
	 */
	private static boolean isKeptUp(MobEffectInstance effect) {
		// Beacons and conduits mark theirs as ambient. The others have no potion of their own.
		return effect.isAmbient()
			|| effect.is(MobEffects.DARKNESS)
			|| effect.is(MobEffects.MINING_FATIGUE)
			|| effect.is(MobEffects.DOLPHINS_GRACE);
	}

	/** What a normal sip, bite or splash does to a giant: shorter and weaker, the bigger they are. */
	public static MobEffectInstance dose(LivingEntity target, MobEffectInstance effect) {
		double scale = GiantSize.scaleOf(target);
		if (target.level().isClientSide() || scale <= 1.0 || target == inFull || isKeptUp(effect)) {
			return effect;
		}
		// One level less for every size.
		int weaker = (int) Math.round(Math.log(scale) / Math.log(GiantSize.BIG));
		return new MobEffectInstance(
			effect.getEffect(), effect.mapDuration(ticks -> Math.max(1, (int) Math.round(ticks / scale))),
			Math.max(0, effect.getAmplifier() - weaker), effect.isAmbient(), effect.isVisible(), effect.showIcon()
		);
	}
}
