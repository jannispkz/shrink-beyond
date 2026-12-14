package shrinkbeyond.pixel;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.interact.PixelContact;
import shrinkbeyond.interact.TinyFrost;
import shrinkbeyond.little.TinyHands;
import shrinkbeyond.play.BigNeighbours;
import shrinkbeyond.play.LittleBells;
import shrinkbeyond.play.LittleBlocks;
import shrinkbeyond.play.LittleCopper;
import shrinkbeyond.play.LittleFalling;
import shrinkbeyond.play.LittleFire;
import shrinkbeyond.play.LittleGround;
import shrinkbeyond.play.LittleUses;
import shrinkbeyond.play.LittleWeather;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.Support;
import shrinkbeyond.size.TinySize;

/**
 * A block made of pixels. The pixels live in the block entity. The block state only holds what the light engine needs
 * to know, because that cannot look at block entities: how bright it is and which sides nothing can shine through.
 */
public class PixelBlock extends BaseEntityBlock {

	public static final IntegerProperty LIGHT = BlockStateProperties.LEVEL;
	private static final Map<Direction, BooleanProperty> SOLID_SIDES = PipeBlock.PROPERTY_BY_DIRECTION;

	private final VoxelShape[] occlusionShapes = new VoxelShape[64];

	public PixelBlock(Properties properties) {
		super(properties);
		BlockState state = this.stateDefinition.any().setValue(LIGHT, 0);
		for (BooleanProperty side : SOLID_SIDES.values()) {
			state = state.setValue(side, false);
		}
		this.registerDefaultState(state);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LIGHT);
		SOLID_SIDES.values().forEach(builder::add);
	}

	/** On a map it looks like most of it does from above. What is mostly open shows what is under it. */
	@Override
	public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor usual) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().mapColor(level, pos) : usual;
	}

	public BlockState stateFor(PixelGrid grid) {
		BlockState state = this.defaultBlockState().setValue(LIGHT, grid.light());
		for (Direction side : Direction.values()) {
			state = state.setValue(SOLID_SIDES.get(side), grid.isSideSolid(side));
		}
		return state;
	}


	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PixelBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide()
			? createTickerHelper(type, Pixels.BLOCK_ENTITY.get(), (world, pos, current, pixels) -> LittleAmbience.campfires(world, pos, pixels.grid()))
			: createTickerHelper(type, Pixels.BLOCK_ENTITY.get(), (world, pos, current, pixels) -> pixels.tick((ServerLevel) world));
	}

	/** Only the client asks, now and then, for what flickers and smokes. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			LittleAmbience.animate(level, pos, pixels.grid(), random);
		}
	}


	// A dug block goes on behaving like what it is made of

	@Override
	public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
		BlockState material = Pixels.material(level, pos);
		return material.isAir() ? super.getExplosionResistance(state, level, pos, explosion) : material.getExplosionResistance(level, pos, explosion);
	}

	@Override
	public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
		BlockState material = Pixels.material(level, pos);
		return material.isAir() ? 0 : material.getFlammability(level, pos, side);
	}

	@Override
	public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
		BlockState material = Pixels.material(level, pos);
		return material.isAir() ? 0 : material.getFireSpreadSpeed(level, pos, side);
	}

	@Override
	public boolean isFireSource(BlockState state, LevelReader level, BlockPos pos, Direction side) {
		BlockState material = Pixels.material(level, pos);
		return !material.isAir() && material.isFireSource(level, pos, side);
	}

	/**
	 * Dug TNT goes off, and is gone then. Nothing else minds, as it is not always fire that asks: a dispenser with flint
	 * and steel does so too, and leaves the block where it is.
	 */
	@Override
	public boolean onCaughtFire(BlockState state, Level level, BlockPos pos, @Nullable Direction side, @Nullable LivingEntity igniter) {
		return !level.isClientSide() && isDugTnt(level, pos) && settingOff(level, pos, () ->
			Pixels.material(level, pos).onCaughtFire(level, pos, side, igniter) && level.removeBlock(pos, false));
	}

	/** Fire is about to take whatever is here. */
	public static void burn(ServerLevel level, BlockPos pos, Direction side) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && !pixels.grid().isDugTnt()) {
			PixelGrid grid = pixels.grid();
			Support.burnt(level, pos, grid);
			// A pile of little TNT.
			if (grid.isMostlyItself()) {
				grid.material().onCaughtFire(level, pos, side, null);
			}
		}
	}

	/** Something next to it changed. */
	@Override
	protected BlockState updateShape(
		BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos from, BlockState neighbour, RandomSource random
	) {
		if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			pixels.disturb(1 << side.ordinal());
			if (Circuits.pours(neighbour)) {
				Circuits.flooded(server, pos);
			}
			BigNeighbours.watch(server, pos, side, neighbour);
		}
		return state;
	}

	/** A container next to it got fuller or emptier. */
	@Override
	public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbour) {
		if (level instanceof ServerLevel server) {
			BigNeighbours.reread(server, pos, neighbour);
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity disturbed)) {
			return;
		}
		Support.check(level, pos, disturbed.takeDisturbed());
		ignitePowered(level, pos);
		// Nothing may be left after that, and what sets in water does not fall.
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || harden(level, pos, pixels.grid())) {
			return;
		}
		if (pixels.grid().falls() && pos.getY() >= level.getMinY() && FallingBlock.isFree(level.getBlockState(pos.below()))) {
			FallingPixels.fall(level, pos, pixels);
		} else {
			pixels.countLeaves(level);
			LittleFalling.step(level, pos);
		}
	}

	private static boolean isDugTnt(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().isDugTnt();
	}

	/** Does what may set off the dug TNT here. The little blocks built in it fall out when it goes off. */
	private static <T> T settingOff(Level level, BlockPos pos, Supplier<T> action) {
		if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return action.get();
		}
		List<ItemStack> built = PixelActions.builtIn(server, pos, pixels.grid(), pixels.details());
		T result = action.get();
		if (!(level.getBlockState(pos).getBlock() instanceof PixelBlock)) {
			built.forEach(stack -> popResource(level, pos, stack));
		}
		return result;
	}

	/** Dug TNT goes off with redstone, as whole TNT does. */
	private static void ignitePowered(Level level, BlockPos pos) {
		if (!level.isClientSide() && isDugTnt(level, pos) && level.hasNeighborSignal(pos)) {
			level.getBlockState(pos).onCaughtFire(level, pos, null, null);
		}
	}

	@Override
	protected InteractionResult useItemOn(
		ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit
	) {
		InteractionResult little = LittleUses.use(stack, player, hand, hit);
		if (little != null) {
			return little;
		}
		if (TinyHands.linkCompass(stack, player, pos)) {
			return InteractionResult.SUCCESS;
		}
		return isDugTnt(level, pos)
			? settingOff(level, pos, () -> Blocks.TNT.defaultBlockState().useItemOn(stack, level, player, hand, hit))
			: super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	/** Dug TNT goes off instead of falling out, as whole TNT does. */
	@Override
	public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
		return !isDugTnt(level, pos) && super.canDropFromExplosion(state, level, pos, explosion);
	}

	@Override
	public void onBlockExploded(BlockState state, ServerLevel level, BlockPos pos, Explosion explosion) {
		if (!isDugTnt(level, pos)) {
			super.onBlockExploded(state, level, pos, explosion);
			return;
		}
		settingOff(level, pos, () -> {
			super.onBlockExploded(state, level, pos, explosion);
			Blocks.TNT.wasExploded(level, pos, explosion);
			return null;
		});
	}

	/** What a wither or dragon cannot break whole, they cannot break dug into either. */
	@Override
	public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
		BlockState material = Pixels.material(level, pos);
		return material.isAir() ? super.canEntityDestroy(state, level, pos, entity) : material.canEntityDestroy(level, pos, entity);
	}

	/** Dug concrete powder sets in water, as whole concrete powder does. */
	private static boolean harden(ServerLevel level, BlockPos pos, PixelGrid grid) {
		if (!(grid.material().getBlock() instanceof ConcretePowderBlock)
			|| !grid.hasBuilt(state -> state.getFluidState().is(FluidTags.WATER))
			&& Arrays.stream(Direction.values()).noneMatch(side -> level.getFluidState(pos.relative(side)).is(FluidTags.WATER))) {
			return false;
		}
		PixelGrid.Editor editor = grid.edit();
		boolean any = false;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = grid.pixel(i);
			if (!pixel.isBuilt() && pixel.state().getBlock() instanceof ConcretePowderBlock powder) {
				Identifier set = BuiltInRegistries.BLOCK.getKey(powder).withPath(path -> path.replace("_concrete_powder", "_concrete"));
				Block concrete = BuiltInRegistries.BLOCK.getValue(set);
				// A powder from another mod may be called something else.
				any |= concrete != powder && concrete != Blocks.AIR && editor.set(i, concrete.defaultBlockState());
			}
		}
		if (any) {
			Pixels.write(level, pos, editor.build());
		}
		return any;
	}

	/** Dug leaves wither like whole ones, grass in here spreads and dies, and ice and snow melt. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity lava) {
			LittleFire.lavaCatches(level, pos, lava.grid(), random);
		}
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.isWithering()) {
			dropResources(state, level, pos, pixels);
			level.removeBlock(pos, false);
			return;
		}
		LittleGround.randomTick(level, pos, random);
		LittleWeather.randomTick(level, pos);
		TinyFrost.randomTick(level, pos);
		LittleCopper.randomTick(level, pos, random);
	}

	/** Little drops of water cannot be looked at, and can be built over like water. */
	@Override
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		return context.getLevel().getBlockEntity(context.getClickedPos()) instanceof PixelBlockEntity pixels && pixels.grid().isOnlyWater();
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().shape() : Shapes.block();
	}

	@Override
	protected VoxelShape getOcclusionShape(BlockState state) {
		int key = 0;
		for (Direction side : Direction.values()) {
			if (state.getValue(SOLID_SIDES.get(side))) {
				key |= 1 << side.ordinal();
			}
		}
		if (this.occlusionShapes[key] == null) {
			VoxelShape shape = Shapes.empty();
			for (Direction side : Direction.values()) {
				if ((key & 1 << side.ordinal()) != 0) {
					shape = Shapes.or(shape, sideShape(side));
				}
			}
			this.occlusionShapes[key] = shape;
		}
		return this.occlusionShapes[key];
	}

	private static VoxelShape sideShape(Direction side) {
		return switch (side) {
			case DOWN -> box(0, 0, 0, 16, 1, 16);
			case UP -> box(0, 15, 0, 16, 16, 16);
			case NORTH -> box(0, 0, 0, 16, 16, 1);
			case SOUTH -> box(0, 0, 15, 16, 16, 16);
			case WEST -> box(0, 0, 0, 1, 16, 16);
			case EAST -> box(15, 0, 0, 16, 16, 16);
		};
	}

	@Override
	protected boolean useShapeForLightOcclusion(BlockState state) {
		return true;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return false;
	}

	@Override
	protected int getLightDampening(BlockState state) {
		return 1;
	}

	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().openness(level, pos) : 1.0F;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().collision(pos, context) : Shapes.block();
	}

	@Override
	protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.signal(direction.getOpposite(), false) : 0;
	}

	@Override
	protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.signal(direction.getOpposite(), true) : 0;
	}

	/** Big redstone dust reaches for little redstone. */
	@Override
	public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
		return direction != null && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels && pixels.grid().isWired();
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation from, boolean moved) {
		Circuits.listen(level, pos);
		ignitePowered(level, pos);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
		PixelContact.inside(level, pos, entity);
		if (level instanceof ServerLevel server) {
			Circuits.touch(server, pos, entity);
		}
		BlockState flame = TinySize.fitsInTinyPlaces(entity) ? TinyFlames.in(level, entity.getBoundingBox().intersect(new AABB(pos))) : null;
		if (flame != null) {
			flame.entityInside(level, pos, entity, effects, precise);
		}
		if (TinySize.fitsInTinyPlaces(entity)) {
			// Water puts out a fire, lava burns.
			AABB part = entity.getBoundingBox().deflate(0.001 * TinySize.TINY_SCALE).intersect(new AABB(pos));
			for (Block liquid : new Block[] {Blocks.WATER, Blocks.LAVA}) {
				if (TinyWater.depth(level, part, liquid) >= 0.0) {
					liquid.defaultBlockState().getFluidState().entityInside(level, pos, entity, effects);
				}
			}
		}
	}

	// What is underfoot, see PixelContact

	@Override
	public float getFriction(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
		return PixelContact.friction(level, pos, entity);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		PixelContact.stepOn(level, pos, entity);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double distance) {
		if (!PixelContact.fallOn(level, pos, entity, distance)) {
			super.fallOn(level, state, pos, entity, distance);
		}
	}


	/** The only block events here are little bells ringing. */
	@Override
	protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
		return LittleBells.heard(level, pos, id, param);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return LittleBlocks.use(player, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	/** Sounds like the pixel under a tiny player's feet, and otherwise like what the block is mostly made of. */
	@Override
	public BlockSoundSet getSounds(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
		return this.getSoundsAsHolder(state, level, pos, entity).map(Holder::value).orElse(BlockSoundSet.EMPTY);
	}

	@Override
	public Optional<Holder<BlockSoundSet>> getSoundsAsHolder(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || pixels.grid().count() == 0) {
			return super.getSoundsAsHolder(state, level, pos, entity);
		}
		if (entity != null && TinySize.isTiny(entity)) {
			BlockPos under = BlockPos.containing(entity.position().scale(PixelGrid.SIZE).subtract(0.0, 0.5, 0.0));
			if (PixelLevel.blockOf(under).equals(pos)) {
				BlockState pixel = pixels.grid().get(under.getX() & 15, under.getY() & 15, under.getZ() & 15);
				if (!pixel.isAir()) {
					return pixel.getSoundsAsHolder(level);
				}
			}
		}
		return pixels.grid().mainMaterial().getSoundsAsHolder(level);
	}

	/** Little ladders and vines can be climbed by whoever has their feet in them. */
	@Override
	public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
		return atFeet(level, pos, entity).is(BlockTags.CLIMBABLE);
	}

	/** Sneaking goes down through little scaffolding instead of holding on. */
	@Override
	public boolean isScaffolding(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
		return atFeet(level, pos, entity).is(Blocks.SCAFFOLDING);
	}

	/** The little block a tiny one has their feet in, or air. */
	private static BlockState atFeet(LevelReader level, BlockPos pos, LivingEntity entity) {
		BlockPos feet = BlockPos.containing(entity.position().scale(PixelGrid.SIZE));
		return TinySize.isTiny(entity) && PixelLevel.blockOf(feet).equals(pos) && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels
			? pixels.grid().get(feet.getX() & 15, feet.getY() & 15, feet.getZ() & 15)
			: Blocks.AIR.defaultBlockState();
	}

	/** At normal size the block breaks like the material it is mostly made of. */
	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		BlockState material = Pixels.mainMaterial(level, pos, state);
		return material == state || material.isAir() ? 1.0F : material.getDestroyProgress(player, level, pos);
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		BlockState material = Pixels.mainMaterial(level, pos, state);
		return material == state ? ItemStack.EMPTY : new ItemStack(material.getBlock());
	}

	@Override
	public void spawnDestroyByEntityParticles(Level level, @Nullable Entity entity, BlockPos pos, BlockState state) {
		BlockState material = Pixels.mainMaterial(level, pos, state);
		if (material != state && !material.isAir()) {
			super.spawnDestroyByEntityParticles(level, entity, pos, material);
		}
	}

	/** Broken by something other than a player, like a giant or a creeper. Players are seen to in playerDestroy. */
	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PixelBlockEntity pixels
			? PixelActions.leftBy(params.getLevel(), pixels.getBlockPos(), pixels.grid(), pixels.details())
			: List.of();
	}

	@Override
	public void playerDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity, ItemStack tool) {
		player.awardStat(Stats.BLOCK_MINED.get(this));
		player.causeFoodExhaustion(0.005F);
		if (entity instanceof PixelBlockEntity pixels) {
			PixelActions.breakAll(player, pos, pixels.grid(), pixels.details(), tool);
		}
	}

	@Override
	protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
		if (isDugTnt(level, hit.getBlockPos())) {
			settingOff(level, hit.getBlockPos(), () -> {
				BlockState tnt = Blocks.TNT.defaultBlockState();
				tnt.onProjectileHit(level, tnt, hit, projectile);
				return null;
			});
		}
		if (level instanceof ServerLevel server) {
			Circuits.struck(server, hit, projectile);
		}
	}

}
