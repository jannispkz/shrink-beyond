package shrinkbeyond.play;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BedBlock;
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
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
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
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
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
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;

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
		boolean facesAway = block instanceof StairBlock || block instanceof DoorBlock || block instanceof FenceGateBlock || block instanceof BedBlock
			|| block instanceof CalibratedSculkSensorBlock;
		boolean upper = face == Direction.DOWN || onWall && Mth.frac(hit.getLocation().y * PixelGrid.SIZE) > 0.5;
		boolean secondDoor = pixels.getBlockState(at.relative(ahead.getCounterClockWise())).is(block);
		// Wet where it goes into a little source, as big ones are. Sea pickles and coral are wet unless told otherwise.
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, Gardening.isScoopable(pixels.pixel(at)));
		}
		if (block instanceof GrowingPlantHeadBlock head) {
			// How much longer it grows is up to chance.
			return head.getStateForPlacement(pixels);
		}
		if (block instanceof PointedDripstoneBlock) {
			return LittleFalling.pointed(state, face, pixels, at);
		}
		if (block instanceof ScaffoldingBlock) {
			// How far it is from what holds it up, which a big one works out as it is placed too.
			int distance = ScaffoldingBlock.getDistance(pixels, at);
			return state
				.setValue(ScaffoldingBlock.DISTANCE, distance)
				.setValue(ScaffoldingBlock.BOTTOM, distance > 0 && !pixels.getBlockState(at.below()).is(block));
		}
		if (block instanceof VineBlock || block instanceof MultifaceBlock) {
			state = state.trySetValue(PipeBlock.PROPERTY_BY_DIRECTION.get(face.getOpposite()), true);
		}
		if (block instanceof CampfireBlock) {
			// Faces the way you do, and goes down burning unless it goes into water.
			return state.setValue(CampfireBlock.FACING, ahead).setValue(CampfireBlock.LIT, !state.getValue(CampfireBlock.WATERLOGGED));
		}
		if (block instanceof RedStoneWireBlock) {
			// A lone bit of dust is a cross, until something next to it says otherwise.
			for (Direction side : Direction.Plane.HORIZONTAL) {
				state = state.setValue(RedStoneWireBlock.PROPERTY_BY_DIRECTION.get(side), RedstoneSide.SIDE);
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
			.trySetValue(BlockStateProperties.DOOR_HINGE, secondDoor ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
	}

	/** Puts up a little block, both halves of it when it is two high or long. Returns false when it cannot stand there. */
	static boolean putUp(PixelLevel pixels, BlockPos at, BlockState state) {
		if (LittlePlants.needsWater(state) && !Gardening.isScoopable(pixels.pixel(at))) {
			return false;
		}
		pixels.set(at, Pixel.built(state));
		// A pitcher plant only gets its top half once it has grown.
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !(state.getBlock() instanceof PitcherCropBlock)) {
			BlockPos above = at.above();
			if (!pixels.canChange(above) || !pixels.pixel(above).isAir()) {
				return false;
			}
			pixels.set(above, Pixel.built(state
				.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)
				.trySetValue(BlockStateProperties.WATERLOGGED, false)));
		}
		if (state.getBlock() instanceof BedBlock) {
			BlockPos head = at.relative(state.getValue(BedBlock.FACING));
			if (!pixels.canChange(head) || !pixels.pixel(head).isAir()) {
				return false;
			}
			pixels.set(head, Pixel.built(state.setValue(BedBlock.PART, BedPart.HEAD)));
		}
		// A hanging sign on a wall needs something beside it, which the game only asks as it goes up.
		if (!state.canSurvive(pixels, at) || state.getBlock() instanceof WallHangingSignBlock hanging && !hanging.canPlace(state, pixels, at)) {
			return false;
		}
		pixels.set(at, Pixel.built(Block.updateFromNeighbourShapes(state, pixels, at)));
		return !pixels.pixel(at).isAir();
	}

	/** What the little block here becomes when another of the same goes onto it, or null when that goes next to it. */
	@Nullable
	static BlockState withOneMore(Pixel there, Block block, Direction face, Player player) {
		if (!there.isBuilt() || !there.state().is(block)) {
			return null;
		}
		BlockState state = there.state();
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			boolean otherHalf = face.getAxis().isVertical()
				&& state.getValue(BlockStateProperties.SLAB_TYPE) == (face == Direction.UP ? SlabType.BOTTOM : SlabType.TOP);
			// A whole slab holds no water.
			return otherHalf ? state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE).trySetValue(BlockStateProperties.WATERLOGGED, false) : null;
		}
		IntegerProperty count = countOf(state);
		if (count == null || player.isSecondaryUseActive() || state.getValue(count) >= Collections.max(count.getPossibleValues())) {
			return null;
		}
		// Snow only gets higher from above.
		return count == BlockStateProperties.LAYERS && face != Direction.UP ? null : state.setValue(count, state.getValue(count) + 1);
	}

	/** How many items a little block is made of. */
	static int itemsIn(BlockState state) {
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			return state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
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
			if (!level.isClientSide) {
				TinyCrafting.openTable(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && state.is(BlockTags.ANVIL)) {
			if (!level.isClientSide) {
				TinyAnvil.open(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && LittleStations.use(player, region, state)) {
			return true;
		}
		if (pixel.isBuilt() && TinyFurnace.isOne(state)) {
			if (!level.isClientSide && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity furnaces) {
				furnaces.furnace(region.corner()).open(player, region);
			}
			return true;
		}
		if (pixel.isBuilt() && state.getBlock() instanceof BedBlock) {
			if (player instanceof ServerPlayer sleeper) {
				LittleBeds.use(sleeper, region, state);
			}
			return true;
		}
		if (pixel.isBuilt() && state.is(Blocks.RESPAWN_ANCHOR)) {
			return LittleAnchors.use(player, region, state);
		}
		if (pixel.isBuilt() && LittleStores.isStore(state)) {
			if (!level.isClientSide) {
				LittleStores.open(player, region, state);
			}
			return true;
		}
		// Jukeboxes, pots and bookshelves have no screen, see LittleDecor.
		if (pixel.isBuilt() && LittleContainer.isOne(state) && !(state.getBlock() instanceof JukeboxBlock)
			&& !LittleKeepsakes.hasNoScreen(state)) {
			if (!level.isClientSide && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixelsThere) {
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
		pixels.updateNeighbours();
		pixels.write();
		Vec3 at = region.box().getCenter();
		level.playSound(player, at.x, at.y, at.z, sound(state.getBlock(), open), SoundSource.BLOCKS, 0.5F, 1.4F + level.random.nextFloat() * 0.1F);
		Circuits.hear(level, at, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, GameEvent.Context.of(player));
		return true;
	}

	private static boolean worksByHand(BlockState state) {
		Block block = state.getBlock();
		return block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof DiodeBlock || block instanceof NoteBlock
			|| block instanceof DaylightDetectorBlock || block instanceof RedStoneWireBlock || block instanceof SweetBerryBushBlock
			|| block instanceof CaveVines || block instanceof BellBlock;
	}

	private static boolean opensByHand(BlockState state) {
		return state.hasProperty(BlockStateProperties.OPEN)
			&& !state.is(Blocks.IRON_TRAPDOOR)
			&& !(state.getBlock() instanceof DoorBlock door && !door.type().canOpenByHand());
	}

	private static SoundEvent sound(Block block, boolean open) {
		if (block instanceof DoorBlock door) {
			return open ? door.type().doorOpen() : door.type().doorClose();
		}
		if (block instanceof FenceGateBlock) {
			return open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE;
		}
		return open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE;
	}
}
