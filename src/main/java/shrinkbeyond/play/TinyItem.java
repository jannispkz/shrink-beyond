package shrinkbeyond.play;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCarItem;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.TinyHands;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * Any other item, but tiny. Tiny players dig these out of the world, and craft with them. It is an item of its own, so
 * furnaces, villagers and everything else made for normal items never mistake one for the real thing.
 */
public final class TinyItem extends Item {
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ShrinkBeyond.ID);
	private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ShrinkBeyond.ID);

	private static final RegistryObject<TinyItem> ITEM = ITEMS.register("tiny", TinyItem::new);
	private static final RegistryObject<DataComponentType<Holder<Item>>> CONTENT = COMPONENTS.register(
		"tiny", () -> DataComponentType.<Holder<Item>>builder()
			.persistent(BuiltInRegistries.ITEM.holderByNameCodec())
			.networkSynchronized(ByteBufCodecs.holderRegistry(Registries.ITEM))
			.build()
	);

	/** How much of its damage a tiny weapon does in normal sized hands. */
	private static final float WEAK = 1.0F / 16.0F;

	private TinyItem() {
		super(new Properties());
	}

	public static void register(IEventBus bus) {
		ITEMS.register(bus);
		COMPONENTS.register(bus);
		TinyGear.register();
		Hits.register();
		MinecraftForge.EVENT_BUS.addListener((LivingHurtEvent event) -> {
			if (event.getSource().getDirectEntity() instanceof Player player && isTooBigFor(player)) {
				event.setAmount(event.getAmount() * WEAK);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.BreakSpeed event) -> {
			if (isTooBigFor(event.getEntity())) {
				event.setNewSpeed(Math.min(event.getNewSpeed(), 1.0F));
			}
		});
		// Every tiny thing is the same item, so the game would grind two different tools into one.
		MinecraftForge.EVENT_BUS.addListener((GrindstoneEvent.OnPlaceItem event) -> {
			if (areDifferent(event.getTopItem(), event.getBottomItem())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.HarvestCheck event) -> {
			if (isTooBigFor(event.getEntity()) && event.getTargetBlock().requiresCorrectToolForDrops()) {
				event.setCanHarvest(false);
			}
		});
	}

	private static boolean isTooBigFor(Player player) {
		return isTooBigFor(player, player.getMainHandItem());
	}

	/** Whether this is a tiny tool, which gets somebody big no further than a bare hand. */
	static boolean isTooBigFor(Player player, ItemStack held) {
		return isTiny(held) && held.isDamageableItem() && !TinySize.usesTinyThings(player);
	}

	public static boolean isTiny(ItemStack stack) {
		return stack.has(CONTENT.get());
	}

	/** Whether these are tiny versions of two different things. */
	public static boolean areDifferent(ItemStack first, ItemStack second) {
		return isTiny(first) && isTiny(second) && grow(first).getItem() != grow(second).getItem();
	}

	/** The same items, but tiny. */
	public static ItemStack shrink(ItemStack stack) {
		if (stack.isEmpty() || isTiny(stack)) {
			return stack;
		}
		ItemStack tiny = new ItemStack(ITEM.get(), stack.getCount());
		// This includes everything that makes a tool a tool and food food.
		tiny.applyComponents(stack.getComponents());
		tiny.set(CONTENT.get(), stack.getItemHolder());
		return tiny;
	}

	/** The normal sized version of these items. Everything else stays as it is. */
	public static ItemStack grow(ItemStack stack) {
		Holder<Item> content = stack.get(CONTENT.get());
		if (content == null) {
			// One that is not a tiny version of anything, as commands can make, is nothing at all.
			return stack.getItem() instanceof TinyItem ? ItemStack.EMPTY : stack;
		}
		ItemStack normal = new ItemStack(content, stack.getCount());
		normal.applyComponents(stack.getComponentsPatch().forget(type -> type == CONTENT.get()));
		return normal;
	}

	/** Whether this, at any size, goes into something that can be carried around with what is in it. */
	public static boolean fitsInItems(ItemStack stack) {
		return grow(stack).getItem().canFitInsideContainerItems();
	}

	@Override
	public Component getName(ItemStack stack) {
		return Component.translatable("item.shrinkbeyond.tiny.name", grow(stack).getItem().getName(grow(stack)));
	}

	/** What a potion does, what is in a box, who wrote a book and so on. */
	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		if (isTiny(stack)) {
			grow(stack).getItem().appendHoverText(grow(stack), context, lines, flag);
		}
	}

	/** The picture of what is in a bundle. */
	@Override
	public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
		return isTiny(stack) ? grow(stack).getTooltipImage() : Optional.empty();
	}

	/** Tiny players place tiny blocks before the game gets here, see {@link PixelActions}. */
	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack held = context.getItemInHand();
		if (context.getPlayer() != null && TinySize.isTiny(context.getPlayer()) && grow(held).getItem() instanceof ToyCarItem car) {
			return car.useOn(context);
		}
		if (context.getPlayer() instanceof ServerPlayer player && blockOf(held) != null && !held.has(DataComponents.FOOD)) {
			player.displayClientMessage(Component.translatable(TinySize.usesTinyThings(player) ? "message.shrinkbeyond.not_yet" : "message.shrinkbeyond.too_small_to_place"), true);
		}
		InteractionResult travel = TinyHands.useOn(context);
		return travel != null ? travel : InteractionResult.PASS;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!TinySize.usesTinyThings(player)) {
			return InteractionResultHolder.pass(stack);
		}
		Item content = grow(stack).getItem();
		// A shield an axe knocked down, or another chorus fruit, has to wait as long as a normal one, see TinyGearPlayerMixin.
		if (player.getCooldowns().isOnCooldown(content)) {
			return InteractionResultHolder.fail(stack);
		}
		if (content instanceof ShieldItem) {
			player.startUsingItem(hand);
			return InteractionResultHolder.consume(stack);
		}
		// Looking into deep water there is no block to click, so the bucket or bottle is filled from here.
		if ((content == Items.BUCKET || content == Items.GLASS_BOTTLE) && TinySize.isTiny(player) && !player.isSpectator() && Gardening.scoop(player, hand)) {
			return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
		}
		if (content instanceof PlaceOnWaterBlockItem && PixelActions.setAfloat(player, hand)) {
			return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
		}
		if (LittleThrown.isThrowable(content) && TinySize.usesTinyThings(player) && !TinySize.isSpeck(player)) {
			TinyVoices.little(level, null, player.position(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F, 0.4F / (level.random.nextFloat() * 0.4F + 0.8F));
			if (!level.isClientSide) {
				LittleThrown.throwBy(player, grow(stack));
			}
			stack.consume(1, player);
			return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
		}
		InteractionResultHolder<ItemStack> travel = TinyHands.use(level, player, hand);
		if (travel != null) {
			return travel;
		}
		// Potions, milk and honey go down even on a full stomach.
		if (getUseAnimation(stack) == UseAnim.DRINK) {
			player.startUsingItem(hand);
			return InteractionResultHolder.consume(stack);
		}
		return content instanceof ArmorItem armour
			? armour.swapWithEquipmentSlot(this, level, player, hand)
			: super.use(level, player, hand);
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return grow(stack).getUseAnimation();
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return grow(stack).getUseDuration(user);
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
		TinyHands.release(stack, level, user, left);
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
		TinyHands.useTick(level, user, stack, left);
	}

	@Override
	public boolean useOnRelease(ItemStack stack) {
		return grow(stack).useOnRelease();
	}

	@Override
	public boolean canElytraFly(ItemStack stack, LivingEntity wearer) {
		return TinyHands.canGlide(stack, wearer);
	}

	@Override
	public boolean elytraFlightTick(ItemStack stack, LivingEntity wearer, int ticks) {
		return grow(stack).getItem().elytraFlightTick(stack, wearer, ticks);
	}

	/** A map in the pockets keeps drawing itself, and a compass notices that its lodestone is gone. */
	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
		if (stack.has(DataComponents.MAP_ID)) {
			TinyHands.carry(stack, level, holder, slot, selected);
		} else if (stack.has(DataComponents.LODESTONE_TRACKER)) {
			grow(stack).getItem().inventoryTick(stack, level, holder, slot, selected);
		}
	}

	/** Zooming out or locking a map is only done once it is made. */
	@Override
	public void onCraftedPostProcess(ItemStack stack, Level level) {
		grow(stack).getItem().onCraftedPostProcess(stack, level);
	}

	/** Food does what the normal one does, and an empty bowl or bottle stays tiny. */
	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
		// Only food and drink are gone once used. A spyglass lowered after a long look is still there.
		UseAnim anim = getUseAnimation(stack);
		if (anim != UseAnim.EAT && anim != UseAnim.DRINK) {
			return grow(stack).getItem().finishUsingItem(stack, level, eater);
		}
		ItemStack one = grow(stack).copyWithCount(1);
		Item content = one.getItem();
		ItemStack left = content.finishUsingItem(one, level, eater);
		stack.consume(1, eater);
		if (left.isEmpty() || left.is(content)) {
			return stack;
		}
		ItemStack empty = shrink(left);
		if (stack.isEmpty()) {
			return empty;
		}
		if (eater instanceof Player player && !player.hasInfiniteMaterials()) {
			player.getInventory().placeItemBackInInventory(empty);
		}
		return stack;
	}

	/** An enchanted book glints at either size. */
	@Override
	public boolean isFoil(ItemStack stack) {
		return isTiny(stack) && grow(stack).hasFoil();
	}

	/** Mended with more of the same, as long as that is tiny too. */
	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack material) {
		ItemStack normal = grow(stack);
		return isTiny(material) && normal.getItem().isValidRepairItem(normal, grow(material));
	}

	/** What is in a box or bundle falls out when it burns or blows up. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		grow(entity.getItem()).getItem().onDestroyed(entity);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		return grow(stack).getItem().hurtEnemy(stack, target, attacker);
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		grow(stack).getItem().postHurtEnemy(stack, target, attacker);
	}

	/** A tiny mace smashes too. The game does not say which stack it asks for, but the blow does. */
	@Override
	public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
		ItemStack weapon = source.getWeaponItem();
		return weapon != null && isTiny(weapon) ? grow(weapon).getItem().getAttackDamageBonus(target, damage, source) : 0.0F;
	}

	/** A tiny sword catches only what is as close to the target as the sword is long. */
	@Override
	public AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
		double scale = TinySize.scaleOf(player);
		return target.getBoundingBox().inflate(scale, 0.25 * scale, scale);
	}

	/** Tiny axes knock tiny shields aside, as big ones do with big ones. */
	@Override
	public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
		return isTiny(shield) && grow(stack).canDisableShield(grow(shield), entity, attacker);
	}

	@Override
	public boolean canPerformAction(ItemStack stack, ToolAction action) {
		return grow(stack).canPerformAction(action);
	}

	@Override
	public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
		return grow(stack).getDefaultAttributeModifiers();
	}

	/**
	 * Armour, wings, pumpkins, heads and shields are worn where the normal ones are. Not what animals wear: the game takes
	 * this answer without asking whether somebody has such a slot, and what an armour stand was given would be gone.
	 */
	@Nullable
	@Override
	public EquipmentSlot getEquipmentSlot(ItemStack stack) {
		Equipable worn = isTiny(stack) ? Equipable.get(grow(stack)) : null;
		return worn != null && worn.getEquipmentSlot() != EquipmentSlot.BODY ? worn.getEquipmentSlot() : null;
	}

	/** Endermen do not mind being looked at through a tiny pumpkin by someone tiny. */
	@Override
	public boolean isEnderMask(ItemStack stack, Player player, EnderMan enderman) {
		return TinyGear.counts(stack, Items.CARVED_PUMPKIN, player);
	}

	/** Tiny leather boots walk on powder snow like any others. */
	@Override
	public boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
		return grow(stack).canWalkOnPowderedSnow(wearer);
	}

	/** Piglins like tiny gold on someone tiny as much as any. */
	@Override
	public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
		return TinySize.usesTinyThings(wearer) && grow(stack).makesPiglinsNeutral(wearer);
	}

	@Override
	public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity wearer) {
		return TinySize.usesTinyThings(wearer) && super.canEquip(stack, slot, wearer);
	}

	/** Nobody can keep tiny armour on while they grow. */
	public static void takeOffArmour(ServerPlayer player) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.isArmor() && isTiny(player.getItemBySlot(slot))) {
				player.getInventory().placeItemBackInInventory(player.getItemBySlot(slot).copyAndClear());
			}
		}
	}

	/** The block these items are made of, or null for everything else. */
	@Nullable
	public static Block blockOf(ItemStack stack) {
		return grow(stack).getItem() instanceof BlockItem item ? item.getBlock() : null;
	}
}
