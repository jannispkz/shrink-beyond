package shrinkbeyond.little;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinyOrbs;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * The bobber of a tiny fishing rod. It floats on poured water as well as on any other, and what bites is tiny. The big
 * one does all of its moving by blocks, so this one does its own, and only on the server.
 */
public class LittleHook extends FishingHook {
	private static final double SCALE = TinySize.TINY_SCALE;
	private static final EntityDataAccessor<Boolean> TAUT = SynchedEntityData.defineId(LittleHook.class, EntityDataSerializers.BOOLEAN);

	private int luck;
	private int lure;
	private int life;
	private int untilLured;
	private int untilHooked;
	private int nibble;
	private float fishAngle;
	@Nullable
	private Entity hooked;

	public LittleHook(EntityType<? extends LittleHook> type, Level level) {
		super(type, level);
	}

	/** Casts the line of the tiny rod a player holds. */
	static void cast(ServerLevel level, Player player, ItemStack rod) {
		LittleHook hook = new LittleHook(Littles.HOOK.get(), level);
		hook.luck = EnchantmentHelper.getFishingLuckBonus(level, rod, player);
		hook.lure = (int) (EnchantmentHelper.getFishingTimeReduction(level, rod, player) * 20.0F);
		hook.setOwner(player);
		Vec3 way = player.getViewVector(1.0F);
		hook.snapTo(player.getX() + way.x * 0.3 * SCALE, player.getEyeY(), player.getZ() + way.z * 0.3 * SCALE, player.getYRot(), player.getXRot());
		hook.setDeltaMovement(way.scale(1.1 * SCALE));
		level.addFreshEntity(hook);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(TAUT, false);
	}

	/** The big one ignores where the server says it is, as it works that out itself. */
	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 1);
	}

	@Override
	public void tick() {
		this.baseTick();
		Player player = this.getPlayerOwner();
		if (player == null) {
			this.discard();
			return;
		}
		if (!(this.level() instanceof ServerLevel level) || this.stops(player)) {
			return;
		}
		if (this.hooked != null) {
			if (this.hooked.isRemoved() || this.hooked.level() != level) {
				this.hooked = null;
			} else {
				this.setPos(this.hooked.getX(), this.hooked.getY(0.8), this.hooked.getZ());
				return;
			}
		}
		if (this.onGround() && ++this.life >= 1200) {
			this.discard();
			return;
		}

		double surface = this.surface();
		Vec3 movement = this.getDeltaMovement();
		if (Double.isNaN(surface)) {
			movement = movement.add(0.0, -0.03 * SCALE, 0.0);
			if (this.strike(movement)) {
				return;
			}
		} else {
			// Floats, bobbing about the surface.
			double above = this.getY() + movement.y - surface;
			if (Math.abs(above) < 0.01 * SCALE) {
				above += Math.signum(above) * 0.1 * SCALE;
			}
			movement = new Vec3(movement.x * 0.9, movement.y - above * this.random.nextFloat() * 0.2, movement.z * 0.9);
			if (this.nibble > 0) {
				movement = movement.add(0.0, -0.1 * this.random.nextFloat() * this.random.nextFloat() * SCALE, 0.0);
			}
			this.fish(level);
		}
		this.move(MoverType.SELF, movement);
		this.applyEffectsFromBlocks();
		this.setDeltaMovement(this.onGround() || this.horizontalCollision ? Vec3.ZERO : movement.scale(0.92));
	}

	/** Reeled in by itself when the rod is put away, or the line would have to be longer than it is. */
	private boolean stops(Player player) {
		boolean holds = player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)
			|| player.getOffhandItem().canPerformAction(ToolActions.FISHING_ROD_CAST);
		if (player.isRemoved() || !player.isAlive() || !holds || !TinySize.usesTinyThings(player) || this.distanceTo(player) > 32 * SCALE) {
			this.discard();
			return true;
		}
		return false;
	}

	/** How high the water is that this floats in, poured or not, and not a number when it is in none. */
	private double surface() {
		double poured = TinyWater.top(this.level(), this.position());
		if (!Double.isNaN(poured)) {
			return poured;
		}
		BlockPos pos = this.blockPosition();
		FluidState fluid = this.level().getFluidState(pos);
		double top = pos.getY() + fluid.getHeight(this.level(), pos);
		return fluid.is(FluidTags.WATER) && this.getY() < top ? top : Double.NaN;
	}

	/** Catches on whoever is in the way. */
	private boolean strike(Vec3 movement) {
		Vec3 from = this.position();
		Vec3 to = from.add(movement);
		HitResult wall = this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (wall.getType() != HitResult.Type.MISS) {
			to = wall.getLocation();
		}
		EntityHitResult struck = Littles.entityInPath(this, from, to, this::canHitEntity);
		if (struck == null || ForgeEventFactory.onProjectileImpact(this, struck)) {
			return false;
		}
		this.hooked = struck.getEntity();
		this.setDeltaMovement(Vec3.ZERO);
		return true;
	}

	/** The same wait as for the big fish: until one comes, until it is there, and a moment to pull. */
	private void fish(ServerLevel level) {
		BlockPos above = this.blockPosition().above();
		int speed = 1;
		if (this.random.nextFloat() < 0.25F && level.isRainingAt(above)) {
			speed++;
		}
		if (this.random.nextFloat() < 0.5F && !level.canSeeSky(above)) {
			speed--;
		}

		if (this.nibble > 0) {
			if (--this.nibble <= 0) {
				this.untilLured = 0;
				this.untilHooked = 0;
				this.entityData.set(TAUT, false);
			}
		} else if (this.untilHooked > 0) {
			this.untilHooked -= speed;
			if (this.untilHooked > 0) {
				this.fishAngle += (float) this.random.triangle(0.0, 9.188);
				float angle = this.fishAngle * Mth.DEG_TO_RAD;
				double away = this.untilHooked * 0.1 * SCALE;
				level.sendParticles(ParticleTypes.FISHING, this.getX() + Mth.sin(angle) * away, this.getY(), this.getZ() + Mth.cos(angle) * away,
					1, 0.0, 0.0, 0.0, 0.0);
			} else {
				TinyVoices.little(level, null, this.position(), SoundEvents.FISHING_BOBBER_SPLASH, this.getSoundSource(), 0.25F, 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
				level.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY(), this.getZ(), 6, SCALE / 8, 0.0, SCALE / 8, 0.0);
				this.nibble = Mth.nextInt(this.random, 20, 40);
				this.entityData.set(TAUT, true);
				this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.4 * SCALE, 0.0));
			}
		} else if (this.untilLured > 0) {
			this.untilLured -= speed;
			if (this.untilLured <= 0) {
				this.fishAngle = Mth.nextFloat(this.random, 0.0F, 360.0F);
				this.untilHooked = Mth.nextInt(this.random, 20, 80);
			}
		} else {
			this.untilLured = Mth.nextInt(this.random, 100, 600) - this.lure;
		}
	}

	/** Whether something is on the line right now. */
	public boolean isBiting() {
		return this.entityData.get(TAUT);
	}

	/** A puddle is not open water, so there is no treasure in it. */
	@Override
	public boolean isOpenWaterFishing() {
		return false;
	}

	@Nullable
	@Override
	public Entity getHookedIn() {
		return this.hooked;
	}

	@Override
	public int retrieve(ItemStack rod) {
		Player player = this.getPlayerOwner();
		if (!(this.level() instanceof ServerLevel level) || player == null || this.stops(player)) {
			return 0;
		}
		int wear = 0;
		if (this.hooked != null) {
			// A line this thin only drags what is tiny.
			double strength = TinySize.fitsInTinyPlaces(this.hooked) ? 0.1 : 0.1 * SCALE;
			this.hooked.setDeltaMovement(this.hooked.getDeltaMovement().add(player.position().subtract(this.position()).scale(strength)));
			this.hooked.syncVelocity = true;
			wear = this.hooked instanceof ItemEntity ? 3 : 5;
		} else if (this.nibble > 0) {
			LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, this.position())
				.withParameter(LootContextParams.TOOL, TinyItem.grow(rod))
				.withParameter(LootContextParams.THIS_ENTITY, this)
				.withParameter(LootContextParams.ATTACKING_ENTITY, player)
				.withLuck(this.luck + player.getLuck())
				.create(LootContextParamSets.FISHING);
			List<ItemStack> caught = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING).getRandomItems(params);
			ItemFishedEvent event = new ItemFishedEvent(caught, this.onGround() ? 2 : 1, this);
			if (ItemFishedEvent.BUS.post(event)) {
				this.discard();
				return event.getRodDamage();
			}
			for (ItemStack stack : caught) {
				this.land(level, player, stack);
			}
			wear = event.getRodDamage();
		}
		if (this.onGround()) {
			wear = 2;
		}
		this.discard();
		return wear;
	}

	/** The catch comes flying at whoever pulled, as tiny as the rod that landed it. */
	private void land(ServerLevel level, Player player, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, this.getX(), this.getY(), this.getZ(), TinyItem.shrink(stack));
		// The throw for someone full size. Tiny drops fly a sixteenth of what they are given.
		Vec3 way = player.position().subtract(this.position()).scale(1.0 / SCALE);
		item.setDeltaMovement(way.x * 0.1, way.y * 0.1 + Math.sqrt(way.length()) * 0.08, way.z * 0.1);
		level.addFreshEntity(item);
		level.addFreshEntity(TinyOrbs.create(level, player.position().add(0.0, 0.5 * SCALE, 0.0), this.random.nextInt(6) + 1));
		if (stack.is(ItemTags.FISHES)) {
			player.awardStat(Stats.FISH_CAUGHT, 1);
		}
	}
}
