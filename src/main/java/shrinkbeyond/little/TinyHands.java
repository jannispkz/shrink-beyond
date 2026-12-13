package shrinkbeyond.little;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * What a tiny player does with tiny things that shoot, fly or take them somewhere. {@link TinyItem} asks here. Further
 * down these things are the player's own size, so what they shoot and throw there goes as the normal ones do.
 */
public final class TinyHands {
	private static final double SCALE = TinySize.TINY_SCALE;

	private TinyHands() {
	}

	static void register() {
		// A tiny trident does as much to someone tiny as a big one does, and pricks anyone else.
		MinecraftForge.EVENT_BUS.addListener((LivingHurtEvent event) -> {
			if (event.getSource().getDirectEntity() instanceof LittleTrident && !TinySize.fitsInTinyPlaces(event.getEntity())) {
				event.setAmount((float) (event.getAmount() * SCALE));
			}
		});
		// And a normal bow, crossbow or trident, or anything thrown, is far too big and heavy for someone tiny.
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> {
			if (TinySize.usesTinyThings(event.getEntity()) && isTooBigToUse(event.getItemStack())) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
		// Whoever crouches does not use a block but what is in their hand, and a compass only knows whole lodestones.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickBlock event) -> {
			Player player = event.getEntity();
			if (player.isSecondaryUseActive() && player.mayBuild() && linkCompass(event.getItemStack(), player, event.getPos())) {
				event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
				event.setCanceled(true);
			}
		});
		TinyLeads.register();
	}

	private static boolean isTooBigToUse(ItemStack stack) {
		Item item = stack.getItem();
		return item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem
			|| item instanceof SnowballItem || item instanceof EggItem || item instanceof ThrowablePotionItem
			|| item instanceof ExperienceBottleItem || item instanceof EnderpearlItem || item instanceof WindChargeItem;
	}

	/** Using what is in the hand. Null for everything this has no say about. */
	@Nullable
	public static InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		if (!TinySize.usesTinyThings(player) || TinySize.isSpeck(player) || player.isSpectator()) {
			return null;
		}
		ItemStack stack = player.getItemInHand(hand);
		Item item = TinyItem.grow(stack).getItem();
		if (item == Items.BOW) {
			return TinyBows.useBow(player, hand);
		}
		if (item == Items.CROSSBOW) {
			return TinyBows.useCrossbow(level, player, hand);
		}
		if (item == Items.ENDER_PEARL) {
			return toss(level, player, stack, item, SoundEvents.ENDER_PEARL_THROW, 20);
		}
		if (item == Items.WIND_CHARGE) {
			return toss(level, player, stack, item, SoundEvents.WIND_CHARGE_THROW, 10);
		}
		if (item == Items.FIREWORK_ROCKET && player.isFallFlying()) {
			// The game's own rocket, which pushes by the size of who it pushes.
			if (!level.isClientSide) {
				level.addFreshEntity(new FireworkRocketEntity(level, stack.copyWithCount(1), player));
			}
			stack.consume(1, player);
			return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
		}
		if (item == Items.TRIDENT) {
			return raiseTrident(player, hand);
		}
		if (item == Items.FISHING_ROD) {
			return fish(level, player, hand);
		}
		if (item == Items.MAP) {
			return startMap(level, player, stack);
		}
		if (item == Items.SPYGLASS || item == Items.WRITABLE_BOOK || item == Items.WRITTEN_BOOK) {
			return item.use(level, player, hand);
		}
		if (item instanceof ElytraItem elytra) {
			return elytra.swapWithEquipmentSlot(stack.getItem(), level, player, hand);
		}
		if (item instanceof BoatItem && TinySize.isTiny(player) && LittleBoat.place(level, player, stack)) {
			stack.consume(1, player);
			return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
		}
		return null;
	}

	/** Using what is in the hand on a block. Null for everything this has no say about. */
	@Nullable
	public static InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		if (player == null || !TinySize.usesTinyThings(player) || TinySize.isSpeck(player)) {
			return null;
		}
		ItemStack stack = context.getItemInHand();
		Item item = TinyItem.grow(stack).getItem();
		// Ties what is on the lead to a fence, starts brushing what is looked at, or marks a banner on a map.
		if (item == Items.LEAD || item == Items.BRUSH || item == Items.FILLED_MAP) {
			return item.useOn(context);
		}
		if (item == Items.COMPASS && context.getLevel().getBlockState(context.getClickedPos()).is(Blocks.LODESTONE)) {
			bind(player, stack, context.getClickedPos());
			return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
		}
		if (item != Items.FIREWORK_ROCKET) {
			return null;
		}
		if (context.getLevel() instanceof ServerLevel level) {
			Vec3 out = Vec3.atLowerCornerOf(context.getClickedFace().getNormal()).scale(0.15 * SCALE);
			LittleThrown.launch(level, player, TinyItem.grow(stack), context.getClickLocation().add(out));
		}
		stack.consume(1, player);
		return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
	}

	/** Links a compass of the player's own size to what is left of a big lodestone. Returns false for everything else. */
	public static boolean linkCompass(ItemStack held, Player player, BlockPos pos) {
		if (!TinyItem.grow(held).is(Items.COMPASS) || TinyItem.isTiny(held) != TinySize.usesTinyThings(player) || TinySize.isSpeck(player)
			|| !(player.level().getBlockEntity(pos) instanceof PixelBlockEntity pixels) || !pixels.grid().isDugLodestone()) {
			return false;
		}
		if (!player.level().isClientSide) {
			bind(player, held, pos);
		}
		return true;
	}

	/**
	 * Points a tiny compass at the lodestone here. The game would hand back a normal compass for one of a stack, so this
	 * does it by the same rule itself.
	 */
	public static void bind(Player player, ItemStack held, BlockPos lodestone) {
		Level level = player.level();
		level.playSound(null, lodestone, SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1.0F, 1.0F);
		if (player instanceof ServerPlayer server) {
			// The game only counts a normal compass for its advancement, and only a whole big lodestone.
			CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(server, lodestone, TinyItem.grow(held));
			if (!level.getBlockState(lodestone).is(Blocks.LODESTONE)) {
				AdvancementHolder home = server.server.getAdvancements().get(ResourceLocation.withDefaultNamespace("nether/use_lodestone"));
				if (home != null) {
					home.value().criteria().keySet().forEach(criterion -> server.getAdvancements().award(home, criterion));
				}
			}
		}
		LodestoneTracker tracker = new LodestoneTracker(Optional.of(GlobalPos.of(level.dimension(), lodestone)), true);
		if (!player.hasInfiniteMaterials() && held.getCount() == 1) {
			held.set(DataComponents.LODESTONE_TRACKER, tracker);
			return;
		}
		ItemStack bound = held.copyWithCount(1);
		held.consume(1, player);
		bound.set(DataComponents.LODESTONE_TRACKER, tracker);
		if (!player.getInventory().add(bound)) {
			player.drop(bound, false);
		}
	}

	/** Letting go of what was being drawn, raised or looked through. */
	public static void release(ItemStack stack, Level level, LivingEntity user, int left) {
		if (!(user instanceof Player player) || !TinySize.usesTinyThings(player)) {
			return;
		}
		Item item = TinyItem.grow(stack).getItem();
		int held = stack.getUseDuration(user) - left;
		if (item == Items.BOW) {
			TinyBows.releaseBow(stack, level, player, held);
		} else if (item == Items.CROSSBOW) {
			TinyBows.releaseCrossbow(stack, level, player, held);
		} else if (item == Items.TRIDENT) {
			throwTrident(stack, level, player, held);
		} else if (item == Items.SPYGLASS) {
			item.releaseUsing(stack, level, user, left);
		}
	}

	public static void useTick(Level level, LivingEntity user, ItemStack stack, int left) {
		if (!TinySize.usesTinyThings(user)) {
			return;
		}
		Item item = TinyItem.grow(stack).getItem();
		if (item instanceof CrossbowItem) {
			TinyBows.windCrossbow(stack, level, user, left);
		} else if (item == Items.BRUSH) {
			item.onUseTick(level, user, stack, left);
		}
	}

	public static boolean canGlide(ItemStack stack, LivingEntity wearer) {
		return TinySize.usesTinyThings(wearer) && TinyItem.grow(stack).getItem() instanceof ElytraItem && ElytraItem.isFlyEnabled(stack);
	}

	/** A tiny map fills in as it is carried about, like any other. */
	public static void carry(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
		if (TinyItem.grow(stack).getItem() instanceof MapItem map) {
			map.inventoryTick(stack, level, holder, slot, selected);
			// The game only sends what is on a map for the big item.
			if (holder instanceof ServerPlayer player) {
				Packet<?> update = map.getUpdatePacket(stack, level, player);
				if (update != null) {
					player.connection.send(update);
				}
			}
		}
	}

	private static void sound(Level level, Player player, SoundEvent sound, float volume, float pitch) {
		TinyVoices.little(level, null, player.position(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	private static void throwSound(Level level, Player player, SoundEvent sound, float volume) {
		sound(level, player, sound, volume, 0.4F / (level.random.nextFloat() * 0.4F + 0.8F));
	}

	/** A pearl or a wind charge, which take a moment before the next one. The big ones wait along with them. */
	private static InteractionResultHolder<ItemStack> toss(Level level, Player player, ItemStack stack, Item item, SoundEvent sound, int wait) {
		if (player.getCooldowns().isOnCooldown(item)) {
			return InteractionResultHolder.fail(stack);
		}
		throwSound(level, player, sound, 0.5F);
		if (!level.isClientSide) {
			LittleThrown.throwBy(player, TinyItem.grow(stack));
		}
		player.getCooldowns().addCooldown(item, wait);
		stack.consume(1, player);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	private static InteractionResultHolder<ItemStack> raiseTrident(Player player, InteractionHand hand) {
		ItemStack trident = player.getItemInHand(hand);
		if (trident.getDamageValue() >= trident.getMaxDamage() - 1
			|| EnchantmentHelper.getTridentSpinAttackStrength(trident, player) > 0.0F && !player.isInWaterOrRain()) {
			return InteractionResultHolder.fail(trident);
		}
		player.startUsingItem(hand);
		return InteractionResultHolder.consume(trident);
	}

	private static void throwTrident(ItemStack trident, Level level, Player player, int held) {
		float spin = EnchantmentHelper.getTridentSpinAttackStrength(trident, player);
		if (held < 10 || trident.getDamageValue() >= trident.getMaxDamage() - 1 || spin > 0.0F && !player.isInWaterOrRain()) {
			return;
		}
		SoundEvent sound = EnchantmentHelper.pickHighestLevel(trident, EnchantmentEffectComponents.TRIDENT_SOUND)
			.orElse(SoundEvents.TRIDENT_THROW).value();
		if (level instanceof ServerLevel server) {
			trident.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
			if (spin == 0.0F && !trident.isEmpty()) {
				LittleTrident.throwBy(server, player, trident);
				if (!player.hasInfiniteMaterials()) {
					player.getInventory().removeItem(trident);
				}
			}
		}
		if (spin > 0.0F) {
			// Riptide. A push is a sixteenth as strong on someone tiny by itself.
			Vec3 way = player.getViewVector(1.0F).scale(spin);
			player.push(way.x, way.y, way.z);
			player.startAutoSpinAttack(20, 8.0F, trident);
			if (player.onGround()) {
				player.move(MoverType.SELF, new Vec3(0.0, 1.2 * player.getScale(), 0.0));
			}
		}
		sound(level, player, sound, 1.0F, 1.0F);
	}

	private static InteractionResultHolder<ItemStack> fish(Level level, Player player, InteractionHand hand) {
		ItemStack rod = player.getItemInHand(hand);
		if (player.fishing != null) {
			throwSound(level, player, SoundEvents.FISHING_BOBBER_RETRIEVE, 1.0F);
			if (!level.isClientSide) {
				rod.hurtAndBreak(player.fishing.retrieve(rod), player, LivingEntity.getSlotForHand(hand));
			}
		} else {
			throwSound(level, player, SoundEvents.FISHING_BOBBER_THROW, 0.5F);
			if (level instanceof ServerLevel server) {
				LittleHook.cast(server, player, rod);
			}
		}
		return InteractionResultHolder.sidedSuccess(rod, level.isClientSide);
	}

	private static InteractionResultHolder<ItemStack> startMap(Level level, Player player, ItemStack empty) {
		if (level.isClientSide) {
			return InteractionResultHolder.success(empty);
		}
		empty.consume(1, player);
		sound(level, player, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.0F, 1.0F);
		ItemStack map = TinyItem.shrink(MapItem.create(level, player.getBlockX(), player.getBlockZ(), (byte) 0, true, false));
		if (empty.isEmpty()) {
			return InteractionResultHolder.consume(map);
		}
		if (!player.getInventory().add(map.copy())) {
			player.drop(map, false);
		}
		return InteractionResultHolder.consume(empty);
	}
}
