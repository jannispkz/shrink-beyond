package shrinkbeyond.interact;

import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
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
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.HideoutView;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

/**
 * Chests, barrels, shulker boxes, pots and crafters are hollow to someone tiny, with what is stored in them lying on
 * the floor. Sneak and right click with an empty hand to get in. The only way out is through the wall: dig a hole in
 * it, or grow and burst the thing. An open lid is really open. Also the way into cauldrons and such.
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

		TinyShapes.gaps(Hideouts::isHidingPlace, Hideouts::hollow);

		// Before anything else gets to do something with the click.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, Hideouts::onUseBlock);
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player) {
				BlockPos in = around(player);
				if (in != null) {
					welcome(player, in);
				}
			}
		});

		if (FMLEnvironment.dist == Dist.CLIENT) {
			HideoutView.register(bus);
		}
	}

	/** Whether someone is inside a chest or the like. */
	public static boolean isHidden(Entity entity) {
		return around(entity) != null;
	}

	/** The chest or the like that this tiny player is inside, or null. */
	@Nullable
	public static BlockPos around(Entity entity) {
		if (!TinySize.isTiny(entity) || entity.isSpectator()) {
			return null;
		}
		BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() + 0.001, entity.getZ());
		BlockState state = entity.level().getBlockState(pos);
		if (!isHidingPlace(state)) {
			return null;
		}
		Vec3 pixel = entity.position().subtract(Vec3.atLowerCornerOf(pos)).scale(16.0);
		return inside(state).inflate(0.01).contains(pixel) ? pos : null;
	}

	public static boolean isHidingPlace(BlockState state) {
		Block block = state.getBlock();
		return block instanceof AbstractChestBlock<?>
			|| block instanceof BarrelBlock
			|| block instanceof ShulkerBoxBlock
			|| block instanceof DecoratedPotBlock
			|| block instanceof CrafterBlock;
	}

	/** The empty space in one of these, in pixels. The two halves of a double chest are open towards each other. */
	public static AABB inside(BlockState state) {
		if (state.getBlock() instanceof DecoratedPotBlock) {
			return new AABB(2, 1, 2, 14, 15, 14);
		}
		if (!(state.getBlock() instanceof AbstractChestBlock<?>)) {
			return new AABB(1, 1, 1, 15, 15, 15);
		}
		AABB room = new AABB(2, 1, 2, 14, 13, 14);
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			Direction other = ChestBlock.getConnectedDirection(state);
			room = room.expandTowards(other.getStepX() * 2, 0, other.getStepZ() * 2);
		}
		return room;
	}

	private static VoxelShape hollow(BlockState state) {
		VoxelShape outside = state.getBlock() instanceof ShulkerBoxBlock ? Shapes.block() : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		AABB room = inside(state);
		return Shapes.join(outside, TinyShapes.box(room.minX, room.minY, room.minZ, room.maxX, room.maxY, room.maxZ), BooleanOp.ONLY_FIRST);
	}

	private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		Level level = event.getLevel();
		boolean knock = player.isSecondaryUseActive() && event.getHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty();
		BlockPos in = around(player);
		// Through a hole you can use what you reach. But nothing opens from this side, and no click takes you anywhere.
		if (in != null && (isSame(level, in, event.getPos()) || knock && isHidingPlace(level.getBlockState(event.getPos())))) {
			// You can still have a snack.
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.PASS);
			return;
		}
		BlockPos pos = event.getPos();
		BlockState state = level.getBlockState(pos);
		if (player.isSpectator() || !isHidingPlace(state)) {
			return;
		}

		if (TinySize.isTiny(player) && knock) {
			// A locked one says so and stays shut for hiding too.
			if (!level.isClientSide && !(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container && !container.canOpen(player))) {
				enter(player, pos);
			}
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
		} else if (!level.isClientSide && opens(player, level, pos, state)) {
			// To see what is really in there once the lid is up.
			view(level, pos);
			if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
				view(level, pos.relative(ChestBlock.getConnectedDirection(state)));
			}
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

	/** Puts someone on the floor inside the block at this spot, if there is room. */
	static boolean enter(Player player, BlockPos pos) {
		Level level = player.level();
		Vec3 floor = Vec3.atBottomCenterOf(pos).add(0.0, 1.0 / 16.0, 0.0);
		if (!level.noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(floor).deflate(1.0E-6))) {
			return false;
		}
		move(player, floor);
		player.clearFire();
		level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.25F, 1.8F);
		welcome(player, pos);
		return true;
	}

	private static void move(Player player, Vec3 to) {
		player.teleportTo(to.x, to.y, to.z);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
	}

	/** The one that growing up here would burst, or null. */
	@Nullable
	public static BlockPos burstBy(ServerPlayer player) {
		BlockPos in = around(player);
		return in != null && player.mayBuild() && player.level().mayInteract(player, in) ? in : null;
	}

	/** Growing up inside one of these is the end of it. Everything in it falls out. */
	public static void burst(ServerPlayer player, BlockPos in) {
		player.level().destroyBlock(in, true, player);
	}

	/** Whether two spots belong to the same one, like the two halves of a double chest. */
	public static boolean isSame(Level level, BlockPos in, BlockPos other) {
		BlockState state = level.getBlockState(in);
		return in.equals(other) || state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
			&& other.equals(in.relative(ChestBlock.getConnectedDirection(state)));
	}

	/** The thing that shows everyone what is in the one at this spot, made if there is none yet. */
	@Nullable
	static Hideout view(Level level, BlockPos pos) {
		Hideout view = level.getEntitiesOfClass(Hideout.class, new AABB(pos).deflate(0.1)).stream().findFirst().orElse(null);
		if (view == null && !level.isClientSide) {
			view = HIDEOUT.get().create(level);
			if (view != null) {
				view.setPos(Vec3.atCenterOf(pos));
				level.addFreshEntity(view);
			}
		}
		return view;
	}

	/**
	 * Takes pixels out of one of these, or out of a sign, and tells everyone. Returns what each of the pixels was made
	 * of.
	 */
	public static List<BlockState> dig(Level level, BlockEntity entity, PixelRegion region) {
		List<BlockState> gone = Shells.dig(entity, region);
		if (gone.isEmpty()) {
			return gone;
		}
		BlockPos pos = entity.getBlockPos();
		if (Shells.isSign(entity.getBlockState()) && Shells.pixels(level, pos, entity.getBlockState()).count() == 0) {
			level.removeBlock(pos, false);
		} else {
			publish(level, entity);
		}
		return gone;
	}

	/** Gives one of these the holes it was picked up with. */
	public static void restore(Level level, BlockEntity entity, BitSet dug) {
		((Shells.Holder) entity).shrinkbeyond$setDug(dug);
		entity.setChanged();
		publish(level, entity);
	}

	/** Tells everyone where the holes are. */
	private static void publish(Level level, BlockEntity entity) {
		BlockPos pos = entity.getBlockPos();
		BlockState state = entity.getBlockState();
		if (Shells.isSign(state)) {
			level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
		} else {
			Hideout view = view(level, pos);
			if (view != null) {
				view.publish();
			}
		}
	}

	/** Makes sure there is something to see in there, and that it knows who is looking. */
	private static void welcome(Player player, BlockPos pos) {
		Level level = player.level();
		if (level.isClientSide) {
			return;
		}
		Hideout view = view(level, pos);
		if (view != null) {
			view.welcome(player);
		}
	}
}
