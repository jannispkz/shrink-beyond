package shrinkbeyond.play;

import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.effects.ExplodeEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.giant.Company;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleCushion;
import shrinkbeyond.little.LittleFrame;
import shrinkbeyond.little.LittlePainting;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.LittleTrident;
import shrinkbeyond.size.TinySize;

/** What blows and weapons do when someone or something is not the size the game reckons with. */
public final class Hits {
	/** A blow from something more than this many times as tall as someone tiny goes through their shield. */
	private static final float TOO_BIG_TO_BLOCK = 2.0F;

	private Hits() {
	}

	static void register() {
		ShieldBlockEvent.BUS.addListener(event -> {
			LivingEntity blocker = event.getEntity();
			Entity striker = event.getDamageSource().getDirectEntity();
			if (TinySize.isTiny(blocker) && (striker == null || striker.getBbHeight() > blocker.getBbHeight() * TOO_BIG_TO_BLOCK)) {
				return true;
			}
			return false;
		});
	}

	/** How big a player is next to a normal one. */
	public static double size(Entity entity) {
		return TinySize.scaleOf(entity) * GiantSize.scaleOf(entity);
	}

	/** How big what someone does with a weapon is: less than 1 for tiny hands, and for a tiny weapon in any hands. */
	public static double weaponScale(@Nullable LivingEntity wielder, ItemStack weapon) {
		// Further down, a tiny weapon is the right size for whoever holds it.
		if (wielder != null && Depth.of(wielder.level()) != null) {
			return 1.0;
		}
		if (wielder != null && TinySize.isTiny(wielder)) {
			return TinySize.scaleOf(wielder);
		}
		return TinyItem.isTiny(weapon) ? TinySize.TINY_SCALE : 1.0;
	}

	/**
	 * Whether a blow is far too small to do anything to this. A tiny fist or arrow does not bring down a normal painting,
	 * frame or armour stand, or break up a normal boat or minecart.
	 */
	public static boolean shrugsOff(Entity thing, DamageSource source) {
		Entity striker = source.getDirectEntity();
		if (striker == null || source.isCreativePlayer()
			|| !(TinySize.isTiny(striker) || striker instanceof LittleArrow || striker instanceof LittleTrident || striker instanceof LittleThrown)) {
			return false;
		}
		if (thing instanceof ArmorStand stand) {
			return !LittleStands.isLittle(stand);
		}
		if (thing instanceof BlockAttachedEntity) {
			return !(thing instanceof LittleFrame || thing instanceof LittlePainting || thing instanceof LittleCushion);
		}
		return thing instanceof VehicleEntity && !(thing instanceof LittleBoat || thing instanceof LittleCart);
	}

	/** The game's shockwave around a mace smash, at the size of the mace. It hardly moves what is far bigger. */
	public static void shockwave(Level level, Player player, Entity target, double scale) {
		double reach = MaceItem.SMASH_ATTACK_KNOCKBACK_RADIUS * scale;
		if (level instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.POOF, target.getX(), target.getY(), target.getZ(), 12, reach / 2, 0.0, reach / 2, 0.0);
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(reach), near -> near != player && near != target
			&& !near.isSpectator() && !player.isAlliedTo(near) && target.distanceToSqr(near) <= reach * reach
			&& !(near instanceof TamableAnimal pet && pet.isTame() && Company.isPetOf(pet, player))
			&& !(near instanceof ArmorStand stand && stand.isMarker()))) {
			Vec3 away = near.position().subtract(target.position());
			double budge = Math.min(1.0, EntityTypes.PLAYER.getHeight() * scale / near.getBbHeight());
			double power = (MaceItem.SMASH_ATTACK_KNOCKBACK_RADIUS - away.length() / scale) * 0.7 * (player.fallDistance > 5.0F ? 2 : 1)
				* (1.0 - near.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) * budge;
			if (power > 0.0) {
				Vec3 push = away.normalize().scale(power);
				near.push(push.x, 0.7 * budge, push.z);
				if (near instanceof ServerPlayer pushed) {
					pushed.connection.send(new ClientboundSetEntityMotionPacket(pushed));
				}
			}
		}
	}

	/** An enchantment's blast, such as Wind Burst, as small as the weapon it comes from. It flicks no big levers. */
	public static void burst(ServerLevel level, ExplodeEffect effect, int enchantmentLevel, Vec3 origin, double scale) {
		Vec3 at = origin.add(effect.offset().scale(scale));
		float throwing = effect.knockbackMultiplier().map(value -> value.calculate(enchantmentLevel)).orElse(1.0F);
		level.explode(
			null, null,
			new SimpleExplosionDamageCalculator(false, effect.damageType().isPresent(), Optional.of((float) (throwing * scale)), effect.immuneBlocks()),
			at.x, at.y, at.z, (float) (effect.radius().calculate(enchantmentLevel) * scale), false, Level.ExplosionInteraction.NONE,
			ParticleTypes.SMALL_GUST, ParticleTypes.SMALL_GUST, WeightedList.of(), effect.sound().orElse(null)
		);
	}
}
