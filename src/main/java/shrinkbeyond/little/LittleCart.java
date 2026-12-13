package shrinkbeyond.little;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyAnimals;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A minecart for little rails. On a rail, the game moves a full size cart over the same rail in the hidden world, where
 * every pixel is a block, and this one follows it. So it rolls, climbs and is boosted exactly like any minecart. What
 * the different kinds of cart do on top of that, they do here, out where the tiny players are.
 */
public class LittleCart extends Minecart {
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;
	private static final int FUEL_EACH = 3600;
	private static final int MOST_FUEL = 32000;

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(LittleCart.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(LittleCart.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> FUSE = SynchedEntityData.defineId(LittleCart.class, EntityDataSerializers.INT);

	public enum Kind {
		PLAIN(Items.MINECART), CHEST(Items.CHEST_MINECART), HOPPER(Items.HOPPER_MINECART), TNT(Items.TNT_MINECART), FURNACE(Items.FURNACE_MINECART);

		private final Item item;

		Kind(Item item) {
			this.item = item;
		}

		/** The kind of cart this item sets down, or null when it is none. */
		@Nullable
		public static Kind of(Item item) {
			for (Kind kind : values()) {
				if (kind.item == item) {
					return kind;
				}
			}
			return null;
		}
	}

	/** What a cart with a chest or a hopper holds. */
	@Nullable
	private LittleContainer inside;
	private boolean sucking = true;
	private int fuel;
	double pushX;
	double pushZ;

	private int steps;
	private double targetX;
	private double targetY;
	private double targetZ;
	private double targetYRot;
	private double targetXRot;
	@Nullable
	private DrawnCart drawn;

	public LittleCart(EntityType<? extends LittleCart> type, Level level) {
		super(type, level);
	}

	/** Sets a cart on the little rail at this pixel. Returns false when there is none. */
	public static boolean place(Level level, BlockPos pixel, Kind kind) {
		return place(level, pixel, kind, null);
	}

	/** The same with the cart this item is, under the name it has. */
	public static boolean place(Level level, BlockPos pixel, ItemStack stack) {
		return place(level, pixel, Kind.of(TinyItem.grow(stack).getItem()), stack.get(DataComponents.CUSTOM_NAME));
	}

	private static boolean place(Level level, BlockPos pixel, Kind kind, @Nullable Component name) {
		BlockState rail = railAt(level, pixel);
		if (rail == null) {
			return false;
		}
		if (level instanceof ServerLevel) {
			LittleCart cart = Littles.CART.get().create(level);
			cart.become(kind);
			cart.setCustomName(name);
			RailShape shape = ((BaseRailBlock) rail.getBlock()).getRailDirection(rail, level, pixel, null);
			double height = (shape.isAscending() ? 0.5625 : 0.0625) * PIXEL;
			boolean northward = shape == RailShape.NORTH_SOUTH || shape == RailShape.ASCENDING_NORTH || shape == RailShape.ASCENDING_SOUTH;
			cart.moveTo((pixel.getX() + 0.5) * PIXEL, pixel.getY() * PIXEL + height, (pixel.getZ() + 0.5) * PIXEL, northward ? 90.0F : 0.0F, 0.0F);
			level.addFreshEntity(cart);
		}
		return true;
	}

	@Nullable
	static BlockState railAt(Level level, BlockPos pixel) {
		if (!(level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		BlockState state = pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
		return state.getBlock() instanceof BaseRailBlock ? state : null;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(KIND, 0);
		data.define(BURNING, false);
		data.define(FUSE, -1);
	}

	private void become(Kind kind) {
		this.entityData.set(KIND, kind.ordinal());
		this.inside = switch (kind) {
			case CHEST -> new LittleContainer(Blocks.CHEST, null);
			case HOPPER -> new LittleContainer(Blocks.HOPPER, null);
			default -> null;
		};
	}

	public Kind kind() {
		return Kind.values()[this.entityData.get(KIND)];
	}

	@Nullable
	public LittleContainer container() {
		return this.inside;
	}

	/** Ticks until a cart of TNT blows up, or -1 when nobody lit it. */
	public int fuse() {
		return this.entityData.get(FUSE);
	}

	@Override
	public int getComparatorLevel() {
		return this.inside == null ? -1 : AbstractContainerMenu.getRedstoneSignalFromContainer(this.inside);
	}

	@Override
	public void tick() {
		if (this.getHurtTime() > 0) {
			this.setHurtTime(this.getHurtTime() - 1);
		}
		if (this.getDamage() > 0.0F) {
			this.setDamage(this.getDamage() - 1.0F);
		}
		this.baseTick();
		if (!(this.level() instanceof ServerLevel level)) {
			if (this.steps > 0) {
				this.lerpPositionAndRotationStep(this.steps--, this.targetX, this.targetY, this.targetZ, this.targetYRot, this.targetXRot);
				// Smoothed like that it would cut the corners of the track, and whoever sits in it would float out of it there.
				Vec3 track = this.nearestTrack();
				if (track != null) {
					this.setPos(track);
				}
			} else {
				this.reapplyPosition();
			}
			return;
		}
		for (Entity rider : List.copyOf(this.getPassengers())) {
			if (!LittleBoat.hasSeatFor(rider)) {
				rider.stopRiding();
			}
		}
		this.takeAboard(level);
		switch (this.kind()) {
			case FURNACE -> this.burn(level);
			case TNT -> this.countDown(level);
			case HOPPER -> {
				if (this.sucking && LittleMachines.pull(level, this, this.inside)) {
					this.inside.setChanged();
				}
			}
			default -> {
			}
		}
		if (this.isRemoved()) {
			return;
		}

		BlockPos pixel = this.pixel();
		BlockPos rail = railAt(level, pixel.below()) != null ? pixel.below() : railAt(level, pixel) != null ? pixel : null;
		double speed = this.speedSquared();
		boolean stopped;
		if (rail == null) {
			this.leaveTrack();
			stopped = this.horizontalCollision;
		} else {
			stopped = this.roll(level, rail);
		}
		// Running into something sets off TNT.
		if (stopped && speed >= 0.01 && this.kind() == Kind.TNT && !this.isRemoved()) {
			this.explode(level, speed);
		}
	}

	/** A rolling cart scoops up the tiny animals in its way, as a big one does with animals. */
	private void takeAboard(ServerLevel level) {
		if (this.kind() != Kind.PLAIN || this.isVehicle() || this.speedSquared() <= 0.01) {
			return;
		}
		level.getEntities(this, this.getBoundingBox().inflate(0.2 * PIXEL, 0.0, 0.2 * PIXEL), other -> TinyAnimals.is(other) && !other.isPassenger())
			.stream().findFirst().ifPresent(animal -> animal.startRiding(this));
	}

	private BlockPos pixel() {
		return BlockPos.containing(this.position().scale(PixelGrid.SIZE).add(0.0, 1.0E-4, 0.0));
	}

	/** How fast it goes along the ground, as the big cart would be going. */
	private double speedSquared() {
		return this.getDeltaMovement().horizontalDistanceSqr() / (PIXEL * PIXEL);
	}

	/** Moves along the rail. Returns whether something stopped it. */
	private boolean roll(ServerLevel level, BlockPos rail) {
		BlockPos block = PixelLevel.blockOf(rail);
		ServerLevel hidden = Circuits.ready(level, block, PixelGrid.index(rail.getX() & 15, rail.getY() & 15, rail.getZ() & 15));
		// Not looked after yet, so it waits.
		if (hidden == null) {
			return false;
		}
		Vec3 origin = Vec3.atLowerCornerOf(Hidden.of(level.dimension(), block));
		Vec3 corner = Vec3.atLowerCornerOf(block).scale(PixelGrid.SIZE);
		RollingCart big = new RollingCart(hidden, this);
		Vec3 start = origin.add(this.position().scale(PixelGrid.SIZE).subtract(corner));
		big.moveTo(start.x, start.y, start.z, this.getYRot(), this.getXRot());
		Vec3 velocity = this.getDeltaMovement().scale(PixelGrid.SIZE);
		// Pushing forward gets a cart that stands still going.
		if (this.getFirstPassenger() instanceof Player rider && rider.zza > 0.0F && velocity.horizontalDistanceSqr() < 0.01) {
			Vec3 ahead = Vec3.directionFromRotation(0.0F, rider.getYRot());
			velocity = velocity.add(ahead.x * 0.01, 0.0, ahead.z * 0.01);
		}
		big.setDeltaMovement(velocity);
		big.roll();

		Vec3 end = corner.add(big.position().subtract(origin)).scale(PIXEL);
		this.setPos(end.x, end.y, end.z);
		this.setDeltaMovement(big.getDeltaMovement().scale(PIXEL));
		this.setRot(big.getYRot(), big.getXRot());
		if (big.activator() != null) {
			this.activate(level, big.activator());
		}
		return big.horizontalCollision;
	}

	/** What an activator rail does to it. */
	private void activate(ServerLevel level, boolean powered) {
		switch (this.kind()) {
			case PLAIN -> {
				if (powered) {
					this.ejectPassengers();
				}
			}
			case HOPPER -> this.sucking = !powered;
			case TNT -> {
				if (powered && this.fuse() < 0) {
					this.light(level, 80);
				}
			}
			default -> {
			}
		}
	}

	private void burn(ServerLevel level) {
		if (this.fuel > 0) {
			this.fuel--;
		}
		if (this.fuel <= 0) {
			this.pushX = 0.0;
			this.pushZ = 0.0;
		}
		this.entityData.set(BURNING, this.fuel > 0);
		if (this.fuel > 0 && this.random.nextInt(4) == 0) {
			level.sendParticles(Littles.SMOKE.get(), this.getX(), this.getY() + 0.8 * PIXEL, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	private void light(ServerLevel level, int ticks) {
		this.entityData.set(FUSE, ticks);
		TinyVoices.little(level, null, this.position(), SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	private void countDown(ServerLevel level) {
		int fuse = this.fuse();
		if (fuse > 0) {
			this.entityData.set(FUSE, fuse - 1);
			level.sendParticles(Littles.SMOKE.get(), this.getX(), this.getY() + PIXEL, this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
		} else if (fuse == 0) {
			this.explode(level, this.speedSquared());
		}
	}

	/** Blows up in the hidden world, where it is as big as any cart of TNT, so it only breaks little things. */
	private void explode(ServerLevel level, double speedSquared) {
		this.discard();
		BlockPos pixel = this.pixel();
		BlockPos block = PixelLevel.blockOf(pixel);
		ServerLevel hidden = Circuits.ready(level, block, PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15));
		if (hidden == null) {
			level.explode(null, this.getX(), this.getY(), this.getZ(), 0.25F, Level.ExplosionInteraction.NONE);
			return;
		}
		Vec3 at = Vec3.atLowerCornerOf(Hidden.of(level.dimension(), block))
			.add(this.position().scale(PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(block).scale(PixelGrid.SIZE)));
		RollingCart big = new RollingCart(hidden, this);
		big.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
		float power = (float) (4.0 + level.random.nextDouble() * 1.5 * Math.min(Math.sqrt(speedSquared), 5.0));
		hidden.explode(big, at.x, at.y, at.z, power, Level.ExplosionInteraction.TNT);
	}

	@Override
	public boolean causeFallDamage(float height, float multiplier, DamageSource source) {
		if (this.level() instanceof ServerLevel level && this.kind() == Kind.TNT && height >= 3 * PIXEL) {
			this.explode(level, 0.0);
		}
		return false;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (this.level() instanceof ServerLevel level && !this.isRemoved() && this.kind() == Kind.TNT
			&& source.getDirectEntity() instanceof AbstractArrow arrow && arrow.isOnFire()) {
			this.explode(level, arrow.getDeltaMovement().lengthSqr() / (PIXEL * PIXEL));
			return true;
		}
		return super.hurt(source, amount);
	}

	/** Off the rails it falls and scrapes to a stop. */
	private void leaveTrack() {
		double fastest = 0.4 * PIXEL;
		Vec3 movement = this.getDeltaMovement();
		movement = new Vec3(Math.clamp(movement.x, -fastest, fastest), movement.y - 0.04 * PIXEL, Math.clamp(movement.z, -fastest, fastest));
		if (this.onGround()) {
			movement = movement.scale(0.5);
		}
		this.setDeltaMovement(movement);
		this.move(MoverType.SELF, movement);
		if (!this.onGround()) {
			this.setDeltaMovement(this.getDeltaMovement().scale(0.95));
		}
	}

	/**
	 * Where the track under this spot runs. Only drawing asks for it, and it draws a full size cart and makes that small,
	 * so how far the track is from the spot is told as for a full size cart.
	 */
	@Nullable
	@Override
	public Vec3 getPos(double x, double y, double z) {
		return fromPixels(this.drawn().getPos(x * PixelGrid.SIZE, y * PixelGrid.SIZE, z * PixelGrid.SIZE), x, y, z);
	}

	/** The same a bit further along the track. */
	@Nullable
	@Override
	public Vec3 getPosOffs(double x, double y, double z, double offset) {
		return fromPixels(this.drawn().getPosOffs(x * PixelGrid.SIZE, y * PixelGrid.SIZE, z * PixelGrid.SIZE, offset), x, y, z);
	}

	@Nullable
	private static Vec3 fromPixels(@Nullable Vec3 track, double x, double y, double z) {
		double less = 1 - PixelGrid.SIZE;
		return track == null ? null : track.add(x * less, y * less, z * less);
	}

	/** The spot on the track that runs right past it, or null when there is none. */
	@Nullable
	private Vec3 nearestTrack() {
		for (int up = 0; up <= 1; up++) {
			Vec3 track = this.drawn().getPos(this.getX() * PixelGrid.SIZE, this.getY() * PixelGrid.SIZE + up, this.getZ() * PixelGrid.SIZE);
			if (track != null) {
				return track.scale(PIXEL);
			}
		}
		return null;
	}

	private DrawnCart drawn() {
		if (this.drawn == null) {
			this.drawn = new DrawnCart(this.level());
		}
		return this.drawn;
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		this.targetX = x;
		this.targetY = y;
		this.targetZ = z;
		this.targetYRot = yRot;
		this.targetXRot = xRot;
		this.steps = steps + 2;
	}

	@Override
	public double lerpTargetX() {
		return this.steps > 0 ? this.targetX : this.getX();
	}

	@Override
	public double lerpTargetY() {
		return this.steps > 0 ? this.targetY : this.getY();
	}

	@Override
	public double lerpTargetZ() {
		return this.steps > 0 ? this.targetZ : this.getZ();
	}

	@Override
	public float lerpTargetXRot() {
		return this.steps > 0 ? (float) this.targetXRot : this.getXRot();
	}

	@Override
	public float lerpTargetYRot() {
		return this.steps > 0 ? (float) this.targetYRot : this.getYRot();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		if (!TinySize.isTiny(player) || TinySize.isSpeck(player)) {
			return InteractionResult.PASS;
		}
		if (this.kind() == Kind.CHEST || this.kind() == Kind.HOPPER) {
			if (!this.level().isClientSide) {
				this.inside.open(player, this.getName(), opener -> this.isAlive()
					&& opener.getEyePosition().distanceTo(this.position()) < opener.entityInteractionRange() + 4 * PIXEL);
			}
			return InteractionResult.sidedSuccess(this.level().isClientSide);
		}
		if (this.kind() == Kind.FURNACE) {
			if (!this.level().isClientSide) {
				this.stoke(player, hand);
			}
			return InteractionResult.sidedSuccess(this.level().isClientSide);
		}
		if (this.kind() != Kind.PLAIN || player.isSecondaryUseActive() || this.isVehicle()) {
			return InteractionResult.PASS;
		}
		if (this.level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
	}

	/** Takes a piece of coal, and drives away from whoever clicked. */
	private void stoke(Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		Item item = TinyItem.grow(held).getItem();
		if ((item == Items.COAL || item == Items.CHARCOAL) && (TinyItem.isTiny(held) || player.hasInfiniteMaterials())
			&& this.fuel + FUEL_EACH <= MOST_FUEL) {
			held.consume(1, player);
			this.fuel += FUEL_EACH;
		}
		if (this.fuel > 0) {
			this.pushX = this.getX() - player.getX();
			this.pushZ = this.getZ() - player.getZ();
		}
	}

	/** The big one's way of making room would throw a tiny rider a whole block off. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
		return new Vec3(this.getX(), this.getBoundingBox().maxY, this.getZ());
	}

	/** Walking into it gives it a little push. */
	@Override
	public void push(Entity other) {
		if (this.level().isClientSide || this.hasPassenger(other) || other.noPhysics
			|| !(other instanceof LittleCart || (TinySize.isTiny(other) || TinyAnimals.is(other)) && !other.isPassenger())) {
			return;
		}
		Vec3 apart = this.position().subtract(other.position()).multiply(1.0, 0.0, 1.0);
		if (apart.lengthSqr() > 1.0E-9) {
			this.setDeltaMovement(this.getDeltaMovement().add(apart.normalize().scale(0.05 * PIXEL)));
		}
	}

	@Override
	public void destroy(DamageSource source) {
		// Fire, blasts and a hard knock set TNT off instead.
		if (this.level() instanceof ServerLevel level && this.kind() == Kind.TNT
			&& (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION) || this.speedSquared() >= 0.01)) {
			if (this.fuse() < 0) {
				this.light(level, level.random.nextInt(20) + level.random.nextInt(20));
			}
			return;
		}
		this.kill();
		if (this.level() instanceof ServerLevel level && level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
			ItemStack left = new ItemStack(this.kind().item);
			left.set(DataComponents.CUSTOM_NAME, this.getCustomName());
			PixelActions.dropTiny(level, this.position(), left);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (this.level() instanceof ServerLevel level && reason.shouldDestroy() && this.inside != null) {
			for (ItemStack stack : this.inside.removeAllItems()) {
				if (!stack.isEmpty()) {
					PixelActions.dropTiny(level, this.position(), stack);
				}
			}
		}
		super.remove(reason);
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putString("Kind", this.kind().name());
		if (this.inside != null) {
			tag.put("Inside", this.inside.save(this.registryAccess()));
			tag.putBoolean("Sucking", this.sucking);
		}
		tag.putInt("Fuel", this.fuel);
		tag.putDouble("PushX", this.pushX);
		tag.putDouble("PushZ", this.pushZ);
		tag.putInt("Fuse", this.fuse());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		// Carts saved before there were other kinds say nothing about it.
		this.become(tag.contains("Kind") ? Kind.valueOf(tag.getString("Kind")) : Kind.PLAIN);
		if (this.inside != null) {
			this.inside.load(tag.getCompound("Inside"), this.registryAccess());
			this.sucking = tag.getBoolean("Sucking");
		}
		this.fuel = tag.getInt("Fuel");
		this.pushX = tag.getDouble("PushX");
		this.pushZ = tag.getDouble("PushZ");
		this.entityData.set(FUSE, tag.contains("Fuse") ? tag.getInt("Fuse") : -1);
	}

	@Override
	public BlockState getDefaultDisplayBlockState() {
		return switch (this.kind()) {
			case CHEST -> Blocks.CHEST.defaultBlockState();
			case HOPPER -> Blocks.HOPPER.defaultBlockState();
			case TNT -> Blocks.TNT.defaultBlockState();
			case FURNACE -> Blocks.FURNACE.defaultBlockState()
				.setValue(FurnaceBlock.FACING, Direction.NORTH)
				.setValue(FurnaceBlock.LIT, this.entityData.get(BURNING));
			case PLAIN -> Blocks.AIR.defaultBlockState();
		};
	}

	@Override
	public int getDefaultDisplayOffset() {
		return switch (this.kind()) {
			case CHEST -> 8;
			case HOPPER -> 1;
			default -> 6;
		};
	}

	@Override
	protected Component getTypeName() {
		return this.kind().item.getDescription();
	}

	@Override
	public ItemStack getPickResult() {
		return TinyItem.shrink(new ItemStack(this.kind().item));
	}
}
