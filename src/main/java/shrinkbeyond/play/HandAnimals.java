package shrinkbeyond.play;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import shrinkbeyond.mixin.MushroomCowAccessor;
import shrinkbeyond.mixin.TinyCatAccessor;
import shrinkbeyond.mixin.TinyWolfAccessor;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/** Tiny shears, buckets, bowls, brushes and dyes on animals and snow golems. The game only knows the normal ones. */
final class HandAnimals {
	/** A fleece is one to three blocks of wool, which is this many snips of one to three tiny ones. */
	private static final int SNIPS_PER_FLEECE = 64;
	private static final String SNIPS = "shrinkbeyond:snips";
	/** A mooshroom is five mushrooms, and a snow golem wears one pumpkin, each worth 64 tiny ones. */
	private static final int MUSHROOMS_PER_SNIP = 5;

	private HandAnimals() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
			if (use(event.getEntity(), event.getHand(), event.getTarget())) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
			}
		});
	}

	private static boolean use(Player player, InteractionHand hand, Entity target) {
		ItemStack held = player.getItemInHand(hand);
		if (!TinyItem.isTiny(held) || !TinySize.isTiny(player) || TinySize.isSpeck(player) || player.isSpectator() || !target.isAlive()) {
			return false;
		}
		Item item = TinyItem.grow(held).getItem();
		// A tiny dye is only enough for an animal its own size.
		if (item instanceof DyeItem dye) {
			return TinyAnimals.is(target) && dye(player, hand, dye, (LivingEntity) target);
		}
		if (item == Items.BRUSH && target instanceof Armadillo armadillo && !armadillo.isBaby()) {
			brush(player, hand, armadillo);
			return true;
		}
		if (target instanceof Sheep sheep && sheep.readyForShearing() && held.canPerformAction(ToolActions.SHEARS_HARVEST)) {
			snip(player, hand, sheep);
			return true;
		}
		if (target instanceof MushroomCow cow && cow.readyForShearing() && held.canPerformAction(ToolActions.SHEARS_HARVEST)) {
			snip(player, hand, cow);
			return true;
		}
		if (target instanceof SnowGolem golem && golem.hasPumpkin() && held.canPerformAction(ToolActions.SHEARS_HARVEST)) {
			snip(player, hand, golem);
			return true;
		}
		if (item == Items.BUCKET && target instanceof Cow cow && !cow.isBaby()) {
			fill(player, hand, target, Items.MILK_BUCKET.getDefaultInstance(), SoundEvents.COW_MILK);
			return true;
		}
		if (item == Items.BUCKET && target instanceof Goat goat && !goat.isBaby()) {
			fill(player, hand, target, Items.MILK_BUCKET.getDefaultInstance(), goat.isScreamingGoat() ? SoundEvents.GOAT_SCREAMING_MILK : SoundEvents.GOAT_MILK);
			return true;
		}
		if (item == Items.BOWL && target instanceof MushroomCow cow && !cow.isBaby()) {
			stew(player, hand, cow);
			return true;
		}
		return false;
	}

	/** A sheep, or the collar of one's own wolf or cat. */
	private static boolean dye(Player player, InteractionHand hand, DyeItem dye, LivingEntity animal) {
		ItemStack held = player.getItemInHand(hand);
		if (animal instanceof Sheep) {
			return dye.interactLivingEntity(held, player, animal, hand).consumesAction();
		}
		if (!(animal instanceof TamableAnimal pet) || !pet.isTame() || !player.getUUID().equals(pet.getOwnerUUID())
			|| !(pet instanceof Wolf wolf && wolf.getCollarColor() != dye.getDyeColor() || pet instanceof Cat cat && cat.getCollarColor() != dye.getDyeColor())) {
			return false;
		}
		if (!player.level().isClientSide) {
			if (pet instanceof Wolf) {
				((TinyWolfAccessor) pet).shrinkbeyond$setCollarColor(dye.getDyeColor());
			} else {
				((TinyCatAccessor) pet).shrinkbeyond$setCollarColor(dye.getDyeColor());
				pet.setPersistenceRequired();
			}
			held.consume(1, player);
		}
		return true;
	}

	/** A tiny brush gets a tiny flake off. */
	private static void brush(Player player, InteractionHand hand, Armadillo armadillo) {
		player.level().playSound(player, armadillo.getX(), armadillo.getY(), armadillo.getZ(), SoundEvents.ARMADILLO_BRUSH, SoundSource.PLAYERS, 0.35F, 1.6F);
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}
		PixelActions.dropTiny(level, near(player, armadillo), new ItemStack(Items.ARMADILLO_SCUTE));
		player.getItemInHand(hand).hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
	}

	/** Where on a big animal someone tiny is working. */
	private static Vec3 near(Player player, Entity animal) {
		AABB body = animal.getBoundingBox();
		Vec3 eye = player.getEyePosition();
		return new Vec3(Mth.clamp(eye.x, body.minX, body.maxX), Mth.clamp(eye.y, body.minY, body.maxY), Mth.clamp(eye.z, body.minZ, body.maxZ));
	}

	/** Takes a little off. The fleece is only gone once as much came off as a normal pair of shears would take. */
	private static void snip(Player player, InteractionHand hand, Sheep sheep) {
		player.level().playSound(player, sheep.getX(), sheep.getY(), sheep.getZ(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 0.35F, 1.6F);
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}
		Item wool = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(sheep.getColor().getName() + "_wool"));
		if (take(player, hand, sheep, new ItemStack(wool, 1 + level.random.nextInt(3)), SNIPS_PER_FLEECE)) {
			sheep.setSheared(true);
		}
	}

	/** Mushrooms come off a few at a time, and once they all did it is a cow. */
	private static void snip(Player player, InteractionHand hand, MushroomCow cow) {
		player.level().playSound(player, cow.getX(), cow.getY(), cow.getZ(), SoundEvents.MOOSHROOM_SHEAR, SoundSource.PLAYERS, 0.35F, 1.6F);
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}
		Item mushroom = cow.getVariant() == MushroomCow.MushroomType.RED ? Items.RED_MUSHROOM : Items.BROWN_MUSHROOM;
		ItemStack shears = player.getItemInHand(hand).copy();
		if (take(player, hand, cow, new ItemStack(mushroom, MUSHROOMS_PER_SNIP), SNIPS_PER_FLEECE)) {
			// What falls off it now all came off already.
			cow.onSheared(player, shears, level, cow.blockPosition(), 0);
		}
	}

	/** The pumpkin comes off a snow golem bit by bit, and off a golem your own size in one go. */
	private static void snip(Player player, InteractionHand hand, SnowGolem golem) {
		player.level().playSound(player, golem.getX(), golem.getY(), golem.getZ(), SoundEvents.SNOW_GOLEM_SHEAR, SoundSource.PLAYERS, 0.35F, 1.6F);
		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}
		int snips = golem.getScale() <= TinySize.TINY_SCALE ? 1 : SNIPS_PER_FLEECE;
		if (take(player, hand, golem, new ItemStack(Items.CARVED_PUMPKIN), snips)) {
			golem.setPumpkin(false);
		}
	}

	/** Drops what one snip gets, and says whether that was the last of them. */
	private static boolean take(Player player, InteractionHand hand, LivingEntity animal, ItemStack piece, int snipsInAll) {
		// It falls from where the shears are, not from the top of the animal.
		PixelActions.dropTiny((ServerLevel) player.level(), near(player, animal), piece);
		int snips = animal.getPersistentData().getInt(SNIPS) + 1;
		boolean done = snips >= snipsInAll;
		animal.getPersistentData().putInt(SNIPS, done ? 0 : snips);
		player.getItemInHand(hand).hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
		return done;
	}

	private static void fill(Player player, InteractionHand hand, Entity animal, ItemStack full, SoundEvent sound) {
		player.level().playSound(player, animal.getX(), animal.getY(), animal.getZ(), sound, SoundSource.PLAYERS, 0.5F, 1.4F);
		player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, TinyItem.shrink(full)));
	}

	/** Mushroom stew, or the odd one when it was fed a flower. */
	private static void stew(Player player, InteractionHand hand, MushroomCow cow) {
		SuspiciousStewEffects effects = ((MushroomCowAccessor) cow).shrinkbeyond$stewEffects();
		ItemStack stew = new ItemStack(effects == null ? Items.MUSHROOM_STEW : Items.SUSPICIOUS_STEW);
		if (effects != null) {
			stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, effects);
			((MushroomCowAccessor) cow).shrinkbeyond$setStewEffects(null);
		}
		fill(player, hand, cow, stew, effects == null ? SoundEvents.MOOSHROOM_MILK : SoundEvents.MOOSHROOM_MILK_SUSPICIOUSLY);
	}
}
