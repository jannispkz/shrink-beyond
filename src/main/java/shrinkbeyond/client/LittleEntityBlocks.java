package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BedBlockEntity;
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
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLight;
import shrinkbeyond.play.LittleBells;
import shrinkbeyond.play.LittleSigns;

/**
 * Little chests, beds and the like have no model, the game draws the big ones itself. So it draws these too, a
 * sixteenth of the size, with stand ins that are not in the world.
 */
public final class LittleEntityBlocks implements BlockEntityRenderer<PixelBlockEntity> {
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
	/** How far the lid of the one being drawn is up. */
	private static float openness;

	private record Lid(float open, double time) {
	}

	/** The food on little campfires and the books on little enchanting tables, which a block can only draw from here. */
	private final StationView stations;

	LittleEntityBlocks(BlockEntityRendererProvider.Context context) {
		this.stations = new StationView(context);
	}

	@Override
	public void render(PixelBlockEntity pixels, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
		Level level = pixels.getLevel();
		PixelGrid grid = pixels.grid();
		if (level == null) {
			return;
		}
		this.stations.render(pixels, partialTick, pose, buffers, packedLight, overlay);
		int[] here = this.found.computeIfAbsent(grid, LittleEntityBlocks::find);
		if (here.length == 0) {
			return;
		}
		int all = brightest(level, pixels.getBlockPos(), packedLight);
		PixelLight around = InnerLight.around(level, pixels.getBlockPos());
		for (int index : here) {
			BlockState state = grid.get(index);
			ItemStack kept = pixels.keepsakes().shown(index);
			BlockEntity standIn = LittleSigns.isOne(state)
				? this.sign(pixels.getBlockPos(), pixels.writing(index), state, level)
				: !kept.isEmpty() ? this.keepsake(kept, state)
				: this.standIns.computeIfAbsent(state, LittleEntityBlocks::standIn);
			if (standIn != null) {
				openness = this.openness(pixels, index, level.getGameTime() + (double) partialTick);
				standIn.setLevel(level);
				if (standIn instanceof BellBlockEntity bell) {
					swing(bell, LittleBells.swing(pixels, index), level);
				}
				pose.pushPose();
				pose.translate((index & 15) / 16.0, (index >> 8) / 16.0, (index >> 4 & 15) / 16.0);
				pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
				int light = InnerLight.at(around, index & 15, index >> 8, index >> 4 & 15, all);
				draw(standIn, state, partialTick, pose, buffers, light, overlay);
				pose.popPose();
			}
		}
	}

	private static <T extends BlockEntity> void draw(
		T standIn, BlockState state, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay
	) {
		BlockEntityRenderer<T> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(standIn);
		if (renderer == null) {
			return;
		}
		// A shulker box asks the world which way it is turned, which a stand in cannot answer.
		if (state.getBlock() instanceof ShulkerBoxBlock) {
			Direction facing = state.getValue(ShulkerBoxBlock.FACING);
			pose.translate(0.5, 0.5, 0.5);
			pose.mulPose(facing.getRotation());
			pose.translate(-0.5, -0.5, -0.5);
		}
		renderer.render(standIn, partialTick, pose, buffers, light, overlay);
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

	/** A stand in with the same words on it. It claims to be where the sign is, so glowing words get their edge. */
	private SignBlockEntity sign(BlockPos at, LittleSigns.Writing writing, BlockState state, Level level) {
		Map<BlockState, SignBlockEntity> turned = this.signs.computeIfAbsent(writing, key -> new HashMap<>());
		return turned.computeIfAbsent(state, key -> {
			SignBlockEntity sign = key.getBlock() instanceof CeilingHangingSignBlock || key.getBlock() instanceof WallHangingSignBlock
				? new HangingSignBlockEntity(at, key)
				: new SignBlockEntity(at, key);
			sign.loadWithComponents(writing.save(level.registryAccess()), level.registryAccess());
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
		float now = Mth.clamp(lid.open() + (float) (time - lid.time()) * (open ? LID_SPEED : -LID_SPEED), 0.0F, 1.0F);
		if (!open && now == 0.0F) {
			moving.remove(index);
		} else {
			this.lids.computeIfAbsent(pixels, key -> new HashMap<>()).put(index, new Lid(now, time));
		}
		return now;
	}

	/** A block of pixels is dark inside, so what is built in it gets the light from around it. */
	private static int brightest(Level level, BlockPos pos, int light) {
		int block = LightTexture.block(light);
		int sky = LightTexture.sky(light);
		for (Direction side : Direction.values()) {
			int next = LevelRenderer.getLightColor(level, pos.relative(side));
			block = Math.max(block, LightTexture.block(next));
			sky = Math.max(sky, LightTexture.sky(next));
		}
		return LightTexture.pack(block, sky);
	}

	private static int[] find(PixelGrid grid) {
		return IntStream.range(0, PixelGrid.VOLUME).filter(index -> {
			Pixel pixel = grid.pixel(index);
			return pixel.isBuilt() && isDrawn(pixel.state());
		}).toArray();
	}

	private static boolean isDrawn(BlockState state) {
		return state.getBlock() instanceof ChestBlock || state.getBlock() instanceof EnderChestBlock
			|| state.getBlock() instanceof ShulkerBoxBlock || state.getBlock() instanceof BedBlock || state.getBlock() instanceof BellBlock || LittleSigns.isOne(state)
			|| state.getBlock() instanceof AbstractBannerBlock || state.getBlock() instanceof AbstractSkullBlock
			|| state.getBlock() instanceof DecoratedPotBlock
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
		if (state.getBlock() instanceof LecternBlock) {
			return new LecternBlockEntity(NOWHERE, state);
		}
		return state.getBlock() instanceof BedBlock ? new BedBlockEntity(NOWHERE, state) : null;
	}
}
