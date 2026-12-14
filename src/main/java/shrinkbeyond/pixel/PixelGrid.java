package shrinkbeyond.pixel;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Working;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleKeepsakes;
import shrinkbeyond.interact.PixelContact;
import shrinkbeyond.play.LittleFalling;
import shrinkbeyond.interact.TinyShapes;

/**
 * The 16x16x16 pixels inside one block. Never changes after it is made, so the renderer can read it from other
 * threads while the game keeps editing.
 */
public final class PixelGrid {
	public static final int SIZE = 16;
	public static final int VOLUME = SIZE * SIZE * SIZE;
	private static final int MAX_MATERIALS = 255;
	/** Where in the key for {@link #collision} the powder snow part sits, above the one bit and the edges. */
	private static final int SNOW = SIZE + 2;
	/** Pixels saved without this are from when blocks of grass were still green all the way through. */
	private static final String GRASS_ON_TOP = "grass_on_top";
	private static final String SEEDED = "seeded";
	private static final String PIXELS = "pixels";
	private static final String SQUEEZED = "squeezed";

	public static final PixelGrid EMPTY = new PixelGrid(new byte[VOLUME], List.of(Pixel.AIR), false);

	/** Index into the palette for every pixel. Palette entry 0 is always air. */
	private final byte[] cells;
	private final List<Pixel> palette;
	private final int count;
	/** Flecks of ore from nearby were put in it. It stays pixels, or it could be filled up and given new ones. */
	private final boolean seeded;
	private VoxelShape shape;
	private VoxelShape collision;
	/** What you bump into depending on where you are, when there is scaffolding in it. */
	private final Map<Integer, VoxelShape> scaffolded = new ConcurrentHashMap<>();
	/** Worked out when first asked, which may be from more than one thread. */
	private volatile Makeup makeup;
	private MapColor mapColor;
	/** What is sent of {@link #cells}, once somebody needed it. */
	private byte[] squeezed;
	private volatile BlockState origin;

	/**
	 * What a block of these pixels behaves like.
	 *
	 * @param material air when it behaves like nothing in particular
	 * @param mostly whether at least half of it is there, which yes or no things like carrying redstone power need
	 * @param dug whether it is what is left of a real block, and not only things tiny players built
	 * @param itself whether at least half of that real block is left, without what was built into the holes
	 * @param share how much of the whole block is there, from 0 to 1
	 */
	private record Makeup(BlockState material, boolean mostly, boolean dug, boolean itself, float share) {
	}

	private PixelGrid(byte[] cells, List<Pixel> palette, boolean seeded) {
		this.cells = cells;
		this.palette = palette;
		this.seeded = seeded;
		int filled = 0;
		for (byte cell : cells) {
			if (cell != 0) {
				filled++;
			}
		}
		this.count = filled;
	}

	public static int index(int x, int y, int z) {
		return y << 8 | z << 4 | x;
	}

	/** Fills every pixel whose middle is inside the shape. Grass only grows on the topmost ones. */
	public static PixelGrid of(BlockState material, VoxelShape shape) {
		return of(material, shape, null);
	}

	/** The same for a block that stands somewhere, where the stones in earth and the flecks of ore are where it has them. */
	public static PixelGrid of(BlockState found, VoxelShape shape, @Nullable BlockPos pos) {
		return of(found, shape, pos, Pebbles.ALL_SIDES);
	}

	/** @param open the sides of the block that can be seen, one bit a direction */
	static PixelGrid of(BlockState found, VoxelShape shape, @Nullable BlockPos pos, int open) {
		// Ore that glows because it was touched would never stop once it is dug into.
		BlockState material = found.getBlock() instanceof RedStoneOreBlock ? found.setValue(RedStoneOreBlock.LIT, false) : found;
		Editor editor = EMPTY.edit();
		BlockState below = Pixels.below(material);
		int top = first(shape.max(Direction.Axis.Y)) - 1;
		shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
			for (int y = first(minY); y < first(maxY); y++) {
				for (int z = first(minZ); z < first(maxZ); z++) {
					for (int x = first(minX); x < first(maxX); x++) {
						editor.set(index(x, y, z), y == top ? material : below);
					}
				}
			}
		});
		if (pos != null && Pebbles.has(material) && Block.isShapeFullBlock(shape)) {
			Pebbles.scatter(material, pos, open).stream().forEach(index -> editor.set(index, Pebbles.STONE));
		}
		if (pos != null && Ores.has(material) && Block.isShapeFullBlock(shape)) {
			BitSet flecks = Ores.scatter(material, pos);
			BlockState rock = Ores.rock(material);
			for (int i = flecks.nextClearBit(0); i < VOLUME; i = flecks.nextClearBit(i + 1)) {
				editor.set(i, rock);
			}
		}
		return editor.build();
	}

	private static int first(double edge) {
		return Math.clamp((int) Math.round(edge * SIZE), 0, SIZE);
	}

	public Pixel pixel(int index) {
		return this.palette.get(this.cells[index] & 255);
	}

	public Pixel pixel(int x, int y, int z) {
		return this.pixel(index(x, y, z));
	}

	public BlockState get(int index) {
		return this.pixel(index).state();
	}

	public BlockState get(int x, int y, int z) {
		return this.get(index(x, y, z));
	}

	public boolean isFilled(int index) {
		return this.cells[index] != 0;
	}

	public boolean isFilled(int x, int y, int z) {
		return this.cells[index(x, y, z)] != 0;
	}

	public int count() {
		return this.count;
	}

	public int count(BlockState material) {
		return this.counts().getInt(material);
	}

	public Reference2IntMap<BlockState> counts() {
		int[] counts = new int[this.palette.size()];
		for (byte cell : this.cells) {
			counts[cell & 255]++;
		}
		Reference2IntMap<BlockState> result = new Reference2IntOpenHashMap<>();
		for (int i = 1; i < counts.length; i++) {
			if (counts[i] > 0) {
				result.mergeInt(this.palette.get(i).state(), counts[i], Integer::sum);
			}
		}
		return result;
	}

	/**
	 * The material there is most of, air when there are no pixels. Dirt with grass on top counts as grass, and rock with
	 * ore in it as ore.
	 */
	public BlockState mainMaterial() {
		BlockState main = Blocks.AIR.defaultBlockState();
		int most = 0;
		for (Reference2IntMap.Entry<BlockState> entry : this.counts().reference2IntEntrySet()) {
			if (entry.getIntValue() > most) {
				most = entry.getIntValue();
				main = entry.getKey();
			}
		}
		for (Pixel pixel : this.palette) {
			if (pixel.state() != main && (Pixels.below(pixel.state()) == main || !pixel.isBuilt() && Ores.rock(pixel.state()) == main)) {
				return pixel.state();
			}
		}
		return main;
	}

	/**
	 * What it blows up, burns, falls and the like as. A dug block stays what it was made of, however little is left of it.
	 * Little things built in empty space are only a block of something once they fill half of it.
	 */
	public BlockState material() {
		return this.makeup().material;
	}

	/** Whether at least half of the {@link #material} is there. */
	public boolean isMostlyThere() {
		return this.makeup().mostly;
	}

	/** The same, without what was built into the holes of a dug block. */
	public boolean isMostlyItself() {
		return this.makeup().dug ? this.makeup().itself : this.makeup().mostly;
	}

	/** Whether this is what is left of a block that falls, like sand. */
	public boolean falls() {
		return this.makeup().dug && this.material().getBlock() instanceof FallingBlock;
	}

	/** Whether there are little blocks in here that may fall on their own, see LittleFalling. */
	public boolean hasLoose() {
		return this.palette.stream().anyMatch(LittleFalling::isLoose);
	}

	/**
	 * Whether this is what is left of leaves, which wither without a log. Little leaves tiny players put down or grew
	 * live by the little rules instead.
	 */
	public boolean isDugLeaves() {
		return this.makeup().dug && this.material().getBlock() instanceof LeavesBlock;
	}

	/** Whether this is what is left of TNT, and enough of it to still go off. Little TNT goes off one by one instead. */
	public boolean isDugTnt() {
		return this.makeup().itself && this.material().getBlock() instanceof TntBlock;
	}

	/** Whether this is what is left of a lodestone, and enough of it for a compass to point at. */
	public boolean isDugLodestone() {
		return this.makeup().itself && this.material().is(Blocks.LODESTONE);
	}

	/** Whether at least half of the top is there to stand on. */
	public boolean hasTop() {
		int filled = 0;
		for (int i = index(0, SIZE - 1, 0); i < VOLUME; i++) {
			if (this.pixel(i).isWhole()) {
				filled++;
			}
		}
		return filled >= SIZE * SIZE / 2;
	}

	private Makeup makeup() {
		Makeup makeup = this.makeup;
		if (makeup == null) {
			this.makeup = makeup = this.findMakeup();
		}
		return makeup;
	}

	private Makeup findMakeup() {
		int[] counts = new int[this.palette.size()];
		for (byte cell : this.cells) {
			counts[cell & 255]++;
		}
		boolean dug = false;
		int whole = 0;
		int built = 0;
		for (int i = 1; i < counts.length; i++) {
			Pixel pixel = this.palette.get(i);
			dug |= counts[i] > 0 && !pixel.isBuilt();
			whole += pixel.isWhole() ? counts[i] : 0;
			built += pixel.isWhole() && pixel.isBuilt() ? counts[i] : 0;
		}
		if (!dug && whole < VOLUME / 2) {
			return new Makeup(Blocks.AIR.defaultBlockState(), false, false, false, (float) whole / VOLUME);
		}

		BlockState material = Blocks.AIR.defaultBlockState();
		int most = 0;
		for (int i = 1; i < counts.length; i++) {
			Pixel pixel = this.palette.get(i);
			if (counts[i] > most && (dug ? !pixel.isBuilt() : pixel.isWhole())) {
				most = counts[i];
				material = pixel.state();
			}
		}
		if (!dug) {
			return new Makeup(material, true, false, false, (float) whole / VOLUME);
		}
		// Dirt with grass on top is grass, and rock with ore in it ore. Flecks that only point the way to ore are not enough.
		for (Pixel pixel : this.palette) {
			if (!pixel.isBuilt() && !pixel.isAir() && pixel.state() != material
				&& (Pixels.below(pixel.state()) == material || !this.seeded && Ores.rock(pixel.state()) == material)) {
				material = pixel.state();
				break;
			}
		}
		int size = sizeOf(material);
		return new Makeup(material, whole >= size / 2, true, whole - built >= size / 2, Math.min(1.0F, (float) whole / size));
	}

	/**
	 * How much light the corners next to this get, from 0 to 1. A whole block makes them dark, and every pixel that is gone
	 * lets in a little more. All at once would be a jump in the shadows of everything around it.
	 */
	public float openness(BlockGetter level, BlockPos pos) {
		Makeup makeup = this.makeup();
		float whole = makeup.material.isAir() ? 0.2F : makeup.material.getShadeBrightness(level, pos);
		return 1.0F - (1.0F - whole) * makeup.share;
	}

	/**
	 * The block that the pixels nobody built are what is left of: the one with grass on top, the ore in its rock or the
	 * earth with stones in it. Air when there are none.
	 */
	public BlockState origin() {
		BlockState origin = this.origin;
		if (origin == null) {
			this.origin = origin = this.findOrigin();
		}
		return origin;
	}

	private BlockState findOrigin() {
		BlockState earth = null;
		for (Pixel pixel : this.palette) {
			if (pixel.isBuilt() || pixel.isAir()) {
				continue;
			}
			if (Pixels.below(pixel.state()) != pixel.state() || !this.seeded && Ores.has(pixel.state())) {
				return pixel.state();
			}
			if (Pebbles.has(pixel.state())) {
				earth = pixel.state();
			}
		}
		return earth != null ? earth : this.makeup().dug ? this.material() : Blocks.AIR.defaultBlockState();
	}

	/** Whether a pixel was in this block from the start, and is not a fleck that points to ore nearby. */
	public boolean isOriginal(Pixel pixel) {
		BlockState origin = this.origin();
		BlockState state = pixel.state();
		return !pixel.isBuilt() && !pixel.isAir() && (state == origin || state == Pixels.below(origin)
			|| state == Pebbles.STONE && Pebbles.has(origin) || state == Ores.rock(origin));
	}

	/** How many pixels a block of this has before anyone digs into it. */
	private static int sizeOf(BlockState material) {
		PixelGrid hollow = TinyShapes.pixels(material);
		if (hollow != null) {
			return hollow.count;
		}
		double volume = 0.0;
		for (AABB box : TinyShapes.normal(material).toAabbs()) {
			volume += box.getXsize() * box.getYsize() * box.getZsize();
		}
		return volume > 0.0 ? (int) Math.round(volume * VOLUME) : VOLUME;
	}

	/** Whether one side of the block is completely covered, so light and sight cannot pass through it. */
	public boolean isSideSolid(Direction side) {
		return this.isWholeSide(side, Pixel::hidesOthers);
	}

	/** Whether nobody dug or built anything on one side of this block. */
	public boolean isSideOriginal(Direction side) {
		return this.isWholeSide(side, this::isOriginal);
	}

	private boolean isWholeSide(Direction side, Predicate<Pixel> is) {
		int depth = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? SIZE - 1 : 0;
		for (int a = 0; a < SIZE; a++) {
			for (int b = 0; b < SIZE; b++) {
				Pixel pixel = switch (side.getAxis()) {
					case X -> this.pixel(depth, a, b);
					case Y -> this.pixel(a, depth, b);
					case Z -> this.pixel(a, b, depth);
				};
				if (!is.test(pixel)) {
					return false;
				}
			}
		}
		return true;
	}

	/** A few pixels of something bright give a little light, a lot of them give all of it. A little torch gives almost all of it. */
	public int light() {
		int light = 0;
		for (Pixel pixel : this.palette) {
			if (pixel.isBuilt()) {
				light = Math.max(light, Math.round(pixel.state().getLightEmission() * 0.8F));
			}
		}
		for (Reference2IntMap.Entry<BlockState> entry : this.counts().reference2IntEntrySet()) {
			int full = entry.getKey().getLightEmission();
			if (full > 0) {
				double share = Math.min(1.0, entry.getIntValue() / 64.0);
				light = Math.max(light, (int) Math.ceil(full * (0.4 + 0.6 * share)));
			}
		}
		return Math.min(light, 15);
	}

	/** What there is to look at. Water is looked through, as big water is. */
	public VoxelShape shape() {
		if (this.shape == null) {
			boolean wet = this.hasWater();
			if (this.count == 0) {
				this.shape = Shapes.empty();
			} else if (this.count == VOLUME && !wet) {
				this.shape = Shapes.block();
			} else {
				BitSetDiscreteVoxelShape filled = new BitSetDiscreteVoxelShape(SIZE, SIZE, SIZE);
				for (int i = 0; i < VOLUME; i++) {
					if (this.cells[i] != 0 && !(wet && TinyWater.isLiquid(this.pixel(i).state()))) {
						filled.fill(i & 15, i >> 8, i >> 4 & 15);
					}
				}
				this.shape = new PixelShape(this, filled);
			}
		}
		return this.shape;
	}

	/** What you bump into. Little stairs and fences have their own shape here, and little torches none at all. */
	public VoxelShape collision() {
		if (this.collision == null) {
			this.collision = this.palette.stream().allMatch(pixel -> pixel.isAir() || pixel.isWhole())
				? this.shape()
				: PixelShape.exact(i -> this.pixel(i).collision());
		}
		return this.collision;
	}

	/**
	 * What this one bumps into. Little scaffolding is like the big one: it holds up whoever is on top of it, and lets
	 * through everyone else and whoever sneaks.
	 */
	VoxelShape collision(BlockPos pos, CollisionContext context) {
		if (this.palette.stream().noneMatch(pixel -> pixel.state().getBlock() instanceof ScaffoldingBlock
			|| pixel.state().getBlock() instanceof PowderSnowBlock)) {
			return this.collision();
		}
		// Whether it sneaks, and then which edges between layers of pixels it is above.
		int stands = context.isDescending() ? 1 : 0;
		for (int edge = 0; edge <= SIZE; edge++) {
			if (context.isAbove(Shapes.block().move(0.0, (double) edge / SIZE - 1.0, 0.0), pos, true)) {
				stands |= 2 << edge;
			}
		}
		// Powder snow holds up leather boots, see PixelContact.
		stands |= PixelContact.footing(context) << SNOW;
		return this.scaffolded.computeIfAbsent(stands, this::collisionFor);
	}

	private VoxelShape collisionFor(int stands) {
		return PixelShape.exact(i -> {
			Pixel pixel = this.pixel(i);
			if (pixel.state().getBlock() instanceof PowderSnowBlock) {
				boolean above = (stands & 1) == 0 && (stands & 2 << (i >> 8) + 1) != 0;
				return PixelContact.snowShape(stands >> SNOW, above);
			}
			return pixel.state().getBlock() instanceof ScaffoldingBlock
				? pixel.state().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, asSeenFrom(i >> 8, stands))
				: pixel.collision();
		});
	}

	/** The same one as seen by a single pixel, in a layer of this block. */
	private static CollisionContext asSeenFrom(int layer, int stands) {
		return new CollisionContext() {
			@Override
			public boolean isDescending() {
				return (stands & 1) != 0;
			}

			@Override
			public boolean isAbove(VoxelShape shape, BlockPos pos, boolean canAscend) {
				int edge = Math.clamp(layer + Math.round(shape.max(Direction.Axis.Y)), 0, SIZE);
				return (stands & 2 << edge) != 0;
			}

			@Override
			public boolean isHoldingItem(Item item) {
				return false;
			}

			@Override
			public boolean alwaysCollideWithFluid() {
				return false;
			}

			@Override
			public boolean canStandOnFluid(FluidState above, FluidState fluid) {
				return false;
			}

			@Override
			public VoxelShape getCollisionShape(BlockState state, CollisionGetter level, BlockPos pos) {
				return state.getCollisionShape(level, pos, this);
			}
		};
	}

	/** Whether something in here works on its own, like redstone or a garden. */
	public boolean isLive() {
		return this.palette.stream().anyMatch(Working::isLive);
	}

	public boolean isWired() {
		return this.palette.stream().anyMatch(Working::isWiredPixel);
	}

	public boolean hasContainers() {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && LittleContainer.isOne(pixel.state()));
	}

	public boolean hasKeepsakes() {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && LittleKeepsakes.keeps(pixel.state()));
	}

	public boolean grows() {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && Working.grows(pixel.state()));
	}

	public boolean hasSensors() {
		return this.hasBuilt(state -> state.getBlock() instanceof SculkSensorBlock);
	}

	/** Drops of water, and wet things like a sea pickle that was put into one. */
	public boolean hasWater() {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && !pixel.state().getFluidState().isEmpty());
	}

	/** Whether there is nothing in here but little drops of water or lava, and flames. */
	public boolean isOnlyWater() {
		return this.count > 0 && this.palette.stream().allMatch(
			pixel -> pixel.isAir() || pixel.isBuilt() && (TinyWater.isLiquid(pixel.state()) || pixel.state().getBlock() instanceof BaseFireBlock)
		);
	}

	public boolean hasLava() {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && pixel.state().getFluidState().is(FluidTags.LAVA));
	}

	/** Little flames that spread and go out. Soul fire only sits there. */
	public boolean hasFire() {
		return this.palette.stream().anyMatch(pixel -> pixel.state().getBlock() instanceof FireBlock);
	}

	/** Whether a little block of this kind was built in here. */
	public boolean hasBuilt(Block block) {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && pixel.state().is(block));
	}

	/** The same for any little block that passes this. Cheap enough to ask every tick. */
	public boolean hasBuilt(Predicate<BlockState> kind) {
		return this.palette.stream().anyMatch(pixel -> pixel.isBuilt() && kind.test(pixel.state()));
	}

	/** Whether tiny players built something in here. */
	public boolean hasBuildings() {
		return this.palette.stream().anyMatch(Pixel::isBuilt);
	}

	/** The normal block this grid is identical to at this spot, or null when it has been changed. */
	public BlockState wholeBlock(BlockPos pos) {
		if (this.hasBuildings() || this.seeded) {
			return null;
		}
		// A block with holes in it is whole again when exactly those holes are left.
		for (BlockState material : this.counts().keySet()) {
			PixelGrid holes = TinyShapes.pixels(material);
			if (holes != null) {
				return this.isSameAs(holes) && Block.isShapeFullBlock(TinyShapes.normal(material)) ? material : null;
			}
		}
		if (this.count != VOLUME) {
			return null;
		}
		// Ore is only whole with every fleck back where it was, or flecks that were dug out could be made up with rock.
		for (Pixel pixel : this.palette) {
			if (Ores.has(pixel.state())) {
				return this.isSameAs(of(pixel.state(), Shapes.block(), pos)) ? pixel.state() : null;
			}
		}
		BlockState below = this.otherThanStone(0, index(0, SIZE - 1, 0) - 1);
		BlockState top = this.otherThanStone(VOLUME - 1, index(0, SIZE - 1, 0));
		if (below != top && below != Pixels.below(top)) {
			return null;
		}
		// The stones in earth are part of the block, so a block of earth with some of them taken out and put back is whole.
		boolean stony = Pebbles.has(top);
		for (int i = 0; i < VOLUME; i++) {
			BlockState expected = i >> 8 == SIZE - 1 ? top : below;
			BlockState state = this.get(i);
			if (state != expected && !(stony && state == Pebbles.STONE && expected == below)) {
				return null;
			}
		}
		return Block.isShapeFullBlock(top.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) ? top : null;
	}

	/** Without what tiny players built in here. */
	public PixelGrid natural() {
		if (!this.hasBuildings()) {
			return this;
		}
		Editor editor = this.edit();
		for (int i = 0; i < VOLUME; i++) {
			if (this.pixel(i).isBuilt()) {
				editor.set(i, Pixel.AIR);
			}
		}
		return editor.build();
	}

	/**
	 * The block that all of its own pixels are still there of, or null when some are missing. What tiny players built in
	 * the space around them does not count.
	 */
	@Nullable
	public BlockState untouched(BlockPos pos) {
		PixelGrid natural = this.natural();
		if (natural.count == 0) {
			return null;
		}
		BlockState whole = natural.wholeBlock(pos);
		if (whole != null) {
			return whole;
		}
		// Stairs, slabs and the like never fill the whole block.
		BlockState main = natural.mainMaterial();
		return natural.isSameAs(undug(main, pos)) ? main : null;
	}

	/** All pixels a block of this has at a spot before anyone digs into it. */
	static PixelGrid undug(BlockState material, BlockPos pos) {
		PixelGrid hollow = TinyShapes.pixels(material);
		return hollow != null ? hollow : of(material, TinyShapes.normal(material), pos);
	}

	/** The first pixel from one spot towards another that is not a stone in earth. */
	private BlockState otherThanStone(int first, int last) {
		int step = last >= first ? 1 : -1;
		for (int i = first; i != last + step; i += step) {
			if (this.get(i) != Pebbles.STONE) {
				return this.get(i);
			}
		}
		return this.get(first);
	}

	/** Whether nothing at all is different between the two. */
	boolean isCopyOf(PixelGrid other) {
		return this.seeded == other.seeded && this.isSameAs(other);
	}

	private boolean isSameAs(PixelGrid other) {
		for (int i = 0; i < VOLUME; i++) {
			if (this.pixel(i) != other.pixel(i)) {
				return false;
			}
		}
		return true;
	}

	/** What most of it looks like from above on a map, or nothing when less than a quarter of it is covered. */
	MapColor mapColor(BlockGetter level, BlockPos pos) {
		if (this.mapColor == null) {
			Map<MapColor, Integer> colors = new HashMap<>();
			int covered = 0;
			for (int column = 0; column < SIZE * SIZE; column++) {
				for (int y = SIZE - 1; y >= 0; y--) {
					MapColor color = this.get(column & 15, y, column >> 4).getMapColor(level, pos);
					if (color != MapColor.NONE) {
						colors.merge(color, 1, Integer::sum);
						covered++;
						break;
					}
				}
			}
			this.mapColor = covered * 4 < SIZE * SIZE ? MapColor.NONE
				: colors.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(MapColor.NONE);
		}
		return this.mapColor;
	}

	public Editor edit() {
		return new Editor(this);
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		ListTag materials = new ListTag();
		for (int i = 1; i < this.palette.size(); i++) {
			CompoundTag material = NbtUtils.writeBlockState(this.palette.get(i).state());
			material.putBoolean("built", this.palette.get(i).isBuilt());
			materials.add(material);
		}
		tag.put("materials", materials);
		tag.putByteArray(PIXELS, this.cells);
		tag.putBoolean(GRASS_ON_TOP, true);
		if (this.seeded) {
			tag.putBoolean(SEEDED, true);
		}
		return tag;
	}

	/**
	 * Makes a saved grid small enough to send. The game throws out everyone who comes near a chunk of more than eight
	 * megabytes, which a few layers of tiny building would be with a byte for every pixel.
	 */
	void squeeze(CompoundTag saved) {
		if (this.squeezed == null) {
			Deflater deflater = new Deflater(Deflater.BEST_SPEED);
			deflater.setInput(this.cells);
			deflater.finish();
			byte[] small = new byte[VOLUME];
			int length = deflater.deflate(small);
			this.squeezed = deflater.finished() ? Arrays.copyOf(small, length) : this.cells;
			deflater.end();
		}
		if (this.squeezed != this.cells) {
			saved.remove(PIXELS);
			saved.putByteArray(SQUEEZED, this.squeezed);
		}
	}

	private static byte[] unsqueeze(byte[] squeezed) {
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(squeezed);
			byte[] cells = new byte[VOLUME];
			return inflater.inflate(cells) == VOLUME ? cells : new byte[0];
		} catch (DataFormatException broken) {
			return new byte[0];
		} finally {
			inflater.end();
		}
	}

	public static PixelGrid load(CompoundTag tag, HolderGetter<Block> blocks) {
		byte[] cells = tag.contains(SQUEEZED) ? unsqueeze(tag.getByteArray(SQUEEZED).orElseGet(() -> new byte[0])) : tag.getByteArray(PIXELS).orElseGet(() -> new byte[0]);
		if (cells.length != VOLUME) {
			return EMPTY;
		}
		List<Pixel> palette = new ArrayList<>();
		palette.add(Pixel.AIR);
		ListTag materials = tag.getListOrEmpty("materials");
		for (int i = 0; i < materials.size(); i++) {
			CompoundTag material = materials.getCompoundOrEmpty(i);
			BlockState state = NbtUtils.readBlockState(blocks, material);
			palette.add(material.getBooleanOr("built", false) ? Pixel.built(state) : Pixel.natural(state));
		}

		// A material from a removed mod loads as air, so those pixels have to become empty.
		byte[] safe = cells.clone();
		for (int i = 0; i < VOLUME; i++) {
			int material = safe[i] & 255;
			if (material >= palette.size() || palette.get(material).isAir()) {
				safe[i] = 0;
			}
		}
		PixelGrid grid = new PixelGrid(safe, palette, tag.getBooleanOr(SEEDED, false));
		if (tag.contains(GRASS_ON_TOP)) {
			return grid;
		}
		Editor editor = grid.edit();
		for (int i = 0; i < index(0, SIZE - 1, 0); i++) {
			editor.set(i, Pixels.below(grid.get(i)));
		}
		return editor.build();
	}

	public static final class Editor {
		private final byte[] cells;
		private final List<Pixel> palette;
		private boolean seeded;

		private Editor(PixelGrid grid) {
			this.cells = grid.cells.clone();
			this.palette = new ArrayList<>(grid.palette);
			this.seeded = grid.seeded;
		}

		Editor seeded() {
			this.seeded = true;
			return this;
		}

		public boolean set(int index, BlockState material) {
			return this.set(index, Pixel.natural(material));
		}

		/** Returns false when the block already holds too many different materials. */
		public boolean set(int index, Pixel pixel) {
			if (pixel.isAir()) {
				this.cells[index] = 0;
				return true;
			}
			int slot = this.palette.indexOf(pixel);
			if (slot < 0) {
				if (this.palette.size() > MAX_MATERIALS) {
					return false;
				}
				slot = this.palette.size();
				this.palette.add(pixel);
			}
			this.cells[index] = (byte) slot;
			return true;
		}

		public PixelGrid build() {
			boolean[] used = new boolean[this.palette.size()];
			for (byte cell : this.cells) {
				used[cell & 255] = true;
			}
			used[0] = true;

			List<Pixel> kept = new ArrayList<>();
			byte[] moved = new byte[this.palette.size()];
			for (int i = 0; i < used.length; i++) {
				if (used[i]) {
					moved[i] = (byte) kept.size();
					kept.add(this.palette.get(i));
				}
			}
			byte[] packed = Arrays.copyOf(this.cells, VOLUME);
			for (int i = 0; i < VOLUME; i++) {
				packed[i] = moved[packed[i] & 255];
			}
			return new PixelGrid(packed, List.copyOf(kept), this.seeded);
		}
	}
}
