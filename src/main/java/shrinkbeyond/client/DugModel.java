package shrinkbeyond.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.play.DugBlock;

/** Draws a block that was picked up with its holes as exactly that. */
final class DugModel extends BakedModelWrapper<BakedModel> {
	private static final int REMEMBERED = 256;
	private static final int PLAIN_WATER = 0x3F76E4;

	/** No place at all: air all around, and grass and leaves in their usual colour. */
	private static final BlockAndTintGetter NOWHERE = new BlockAndTintGetter() {
		@Override
		public float getShade(Direction side, boolean shade) {
			return 1.0F;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return Minecraft.getInstance().level.getLightEngine();
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			if (resolver == BiomeColors.WATER_COLOR_RESOLVER) {
				return PLAIN_WATER;
			}
			return resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER ? FoliageColor.getDefaultColor() : GrassColor.getDefaultColor();
		}

		@Nullable
		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return Blocks.AIR.defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return Fluids.EMPTY.defaultFluidState();
		}

		@Override
		public int getHeight() {
			return 16;
		}

		@Override
		public int getMinBuildHeight() {
			return 0;
		}
	};

	private final Map<DugBlock.Contents, BakedModel> drawn = new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<DugBlock.Contents, BakedModel> eldest) {
			return this.size() > REMEMBERED;
		}
	};

	private final ItemOverrides overrides = new ItemOverrides() {
		@Override
		public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity holder, int seed) {
			DugBlock.Contents contents = DugBlock.contents(stack);
			if (contents == null) {
				return model;
			}
			// A chest, sign, lever, door and the like have a look of their own that pixels cannot make, so they are shown as
			// one without holes.
			if (Fixtures.is(contents.block()) || Shells.isCarvable(contents.block()) && contents.block().getRenderShape() != RenderShape.MODEL) {
				return Minecraft.getInstance().getItemRenderer().getModel(new ItemStack(contents.block().getBlock()), level, holder, seed);
			}
			return DugModel.this.drawn.computeIfAbsent(contents, key -> new Drawn(DugModel.this.originalModel, PixelModel.alone(NOWHERE, DugBlock.pixels(key))));
		}
	};

	DugModel(BakedModel original) {
		super(original);
	}

	@Override
	public ItemOverrides getOverrides() {
		return this.overrides;
	}

	/** One of them, held and shown the way a block is. */
	private static final class Drawn extends BakedModelWrapper<BakedModel> {
		/** By side, and then what is on none. */
		private final List<List<BakedQuad>> quads;

		Drawn(BakedModel block, List<List<BakedQuad>> quads) {
			super(block);
			this.quads = quads;
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
			return this.quads.get(side == null ? Direction.values().length : side.ordinal());
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			return this.getQuads(state, side, random);
		}

		@Override
		public BakedModel applyTransform(ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose, boolean leftHand) {
			super.applyTransform(context, pose, leftHand);
			return this;
		}

		@Override
		public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
			return List.of(this);
		}
	}
}
