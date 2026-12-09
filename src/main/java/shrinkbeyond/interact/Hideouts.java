package shrinkbeyond.interact;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.HideoutView;
import shrinkbeyond.size.TinySize;

/**
 * Places to hide in and ways through, like chests, hoppers and cauldrons. A tiny player sneaks and right clicks with an
 * empty hand to get in, sneaks to get out, and pops out when someone opens or breaks the thing.
 */
public final class Hideouts {
	private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ShrinkBeyond.ID);

	public static final RegistryObject<EntityType<Hideout>> HIDEOUT = TYPES.register("hideout", () -> EntityType.Builder.<Hideout>of(Hideout::new, MobCategory.MISC)
		.sized(0.05F, 0.05F).noSummon().fireImmune().clientTrackingRange(8).updateInterval(20).build("hideout"));
	public static final RegistryObject<EntityType<InnerLadder>> LADDER = TYPES.register("inner_ladder", () -> EntityType.Builder.<InnerLadder>of(InnerLadder::new, MobCategory.MISC)
		.sized(1.0F / 16.0F, 1.0F / 16.0F).fireImmune().clientTrackingRange(5).updateInterval(Integer.MAX_VALUE).build("inner_ladder"));

	private Hideouts() {
	}

	public static void register(IEventBus bus) {
		TYPES.register(bus);
		// Tiny players look and reach through the compost, to the walls they put their ladders on.
		TinyShapes.gaps(state -> state.getBlock() instanceof ComposterBlock, state -> TinyShapes.carve(TinyShapes.box(2, 2, 2, 14, 16, 14)));
		Hoppers.register();

		// Before anything else gets to do something with the click.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, Hideouts::onUseBlock);
		// There is nothing to reach from in there, but you can still have a snack.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickItem event) -> {
			UseAnim use = event.getItemStack().getUseAnimation();
			if (isHidden(event.getEntity()) && use != UseAnim.EAT && use != UseAnim.DRINK) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.FAIL);
			}
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerInteractEvent.LeftClickBlock event) -> {
			if (isHidden(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerInteractEvent.EntityInteract event) -> {
			if (isHidden(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, (PlayerInteractEvent.EntityInteractSpecific event) -> {
			if (isHidden(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
			if (isHidden(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
			if (isHidden(event.getPlayer())) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((LivingAttackEvent event) -> {
			if (isHidden(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				event.setCanceled(true);
			}
		});

		if (FMLEnvironment.dist == Dist.CLIENT) {
			HideoutView.register(bus);
		}
	}

	public static boolean isHidden(Entity entity) {
		return entity.getVehicle() instanceof Hideout;
	}

	public static boolean isHidingPlace(BlockState state) {
		Block block = state.getBlock();
		return block instanceof AbstractChestBlock<?>
			|| block instanceof BarrelBlock
			|| block instanceof ShulkerBoxBlock
			|| block instanceof DecoratedPotBlock
			|| block instanceof CrafterBlock;
	}

	private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		if (isHidden(player)) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.PASS);
			return;
		}
		Level level = event.getLevel();
		BlockPos pos = event.getPos();
		BlockState state = level.getBlockState(pos);
		if (player.isSpectator() || !isHidingPlace(state)) {
			return;
		}

		if (TinySize.isTiny(player) && player.isSecondaryUseActive() && event.getHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()) {
			// A locked one says so and stays shut for hiding too.
			if (!level.isClientSide && !(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container && !container.canOpen(player))) {
				hide(player, pos);
			}
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
		} else if (!level.isClientSide && opens(player, level, pos, state)) {
			popOut(level, pos, state);
		}
	}

	/** Whether this click opens the block, which sneaking with something in your hands does not. */
	private static boolean opens(Player player, Level level, BlockPos pos, BlockState state) {
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return false;
		}
		// A chest with a block on its lid stays shut.
		return !(state.getBlock() instanceof ChestBlock) || state.getMenuProvider(level, pos) != null;
	}

	/** Puts someone in the block at this spot. */
	static void hide(Player player, BlockPos pos) {
		Level level = player.level();
		Hideout hideout = HIDEOUT.get().create(level);
		if (hideout == null) {
			return;
		}
		hideout.setPos(pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5);
		hideout.setBlock(level.getBlockState(pos).getBlock());
		level.addFreshEntity(hideout);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.clearFire();
		// Forced, because the game does not let someone who sneaks get on anything.
		if (!player.startRiding(hideout, true)) {
			hideout.discard();
			return;
		}
		level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.25F, 1.8F);
	}

	/** Everyone hiding in this block jumps out. */
	private static void popOut(Level level, BlockPos pos, BlockState state) {
		AABB area = new AABB(pos);
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			area = area.minmax(new AABB(pos.relative(ChestBlock.getConnectedDirection(state))));
		}
		level.getEntitiesOfClass(Hideout.class, area.deflate(0.1)).forEach(Hideout::popOut);
	}
}
