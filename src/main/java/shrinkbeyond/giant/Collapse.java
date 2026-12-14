package shrinkbeyond.giant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.config.Settings;

/**
 * A building coming down. Everything holding on to what the giant touched falls with it, from the top and spread over a
 * few ticks. Some of it flies off and lands as blocks again, the rest is left as items.
 */
public final class Collapse {
	/** So that a whole village does not come down at once. */
	private static final int LARGEST = 4000;
	/** A block that comes down is more work than one that is dug, as many times as this. */
	private static final int WORK = 5;
	private static final int MOST_FLYING = 60;
	/** Fewer blocks than this just break, otherwise rubble would keep landing on the giant and flying off again. */
	private static final int WORTH_THROWING = 12;

	private static final List<Collapse> FALLING = new ArrayList<>();
	private static final Set<GlobalPos> QUEUED = new HashSet<>();

	private final ServerLevel level;
	private final Vec3 pushedFrom;
	private final ArrayDeque<BlockPos> blocks;
	private final List<BlockPos> containers;
	private final List<ItemStack> items = new ArrayList<>();
	private final List<BlockPos> places = new ArrayList<>();
	private final int size;
	private int flying;

	private Collapse(ServerLevel level, Vec3 pushedFrom, List<BlockPos> blocks, List<BlockPos> containers) {
		this.level = level;
		this.pushedFrom = pushedFrom;
		this.blocks = new ArrayDeque<>(blocks);
		this.containers = containers;
		this.size = blocks.size();
	}

	/** @param lowest nothing under this height falls, so the ground stays where it is */
	static void start(ServerPlayer giant, BlockPos first, int lowest) {
		ServerLevel level = giant.level();
		if (QUEUED.contains(GlobalPos.of(level.dimension(), first))) {
			return;
		}
		int widest = (int) Math.max(24.0, GiantSize.scaleOf(giant) * 1.5);
		List<BlockPos> found = new ArrayList<>();
		List<BlockPos> containers = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		seen.add(first);
		open.add(first);
		while (!open.isEmpty() && found.size() < LARGEST) {
			BlockPos pos = open.poll();
			BlockState state = level.getBlockState(pos);
			if (!Crushing.isCrushable(state, level, pos)) {
				if (Crushing.isContainer(state, level, pos) && Crushing.mayBreak(giant, pos)) {
					containers.add(pos);
				}
				continue;
			}
			if (!Crushing.mayBreak(giant, pos)) {
				continue;
			}
			found.add(pos);
			if (!Crushing.isPartOfBuilding(state, level, pos)) {
				continue;
			}
			// Roofs made of stairs only touch each other at the edges, so corners count.
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (near.getY() >= lowest
					&& Math.abs(near.getX() - first.getX()) <= widest
					&& Math.abs(near.getZ() - first.getZ()) <= widest
					&& !seen.contains(near)
					&& level.isLoaded(near)
					&& !QUEUED.contains(GlobalPos.of(level.dimension(), near))) {
					BlockPos next = near.immutable();
					seen.add(next);
					open.add(next);
				}
			}
		}
		if (found.isEmpty()) {
			return;
		}

		found.sort(Comparator.comparingInt((BlockPos pos) -> -pos.getY()));
		for (BlockPos pos : found) {
			QUEUED.add(GlobalPos.of(level.dimension(), pos));
		}
		FALLING.add(new Collapse(level, giant.position(), found, containers));
		if (found.size() >= WORTH_THROWING) {
			level.playSound(null, first, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0F, 0.6F);
		}
	}

	/** Squashes one thing that holds nothing else up, like a flower or a torch. */
	static void breakNow(ServerPlayer giant, BlockPos pos, BlockState state) {
		ServerLevel level = giant.level();
		if (!isPlant(state)) {
			for (ItemStack drop : Block.getDrops(state, level, pos, level.getBlockEntity(pos), giant, ItemStack.EMPTY)) {
				Block.popResource(level, pos, drop);
			}
		}
		if (level.getRandom().nextInt(8) == 0) {
			level.levelEvent(2001, pos, Block.getId(state));
		}
		remove(level, pos, state);
	}

	static void tick() {
		int left = Math.max(1, Settings.ofServer().blocksPerTick() / WORK);
		Iterator<Collapse> falling = FALLING.iterator();
		while (falling.hasNext() && left > 0) {
			Collapse collapse = falling.next();
			left -= collapse.fall(left);
			if (collapse.blocks.isEmpty()) {
				collapse.finish();
				falling.remove();
			}
		}
	}

	/** Before the world is saved: what is still on its way down comes down now, and leaves what it held. */
	static void finishAll() {
		for (Collapse collapse : FALLING) {
			collapse.fall(Integer.MAX_VALUE);
			collapse.finish();
		}
		FALLING.clear();
	}

	static void forgetAll() {
		FALLING.clear();
		QUEUED.clear();
	}

	private int fall(int most) {
		RandomSource random = this.level.getRandom();
		int fallen = 0;
		while (fallen < most && !this.blocks.isEmpty()) {
			BlockPos pos = this.blocks.poll();
			fallen++;
			QUEUED.remove(GlobalPos.of(this.level.dimension(), pos));
			BlockState state = this.level.getBlockState(pos);
			if (!Crushing.isCrushable(state, this.level, pos)) {
				continue;
			}
			if (fallen % 10 == 1) {
				this.level.levelEvent(2001, pos, Block.getId(state));
			}
			if (this.size >= WORTH_THROWING
				&& this.flying < MOST_FLYING
				&& !state.hasBlockEntity()
				&& state.isCollisionShapeFullBlock(this.level, pos)
				&& random.nextInt(Math.max(2, this.size / MOST_FLYING)) == 0) {
				this.flying++;
				throwAway(this.level, pos, state, this.pushedFrom);
				continue;
			}
			if (!isPlant(state)) {
				for (ItemStack drop : Block.getDrops(state, this.level, pos, this.level.getBlockEntity(pos), null, ItemStack.EMPTY)) {
					this.keep(drop);
				}
				if (this.places.size() < 64 && random.nextInt(8) == 0) {
					this.places.add(pos);
				}
			}
			remove(this.level, pos, state);
		}
		return fallen;
	}

	/** Sends a block flying, which lands as a block again. */
	static void throwAway(ServerLevel level, BlockPos pos, BlockState state, Vec3 from) {
		RandomSource random = level.getRandom();
		Vec3 away = Vec3.atCenterOf(pos).subtract(from).multiply(1.0, 0.0, 1.0).normalize();
		double speed = 0.2 + random.nextDouble() * 0.4;
		FallingBlockEntity rubble = FallingBlockEntity.fall(level, pos, state);
		rubble.setDeltaMovement(away.x * speed, 0.25 + random.nextDouble() * 0.45, away.z * speed);
		rubble.syncVelocity = true;
	}

	private static void remove(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
	}

	private static boolean isPlant(BlockState state) {
		return state.canBeReplaced() || state.is(BlockTags.LEAVES) || state.getBlock() instanceof VegetationBlock;
	}

	/** Puts the same things together, so that a house does not turn into hundreds of items lying around. */
	private void keep(ItemStack drop) {
		for (ItemStack kept : this.items) {
			if (ItemStack.isSameItemSameComponents(kept, drop)) {
				int moved = Math.min(drop.getCount(), kept.getMaxStackSize() - kept.getCount());
				kept.grow(moved);
				drop.shrink(moved);
			}
		}
		if (!drop.isEmpty()) {
			this.items.add(drop.copy());
		}
	}

	private void finish() {
		this.settle();
		Vec3 middle = this.pushedFrom;
		for (int i = 0; i < this.items.size(); i++) {
			Vec3 spot = this.places.isEmpty() ? middle : Vec3.atCenterOf(this.places.get(i % this.places.size()));
			ItemEntity item = new ItemEntity(this.level, spot.x, spot.y, spot.z, this.items.get(i));
			item.setPickUpDelay(40);
			this.level.addFreshEntity(item);
		}
	}

	private record Moved(BlockPos from, BlockState state, CompoundTag saved) {
	}

	/** Lets chests and furnaces drop down to whatever is left under them, with everything still inside. */
	private void settle() {
		List<Moved> moving = new ArrayList<>();
		this.containers.sort(Comparator.comparingInt(BlockPos::getY));
		for (BlockPos pos : this.containers) {
			BlockState state = this.level.getBlockState(pos);
			BlockEntity entity = this.level.getBlockEntity(pos);
			if (entity != null && Crushing.isContainer(state, this.level, pos)) {
				moving.add(new Moved(pos, state, entity.saveWithoutMetadata(this.level.registryAccess())));
			}
		}
		for (Moved container : moving) {
			BlockPos.MutableBlockPos to = container.from.mutable();
			while (to.getY() > this.level.getMinY() && this.isEmpty(to.below())) {
				to.move(Direction.DOWN);
			}
			if (to.equals(container.from)) {
				continue;
			}
			// Taking the contents away first, so that nothing spills out on the way.
			this.level.removeBlockEntity(container.from);
			this.level.setBlock(container.from, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			this.level.setBlock(to, container.state, Block.UPDATE_ALL);
			BlockEntity entity = this.level.getBlockEntity(to);
			if (entity != null) {
				entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, this.level.registryAccess(), container.saved));
				entity.setChanged();
				this.level.sendBlockUpdated(to, container.state, container.state, Block.UPDATE_CLIENTS);
			}
		}
	}

	private boolean isEmpty(BlockPos pos) {
		BlockState state = this.level.getBlockState(pos);
		return state.canBeReplaced() && state.getFluidState().isEmpty();
	}
}
