package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.IcicleBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SulfurSpikeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * Little sand, gravel, concrete powder, anvils and stalactites come down by the rules of the big ones, one pixel at a
 * time, and pile up. A dug block of sand still falls as a whole, see FallingPixels.
 */
public final class LittleFalling {
	/** As far as a column of little things is followed. */
	private static final int MOST_COLUMN = 256;

	/** How far something that falls has come, which says how hard an anvil or stalactite hits. */
	private record Fall(int distance, int length) {
	}

	private static final Map<Level, Map<BlockPos, Fall>> FALLS = new WeakHashMap<>();

	/** What a falling pixel finds below it. */
	private enum Below {
		/** Nothing that stops it. */
		OPEN,
		/** Water it sinks through, and things like torches that it goes past. */
		PAST,
		/** Something to come to rest on. */
		REST,
		/** Something like a slab, that it breaks on. */
		BREAK
	}

	private LittleFalling() {
	}

	/** Whether this little block may fall, so whoever has some has to look again when something changes. */
	public static boolean isLoose(Pixel pixel) {
		return pixel.isBuilt() && (pixel.state().getBlock() instanceof FallingBlock || pixel.state().getBlock() instanceof SpeleothemBlock);
	}

	/** Stalactites are not just taken away when they lose their hold, they fall. */
	static boolean isStalactite(BlockState state) {
		return state.getBlock() instanceof SpeleothemBlock && state.getValue(SpeleothemBlock.TIP_DIRECTION) == Direction.DOWN;
	}

	/** Which way little dripstone, an icicle or a spike put down by hand points: down from a ceiling, when it can hang there. */
	static BlockState pointed(BlockState state, Direction face, PixelLevel pixels, BlockPos at) {
		Direction wanted = face == Direction.DOWN ? Direction.DOWN : Direction.UP;
		BlockState turned = state.setValue(SpeleothemBlock.TIP_DIRECTION, wanted);
		BlockState put = turned.canSurvive(pixels, at) ? turned : state.setValue(SpeleothemBlock.TIP_DIRECTION, wanted.getOpposite());
		// The first icicle of several is drawn a little different.
		return put.trySetValue(BlockStateProperties.ATTACHED, !pixels.getBlockState(at.relative(put.getValue(SpeleothemBlock.TIP_DIRECTION).getOpposite())).is(put.getBlock()));
	}

	/** Moves everything loose in this block of pixels one down. */
	public static void step(ServerLevel level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity entity) || !entity.grid().hasLoose()) {
			return;
		}
		PixelGrid grid = entity.grid();
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		PixelLevel pixels = new PixelLevel(level);
		Map<BlockPos, Fall> falls = FALLS.computeIfAbsent(level, key -> new HashMap<>());
		List<BlockPos> left = new ArrayList<>();
		Map<BlockPos, BlockState> broken = new HashMap<>();
		List<Runnable> after = new ArrayList<>();

		// Bottom up, so that a whole pile goes down together.
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (!isLoose(grid.pixel(i))) {
				continue;
			}
			BlockPos from = first.offset(i & 15, i >> 8, i >> 4 & 15);
			Pixel pixel = pixels.pixel(from);
			if (!isLoose(pixel)) {
				continue;
			}
			BlockState state = pixel.state();
			if (state.getBlock() instanceof SpeleothemBlock) {
				if (!isStalactite(state)) {
					if (!state.canSurvive(pixels, from)) {
						pixels.set(from, Pixel.AIR);
						broken.put(from, state);
					}
					continue;
				}
				if (hangs(pixels, from)) {
					falls.remove(from);
					continue;
				}
				// The part of it that reaches into the block below has not heard yet that it is coming down.
				BlockPos under = PixelLevel.blockOf(from.below());
				if (!under.equals(pos) && isStalactite(pixels.pixel(from.below()).state())) {
					level.scheduleTick(under, Pixels.BLOCK.get(), 2);
				}
			}
			fall(level, pixels, falls, from, pixel, left, broken, after);
		}
		if (pixels.after().isEmpty()) {
			after.forEach(Runnable::run);
			return;
		}

		pixels.updateNeighbours();
		// A little cactus on top of what just went does not notice by itself.
		for (BlockPos from : left) {
			Pixel above = pixels.pixel(from.above());
			if (above.isBuilt() && !isLoose(above) && !above.state().canSurvive(pixels, from.above())) {
				pixels.set(from.above(), Pixel.AIR);
			}
		}
		if (!pixels.write()) {
			return;
		}
		// Or a little piston would still push it from where it was.
		Circuits.tellNow(level);
		// What lost its hold comes off, and what was wet leaves its water behind.
		pixels.before().forEach((at, before) -> {
			Pixel now = pixels.after().get(at);
			if (before.isBuilt() && !isLoose(before) && !TinyWater.isLiquid(before.state())
				&& !before.state().canBeReplaced() && (now.isAir() || TinyWater.isLiquid(now.state()))) {
				broken.put(at, before.state());
			}
		});
		broken.forEach((at, state) -> drop(level, at, state));
		after.forEach(Runnable::run);
	}

	private static void fall(
		ServerLevel level, PixelLevel pixels, Map<BlockPos, Fall> falls, BlockPos from, Pixel pixel,
		List<BlockPos> left, Map<BlockPos, BlockState> broken, List<Runnable> after
	) {
		BlockState state = pixel.state();
		BlockPos to = from.below();
		if (to.getY() < pixels.getMinY()) {
			pixels.set(from, Pixel.AIR);
			left.add(from);
			falls.remove(from);
			return;
		}
		// What is under it may be on its way down too, and then it is not there to land on yet.
		if (!level.isLoaded(PixelLevel.blockOf(to)) || isOnItsWay(pixels, falls, to)) {
			return;
		}
		// Concrete powder sets in the first water it touches.
		if (state.getBlock() instanceof ConcretePowderBlock powder && pixels.getFluidState(to).is(FluidTags.WATER)) {
			BlockState set = concrete(powder);
			BlockPos at = pixels.canChange(to) ? to : from;
			if (set != null && (at == from || TinyWater.isLiquid(pixels.pixel(to).state()))) {
				if (at != from) {
					pixels.set(from, Pixel.AIR);
					left.add(from);
				}
				pixels.set(at, Pixel.built(set));
				falls.remove(from);
				return;
			}
		}

		if (!falls.containsKey(from) && staysOn(state, pixels.getBlockState(to))) {
			return;
		}
		Below below = below(pixels, to);
		if (below == Below.REST) {
			// A stalactite does not stay standing where it comes down.
			if (isStalactite(state)) {
				pixels.set(from, leftBy(state));
				left.add(from);
				broken.put(from, state);
			}
			Fall landed = falls.remove(from);
			if (landed != null && hits(state)) {
				after.add(() -> land(level, from, state, landed));
			}
			return;
		}

		if (below == Below.PAST) {
			// As a falling block goes: past torches and through water, down to what it comes to rest on.
			for (int i = 0; i < MOST_COLUMN && pixels.canChange(to.below()); i++) {
				Below next = below(pixels, to.below());
				if (next != Below.OPEN && next != Below.PAST) {
					break;
				}
				to = to.below();
			}
			if (below(pixels, to) == Below.PAST && !TinyWater.isLiquid(pixels.pixel(to).state())) {
				below = Below.BREAK;
			}
		}

		Fall fallen = falls.remove(from);
		if (fallen == null) {
			fallen = new Fall(0, length(pixels, from));
		}
		pixels.set(from, leftBy(state));
		left.add(from);
		if (below == Below.BREAK) {
			broken.put(to, state);
			return;
		}
		pixels.set(to, state.hasProperty(SpeleothemBlock.WATERLOGGED) ? Pixel.built(state.setValue(SpeleothemBlock.WATERLOGGED, false)) : pixel);
		falls.put(to.immutable(), new Fall(fallen.distance + from.getY() - to.getY(), fallen.length));
	}

	/** Whether it hurts and sounds when it comes down. */
	private static boolean hits(BlockState state) {
		return state.is(BlockTags.ANVIL) || isStalactite(state);
	}

	/** What stays where it was, which is the water of a wet one. */
	private static Pixel leftBy(BlockState state) {
		return state.getFluidState().isEmpty() ? Pixel.AIR : Pixel.built(state.getFluidState().createLegacyBlock());
	}

	private static Below below(PixelLevel pixels, BlockPos at) {
		Pixel pixel = pixels.pixel(at);
		if (!pixels.canChange(at)) {
			// Part of a big block that tiny players cannot change. Without something solid there it breaks on it.
			return pixels.getBlockState(at).isAir() ? Below.BREAK : Below.REST;
		}
		if (pixel.isAir()) {
			return Below.OPEN;
		}
		if (!pixel.isBuilt()) {
			return Below.REST;
		}
		BlockState state = pixel.state();
		if (TinyWater.isLiquid(state)) {
			return Below.PAST;
		}
		if (state.canBeReplaced() && !(state.getBlock() instanceof SnowLayerBlock && state.getValue(SnowLayerBlock.LAYERS) > 1)) {
			return Below.OPEN;
		}
		VoxelShape shape = state.getCollisionShape(pixels, at);
		if (shape.isEmpty()) {
			return Below.PAST;
		}
		return shape.max(Direction.Axis.Y) >= 1.0 ? Below.REST : Below.BREAK;
	}

	/** Whether this one and what it stands on are still falling. */
	private static boolean isOnItsWay(PixelLevel pixels, Map<BlockPos, Fall> falls, BlockPos at) {
		BlockPos next = at;
		for (int i = 0; i < MOST_COLUMN && isFalling(pixels, next); i++) {
			next = next.below();
		}
		// The lowest one may have been put on a slab or torch, which is where it stays.
		return next != at && below(pixels, next) != Below.REST
			&& (falls.containsKey(next.above()) || !staysOn(pixels.pixel(next.above()).state(), pixels.getBlockState(next)));
	}

	/** Like a big one it stays on the slab or torch it was put on, and only breaks on one it comes down on. */
	private static boolean staysOn(BlockState state, BlockState under) {
		return state.getBlock() instanceof FallingBlock && !FallingBlock.isFree(under);
	}

	private static boolean isFalling(PixelLevel pixels, BlockPos at) {
		Pixel pixel = pixels.pixel(at);
		return isLoose(pixel) && (pixel.state().getBlock() instanceof FallingBlock || isStalactite(pixel.state()) && !hangs(pixels, at));
	}

	/** Whether a little stalactite still hangs from something. */
	private static boolean hangs(PixelLevel pixels, BlockPos at) {
		BlockPos top = at;
		for (int i = 0; i < MOST_COLUMN && isStalactite(pixels.pixel(top.above()).state()); i++) {
			top = top.above();
		}
		BlockState state = pixels.pixel(top).state();
		return state.canSurvive(pixels, top);
	}

	/** How long the stalactite is that this is the tip of. */
	private static int length(PixelLevel pixels, BlockPos tip) {
		int length = 1;
		while (length < MOST_COLUMN && isStalactite(pixels.pixel(tip.above(length)).state())) {
			length++;
		}
		return length;
	}

	/** Falling anvils and stalactites hurt whoever is their size and in the way, as the big ones do. */
	private static void land(ServerLevel level, BlockPos at, BlockState state, Fall fall) {
		Vec3 middle = Vec3.atCenterOf(at).scale(1.0 / PixelGrid.SIZE);
		boolean stalactite = isStalactite(state);
		int far = Mth.ceil(fall.distance - 1.0F);
		float damage = Math.max(0, Math.min(Mth.floor(far * (stalactite ? Math.max(fall.length, 6) : 2.0F)), 40));
		// Only the tip of a stalactite hurts.
		if (damage > 0.0F) {
			DamageSource source = stalactite ? level.damageSources().fallingStalactite(null) : level.damageSources().anvil(null);
			PixelRegion region = region(at);
			level.getEntitiesOfClass(LivingEntity.class, region.box(),
					EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(EntitySelector.LIVING_ENTITY_STILL_ALIVE).and(TinySize::isTiny))
				.forEach(hit -> hit.hurt(source, damage));
		}
		if (stalactite) {
			sound(level, middle, state.getBlock() instanceof IcicleBlock ? SoundEvents.ICICLE_LAND
				: state.getBlock() instanceof SulfurSpikeBlock ? SoundEvents.SULFUR_SPIKE_LAND : SoundEvents.POINTED_DRIPSTONE_LAND);
			return;
		}
		SoundEvent landed = SoundEvents.ANVIL_LAND;
		if (damage > 0.0F && level.getRandom().nextFloat() < 0.05F + far * 0.05F) {
			BlockState worse = AnvilBlock.damage(state);
			PixelLevel pixels = new PixelLevel(level);
			pixels.set(at, worse == null ? Pixel.AIR : Pixel.built(worse));
			pixels.write();
			landed = worse == null ? SoundEvents.ANVIL_DESTROY : landed;
		}
		sound(level, middle, landed);
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent sound) {
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, sound == SoundEvents.ANVIL_LAND ? 0.3F : 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
	}

	private static void drop(ServerLevel level, BlockPos at, BlockState state) {
		PixelRegion region = region(at);
		TinyDrops.drop(level, region, Materials.ofBuilt(level, region.pos(), state, null, ItemStack.EMPTY));
		if (state.is(BlockTags.ANVIL)) {
			sound(level, region.box().getCenter(), SoundEvents.ANVIL_DESTROY);
		}
	}

	private static PixelRegion region(BlockPos pixel) {
		return new PixelRegion(PixelLevel.blockOf(pixel), PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15), 1);
	}

	/** What this powder sets to in water, or null when a mod calls it something else. */
	@Nullable
	static BlockState concrete(ConcretePowderBlock powder) {
		Identifier name = BuiltInRegistries.BLOCK.getKey(powder).withPath(path -> path.replace("_concrete_powder", "_concrete"));
		Block concrete = BuiltInRegistries.BLOCK.getValue(name);
		return concrete != powder && concrete != Blocks.AIR ? concrete.defaultBlockState() : null;
	}
}
