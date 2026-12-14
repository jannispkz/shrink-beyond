package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.HideoutView;
import shrinkbeyond.config.Settings;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.mixin.ContainerLockAccessor;
import shrinkbeyond.pixel.PixelGrid;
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
		.sized(0.05F, 0.05F).noSummon().fireImmune().clientTrackingRange(8).updateInterval(20).build(TYPES.key("hideout")));
	public static final RegistryObject<EntityType<InnerLadder>> LADDER = TYPES.register("inner_ladder", () -> EntityType.Builder.<InnerLadder>of(InnerLadder::new, MobCategory.MISC)
		.sized(1.0F / 16.0F, 1.0F / 16.0F).fireImmune().clientTrackingRange(5).updateInterval(Integer.MAX_VALUE).build(TYPES.key("inner_ladder")));

	/** Where everyone tiny last stood outside one of these. Kept with those who leave the game inside one. */
	private static final Map<UUID, Stood> STOOD = new HashMap<>();
	private static final String STOOD_TAG = "shrinkbeyond:stood";
	/** How far from the middle of a side there may be room to get out. */
	private static final double[] SPOTS = {0.0, -3.0 / 16.0, 3.0 / 16.0, -6.0 / 16.0, 6.0 / 16.0};

	private record Stood(ResourceKey<Level> world, Vec3 at) {
	}

	private Hideouts() {
	}

	public static void register(BusGroup group) {
		TYPES.register(group);
		// Tiny players look and reach through the compost, to the walls they put their ladders on.
		TinyShapes.gaps(state -> state.getBlock() instanceof ComposterBlock, state -> TinyShapes.carve(TinyShapes.box(2, 2, 2, 14, 16, 14)));
		Hoppers.register();

		TinyShapes.gaps(Hideouts::isHidingPlace, Hideouts::hollow);

		// Before anything else gets to do something with the click.
		PlayerInteractEvent.RightClickBlock.BUS.addListener(Priority.HIGH, Hideouts::onUseBlock);
		TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
			if (event.player() instanceof ServerPlayer player) {
				BlockPos in = around(player);
				if (in != null && !letOut(player, in)) {
					welcome(player, in);
				} else if (in == null && player.onGround() && TinySize.isTiny(player)) {
					STOOD.put(player.getUUID(), new Stood(player.level().dimension(), player.position()));
				}
			}
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> saveStood(event.getEntity()));
		// A server that stops saves everybody first, and not all of them leave the usual way after that.
		ServerStoppingEvent.BUS.addListener(event -> event.getServer().getPlayerList().getPlayers().forEach(Hideouts::saveStood));
		PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
			CompoundTag data = event.getEntity().getPersistentData();
			if (data.contains(STOOD_TAG)) {
				CompoundTag tag = data.getCompoundOrEmpty(STOOD_TAG);
				data.remove(STOOD_TAG);
				STOOD.put(event.getEntity().getUUID(), new Stood(
					event.getEntity().level().dimension(), new Vec3(tag.getDoubleOr("X", 0.0), tag.getDoubleOr("Y", 0.0), tag.getDoubleOr("Z", 0.0))
				));
			}
		});

		if (FMLEnvironment.dist == Dist.CLIENT) {
			HideoutView.register();
		}
	}

	/** Where somebody who leaves from inside a chest has to come out, which is saved right after this. */
	private static void saveStood(Player player) {
		Stood stood = STOOD.remove(player.getUUID());
		if (stood != null && isHidden(player) && stood.world() == player.level().dimension()) {
			CompoundTag tag = new CompoundTag();
			tag.putDouble("X", stood.at().x);
			tag.putDouble("Y", stood.at().y);
			tag.putDouble("Z", stood.at().z);
			player.getPersistentData().put(STOOD_TAG, tag);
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

	/** Whether the game draws this one anew every time, with its lid and all, and not as a part of the land. */
	public static boolean isDrawnAlone(BlockState state) {
		return isHidingPlace(state) && !(state.getBlock() instanceof BarrelBlock) && !(state.getBlock() instanceof CrafterBlock);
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

	private static boolean onUseBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity();
		Level level = event.getLevel();
		boolean knock = player.isSecondaryUseActive() && event.getHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty();
		BlockPos in = around(player);
		// Through a hole you can use what you reach. But nothing opens from this side, and no click takes you anywhere.
		if (in != null && (isSame(level, in, event.getPos()) || knock && isHidingPlace(level.getBlockState(event.getPos())))) {
			// You can still have a snack.
			event.setCancellationResult(InteractionResult.PASS);
			return true;
		}
		BlockPos pos = event.getPos();
		BlockState state = level.getBlockState(pos);
		if (player.isSpectator() || !isHidingPlace(state)) {
			return false;
		}

		if (TinySize.isTiny(player) && knock) {
			if (!level.isClientSide()) {
				enter(player, pos);
			}
			event.setCancellationResult(InteractionResult.SUCCESS);
			return true;
		} else if (!level.isClientSide() && opens(player, level, pos, state)) {
			// To see what is really in there once the lid is up.
			view(level, pos);
			if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
				view(level, pos.relative(ChestBlock.getConnectedDirection(state)));
			}
		}
		return false;
	}

	/** Whether this click opens the block, which sneaking with something in your hands does not. */
	private static boolean opens(Player player, Level level, BlockPos pos, BlockState state) {
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return false;
		}
		// A chest with a block on its lid stays shut.
		return !(state.getBlock() instanceof ChestBlock) || state.getMenuProvider(level, pos) != null;
	}

	/**
	 * Puts someone on the floor inside the block at this spot, if there is room. A locked one says so and stays shut for
	 * hiding too, and so does one that they could never dig their way out of.
	 */
	static boolean enter(Player player, BlockPos pos) {
		Level level = player.level();
		if (level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container && !container.canOpen(player)
			|| !player.mayBuild() || !Protection.letsChange(player, pos)) {
			return false;
		}
		Vec3 floor = Vec3.atBottomCenterOf(pos).add(0.0, 1.0 / 16.0, 0.0);
		if (!level.noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(floor).deflate(1.0E-6))) {
			return false;
		}
		move(player, floor);
		player.clearFire();
		level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, level.getRandom().nextFloat() * 0.1F + 0.9F);
		welcome(player, pos);
		return true;
	}

	/**
	 * Someone who may not dig does not get in by knocking, but can still fall in when a friend opens the lid under them.
	 * Once it is shut again they are put back outside.
	 */
	private static boolean letOut(ServerPlayer player, BlockPos in) {
		Level level = player.level();
		BlockState state = level.getBlockState(in);
		BlockPos other = state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
			? in.relative(ChestBlock.getConnectedDirection(state)) : in;
		EntityDimensions size = player.getDimensions(Pose.STANDING);
		// Below tiny nobody digs at all, which says nothing about this place.
		if (TinySize.isSpeck(player) || player.mayBuild() && Protection.letsHappen(player, in) && !isLocked(player, in) || Shells.isOpen(level, in, state)
			|| hasDoor(player, size, in) || hasDoor(player, size, other)) {
			return false;
		}
		Vec3 out = wayOut(player, size, in, state);
		if (out != null) {
			move(player, out);
		}
		return out != null;
	}

	/** A locked one cannot be dug through either, without what opens it. */
	private static boolean isLocked(Player player, BlockPos pos) {
		return player.level().getBlockEntity(pos) instanceof BaseContainerBlockEntity container
			&& !((ContainerLockAccessor) container).shrinkbeyond$lockKey().unlocksWith(player.getMainHandItem());
	}

	/**
	 * Where they stood before they got in, or else on the side the lid is on. Never on another side, as this may be built
	 * into a wall or floor that keeps them out of what is behind it.
	 */
	@Nullable
	private static Vec3 wayOut(ServerPlayer player, EntityDimensions size, BlockPos in, BlockState state) {
		Stood stood = STOOD.get(player.getUUID());
		if (stood != null && stood.world() == player.level().dimension() && stood.at().closerThan(Vec3.atCenterOf(in), 8.0) && fits(player, size, stood.at())) {
			return stood.at();
		}
		Direction lid = state.getBlock() instanceof BarrelBlock ? state.getValue(BarrelBlock.FACING)
			: state.getBlock() instanceof ShulkerBoxBlock ? state.getValue(ShulkerBoxBlock.FACING) : Direction.UP;
		double top = state.getShape(player.level(), in).max(Direction.Axis.Y);
		Vec3 middle = Vec3.atBottomCenterOf(in).add(lid.getStepX() * (0.5 + size.width()), 0.0, lid.getStepZ() * (0.5 + size.width()));
		List<Vec3> spots = new ArrayList<>();
		for (double aside : SPOTS) {
			if (lid.getAxis().isVertical()) {
				for (double along : SPOTS) {
					spots.add(middle.add(aside, lid == Direction.UP ? top : -size.height() - 0.01, along));
				}
			} else {
				// There may be a slab in front of it.
				for (int up = 1; up < PixelGrid.SIZE - 2; up += 2) {
					spots.add(middle.relative(lid.getClockWise(), aside).add(0.0, up / 16.0, 0.0));
				}
			}
		}
		// Over a hole in the lid they would fall right back in.
		return spots.stream()
			.filter(out -> fits(player, size, out) && (lid != Direction.UP || !fits(player, size, out.subtract(0.0, 1.0 / 32.0, 0.0))))
			.findFirst().orElse(null);
	}

	/** Whether there is a hole in its walls that someone in there can walk or jump out through. */
	private static boolean hasDoor(Player player, EntityDimensions size, BlockPos pos) {
		BitSet dug = Shells.dug(player.level().getBlockEntity(pos));
		if (dug.isEmpty()) {
			return false;
		}
		AABB room = inside(player.level().getBlockState(pos)).deflate(0.01);
		return dug.stream().anyMatch(index -> {
			int y = index >> 8;
			if (y != 1 && y != 2 || !dug.get(index + (1 << 8))) {
				return false;
			}
			Vec3 pixel = new Vec3((index & 15) + 0.5, y + 0.5, (index >> 4 & 15) + 0.5);
			Vec3 hole = Vec3.atLowerCornerOf(pos).add(pixel.subtract(0.0, 0.5, 0.0).scale(1.0 / 16.0));
			// From the room through the wall and straight on.
			return fits(player, size, hole) && Direction.Plane.HORIZONTAL.stream()
				.anyMatch(way -> room.contains(pixel.relative(way, -1.0)) && fits(player, size, hole.relative(way, 1.0 / 16.0)));
		});
	}

	private static boolean fits(Player player, EntityDimensions size, Vec3 at) {
		return player.level().noCollision(player, size.makeBoundingBox(at).deflate(1.0E-6));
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
		return in != null && Settings.ofServer().burstOut() && player.mayBuild() && Protection.letsChange(player, in) ? in : null;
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
		if (view == null && !level.isClientSide()) {
			view = HIDEOUT.get().create(level, EntitySpawnReason.TRIGGERED);
			if (view != null) {
				view.setPos(Vec3.atCenterOf(pos));
				level.addFreshEntity(view);
			}
		}
		return view;
	}

	/**
	 * Takes pixels out of one of these, or out of a sign or hive, and tells everyone. Returns what each of the pixels was made
	 * of.
	 */
	public static List<BlockState> dig(Level level, BlockEntity entity, PixelRegion region) {
		List<BlockState> gone = Shells.dig(entity, region);
		if (gone.isEmpty()) {
			return gone;
		}
		BlockPos pos = entity.getBlockPos();
		if (!isHidingPlace(entity.getBlockState()) && Shells.pixels(level, pos, entity.getBlockState()).count() == 0) {
			if (entity instanceof BeehiveBlockEntity hive) {
				hive.emptyAllLivingFromHive(null, entity.getBlockState(), BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
			}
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
		if (!isHidingPlace(state)) {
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
		if (level.isClientSide()) {
			return;
		}
		Hideout view = view(level, pos);
		if (view != null) {
			view.welcome(player);
		}
	}
}
