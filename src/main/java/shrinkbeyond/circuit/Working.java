package shrinkbeyond.circuit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.CoralBlock;
import net.minecraft.world.level.block.CoralFanBlock;
import net.minecraft.world.level.block.CoralPlantBlock;
import net.minecraft.world.level.block.CoralWallFanBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EyeblossomBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrowingPlantBodyBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.PoweredBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleKeepsakes;

/** Which little blocks do something on their own, and how they are in the hidden world. */
public final class Working {
	private Working() {
	}

	/** Whether this has anything to do with redstone. */
	public static boolean isWired(BlockState state) {
		Block block = state.getBlock();
		return block instanceof RedstoneWireBlock || block instanceof DiodeBlock || block instanceof RedstoneTorchBlock
			|| block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof BasePressurePlateBlock
			|| block instanceof PoweredBlock || block instanceof RedstoneLampBlock || block instanceof CopperBulbBlock
			|| block instanceof PistonBaseBlock || block instanceof PistonHeadBlock || block instanceof MovingPistonBlock
			|| block instanceof ObserverBlock || block instanceof NoteBlock || block instanceof TntBlock || block instanceof TargetBlock
			|| block instanceof DaylightDetectorBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
			|| block instanceof FenceGateBlock || block instanceof LightningRodBlock
			|| block instanceof DispenserBlock || block instanceof HopperBlock || block instanceof BaseRailBlock
			|| block instanceof TripWireBlock || block instanceof TripWireHookBlock || block instanceof TrappedChestBlock
			|| block instanceof CrafterBlock
			// A turned page gives a pulse.
			|| block instanceof LecternBlock
			// With power they join up with the ones beside them.
			|| block instanceof ShelfBlock
			// Calibrated ones too.
			|| block instanceof SculkSensorBlock;
	}

	public static boolean isCrop(BlockState state) {
		Block block = state.getBlock();
		return block instanceof CropBlock || block instanceof PitcherCropBlock || block instanceof StemBlock || block instanceof AttachedStemBlock
			|| block instanceof NetherWartBlock || block instanceof CocoaBlock || block instanceof SweetBerryBushBlock;
	}

	/** Whether time changes this, the way it changes things in a garden. */
	public static boolean grows(BlockState state) {
		Block block = state.getBlock();
		return isCrop(state) || block instanceof FarmlandBlock || block instanceof SaplingBlock || block instanceof SugarCaneBlock
			|| block instanceof CactusBlock || block instanceof BambooStalkBlock || block instanceof BambooSaplingBlock
			|| block instanceof MushroomBlock || block instanceof VineBlock || block instanceof ChorusFlowerBlock
			// Dripstone drips, fills cauldrons and slowly gets longer. Icicles melt.
			|| block instanceof SpeleothemBlock
			// Cave, weeping and twisting vines and kelp, and the part of them under the growing end.
			|| block instanceof GrowingPlantHeadBlock || block instanceof GrowingPlantBodyBlock
			// These open at night, in a pot as well.
			|| block instanceof EyeblossomBlock || block instanceof FlowerPotBlock && state.isRandomlyTicking()
			|| block instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
	}

	/** Whether this checks for itself, a moment after something near it changed, that it can still stay where it is. */
	static boolean settles(BlockState state) {
		Block block = state.getBlock();
		// Living coral looks for water, and dies without it.
		return block instanceof ScaffoldingBlock || block instanceof CoralBlock || block instanceof CoralPlantBlock
			|| block instanceof CoralFanBlock || block instanceof CoralWallFanBlock
			// A bed that blows up does so in there, where it only breaks little things.
			|| block instanceof AbstractBedBlock
			// A bell is rung in there, by hand, redstone or what flies into it.
			|| block instanceof BellBlock
			// Tilts in there when someone stands on it.
			|| block instanceof BigDripleafBlock
			// Chorus plants and the stems of dripleaf come down when what held them, or the leaf on them, is gone.
			|| block instanceof ChorusPlantBlock || block instanceof BigDripleafStemBlock;
	}

	/** Whether the hidden world has to look after this pixel. */
	public static boolean isLive(Pixel pixel) {
		BlockState state = pixel.state();
		// A block of redstone gives power however it is cut up.
		return state.is(Blocks.REDSTONE_BLOCK)
			|| pixel.isBuilt() && (isWired(state) || grows(state) || settles(state) || state.getBlock() instanceof FireBlock);
	}

	public static boolean isWiredPixel(Pixel pixel) {
		Block block = pixel.state().getBlock();
		// Big redstone dust does not reach for containers, plain rails or string.
		return pixel.state().is(Blocks.REDSTONE_BLOCK) || pixel.isBuilt() && isWired(pixel.state())
			&& !(block instanceof DispenserBlock) && !(block instanceof HopperBlock) && !(block instanceof RailBlock)
			&& !(block instanceof TripWireBlock) && !(block instanceof CrafterBlock) && !(block instanceof ShelfBlock);
	}

	/** What a little block is in the hidden world. */
	static BlockState built(BlockState state) {
		// Little furnaces keep what is in them themselves, and cannot be pushed around. Little dispensers and hoppers
		// are kept as themselves, so that redstone reaches them, but what is in them stays out here too.
		boolean keeps = state.hasBlockEntity() && !state.is(Blocks.COMPARATOR) && !state.is(Blocks.DAYLIGHT_DETECTOR)
			&& !LittleContainer.isOne(state) && !(state.getBlock() instanceof AbstractBedBlock) && !(state.getBlock() instanceof BellBlock)
			&& !(state.getBlock() instanceof LecternBlock)
			// Sensors listen in there.
			&& !(state.getBlock() instanceof SculkSensorBlock)
			// Pistons would break a little pot in there, and what is in it is out here.
			|| LittleKeepsakes.hasNoScreen(state) && !(state.getBlock() instanceof ShelfBlock);
		return keeps ? Blocks.OBSIDIAN.defaultBlockState() : state;
	}

	/** What a pixel of a big block is in the hidden world: something that stands there the same way and does nothing. */
	static BlockState natural(BlockState state) {
		if (state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.FARMLAND)) {
			return state;
		}
		boolean quiet = Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
			&& !state.hasBlockEntity() && !state.isSignalSource() && !isWired(state);
		if (quiet) {
			return state;
		}
		// Wood cut into stairs and the like still burns.
		if (state.isFlammable(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)) {
			return Blocks.OAK_PLANKS.defaultBlockState();
		}
		// What a piston cannot move stays that way.
		return (state.getPistonPushReaction() == PushReaction.IMMOVEABLE ? Blocks.OBSIDIAN : Blocks.STONE).defaultBlockState();
	}
}
