package shrinkbeyond.client;

import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/**
 * Leaves, plants and the bars of cages are everywhere, and giving every one of them depth would cost a lot for something
 * nobody can see from far away. So only the ones close to a tiny player are drawn with it.
 */
public final class CloseUp {
	/** How many chunk sections around the one the player is in. */
	private static final int REACH = 1;

	/** The section a tiny player looks from, or null when nobody tiny is looking. Read while chunks are drawn. */
	private static volatile SectionPos middle;

	private CloseUp() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> follow(Minecraft.getInstance()));
	}

	private static void follow(Minecraft client) {
		Entity camera = client.getCameraEntity();
		SectionPos now = client.level != null && camera instanceof LivingEntity living && TinySize.isTiny(living)
			? SectionPos.of(camera.blockPosition())
			: null;
		SectionPos before = middle;
		if (Objects.equals(now, before)) {
			return;
		}
		middle = now;
		if (client.level != null) {
			redraw(client, before, now);
			redraw(client, now, before);
		}
	}

	/** Draws the sections around one place again that are not around the other as well. */
	private static void redraw(Minecraft client, @Nullable SectionPos around, @Nullable SectionPos unless) {
		if (around == null) {
			return;
		}
		for (int x = -REACH; x <= REACH; x++) {
			for (int y = -REACH; y <= REACH; y++) {
				for (int z = -REACH; z <= REACH; z++) {
					SectionPos section = around.offset(x, y, z);
					if (unless == null || !isNear(unless, section.x(), section.y(), section.z())) {
						client.levelRenderer.setSectionDirty(section.x(), section.y(), section.z());
					}
				}
			}
		}
	}

	/** Whether the block there is close to a tiny player. */
	static boolean isNear(BlockPos pos) {
		SectionPos near = middle;
		return near != null && isNear(near, pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
	}

	private static boolean isNear(SectionPos section, int x, int y, int z) {
		return Math.abs(x - section.x()) <= REACH && Math.abs(y - section.y()) <= REACH && Math.abs(z - section.z()) <= REACH;
	}

	/** A model that is swapped for a detailed one close up. */
	public static final class Model extends BakedModelWrapper<BakedModel> {
		private static final ModelProperty<Boolean> CLOSE = new ModelProperty<>();

		private final BakedModel detailed;

		Model(BakedModel original, BakedModel detailed) {
			super(original);
			this.detailed = detailed;
		}

		@Override
		public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
			ModelData own = super.getModelData(level, pos, state, data);
			return isNear(pos) ? own.derive().with(CLOSE, true).build() : own;
		}

		/** Whether this block is drawn with the many little walls that leaves have close up. */
		public boolean isDetailed(ModelData data) {
			return data.has(CLOSE) && this.detailed instanceof ThickModel thick && thick.isShell();
		}

		/** The many little walls that leaves have close up, or none for anything else. */
		List<BakedQuad> walls(BlockState state, RandomSource random, RenderType type) {
			return this.detailed instanceof ThickModel thick && thick.isShell() ? thick.getQuads(state, null, random, ModelData.EMPTY, type) : List.of();
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			return (data.has(CLOSE) ? this.detailed : this.originalModel).getQuads(state, side, random, data, type);
		}
	}
}
