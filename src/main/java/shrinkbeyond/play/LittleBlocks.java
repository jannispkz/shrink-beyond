package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CalibratedSculkSensorBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.mixin.FenceGateSoundAccessor;
import shrinkbeyond.mixin.TrapDoorTypeAccessor;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** Doors, stairs, torches and everything else that tiny players put up one by one. */
public final class LittleBlocks {
	private static final Map<Block, Block> ON_WALLS = Map.ofEntries(
		Map.entry(Blocks.TORCH, Blocks.WALL_TORCH),
		Map.entry(Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH),
		Map.entry(Blocks.REDSTONE_TORCH, Blocks.REDSTONE_WALL_TORCH),
		Map.entry(Blocks.TUBE_CORAL_FAN, Blocks.TUBE_CORAL_WALL_FAN),
		Map.entry(Blocks.BRAIN_CORAL_FAN, Blocks.BRAIN_CORAL_WALL_FAN),
		Map.entry(Blocks.BUBBLE_CORAL_FAN, Blocks.BUBBLE_CORAL_WALL_FAN),
		Map.entry(Blocks.FIRE_CORAL_FAN, Blocks.FIRE_CORAL_WALL_FAN),
		Map.entry(Blocks.HORN_CORAL_FAN, Blocks.HORN_CORAL_WALL_FAN),
		Map.entry(Blocks.DEAD_TUBE_CORAL_FAN, Blocks.DEAD_TUBE_CORAL_WALL_FAN),
		Map.entry(Blocks.DEAD_BRAIN_CORAL_FAN, Blocks.DEAD_BRAIN_CORAL_WALL_FAN),
		Map.entry(Blocks.DEAD_BUBBLE_CORAL_FAN, Blocks.DEAD_BUBBLE_CORAL_WALL_FAN),
		Map.entry(Blocks.DEAD_FIRE_CORAL_FAN, Blocks.DEAD_FIRE_CORAL_WALL_FAN),
		Map.entry(Blocks.DEAD_HORN_CORAL_FAN, Blocks.DEAD_HORN_CORAL_WALL_FAN)
	);

	/** Properties that count how many of the same thing are in one place. */
	private static final List<IntegerProperty> STACKS = List.of(
		BlockStateProperties.LAYERS, BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.EGGS
	);

	private LittleBlocks() {
	}

	/** How a block is turned when someone places it like this. */
	static BlockState turned(Block block, Player player, BlockHitResult hit, PixelLevel pixels, BlockPos at) {
		BlockState state = towards(block, player, hit, pixels, at);
		boolean stands = block.asItem() instanceof StandingAndWallBlockItem;
		if (!stands && !(block instanceof FaceAttachedHorizontalDirectionalBlock || block instanceof LadderBlock || block instanceof TripWireHookBlock || block instanceof CocoaBlock)
			|| holds(state, pixels, at)) {
			return state;
		}
		BlockState clicked = pixels.getBlockState(at.relative(hit.getDirection().getOpposite()));
		if (block instanceof LadderBlock && clicked.is(block) && clicked.getValue(LadderBlock.FACING) == hit.getDirection()) {
			// Whoever climbs a ladder clicks on it all the time, so nothing goes in front of it.
			return state;
		}
		// What was clicked does not hold it, like the side of a slab. The next thing around does, going by where you look.
		for (Direction looked : Direction.orderedByNearest(player)) {
			// A torch never goes under a ceiling. Against a wall a hanging sign only goes there or under the ceiling.
			boolean never = block instanceof CeilingHangingSignBlock
				? looked == Direction.DOWN || looked != Direction.UP && hit.getDirection().getAxis().isHorizontal()
				: stands && looked == Direction.UP;
			if (never) {
				continue;
			}
			BlockState other = towards(block, player, hit.withDirection(looked.getOpposite()), pixels, at);
			if (holds(other, pixels, at)) {
				return other;
			}
		}
		return state;
	}

	/** A hanging sign on a wall needs something beside it, which the game only asks as it goes up. */
	private static boolean holds(BlockState state, PixelLevel pixels, BlockPos at) {
		return state.canSurvive(pixels, at) && !(state.getBlock() instanceof WallHangingSignBlock hanging && !hanging.canPlace(state, pixels, at));
	}

	private static BlockState towards(Block block, Player player, BlockHitResult hit, PixelLevel pixels, BlockPos at) {
		Direction face = hit.getDirection();
		Direction ahead = player.getDirection();
		boolean onWall = face.getAxis().isHorizontal();
		BlockState kept = LittleKeepsakes.turned(block, player, face, pixels, at);
		if (kept != null) {
			return kept;
		}
		boolean sign = block instanceof StandingSignBlock || block instanceof CeilingHangingSignBlock;
		BlockState state = (onWall ? sign ? LittleSigns.onWall(block) : ON_WALLS.getOrDefault(block, block) : block)
			.defaultBlockState();
		boolean hangs = ON_WALLS.containsValue(state.getBlock()) || state.is(BlockTags.CLIMBABLE) || block instanceof TrapDoorBlock
			|| block instanceof TripWireHookBlock;
		boolean facesAway = block instanceof StairBlock || block instanceof DoorBlock || block instanceof FenceGateBlock || block instanceof AbstractBedBlock
			|| block instanceof CalibratedSculkSensorBlock;
		boolean upper = face == Direction.DOWN || onWall && Mth.frac(hit.getLocation().y * PixelGrid.SIZE) > 0.5;
		// Wet where it goes into a little source, as big ones are. Sea pickles and coral are wet unless told otherwise.
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, Gardening.isScoopable(pixels.pixel(at)));
		}
		if (block instanceof GrowingPlantHeadBlock head) {
			// How much longer it grows is up to chance.
			return head.getStateForPlacement(pixels.getRandom());
		}
		if (block instanceof SpeleothemBlock) {
			return LittleFalling.pointed(state, face, pixels, at);
		}
		if (block instanceof BambooStalkBlock) {
			return LittlePlants.bamboo(state, pixels, at);
		}
		if (block instanceof ScaffoldingBlock) {
			// How far it is from what holds it up, which a big one works out as it is placed too.
			int distance = ScaffoldingBlock.getDistance(pixels, at);
			return state
				.setValue(ScaffoldingBlock.DISTANCE, distance)
				.setValue(ScaffoldingBlock.BOTTOM, distance > 0 && !pixels.getBlockState(at.below()).is(block));
		}
		if (block instanceof VineBlock || block instanceof MultifaceBlock) {
			BlockState holding = onSide(pixels, at, state, face.getOpposite(), player);
			return holding == null ? state : holding;
		}
		if (block instanceof BigDripleafBlock) {
			// On top of another one it goes on the way that one goes.
			BlockState below = pixels.getBlockState(at.below());
			boolean longer = below.is(Blocks.BIG_DRIPLEAF) || below.is(Blocks.BIG_DRIPLEAF_STEM);
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, longer ? below.getValue(BlockStateProperties.HORIZONTAL_FACING) : ahead.getOpposite());
		}
		if (block instanceof CampfireBlock) {
			// Faces the way you do, and goes down burning unless it goes into water.
			return state.setValue(CampfireBlock.FACING, ahead).setValue(CampfireBlock.LIT, !state.getValue(CampfireBlock.WATERLOGGED));
		}
		if (block instanceof RedstoneWireBlock) {
			// A lone bit of dust is a cross, until something next to it says otherwise.
			for (Direction side : Direction.Plane.HORIZONTAL) {
				state = state.setValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(side), RedstoneSide.SIDE);
			}
			return state;
		}
		if (block instanceof FaceAttachedHorizontalDirectionalBlock) {
			// Levers and buttons sit on whatever was clicked.
			return state
				.setValue(FaceAttachedHorizontalDirectionalBlock.FACE, onWall ? AttachFace.WALL : face == Direction.UP ? AttachFace.FLOOR : AttachFace.CEILING)
				.setValue(BlockStateProperties.HORIZONTAL_FACING, onWall ? face : ahead);
		}
		if (block instanceof CocoaBlock) {
			// Cocoa faces the log it grows on.
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, onWall ? face.getOpposite() : ahead);
		}
		if (block instanceof HopperBlock) {
			// A hopper points into what was clicked.
			Direction out = face.getOpposite();
			return state.setValue(HopperBlock.FACING, out.getAxis().isVertical() ? Direction.DOWN : out);
		}
		if (block instanceof BaseRailBlock rail) {
			// A rail runs the way you face, until it finds other rails to join.
			RailShape along = ahead.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
			return state.setValue(rail.getShapeProperty(), along);
		}
		if (block instanceof StandingSignBlock && !onWall) {
			// A standing sign turns to face whoever put it up, in sixteen steps.
			return state.setValue(StandingSignBlock.ROTATION, RotationSegment.convertToSegment(player.getYRot() + 180.0F));
		}
		if (block instanceof StandingSignBlock) {
			return state.setValue(WallSignBlock.FACING, face);
		}
		if (block instanceof CeilingHangingSignBlock) {
			return onWall ? LittleSigns.sticking(state, player, face, pixels, at) : LittleSigns.hanging(state, player, pixels, at);
		}
		if (block instanceof BellBlock) {
			return LittleBells.turned(state, face, ahead, pixels, at);
		}
		if (block instanceof CrafterBlock) {
			// Its mouth is turned back at you, as it is for a big one.
			Direction front = Direction.orderedByNearest(player)[0].getOpposite();
			Direction top = front == Direction.DOWN ? ahead.getOpposite() : front == Direction.UP ? ahead : Direction.UP;
			return state.setValue(BlockStateProperties.ORIENTATION, FrontAndTop.fromFrontAndTop(front, top));
		}
		if (block instanceof ChestBlock) {
			return LittleStores.joined(state.setValue(ChestBlock.FACING, ahead.getOpposite()), player, face, pixels, at);
		}
		if (block instanceof AnvilBlock) {
			return state.setValue(AnvilBlock.FACING, ahead.getClockWise());
		}
		if (block instanceof LanternBlock) {
			// By a wall it hangs when you look up. Where nothing holds it that way, it goes the other way.
			BlockState lantern = state.setValue(LanternBlock.HANGING, onWall ? player.getXRot() < 0.0F : face == Direction.DOWN);
			return lantern.canSurvive(pixels, at) ? lantern : lantern.cycle(LanternBlock.HANGING);
		}
		if (block instanceof EndRodBlock) {
			// Put on the tip of another one it points back at it.
			BlockState on = pixels.getBlockState(at.relative(face.getOpposite()));
			return state.setValue(EndRodBlock.FACING, on.is(block) && on.getValue(EndRodBlock.FACING) == face ? face.getOpposite() : face);
		}
		if (block instanceof ObserverBlock || block instanceof PistonBaseBlock || block instanceof DispenserBlock || block instanceof BarrelBlock) {
			// These go by where you look: an observer watches that way, and a piston, dispenser or barrel is turned back at you.
			Direction looked = Direction.orderedByNearest(player)[0];
			return state.setValue(BlockStateProperties.FACING, block instanceof ObserverBlock ? looked : looked.getOpposite());
		}
		return state
			// Leaves put up by hand stay.
			.trySetValue(BlockStateProperties.PERSISTENT, true)
			.trySetValue(BlockStateProperties.AXIS, face.getAxis())
			.trySetValue(BlockStateProperties.FACING, face)
			.trySetValue(BlockStateProperties.HORIZONTAL_FACING, hangs && onWall ? face : facesAway ? ahead : ahead.getOpposite())
			.trySetValue(BlockStateProperties.HALF, upper ? Half.TOP : Half.BOTTOM)
			.trySetValue(BlockStateProperties.SLAB_TYPE, upper ? SlabType.TOP : SlabType.BOTTOM)
			.trySetValue(BlockStateProperties.HANGING, face == Direction.DOWN)
			.trySetValue(BlockStateProperties.DOOR_HINGE, block instanceof DoorBlock ? hinge(ahead, hit.getLocation(), pixels, at) : DoorHingeSide.LEFT);
	}

	/** The side a door hangs on, by the rules of {@link DoorBlock}: by a wall, away from another door, or else where it was clicked. */
	private static DoorHingeSide hinge(Direction ahead, Vec3 clicked, PixelLevel pixels, BlockPos at) {
		BlockPos left = at.relative(ahead.getCounterClockWise());
		BlockPos right = at.relative(ahead.getClockWise());
		int walls = isFull(pixels, right) + isFull(pixels, right.above()) - isFull(pixels, left) - isFull(pixels, left.above());
		boolean doorLeft = isLowerDoor(pixels.getBlockState(left));
		boolean doorRight = isLowerDoor(pixels.getBlockState(right));
		if (doorLeft && !doorRight || walls > 0) {
			return DoorHingeSide.RIGHT;
		}
		if (doorRight && !doorLeft || walls < 0) {
			return DoorHingeSide.LEFT;
		}
		double x = clicked.x * PixelGrid.SIZE - at.getX() - 0.5;
		double z = clicked.z * PixelGrid.SIZE - at.getZ() - 0.5;
		// How far to the right of the middle that is for whoever puts it up.
		double aside = x * -ahead.getStepZ() + z * ahead.getStepX();
		return aside > 0.0 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT;
	}

	private static int isFull(PixelLevel pixels, BlockPos at) {
		return pixels.getBlockState(at).isCollisionShapeFullBlock(pixels, at) ? 1 : 0;
	}

	private static boolean isLowerDoor(BlockState state) {
		return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
	}

	/** Puts up a little block, both halves of it when it is two high or long. Returns false when it cannot stand there. */
	static boolean putUp(PixelLevel pixels, BlockPos at, BlockState state) {
		if (LittlePlants.needsWater(state) && !Gardening.isScoopable(pixels.pixel(at))) {
			return false;
		}
		// Bamboo does not go into water.
		if ((state.is(Blocks.BAMBOO) || state.is(Blocks.BAMBOO_SAPLING)) && !pixels.getFluidState(at).isEmpty()) {
			return false;
		}
		// Concrete powder that goes into a drop of water sets, and a wet sponge dries where water boils away.
		if (state.getBlock() instanceof ConcretePowderBlock powder && pixels.getFluidState(at).is(FluidTags.WATER) && LittleFalling.concrete(powder) != null) {
			state = LittleFalling.concrete(powder);
		} else if (state.is(Blocks.WET_SPONGE) && pixels.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, PixelLevel.blockOf(at))) {
			state = Blocks.SPONGE.defaultBlockState();
		}
		pixels.set(at, Pixel.built(state));
		// A pitcher plant only gets its top half once it has grown.
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !(state.getBlock() instanceof PitcherCropBlock)) {
			BlockPos above = at.above();
			Pixel there = pixels.pixel(above);
			if (!pixels.canChange(above) || !there.isAir() && !(there.isBuilt() && TinyWater.isLiquid(there.state()))) {
				return false;
			}
			pixels.set(above, Pixel.built(state
				.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
				.trySetValue(BlockStateProperties.WATERLOGGED, Gardening.isScoopable(there))));
		}
		if (state.getBlock() instanceof AbstractBedBlock) {
			BlockPos head = at.relative(state.getValue(AbstractBedBlock.FACING));
			Pixel there = pixels.pixel(head);
			if (!pixels.canChange(head) || !there.isAir() && !(there.isBuilt() && TinyWater.isLiquid(there.state()))) {
				return false;
			}
			pixels.set(head, Pixel.built(state.setValue(AbstractBedBlock.PART, BedPart.HEAD)));
		}
		if (!holds(state, pixels, at)) {
			return false;
		}
		// Half of a copper chest would turn into the kind that the other one is, which has yet to hear what they both are.
		boolean joins = state.getBlock() instanceof CopperChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE;
		pixels.set(at, Pixel.built(joins ? state : Block.updateFromNeighbourShapes(state, pixels, at)));
		return !pixels.pixel(at).isAir();
	}

	/**
	 * What the little block here becomes when another of the same goes onto it, or null when that goes next to it.
	 *
	 * @param face the side of it that was clicked, or null when something beside it was
	 */
	@Nullable
	static BlockState withOneMore(Pixel there, Block block, @Nullable Direction face, Player player) {
		if (!there.isBuilt() || !there.state().is(block)) {
			return null;
		}
		BlockState state = there.state();
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			SlabType half = state.getValue(BlockStateProperties.SLAB_TYPE);
			boolean otherHalf = face == null ? half != SlabType.DOUBLE
				: face.getAxis().isVertical() && half == (face == Direction.UP ? SlabType.BOTTOM : SlabType.TOP);
			// A whole slab holds no water.
			return otherHalf ? state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE).trySetValue(BlockStateProperties.WATERLOGGED, false) : null;
		}
		IntegerProperty count = countOf(state);
		if (count == null || player.isSecondaryUseActive() || state.getValue(count) >= Collections.max(count.getPossibleValues())) {
			return null;
		}
		// Snow only gets higher from above.
		return count == BlockStateProperties.LAYERS && face != null && face != Direction.UP ? null : state.setValue(count, state.getValue(count) + 1);
	}

	/**
	 * Vines or lichen that are here already, on one more side of the same pixel, or null when that cannot be.
	 *
	 * @param clicked the side to try first, or null to go by where the player looks alone
	 */
	@Nullable
	static BlockState onOneMoreSide(PixelLevel pixels, BlockPos at, Block block, @Nullable Direction clicked, Player player) {
		Pixel there = pixels.pixel(at);
		if (!(block instanceof VineBlock || block instanceof MultifaceBlock) || !there.isBuilt() || !there.state().is(block)) {
			return null;
		}
		return onSide(pixels, at, there.state(), clicked, player);
	}

	/** A vine, lichen or the like that covers the first of its sides that is free and has something to hold on to, or null when none has. */
	@Nullable
	private static BlockState onSide(PixelLevel pixels, BlockPos at, BlockState state, @Nullable Direction clicked, Player player) {
		List<Direction> sides = new ArrayList<>(List.of(Direction.orderedByNearest(player)));
		if (clicked != null) {
			sides.addFirst(clicked);
		}
		BlockState above = pixels.getBlockState(at.above());
		for (Direction side : sides) {
			BooleanProperty covered = PipeBlock.PROPERTY_BY_DIRECTION.get(side);
			BlockPos next = at.relative(side);
			// Vines also hang from vines above them.
			boolean hangs = state.is(Blocks.VINE) && side.getAxis().isHorizontal() && above.is(Blocks.VINE) && above.getValue(covered);
			if (state.hasProperty(covered) && !state.getValue(covered)
				&& (hangs || MultifaceBlock.canAttachTo(pixels, side, next, pixels.getBlockState(next)))) {
				return state.setValue(covered, true);
			}
		}
		return null;
	}

	/** How many items a little block is made of. */
	static int itemsIn(BlockState state) {
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			return state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
		}
		// Every side it covers was one more of them.
		if (state.getBlock() instanceof MultifaceBlock) {
			return (int) Direction.stream().filter(side -> MultifaceBlock.hasFace(state, side)).count();
		}
		IntegerProperty count = countOf(state);
		return count == null ? 1 : state.getValue(count);
	}

	@Nullable
	private static IntegerProperty countOf(BlockState state) {
		return STACKS.stream().filter(state::hasProperty).findFirst().orElse(null);
	}

	/** Tiny players can work little doors, levers and the like, and use a little crafting table or furnace. */
	public static boolean use(Player player, BlockHitResult hit) {
		if (!TinySize.isTiny(player) || TinySize.isSpeck(player)) {
			return false;
		}
		Level level = player.level();
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		PixelLevel pixels = new PixelLevel(level);
		Pixel pixel = pixels.pixel(region.first());
		BlockState state = pixel.state();
		if (state.is(Blocks.CRAFTING_TABLE)) {
			if (!level.isClientSide()) {
				TinyCrafting.openTable(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && state.is(BlockTags.ANVIL)) {
			if (!level.isClientSide()) {
				TinyAnvil.open(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && LittleStations.use(player, region, state)) {
			return true;
		}
		if (pixel.isBuilt() && TinyFurnace.isOne(state)) {
			if (!level.isClientSide() && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity furnaces) {
				furnaces.furnace(region.corner()).open(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && state.getBlock() instanceof AbstractBedBlock) {
			if (player instanceof ServerPlayer sleeper) {
				LittleBeds.use(sleeper, region, state);
			}
			return true;
		}
		if (pixel.isBuilt() && state.is(Blocks.RESPAWN_ANCHOR)) {
			return LittleAnchors.use(player, region, state);
		}
		if (pixel.isBuilt() && LittleStores.isStore(state)) {
			if (!level.isClientSide()) {
				LittleStores.open(player, region, state);
			}
			return true;
		}
		// Jukeboxes, pots and bookshelves have no screen, see LittleDecor.
		if (pixel.isBuilt() && LittleContainer.isOne(state) && !(state.getBlock() instanceof JukeboxBlock)
			&& !LittleKeepsakes.hasNoScreen(state)) {
			if (!level.isClientSide() && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixelsThere) {
				pixelsThere.container(region.corner()).open(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && (state.getBlock() instanceof CakeBlock || state.getBlock() instanceof CandleCakeBlock)) {
			return LittleCakes.use(player, hit, region, state);
		}
		if (pixel.isBuilt() && worksByHand(state) && !LittleKeepsakes.goesOnTop(player, state, hit.getDirection())) {
			// The server works it in the hidden world, and what comes of it is sent here.
			return level instanceof ServerLevel server
				? Circuits.use(server, region.pos(), region.corner(), player, hit.getDirection())
				: (!(state.getBlock() instanceof SweetBerryBushBlock) || state.getValue(SweetBerryBushBlock.AGE) > 1)
					&& (!(state.getBlock() instanceof CaveVines) || CaveVines.hasGlowBerries(state));
		}
		if (!pixel.isBuilt() || !opensByHand(state)) {
			return false;
		}

		BlockState used = state.cycle(BlockStateProperties.OPEN);
		boolean open = used.getValue(BlockStateProperties.OPEN);
		if (open && state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.FACING) == player.getDirection().getOpposite()) {
			used = used.setValue(FenceGateBlock.FACING, player.getDirection());
		}
		pixels.set(region.first(), Pixel.built(used));
		// A torch on a trapdoor comes off when it opens.
		if (!Support.use(level, pixels, player)) {
			return true;
		}
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, player, at, sound(state.getBlock(), open), SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
		Circuits.hear(level, at, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, GameEvent.Context.of(player));
		return true;
	}

	private static boolean worksByHand(BlockState state) {
		Block block = state.getBlock();
		return block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof DiodeBlock || block instanceof NoteBlock
			|| block instanceof DaylightDetectorBlock || block instanceof RedstoneWireBlock || block instanceof SweetBerryBushBlock
			|| block instanceof CaveVines || block instanceof BellBlock;
	}

	private static boolean opensByHand(BlockState state) {
		return state.hasProperty(BlockStateProperties.OPEN)
			&& !(state.getBlock() instanceof TrapDoorBlock trapdoor && !((TrapDoorTypeAccessor) trapdoor).shrinkbeyond$type().canOpenByHand())
			&& !(state.getBlock() instanceof DoorBlock door && !door.type().canOpenByHand());
	}

	private static SoundEvent sound(Block block, boolean open) {
		if (block instanceof DoorBlock door) {
			return open ? door.type().doorOpen() : door.type().doorClose();
		}
		if (block instanceof FenceGateBlock) {
			FenceGateSoundAccessor sounds = (FenceGateSoundAccessor) block;
			return open ? sounds.shrinkbeyond$opens() : sounds.shrinkbeyond$closes();
		}
		BlockSetType type = block instanceof TrapDoorBlock trapdoor ? ((TrapDoorTypeAccessor) trapdoor).shrinkbeyond$type() : BlockSetType.DEFAULT_WOOD;
		return open ? type.trapdoorOpen() : type.trapdoorClose();
	}
}
