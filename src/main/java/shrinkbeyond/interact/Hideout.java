package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidType;
import shrinkbeyond.size.TinySize;

/**
 * What a hidden player sits on: nothing to see, inside the block they hide in. That way sneaking gets you out like it
 * gets you off a horse, everyone's game knows who is hidden, and you are still hidden after logging out and in.
 */
public class Hideout extends Entity {
	private Block block = Blocks.AIR;
	/** Sneaking is how you get in, so it only gets you out after you let go once. */
	private boolean letGo;

	public Hideout(EntityType<? extends Hideout> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	void setBlock(Block block) {
		this.block = block;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		if (!(this.getFirstPassenger() instanceof Player player)) {
			this.discard();
		} else if (!this.level().getBlockState(this.blockPosition()).is(this.block) || !TinySize.isTiny(player) || TinySize.isChanging(player)) {
			this.popOut();
		} else {
			// Potion effects wearing off would show them again.
			player.setInvisible(true);
			player.clearFire();
		}
	}

	/** Asked every tick while someone is in here. */
	public boolean wantsOut(Player player) {
		if (!player.isShiftKeyDown()) {
			this.letGo = true;
			return false;
		}
		return this.letGo;
	}

	/** Out you come, with a little jump. */
	public void popOut() {
		Entity passenger = this.getFirstPassenger();
		if (passenger != null) {
			passenger.stopRiding();
			passenger.setDeltaMovement(0.0, 0.42 * TinySize.scaleOf(passenger), 0.0);
			passenger.hurtMarked = true;
		}
		this.discard();
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		if (!this.level().isClientSide) {
			passenger.setInvisible(true);
		}
	}

	@Override
	protected void removePassenger(Entity passenger) {
		super.removePassenger(passenger);
		if (!this.level().isClientSide) {
			passenger.setInvisible(passenger.isSpectator() || passenger instanceof LivingEntity living && living.hasEffect(MobEffects.INVISIBILITY));
		}
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		move.accept(passenger, this.getX(), this.getY(), this.getZ());
	}

	/** On top of the block if there is room, otherwise next to it, and right where it was when it is gone. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		BlockPos pos = this.blockPosition();
		BlockState state = this.level().getBlockState(pos);
		EntityDimensions size = passenger.getDimensions(Pose.STANDING);
		Vec3 middle = Vec3.atBottomCenterOf(pos);

		List<Vec3> spots = new ArrayList<>();
		if (state.is(this.block)) {
			Direction front = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
			Direction[] sides = {front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()};
			double top = state.getShape(this.level(), pos).max(Direction.Axis.Y);
			spots.add(middle.add(0.0, top, 0.0));
			for (Direction side : sides) {
				spots.add(middle.add(0.0, top, 0.0).relative(side, 0.3));
			}
			for (Direction side : sides) {
				spots.add(middle.relative(side, 0.501 + size.width() / 2.0));
			}
		} else {
			spots.add(middle);
		}
		return spots.stream()
			.filter(spot -> this.level().noCollision(passenger, size.makeBoundingBox(spot).deflate(1.0E-6)))
			.findFirst()
			.orElse(spots.getFirst());
	}

	@Override
	public boolean canBeRiddenUnderFluidType(FluidType type, Entity rider) {
		return true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putString("Block", BuiltInRegistries.BLOCK.getKey(this.block).toString());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(tag.getString("Block")));
	}
}
