package shrinkbeyond.car;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Carrying;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * A red toy car with two seats. Tiny players can drive it and use its glove compartment. Everyone else just picks it up,
 * and with someone in it they carry it on their shoulder.
 */
public class ToyCar extends Mob {
	private static final double SCALE = 0.1;
	private static final float TURNING = 4.5F;
	private static final int GLOVE_COMPARTMENT = 9;
	private static final int SEATS = 2;

	/** It closes when the car is gone or out of reach, or whoever looks in it is no longer tiny. */
	private final SimpleContainer gloveCompartment = new SimpleContainer(GLOVE_COMPARTMENT) {
		@Override
		public boolean stillValid(Player user) {
			return ToyCar.this.isAlive() && user.level() == ToyCar.this.level() && TinySize.isTiny(user) && !TinySize.isSpeck(user)
				&& user.isWithinEntityInteractionRange(ToyCar.this.getBoundingBox(), 4.0 * TinySize.TINY_SCALE);
		}

		@Override
		public boolean canPlaceItem(int slot, ItemStack stack) {
			return TinyItem.fitsInItems(stack);
		}
	};
	/** Whether it was set down as a tiny one, and is picked up as that again. */
	private boolean tiny;
	/** How hard the car pushes forward, which builds up slowly. */
	private float drive;
	/** Which way the car pointed when the view of whoever sits in it was last turned along. */
	private float lastYaw = Float.NaN;

	public ToyCar(EntityType<? extends ToyCar> type, Level level) {
		super(type, level);
		// The game only looks at the scale when it changes, and this one is that small from the start.
		this.refreshDimensions();
	}

	public static AttributeSupplier.Builder attributes() {
		return createMobAttributes()
			.add(Attributes.SCALE, SCALE)
			.add(Attributes.GRAVITY, 0.08 * SCALE)
			.add(Attributes.STEP_HEIGHT, 1.1 / 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.04);
	}

	// Driving

	/** Someone who grew out of the driver's seat, or became too small for it, gets out. */
	@Override
	public void tick() {
		if (!this.level().isClientSide()) {
			for (Entity rider : List.copyOf(this.getPassengers())) {
				if (!TinySize.isTiny(rider) || TinySize.isSpeck(rider)) {
					rider.stopRiding();
				}
			}
			if (this.getVehicle() instanceof Player carrier) {
				if (!this.isVehicle()) {
					this.pickUp(carrier);
					return;
				}
				if (!Carrying.canCarryCar(carrier)) {
					this.stopRiding();
				}
			}
		}
		super.tick();
		if (this.getVehicle() instanceof Player carrier) {
			this.drive = 0.0F;
			this.setYRot(carrier.yBodyRot);
			this.yBodyRot = this.yHeadRot = this.getYRot();
		}
		// The first tick there is nothing to compare with.
		float turned = Float.isNaN(this.lastYaw) ? 0.0F : Mth.wrapDegrees(this.getYRot() - this.lastYaw);
		for (Entity rider : this.getPassengers()) {
			if (rider instanceof Player player && player.isLocalPlayer()) {
				rider.setYRot(rider.getYRot() + turned);
			}
		}
		this.lastYaw = this.getYRot();
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return this.getPassengers().size() < SEATS;
	}

	/** On a shoulder the wheels stand still. */
	@Override
	public void calculateEntityAnimation(boolean flying) {
		if (this.getVehicle() instanceof Player) {
			this.walkAnimation.setSpeed(0.0F);
		} else {
			super.calculateEntityAnimation(flying);
		}
	}

	/** The game does not save what rides on a player, and the car would be gone if it crashed. */
	@Override
	public boolean shouldBeSaved() {
		if (this.getVehicle() instanceof Player) {
			return this.getRemovalReason() == null || this.getRemovalReason().shouldSave();
		}
		return super.shouldBeSaved();
	}

	@Nullable
	@Override
	public LivingEntity getControllingPassenger() {
		// Nobody drives anywhere on a shoulder.
		return this.getVehicle() instanceof Player ? null : this.getFirstPassenger() instanceof Player player ? player : super.getControllingPassenger();
	}

	@Override
	protected void tickRidden(Player driver, Vec3 input) {
		float turn = -pressed(driver, driver.xxa) * TURNING * Math.clamp(this.drive * 2.0F, -1.0F, 1.0F);
		this.setYRot(this.getYRot() + turn);
		this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
		if (this.level().isClientSide() && Math.abs(this.drive) > 0.1F && this.tickCount % 3 == 0) {
			this.playSound(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 0.05F, 0.9F + Math.abs(this.drive) * 0.7F);
		}
	}

	@Override
	protected Vec3 getRiddenInput(Player driver, Vec3 input) {
		float gas = pressed(driver, driver.zza);
		this.drive = Mth.lerp(0.07F, this.drive, gas > 0.0F ? gas : gas * 0.5F);
		return new Vec3(0.0, 0.0, this.drive);
	}

	/** Walking at an angle, each of the two keys counts for less. Gas and steering have nothing to do with each other. */
	private static float pressed(Player driver, float key) {
		float most = Math.max(Math.abs(driver.xxa), Math.abs(driver.zza));
		return most == 0.0F ? 0.0F : key * Mth.length(driver.xxa, driver.zza) / most;
	}

	@Override
	protected float getRiddenSpeed(Player driver) {
		return (float) this.getAttributeValue(Attributes.MOVEMENT_SPEED);
	}

	// Using it

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (TinySize.isSpeck(player)) {
			return InteractionResult.PASS;
		}
		// With someone in it the car goes on a shoulder, and nobody pulls it out from under them.
		if (!TinySize.isTiny(player) && this.isVehicle()) {
			return Carrying.pickUpCar(player, this, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		if (this.level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!TinySize.isTiny(player)) {
			this.pickUp(player);
		} else if (player.isSecondaryUseActive()) {
			this.openGloveCompartment(player);
		} else if (this.canAddPassenger(player) && !player.isPassenger()) {
			player.setYRot(this.getYRot());
			player.startRiding(this);
		}
		return InteractionResult.CONSUME;
	}

	private void pickUp(Player player) {
		player.getInventory().placeItemBackInInventory(this.toItem(), Prediction.SERVER_ONLY);
		this.playSound(SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
		this.discard();
	}

	private void openGloveCompartment(Player player) {
		player.openMenu(new SimpleMenuProvider(
			(id, inventory, user) -> new GloveCompartment(id, inventory, this.gloveCompartment),
			Component.translatable("container.shrinkbeyond.glove_compartment")
		));
		TinyVoices.little(this.level(), null, this.position(), SoundEvents.BARREL_OPEN, SoundSource.NEUTRAL, 0.5F, this.random.nextFloat() * 0.1F + 0.9F);
	}

	/** The smallest chest screen, which asks before it takes something. */
	private static final class GloveCompartment extends ChestMenu {
		private GloveCompartment(int id, Inventory inventory, Container inside) {
			super(MenuType.GENERIC_9x1, id, inventory, inside, 1);
			for (int i = 0; i < GLOVE_COMPARTMENT; i++) {
				Slot old = this.slots.get(i);
				Slot slot = new Slot(inside, i, old.x, old.y, Slot.Section.CONTAINER) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return super.mayPlace(stack) && inside.canPlaceItem(this.getContainerSlot(), stack);
					}
				};
				slot.index = old.index;
				this.slots.set(i, slot);
			}
		}
	}

	void setContents(ItemStack stack) {
		stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(this.gloveCompartment.getItems());
		this.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		this.tiny = TinyItem.isTiny(stack);
	}

	private ItemStack toItem() {
		ItemStack stack = new ItemStack(ToyCars.ITEM.get());
		if (!this.gloveCompartment.isEmpty()) {
			stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(this.gloveCompartment.getItems()));
		}
		stack.set(DataComponents.CUSTOM_NAME, this.getCustomName());
		return this.tiny ? TinyItem.shrink(stack) : stack;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, amount);
		}
		// Nor does anybody hit it out from under its driver, and a snowball does nothing to it at all.
		if (amount <= 0.0F || this.isVehicle()) {
			return false;
		}
		if (this.isAlive() && source.getEntity() instanceof Player player && player.mayBuild()) {
			// As with a shulker box, what is in it is never lost.
			if (!player.hasInfiniteMaterials() || !this.gloveCompartment.isEmpty()) {
				Containers.dropItemStack(level, this.getX(), this.getY(), this.getZ(), this.toItem());
			}
			this.discard();
			return true;
		}
		return false;
	}

	@Override
	public void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		ValueOutput.TypedOutputList<ItemStackWithSlot> inside = output.list("GloveCompartment", ItemStackWithSlot.CODEC);
		for (int i = 0; i < GLOVE_COMPARTMENT; i++) {
			if (!this.gloveCompartment.getItem(i).isEmpty()) {
				inside.add(new ItemStackWithSlot(i, this.gloveCompartment.getItem(i)));
			}
		}
		output.putBoolean("Tiny", this.tiny);
	}

	@Override
	public void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.gloveCompartment.clearContent();
		for (ItemStackWithSlot saved : input.listOrEmpty("GloveCompartment", ItemStackWithSlot.CODEC)) {
			// Cars from before this was saved only know what is in there, and not where.
			if (saved.isValidInContainer(GLOVE_COMPARTMENT) && this.gloveCompartment.getItem(saved.slot()).isEmpty()) {
				this.gloveCompartment.setItem(saved.slot(), saved.stack());
			} else {
				this.gloveCompartment.addItem(saved.stack());
			}
		}
		this.tiny = input.getBooleanOr("Tiny", false);
	}

	// It only looks like something alive to the game

	@Override
	protected void registerGoals() {
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean isAffectedByPotions() {
		return false;
	}

	@Override
	public boolean canBeSeenAsEnemy() {
		return false;
	}

	@Override
	protected boolean shouldDropLoot(ServerLevel level) {
		return false;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ToyCars.ITEM.get());
	}
}
