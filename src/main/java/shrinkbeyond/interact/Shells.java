package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.mixin.EnderChestAccessor;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;

/**
 * The walls of a chest, barrel, hive or the like, and the boards of signs, as pixels. Tiny players can dig holes in them,
 * and an open lid is really open. The block stays what it is the whole time, with everything stored or written in it.
 */
public final class Shells {
	/** Where the holes are saved with the block. */
	public static final String SAVED = "shrinkbeyond:holes";
	private static final BitSet NOTHING = new BitSet();

	/** Added to every block entity. Also read while chunks are drawn on other threads, so nothing is changed in place. */
	public interface Holder {
		@Nullable
		BitSet shrinkbeyond$dug();

		void shrinkbeyond$setDug(BitSet dug);

		@Nullable
		Shell shrinkbeyond$shell();

		void shrinkbeyond$setShell(Shell shell);
	}

	/** What was worked out last, and what from. */
	public record Shell(BlockState state, boolean open, BitSet dug, PixelGrid pixels) {
	}

	private Shells() {
	}

	/** Whether this is a block that keeps being itself with holes in it. */
	public static boolean isCarvable(BlockState state) {
		return Hideouts.isHidingPlace(state) || isSign(state) || isHive(state);
	}

	public static boolean isHive(BlockState state) {
		return state.getBlock() instanceof BeehiveBlock;
	}

	/** Whether this is a hive without any comb left in it, where no bee wants to live. */
	public static boolean isBare(BlockEntity entity) {
		return entity.getLevel() != null && isHive(entity.getBlockState()) && !dug(entity).isEmpty()
			&& pixels(entity.getLevel(), entity.getBlockPos(), entity.getBlockState()).count(Blocks.HONEYCOMB_BLOCK.defaultBlockState()) == 0;
	}

	public static boolean isSign(BlockState state) {
		return state.getBlock() instanceof SignBlock;
	}

	/** How far along a sign's board a spot is, from its middle, seen from above. All in pixels. */
	public static double along(BlockState sign, double x, double z) {
		if (sign.hasProperty(BlockStateProperties.ROTATION_16)) {
			double angle = sign.getValue(BlockStateProperties.ROTATION_16) * Math.PI / 8.0;
			return (x - 8.0) * Math.cos(angle) + (z - 8.0) * Math.sin(angle);
		}
		Direction right = sign.getValue(BlockStateProperties.HORIZONTAL_FACING).getClockWise();
		return (x - 8.0) * right.getStepX() + (z - 8.0) * right.getStepZ();
	}

	/** Whether a spot is on the side of a sign's board that the writing faces. In pixels, seen from above. */
	public static boolean isFront(BlockState sign, double x, double z) {
		if (sign.hasProperty(BlockStateProperties.ROTATION_16)) {
			double angle = sign.getValue(BlockStateProperties.ROTATION_16) * Math.PI / 8.0;
			return (z - 8.0) * Math.cos(angle) - (x - 8.0) * Math.sin(angle) > 0.0;
		}
		Direction front = sign.getValue(BlockStateProperties.HORIZONTAL_FACING);
		// The board of a sign on a wall is against it, the others are in the middle.
		double middle = sign.getBlock() instanceof WallSignBlock ? -7.0 : 0.0;
		return (x - 8.0) * front.getStepX() + (z - 8.0) * front.getStepZ() > middle;
	}

	/** The pixels dug out of this one, by index. Do not change them. */
	public static BitSet dug(@Nullable BlockEntity entity) {
		BitSet dug = entity == null ? null : ((Holder) entity).shrinkbeyond$dug();
		return dug == null ? NOTHING : dug;
	}

	public static BitSet unpack(int[] pixels) {
		BitSet dug = new BitSet();
		for (int index : pixels) {
			if (index >= 0 && index < PixelGrid.VOLUME) {
				dug.set(index);
			}
		}
		return dug;
	}

	/** Whether a lid is open. For a double chest it is enough that one half says so. */
	public static boolean isOpen(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof BarrelBlock) {
			return state.getValue(BarrelBlock.OPEN);
		}
		if (isLidUp(level.getBlockEntity(pos))) {
			return true;
		}
		return state.getBlock() instanceof ChestBlock
			&& state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
			&& isLidUp(level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))));
	}

	private static boolean isLidUp(@Nullable BlockEntity entity) {
		if (entity instanceof ShulkerBoxBlockEntity box) {
			return !box.isClosed();
		}
		if (entity == null || entity.getLevel() == null || !(entity instanceof LidBlockEntity lid)) {
			return false;
		}
		if (entity.getLevel().isClientSide) {
			return lid.getOpenNess(1.0F) > 0.0F;
		}
		if (entity instanceof EnderChestBlockEntity ender) {
			return ((EnderChestAccessor) ender).shrinkbeyond$openers().getOpenerCount() > 0;
		}
		return entity instanceof ChestBlockEntity && ChestBlockEntity.getOpenCount(entity.getLevel(), entity.getBlockPos()) > 0;
	}

	/** Whether it looks any different from a normal closed one. */
	public static boolean isChanged(BlockGetter level, BlockPos pos, BlockState state) {
		return isCarvable(state) && (isOpen(level, pos, state) || !dug(level.getBlockEntity(pos)).isEmpty());
	}

	/** All of the walls, with the lid on. A hive is made of planks on the outside and lined with comb, a nest is all comb. */
	public static PixelGrid whole(BlockState state) {
		PixelGrid walls = PixelGrid.of(material(state), TinyShapes.of(state));
		if (!state.is(Blocks.BEEHIVE)) {
			return walls;
		}
		PixelGrid.Editor editor = walls.edit();
		BlockState comb = Blocks.HONEYCOMB_BLOCK.defaultBlockState();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			if (walls.isFilled(i) && Math.min(Math.min(x, 15 - x), Math.min(Math.min(y, 15 - y), Math.min(z, 15 - z))) > 0) {
				editor.set(i, comb);
			}
		}
		return editor.build();
	}

	/** What is left of the walls. */
	public static PixelGrid pixels(BlockGetter level, BlockPos pos, BlockState state) {
		BlockEntity entity = level.getBlockEntity(pos);
		boolean open = isOpen(level, pos, state);
		BitSet dug = dug(entity);
		Shell known = entity == null ? null : ((Holder) entity).shrinkbeyond$shell();
		if (known != null && known.state() == state && known.open() == open && known.dug() == dug) {
			return known.pixels();
		}
		PixelGrid.Editor editor = whole(state).edit();
		BlockState air = Blocks.AIR.defaultBlockState();
		if (open) {
			forLid(state, index -> editor.set(index, air));
		}
		dug.stream().forEach(index -> editor.set(index, air));
		PixelGrid pixels = editor.build();
		if (entity != null) {
			((Holder) entity).shrinkbeyond$setShell(new Shell(state, open, dug, pixels));
		}
		return pixels;
	}

	/** What a tiny player bumps into and points at. */
	static VoxelShape shape(BlockGetter level, BlockPos pos, BlockState state) {
		return pixels(level, pos, state).collision();
	}

	/** The pixels of any block a tiny player can dig, these included, or null. */
	@Nullable
	public static PixelGrid diggable(BlockGetter level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (Fixtures.is(state)) {
			return Fixtures.pixels(level, pos, state);
		}
		return isCarvable(state) ? pixels(level, pos, state) : Pixels.read(level, pos);
	}

	/** Takes these pixels out. Returns what each of the ones that were there is made of. */
	public static List<BlockState> dig(BlockEntity entity, PixelRegion region) {
		BlockState state = entity.getBlockState();
		PixelGrid pixels = pixels(entity.getLevel(), entity.getBlockPos(), state);
		BitSet dug = (BitSet) dug(entity).clone();
		List<BlockState> gone = new ArrayList<>();
		region.forEach(index -> {
			if (pixels.isFilled(index) && !dug.get(index)) {
				dug.set(index);
				gone.add(pixels.get(index));
			}
		});
		if (!gone.isEmpty()) {
			((Holder) entity).shrinkbeyond$setDug(dug);
			entity.setChanged();
		}
		return gone;
	}

	/** The pixels in the way of the lid: everything between the room and the side the lid is on. */
	private static void forLid(BlockState state, IntConsumer action) {
		Direction side = state.getBlock() instanceof BarrelBlock ? state.getValue(BarrelBlock.FACING)
			: state.getBlock() instanceof ShulkerBoxBlock ? state.getValue(ShulkerBoxBlock.FACING)
			: Direction.UP;
		AABB room = Hideouts.inside(state);
		Direction.Axis axis = side.getAxis();
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		AABB lid = new AABB(
			axis == Direction.Axis.X ? positive ? room.maxX : 0 : room.minX,
			axis == Direction.Axis.Y ? positive ? room.maxY : 0 : room.minY,
			axis == Direction.Axis.Z ? positive ? room.maxZ : 0 : room.minZ,
			axis == Direction.Axis.X ? positive ? 16 : room.minX : room.maxX,
			axis == Direction.Axis.Y ? positive ? 16 : room.minY : room.maxY,
			axis == Direction.Axis.Z ? positive ? 16 : room.minZ : room.maxZ
		);
		for (int y = (int) lid.minY; y < lid.maxY; y++) {
			for (int z = (int) lid.minZ; z < lid.maxZ; z++) {
				for (int x = (int) lid.minX; x < lid.maxX; x++) {
					action.accept(PixelGrid.index(x, y, z));
				}
			}
		}
	}

	/** What the walls are made of, seen from inside. */
	public static BlockState material(BlockState state) {
		if (state.getBlock() instanceof SignBlock sign) {
			ResourceLocation planks = ResourceLocation.parse(sign.type().name() + "_planks");
			return BuiltInRegistries.BLOCK.getOptional(planks).orElse(Blocks.OAK_PLANKS).defaultBlockState();
		}
		if (state.getBlock() instanceof ShulkerBoxBlock box) {
			DyeColor color = box.getColor();
			return color == null ? Blocks.PURPUR_BLOCK.defaultBlockState()
				: BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(color.getName() + "_concrete")).defaultBlockState();
		}
		if (state.is(Blocks.ENDER_CHEST)) {
			return Blocks.OBSIDIAN.defaultBlockState();
		}
		if (state.is(Blocks.BARREL)) {
			return Blocks.SPRUCE_PLANKS.defaultBlockState();
		}
		if (state.is(Blocks.DECORATED_POT)) {
			return Blocks.TERRACOTTA.defaultBlockState();
		}
		if (state.is(Blocks.BEE_NEST)) {
			return Blocks.HONEYCOMB_BLOCK.defaultBlockState();
		}
		if (state.is(Blocks.CRAFTER)) {
			return Blocks.COBBLESTONE.defaultBlockState();
		}
		return Blocks.OAK_PLANKS.defaultBlockState();
	}
}
