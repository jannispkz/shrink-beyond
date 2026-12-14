package shrinkbeyond.little;

import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.interact.Solids;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;

/**
 * A boat for tiny players. It floats on poured water as on any other and is rowed like the big one, a sixteenth of the
 * size and the speed. The rest of that is in BoatMixin.
 */
public class LittleBoat extends Boat {
	private static final double SCALE = TinySize.TINY_SCALE;

	/** The boat this is a tiny one of, which is also what it is made of. */
	private static final EntityDataAccessor<Integer> WOOD = SynchedEntityData.defineId(LittleBoat.class, EntityDataSerializers.INT);

	public LittleBoat(EntityType<? extends LittleBoat> type, Level level) {
		this(type, level, new Wood());
	}

	private LittleBoat(EntityType<? extends LittleBoat> type, Level level, Wood wood) {
		super(type, level, wood);
		wood.boat = this;
	}

	/** The game wants to know what a boat drops before there is a boat to ask. */
	private static final class Wood implements Supplier<Item> {
		private LittleBoat boat;

		@Override
		public Item get() {
			return this.boat.wood();
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(WOOD, Item.getId(Items.OAK_BOAT));
	}

	public Item wood() {
		return Item.byId(this.entityData.get(WOOD));
	}

	/** Sets a tiny boat down where the player looks, on water or on the ground. */
	static boolean place(Level level, Player player, ItemStack stack) {
		LittleBoat boat = new LittleBoat(Littles.BOAT.get(), level);
		Vec3 spot = lookedAt(player);
		if (!boat.become(TinyItem.grow(stack).getItem()) || spot == null) {
			return false;
		}
		boat.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		boat.setPos(spot);
		boat.setYRot(player.getYRot());
		if (!level.noCollision(boat, boat.getBoundingBox())) {
			return false;
		}
		if (!level.isClientSide()) {
			level.addFreshEntity(boat);
		}
		return true;
	}

	/** Takes the wood of this item, or returns false when it is no plain boat. */
	private boolean become(Item item) {
		ItemStack boat = new ItemStack(item);
		if (!boat.is(ItemTags.BOATS) || boat.is(ItemTags.CHEST_BOATS)) {
			return false;
		}
		this.entityData.set(WOOD, Item.getId(item));
		return true;
	}

	/** A raft is flat, so whoever is on it sits higher. */
	@Override
	protected double rideHeight(EntityDimensions size) {
		return this.wood() == Items.BAMBOO_RAFT ? size.height() * 0.8888889 : super.rideHeight(size);
	}

	/** The first water or surface along the way the player looks, within reach. */
	@Nullable
	private static Vec3 lookedAt(Player player) {
		Vec3 from = player.getEyePosition();
		Vec3 way = player.getViewVector(1.0F);
		double reach = player.blockInteractionRange();
		BlockHitResult hit = player.level().clip(new ClipContext(from, from.add(way.scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		double nearest = hit.getType() == HitResult.Type.MISS ? reach : from.distanceTo(hit.getLocation());
		// Poured water is no block, so the way there is walked a quarter of a pixel at a time.
		for (double along = 0.0; along < nearest; along += SCALE / 64) {
			Vec3 spot = from.add(way.scale(along));
			if (TinyWater.covers(player.level(), spot)) {
				return spot;
			}
		}
		return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
	}

	/** How high the poured water stands under the keel, or not a number when there is none. */
	public double pouredSurface() {
		AABB box = this.getBoundingBox();
		double deep = TinyWater.depth(this.level(), new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY + SCALE / 1000, box.maxZ));
		return deep > 0.0 ? box.minY + deep : Double.NaN;
	}

	/** Whether poured water has closed over it. */
	public boolean isUnderPoured() {
		return TinyWater.covers(this.level(), new Vec3(this.getX(), this.getBoundingBox().maxY + SCALE / 1000, this.getZ()));
	}

	@Override
	public float getWaterLevelAbove() {
		double poured = TinyWater.top(this.level(), new Vec3(this.getX(), this.getY() + SCALE / 1000, this.getZ()));
		return Double.isNaN(poured) ? super.getWaterLevelAbove() : (float) poured;
	}

	@Override
	public void tick() {
		if (!this.level().isClientSide()) {
			for (Entity rider : List.copyOf(this.getPassengers())) {
				if (!hasSeatFor(rider)) {
					rider.stopRiding();
				}
			}
		}
		super.tick();
		// Running water takes it along.
		if (this.isLocalInstanceAuthoritative()) {
			this.setDeltaMovement(this.getDeltaMovement().add(TinyWater.current(this.level(), this.getBoundingBox()).scale(0.014 * SCALE)));
		}
	}

	/** Who is the right size to sit in a little boat or cart: tiny players and tiny animals. */
	static boolean hasSeatFor(Entity rider) {
		return TinyAnimals.is(rider) || TinySize.isTiny(rider) && !TinySize.isSpeck(rider);
	}

	/** It stays on top of soft ground, which the game thinks is lower when it does not say who asks. */
	@Override
	public float getGroundFriction() {
		float friction = super.getGroundFriction();
		BlockPos below = BlockPos.containing(this.getX(), this.getY() - 0.001, this.getZ());
		BlockState ground = this.level().getBlockState(below);
		return Float.isNaN(friction) && Solids.isSoft(ground) && this.getY() - 0.001 <= below.getY() + TinyShapes.normal(ground).max(Direction.Axis.Y)
			? ground.getFriction(this.level(), below, this) : friction;
	}

	@Override
	protected double getDefaultGravity() {
		return super.getDefaultGravity() * SCALE;
	}

	/** Pushed by what is its own size, so as gently as that. */
	@Override
	public void push(double x, double y, double z) {
		super.push(x * SCALE, y * SCALE, z * SCALE);
	}

	@Override
	protected boolean canAddPassenger(Entity rider) {
		return hasSeatFor(rider) && super.canAddPassenger(rider);
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity rider, EntityDimensions size, float scale) {
		// The seats are as far forward and back as the boat is long.
		Vec3 seat = super.getPassengerAttachmentPoint(rider, size, scale);
		return new Vec3(seat.x * SCALE, seat.y, seat.z * SCALE);
	}

	/** The big one's way of making room would throw a tiny rider a whole block off. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
		return new Vec3(this.getX(), this.getBoundingBox().maxY, this.getZ());
	}

	@Override
	public void destroy(ServerLevel level, Item item) {
		this.kill(level);
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			ItemStack left = new ItemStack(item);
			left.set(DataComponents.CUSTOM_NAME, this.getCustomName());
			PixelActions.dropTiny(level, this.position(), left);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Wood", BuiltInRegistries.ITEM.byNameCodec(), this.wood());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		Item wood = input.read("Wood", BuiltInRegistries.ITEM.byNameCodec()).orElseGet(() -> {
			// Worlds from before rafts had their own kind of boat only say which wood it was.
			String type = input.getStringOr("Type", "oak");
			return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(type + (type.equals("bamboo") ? "_raft" : "_boat")));
		});
		this.become(wood);
	}
}
