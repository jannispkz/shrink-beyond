package shrinkbeyond.play;

import java.util.List;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.size.TinySize;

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
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.HarvestCheck event) -> {
			if (isTooBigFor(event.getEntity()) && event.getTargetBlock().requiresCorrectToolForDrops()) {
				event.setCanHarvest(false);
			}
		});
	}

	private static boolean isTooBigFor(Player player) {
		ItemStack held = player.getMainHandItem();
		return isTiny(held) && held.isDamageableItem() && !TinySize.isTiny(player);
	}

	public static boolean isTiny(ItemStack stack) {
		return stack.has(CONTENT.get());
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
			return stack;
		}
		ItemStack normal = new ItemStack(content, stack.getCount());
		normal.applyComponents(stack.getComponentsPatch().forget(type -> type == CONTENT.get()));
		return normal;
	}

	@Override
	public Component getName(ItemStack stack) {
		return Component.translatable("item.shrinkbeyond.tiny.name", grow(stack).getItem().getName(grow(stack)));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("item.shrinkbeyond.tiny.hint").withStyle(ChatFormatting.GRAY));
	}

	/** Tiny players place tiny blocks before the game gets here, see {@link PixelActions}. */
	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack held = context.getItemInHand();
		if (context.getPlayer() instanceof ServerPlayer player && blockOf(held) != null && !held.has(DataComponents.FOOD)) {
			player.displayClientMessage(Component.translatable(TinySize.isTiny(player) ? "message.shrinkbeyond.not_yet" : "message.shrinkbeyond.too_small_to_place"), true);
		}
		return InteractionResult.PASS;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!TinySize.isTiny(player)) {
			return InteractionResultHolder.pass(stack);
		}
		return grow(stack).getItem() instanceof ArmorItem armour
			? armour.swapWithEquipmentSlot(this, level, player, hand)
			: super.use(level, player, hand);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		return grow(stack).getItem().hurtEnemy(stack, target, attacker);
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		grow(stack).getItem().postHurtEnemy(stack, target, attacker);
	}

	@Override
	public boolean canPerformAction(ItemStack stack, ToolAction action) {
		return grow(stack).canPerformAction(action);
	}

	@Override
	public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
		return grow(stack).getDefaultAttributeModifiers();
	}

	@Nullable
	@Override
	public EquipmentSlot getEquipmentSlot(ItemStack stack) {
		return grow(stack).getItem() instanceof ArmorItem armour ? armour.getEquipmentSlot() : null;
	}

	@Override
	public boolean canEquip(ItemStack stack, EquipmentSlot slot, Entity wearer) {
		return TinySize.isTiny(wearer) && super.canEquip(stack, slot, wearer);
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
