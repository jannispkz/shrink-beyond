package shrinkbeyond.client;

import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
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
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> follow(Minecraft.getInstance()));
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
						client.levelExtractor.setSectionDirty(section.x(), section.y(), section.z());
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
	public static final class Model extends ChangedModel {
		private final BlockStateModel detailed;

		Model(BlockStateModel original, BlockStateModel detailed) {
			super(original);
			this.detailed = detailed;
		}

		/** The many little walls that leaves have close up, or none for anything else. */
		List<BakedQuad> walls(RandomSource random) {
			return this.detailed instanceof ThickModel thick && thick.isShell() ? Models.quads(Models.parts(thick, random), null) : List.of();
		}

		@Override
		public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
			(isNear(pos) ? this.detailed : this.original).collectParts(level, pos, state, random, parts);
		}
	}
}
