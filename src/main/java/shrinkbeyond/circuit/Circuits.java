package shrinkbeyond.circuit;

import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.level.ExplosionDamageCalculator;
import java.util.Optional;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.GameEventTags;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Tilt;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.Littles;
import shrinkbeyond.little.RollingCart;
import shrinkbeyond.mixin.CircuitWireAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittleBells;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleDecor;
import shrinkbeyond.play.LittleCrafter;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.play.LittleStores;

/**
 * Makes tiny redstone and tiny gardens work, by the game's own rules. Every block with such things in it, and the blocks
 * around it, is copied into a hidden world where each pixel is a full block. The game runs it there, and what changes is
 * copied back. Big redstone next to it is heard in the hidden world, and what the little one gives out reaches back.
 */
public final class Circuits {
	/** Keeps a column of the hidden world running, along with the ones around it, where something may be thrown. */
	private static final TicketType<ChunkPos> TICKET = TicketType.create("shrinkbeyond_circuit", Comparator.comparingLong(ChunkPos::toLong));

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ShrinkBeyond.ID);
	private static final RegistryObject<SignalBlock> SIGNAL = BLOCKS.register("signal", () -> new SignalBlock(
		BlockBehaviour.Properties.of()
			.strength(-1.0F, 3600000.0F)
			.noLootTable()
			.noOcclusion()
			.pushReaction(PushReaction.BLOCK)
			.isRedstoneConductor((state, level, pos) -> false)
	));

	private static final RegistryObject<BigLavaBlock> BIG_LAVA = BLOCKS.register("big_lava", () -> new BigLavaBlock(
		BlockBehaviour.Properties.of()
			.strength(-1.0F, 3600000.0F)
			.noLootTable()
			.noOcclusion()
			.noCollission()
			.pushReaction(PushReaction.BLOCK)
	));

	/** How long water has to stand still before it is left alone, which is many times what it takes to move. */
	private static final int STILL_AFTER = 100;
	/** Lava takes its time, up to four times as long as it usually does for a step. */
	private static final int LAVA_STILL_AFTER = 300;

	private static final Map<ResourceKey<Level>, Circuitry> WORLDS = new HashMap<>();
	/** Pixels of the hidden world that changed. */
	private static final LongLinkedOpenHashSet CHANGED = new LongLinkedOpenHashSet();
	/** Pixels of the hidden world with a dropper or dispenser that redstone set off. */
	private static final LongLinkedOpenHashSet FIRED = new LongLinkedOpenHashSet();
	/** Pixels of the hidden world standing for a container that got fuller or emptier. */
	private static final LongLinkedOpenHashSet FILLED = new LongLinkedOpenHashSet();
	/** Little observers that a big block next to them changed in front of. */
	private static final LongLinkedOpenHashSet GLIMPSED = new LongLinkedOpenHashSet();
	/** Moving pistons whose load has already been copied back to where it is going. */
	private static final Set<PistonMovingBlockEntity> MOVED = Collections.newSetFromMap(new WeakHashMap<>());
	/** How many circuits each column of the hidden world has. */
	private static final Long2IntOpenHashMap COLUMNS = new Long2IntOpenHashMap();
	/**
	 * The live block that is looking at what the big blocks around it give. What it gives them itself must not come back:
	 * a little lever on a big stone powers all of that stone for the big world, but only the pixel under it for itself.
	 */
	private static BlockEntity listener;

	/** The circuits of one world. */
	private static final class Circuitry {
		/** Blocks with working things in them. */
		final Set<BlockPos> live = new LinkedHashSet<>();
		/** Every block that is copied to the hidden world: the live ones and everything around them. */
		final Map<BlockPos, Copy> copies = new HashMap<>();
		/** Blocks that may have become live, or stopped being it. */
		final Set<BlockPos> touched = new LinkedHashSet<>();
		/** Copies that have to be brought up to date. */
		final Set<BlockPos> stale = new LinkedHashSet<>();
		/** Live blocks that have to hear again what is around them. */
		final Set<BlockPos> listening = new LinkedHashSet<>();
		/** Live blocks that may give other power than before. */
		final Set<BlockPos> speaking = new LinkedHashSet<>();
		/** Blocks that have only just become live. */
		final Set<BlockPos> added = new LinkedHashSet<>();
		/** Blocks that are only live because water may move there, and when something last did. */
		final Map<BlockPos, Long> stirred = new HashMap<>();
		/** Blocks whose water has stood still for a while. They are left out until something near them changes. */
		final Set<BlockPos> asleep = new HashSet<>();
		/** Blocks with nothing little built in them where little TNT is burning, and when it last was. */
		final Map<BlockPos, Long> fused = new HashMap<>();
		/** Blocks with little flames in them. */
		final Set<BlockPos> burning = new HashSet<>();
		/** Blocks with little sculk sensors in them. */
		final Set<BlockPos> sensing = new HashSet<>();
	}

	private static final class Copy {
		/** What was last put in the hidden world, or found there. */
		final BlockState[] states = new BlockState[PixelGrid.VOLUME];
		/** Where something stands that is not made of pixels, which pistons leave where it is. */
		final BitSet fixed = new BitSet(PixelGrid.VOLUME);
		/** Pieces of big blocks. They stay pieces of those blocks, also when a piston moves them. */
		final BitSet natural = new BitSet(PixelGrid.VOLUME);
		/** The power this block gives into a live block on each side: all of it, and the part dust gets in the high bits. */
		final int[] heard = new int[6];
		int users;
	}

	private record Change(BlockPos at, BlockState state, boolean first) {
	}

	private Circuits() {
	}

	public static void register(IEventBus bus) {
		BLOCKS.register(bus);
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> tick(event.getServer()));
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
			WORLDS.clear();
			CHANGED.clear();
			FIRED.clear();
			FILLED.clear();
			GLIMPSED.clear();
			MOVED.clear();
			COLUMNS.clear();
			LittlePush.clear();
			Hidden.clear();
		});
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, EntityJoinLevelEvent.class, Circuits::onJoin);
		// Little sensors hear what goes on out here, also what is too quiet for big ones to be told about.
		MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, VanillaGameEvent.class, event ->
			hear(event.getLevel(), event.getEventPosition(), BuiltInRegistries.GAME_EVENT.wrapAsHolder(event.getVanillaEvent()), event.getContext()));
		MinecraftForge.EVENT_BUS.addListener((PlayLevelSoundEvent.AtPosition event) -> {
			if (isHidden(event.getLevel()) && event.getSound() != null) {
				Hidden.Place place = Hidden.real(event.getPosition());
				if (place != null) {
					Vec3 at = place.at();
					place.level().playSound(null, at.x, at.y, at.z, event.getSound(), event.getSource(), event.getNewVolume() * 0.35F, event.getNewPitch() * 1.6F);
				}
				event.setCanceled(true);
			}
		});
		// A little explosion only breaks little things, but it hurts whoever is close to it.
		MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Detonate event) -> {
			// A gust of wind breaks and hurts nothing.
			Hidden.Place place = isHidden(event.getLevel()) && event.getExplosion().getBlockInteraction() != Explosion.BlockInteraction.TRIGGER_BLOCK
				? Hidden.real(event.getExplosion().center())
				: null;
			if (place != null) {
				Vec3 at = place.at();
				// It throws as far as it is big, not as far as the game would throw someone by it.
				ExplosionDamageCalculator weak = new SimpleExplosionDamageCalculator(
					false, true, Optional.of((float) TinySize.TINY_SCALE), Optional.empty()
				);
				place.level().explode(
					null, null, weak, at.x, at.y, at.z, 0.25F, false, Level.ExplosionInteraction.NONE,
					ParticleTypes.POOF, ParticleTypes.POOF, SoundEvents.GENERIC_EXPLODE
				);
				// The game's own flash is two blocks wide. These are as small as what blew up.
				place.level().sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 12, 0.03, 0.03, 0.03, 0.01);
				place.level().sendParticles(Littles.SMOKE.get(), at.x, at.y, at.z, 12, 0.03, 0.03, 0.03, 0.0);
			}
		});
	}

	// What the rest of the mod tells us

	/** A block of a world changed, or what is in it. */
	public static void changed(Level level, BlockPos pos) {
		if (level.isClientSide || !Hidden.has(level, pos)) {
			return;
		}
		Circuitry circuits = WORLDS.computeIfAbsent(level.dimension(), key -> new Circuitry());
		circuits.touched.add(pos.immutable());
		disturb(circuits, pos);
		circuits.stirred.replace(pos, level.getGameTime());
		notice(circuits, pos);
	}

	/** Water that stood still looks again at what is around it. */
	private static void disturb(Circuitry circuits, BlockPos pos) {
		if (circuits.asleep.isEmpty()) {
			return;
		}
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			if (circuits.asleep.remove(near)) {
				circuits.touched.add(near.immutable());
			}
		}
	}

	/** Called for every block that is set anywhere. */
	public static void onBlockSet(Level level, BlockPos pos) {
		if (isHidden(level)) {
			CHANGED.add(pos.asLong());
			return;
		}
		Circuitry circuits = WORLDS.get(level.dimension());
		if (circuits != null) {
			disturb(circuits, pos);
		}
		if (circuits != null && circuits.copies.containsKey(pos)) {
			circuits.touched.add(pos.immutable());
			notice(circuits, pos);
		}
	}

	private static void notice(Circuitry circuits, BlockPos pos) {
		if (circuits.copies.containsKey(pos)) {
			circuits.stale.add(pos.immutable());
			for (Direction direction : Direction.values()) {
				if (circuits.live.contains(pos.relative(direction))) {
					circuits.listening.add(pos.relative(direction));
				}
			}
		}
	}

	/** Something next to a block of pixels may give it other power now. */
	public static void listen(Level level, BlockPos pos) {
		Circuitry circuits = level.isClientSide ? null : WORLDS.get(level.dimension());
		if (circuits != null && circuits.live.contains(pos)) {
			circuits.listening.add(pos.immutable());
		}
	}

	/** Whether redstone dust is working out its own power right now. */
	public static boolean isDustAsking() {
		return !wire().shrinkbeyond$shouldSignal();
	}

	public static boolean isListening(BlockEntity pixels) {
		return listener == pixels;
	}

	/** Whether the hidden world runs this block, and so looks after what is in it. */
	public static boolean runs(Level level, BlockPos pos) {
		Circuitry circuits = WORLDS.get(level.dimension());
		return circuits != null && circuits.live.contains(pos);
	}

	private static CircuitWireAccessor wire() {
		return (CircuitWireAccessor) Blocks.REDSTONE_WIRE;
	}

	public static boolean isHidden(Object level) {
		return level instanceof ServerLevel server && server.dimension() == Hidden.WORLD;
	}

	/** Whether this is part of something that a little piston cannot move, like a big chest. */
	public static boolean isFixed(Level level, BlockPos hidden) {
		Hidden.Owner owner = Hidden.owner(hidden);
		Circuitry circuits = owner == null ? null : WORLDS.get(owner.world());
		Copy copy = circuits == null ? null : circuits.copies.get(owner.block());
		return copy != null && copy.fixed.get(Hidden.index(hidden));
	}

	// What little sculk sensors hear

	/**
	 * Something made a vibration out here. Little sensors close enough, as far for their size as big ones hear, get to
	 * hear it where it happened. Everything else the game checks about who made it is checked here, as they are not in the
	 * hidden world themselves.
	 */
	public static void hear(Level level, Vec3 at, Holder<GameEvent> event, GameEvent.Context context) {
		Circuitry circuits = level.isClientSide ? null : WORLDS.get(level.dimension());
		if (circuits == null || circuits.sensing.isEmpty() || !event.is(GameEventTags.VIBRATIONS)) {
			return;
		}
		BlockPos block = BlockPos.containing(at);
		// A calibrated one hears 16 pixels far, which is a whole block.
		if (circuits.sensing.stream().noneMatch(sensor -> Math.abs(sensor.getX() - block.getX()) <= 1
			&& Math.abs(sensor.getY() - block.getY()) <= 1 && Math.abs(sensor.getZ() - block.getZ()) <= 1) || !Hidden.has(level, block)) {
			return;
		}
		Entity source = context.sourceEntity();
		if (source != null && (source.isSpectator() || source.dampensVibrations()
			|| source.isSteppingCarefully() && event.is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING)
			|| event.is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING) && onWool(source))) {
			return;
		}
		ServerLevel hidden = level.getServer().getLevel(Hidden.WORLD);
		Vec3 there = Vec3.atLowerCornerOf(Hidden.of(level.dimension(), block)).add(at.subtract(Vec3.atLowerCornerOf(block)).scale(PixelGrid.SIZE));
		hidden.gameEvent(event, there, new GameEvent.Context(null, context.affectedState()));
	}

	/** Little wool and carpet muffle the steps of whoever is their size, as big ones do. */
	private static boolean onWool(Entity entity) {
		if (!TinySize.fitsInTinyPlaces(entity)) {
			return false;
		}
		BlockPos pixel = BlockPos.containing(entity.position().scale(PixelGrid.SIZE).subtract(0.0, 1.0E-3, 0.0));
		return entity.level().getBlockEntity(PixelLevel.blockOf(pixel)) instanceof PixelBlockEntity pixels
			&& pixels.grid().get(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15).is(BlockTags.DAMPENS_VIBRATIONS);
	}

	// What little containers and rails need

	/** Redstone set off a dropper or dispenser. What is in it is out in the world, and comes out there. */
	public static void fire(BlockPos hidden) {
		FIRED.add(hidden.asLong());
	}

	/** How full the little container at this spot is, as a comparator reads it. */
	public static int fill(BlockPos hidden) {
		PixelBlockEntity pixels = pixelsAt(hidden);
		Container inside = pixels == null ? null : LittleStores.whole(pixels, Hidden.index(hidden));
		return inside == null ? 0 : LittleDecor.signal(pixels.getLevel(), inside);
	}

	/** How many have the little trapped chest at this spot open. */
	public static int viewers(BlockPos hidden) {
		PixelBlockEntity pixels = pixelsAt(hidden);
		return pixels == null ? 0 : LittleStores.viewers(pixels.getLevel(), pixels.getBlockPos(), Hidden.index(hidden));
	}

	/** A little bell was rung in there, so the one out here swings. */
	public static void rang(BlockPos hidden, Direction side) {
		PixelBlockEntity pixels = pixelsAt(hidden);
		if (pixels != null) {
			LittleBells.rang(pixels, Hidden.index(hidden), side);
		}
	}

	public static void contentsChanged(BlockEntity pixels, int index) {
		if (pixels.getLevel() instanceof ServerLevel level && Hidden.has(level, pixels.getBlockPos())) {
			FILLED.add(Hidden.of(level.dimension(), pixels.getBlockPos(), index).asLong());
		}
	}

	private static LittleContainer containerAt(BlockPos hidden) {
		PixelBlockEntity pixels = pixelsAt(hidden);
		return pixels == null ? null : pixels.container(Hidden.index(hidden));
	}

	/** The block of pixels out in the real world that this spot is a copy of. */
	private static PixelBlockEntity pixelsAt(BlockPos hidden) {
		Hidden.Owner owner = Hidden.owner(hidden);
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		ServerLevel level = owner == null || server == null ? null : server.getLevel(owner.world());
		return level != null && level.getBlockEntity(owner.block()) instanceof PixelBlockEntity pixels ? pixels : null;
	}

	/** A little comparator may read something else now from what is at this spot. */
	public static void lookAgain(BlockPos hidden) {
		FILLED.add(hidden.asLong());
	}

	/** What the little observer at this spot looks at changed, in a way that does not show in the hidden world. */
	public static void glimpse(BlockPos hidden) {
		GLIMPSED.add(hidden.asLong());
	}

	/** Looks after a block while little TNT burns there, also when there is nothing little built in it. */
	public static void light(ServerLevel level, BlockPos block) {
		if (Hidden.has(level, block)) {
			Circuitry circuits = WORLDS.computeIfAbsent(level.dimension(), key -> new Circuitry());
			circuits.fused.put(block.immutable(), level.getGameTime());
			circuits.touched.add(block.immutable());
		}
	}

	/** Lets go of those again once nothing burns there any more. */
	private static void burnOut(ServerLevel level, ServerLevel hidden, Circuitry circuits) {
		long now = level.getGameTime();
		for (var entry : new ArrayList<>(circuits.fused.entrySet())) {
			BlockPos origin = Hidden.of(level.dimension(), entry.getKey());
			// As with water, nothing burns before the hidden world there has loaded.
			if (!hidden.isPositionEntityTicking(origin)
				|| !hidden.getEntitiesOfClass(PrimedTnt.class, new AABB(origin).inflate(2 * PixelGrid.SIZE)).isEmpty()) {
				circuits.fused.put(entry.getKey(), now);
			} else if (now - entry.getValue() >= 5) {
				circuits.fused.remove(entry.getKey());
				circuits.touched.add(entry.getKey());
			}
		}
	}

	/** Lets little dispensers do their job, and little comparators and observers see what changed next to them. */
	private static void work(MinecraftServer server, ServerLevel hidden) {
		for (long packed : FIRED.toLongArray()) {
			BlockPos at = BlockPos.of(packed);
			LittleContainer inside = containerAt(at);
			Hidden.Owner owner = Hidden.owner(at);
			if (inside != null && inside.block() instanceof DispenserBlock
				&& server.getLevel(owner.world()).getBlockEntity(owner.block()) instanceof PixelBlockEntity pixels) {
				int index = Hidden.index(at);
				LittleMachines.fire(server.getLevel(owner.world()), new PixelRegion(owner.block(), index, 1), pixels.grid().get(index), inside);
			}
			if (inside != null && inside.block() instanceof CrafterBlock
				&& server.getLevel(owner.world()).getBlockEntity(owner.block()) instanceof PixelBlockEntity pixels) {
				int index = Hidden.index(at);
				LittleCrafter.craft(server.getLevel(owner.world()), new PixelRegion(owner.block(), index, 1), pixels.grid().get(index), inside, hidden, at);
			}
		}
		FIRED.clear();
		for (long packed : FILLED.toLongArray()) {
			BlockPos at = BlockPos.of(packed);
			if (Hidden.owner(at) != null) {
				Block block = hidden.getBlockState(at).getBlock();
				hidden.updateNeighbourForOutputSignal(at, block);
				// A trapped chest gives power by who has it open, also through the block under it.
				if (block instanceof TrappedChestBlock) {
					hidden.updateNeighborsAt(at, block);
					hidden.updateNeighborsAt(at.below(), block);
				}
			}
		}
		FILLED.clear();
		for (long packed : GLIMPSED.toLongArray()) {
			BlockPos at = BlockPos.of(packed);
			BlockState state = hidden.getBlockState(at);
			if (Hidden.owner(at) != null && state.getBlock() instanceof ObserverBlock) {
				Direction watched = state.getValue(ObserverBlock.FACING);
				state.updateShape(watched, hidden.getBlockState(at.relative(watched)), hidden, at, at.relative(watched));
			}
		}
		GLIMPSED.clear();
	}

	/** Which carts are on a little detector rail, seen from the hidden world. */
	public static List<AbstractMinecart> cartsOn(AABB hidden, Class<? extends AbstractMinecart> kind) {
		List<AbstractMinecart> carts = new ArrayList<>();
		RollingCart moving = RollingCart.moving();
		if (moving != null && kind.isInstance(moving) && moving.getBoundingBox().intersects(hidden)) {
			carts.add(moving);
		}
		Hidden.Place place = Hidden.real(hidden.getCenter());
		if (place != null) {
			AABB box = AABB.ofSize(place.at(), hidden.getXsize() / PixelGrid.SIZE, hidden.getYsize() / PixelGrid.SIZE, hidden.getZsize() / PixelGrid.SIZE);
			place.level().getEntitiesOfClass(LittleCart.class, box).stream().filter(kind::isInstance).forEach(carts::add);
		}
		return carts;
	}

	/** Who stands on a little plate, which is in the world and not in the hidden one. */
	public static <T extends Entity> int countOn(AABB hidden, Class<T> kind) {
		return standingOn(hidden, kind).size();
	}

	/** The same for who is in a little tripwire. */
	public static <T extends Entity> List<T> standingOn(AABB hidden, Class<T> kind) {
		Hidden.Place place = Hidden.real(hidden.getCenter());
		if (place == null) {
			return List.of();
		}
		AABB box = AABB.ofSize(place.at(), hidden.getXsize() / PixelGrid.SIZE, hidden.getYsize() / PixelGrid.SIZE, hidden.getZsize() / PixelGrid.SIZE);
		return place.level().getEntitiesOfClass(kind, box, EntitySelector.NO_SPECTATORS.and(entity -> !entity.isIgnoringBlockTriggers()));
	}

	// What tiny players do with working things

	/** Pulls a little lever, sets a little repeater and so on. */
	public static boolean use(ServerLevel level, BlockPos block, int index, Player player, Direction face) {
		ServerLevel hidden = ready(level, block, index);
		if (hidden == null) {
			return false;
		}
		BlockPos at = Hidden.of(level.dimension(), block, index);
		return hidden.getBlockState(at).useWithoutItem(hidden, player, new BlockHitResult(Vec3.atCenterOf(at), face, at, false)).consumesAction();
	}

	public static boolean bonemeal(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = ready(level, block, index);
		if (hidden == null) {
			return false;
		}
		BlockPos at = Hidden.of(level.dimension(), block, index);
		BlockState state = hidden.getBlockState(at);
		if (!(state.getBlock() instanceof BonemealableBlock plant) || !plant.isValidBonemealTarget(hidden, at, state)) {
			return false;
		}
		if (plant.isBonemealSuccess(hidden, hidden.random, at, state)) {
			plant.performBonemeal(hidden, hidden.random, at, state);
		}
		return true;
	}

	/**
	 * Bone meal on something the hidden world does not look after, like moss: it is copied there for this one moment.
	 * Returns false when the game would not use it up.
	 */
	public static boolean bonemealOnce(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = level.getServer().getLevel(Hidden.WORLD);
		if (hidden == null || !Hidden.has(level, block)) {
			return false;
		}
		Circuitry circuits = WORLDS.computeIfAbsent(level.dimension(), key -> new Circuitry());
		settle(level, hidden, circuits);
		if (!circuits.live.contains(block)) {
			add(level, hidden, circuits, block.immutable());
		}
		boolean used = bonemeal(level, block, index);
		bringBack(level.getServer(), hidden);
		// Whether it goes on being looked after is for the next look to say.
		circuits.touched.add(block.immutable());
		return used;
	}

	/** Lights fuses: a little block of TNT appears here, as from a dispenser. */
	public static boolean prime(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = ready(level, block, index);
		if (hidden == null) {
			return false;
		}
		Vec3 at = Vec3.atBottomCenterOf(Hidden.of(level.dimension(), block, index));
		hidden.addFreshEntity(new PrimedTnt(hidden, at.x, at.y, at.z, null));
		hidden.playSound(null, at.x, at.y, at.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.0F);
		return true;
	}

	/** Sets light to a little block of TNT. */
	public static boolean ignite(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = ready(level, block, index);
		if (hidden == null) {
			return false;
		}
		BlockPos at = Hidden.of(level.dimension(), block, index);
		BlockState state = hidden.getBlockState(at);
		if (!(state.getBlock() instanceof TntBlock)) {
			return false;
		}
		state.onCaughtFire(hidden, at, null, null);
		hidden.removeBlock(at, false);
		return true;
	}

	/** Shears are about to cut little string, which then goes without setting anything off. */
	public static void disarm(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = ready(level, block, index);
		if (hidden == null) {
			return;
		}
		BlockPos at = Hidden.of(level.dimension(), block, index);
		BlockState state = hidden.getBlockState(at);
		if (state.getBlock() instanceof TripWireBlock) {
			hidden.setBlock(at, state.setValue(TripWireBlock.DISARMED, true), Block.UPDATE_INVISIBLE);
		}
	}

	/** Something flew into a pixel. Little targets, bells and TNT care. */
	public static void struck(ServerLevel level, BlockHitResult hit, Projectile projectile) {
		BlockPos pixel = Littles.pixelHit(hit);
		BlockPos block = PixelLevel.blockOf(pixel);
		int index = PixelGrid.index(pixel.getX() & 15, pixel.getY() & 15, pixel.getZ() & 15);
		if (!block.equals(hit.getBlockPos()) || !(level.getBlockEntity(block) instanceof PixelBlockEntity pixels)) {
			return;
		}
		Block struck = pixels.grid().get(index).getBlock();
		ServerLevel hidden = struck instanceof TargetBlock || struck instanceof TntBlock || struck instanceof BellBlock
			|| struck instanceof BigDripleafBlock ? ready(level, block, index) : null;
		if (hidden == null) {
			return;
		}
		BlockPos at = Hidden.of(level.dimension(), block, index);
		// Where on the pixel it hit, which a target minds.
		Vec3 there = Vec3.atLowerCornerOf(at).add(hit.getLocation().scale(PixelGrid.SIZE).subtract(Vec3.atLowerCornerOf(pixel)));
		BlockState state = hidden.getBlockState(at);
		state.onProjectileHit(hidden, state, new BlockHitResult(there, hit.getDirection(), at, false), projectile);
	}

	/** The hidden world with this pixel in it, or null when it is not looked after. */
	public static ServerLevel ready(ServerLevel level, BlockPos block, int index) {
		ServerLevel hidden = level.getServer().getLevel(Hidden.WORLD);
		Circuitry circuits = WORLDS.get(level.dimension());
		if (hidden == null || circuits == null) {
			return null;
		}
		// It may have been put there just now.
		settle(level, hidden, circuits);
		Copy copy = circuits.copies.get(block);
		return copy == null || copy.states[index] == null ? null : hidden;
	}

	/** Someone is inside a block of pixels, and may be standing on a little pressure plate or walking into little string. */
	public static void touch(ServerLevel level, BlockPos block, Entity entity) {
		ServerLevel hidden = level.getServer().getLevel(Hidden.WORLD);
		Circuitry circuits = WORLDS.get(level.dimension());
		if (hidden == null || circuits == null || !circuits.live.contains(block) || !(level.getBlockEntity(block) instanceof PixelBlockEntity pixels)) {
			return;
		}
		AABB box = entity.getBoundingBox().move(-block.getX(), -block.getY(), -block.getZ());
		for (int x = pixel(box.minX); x <= pixel(box.maxX - 1.0E-7); x++) {
			for (int y = pixel(box.minY); y <= pixel(box.maxY - 1.0E-7); y++) {
				for (int z = pixel(box.minZ); z <= pixel(box.maxZ - 1.0E-7); z++) {
					if (feels(pixels.grid().get(x, y, z))) {
						BlockPos at = Hidden.of(level.dimension(), block, PixelGrid.index(x, y, z));
						BlockState state = hidden.getBlockState(at);
						if (state.getBlock() instanceof BigDripleafBlock) {
							tilt(hidden, at, state, entity, block.getY() + (y + 0.6875) / PixelGrid.SIZE);
						} else if (feels(state)) {
							state.entityInside(hidden, at, entity);
						}
					}
				}
			}
		}
	}

	private static boolean feels(BlockState state) {
		// Buttons for the arrows that stick in them.
		return state.getBlock() instanceof BasePressurePlateBlock || state.getBlock() instanceof TripWireBlock
			|| state.getBlock() instanceof ButtonBlock || state.getBlock() instanceof BigDripleafBlock;
	}

	/**
	 * A little big dripleaf gives way under whoever stands on it. The game looks at where they are, which in there is
	 * not where they are out here.
	 */
	private static void tilt(ServerLevel hidden, BlockPos at, BlockState state, Entity entity, double above) {
		if (state.getValue(BlockStateProperties.TILT) == Tilt.NONE && entity.onGround() && entity.getY() > above && !hidden.hasNeighborSignal(at)) {
			hidden.setBlock(at, state.setValue(BlockStateProperties.TILT, Tilt.UNSTABLE), Block.UPDATE_CLIENTS);
			hidden.scheduleTick(at, state.getBlock(), 10);
		}
	}

	private static int pixel(double along) {
		return Math.clamp((int) Math.floor(along * PixelGrid.SIZE), 0, PixelGrid.SIZE - 1);
	}

	// Every tick

	private static void tick(MinecraftServer server) {
		ServerLevel hidden = server.getLevel(Hidden.WORLD);
		if (hidden == null || WORLDS.isEmpty()) {
			CHANGED.clear();
			FIRED.clear();
			FILLED.clear();
			GLIMPSED.clear();
			return;
		}
		WORLDS.forEach((key, circuits) -> {
			ServerLevel level = server.getLevel(key);
			settleDown(level, hidden, circuits);
			burnOut(level, hidden, circuits);
			settle(level, hidden, circuits);
			grow(level, hidden, circuits);
			Burning.rain(level, circuits.burning);
			if (!circuits.live.isEmpty()) {
				// A world without players stops moving things after a while.
				hidden.resetEmptyTime();
			}
		});
		bringBack(server, hidden);
		Burning.forget();
		work(server, hidden);
		WORLDS.forEach((key, circuits) -> speak(server.getLevel(key), hidden, circuits));
		for (Entity lit : hidden.getEntities(EntityType.TNT, tnt -> true)) {
			Hidden.Place place = Hidden.real(lit.position().add(0.0, 0.5, 0.0));
			if (place != null) {
				place.level().sendParticles(Littles.SMOKE.get(), place.at().x, place.at().y, place.at().z, 1, 0.01, 0.01, 0.01, 0.0);
			}
		}
	}

	/** Brings the hidden world up to date with what happened in this one. */
	private static void settle(ServerLevel level, ServerLevel hidden, Circuitry circuits) {
		for (BlockPos pos : drain(circuits.touched)) {
			Burning.count(level, circuits.burning, pos);
			if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && !pixels.isRemoved()
				&& pixels.grid().hasSensors()) {
				circuits.sensing.add(pos);
			} else {
				circuits.sensing.remove(pos);
			}
			boolean wet = !circuits.asleep.contains(pos) && isWet(level, pos);
			if (wet) {
				circuits.stirred.putIfAbsent(pos, level.getGameTime());
			} else {
				circuits.stirred.remove(pos);
			}
			boolean live = wet || circuits.fused.containsKey(pos) || isLive(level, pos);
			if (live != circuits.live.contains(pos)) {
				if (live) {
					add(level, hidden, circuits, pos);
				} else {
					remove(level, hidden, circuits, pos);
				}
			} else if (live) {
				circuits.speaking.add(pos);
			}
		}
		for (BlockPos pos : drain(circuits.listening)) {
			if (circuits.live.contains(pos)) {
				hear(level, circuits, pos);
				circuits.speaking.add(pos);
			}
		}
		List<Change> changes = new ArrayList<>();
		for (BlockPos pos : drain(circuits.stale)) {
			Copy copy = circuits.copies.get(pos);
			if (copy != null) {
				compare(level, hidden, pos, copy, changes);
			}
		}
		apply(hidden, changes);
		for (BlockPos pos : drain(circuits.added)) {
			if (circuits.live.contains(pos)) {
				wake(hidden, Hidden.of(level.dimension(), pos));
			}
		}
	}

	/**
	 * Water that was only just copied does not know yet that it can run somewhere, so everything wet in or around a block
	 * that became live is told to look.
	 */
	private static void wake(ServerLevel hidden, BlockPos origin) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			at.setWithOffset(origin, i & 15, i >> 8, i >> 4 & 15);
			BlockState state = hidden.getBlockState(at);
			if (!state.getFluidState().isEmpty()) {
				flow(hidden, at);
				bubble(hidden, at.immutable(), state);
				if (state.getBlock() instanceof LiquidBlock) {
					meet(hidden, at.immutable());
				}
			} else if (state.getBlock() instanceof FireBlock) {
				hidden.scheduleTick(at.immutable(), state.getBlock(), 30 + hidden.random.nextInt(10));
			} else if (state.isAir()) {
				for (Direction direction : Direction.values()) {
					if (direction != Direction.DOWN && !hidden.getFluidState(next.setWithOffset(at, direction)).isEmpty()) {
						flow(hidden, next);
					}
				}
			}
		}
	}

	/** The same for columns of bubbles over soul sand and magma, which may have to start or stop. */
	private static void bubble(ServerLevel hidden, BlockPos at, BlockState state) {
		if (state.is(Blocks.BUBBLE_COLUMN)) {
			hidden.scheduleTick(at, state.getBlock(), 5);
		} else if (state.is(Blocks.WATER) && state.getFluidState().isSource()) {
			BlockState below = hidden.getBlockState(at.below());
			if (below.is(Blocks.SOUL_SAND) || below.is(Blocks.MAGMA_BLOCK)) {
				hidden.scheduleTick(at.below(), below.getBlock(), 20);
			}
		}
	}

	/** Water and lava that were copied in side by side have not noticed each other yet. */
	private static void meet(ServerLevel hidden, BlockPos at) {
		hidden.neighborChanged(at, hidden.getBlockState(at).getBlock(), at);
		for (Direction direction : Direction.values()) {
			BlockPos next = at.relative(direction);
			if (hidden.getBlockState(next).is(BIG_LAVA.get())) {
				flow(hidden, next);
				hidden.neighborChanged(next, BIG_LAVA.get(), at);
			}
		}
	}

	private static void flow(ServerLevel hidden, BlockPos at) {
		FluidState fluid = hidden.getFluidState(at);
		hidden.scheduleTick(at.immutable(), fluid.getType(), fluid.getType().getTickDelay(hidden));
	}

	private static List<BlockPos> drain(Set<BlockPos> blocks) {
		List<BlockPos> all = new ArrayList<>(blocks);
		blocks.clear();
		return all;
	}

	/** Lets water and lava that have not moved for a while be, so that they cost nothing. */
	private static void settleDown(ServerLevel level, ServerLevel hidden, Circuitry circuits) {
		long now = level.getGameTime();
		for (var entry : new ArrayList<>(circuits.stirred.entrySet())) {
			// Nothing moves before the hidden world there has loaded, so the wait starts after that.
			if (!isTickingAround(level, hidden, entry.getKey())) {
				circuits.stirred.put(entry.getKey(), now);
			} else if (now - entry.getValue() >= STILL_AFTER
				&& (now - entry.getValue() >= LAVA_STILL_AFTER || !isByLava(level, entry.getKey()))) {
				circuits.stirred.remove(entry.getKey());
				circuits.asleep.add(entry.getKey());
				circuits.touched.add(entry.getKey());
			}
		}
	}

	/** Water and lava next door run in from chunks of their own, which may take longer to load. */
	private static boolean isTickingAround(ServerLevel level, ServerLevel hidden, BlockPos pos) {
		if (!hidden.isPositionEntityTicking(Hidden.of(level.dimension(), pos))) {
			return false;
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (Hidden.has(level, pos.relative(side)) && !hidden.isPositionEntityTicking(Hidden.of(level.dimension(), pos.relative(side)))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isLive(ServerLevel level, BlockPos pos) {
		return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && !pixels.isRemoved() && pixels.grid().isLive();
	}

	private static boolean isByLava(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return false;
		}
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().hasLava()) {
			return true;
		}
		for (Direction side : Direction.values()) {
			if (level.isLoaded(pos.relative(side)) && level.getFluidState(pos.relative(side)).is(FluidTags.LAVA)) {
				return true;
			}
		}
		return false;
	}

	/** Whether there is little water or lava here, or a hole that big water or lava can run into. */
	private static boolean isWet(ServerLevel level, BlockPos pos) {
		return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && !pixels.isRemoved()
			&& (pixels.grid().hasWater() || isByWater(level, pos, pixels.grid()));
	}

	/** Whether big water or lava can run into a hole dug next to it. */
	private static boolean isByWater(ServerLevel level, BlockPos pos, PixelGrid grid) {
		for (Direction side : Direction.values()) {
			BlockPos from = pos.relative(side);
			if (side == Direction.DOWN || !level.isLoaded(from) || !(level.getBlockState(from).getBlock() instanceof LiquidBlock)
				|| !level.getFluidState(from).is(FluidTags.WATER) && !level.getFluidState(from).is(FluidTags.LAVA)) {
				continue;
			}
			for (int a = 0; a < PixelGrid.SIZE; a++) {
				for (int b = 0; b < PixelGrid.SIZE; b++) {
					if (grid.get(onSide(side, a, b)).isAir()) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static void add(ServerLevel level, ServerLevel hidden, Circuitry circuits, BlockPos pos) {
		circuits.live.add(pos);
		circuits.added.add(pos);
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			if (!Hidden.has(level, near) || !Hidden.claim(level.dimension(), near)) {
				continue;
			}
			Copy copy = circuits.copies.get(near);
			if (copy == null) {
				copy = new Copy();
				circuits.copies.put(near.immutable(), copy);
				circuits.stale.add(near.immutable());
			}
			copy.users++;
		}
		// What is part of the circuit is not heard, it is simply there.
		Copy own = circuits.copies.get(pos);
		if (own == null) {
			circuits.live.remove(pos);
			return;
		}
		for (int side = 0; side < 6; side++) {
			own.heard[side] = 0;
		}
		circuits.stale.add(pos);
		circuits.listening.add(pos);
		for (Direction direction : Direction.values()) {
			if (circuits.live.contains(pos.relative(direction))) {
				circuits.listening.add(pos.relative(direction));
			}
		}
		circuits.speaking.add(pos);
		hold(level, hidden, pos, 1);
		// Their chunks have to be there before blocks can be put in them.
		hidden.getChunkAt(Hidden.of(level.dimension(), pos));
	}

	private static void remove(ServerLevel level, ServerLevel hidden, Circuitry circuits, BlockPos pos) {
		circuits.live.remove(pos);
		for (Direction direction : Direction.values()) {
			Copy next = circuits.copies.get(pos.relative(direction));
			if (next != null && next.heard[direction.getOpposite().ordinal()] != 0) {
				next.heard[direction.getOpposite().ordinal()] = 0;
				circuits.stale.add(pos.relative(direction));
			}
			if (circuits.live.contains(pos.relative(direction))) {
				circuits.listening.add(pos.relative(direction));
			}
		}
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			Copy copy = circuits.copies.get(near);
			if (copy != null && --copy.users == 0) {
				circuits.copies.remove(near);
				circuits.stale.remove(near);
				dryOut(hidden, Hidden.of(level.dimension(), near));
				Hidden.release(level.dimension(), near);
			} else if (copy != null) {
				circuits.stale.add(near.immutable());
			}
		}
		hold(level, hidden, pos, -1);
		if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.setSignals(new byte[24])) {
			tellNeighbours(level, pos);
		}
	}

	/** Takes water and flames out of a part of the hidden world that is given up, or they would go on there. */
	private static void dryOut(ServerLevel hidden, BlockPos origin) {
		LevelChunk chunk = hidden.getChunkAt(origin);
		LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(origin.getY()));
		Predicate<BlockState> goesOn = state -> !state.getFluidState().isEmpty() || state.getBlock() instanceof BaseFireBlock;
		if (!section.maybeHas(goesOn)) {
			return;
		}
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (goesOn.test(section.getBlockState(i & 15, i >> 8, i >> 4 & 15))) {
				section.setBlockState(i & 15, i >> 8, i >> 4 & 15, Blocks.AIR.defaultBlockState(), false);
			}
		}
		chunk.setUnsaved(true);
	}

	private static void hold(ServerLevel level, ServerLevel hidden, BlockPos block, int more) {
		ChunkPos column = new ChunkPos(Hidden.of(level.dimension(), block));
		int before = COLUMNS.get(column.toLong());
		if (before == 0) {
			hidden.getChunkSource().addRegionTicket(TICKET, column, 3, column);
		}
		if (before + more == 0) {
			COLUMNS.remove(column.toLong());
			hidden.getChunkSource().removeRegionTicket(TICKET, column, 3, column);
		} else {
			COLUMNS.put(column.toLong(), before + more);
		}
	}

	/** Looks at what the big blocks around a live one give it. */
	private static void hear(ServerLevel level, Circuitry circuits, BlockPos pos) {
		for (Direction toward : Direction.values()) {
			BlockPos from = pos.relative(toward);
			Copy copy = circuits.copies.get(from);
			if (copy == null) {
				continue;
			}
			listener = level.getBlockEntity(pos);
			int heard = circuits.live.contains(from) || !level.isLoaded(from) ? 0 : powerFrom(level, from, toward);
			listener = null;
			int side = toward.getOpposite().ordinal();
			if (copy.heard[side] != heard) {
				copy.heard[side] = heard;
				circuits.stale.add(from);
			}
		}
	}

	private static int powerFrom(ServerLevel level, BlockPos from, Direction toward) {
		// From dust to dust it gets weaker, which also keeps a little and a big wire from feeding each other forever.
		if (level.getBlockState(from).is(Blocks.REDSTONE_WIRE)) {
			int power = Math.max(0, level.getSignal(from, toward) - 1);
			return power | power << 4;
		}
		int power = level.getSignal(from, toward);
		wire().shrinkbeyond$setShouldSignal(false);
		int dust = level.getSignal(from, toward);
		wire().shrinkbeyond$setShouldSignal(true);
		return power | dust << 4;
	}

	/** Finds the pixels that have to change in the hidden world. */
	private static void compare(ServerLevel level, ServerLevel hidden, BlockPos pos, Copy copy, List<Change> changes) {
		BlockState[] wanted = look(level, pos, copy);
		overlay(copy, wanted);
		BlockPos origin = Hidden.of(level.dimension(), pos);
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (wanted[i] == copy.states[i] || Burning.isSameFlame(copy.states[i], wanted[i])) {
				continue;
			}
			boolean first = copy.states[i] == null;
			copy.states[i] = wanted[i];
			BlockPos at = origin.offset(i & 15, i >> 8, i >> 4 & 15);
			BlockState now = hidden.getBlockState(at);
			// What was saved there is still right, down to a piston that was moving.
			if (now != wanted[i] && !(first && now.is(Blocks.MOVING_PISTON))) {
				changes.add(new Change(at, wanted[i], first));
			}
		}
	}

	/** What a block is like in the hidden world, and which of its pixels belong to something big. */
	private static BlockState[] look(ServerLevel level, BlockPos pos, Copy copy) {
		BlockState[] states = new BlockState[PixelGrid.VOLUME];
		BitSet fixed = copy.fixed;
		fixed.clear();
		copy.natural.clear();
		if (!level.isLoaded(pos)) {
			fill(states, fixed, SIGNAL.get().defaultBlockState());
			return states;
		}
		BlockState state = level.getBlockState(pos);
		PixelGrid grid = level.getBlockEntity(pos) instanceof PixelBlockEntity || Pixels.isMaterial(state) ? Pixels.read(level, pos) : null;
		if (grid != null) {
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				Pixel pixel = grid.pixel(i);
				if (pixel.isAir()) {
					states[i] = Blocks.AIR.defaultBlockState();
				} else if (pixel.isBuilt()) {
					states[i] = Working.built(pixel.state());
				} else {
					states[i] = Working.natural(pixel.state());
					copy.natural.set(i);
				}
			}
		} else if (state.getBlock() instanceof LiquidBlock) {
			// Big water and lava never run out for something this small. Anything else that pours stays big, as a wall.
			fill(states, fixed, state.getFluidState().is(FluidTags.WATER) ? Blocks.WATER.defaultBlockState()
				: state.getFluidState().is(FluidTags.LAVA) ? BIG_LAVA.get().defaultBlockState()
				: SIGNAL.get().defaultBlockState().setValue(SignalBlock.SOLID, true));
		} else if (state.canBeReplaced()) {
			BlockState water = state.getFluidState().createLegacyBlock();
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				states[i] = water;
			}
		} else {
			// A chest, a torch and the like: solid where it is, and no room for little things around it.
			VoxelShape holes = TinyShapes.of(state);
			List<AABB> boxes = (holes != null ? holes : state.getCollisionShape(level, pos)).toAabbs();
			BlockState solid = Blocks.STONE.defaultBlockState();
			BlockState empty = SIGNAL.get().defaultBlockState().setValue(SignalBlock.SOLID, false);
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				Vec3 middle = new Vec3((i & 15) + 0.5, (i >> 8) + 0.5, (i >> 4 & 15) + 0.5).scale(1.0 / PixelGrid.SIZE);
				boolean inside = false;
				for (AABB box : boxes) {
					inside |= box.contains(middle);
				}
				states[i] = inside ? solid : empty;
				fixed.set(i);
			}
		}
		return states;
	}

	private static void fill(BlockState[] states, BitSet fixed, BlockState state) {
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			states[i] = state;
		}
		fixed.set(0, PixelGrid.VOLUME);
	}

	/** Puts what is heard from this block into the pixels that touch the circuit. */
	private static void overlay(Copy copy, BlockState[] states) {
		for (Direction side : Direction.values()) {
			int heard = copy.heard[side.ordinal()];
			if (heard == 0) {
				continue;
			}
			for (int a = 0; a < PixelGrid.SIZE; a++) {
				for (int b = 0; b < PixelGrid.SIZE; b++) {
					int i = onSide(side, a, b);
					states[i] = SIGNAL.get().defaultBlockState()
						.setValue(SignalBlock.POWER, heard & 15)
						.setValue(SignalBlock.DUST, heard >> 4)
						.setValue(SignalBlock.SOLID, isFull(states[i]));
					copy.fixed.set(i);
				}
			}
		}
	}

	private static int onSide(Direction side, int a, int b) {
		int depth = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? PixelGrid.SIZE - 1 : 0;
		return switch (side.getAxis()) {
			case X -> PixelGrid.index(depth, a, b);
			case Y -> PixelGrid.index(a, depth, b);
			case Z -> PixelGrid.index(a, b, depth);
		};
	}

	private static boolean isFull(BlockState state) {
		return Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	/** Whether putting this somewhere has to be noticed by anything. */
	private static boolean stirs(BlockState state) {
		return state.isSignalSource() || Working.isWired(state) || Working.grows(state) || Working.settles(state) || state.hasBlockEntity()
			|| state.getBlock() instanceof BaseFireBlock;
	}

	/**
	 * Puts all changes in first and only then lets things react, so that nothing sees half of them. Little things come
	 * away before what holds them and go up after it, or they would fall off in between.
	 */
	private static void apply(ServerLevel hidden, List<Change> changes) {
		// A piston head that goes first takes its piston along and drops it, also when that is being taken away anyway.
		changes.sort(Comparator.<Change>comparingInt(change -> {
			boolean full = isFull(landed(hidden, change.at()));
			return change.state().isAir() && !full ? 0 : full || isFull(change.state()) ? 1 : 2;
		}).thenComparing(change -> landed(hidden, change.at()).getBlock() instanceof PistonHeadBlock));
		List<Change> noticed = new ArrayList<>();
		for (Change change : changes) {
			// A piston may still be on its way here, while the world already shows what it carries. That is put down
			// first, or taking a head away would leave its piston behind.
			BlockState old = landed(hidden, change.at());
			if (old != hidden.getBlockState(change.at())) {
				hidden.setBlock(change.at(), old, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			if (change.first() && !stirs(change.state()) && !old.hasBlockEntity()) {
				// A newly copied block is mostly thousands of pixels doing nothing.
				LevelChunk chunk = hidden.getChunkAt(change.at());
				chunk.getSection(chunk.getSectionIndex(change.at().getY()))
					.setBlockState(change.at().getX() & 15, change.at().getY() & 15, change.at().getZ() & 15, change.state(), false);
				chunk.setUnsaved(true);
			} else {
				hidden.setBlock(change.at(), change.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				noticed.add(change);
			}
		}
		for (Change change : noticed) {
			BlockState now = hidden.getBlockState(change.at());
			hidden.updateNeighborsAt(change.at(), now.getBlock());
			now.updateNeighbourShapes(hidden, change.at(), Block.UPDATE_ALL);
			hidden.neighborChanged(change.at(), now.getBlock(), change.at());
			// A hook that is put up by hand looks for its other end. This one is told to do that.
			if (now.getBlock() instanceof TripWireHookBlock) {
				hidden.scheduleTick(change.at(), now.getBlock(), 1);
			}
		}
	}

	/** What is at a spot of the hidden world, or what a piston is about to put there. */
	private static BlockState landed(ServerLevel hidden, BlockPos at) {
		BlockState state = hidden.getBlockState(at);
		return state.is(Blocks.MOVING_PISTON) && hidden.getBlockEntity(at) instanceof PistonMovingBlockEntity piston ? piston.getMovedState() : state;
	}

	/** Random ticks for little gardens, as often as big ones get them. */
	private static void grow(ServerLevel level, ServerLevel hidden, Circuitry circuits) {
		int speed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
		RandomSource random = level.random;
		for (BlockPos pos : circuits.live) {
			if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || !pixels.grid().grows()) {
				continue;
			}
			BlockPos origin = Hidden.of(level.dimension(), pos);
			int light = -1;
			for (int i = 0; i < speed; i++) {
				BlockPos at = origin.offset(random.nextInt(PixelGrid.SIZE), random.nextInt(PixelGrid.SIZE), random.nextInt(PixelGrid.SIZE));
				BlockState state = hidden.getBlockState(at);
				if (!Working.grows(state)) {
					continue;
				}
				// It does not rain in the hidden world, so rain is looked for where the soil really is.
				if (state.getBlock() instanceof FarmBlock && (level.isRainingAt(pos.above()) || level.isRainingAt(pos.above(2)))) {
					hidden.setBlock(at, state.setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE), Block.UPDATE_CLIENTS);
					continue;
				}
				if (light < 0) {
					light = Math.max(level.getRawBrightness(pos, 0), level.getRawBrightness(pos.above(), 0));
				}
				if (light >= 9 || !needsLight(state)) {
					state.randomTick(hidden, at, random);
				}
			}
		}
	}

	private static boolean needsLight(BlockState state) {
		Block block = state.getBlock();
		return block instanceof SaplingBlock || Working.isCrop(state) && !(block instanceof NetherWartBlock) && !(block instanceof CocoaBlock);
	}

	/** Copies what changed in the hidden world back to the worlds. */
	private static void bringBack(MinecraftServer server, ServerLevel hidden) {
		if (CHANGED.isEmpty()) {
			return;
		}
		Map<ResourceKey<Level>, Map<BlockPos, List<BlockPos>>> changed = new HashMap<>();
		for (long packed : CHANGED.toLongArray()) {
			BlockPos at = BlockPos.of(packed);
			Hidden.Owner owner = Hidden.owner(at);
			if (owner != null) {
				changed.computeIfAbsent(owner.world(), key -> new LinkedHashMap<>()).computeIfAbsent(owner.block(), key -> new ArrayList<>()).add(at);
			}
		}
		CHANGED.clear();
		Carried carried = carried(server, hidden, changed);
		changed.forEach((world, blocks) -> {
			ServerLevel level = server.getLevel(world);
			Circuitry circuits = WORLDS.get(world);
			blocks.forEach((block, pixels) -> {
				bringBack(level, hidden, block, circuits.copies.get(block), pixels, carried);
				circuits.stirred.replace(block, level.getGameTime());
				circuits.speaking.add(block);
				for (Direction direction : Direction.values()) {
					circuits.speaking.add(block.relative(direction));
				}
			});
		});
		LittlePush.shove();
	}

	/**
	 * What pistons carry right now: the pixel that is on its way to each spot, as it was before, and the spots those
	 * pixels left. It has to be seen before any of it is written, as one push goes through many pixels.
	 */
	private record Carried(Map<BlockPos, Pixel> to, Set<BlockPos> from) {
	}

	private static Carried carried(MinecraftServer server, ServerLevel hidden, Map<ResourceKey<Level>, Map<BlockPos, List<BlockPos>>> changed) {
		Carried carried = new Carried(new HashMap<>(), new HashSet<>());
		changed.values().forEach(blocks -> blocks.values().forEach(pixels -> pixels.forEach(at -> {
			if (!hidden.getBlockState(at).is(Blocks.MOVING_PISTON) || !(hidden.getBlockEntity(at) instanceof PistonMovingBlockEntity piston)
				|| piston.isSourcePiston() || !MOVED.add(piston)) {
				return;
			}
			BlockPos from = at.relative(piston.getMovementDirection().getOpposite());
			Hidden.Owner owner = Hidden.owner(from);
			ServerLevel level = owner == null ? null : server.getLevel(owner.world());
			PixelGrid grid = level != null && level.isLoaded(owner.block()) ? Pixels.read(level, owner.block()) : null;
			if (grid != null) {
				carried.to().put(at, grid.pixel(Hidden.index(from)));
				carried.from().add(from);
			}
		})));
		return carried;
	}

	private static void bringBack(ServerLevel level, ServerLevel hidden, BlockPos block, Copy copy, List<BlockPos> pixels, Carried carried) {
		PixelGrid grid = level.isLoaded(block) ? Pixels.read(level, block) : null;
		if (grid == null) {
			return;
		}
		PixelGrid.Editor editor = null;
		Map<Integer, Direction> pushed = new HashMap<>();
		for (BlockPos at : pixels) {
			int index = Hidden.index(at);
			BlockState expected = copy.states[index];
			BlockState now = hidden.getBlockState(at);
			Direction moving = null;
			// What a piston is moving is shown where it is going.
			if (now.is(Blocks.MOVING_PISTON) && hidden.getBlockEntity(at) instanceof PistonMovingBlockEntity piston) {
				moving = piston.getMovementDirection();
				now = piston.getMovedState();
			}
			Pixel arriving = carried.to().get(at);
			if (expected == null || now.getBlock() instanceof SignalBlock || expected.getBlock() instanceof SignalBlock
				|| now == expected && arriving == null) {
				continue;
			}
			boolean piece = copy.natural.get(index);
			// Pieces of big blocks stay as they are, whatever a fence or leaf would make of its neighbours.
			if (arriving == null && (piece || copy.fixed.get(index)) && now.getBlock() == expected.getBlock()) {
				copy.states[index] = now;
				continue;
			}
			Pixel old = grid.pixel(index);
			// What stands in for something that is not a plain block is not really there, and moss cannot take it over.
			if (arriving == null && piece && !now.isAir() && old.state().getBlock() != expected.getBlock() && !carried.from().contains(at)) {
				copy.states[index] = now;
				continue;
			}
			// Rock that is there because water and lava met.
			boolean quenched = arriving == null && (expected.isAir() || !expected.getFluidState().isEmpty())
				&& (now.is(Blocks.STONE) || now.is(Blocks.COBBLESTONE) || now.is(Blocks.OBSIDIAN));
			// Ground that dried out, or that a tree or moss grew on, is plain ground still and not a little block somebody put
			// there. The same goes for stone made of lava, which gives cobblestone like any stone.
			boolean soil = expected.is(Blocks.FARMLAND) && now.is(Blocks.DIRT) || piece && (now.is(BlockTags.DIRT) || now.is(BlockTags.NYLIUM))
				|| piece && expected.is(Blocks.MUD) && now.is(Blocks.CLAY) || quenched && now.is(Blocks.STONE);
			// A piece of a big block that a piston moved is still that piece.
			boolean moved = arriving != null && !arriving.isBuilt() && !arriving.isAir();
			Pixel next = moved ? arriving : now.isAir() ? Pixel.AIR : soil ? Pixel.natural(now)
				: now.getBlock() instanceof FireBlock ? Burning.flame(now) : Pixel.built(now);
			// A flame that only got older looks the same out here.
			if (next == old && now.getBlock() instanceof FireBlock) {
				copy.states[index] = now;
				continue;
			}
			if (editor == null) {
				editor = grid.edit();
			}
			if (!editor.set(index, next)) {
				continue;
			}
			copy.states[index] = now;
			copy.fixed.clear(index);
			copy.natural.set(index, moved || soil);
			if (quenched) {
				hiss(level, new PixelRegion(block, index, 1));
			}
			// Not for what only went elsewhere, or what a piston crushed, which has left its drops already.
			if (!old.isAir() && !old.isBuilt() && next.isAir() && !carried.from().contains(at) && !Burning.wasBurnt(at)
				&& old.state().getPistonPushReaction() != PushReaction.DESTROY) {
				PixelActions.dropPiece(level, new PixelRegion(block, index, 1), old.state());
			}
			if (moving != null && !next.isAir()) {
				pushed.put(index, moving);
			}
		}
		if (editor != null) {
			Pixels.write(level, block, editor.build());
		}
		pushed.forEach((index, direction) -> LittlePush.moved(level, new PixelRegion(block, index, 1), direction, copy.states[index]));
	}

	private static void hiss(ServerLevel level, PixelRegion region) {
		Vec3 at = region.box().getCenter();
		level.playSound(null, at.x, at.y, at.z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.2F, 2.2F + level.random.nextFloat() * 0.4F);
		level.sendParticles(Littles.SMOKE.get(), at.x, at.y + 0.05, at.z, 4, 0.02, 0.01, 0.02, 0.0);
	}

	/** Tells the world what power the live blocks give out now. */
	private static void speak(ServerLevel level, ServerLevel hidden, Circuitry circuits) {
		for (BlockPos pos : drain(circuits.speaking)) {
			if (!circuits.live.contains(pos) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
				continue;
			}
			byte[] signals = new byte[24];
			if (pixels.grid().isWired()) {
				for (Direction side : Direction.values()) {
					giveOut(level, hidden, pos, side, signals);
				}
			}
			if (pixels.setSignals(signals)) {
				tellNeighbours(level, pos);
			}
		}
	}

	/** The most any pixel on a side gives: weak, weak without dust, strong, and strong without dust. */
	private static void giveOut(ServerLevel level, ServerLevel hidden, BlockPos pos, Direction side, byte[] signals) {
		BlockPos origin = Hidden.of(level.dimension(), pos);
		Direction from = side.getOpposite();
		List<BlockPos> giving = new ArrayList<>();
		for (int a = 0; a < PixelGrid.SIZE; a++) {
			for (int b = 0; b < PixelGrid.SIZE; b++) {
				int i = onSide(side, a, b);
				BlockPos at = origin.offset(i & 15, i >> 8, i >> 4 & 15);
				BlockState state = hidden.getBlockState(at);
				if (!state.isAir() && !(state.getBlock() instanceof SignalBlock) && (state.isSignalSource() || state.isRedstoneConductor(hidden, at))) {
					giving.add(at);
				}
			}
		}
		int first = side.ordinal() * 4;
		for (BlockPos at : giving) {
			signals[first] = (byte) Math.max(signals[first], hidden.getSignal(at, from));
			signals[first + 2] = (byte) Math.max(signals[first + 2], hidden.getBlockState(at).getDirectSignal(hidden, at, from));
		}
		wire().shrinkbeyond$setShouldSignal(false);
		for (BlockPos at : giving) {
			signals[first + 1] = (byte) Math.max(signals[first + 1], hidden.getSignal(at, from));
			signals[first + 3] = (byte) Math.max(signals[first + 3], hidden.getBlockState(at).getDirectSignal(hidden, at, from));
		}
		wire().shrinkbeyond$setShouldSignal(true);
	}

	private static void tellNeighbours(ServerLevel level, BlockPos pos) {
		level.updateNeighborsAt(pos, Pixels.BLOCK.get());
		for (Direction direction : Direction.values()) {
			level.updateNeighborsAt(pos.relative(direction), Pixels.BLOCK.get());
		}
	}

	/** What comes off in the hidden world lands where it belongs, tiny. */
	private static void onJoin(EntityJoinLevelEvent event) {
		if (!isHidden(event.getLevel())) {
			return;
		}
		Entity entity = event.getEntity();
		if (entity instanceof ItemEntity item) {
			Hidden.Place place = Hidden.real(item.position());
			// Saved ones are leftovers.
			if (place != null && !event.loadedFromDisk()) {
				PixelActions.dropTiny(place.level(), place.at(), item.getItem());
			}
			event.setCanceled(true);
		// Nothing lives in there.
		} else if (entity instanceof ExperienceOrb || entity instanceof FallingBlockEntity || entity instanceof Mob) {
			event.setCanceled(true);
		}
	}
}
