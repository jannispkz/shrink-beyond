package shrinkbeyond.client;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.pixel.Ores;
import shrinkbeyond.pixel.Pebbles;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLight;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.pixel.TinyWater;

/**
 * Draws the pixels of a block. The outside keeps the texture of the original block, so a block with one pixel missing
 * looks exactly like the real block with a hole in it. A pixel of a solid block that can be seen from more than there
 * has one colour on every side, the one it had outside. What tiny players build is drawn as whole little blocks.
 */
public class PixelModel implements BlockStateModel {
	private static final int SIZE = PixelGrid.SIZE;
	private static final float PIXEL = 1.0F / SIZE;
	/** Stays this far away from the next pixel of the texture, so its colour never shows as a thin line at the edge. */
	private static final float INSET = PIXEL / 256.0F;
	/** Faces reach over each other by this much, so no gaps show between small faces next to a big one. */
	private static final float OVERLAP = 0.0001F;
	/** Brightness of a corner by how many of its three neighbours are missing. */
	private static final float[] CORNER_SHADE = {0.5F, 0.7F, 0.85F, 1.0F};
	/** How dark it is inside a hollow block that does not glow, so its openings still look like holes. */
	public static final float HOLLOW_SHADE = 0.45F;
	private static final int NO_SHADE = 255;
	/** How high water stands that has no more water above it. */
	private static final int INSIDE = Direction.values().length;
	/** Faces deeper in the block that it had before anyone dug, like the steps of stairs. The game lights those as usual. */
	private static final int RECESSED = INSIDE + 1;
	/** How far each slice of the inside of a block is shifted along the texture, so that it does not repeat in stripes. */
	private static final int[] SHIFT = {0, 7, 11, 2, 13, 5, 9, 3, 14, 6, 1, 12, 8, 15, 4, 10};
	private static final Direction[] TOP_FIRST = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};
	/** Which texels to try, one after the other, in place of a stone. */
	private static final int[][] NEIGHBOURS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

	private final BlockStateModel original;

	public PixelModel(BlockStateModel original) {
		this.original = original;
	}

	/** The pixels of a block that has them: changed by tiny players, or hollow from the start. */
	@Nullable
	private static PixelGrid gridAt(BlockGetter level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			return pixels.grid();
		}
		BlockState state = level.getBlockState(pos);
		// A barrel with holes in it no longer hides all of what is next to it.
		if (state.canOcclude() && Block.isShapeFullBlock(state.getOcclusionShape()) && Shells.isChanged(level, pos, state)) {
			return Shells.pixels(level, pos, state);
		}
		return TinyShapes.isRoom(state) ? TinyShapes.pixels(state) : null;
	}

	/**
	 * The walls of the holes cut into a block, with their own light. Faces the block had before are left to its own model.
	 */
	static List<BakedQuad> insideOf(BlockAndTintGetter level, BlockPos pos, PixelGrid grid, PixelGrid original, ShellLight light) {
		return new Faces(level, pos, grid, original, light).quads(INSIDE);
	}

	/** Everything there is to see of these pixels on their own, by side and then what is on none. */
	static List<List<BakedQuad>> alone(BlockAndTintGetter nowhere, PixelGrid grid) {
		return alone(nowhere, grid, BlockPos.ZERO);
	}

	/** The same, but with the look they have at a place, where blocks like sand lie turned one way or another. */
	static List<List<BakedQuad>> alone(BlockAndTintGetter nowhere, PixelGrid grid, BlockPos pos) {
		Faces faces = new Faces(nowhere, pos, grid, null, null);
		List<List<BakedQuad>> all = new ArrayList<>();
		for (int i = 0; i <= RECESSED; i++) {
			List<BakedQuad> quads = new ArrayList<>(faces.quads(i));
			quads.sort(Comparator.comparingInt(Quads::order));
			all.add(quads);
		}
		return all;
	}

	@Override
	public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
		PixelGrid grid = gridAt(level, pos);
		if (grid == null || grid.count() == 0) {
			return;
		}
		ShellLight light = TinyShapes.isRoom(grid.origin()) ? RoomLight.on(level, pos, grid.origin()) : null;
		Faces faces = new Faces(level, pos.immutable(), grid, null, light);
		faces.closeUp = CloseUp.isNear(pos);
		parts.add(new Drawn(faces, this.particleMaterial(level, pos, state)));
	}

	/** Without a place in the world there are no pixels to draw. */
	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
	}

	@Override
	public Material.Baked particleMaterial() {
		return this.original.particleMaterial();
	}

	@Override
	public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		BlockState material = Pixels.mainMaterial(level, pos, level.getBlockState(pos));
		return material.getBlock() instanceof PixelBlock ? this.particleMaterial() : Models.of(material).particleMaterial();
	}

	@Override
	public int materialFlags() {
		return this.original.materialFlags();
	}

	/** All there is to draw of one block. */
	private record Drawn(Faces faces, Material.Baked particleMaterial) implements OwnPart {
		@Override
		public List<BakedQuad> getQuads(@Nullable Direction side) {
			if (side != null) {
				return this.faces.quads(side.ordinal());
			}
			List<BakedQuad> quads = new ArrayList<>(this.faces.quads(INSIDE));
			quads.addAll(this.faces.quads(RECESSED));
			return quads;
		}

		@Override
		public boolean useAmbientOcclusion() {
			return true;
		}

		@Override
		public int materialFlags() {
			return Models.flags(this);
		}

		@Override
		public void draw(Canvas canvas) {
			// Lamps in a block shine on what is inside. Its own sides are lit by what is around it, like those of any block.
			BlockState state = canvas.state();
			BlockState dark = state.getBlock() instanceof PixelBlock ? state.setValue(PixelBlock.LIGHT, 0) : state;
			// The many little walls of leaves close up are lit like the sides of the block.
			SmoothLight light = new SmoothLight(canvas, dark, !this.faces.foliage().isEmpty());
			for (int i = 0; i <= RECESSED; i++) {
				if (i != INSIDE) {
					light.draw(this.faces.quads(i));
				}
			}

			float[] shadow = TinyShapes.isRoom(this.faces.grid.origin()) ? null : light.inHoles(this.faces.openSides());
			QuadInstance corners = new QuadInstance();
			for (BakedQuad quad : this.faces.quads(INSIDE)) {
				canvas.lighter().prepareQuadFlat(canvas.level(), state, canvas.pos(), BlockModelLighter.CHECK_LIGHT, quad, corners);
				corners.setColor(-1);
				HoleLight.shineOn(quad, corners, canvas.level(), canvas.pos());
				InnerLight.dim(this.faces.inner, corners);
				if (shadow != null) {
					SmoothLight.darken(shadow, quad, corners);
				}
				Look.addTo(quad, corners);
				canvas.draw(quad, corners);
			}
		}
	}

	/** One texture on one side of a material. The texture position is a straight line over the side's width and height. */
	private record Layer(BakedQuad.MaterialInfo material, int color, float u, float v, float uRight, float vRight, float uUp, float vUp) {
		TextureAtlasSprite sprite() {
			return this.material.sprite();
		}
	}

	/**
	 * A face of the block as it was before anyone dug into it. What is left of it keeps its texture exactly where the game
	 * had it, or all of it would move a tiny bit with the first pixel.
	 *
	 * @param left where it starts, from 0 to 1 over the side of the block
	 * @param u the place on the texture at its bottom left corner, then how that changes to the right, and upwards
	 */
	private record Sheet(
		BakedQuad.MaterialInfo material, int color, float left, float bottom, float right, float top, float[] u, float[] v
	) {
		float u(float right, float up) {
			return at(this.u, right, up);
		}

		float v(float right, float up) {
			return at(this.v, right, up);
		}

		private float at(float[] values, float right, float up) {
			return values[0] + (right - this.left) / (this.right - this.left) * values[1] + (up - this.bottom) / (this.top - this.bottom) * values[2];
		}

		boolean covers(float right, float up) {
			return right > this.left && right < this.right && up > this.bottom && up < this.top;
		}

		/**
		 * Where the next pixel of the texture starts near the edge of a pixel of the block. Some packs pull textures in a bit,
		 * so that is not quite the same spot. Returns the edge itself when the pixels of the two do not go together.
		 */
		float seam(boolean across, float edge) {
			float middle = across ? (this.bottom + this.top) / 2 : (this.left + this.right) / 2;
			boolean alongU = Math.abs(this.u[across ? 1 : 2]) > Math.abs(this.v[across ? 1 : 2]);
			float from = this.texel(alongU, across ? edge : middle, across ? middle : edge);
			float change = (this.texel(alongU, across ? this.right : middle, across ? middle : this.top)
				- this.texel(alongU, across ? this.left : middle, across ? middle : this.bottom)) / (across ? this.right - this.left : this.top - this.bottom);
			float off = Math.round(from) - from;
			return Math.abs(Math.abs(change) - SIZE) > 0.5F || Math.abs(off) > 0.05F ? edge : edge + off / change;
		}

		/** How many sixteenths into the texture a spot is. */
		private float texel(boolean alongU, float right, float up) {
			TextureAtlasSprite sprite = this.material.sprite();
			return alongU
				? (this.u(right, up) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * SIZE
				: (this.v(right, up) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * SIZE;
		}
	}

	/** Works out everything there is to draw for one block. */
	private static final class Faces {
		private final BlockAndTintGetter level;
		private final BlockPos pos;
		private final PixelGrid grid;
		/** When set, only faces towards pixels that were taken out of this are drawn inside. */
		@Nullable
		private final PixelGrid original;
		/** Light of the faces inside, when the game has none for them. */
		@Nullable
		private final ShellLight light;
		/** That light at the four corners of every visible pixel, in the order the corners are drawn. */
		private final int[] lights = new int[SIZE * SIZE * 4];
		/** What the game does not know about the light in here. */
		@Nullable
		private PixelLight inner;
		private final Map<BlockState, List<Layer>[]> layers = new IdentityHashMap<>();
		/** The faces each material had before, for every depth on every side. */
		private final Map<BlockState, List<Sheet>[]> sheets = new IdentityHashMap<>();
		private final BlockState[] neighbours = new BlockState[27];
		private final PixelGrid[] neighbourGrids = new PixelGrid[27];
		private final Boolean[] covered = new Boolean[27];
		private final Boolean[] open = new Boolean[6];

		private final Map<BlockState, BlockStateModel> littleBlocks = new IdentityHashMap<>();
		private final RandomSource random = RandomSource.create();
		private final Pixel[] visible = new Pixel[SIZE * SIZE];
		private final int[] shade = new int[SIZE * SIZE];
		/** Which of the visible pixels show the sponge of a cake. */
		private final boolean[] dugCake = new boolean[SIZE * SIZE];
		/** Textures for the visible pixels that do not just show the bit of the block's texture lying over them. */
		@SuppressWarnings("unchecked")
		private final List<Layer>[] own = new List[SIZE * SIZE];
		/** The faces the visible pixels are still a part of, for those that were to be seen before. */
		@SuppressWarnings("unchecked")
		private final List<Sheet>[] before = new List[SIZE * SIZE];

		/** Whether somebody tiny is near, for whom leaves have depth. */
		private boolean closeUp;
		/** The places where those already have a face, one bit for each pixel in every layer on every side. */
		@Nullable
		private BitSet foliage;

		private Direction side;
		private int depth;
		/** Brightness of the face being drawn. */
		private float brightness = 1.0F;
		/** The light of what is being drawn itself. What is next to a lamp only gets what the game has for the block. */
		private int glow;

		/** The quads on each side of the block and then the ones inside. */
		@Nullable
		private List<List<BakedQuad>> quads;

		Faces(BlockAndTintGetter level, BlockPos pos, PixelGrid grid, @Nullable PixelGrid original, @Nullable ShellLight light) {
			this.level = level;
			this.pos = pos;
			this.grid = grid;
			this.original = original;
			this.light = light;
		}

		List<BakedQuad> quads(int index) {
			if (this.quads == null) {
				this.quads = new ArrayList<>();
				for (int i = 0; i <= RECESSED; i++) {
					this.quads.add(new ArrayList<>());
				}
				this.foliage = new BitSet();
				this.inner = this.original == null ? PixelLight.around(this.level, this.pos) : null;
				if (this.closeUp && this.original == null) {
					this.emitFoliage();
				}
				for (Direction direction : Direction.values()) {
					this.side = direction;
					for (int layer = 0; layer < SIZE; layer++) {
						this.depth = layer;
						if (this.findVisible()) {
							this.emitVisible();
						}
					}
				}
				if (this.grid.hasBuildings()) {
					for (int i = 0; i < PixelGrid.VOLUME; i++) {
						if (this.grid.pixel(i).isBuilt()) {
							this.emitLittle(this.grid.pixel(i), i & 15, i >> 8, i >> 4 & 15, null, NO_SHADE);
							FluidState fluid = this.grid.get(i).getFluidState();
							if (!fluid.isEmpty()) {
								this.emitLiquid(i & 15, i >> 8, i >> 4 & 15, fluid.is(FluidTags.LAVA) ? FluidTags.LAVA : FluidTags.WATER);
							}
						}
					}
				}
			}
			return this.quads.get(index);
		}

		/** Where leaves are drawn with their many little walls. */
		BitSet foliage() {
			this.quads(INSIDE);
			return this.foliage;
		}

		/** The sides of a dug block that are in the open, one bit a direction. None for what was built in empty space. */
		int openSides() {
			int open = 0;
			for (Direction side : Direction.values()) {
				if (!this.grid.origin().isAir() && this.isOpen(side)) {
					open |= 1 << side.ordinal();
				}
			}
			return open;
		}

		/** Leaves look like they did before they were dug into, without the pixels that are gone. */
		private void emitFoliage() {
			BlockState origin = this.grid.origin();
			if (origin.isAir() || !(Models.of(origin) instanceof CloseUp.Model model)) {
				return;
			}
			for (BakedQuad quad : model.walls(this.random(origin))) {
				int color = this.tint(origin, quad);
				List<BakedQuad> parts = new ArrayList<>();
				RoomModel.cut(quad, (x, y, z) -> !this.grid.isOriginal(this.grid.pixel(x, y, z)), true, parts);
				for (BakedQuad part : parts) {
					int[] corners = Quads.corners(part);
					for (int i = 0; i < 4; i++) {
						corners[i * Quads.CORNER + Quads.COLOR] = color;
					}
					this.add(RECESSED, Quads.of(corners, part.direction(), Quads.colored(part.materialInfo())));
					this.noteFoliage(corners, part.direction());
				}
			}
		}

		private void noteFoliage(int[] vertices, Direction side) {
			float deep = Sides.depth(side, Quads.at(vertices, 0, 0), Quads.at(vertices, 0, 1), Quads.at(vertices, 0, 2));
			if (!isBetweenPixels(deep)) {
				return;
			}
			float left = 1.0F;
			float bottom = 1.0F;
			float right = 0.0F;
			float top = 0.0F;
			for (int i = 0; i < 4; i++) {
				float across = Sides.right(side, Quads.at(vertices, i, 0), Quads.at(vertices, i, 2));
				float along = Sides.up(side, Quads.at(vertices, i, 1), Quads.at(vertices, i, 2));
				left = Math.min(left, across);
				right = Math.max(right, across);
				bottom = Math.min(bottom, along);
				top = Math.max(top, along);
			}
			for (int up = Math.round(bottom * SIZE); up < Math.round(top * SIZE); up++) {
				for (int across = Math.round(left * SIZE); across < Math.round(right * SIZE); across++) {
					this.foliage.set(spot(side, Math.round(deep * SIZE), across, up));
				}
			}
		}

		private static int spot(Direction side, int depth, int right, int up) {
			return ((side.ordinal() * SIZE + depth) * SIZE + up) * SIZE + right;
		}

		private boolean findVisible() {
			boolean any = false;
			for (int up = 0; up < SIZE; up++) {
				for (int right = 0; right < SIZE; right++) {
					int cell = up * SIZE + right;
					Pixel pixel = this.pixelAt(right, up, this.depth);
					this.visible[cell] = null;
					this.own[cell] = null;
					this.before[cell] = null;
					if (pixel.isAir() || this.foliage.get(spot(this.side, this.depth, right, up)) || this.original != null && this.depth > 0 && !this.wasThere(right, up, this.depth - 1)) {
						continue;
					}
					Pixel front = this.pixelAt(right, up, this.depth - 1);
					if (front == null ? !this.isCovered(right, up) && !this.joins(right, up, pixel) : !this.isHidden(pixel, front)) {
						this.visible[cell] = this.look(right, up, pixel);
						this.dugCake[cell] = this.isDugCake(right, up, pixel);
						this.before[cell] = this.dugCake[cell] ? null : this.sheetsAt(right, up, pixel);
						if (this.before[cell] != null) {
							// The game does not shade whole blocks by the pixels in front of them either.
							this.shade[cell] = NO_SHADE;
							any = true;
							continue;
						}
						this.shade[cell] = pixel.isWhole() ? this.shadeAt(right, up) : NO_SHADE;
						this.own[cell] = this.dugCake[cell] ? null : this.ownLayers(right, up, pixel, this.visible[cell]);
						this.findLight(right, up);
						any = true;
					}
				}
			}
			return any;
		}

		/** Smooth, like the game does it: each corner gets what the open pixels around it have on average. */
		private void findLight(int right, int up) {
			for (int corner = 0; corner < 4; corner++) {
				int across = corner < 2 ? -1 : 1;
				int along = corner == 0 || corner == 3 ? 1 : -1;
				int cell = (up * SIZE + right) * 4 + corner;
				this.lights[cell] = this.light == null || this.depth == 0 ? 0 : this.cornerLight(right, up, across, along);
				// The outside of a dug block is lit like that of the blocks next to it.
				if (this.inner != null && (this.depth > 0 || this.pixelAt(right, up, 0).isBuilt())) {
					this.lights[cell] = InnerLight.brighter(this.lights[cell], this.cornerInside(right, up, across, along));
				}
			}
		}

		private int cornerInside(int right, int up, int across, int along) {
			int lamps = 0;
			int sky = 0;
			int open = 0;
			boolean reached = false;
			for (int i = 0; i < 4; i++) {
				int r = right + (i & 1) * across;
				int u = up + (i >> 1) * along;
				int x = this.x(r, this.depth - 1);
				int y = this.y(u, this.depth - 1);
				int z = this.z(r, u, this.depth - 1);
				// No light gets around two walls to the pixel behind them.
				if (!this.inner.isOpen(x, y, z) || i == 3 && !reached) {
					continue;
				}
				reached |= i > 0;
				lamps += this.inner.lampsAt(x, y, z) * 16;
				sky += this.inner.skyAt(x, y, z) * 16;
				open++;
			}
			return open == 0 ? 0 : lamps / open | sky / open << 16;
		}

		/** The light on something that does not fill its pixel. */
		private int insideAt(int x, int y, int z) {
			return this.inner == null ? 0 : LightCoordsUtil.pack(this.inner.lampsAt(x, y, z), this.inner.skyAt(x, y, z));
		}

		private int cornerLight(int right, int up, int across, int along) {
			int block = 0;
			int sky = 0;
			int open = 0;
			for (int i = 0; i < 4; i++) {
				int r = right + (i & 1) * across;
				int u = up + (i >> 1) * along;
				// No light gets around two walls to the pixel behind them.
				if (!this.isOpenInFront(r, u) || i == 3 && !this.isOpenInFront(r, up) && !this.isOpenInFront(right, u)) {
					continue;
				}
				int packed = this.light.on(this.side, PixelGrid.index(this.x(r, this.depth - 1), this.y(u, this.depth - 1), this.z(r, u, this.depth - 1)));
				block += packed & 0xFFFF;
				sky += packed >>> 16;
				open++;
			}
			return open == 0 ? 0 : block / open | sky / open << 16;
		}

		/** Whether the spot in front of this one is empty and still part of the block. */
		private boolean isOpenInFront(int right, int up) {
			int x = this.x(right, this.depth - 1);
			int y = this.y(up, this.depth - 1);
			int z = this.z(right, up, this.depth - 1);
			return ((x | y | z) & ~15) == 0 && !this.grid.isFilled(x, y, z);
		}

		/** Whether this side of a piece of cake was inside the cake before. */
		private boolean isDugCake(int right, int up, Pixel pixel) {
			if (pixel.isBuilt() || !(pixel.state().getBlock() instanceof CakeBlock)) {
				return false;
			}
			Vec3 front = new Vec3(this.x(right, this.depth - 1) + 0.5, this.y(up, this.depth - 1) + 0.5, this.z(right, up, this.depth - 1) + 0.5).scale(PIXEL);
			return TinyShapes.normal(pixel.state()).bounds().contains(front);
		}

		private boolean wasThere(int right, int up, int depth) {
			return this.original.isFilled(this.x(right, depth), this.y(up, depth), this.z(right, up, depth));
		}

		private boolean isHidden(Pixel pixel, Pixel front) {
			return front.hidesOthers() || (pixel.isBuilt() ? pixel.state().skipRendering(front.state(), this.side) : front == pixel);
		}

		/** Whether the normal block in front hides everything behind it. */
		private boolean isCovered(int right, int up) {
			int front = this.neighbour(this.x(right, -1), this.y(up, -1), this.z(right, up, -1));
			if (this.covered[front] == null) {
				BlockState state = this.neighbours[front];
				VoxelShape shape = state.canOcclude() ? state.getOcclusionShape() : Shapes.empty();
				this.covered[front] = Block.isFaceFull(shape, this.side.getOpposite());
			}
			return this.covered[front];
		}

		/** Whether this and the normal block in front are one, like two blocks of glass. */
		private boolean joins(int right, int up, Pixel pixel) {
			return !pixel.isBuilt() && pixel.state().skipRendering(this.neighbours[this.neighbour(this.x(right, -1), this.y(up, -1), this.z(right, up, -1))], this.side);
		}

		/** The outside of dirt still shows a bit of the grass that grows right above it. */
		private Pixel look(int right, int up, Pixel pixel) {
			if (this.depth > 0 || this.side.getAxis().isVertical() || pixel.isBuilt()) {
				return pixel;
			}
			return this.fringe(this.x(right, 0), this.z(right, up, 0), pixel);
		}

		private Pixel fringe(int x, int z, Pixel pixel) {
			for (int y = SIZE - 1; y >= SIZE - 2; y--) {
				Pixel top = this.grid.pixel(x, y, z);
				if (!top.isAir()) {
					return !top.isBuilt() && Pixels.below(top.state()) == pixel.state() ? top : pixel;
				}
			}
			return pixel;
		}

		/** The pixel at a spot seen from the current side, or null when a normal block is there. */
		@Nullable
		private Pixel pixelAt(int right, int up, int depth) {
			int x = this.x(right, depth);
			int y = this.y(up, depth);
			int z = this.z(right, up, depth);
			if (((x | y | z) & ~15) == 0) {
				return this.grid.pixel(x, y, z);
			}
			int neighbour = this.neighbour(x, y, z);
			PixelGrid grid = this.neighbourGrids[neighbour];
			return grid == null ? null : grid.pixel(x & 15, y & 15, z & 15);
		}

		private int neighbour(int x, int y, int z) {
			int dx = x >> 4;
			int dy = y >> 4;
			int dz = z >> 4;
			int index = (dy + 1) * 9 + (dz + 1) * 3 + dx + 1;
			if (this.neighbours[index] == null) {
				BlockPos at = this.pos.offset(dx, dy, dz);
				this.neighbours[index] = this.level.getBlockState(at);
				this.neighbourGrids[index] = gridAt(this.level, at);
			}
			return index;
		}

		private int x(int right, int depth) {
			return switch (this.side) {
				case UP, DOWN, SOUTH -> right;
				case NORTH -> 15 - right;
				case EAST -> 15 - depth;
				case WEST -> depth;
			};
		}

		private int y(int up, int depth) {
			return switch (this.side) {
				case UP -> 15 - depth;
				case DOWN -> depth;
				default -> up;
			};
		}

		private int z(int right, int up, int depth) {
			return switch (this.side) {
				case UP -> 15 - up;
				case DOWN -> up;
				case EAST -> 15 - right;
				case WEST -> right;
				case SOUTH -> 15 - depth;
				case NORTH -> depth;
			};
		}

		/** How far to the right a point of the current side is. */
		private float right(float x, float z) {
			return Sides.right(this.side, x, z);
		}

		private float up(float y, float z) {
			return Sides.up(this.side, y, z);
		}

		/** Two bits per corner, in the order the corners are drawn. */
		private int shadeAt(int right, int up) {
			boolean left = this.casts(right - 1, up);
			boolean rightSide = this.casts(right + 1, up);
			boolean below = this.casts(right, up - 1);
			boolean above = this.casts(right, up + 1);
			return corner(left, above, this.casts(right - 1, up + 1))
				| corner(left, below, this.casts(right - 1, up - 1)) << 2
				| corner(rightSide, below, this.casts(right + 1, up - 1)) << 4
				| corner(rightSide, above, this.casts(right + 1, up + 1)) << 6;
		}

		private static int corner(boolean sideA, boolean sideB, boolean diagonal) {
			return sideA && sideB ? 0 : 3 - (sideA ? 1 : 0) - (sideB ? 1 : 0) - (diagonal ? 1 : 0);
		}

		/** Whether a spot in front of the current layer shades it. */
		private boolean casts(int right, int up) {
			Pixel pixel = this.pixelAt(right, up, this.depth - 1);
			if (pixel != null) {
				return pixel.hidesOthers();
			}
			// On the outside of the block the game already shades against normal blocks.
			return this.depth > 0
				&& this.neighbours[this.neighbour(this.x(right, this.depth - 1), this.y(up, this.depth - 1), this.z(right, up, this.depth - 1))]
					.isSolidRender();
		}

		/** Joins equal pixels into bigger rectangles, which keeps detailed blocks fast. */
		private void emitVisible() {
			for (int up = 0; up < SIZE; up++) {
				for (int right = 0; right < SIZE; right++) {
					int cell = up * SIZE + right;
					Pixel pixel = this.visible[cell];
					if (pixel == null) {
						continue;
					}

					int shade = this.shade[cell];
					boolean dug = this.dugCake[cell];
					if (pixel.isBuilt()) {
						this.emitLittle(pixel, this.x(right, this.depth), this.y(up, this.depth), this.z(right, up, this.depth), this.side, shade);
						continue;
					}
					if (this.before[cell] != null) {
						this.emitBefore(right, up);
						continue;
					}
					int width = 1;
					int height = 1;
					if (this.own[cell] == null && shade == (shade & 3) * 0b01010101 && this.isEvenlyLit(cell, cell)) {
						while (right + width < SIZE && this.matches(cell + width, cell, pixel, shade, dug)) {
							width++;
						}
						while (up + height < SIZE && this.rowMatches(cell + height * SIZE, width, cell, pixel, shade, dug)) {
							height++;
						}
					}
					for (int y = 0; y < height; y++) {
						for (int x = 0; x < width; x++) {
							this.visible[cell + y * SIZE + x] = null;
						}
					}
					BlockState material = pixel.state();
					this.brightness = 1.0F;
					this.glow = LightCoordsUtil.pack(material.getLightEmission(), 0);
					if (this.depth > 0 && TinyShapes.isRoom(material)) {
						this.brightness = material.getLightEmission() > 0 ? 1.0F : HOLLOW_SHADE;
						material = TinyShapes.lining(material);
					}
					List<Layer> layers = dug ? List.of(this.sponge()) : this.own[cell] != null ? this.own[cell] : this.layersOf(material);
					this.emit(layers, shade, cell, right * PIXEL, up * PIXEL, (right + width) * PIXEL, (up + height) * PIXEL);
				}
			}
		}

		/** The faces that a visible pixel still shows a part of, or null when it was not to be seen or is not from this block. */
		@Nullable
		private List<Sheet> sheetsAt(int right, int up, Pixel pixel) {
			if (this.original != null || !this.grid.isOriginal(pixel) || this.depth > 0 && TinyShapes.isRoom(pixel.state())) {
				return null;
			}
			List<Sheet> there = this.sheetsOf(this.coat(this.x(right, this.depth), this.z(right, up, this.depth)));
			float across = (right + 0.5F) * PIXEL;
			float along = (up + 0.5F) * PIXEL;
			if (there.stream().allMatch(sheet -> sheet.covers(across, along))) {
				return there.isEmpty() ? null : there;
			}
			List<Sheet> here = there.stream().filter(sheet -> sheet.covers(across, along)).toList();
			return here.isEmpty() ? null : here;
		}

		/** What the outside of the block looks like at a spot: once the grass on top is dug away, there is none on the side. */
		private BlockState coat(int x, int z) {
			BlockState origin = this.grid.origin();
			return this.side.getAxis().isVertical() || this.grid.get(x, SIZE - 1, z) == origin ? origin : Pixels.below(origin);
		}

		/** All faces the current side of a whole block has at the current depth. */
		@SuppressWarnings("unchecked")
		private List<Sheet> sheetsOf(BlockState material) {
			List<Sheet>[] sides = this.sheets.computeIfAbsent(material, key -> new List[6 * SIZE]);
			int first = this.side.ordinal() * SIZE;
			if (sides[first] == null) {
				for (int i = 0; i < SIZE; i++) {
					sides[first + i] = new ArrayList<>();
				}
				this.findSheets(material, sides, first);
			}
			return sides[first + this.depth];
		}

		private void findSheets(BlockState material, List<Sheet>[] sides, int first) {
			for (BakedQuad quad : this.facesOf(material)) {
				int[] corners = Quads.corners(quad);
				float deep = Sides.depth(this.side, Quads.at(corners, 0, 0), Quads.at(corners, 0, 1), Quads.at(corners, 0, 2)) * SIZE;
				int depth = Math.round(deep);
				Sheet sheet = depth < 0 || depth >= SIZE || Math.abs(deep - depth) > 0.01F ? null : this.sheet(quad, corners, this.tint(material, quad), depth);
				if (sheet != null) {
					sides[first + depth].add(sheet);
				}
			}
		}

		/** The faces of a block that look the way of the current side. */
		private List<BakedQuad> facesOf(BlockState material) {
			List<BlockStateModelPart> parts = Models.parts(Models.of(material), this.random(material));
			List<BakedQuad> faces = new ArrayList<>(Models.quads(parts, this.side));
			faces.addAll(Models.quads(parts, null));
			faces.removeIf(quad -> quad.direction() != this.side);
			faces.sort(Comparator.comparingInt(Quads::order));
			return faces;
		}

		/** Null for a face that is at an angle, or that does not start and end between two pixels. */
		@Nullable
		private Sheet sheet(BakedQuad quad, int[] data, int color, int depth) {
			float left = 1.0F;
			float bottom = 1.0F;
			float right = 0.0F;
			float top = 0.0F;
			for (int i = 0; i < 4; i++) {
				float x = Quads.at(data, i, 0);
				float y = Quads.at(data, i, 1);
				float z = Quads.at(data, i, 2);
				if (Math.abs(Sides.depth(this.side, x, y, z) * SIZE - depth) > 0.01F) {
					return null;
				}
				left = Math.min(left, this.right(x, z));
				right = Math.max(right, this.right(x, z));
				bottom = Math.min(bottom, this.up(y, z));
				top = Math.max(top, this.up(y, z));
			}
			if (!isBetweenPixels(left) || !isBetweenPixels(bottom) || !isBetweenPixels(right) || !isBetweenPixels(top) || right <= left || top <= bottom) {
				return null;
			}
			float[][] corners = new float[4][];
			for (int i = 0; i < 4; i++) {
				float across = (this.right(Quads.at(data, i, 0), Quads.at(data, i, 2)) - left) / (right - left);
				float along = (this.up(Quads.at(data, i, 1), Quads.at(data, i, 2)) - bottom) / (top - bottom);
				if (Math.abs(across - Math.round(across)) > 0.01F || Math.abs(along - Math.round(along)) > 0.01F) {
					return null;
				}
				corners[Math.round(along) * 2 + Math.round(across)] = new float[] {Quads.at(data, i, 4), Quads.at(data, i, 5)};
			}
			if (corners[0] == null || corners[1] == null || corners[2] == null) {
				return null;
			}
			return new Sheet(
				Quads.colored(quad.materialInfo()), color, left, bottom, right, top,
				new float[] {corners[0][0], corners[1][0] - corners[0][0], corners[2][0] - corners[0][0]},
				new float[] {corners[0][1], corners[1][1] - corners[0][1], corners[2][1] - corners[0][1]}
			);
		}

		private static boolean isBetweenPixels(float at) {
			return Math.abs(at * SIZE - Math.round(at * SIZE)) < 0.02F;
		}

		/** Whether the pixel at one spot goes on into the one at another without anything to be seen between them. */
		private boolean goesOn(int right, int up, int cell) {
			return right >= 0 && up >= 0 && right < SIZE && up < SIZE && this.before[cell] != null && this.before[cell].equals(this.before[up * SIZE + right]);
		}

		/** Draws as much as possible in one go of what is left of the faces the block had before. */
		private void emitBefore(int right, int up) {
			int cell = up * SIZE + right;
			boolean below = this.goesOn(right, up - 1, cell);
			boolean before = this.goesOn(right - 1, up, cell);
			boolean above = this.goesOn(right, up + 1, cell);
			int end = right + 1;
			while (this.goesOn(end, up, cell) && this.visible[up * SIZE + end] != null
				&& this.goesOn(end, up - 1, cell) == below && this.goesOn(end, up + 1, cell) == above) {
				end++;
			}
			boolean after = this.goesOn(end, up, cell);
			int top = up + 1;
			while (above) {
				boolean next = this.goesOn(right, top + 1, cell);
				boolean fits = this.goesOn(right - 1, top, cell) == before && this.goesOn(end, top, cell) == after;
				for (int x = right; x < end && fits; x++) {
					fits = this.goesOn(x, top, cell) && this.visible[top * SIZE + x] != null && this.goesOn(x, top + 1, cell) == next;
				}
				if (!fits) {
					break;
				}
				above = next;
				top++;
			}
			for (int y = up; y < top; y++) {
				for (int x = right; x < end; x++) {
					this.visible[y * SIZE + x] = null;
				}
			}
			for (Sheet sheet : this.before[cell]) {
				for (float[] column : pieces(sheet, true, right * PIXEL, end * PIXEL, before, after)) {
					for (float[] row : pieces(sheet, false, up * PIXEL, top * PIXEL, below, above)) {
						this.emit(sheet, column, row);
					}
				}
			}
		}

		/**
		 * Where to cut a part of a face along one direction. Each piece has its start and end, and then where on the face its
		 * texture starts and ends. At a hole the texture of the next pixel may already have begun, which would show as a thin
		 * line, so there the last bit of this pixel goes on instead.
		 */
		private static List<float[]> pieces(Sheet sheet, boolean across, float from, float to, boolean goesOnBefore, boolean goesOnAfter) {
			float low = across ? sheet.left : sheet.bottom;
			float high = across ? sheet.right : sheet.top;
			float start = Math.max(0.0F, from - OVERLAP);
			float end = Math.min(1.0F, to + OVERLAP);
			float first = goesOnBefore ? start : Math.max(start, sheet.seam(across, from));
			float last = goesOnAfter ? end : Math.min(end, sheet.seam(across, to));
			List<float[]> pieces = new ArrayList<>(3);
			if (first > start) {
				float shown = Math.min(first + INSET, to);
				pieces.add(new float[] {start, first, shown, shown});
			}
			pieces.add(new float[] {first, last, Math.max(low, first), Math.min(high, last)});
			if (last < end) {
				float shown = Math.max(last - INSET, from);
				pieces.add(new float[] {last, end, shown, shown});
			}
			return pieces;
		}

		private void emit(Sheet sheet, float[] column, float[] row) {
			int[] corners = new int[4 * Quads.CORNER];
			float depth = this.depth * PIXEL;
			for (int i = 0; i < 4; i++) {
				int x = i < 2 ? 0 : 1;
				int y = i == 0 || i == 3 ? 1 : 0;
				Quads.set(corners, i, 0, Sides.x(this.side, column[x], depth));
				Quads.set(corners, i, 1, Sides.y(this.side, row[y], depth));
				Quads.set(corners, i, 2, Sides.z(this.side, column[x], row[y], depth));
				Quads.set(corners, i, Quads.U, sheet.u(column[2 + x], row[2 + y]));
				Quads.set(corners, i, Quads.V, sheet.v(column[2 + x], row[2 + y]));
				corners[i * Quads.CORNER + Quads.COLOR] = sheet.color;
			}
			this.add(
				this.depth == 0 ? this.side.ordinal() : RECESSED,
				Quads.of(corners, this.side, sheet.material, false, new Look.Whole(sheet.left, sheet.bottom, sheet.right, sheet.top))
			);
		}

		private boolean matches(int cell, int first, Pixel pixel, int shade, boolean dug) {
			return this.visible[cell] == pixel && this.before[cell] == null && this.own[cell] == null && this.shade[cell] == shade && this.dugCake[cell] == dug && this.isEvenlyLit(cell, first);
		}

		/**
		 * What a pixel shows when that is not just the texture lying over it. A pixel next to a hole is a little cube of
		 * its own, with the same colour on every side: the one it has on the outside of the block, or for one from deeper
		 * inside, one picked from the texture of the block.
		 */
		@Nullable
		private List<Layer> ownLayers(int right, int up, Pixel pixel, Pixel look) {
			if (pixel.isBuilt() || TinyShapes.isRoom(pixel.state())) {
				return null;
			}
			int x = this.x(right, this.depth);
			int y = this.y(up, this.depth);
			int z = this.z(right, up, this.depth);
			boolean leaf = !this.foliage.isEmpty() && this.depth > 0 && this.grid.isOriginal(pixel) && this.outsideOf(x, y, z, pixel) != null;
			if (!leaf && !isSolidCube(pixel.state()) || this.depth == 0 && !this.bordersHole(x, y, z)) {
				return this.showsOtherStuff(look.state(), right, up) ? flat(this.layersOf(look.state()), right, up, right, up, false) : null;
			}

			Direction seen = this.side;
			Direction face = this.outsideOf(x, y, z, pixel);
			if (face != null) {
				this.side = face;
				int across = this.columnOf(x, z);
				int high = this.rowOf(y, z);
				BlockState material = this.grid.isOriginal(pixel) ? this.coat(x, z) : face.getAxis().isHorizontal() ? this.fringe(x, z, pixel).state() : pixel.state();
				// What is stone stays a stone, also where the block only shows the earth next to it.
				boolean honest = this.showsItself(material, across, high, pixel.state());
				List<Layer> layers = this.layersOf(honest ? material : pixel.state());
				// Where that is just what lies over it anyway, it can be joined with the pixels around it.
				boolean lying = face == seen && material == look.state() && !this.showsOtherStuff(material, across, high);
				this.side = seen;
				return lying ? null : flat(layers, across, high, right, up, honest);
			}

			BlockState material = pixel.state();
			boolean along = material.hasProperty(BlockStateProperties.AXIS);
			this.side = along
				? Direction.fromAxisAndDirection(material.getValue(BlockStateProperties.AXIS), Direction.AxisDirection.POSITIVE)
				: material.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
					? material.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite() : Direction.NORTH;
			int across = this.columnOf(x, z);
			// A log is the same all the way along. Everything else has rows, which stay rows.
			if (!along) {
				across = (across + SHIFT[this.side.getAxis() == Direction.Axis.X ? x : z]) % SIZE;
			}
			List<Layer> flat = flat(this.layersOf(material), across, this.rowOf(y, z), right, up, false);
			this.side = seen;
			return flat;
		}

		/** Where a pixel of the block is on the current side. */
		private int columnOf(int x, int z) {
			return Math.min(SIZE - 1, (int) (this.right((x + 0.5F) * PIXEL, (z + 0.5F) * PIXEL) * SIZE));
		}

		private int rowOf(int y, int z) {
			return Math.min(SIZE - 1, (int) (this.up((y + 0.5F) * PIXEL, (z + 0.5F) * PIXEL) * SIZE));
		}

		private static boolean isSolidCube(BlockState state) {
			return state.canOcclude() && TinyShapes.pixels(state) == null
				&& Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
		}

		/**
		 * The side of the block a pixel takes its colour from, or null for one inside. At an edge that is a side that shows
		 * what the pixel is, then one that was in the open before anyone dug, and then the top before the others.
		 */
		@Nullable
		private Direction outsideOf(int x, int y, int z, Pixel pixel) {
			Direction seen = this.side;
			Direction best = null;
			int most = -1;
			for (Direction side : TOP_FIRST) {
				int at = side.getAxis().choose(x, y, z);
				if (at != (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? SIZE - 1 : 0)) {
					continue;
				}
				this.side = side;
				boolean honest = !this.grid.isOriginal(pixel) || this.showsItself(this.coat(x, z), this.columnOf(x, z), this.rowOf(y, z), pixel.state());
				int good = (honest ? 2 : 0) + (this.isOpen(side) ? 1 : 0);
				if (good > most) {
					best = side;
					most = good;
				}
			}
			this.side = seen;
			return best;
		}

		private boolean isOpen(Direction side) {
			if (this.open[side.ordinal()] == null) {
				this.open[side.ordinal()] = Pixels.isOpen(this.level, this.pos.relative(side), side.getOpposite());
			}
			return this.open[side.ordinal()];
		}

		/** Whether the texture of a block shows a pixel as what it is: stones in earth as stone, and the flecks in ore as ore. */
		private boolean showsItself(BlockState material, int right, int up, BlockState pixel) {
			for (Layer layer : this.layersOf(material)) {
				int texel = texel(layer, right, up);
				Identifier name = layer.sprite().contents().name();
				if (Pebbles.isPebbly(name) && isStone(layer.sprite(), texel) != (pixel == Pebbles.STONE) || Ores.has(material) && Ores.isRock(name, texel) == Ores.has(pixel)) {
					return false;
				}
			}
			return true;
		}

		/**
		 * Whether a pixel next to this one in the same block has been taken out. The empty space of the block next door is
		 * just outside, like the air around any block, even when something little was built in it.
		 */
		private boolean bordersHole(int x, int y, int z) {
			for (Direction direction : Direction.values()) {
				int nextX = x + direction.getStepX();
				int nextY = y + direction.getStepY();
				int nextZ = z + direction.getStepZ();
				if (((nextX | nextY | nextZ) & ~15) == 0 && !this.grid.isFilled(nextX, nextY, nextZ)) {
					return true;
				}
			}
			return false;
		}

		/**
		 * Earth has stones in its texture and ore has rock around it, and those are pixels of their own. A pixel that
		 * comes out on one of them would look like something it is not.
		 */
		private boolean showsOtherStuff(BlockState material, int right, int up) {
			for (Layer layer : this.layersOf(material)) {
				int texel = texel(layer, right, up);
				if (isStone(layer.sprite(), texel) || Ores.isRock(layer.sprite().contents().name(), texel)) {
					return true;
				}
			}
			return false;
		}

		private static boolean isStone(TextureAtlasSprite sprite, int texel) {
			Identifier name = sprite.contents().name();
			return Pebbles.isPebbly(name) && Pebbles.isPebble(name, texel & 15, texel >> 4);
		}

		/**
		 * One texel of each layer spread over the face of a pixel, so the fine grain that tiny players see in every texel
		 * is there too. Where the texel is a stone, the plain earth next to it is taken instead, and where it is the rock of
		 * ore, the nearest fleck of ore.
		 *
		 * @param across the column of the texel to take, counted like the pixels of a side
		 * @param right the column of the pixel it goes on
		 * @param exact whether to take that texel as it is
		 */
		private static List<Layer> flat(List<Layer> layers, int across, int high, int right, int up, boolean exact) {
			List<Layer> flat = new ArrayList<>(layers.size());
			for (Layer layer : layers) {
				TextureAtlasSprite sprite = layer.sprite();
				int texel = texel(layer, across, high);
				if (!exact && Ores.isRock(sprite.contents().name(), texel)) {
					texel = Ores.nearestFleck(sprite.contents().name(), texel);
				}
				if (!exact && isStone(sprite, texel)) {
					for (int i = 0; i < NEIGHBOURS.length; i++) {
						int[] step = NEIGHBOURS[(i + across + high) % NEIGHBOURS.length];
						int next = Math.floorMod((texel >> 4) + step[1], SIZE) << 4 | Math.floorMod((texel & 15) + step[0], SIZE);
						if (!isStone(sprite, next)) {
							texel = next;
							break;
						}
					}
				}
				float width = (sprite.getU1() - sprite.getU0()) / SIZE;
				float height = (sprite.getV1() - sprite.getV0()) / SIZE;
				// A layer says where its texture would be at the corner of the whole side, so this one starts further off.
				float u = sprite.getU0() + ((texel & 15) - right) * width;
				float v = sprite.getV0() + ((texel >> 4) + 1 + up) * height;
				flat.add(new Layer(layer.material, layer.color, u, v, width * SIZE, 0.0F, 0.0F, -height * SIZE));
			}
			return flat;
		}

		/** Which sixteenth of its texture a layer shows in the middle of a pixel: the column, and the row times sixteen. */
		private static int texel(Layer layer, int right, int up) {
			TextureAtlasSprite sprite = layer.sprite();
			float across = (right + 0.5F) * PIXEL;
			float high = (up + 0.5F) * PIXEL;
			float u = layer.u + across * layer.uRight + high * layer.uUp;
			float v = layer.v + across * layer.vRight + high * layer.vUp;
			int column = Math.clamp((int) Math.floor((u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * SIZE), 0, SIZE - 1);
			int row = Math.clamp((int) Math.floor((v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * SIZE), 0, SIZE - 1);
			return row << 4 | column;
		}

		/** Whether all corners of a pixel have the light the first corner of another has. */
		private boolean isEvenlyLit(int cell, int like) {
			int light = this.lights[like * 4];
			return this.lights[cell * 4] == light && this.lights[cell * 4 + 1] == light
				&& this.lights[cell * 4 + 2] == light && this.lights[cell * 4 + 3] == light;
		}

		private boolean rowMatches(int start, int width, int first, Pixel pixel, int shade, boolean dug) {
			for (int i = 0; i < width; i++) {
				if (!this.matches(start + i, first, pixel, shade, dug)) {
					return false;
				}
			}
			return true;
		}

		/** Draws one side of a whole block at the size of a pixel, or everything that is on no side when there is none given. */
		private void emitLittle(Pixel pixel, int x, int y, int z, @Nullable Direction side, int shade) {
			BlockState state = pixel.state();
			int glow = InnerLight.brighter(LightCoordsUtil.pack(state.getLightEmission(), 0), this.insideAt(x, y, z));
			int cell = side == null || !pixel.isWhole() ? -1 : this.rowOf(y, z) * SIZE + this.columnOf(x, z);
			BlockStateModel model = this.littleBlocks.computeIfAbsent(state, key -> {
				BlockStateModel turf = TurfModels.of(key.getBlock());
				return turf != null ? turf : Models.of(key);
			});
			this.random.setSeed(state.getSeed(new BlockPos(this.pos.getX() * SIZE + x, this.pos.getY() * SIZE + y, this.pos.getZ() * SIZE + z)));
			for (BakedQuad quad : Models.quads(Models.parts(model, this.random), side)) {
				int[] corners = Quads.corners(quad);
				int color = this.tint(state, quad);
				for (int i = 0; i < 4; i++) {
					float cornerX = Quads.at(corners, i, 0);
					float cornerY = Quads.at(corners, i, 1);
					float cornerZ = Quads.at(corners, i, 2);
					int corner = side == null ? 0 : this.cornerAt(this.right(cornerX, cornerZ), this.up(cornerY, cornerZ));
					Quads.set(corners, i, 0, (x + cornerX) * PIXEL);
					Quads.set(corners, i, 1, (y + cornerY) * PIXEL);
					Quads.set(corners, i, 2, (z + cornerZ) * PIXEL);
					corners[i * Quads.CORNER + Quads.COLOR] = shaded(color, shade >> corner * 2, 1.0F);
					corners[i * Quads.CORNER + Quads.LIGHT] = InnerLight.brighter(
						corners[i * Quads.CORNER + Quads.LIGHT], cell < 0 ? glow : InnerLight.brighter(glow, this.lights[cell * 4 + corner])
					);
				}
				this.add(side != null && this.depth == 0 ? side.ordinal() : INSIDE, Quads.of(corners, quad.direction(), Quads.colored(quad.materialInfo())));
			}
		}

		/**
		 * Water and lava have no model, so they are drawn here, sloping from where they come to where they go like in the
		 * world. Lava is solid and glows.
		 */
		private void emitLiquid(int x, int y, int z, TagKey<Fluid> liquid) {
			boolean lava = liquid == FluidTags.LAVA;
			FluidModel look = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get((lava ? Fluids.LAVA : Fluids.WATER).defaultFluidState());
			TextureAtlasSprite sprite = look.stillMaterial().sprite();
			// Lava is as bright on every side.
			BakedQuad.MaterialInfo material = BakedQuad.MaterialInfo.of(
				look.stillMaterial(), lava ? Transparency.NONE : Transparency.TRANSLUCENT, -1, lava ? Direction.UP : null, 0
			);
			int color = lava ? -1 : 0xFF000000 | BiomeColors.getAverageWaterColor(this.level, this.pos);
			float own = this.liquidHeight(x, y, z, liquid);
			float north = this.liquidHeight(x, y, z - 1, liquid);
			float south = this.liquidHeight(x, y, z + 1, liquid);
			float west = this.liquidHeight(x - 1, y, z, liquid);
			float east = this.liquidHeight(x + 1, y, z, liquid);
			// By west or east, then north or south.
			float[][] top = {
				{this.cornerHeight(own, north, west, x - 1, y, z - 1, liquid), this.cornerHeight(own, south, west, x - 1, y, z + 1, liquid)},
				{this.cornerHeight(own, north, east, x + 1, y, z - 1, liquid), this.cornerHeight(own, south, east, x + 1, y, z + 1, liquid)}
			};
			// In a wet little block each side stays just behind that block's own side, or the two would flicker.
			float inset = TinyWater.isLiquid(this.grid.get(x, y, z)) ? 0.0F : 0.02F;
			for (Direction face : Direction.values()) {
				int nextX = x + face.getStepX();
				int nextY = y + face.getStepY();
				int nextZ = z + face.getStepZ();
				boolean inBlock = ((nextX | nextY | nextZ) & ~15) == 0;
				if (this.isLiquid(nextX, nextY, nextZ, liquid) || inBlock && face != Direction.UP && this.grid.pixel(nextX, nextY, nextZ).hidesOthers()) {
					continue;
				}
				int[] corners = new int[4 * Quads.CORNER];
				for (int i = 0; i < 4; i++) {
					FaceInfo.VertexInfo corner = FaceInfo.fromFacing(face).getVertexInfo(i);
					int east01 = corner.xFace() == FaceInfo.Extent.MAX_X ? 1 : 0;
					int south01 = corner.zFace() == FaceInfo.Extent.MAX_Z ? 1 : 0;
					float up = corner.yFace() == FaceInfo.Extent.MAX_Y ? top[east01][south01] : 0.0F;
					Quads.set(corners, i, 0, (x + east01 - face.getStepX() * inset) * PIXEL);
					// A surface below the top of the pixel meets nothing, and has to stay level with the water around it.
					Quads.set(corners, i, 1, (y + up - (face == Direction.UP && up < 1.0F ? 0.0F : face.getStepY() * inset)) * PIXEL);
					Quads.set(corners, i, 2, (z + south01 - face.getStepZ() * inset) * PIXEL);
					Quads.set(corners, i, Quads.U, i < 2 ? sprite.getU0() : sprite.getU1());
					Quads.set(corners, i, Quads.V, i == 1 || i == 2 ? sprite.getV1() : sprite.getV0());
					corners[i * Quads.CORNER + Quads.COLOR] = color;
					corners[i * Quads.CORNER + Quads.LIGHT] = lava ? LightCoordsUtil.FULL_BRIGHT : this.insideAt(x, y, z);
				}
				this.add(INSIDE, Quads.of(corners, face, material));
			}
		}

		/** How high water or lava stands in a pixel: 0 where it could still run, and -1 where something is in the way. */
		private float liquidHeight(int x, int y, int z, TagKey<Fluid> liquid) {
			BlockState state = this.stateAt(x, y, z);
			if (state.getFluidState().is(liquid)) {
				return this.isLiquid(x, y + 1, z, liquid) ? 1.0F : state.getFluidState().getOwnHeight();
			}
			return state.isSolid() ? -1.0F : 0.0F;
		}

		/** The height where four pixels meet, worked out the way the game does it for water in the world. */
		private float cornerHeight(float own, float alongZ, float alongX, int x, int y, int z, TagKey<Fluid> liquid) {
			if (own >= 1.0F || alongZ >= 1.0F || alongX >= 1.0F) {
				return 1.0F;
			}
			float sum = 0.0F;
			float weight = 0.0F;
			float across = -1.0F;
			if (alongZ > 0.0F || alongX > 0.0F) {
				across = this.liquidHeight(x, y, z, liquid);
				if (across >= 1.0F) {
					return 1.0F;
				}
			}
			for (float height : new float[] {own, alongZ, alongX, across}) {
				if (height >= 0.0F) {
					float counts = height >= 0.8F ? 10.0F : 1.0F;
					sum += height * counts;
					weight += counts;
				}
			}
			return weight == 0.0F ? 0.0F : sum / weight;
		}

		/** What is at a pixel of this block or just past its sides. */
		private BlockState stateAt(int x, int y, int z) {
			if (((x | y | z) & ~15) == 0) {
				return this.grid.get(x, y, z);
			}
			int index = this.neighbour(x, y, z);
			PixelGrid next = this.neighbourGrids[index];
			return next != null ? next.get(x & 15, y & 15, z & 15) : this.neighbours[index];
		}

		private boolean isLiquid(int x, int y, int z, TagKey<Fluid> liquid) {
			return this.stateAt(x, y, z).getFluidState().is(liquid);
		}

		/** Which corner of a side this is, in the order the corners are drawn. */
		private int cornerAt(float right, float up) {
			return right < 0.5F ? (up < 0.5F ? 1 : 0) : (up < 0.5F ? 2 : 3);
		}

		private static int shaded(int color, int shade, float brightness) {
			return Quads.shaded(color, CORNER_SHADE[shade & 3] * brightness);
		}

		private void add(int index, BakedQuad quad) {
			this.quads.get(index).add(quad);
		}

		private void emit(List<Layer> layers, int shade, int cell, float left, float bottom, float right, float top) {
			// Single pixels meet at their corners, where no gap can be. Their edges would flicker if they lay over each other.
			float over = right - left > PIXEL || top - bottom > PIXEL ? OVERLAP : 0.0F;
			float wideLeft = Math.max(0.0F, left - over);
			float wideBottom = Math.max(0.0F, bottom - over);
			float wideRight = Math.min(1.0F, right + over);
			float wideTop = Math.min(1.0F, top + over);
			for (Layer layer : layers) {
				int[] corners = new int[4 * Quads.CORNER];
				this.corner(corners, 0, shade, this.lights[cell * 4 + 0], wideLeft, wideTop, layer, left + INSET, top - INSET);
				this.corner(corners, 1, shade >> 2, this.lights[cell * 4 + 1], wideLeft, wideBottom, layer, left + INSET, bottom + INSET);
				this.corner(corners, 2, shade >> 4, this.lights[cell * 4 + 2], wideRight, wideBottom, layer, right - INSET, bottom + INSET);
				this.corner(corners, 3, shade >> 6, this.lights[cell * 4 + 3], wideRight, wideTop, layer, right - INSET, top - INSET);
				// The game would light a face inside a container with what is outside the block.
				boolean only = this.depth > 0 && this.light != null && this.light.isOnly();
				this.add(this.depth == 0 ? this.side.ordinal() : INSIDE, Quads.of(corners, this.side, layer.material, only, null));
			}
		}

		private void corner(int[] corners, int corner, int shade, int light, float right, float up, Layer layer, float textureRight, float textureUp) {
			float depth = this.depth * PIXEL;
			Quads.set(corners, corner, 0, Sides.x(this.side, right, depth));
			Quads.set(corners, corner, 1, Sides.y(this.side, up, depth));
			Quads.set(corners, corner, 2, Sides.z(this.side, right, up, depth));
			Quads.set(corners, corner, Quads.U, layer.u + textureRight * layer.uRight + textureUp * layer.uUp);
			Quads.set(corners, corner, Quads.V, layer.v + textureRight * layer.vRight + textureUp * layer.vUp);
			corners[corner * Quads.CORNER + Quads.COLOR] = shaded(layer.color, shade, this.brightness);
			corners[corner * Quads.CORNER + Quads.LIGHT] = InnerLight.brighter(light, this.glow);
		}

		/**
		 * Cake is only frosted on the outside. Where it was dug open it looks like the side of a slice, and floors and
		 * ceilings show only the sponge under the frosting.
		 */
		private Layer sponge() {
			BlockState slice = Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 1);
			BlockStateModel model = Models.of(slice);
			BakedQuad.MaterialInfo material = Models.quads(Models.parts(model, this.random(slice)), null).stream()
				.filter(quad -> quad.direction() == Direction.WEST)
				.map(BakedQuad::materialInfo)
				.findFirst()
				.orElseGet(() -> Models.material(model.particleMaterial()));
			return this.stretched(material, -1, this.side.getAxis().isVertical() ? 0.3F : 1.0F);
		}

		/** A texture all over the side of a block, or only its lower rows. */
		private Layer stretched(BakedQuad.MaterialInfo material, int color, float rows) {
			TextureAtlasSprite sprite = material.sprite();
			float width = sprite.getU1() - sprite.getU0();
			float height = sprite.getV1() - sprite.getV0();
			return new Layer(material, color, sprite.getU0(), sprite.getV1(), width, 0.0F, 0.0F, -height * rows);
		}

		@SuppressWarnings("unchecked")
		private List<Layer> layersOf(BlockState material) {
			List<Layer>[] sides = this.layers.computeIfAbsent(material, key -> new List[6]);
			if (sides[this.side.ordinal()] == null) {
				sides[this.side.ordinal()] = this.findLayers(material);
			}
			return sides[this.side.ordinal()];
		}

		private List<Layer> findLayers(BlockState material) {
			List<Layer> layers = new ArrayList<>();
			BakedQuad any = null;
			for (BakedQuad quad : this.facesOf(material)) {
				any = any == null ? quad : any;
				Layer layer = this.fullLayer(quad, this.tint(material, quad));
				if (layer != null) {
					layers.add(layer);
				}
			}
			if (layers.isEmpty()) {
				// Stairs, fences and such have no side as big as the block, so their texture is stretched over it.
				layers.add(any == null
					? this.stretched(Models.material(Models.of(material).particleMaterial()), -1, 1.0F)
					: this.stretched(Quads.colored(any.materialInfo()), this.tint(material, any), 1.0F));
			}
			return layers;
		}

		/** Blocks such as grass look different from place to place, and this makes them look the same as before. */
		private RandomSource random(BlockState material) {
			return RandomSource.create(material.getSeed(this.pos));
		}

		private int tint(BlockState material, BakedQuad quad) {
			if (!quad.materialInfo().isTinted()) {
				return -1;
			}
			BlockTintSource tint = Minecraft.getInstance().getBlockColors().getTintSource(material, quad.materialInfo().tintIndex());
			return tint == null ? -1 : 0xFF000000 | tint.colorInWorld(material, this.level, this.pos);
		}

		/** Reads how the texture lies on the real block, including turned and mirrored ones. Null if it does not cover the side. */
		@Nullable
		private Layer fullLayer(BakedQuad quad, int color) {
			int[] data = Quads.corners(quad);
			float[][] corners = new float[4][];
			for (int vertex = 0; vertex < 4; vertex++) {
				float right = this.right(Quads.at(data, vertex, 0), Quads.at(data, vertex, 2));
				float up = this.up(Quads.at(data, vertex, 1), Quads.at(data, vertex, 2));
				if (Math.abs(right - Math.round(right)) > 0.01F || Math.abs(up - Math.round(up)) > 0.01F) {
					return null;
				}
				corners[(Math.round(up) & 1) * 2 + (Math.round(right) & 1)] = new float[] {Quads.at(data, vertex, Quads.U), Quads.at(data, vertex, Quads.V)};
			}
			if (corners[0] == null || corners[1] == null || corners[2] == null) {
				return null;
			}
			// A side as big as the block starts and ends on whole pixels of its texture, or at least on quarters of them.
			TextureAtlasSprite sprite = Quads.sprite(quad);
			for (float[] corner : corners) {
				if (corner != null) {
					corner[0] = snap(corner[0], sprite.getU0(), sprite.getU1());
					corner[1] = snap(corner[1], sprite.getV0(), sprite.getV1());
				}
			}
			return new Layer(
				Quads.colored(quad.materialInfo()), color, corners[0][0], corners[0][1],
				corners[1][0] - corners[0][0], corners[1][1] - corners[0][1],
				corners[2][0] - corners[0][0], corners[2][1] - corners[0][1]
			);
		}

		private static float snap(float at, float from, float to) {
			float step = (to - from) / (SIZE * 4);
			return from + Math.round((at - from) / step) * step;
		}
	}
}
