package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLight;
import shrinkbeyond.play.LittleBells;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.TinyItem;

/**
 * Little chests, bells and the like have no model, the game draws the big ones itself. So it draws these too, a
 * sixteenth of the size, with stand ins that are not in the world.
 */
public final class LittleEntityBlocks implements BlockEntityRenderer<PixelBlockEntity, LittleEntityBlocks.State> {
	/** Far below the world, where there is nothing a stand in could mistake for its neighbour. */
	private static final BlockPos NOWHERE = new BlockPos(0, -2000, 0);
	/** How far a lid goes in one tick. */
	private static final float LID_SPEED = 0.1F;
	/** How long a big bell swings. */
	private static final int SWING_TICKS = 50;

	/** The pixels of a grid that are drawn here. */
	private final Map<PixelGrid, int[]> found = new WeakHashMap<>();
	private final Map<PixelBlockEntity, Map<Integer, Lid>> lids = new WeakHashMap<>();
	private final Map<BlockState, BlockEntity> standIns = new HashMap<>();
	private final Map<LittleSigns.Writing, Map<BlockState, SignBlockEntity>> signs = new WeakHashMap<>();
	/** Banners, heads and pots, by the item that says how they look. */
	private final Map<ItemStack, Map<BlockState, BlockEntity>> keepsakes = new WeakHashMap<>();
	/** Shelves, by what is on them. There is a new one of these each time that changes. */
	private final Map<LittleContainer, ShelfBlockEntity> shelves = new WeakHashMap<>();
	/** How far the lid of the one being drawn is up. */
	private static float openness;

	private record Lid(float open, double time) {
	}

	/** The food on little campfires and the books on little enchanting tables, which a block can only draw from here. */
	private final StationView stations;
	private final BlockEntityRenderDispatcher renderers;

	/** One little block that is drawn like the big one, see {@link #found}. */
	private record Part(int index, BlockEntityRenderState state) {
	}

	static final class State extends BlockEntityRenderState {
		private final List<Part> parts = new ArrayList<>();
		private final List<StationView.Shown> shown = new ArrayList<>();
	}

	LittleEntityBlocks(BlockEntityRendererProvider.Context context) {
		this.stations = new StationView(context);
		this.renderers = context.blockEntityRenderDispatcher();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		PixelBlockEntity pixels, State state, float partialTick, Vec3 camera, @Nullable ModelFeatureRenderer.CrumblingOverlay breaking
	) {
		BlockEntityRenderer.super.extractRenderState(pixels, state, partialTick, camera, breaking);
		state.parts.clear();
		state.shown.clear();
		Level level = pixels.getLevel();
		PixelGrid grid = pixels.grid();
		if (level == null) {
			return;
		}
		this.stations.find(pixels, partialTick, camera, state.lightCoords, state.shown);
		int[] here = this.found.computeIfAbsent(grid, LittleEntityBlocks::find);
		if (here.length == 0) {
			return;
		}
		int all = brightest(level, pixels.getBlockPos(), state.lightCoords);
		PixelLight around = InnerLight.around(level, pixels.getBlockPos());
		for (int index : here) {
			BlockState block = grid.get(index);
			ItemStack kept = pixels.keepsakes().shown(index);
			BlockEntity standIn = LittleSigns.isOne(block)
				? this.sign(pixels.getBlockPos(), pixels.writing(index), block, level)
				: block.getBlock() instanceof ShelfBlock ? this.shelf(pixels.container(index), block)
				: !kept.isEmpty() ? this.keepsake(kept, block)
				: this.standIns.computeIfAbsent(block, LittleEntityBlocks::standIn);
			if (standIn != null) {
				openness = this.openness(pixels, index, level.getGameTime() + (double) partialTick);
				standIn.setLevel(level);
				if (standIn instanceof BellBlockEntity bell) {
					swing(bell, LittleBells.swing(pixels, index), level);
				}
				BlockEntityRenderState part = this.look(standIn, partialTick, camera);
				if (part != null) {
					part.lightCoords = InnerLight.at(around, index & 15, index >> 8, index >> 4 & 15, all);
					state.parts.add(new Part(index, part));
				}
			}
		}
	}

	@Nullable
	private <T extends BlockEntity, S extends BlockEntityRenderState> S look(T standIn, float partialTick, Vec3 camera) {
		BlockEntityRenderer<T, S> renderer = this.renderers.getRenderer(standIn);
		if (renderer == null) {
			return null;
		}
		S state = renderer.createRenderState();
		renderer.extractRenderState(standIn, state, partialTick, camera, null);
		return state;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
		for (Part part : state.parts) {
			goTo(part.index(), pose);
			this.renderers.submit(part.state(), pose, drawing, camera);
			pose.popPose();
		}
		for (StationView.Shown shown : state.shown) {
			goTo(shown.index(), pose);
			this.stations.submit(shown, pose, drawing);
			pose.popPose();
		}
	}

	/** Makes one pixel as big as a block. */
	private static void goTo(int index, PoseStack pose) {
		pose.pushPose();
		pose.translate((index & 15) / 16.0, (index >> 8) / 16.0, (index >> 4 & 15) / 16.0);
		pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
	}

	/** A stand in with the same patterns, face or sides. */
	private BlockEntity keepsake(ItemStack item, BlockState state) {
		return this.keepsakes.computeIfAbsent(item, key -> new HashMap<>()).computeIfAbsent(state, key -> {
			BlockEntity standIn = standIn(key);
			if (standIn != null) {
				standIn.applyComponentsFromItemStack(item);
			}
			return standIn;
		});
	}

	/** A stand in with the same things on it, or null when there is nothing on it. The boards are drawn with the block. */
	@Nullable
	private ShelfBlockEntity shelf(LittleContainer inside, BlockState state) {
		if (inside.isEmpty()) {
			return null;
		}
		ShelfBlockEntity shelf = this.shelves.computeIfAbsent(inside, key -> {
			ShelfBlockEntity standIn = new ShelfBlockEntity(NOWHERE, state);
			for (int slot = 0; slot < key.getContainerSize(); slot++) {
				standIn.getItems().set(slot, TinyItem.grow(key.getItem(slot)));
			}
			return standIn;
		});
		shelf.setBlockState(state);
		return shelf;
	}

	/** A stand in with the same words on it. It claims to be where the sign is, so glowing words get their edge. */
	private SignBlockEntity sign(BlockPos at, LittleSigns.Writing writing, BlockState state, Level level) {
		Map<BlockState, SignBlockEntity> turned = this.signs.computeIfAbsent(writing, key -> new HashMap<>());
		return turned.computeIfAbsent(state, key -> {
			SignBlockEntity sign = key.getBlock() instanceof CeilingHangingSignBlock || key.getBlock() instanceof WallHangingSignBlock
				? new HangingSignBlockEntity(at, key)
				: new SignBlockEntity(at, key);
			sign.loadWithComponents(Saving.reader(level.registryAccess(), writing.save(level.registryAccess())));
			return sign;
		});
	}

	/** Puts a stand in as far into a swing as the bell it stands for. */
	private static void swing(BellBlockEntity bell, @Nullable LittleBells.Swing swing, Level level) {
		long ticks = swing == null ? SWING_TICKS : level.getGameTime() - swing.since();
		bell.shaking = ticks < SWING_TICKS;
		bell.ticks = bell.shaking ? (int) ticks : 0;
		bell.clickDirection = swing == null ? Direction.NORTH : swing.side();
	}

	private float openness(PixelBlockEntity pixels, int index, double time) {
		boolean open = IntStream.of(pixels.lids()).anyMatch(lid -> lid == index);
		Map<Integer, Lid> moving = this.lids.get(pixels);
		Lid lid = moving == null ? null : moving.get(index);
		if (lid == null) {
			if (!open) {
				return 0.0F;
			}
			lid = new Lid(0.0F, time);
		}
		float now = Math.clamp(lid.open() + (float) (time - lid.time()) * (open ? LID_SPEED : -LID_SPEED), 0.0F, 1.0F);
		if (!open && now == 0.0F) {
			moving.remove(index);
		} else {
			this.lids.computeIfAbsent(pixels, key -> new HashMap<>()).put(index, new Lid(now, time));
		}
		return now;
	}

	/** A block of pixels is dark inside, so what is built in it gets the light from around it. */
	private static int brightest(Level level, BlockPos pos, int light) {
		int block = LightCoordsUtil.block(light);
		int sky = LightCoordsUtil.sky(light);
		for (Direction side : Direction.values()) {
			int next = LightCoordsUtil.getLightCoords(level, pos.relative(side));
			block = Math.max(block, LightCoordsUtil.block(next));
			sky = Math.max(sky, LightCoordsUtil.sky(next));
		}
		return LightCoordsUtil.pack(block, sky);
	}

	private static int[] find(PixelGrid grid) {
		return IntStream.range(0, PixelGrid.VOLUME).filter(index -> {
			Pixel pixel = grid.pixel(index);
			return pixel.isBuilt() && isDrawn(pixel.state());
		}).toArray();
	}

	private static boolean isDrawn(BlockState state) {
		return state.getBlock() instanceof ChestBlock || state.getBlock() instanceof EnderChestBlock
			|| state.getBlock() instanceof ShulkerBoxBlock || state.getBlock() instanceof BellBlock || LittleSigns.isOne(state)
			|| state.getBlock() instanceof AbstractBannerBlock || state.getBlock() instanceof AbstractSkullBlock
			|| state.getBlock() instanceof DecoratedPotBlock || state.getBlock() instanceof CopperGolemStatueBlock
			|| state.getBlock() instanceof ShelfBlock
			|| state.getBlock() instanceof LecternBlock && state.getValue(LecternBlock.HAS_BOOK);
	}

	@Nullable
	private static BlockEntity standIn(BlockState state) {
		if (state.getBlock() instanceof TrappedChestBlock) {
			return new TrappedChestBlockEntity(NOWHERE, state) {
				@Override
				public float getOpenNess(float partialTick) {
					return openness;
				}
			};
		}
		if (state.getBlock() instanceof ChestBlock) {
			return new ChestBlockEntity(NOWHERE, state) {
				@Override
				public float getOpenNess(float partialTick) {
					return openness;
				}
			};
		}
		if (state.getBlock() instanceof EnderChestBlock) {
			return new EnderChestBlockEntity(NOWHERE, state) {
				@Override
				public float getOpenNess(float partialTick) {
					return openness;
				}
			};
		}
		if (state.getBlock() instanceof ShulkerBoxBlock) {
			return new ShulkerBoxBlockEntity(((ShulkerBoxBlock) state.getBlock()).getColor(), NOWHERE, state) {
				@Override
				public float getProgress(float partialTick) {
					return openness;
				}
			};
		}
		if (state.getBlock() instanceof BellBlock) {
			return new BellBlockEntity(NOWHERE, state);
		}
		if (state.getBlock() instanceof AbstractBannerBlock) {
			return new BannerBlockEntity(NOWHERE, state);
		}
		if (state.getBlock() instanceof AbstractSkullBlock) {
			return new SkullBlockEntity(NOWHERE, state);
		}
		if (state.getBlock() instanceof DecoratedPotBlock) {
			return new DecoratedPotBlockEntity(NOWHERE, state);
		}
		if (state.getBlock() instanceof CopperGolemStatueBlock) {
			return new CopperGolemStatueBlockEntity(NOWHERE, state);
		}
		if (state.getBlock() instanceof LecternBlock) {
			return new LecternBlockEntity(NOWHERE, state);
		}
		return null;
	}
}
