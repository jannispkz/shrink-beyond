package shrinkbeyond.play;

import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponentPatch;
import shrinkbeyond.OldWorlds;
import net.minecraft.util.Unit;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PlaceOnFluidBlockItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCarItem;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.OutOfDispensers;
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

	/** What was special about this one thing, of what a tiny thing does not show. Nearly always there is nothing. */
	private static final RegistryObject<DataComponentType<DataComponentPatch>> KEPT = COMPONENTS.register(
		"kept", () -> DataComponentType.<DataComponentPatch>builder()
			.persistent(DataComponentPatch.CODEC)
			.networkSynchronized(DataComponentPatch.STREAM_CODEC)
			.build()
	);

	/** On one that comes from a world of an older version of the game. See {@link OldWorlds}. */
	private static final RegistryObject<DataComponentType<Unit>> AGED = COMPONENTS.register(
		OldWorlds.AGED, () -> DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build()
	);

	/** What comes with the kind of thing it is, and is nothing special about one of them. */
	private static final Set<DataComponentType<?>> OF_ITS_KIND = Set.of(
		DataComponents.MAX_STACK_SIZE, DataComponents.MAX_DAMAGE, DataComponents.TOOL, DataComponents.FOOD, DataComponents.CONSUMABLE, DataComponents.RARITY,
		DataComponents.JUKEBOX_PLAYABLE, DataComponents.DAMAGE_RESISTANT, DataComponents.USE_REMAINDER
	);

	/**
	 * What makes a thing good for something in the big world, like coal for a furnace, dye for a sheep or bread for a
	 * villager. The big world looks only at this, not at what item it is, and would take tiny things for the real ones.
	 */
	private static final Set<DataComponentType<?>> ONLY_BIG = Set.of(
		DataComponents.ITEM_NAME, DataComponents.ITEM_MODEL, DataComponents.COOKING_FUEL, DataComponents.BREWING_FUEL, DataComponents.COMPOSTABLE,
		DataComponents.VILLAGER_FOOD, DataComponents.DYE, DataComponents.BLOCK_TRANSFORMER, DataComponents.DISPENSE_BEHAVIOR, DataComponents.USE_REMAINDER,
		DataComponents.ENCHANTABLE, DataComponents.PROVIDES_TRIM_MATERIAL, DataComponents.PROVIDES_BANNER_PATTERNS, DataComponents.PROVIDES_POTTERY_PATTERN
	);

	/** How much of its damage a tiny weapon does in normal sized hands. */
	private static final float WEAK = 1.0F / 16.0F;

	private TinyItem() {
		super(new Properties().setId(ITEMS.key("tiny")).dispensed(OutOfDispensers.TINY));
	}

	public static void register(BusGroup group) {
		ITEMS.register(group);
		COMPONENTS.register(group);
		TinyGear.register();
		Hits.register();
		LivingHurtEvent.BUS.addListener(event -> {
			if (event.getSource().getDirectEntity() instanceof Player player && isTooBigFor(player)) {
				event.setAmount(event.getAmount() * WEAK);
			}
		});
		PlayerEvent.BreakSpeed.BUS.addListener(event -> {
			if (isTooBigFor(event.getEntity())) {
				event.setNewSpeed(Math.min(event.getNewSpeed(), 1.0F));
			}
		});
		// Every tiny thing is the same item, so the game would grind two different tools into one.
		GrindstoneEvent.OnPlaceItem.BUS.addListener(event -> {
			if (areDifferent(event.getTopItem(), event.getBottomItem())) {
				return true;
			}
			return false;
		});
		PlayerEvent.HarvestCheck.BUS.addListener(event -> {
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
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		// What animals wear does not come in their size.
		boolean forAnimals = worn != null && (worn.slot() == EquipmentSlot.BODY || worn.slot() == EquipmentSlot.SADDLE);
		// This includes everything that makes a tool a tool and food food.
		tiny.applyComponents(stack.getComponents().filter(type -> !isOnlyBig(type, forAnimals)));
		DataComponentPatch kept = stack.getComponentsPatch().forget(type -> !isOnlyBig(type, forAnimals));
		if (!kept.isEmpty()) {
			tiny.set(KEPT.get(), kept);
		}
		tiny.set(CONTENT.get(), stack.typeHolder());
		return tiny;
	}

	/** These components, but for one from an older version what it would have now if it had been made in this one. */
	public static DataComponentPatch renewed(DataComponentPatch components) {
		if (components.isEmpty() || components.get(DataComponentMap.EMPTY, AGED.get()) == null) {
			return components;
		}
		Holder<Item> content = components.get(DataComponentMap.EMPTY, CONTENT.get());
		DataComponentPatch special = components.forget(type -> type == AGED.get() || type == CONTENT.get() || OF_ITS_KIND.contains(type));
		return content == null ? special : shrink(new ItemStack(content, 1, special)).getComponentsPatch();
	}

	private static boolean isOnlyBig(DataComponentType<?> type, boolean forAnimals) {
		return ONLY_BIG.contains(type) || forAnimals && type == DataComponents.EQUIPPABLE;
	}

	/** The normal sized version of these items. Everything else stays as it is. */
	public static ItemStack grow(ItemStack stack) {
		Holder<Item> content = stack.get(CONTENT.get());
		if (content == null) {
			// One that is not a tiny version of anything, as commands can make, is nothing at all.
			return stack.getItem() instanceof TinyItem ? ItemStack.EMPTY : stack;
		}
		ItemStack normal = new ItemStack(content, stack.getCount());
		normal.applyComponents(stack.getComponentsPatch().forget(type -> type == CONTENT.get() || type == KEPT.get()));
		DataComponentPatch kept = stack.get(KEPT.get());
		if (kept != null) {
			normal.applyComponents(kept);
		}
		return normal;
	}

	/** What crafting or burning one of these leaves behind, such as the bucket of a bucket of lava, as small as it was. */
	public static ItemStack remainder(ItemStack stack) {
		ItemStackTemplate left = grow(stack).getCraftingRemainder();
		return left == null ? ItemStack.EMPTY : shrink(left.create());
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
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		if (isTiny(stack)) {
			grow(stack).getItem().appendHoverText(grow(stack), context, display, lines, flag);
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
			player.sendOverlayMessage(Component.translatable(TinySize.usesTinyThings(player) ? "message.shrinkbeyond.not_yet" : "message.shrinkbeyond.too_small_to_place"));
		}
		InteractionResult travel = TinyHands.useOn(context);
		return travel != null ? travel : InteractionResult.PASS;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!TinySize.usesTinyThings(player)) {
			return InteractionResult.PASS;
		}
		Item content = grow(stack).getItem();
		// A shield an axe knocked down, or another chorus fruit, has to wait as long as a normal one, see TinyCooldownMixin.
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (content instanceof ShieldItem) {
			player.startUsingItem(hand);
			return InteractionResult.CONSUME.heldItemTransformedTo(stack);
		}
		// Looking into deep water there is no block to click, so the bucket or bottle is filled from here.
		if ((content == Items.BUCKET || content == Items.GLASS_BOTTLE) && TinySize.isTiny(player) && !player.isSpectator() && Gardening.scoop(player, hand)) {
			return InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
		}
		if (content instanceof PlaceOnFluidBlockItem && PixelActions.setAfloat(player, hand)) {
			return InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
		}
		if (LittleThrown.isThrowable(content) && TinySize.usesTinyThings(player) && !TinySize.isSpeck(player)) {
			TinyVoices.little(level, null, player.position(), content == Items.ICE_BALL ? SoundEvents.ICE_BALL_THROW : SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
			if (!level.isClientSide()) {
				LittleThrown.throwBy(player, grow(stack));
			}
			stack.consume(1, player);
			return InteractionResult.SUCCESS.heldItemTransformedTo(stack);
		}
		InteractionResult travel = TinyHands.use(level, player, hand);
		if (travel != null) {
			return travel;
		}
		// Potions, milk and honey go down even on a full stomach.
		if (getUseAnimation(stack) == ItemUseAnimation.DRINK) {
			player.startUsingItem(hand);
			return InteractionResult.CONSUME.heldItemTransformedTo(stack);
		}
		return super.use(level, player, hand);
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return grow(stack).getUseAnimation();
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return grow(stack).getUseDuration(user);
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
		return TinyHands.release(stack, level, user, left);
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
		TinyHands.useTick(level, user, stack, left);
	}

	@Override
	public boolean useOnRelease(ItemStack stack) {
		return grow(stack).useOnRelease();
	}


	/** A map in the pockets keeps drawing itself, and a compass notices that its lodestone is gone. */
	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, @Nullable EquipmentSlot slot) {
		if (stack.has(DataComponents.MAP_ID)) {
			TinyHands.carry(stack, level, holder, slot);
		} else if (stack.has(DataComponents.LODESTONE_TRACKER)) {
			grow(stack).getItem().inventoryTick(stack, level, holder, slot);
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
		ItemUseAnimation anim = getUseAnimation(stack);
		if (anim != ItemUseAnimation.EAT && anim != ItemUseAnimation.DRINK) {
			return grow(stack).getItem().finishUsingItem(stack, level, eater);
		}
		ItemStack one = grow(stack).copyWithCount(1);
		Item content = one.getItem();
		ItemStack left = one.finishUsingItem(level, eater);
		stack.consume(1, eater);
		if (left.isEmpty() || left.is(content)) {
			return stack;
		}
		ItemStack empty = shrink(left);
		if (stack.isEmpty()) {
			return empty;
		}
		if (eater instanceof Player player && !player.hasInfiniteMaterials()) {
			player.getInventory().placeItemBackInInventory(empty, Prediction.SERVER_ONLY);
		}
		return stack;
	}

	/** An enchanted book glints at either size. */
	@Override
	public boolean isFoil(ItemStack stack) {
		return isTiny(stack) && grow(stack).hasFoil();
	}

	/** Mended with more of the same, as long as that is tiny too. */
	public static boolean isMendedWith(ItemStack stack, ItemStack material) {
		return isTiny(material) && grow(stack).isValidRepairItem(grow(material));
	}

	/** What is in a box or bundle falls out when it burns or blows up. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		grow(entity.getItem()).getItem().onDestroyed(entity);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		grow(stack).getItem().hurtEnemy(stack, target, attacker);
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


	@Override
	public boolean canPerformAction(ItemStack stack, ToolAction action) {
		// Whoever is big would shear whole sheep and hives with it. What the tiny do with theirs is in HandAnimals and HandTools.
		return action != ToolActions.SHEARS_HARVEST && grow(stack).canPerformAction(action);
	}


	/** Endermen do not mind being looked at through a tiny pumpkin by someone tiny. */
	@Override
	public boolean isMonsterDisguise(ItemStack stack, Player player, Monster monster) {
		return TinySize.usesTinyThings(player) && grow(stack).isMonsterDisguise(player, monster);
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
				player.getInventory().placeItemBackInInventory(player.getItemBySlot(slot).copyAndClear(), Prediction.SERVER_ONLY);
			}
		}
	}

	/** The block these items are made of, or null for everything else. */
	@Nullable
	public static Block blockOf(ItemStack stack) {
		return grow(stack).getItem() instanceof BlockItem item ? item.getBlock() : null;
	}
}
