package shrinkbeyond.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.play.DugBlock;

/** Draws a block that was picked up with its holes as exactly that. */
final class DugModel implements ItemModel {
	private static final int REMEMBERED = 256;
	private static final int PLAIN_WATER = 0x3F76E4;
	private static final CardinalLighting BRIGHT = new CardinalLighting(1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);

	/** No place at all: air all around, and grass and leaves in their usual colour. */
	static final BlockAndTintGetter NOWHERE = new BlockAndTintGetter() {
		@Override
		public CardinalLighting cardinalLighting() {
			return BRIGHT;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return LevelLightEngine.EMPTY;
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			if (resolver == BiomeColors.WATER_COLOR_RESOLVER) {
				return PLAIN_WATER;
			}
			return resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER ? FoliageColor.FOLIAGE_DEFAULT : GrassColor.getDefaultColor();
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
		public int getMinY() {
			return 0;
		}
	};

	private record Faces(List<BakedQuad> all, ItemQuads split) {
	}

	/** What an item looks like that has no block in it. */
	private final ItemModel original;

	private final Map<DugBlock.Contents, Faces> drawn = new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<DugBlock.Contents, Faces> eldest) {
			return this.size() > REMEMBERED;
		}
	};

	DugModel(ItemModel original) {
		this.original = original;
	}

	@Override
	public void update(
		ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context, @Nullable ClientLevel level,
		@Nullable ItemOwner owner, int seed
	) {
		DugBlock.Contents contents = DugBlock.contents(stack);
		if (contents == null) {
			this.original.update(output, stack, resolver, context, level, owner, seed);
			return;
		}
		// A chest, sign, lever, door and the like have a look of their own that pixels cannot make, so they are shown as
		// one without holes.
		if (Fixtures.is(contents.block()) || Hideouts.isDrawnAlone(contents.block()) || Shells.isSign(contents.block())) {
			resolver.appendItemLayers(output, new ItemStack(contents.block().getBlock()), context, level, owner, seed);
			return;
		}
		Faces faces = this.drawn.computeIfAbsent(contents, key -> {
			List<BakedQuad> all = PixelModel.alone(NOWHERE, DugBlock.pixels(key)).stream().flatMap(List::stream).toList();
			return new Faces(all, ItemQuads.split(all));
		});
		output.appendModelIdentityElement(contents);
		// Held and shown the way any block is.
		TinyItemLook.addBlock(output, new ItemStack(Items.STONE), context, faces.all(), faces.split());
	}
}
