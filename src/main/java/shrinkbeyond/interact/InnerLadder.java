package shrinkbeyond.interact;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Sounds;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A little ladder on the inside of a cauldron, composter or hopper. Pixels would turn the block into something else, so
 * these hang in it as things of their own, and the block keeps holding water, lava, compost or items.
 */
public class InnerLadder extends Entity {
	private static final EntityDataAccessor<Direction> FACING = SynchedEntityData.defineId(InnerLadder.class, EntityDataSerializers.DIRECTION);
	private static final double PIXEL = 1.0 / 16.0;
	/** As thick as a real ladder, made little. */
	private static final double THICKNESS = 3.0 / 16.0 * PIXEL;

	/** Only tiny players can point at these, so they are never in the way of someone big with a bucket. */
	public static BooleanSupplier canPointAt = () -> true;

	/** How high the floor of the block it hangs in is, which tells the kinds of block apart. */
	private int floor;

	/** Where a ladder can go: a pixel, counted from the corner of the world, and the way its front faces. */
	public record Spot(BlockPos pixel, Direction facing) {
	}

	public InnerLadder(EntityType<? extends InnerLadder> type, Level level) {
		super(type, level);
	}

	/** The height of the floor inside a block that can have ladders in it, in pixels, or -1 for other blocks. */
	private static int floorOf(BlockState state) {
		if (state.getBlock() instanceof AbstractCauldronBlock) {
			return 4;
		}
		if (state.getBlock() instanceof ComposterBlock) {
			return 2;
		}
		return state.getBlock() instanceof HopperBlock ? 11 : -1;
	}

	private static BlockPos pixelAt(Vec3 at) {
		// Standing right on a floor must count as being in the pixel above it.
		return BlockPos.containing(at.x / PIXEL, at.y / PIXEL + 1.0E-4, at.z / PIXEL);
	}

	private static boolean isTaken(Level level, BlockPos pixel) {
		AABB cell = new AABB(pixel.getX(), pixel.getY(), pixel.getZ(), pixel.getX() + 1, pixel.getY() + 1, pixel.getZ() + 1);
		AABB area = new AABB(cell.getMinPosition().scale(PIXEL), cell.getMaxPosition().scale(PIXEL));
		return !level.getEntitiesOfClass(InnerLadder.class, area, ladder -> pixelAt(ladder.position()).equals(pixel)).isEmpty();
	}

	/** Whether a tiny player has their feet in one. */
	public static boolean isClimbing(LivingEntity entity) {
		return TinySize.isTiny(entity)
			&& floorOf(entity.level().getBlockState(entity.blockPosition())) >= 0
			&& isTaken(entity.level(), pixelAt(entity.position()));
	}

	/** Where a ladder goes when someone clicks here, or null when this is not by an inner wall. */
	@Nullable
	public static Spot spotFor(Player player, BlockHitResult hit) {
		Level level = player.level();
		BlockPos block = hit.getBlockPos();
		int floor = floorOf(level.getBlockState(block));
		if (floor < 0) {
			return null;
		}
		// The game often names the open top as the side that was clicked on these blocks, so look just before the hit.
		Vec3 location = hit.getLocation();
		BlockPos pixel = pixelAt(location.add(player.getEyePosition().subtract(location).normalize().scale(0.05 * PIXEL)));
		int x = pixel.getX() & 15;
		int y = pixel.getY() & 15;
		int z = pixel.getZ() & 15;
		if (!PixelLevel.blockOf(pixel).equals(block) || y < floor || x < 2 || x > 13 || z < 2 || z > 13 || isTaken(level, pixel)) {
			return null;
		}

		List<Direction> walls = new ArrayList<>();
		if (x == 2) {
			walls.add(Direction.WEST);
		}
		if (x == 13) {
			walls.add(Direction.EAST);
		}
		if (z == 2) {
			walls.add(Direction.NORTH);
		}
		if (z == 13) {
			walls.add(Direction.SOUTH);
		}
		if (walls.isEmpty()) {
			return null;
		}
		Direction wall = walls.contains(player.getDirection()) ? player.getDirection() : walls.getFirst();
		return new Spot(pixel, wall.getOpposite());
	}

	public static void hang(Level level, Spot spot) {
		InnerLadder ladder = Hideouts.LADDER.get().create(level, EntitySpawnReason.TRIGGERED);
		if (ladder == null) {
			return;
		}
		ladder.floor = floorOf(level.getBlockState(PixelLevel.blockOf(spot.pixel())));
		ladder.entityData.set(FACING, spot.facing());
		ladder.setPos((spot.pixel().getX() + 0.5) * PIXEL, spot.pixel().getY() * PIXEL, (spot.pixel().getZ() + 0.5) * PIXEL);
		level.addFreshEntity(ladder);
	}

	/** The side it faces, away from the wall it hangs on. */
	public Direction facing() {
		return this.entityData.get(FACING);
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		AABB cell = new AABB(at.x - PIXEL / 2, at.y, at.z - PIXEL / 2, at.x + PIXEL / 2, at.y + PIXEL, at.z + PIXEL / 2);
		return switch (this.facing()) {
			case EAST -> cell.setMaxX(cell.minX + THICKNESS);
			case WEST -> cell.setMinX(cell.maxX - THICKNESS);
			case SOUTH -> cell.setMaxZ(cell.minZ + THICKNESS);
			default -> cell.setMinZ(cell.maxZ - THICKNESS);
		};
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (FACING.equals(data)) {
			this.setBoundingBox(this.makeBoundingBox());
		}
	}

	@Override
	public void tick() {
		if (!this.level().isClientSide() && floorOf(this.level().getBlockState(this.blockPosition())) != this.floor) {
			Containers.dropItemStack(this.level(), this.getX(), this.getY(), this.getZ(), item());
			this.discard();
		}
	}

	/**
	 * Using another ladder on one makes it longer, downwards when you look down. The wall under your feet is hard to
	 * point at otherwise.
	 */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (!TinySize.isTiny(player) || TinyItem.blockOf(player.getItemInHand(hand)) != Blocks.LADDER) {
			return InteractionResult.PASS;
		}
		Direction way = player.getXRot() > 0.0F ? Direction.DOWN : Direction.UP;
		BlockPos pixel = pixelAt(this.position());
		do {
			pixel = pixel.relative(way);
		} while (isTaken(this.level(), pixel));
		if (!PixelLevel.blockOf(pixel).equals(this.blockPosition()) || (pixel.getY() & 15) < this.floorHere()) {
			return InteractionResult.FAIL;
		}
		return PixelActions.hang(player, hand, new Spot(pixel, this.facing())) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
	}

	private int floorHere() {
		// The client does not know the saved one.
		return floorOf(this.level().getBlockState(this.blockPosition()));
	}

	@Override
	public boolean hurtClient(DamageSource source) {
		return source.getEntity() instanceof Player player && this.isTakenBy(player);
	}

	private boolean isTakenBy(Player player) {
		return TinySize.isTiny(player) && player.mayBuild() && Protection.letsChange(player, this.blockPosition());
	}

	/** Punching one takes it back. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!(source.getEntity() instanceof Player player) || !this.isTakenBy(player)) {
			return false;
		}
		if (!this.isRemoved()) {
			if (!player.hasInfiniteMaterials()) {
				player.getInventory().placeItemBackInInventory(item(), Prediction.SERVER_ONLY);
			}
			TinyVoices.little(level, null, this.position(), Sounds.of(SoundEvents.LADDER.breakSound()), SoundSource.BLOCKS, 1.0F, 0.8F);
			this.discard();
		}
		return true;
	}

	private static ItemStack item() {
		return TinyItem.shrink(new ItemStack(Items.LADDER));
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(Items.LADDER);
	}

	@Override
	public boolean isPickable() {
		return !this.level().isClientSide() || canPointAt.getAsBoolean();
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		// The game would stop drawing something this small a few blocks away.
		return distance < 64.0 * 64.0;
	}

	@Override
	public boolean isIgnoringBlockTriggers() {
		return true;
	}

	@Override
	public PushReaction getPistonPushReaction() {
		return PushReaction.IGNORE_ENTITY;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(FACING, Direction.NORTH);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput tag) {
		tag.putByte("Facing", (byte) this.facing().get2DDataValue());
		tag.putByte("Floor", (byte) this.floor);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput tag) {
		this.entityData.set(FACING, Direction.from2DDataValue(tag.getByteOr("Facing", (byte) 0)));
		this.floor = tag.getByteOr("Floor", (byte) 0);
	}
}
