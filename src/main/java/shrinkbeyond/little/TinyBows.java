package shrinkbeyond.little;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import shrinkbeyond.Saving;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** The tiny bow and crossbow. They are drawn, loaded and shot like the big ones, and take tiny arrows. */
final class TinyBows {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private TinyBows() {
	}

	static InteractionResult useBow(Player player, InteractionHand hand) {
		ItemStack bow = player.getItemInHand(hand);
		if (ammo(player, false).isEmpty()) {
			return InteractionResult.FAIL;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME.heldItemTransformedTo(bow);
	}

	static boolean releaseBow(ItemStack bow, Level level, Player player, int held) {
		float power = BowItem.getPowerForTime(held);
		ItemStack ammo = ammo(player, false);
		if (power < 0.1F || ammo.isEmpty()) {
			return false;
		}
		List<ItemStack> drawn = draw(bow, ammo, player);
		if (level instanceof ServerLevel server) {
			shoot(server, player, player.getUsedItemHand(), bow, drawn, false, power);
		}
		sound(level, player, SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (level.getRandom().nextFloat() * 0.4F + 1.2F) + power * 0.5F);
		return true;
	}

	static InteractionResult useCrossbow(Level level, Player player, InteractionHand hand) {
		ItemStack crossbow = player.getItemInHand(hand);
		ChargedProjectiles loaded = crossbow.get(DataComponents.CHARGED_PROJECTILES);
		if (loaded != null && !loaded.isEmpty()) {
			if (level instanceof ServerLevel server) {
				crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
				shoot(server, player, hand, crossbow, loaded.itemCopies().toList(), true, 1.0F);
				if (player instanceof ServerPlayer shooter) {
					CriteriaTriggers.SHOT_CROSSBOW.trigger(shooter, TinyItem.grow(crossbow));
				}
			}
			return InteractionResult.CONSUME.heldItemTransformedTo(crossbow);
		}
		if (ammo(player, true).isEmpty()) {
			return InteractionResult.FAIL;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME.heldItemTransformedTo(crossbow);
	}

	static boolean releaseCrossbow(ItemStack crossbow, Level level, Player player, int held) {
		ItemStack ammo = ammo(player, true);
		if (held < CrossbowItem.getChargeDuration(crossbow, player) || CrossbowItem.isCharged(crossbow) || ammo.isEmpty()) {
			return false;
		}
		List<ItemStack> drawn = draw(crossbow, ammo, player);
		if (drawn.isEmpty()) {
			return false;
		}
		crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(drawn));
		sound(level, player, SoundEvents.CROSSBOW_LOADING_END.value(), 1.0F, 1.0F / (level.getRandom().nextFloat() * 0.5F + 1.0F) + 0.2F);
		return true;
	}

	/** The creaks of winding it up. */
	static void windCrossbow(ItemStack crossbow, Level level, LivingEntity player, int left) {
		if (level.isClientSide()) {
			return;
		}
		int charge = CrossbowItem.getChargeDuration(crossbow, player);
		int held = crossbow.getUseDuration(player) - left;
		if (held == Mth.ceil(0.2F * charge)) {
			sound(level, player, SoundEvents.CROSSBOW_LOADING_START.value(), 0.5F, 1.0F);
		} else if (held == Mth.ceil(0.5F * charge)) {
			sound(level, player, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.5F, 1.0F);
		}
	}

	private static void sound(Level level, LivingEntity player, SoundEvent sound, float volume, float pitch) {
		TinyVoices.little(level, null, player.position(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	private static boolean isArrow(ItemStack stack) {
		return TinyItem.isTiny(stack) && TinyItem.grow(stack).getItem() instanceof ArrowItem;
	}

	private static boolean isRocket(ItemStack stack) {
		return TinyItem.isTiny(stack) && TinyItem.grow(stack).is(Items.FIREWORK_ROCKET);
	}

	/** What would be shot next, out of the hands first and then the pockets. A crossbow takes a rocket from a hand. */
	private static ItemStack ammo(Player player, boolean crossbow) {
		for (InteractionHand hand : new InteractionHand[] {InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND}) {
			ItemStack held = player.getItemInHand(hand);
			if (isArrow(held) || crossbow && isRocket(held)) {
				return held;
			}
		}
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (isArrow(inventory.getItem(i))) {
				return inventory.getItem(i);
			}
		}
		return player.hasInfiniteMaterials() ? TinyItem.shrink(new ItemStack(Items.ARROW)) : ItemStack.EMPTY;
	}

	/** Takes the shot out of the pockets the way the big bows do, with what their enchantments change about it. */
	private static List<ItemStack> draw(ItemStack weapon, ItemStack ammo, Player player) {
		int shots = 1;
		int cost = 0;
		if (player.level() instanceof ServerLevel level) {
			shots = EnchantmentHelper.processProjectileCount(level, weapon, player, 1);
			cost = player.hasInfiniteMaterials() ? 0 : EnchantmentHelper.processAmmoUse(level, weapon, TinyItem.grow(ammo), 1);
		}
		if (cost > ammo.getCount()) {
			return List.of();
		}
		ItemStack kind = ammo.copy();
		List<ItemStack> drawn = new ArrayList<>(shots);
		for (int i = 0; i < shots; i++) {
			if (i == 0 && cost > 0) {
				drawn.add(ammo.split(cost));
				if (ammo.isEmpty()) {
					player.getInventory().removeItem(ammo);
				}
			} else {
				// Never taken from anywhere, so it cannot be picked up again.
				ItemStack extra = kind.copyWithCount(1);
				extra.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
				drawn.add(extra);
			}
		}
		return drawn;
	}

	private static void shoot(ServerLevel level, Player player, InteractionHand hand, ItemStack weapon, List<ItemStack> drawn, boolean crossbow, float pull) {
		float spread = EnchantmentHelper.processProjectileSpread(level, weapon, player, 0.0F);
		float step = drawn.size() == 1 ? 0.0F : 2.0F * spread / (drawn.size() - 1);
		float first = (drawn.size() - 1) % 2 * step / 2.0F;
		float side = 1.0F;
		float size = Depth.of(level) != null ? 1.0F : SCALE;
		for (int i = 0; i < drawn.size() && !weapon.isEmpty(); i++) {
			ItemStack ammo = drawn.get(i);
			float angle = first + side * ((i + 1) / 2) * step;
			side = -side;
			boolean rocket = isRocket(ammo);
			if (rocket) {
				LittleThrown.shootRocket(level, player, TinyItem.grow(ammo), aim(player, angle), 1.6F * size);
			} else {
				AbstractArrow arrow = arrow(level, player, weapon, ammo);
				if (crossbow) {
					Vec3 way = aim(player, angle);
					arrow.shoot(way.x, way.y, way.z, 3.15F * size, 1.0F);
					arrow.setSoundEvent(SoundEvents.CROSSBOW_HIT);
					sound(level, player, SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F);
				} else {
					arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + angle, 0.0F, 3.0F * pull * size, 1.0F);
				}
				arrow.setCritArrow(pull == 1.0F);
				level.addFreshEntity(arrow);
				arrow.applyOnProjectileSpawned(level, ammo);
			}
			weapon.hurtAndBreak(rocket ? 3 : 1, player, hand.asEquipmentSlot());
		}
	}

	/** Where the player looks, turned aside for the arrows of a spread. */
	private static Vec3 aim(Player player, float angle) {
		Vec3 up = player.getUpVector(1.0F);
		Vector3f way = player.getViewVector(1.0F).toVector3f()
			.rotate(new Quaternionf().setAngleAxis(angle * Mth.DEG_TO_RAD, (float) up.x, (float) up.y, (float) up.z));
		return new Vec3(way);
	}

	/** The game's own arrow, with everything the bow gives it, handed on to a little one. */
	private static AbstractArrow arrow(ServerLevel level, Player player, ItemStack weapon, ItemStack ammo) {
		// It remembers the normal bow, as that is what the game knows how to reward.
		AbstractArrow big = ((ArrowItem) TinyItem.grow(ammo).getItem()).createArrow(level, ammo, player, TinyItem.grow(weapon));
		// Further down it is the player's own size, and still the tiny arrow to pick up.
		if (Depth.of(level) != null) {
			return big;
		}
		LittleArrow arrow = new LittleArrow(Littles.ARROW.get(), level);
		Saving.copy(big, arrow);
		arrow.setOwner(player);
		arrow.setPos(player.getX(), player.getEyeY() - 0.1 * SCALE, player.getZ());
		return arrow;
	}
}
