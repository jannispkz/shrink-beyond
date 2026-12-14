package shrinkbeyond.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** What little hoppers, droppers and dispensers do, by the rules of the big ones. */
public final class LittleMachines {
	private static final int HOPPER_WAIT = 8;
	private static final double PIXEL = 1.0 / PixelGrid.SIZE;
	private static final int FURNACE_INPUT = 0;
	private static final int FURNACE_FUEL = 1;
	private static final int FURNACE_OUTPUT = 2;

	private LittleMachines() {
	}

	enum Kind {
		LITTLE, FURNACE, BIG
	}

	/** Something that holds items: a little container or furnace, or a big one. The cart is what it rides in, if any. */
	record Store(Container container, Kind kind, @Nullable LittleCart cart) {
		Store(Container container, Kind kind) {
			this(container, kind, null);
		}

		static Store in(LittleCart cart) {
			return new Store(cart.container(), Kind.LITTLE, cart);
		}

		boolean isGone() {
			return this.cart != null && !this.cart.isAlive();
		}
	}

	/** What holds items at this pixel: a little thing or cart there, or the big block that the pixel is part of. */
	@Nullable
	private static Store at(ServerLevel level, BlockPos pixel) {
		BlockPos block = PixelLevel.blockOf(pixel);
		if (!level.isLoaded(block)) {
			return null;
		}
		AABB space = new AABB(Vec3.atLowerCornerOf(pixel).scale(PIXEL), Vec3.atLowerCornerOf(pixel).add(1.0, 1.0, 1.0).scale(PIXEL));
		for (LittleCart cart : level.getEntitiesOfClass(LittleCart.class, space.inflate(PIXEL), cart -> cart.isAlive() && cart.container() != null)) {
			if (space.contains(cart.position().add(0.0, 1.0E-4, 0.0))) {
				return Store.in(cart);
			}
		}
		if (level.getBlockEntity(block) instanceof PixelBlockEntity pixels) {
			return built(pixels, PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15));
		}
		Container big = HopperBlockEntity.getContainerAt(level, block);
		return big == null ? null : new Store(big, Kind.BIG);
	}

	/** What holds items among the little blocks of a block of pixels, at this one. */
	@Nullable
	static Store built(PixelBlockEntity pixels, int index) {
		// Both halves of a double chest are the one chest.
		Container little = LittleStores.whole(pixels, index);
		if (little != null) {
			return new Store(little, Kind.LITTLE);
		}
		if (!pixels.grid().pixel(index).isBuilt()) {
			return null;
		}
		BlockState state = pixels.grid().get(index);
		if (state.is(Blocks.COMPOSTER) && pixels.getLevel() instanceof ServerLevel level) {
			return new Store(LittleComposter.forHoppers(level, new PixelRegion(pixels.getBlockPos(), index, 1), state), Kind.BIG);
		}
		if (pixels.stations().at(index, state) instanceof Container station) {
			// Which side takes what is for the station to say, as with a big one.
			return new Store(station, Kind.BIG);
		}
		return TinyFurnace.isOne(state) ? new Store(pixels.furnace(index), Kind.FURNACE) : null;
	}

	/** Puts one thing in, which moves this way to get there. */
	private static boolean insert(Store store, ItemStack one, Direction movement) {
		Container container = store.container();
		if (store.kind() == Kind.BIG) {
			return HopperBlockEntity.addItem(null, container, one, movement.getOpposite()).isEmpty();
		}
		if (store.kind() == Kind.LITTLE) {
			return HopperBlockEntity.addItem(null, container, one, null).isEmpty();
		}
		int slot = furnaceSlot(container, one, movement);
		if (slot < 0) {
			return false;
		}
		ItemStack there = container.getItem(slot);
		if (there.isEmpty()) {
			container.setItem(slot, one);
		} else if (ItemStack.isSameItemSameComponents(there, one) && there.getCount() < there.getMaxStackSize()) {
			there.grow(1);
			container.setChanged();
		} else {
			return false;
		}
		return true;
	}

	/** Where a furnace puts something that moves this way into it, or -1 when it does not take it. */
	static int furnaceSlot(Container furnace, ItemStack one, Direction movement) {
		// A furnace takes what is smelted from above, and what it burns from the side.
		if (movement == Direction.UP) {
			return -1;
		}
		int slot = movement == Direction.DOWN ? FURNACE_INPUT : FURNACE_FUEL;
		// An empty bucket waits there for the water of a sponge.
		boolean burns = TinyFurnace.burns(TinyItem.grow(one));
		return slot == FURNACE_FUEL && !burns && (!TinyFurnace.isTinyBucket(one) || !furnace.getItem(slot).isEmpty()) ? -1 : slot;
	}

	/** Takes one tiny thing out from underneath and puts it in a hopper. */
	private static boolean takeFrom(Store store, LittleContainer hopper) {
		Container container = store.container();
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.isEmpty() || !TinyItem.isTiny(stack) || !canTake(store, slot, stack)) {
				continue;
			}
			if (hopper.canAddItem(stack.copyWithCount(1))) {
				// A composter keeps its bone meal when it cannot be emptied.
				ItemStack one = container.removeItem(slot, 1);
				if (!one.isEmpty()) {
					hopper.addItem(one);
					container.setChanged();
					return true;
				}
			}
		}
		return false;
	}

	/** Whether something that comes at this face of a sided thing gets at the slot at all. */
	static boolean reaches(WorldlyContainer sided, int slot, Direction face) {
		for (int open : sided.getSlotsForFace(face)) {
			if (open == slot) {
				return true;
			}
		}
		return false;
	}

	static boolean canTake(Store store, int slot, ItemStack stack) {
		if (store.kind() == Kind.FURNACE) {
			return slot == FURNACE_OUTPUT || slot == FURNACE_FUEL && (TinyItem.grow(stack).is(Items.BUCKET) || TinyItem.grow(stack).is(Items.WATER_BUCKET));
		}
		if (!(store.container() instanceof WorldlyContainer sided)) {
			return true;
		}
		return reaches(sided, slot, Direction.DOWN) && sided.canTakeItemThroughFace(slot, stack, Direction.DOWN);
	}

	// Hoppers

	public static void hop(ServerLevel level, PixelRegion hopper, BlockState state, LittleContainer inside) {
		inside.tickedAt = level.getGameTime();
		if (--inside.cooldown > 0) {
			return;
		}
		inside.cooldown = 0;
		if (!state.getValue(HopperBlock.ENABLED)) {
			return;
		}
		boolean moved = push(level, hopper, state.getValue(HopperBlock.FACING), inside);
		moved |= pull(level, hopper, inside);
		if (moved) {
			inside.cooldown = HOPPER_WAIT;
			inside.setChanged();
		}
	}

	private static boolean push(ServerLevel level, PixelRegion hopper, Direction direction, LittleContainer inside) {
		Store target = inside.isEmpty() ? null : at(level, hopper.first().relative(direction));
		if (target == null) {
			return false;
		}
		for (int slot = 0; slot < inside.getContainerSize(); slot++) {
			ItemStack stack = inside.getItem(slot);
			boolean wasEmpty = target.container().isEmpty();
			if (!stack.isEmpty() && insert(target, stack.copyWithCount(1), direction)) {
				inside.removeItem(slot, 1);
				if (wasEmpty && target.container() instanceof LittleContainer next && next.block() instanceof HopperBlock) {
					// The next one holds on to it for a while too, whichever of the two had its turn first.
					next.cooldown = next.tickedAt >= inside.tickedAt ? HOPPER_WAIT - 1 : HOPPER_WAIT;
				}
				return true;
			}
		}
		return false;
	}

	/** Takes from what is above, or picks up what lies in its mouth. */
	private static boolean pull(ServerLevel level, PixelRegion hopper, LittleContainer inside) {
		Store above = at(level, hopper.first().above());
		if (above != null) {
			return takeFrom(above, inside);
		}
		AABB pixel = hopper.box();
		return pickUp(level, new AABB(pixel.minX, pixel.minY + PIXEL * 0.5, pixel.minZ, pixel.maxX, pixel.maxY + PIXEL, pixel.maxZ), inside);
	}

	/** A cart with a hopper takes from what is above it, or picks up what it runs into, one thing at a time. */
	public static boolean pull(ServerLevel level, LittleCart cart, LittleContainer inside) {
		BlockPos pixel = BlockPos.containing(cart.position().scale(PixelGrid.SIZE).add(0.0, 1.0E-4, 0.0));
		Store above = at(level, pixel.above());
		if (above != null && above.container() != inside && takeFrom(above, inside)) {
			return true;
		}
		return pickUp(level, cart.getBoundingBox().inflate(0.25 * PIXEL, 0.0, 0.25 * PIXEL).expandTowards(0.0, PIXEL, 0.0), inside);
	}

	private static boolean pickUp(ServerLevel level, AABB mouth, LittleContainer inside) {
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, mouth, item -> item.isAlive() && TinyItem.isTiny(item.getItem()))) {
			ItemStack stack = item.getItem();
			if (!inside.canAddItem(stack.copyWithCount(1))) {
				continue;
			}
			ItemStack left = inside.addItem(stack.copy());
			if (left.getCount() < stack.getCount()) {
				if (left.isEmpty()) {
					item.discard();
				} else {
					item.setItem(left);
				}
				return true;
			}
		}
		return false;
	}

	// Droppers and dispensers

	/** Redstone set off the little dropper or dispenser at this pixel. */
	public static void fire(ServerLevel level, PixelRegion region, BlockState state, LittleContainer inside) {
		int slot = pickSlot(level.getRandom(), inside);
		if (slot < 0) {
			sound(level, region, SoundEvents.DISPENSER_FAIL, 1.0F, 1.2F);
			return;
		}
		Direction facing = state.getValue(DispenserBlock.FACING);
		BlockPos front = region.first().relative(facing);
		if (state.is(Blocks.DROPPER)) {
			Store target = at(level, front);
			if (target != null) {
				if (insert(target, inside.getItem(slot).copyWithCount(1), facing)) {
					inside.removeItem(slot, 1);
				}
				return;
			}
			spit(level, region, facing, inside.removeItem(slot, 1));
		} else if (!dispense(level, region, facing, front, inside, slot)) {
			spit(level, region, facing, inside.removeItem(slot, 1));
		}
		sound(level, region, SoundEvents.DISPENSER_DISPENSE, 1.0F, 1.0F);
	}

	private static int pickSlot(RandomSource random, LittleContainer inside) {
		int picked = -1;
		int seen = 0;
		for (int slot = 0; slot < inside.getContainerSize(); slot++) {
			if (!inside.getItem(slot).isEmpty() && random.nextInt(++seen) == 0) {
				picked = slot;
			}
		}
		return picked;
	}

	/**
	 * Does what a dispenser does with the thing in this slot, at the pixel in front. False when there is nothing it can
	 * do with it, which leaves the thing where it is.
	 */
	static boolean dispense(ServerLevel level, PixelRegion region, Direction facing, BlockPos front, LittleContainer inside, int slot) {
		ItemStack stack = inside.getItem(slot);
		Item item = TinyItem.grow(stack).getItem();
		BlockPos block = PixelLevel.blockOf(front);
		int index = PixelGrid.index(front.getX() & 15, front.getY() & 15, front.getZ() & 15);
		PixelLevel pixels = new PixelLevel(level);
		if (item instanceof ArrowItem) {
			LittleArrow.shoot(level, mouth(region, facing), facing, inside.removeItem(slot, 1), false);
		} else if (LittleThrown.flies(item)) {
			LittleThrown.shoot(level, mouth(region, facing), Vec3.atLowerCornerOf(facing.getUnitVec3i()), TinyItem.grow(inside.removeItem(slot, 1)), false);
		} else if ((item == Items.WATER_BUCKET || item == Items.LAVA_BUCKET) && pixels.canChange(front)
			&& (Gardening.isPourable(pixels.pixel(front), item == Items.LAVA_BUCKET ? Blocks.LAVA : Blocks.WATER)
				|| item == Items.WATER_BUCKET && Gardening.soaks(null, pixels, front))) {
			if (item == Items.WATER_BUCKET && level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, region.pos())) {
				sound(level, region, SoundEvents.FIRE_EXTINGUISH, 0.5F, 2.0F);
			} else {
				pixels.set(front, Gardening.filled(pixels.pixel(front), item == Items.LAVA_BUCKET ? Blocks.LAVA : Blocks.WATER));
				if (!Support.settle(level, pixels, null)) {
					return false;
				}
			}
			inside.setItem(slot, TinyItem.shrink(new ItemStack(Items.BUCKET)));
		} else if (item == Items.BUCKET && pixels.canChange(front)
			&& (Gardening.isScoopable(pixels.pixel(front)) || Gardening.isLavaSource(pixels.pixel(front)) || Gardening.isSoaked(pixels.pixel(front)))) {
			ItemStack full = TinyItem.shrink(new ItemStack(Gardening.isLavaSource(pixels.pixel(front)) ? Items.LAVA_BUCKET : Items.WATER_BUCKET));
			pixels.set(front, Gardening.isSoaked(pixels.pixel(front))
				? Pixel.built(pixels.pixel(front).state().setValue(BlockStateProperties.WATERLOGGED, false)) : Pixel.AIR);
			if (!Support.settle(level, pixels, null)) {
				return false;
			}
			if (stack.getCount() == 1) {
				inside.setItem(slot, full);
			} else {
				inside.removeItem(slot, 1);
				if (!inside.canAddItem(full) || !inside.addItem(full).isEmpty()) {
					spit(level, region, facing, full);
				}
			}
		} else if (item == Items.CARVED_PUMPKIN && pixels.canChange(front) && pixels.pixel(front).isAir()
			&& ((CarvedPumpkinBlock) Blocks.CARVED_PUMPKIN).canSpawnGolem(pixels, front)) {
			pixels.set(front, Pixel.built(Blocks.CARVED_PUMPKIN.defaultBlockState()));
			if (!pixels.write()) {
				return false;
			}
			inside.removeItem(slot, 1);
			LittleGolems.build(level, front, null);
		} else if (item == Items.BONE_MEAL) {
			if (LittlePlants.giveBoneMeal(level, front)) {
				inside.removeItem(slot, 1);
			}
		} else if (item == Items.TNT) {
			if (Circuits.prime(level, block, index)) {
				inside.removeItem(slot, 1);
			}
		} else if (item == Items.FLINT_AND_STEEL) {
			// TNT, a candle or a campfire in front is lit, and otherwise it makes a flame.
			if (LittleFire.catchLight(level, front) || LittleFire.kindle(level, front)) {
				stack.hurtAndBreak(1, level, null, broken -> {
				});
				inside.setChanged();
			}
		} else if (LittleCart.Kind.of(item) != null
			&& (LittleCart.place(level, front, stack) || LittleCart.place(level, front.below(), stack))) {
			inside.removeItem(slot, 1);
		} else if (dress(level, front, stack)) {
			inside.removeItem(slot, 1);
		} else {
			return false;
		}
		return true;
	}

	/** Puts tiny armour, a tiny shield and the like on somebody tiny or a little armour stand in front, where they wear nothing yet. */
	private static boolean dress(ServerLevel level, BlockPos front, ItemStack stack) {
		ItemStack grown = TinyItem.grow(stack).copyWithCount(1);
		Equippable worn = grown.get(DataComponents.EQUIPPABLE);
		if (worn == null || !worn.dispensable()) {
			return false;
		}
		EquipmentSlot slot = worn.slot();
		for (LivingEntity there : level.getEntitiesOfClass(LivingEntity.class, PixelRegion.of(front).box(), EntitySelector.NO_SPECTATORS)) {
			boolean stands = there instanceof ArmorStand stand && LittleStands.isLittle(stand) && (slot.isArmor() || stand.showArms());
			// A carpet is for llamas.
			if ((stands || there instanceof ServerPlayer && TinySize.usesTinyThings(there)) && there.isAlive() && there.canUseSlot(slot) && there.getItemBySlot(slot).isEmpty()) {
				there.setItemSlot(slot, stands ? grown : stack.copyWithCount(1));
				return true;
			}
		}
		return false;
	}

	private static Vec3 mouth(PixelRegion region, Direction facing) {
		return region.box().getCenter().add(Vec3.atLowerCornerOf(facing.getUnitVec3i()).scale(0.7 * PIXEL));
	}

	/** Puts what a crafter made into what holds things in front of it, and spits out the rest. */
	static void send(ServerLevel level, PixelRegion region, Direction facing, ItemStack stack) {
		Store target = at(level, region.first().relative(facing));
		while (target != null && !stack.isEmpty() && insert(target, stack.copyWithCount(1), facing)) {
			stack.shrink(1);
		}
		if (!stack.isEmpty()) {
			spit(level, region, facing, stack);
		}
	}

	/** Throws it out in front, as hard as a big one does. How far a tiny thing gets with that is up to TinyDrops. */
	private static void spit(ServerLevel level, PixelRegion region, Direction facing, ItemStack stack) {
		Vec3 mouth = mouth(region, facing);
		RandomSource random = level.getRandom();
		double lower = (facing.getAxis().isVertical() ? 0.125 : 0.15625) * PIXEL;
		ItemEntity item = new ItemEntity(level, mouth.x, mouth.y - lower, mouth.z, stack);
		double speed = random.nextDouble() * 0.1 + 0.2;
		double spread = 0.0172275 * 6;
		item.setDeltaMovement(new Vec3(
			random.triangle(facing.getStepX() * speed, spread), random.triangle(0.2, spread), random.triangle(facing.getStepZ() * speed, spread)
		));
		level.addFreshEntity(item);
	}

	static void sound(ServerLevel level, PixelRegion region, SoundEvent sound, float volume, float pitch) {
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, volume, pitch);
	}
}
