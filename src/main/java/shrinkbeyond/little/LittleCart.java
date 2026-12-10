package shrinkbeyond.little;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/**
 * A minecart for little rails. On a rail, the game moves a full size cart over the same rail in the hidden world, where
 * every pixel is a block, and this one follows it. So it rolls, climbs and is boosted exactly like any minecart.
 */
public class LittleCart extends Minecart {
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;

	private int steps;
	private double targetX;
	private double targetY;
	private double targetZ;
	private double targetYRot;
	private double targetXRot;

	public LittleCart(EntityType<? extends LittleCart> type, Level level) {
		super(type, level);
	}

	/** Sets a cart on the little rail at this pixel. Returns false when there is none. */
	public static boolean place(Level level, BlockPos pixel) {
		BlockState rail = railAt(level, pixel);
		if (rail == null) {
			return false;
		}
		if (level instanceof ServerLevel) {
			LittleCart cart = Littles.CART.get().create(level);
			RailShape shape = ((BaseRailBlock) rail.getBlock()).getRailDirection(rail, level, pixel, null);
			double height = (shape.isAscending() ? 0.5625 : 0.0625) * PIXEL;
			boolean northward = shape == RailShape.NORTH_SOUTH || shape == RailShape.ASCENDING_NORTH || shape == RailShape.ASCENDING_SOUTH;
			cart.moveTo((pixel.getX() + 0.5) * PIXEL, pixel.getY() * PIXEL + height, (pixel.getZ() + 0.5) * PIXEL, northward ? 90.0F : 0.0F, 0.0F);
			level.addFreshEntity(cart);
		}
		return true;
	}

	@Nullable
	private static BlockState railAt(Level level, BlockPos pixel) {
		if (!(level.getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels)) {
			return null;
		}
		BlockState state = pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
		return state.getBlock() instanceof BaseRailBlock ? state : null;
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
			} else {
				this.reapplyPosition();
			}
			return;
		}
		for (Entity rider : this.getPassengers()) {
			if (!TinySize.isTiny(rider) || TinySize.isSpeck(rider)) {
				rider.stopRiding();
			}
		}

		BlockPos pixel = BlockPos.containing(this.position().scale(PixelGrid.SIZE).add(0.0, 1.0E-4, 0.0));
		BlockPos rail = railAt(level, pixel.below()) != null ? pixel.below() : railAt(level, pixel) != null ? pixel : null;
		if (rail == null) {
			this.leaveTrack();
		} else {
			this.roll(level, rail);
		}
	}

	private void roll(ServerLevel level, BlockPos rail) {
		BlockPos block = PixelLevel.blockOf(rail);
		ServerLevel hidden = Circuits.ready(level, block, PixelGrid.index(rail.getX() & 15, rail.getY() & 15, rail.getZ() & 15));
		// Not looked after yet, so it waits.
		if (hidden == null) {
			return;
		}
		Vec3 origin = Vec3.atLowerCornerOf(Hidden.of(level.dimension(), block));
		Vec3 corner = Vec3.atLowerCornerOf(block).scale(PixelGrid.SIZE);
		RollingCart big = new RollingCart(hidden, this.isVehicle());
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
		if (big.isActivated()) {
			this.ejectPassengers();
		}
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
		if (player.isSecondaryUseActive() || this.isVehicle() || !TinySize.isTiny(player) || TinySize.isSpeck(player)) {
			return InteractionResult.PASS;
		}
		if (this.level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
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
			|| !(other instanceof LittleCart || TinySize.isTiny(other) && !other.isPassenger())) {
			return;
		}
		Vec3 apart = this.position().subtract(other.position()).multiply(1.0, 0.0, 1.0);
		if (apart.lengthSqr() > 1.0E-9) {
			this.setDeltaMovement(this.getDeltaMovement().add(apart.normalize().scale(0.05 * PIXEL)));
		}
	}

	@Override
	public void destroy(DamageSource source) {
		this.kill();
		if (this.level() instanceof ServerLevel level && level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
			PixelActions.dropTiny(level, this.position(), new ItemStack(Items.MINECART));
		}
	}

	@Override
	public ItemStack getPickResult() {
		return TinyItem.shrink(new ItemStack(Items.MINECART));
	}
}
