package shrinkbeyond.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

/** A button on the floor gives way a little under someone tiny standing on it, before it is pressed. */
final class ButtonView {
	/** From two pixels high down to where their feet are. */
	private static final float SINK = 0.75F / 16.0F;
	private static final Set<BlockPos> STOOD_ON = ConcurrentHashMap.newKeySet();

	private ButtonView() {
	}

	static void register() {
		ModelEvent.ModifyBakingResult.BUS.addListener(event -> event.getResults().blockStateModels().replaceAll((state, model) ->
			state.getBlock() instanceof ButtonBlock && state.getValue(ButtonBlock.FACE) == AttachFace.FLOOR && !state.getValue(ButtonBlock.POWERED)
				? new Sinking(model) : model));
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> tick(Minecraft.getInstance().level));
	}

	private static void tick(@Nullable ClientLevel level) {
		if (level == null) {
			STOOD_ON.clear();
			return;
		}
		Set<BlockPos> now = new HashSet<>();
		for (Player player : level.players()) {
			BlockPos pos = player.blockPosition();
			BlockState state = level.getBlockState(pos);
			if (TinySize.isTiny(player) && !player.isSpectator() && state.getBlock() instanceof ButtonBlock && state.getValue(ButtonBlock.FACE) == AttachFace.FLOOR) {
				AABB button = TinyShapes.of(state).bounds().move(pos);
				AABB body = player.getBoundingBox();
				if (Math.abs(body.minY - button.maxY) < 0.1 / 16.0 && body.intersects(button.inflate(0.0, 0.1 / 16.0, 0.0))) {
					now.add(pos.immutable());
				}
			}
		}
		Set<BlockPos> changed = new HashSet<>(now);
		changed.removeAll(STOOD_ON);
		for (BlockPos pos : STOOD_ON) {
			if (!now.contains(pos)) {
				changed.add(pos);
			}
		}
		STOOD_ON.retainAll(now);
		STOOD_ON.addAll(now);
		for (BlockPos pos : changed) {
			BlockState state = level.getBlockState(pos);
			level.sendBlockUpdated(pos, state, state, Block.UPDATE_IMMEDIATE);
		}
	}

	private static final class Sinking extends ChangedModel {
		Sinking(BlockStateModel model) {
			super(model);
		}

		@Override
		public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
			if (!STOOD_ON.contains(pos)) {
				super.collectParts(level, pos, state, random, parts);
				return;
			}
			for (BlockStateModelPart part : Models.parts(this.original, level, pos, state, random)) {
				parts.add(QuadPart.of(part, quads -> quads.stream().map(Sinking::lower).toList()));
			}
		}

		private static BakedQuad lower(BakedQuad quad) {
			int[] corners = Quads.corners(quad);
			for (int i = 0; i < 4; i++) {
				Quads.set(corners, i, 1, Quads.at(corners, i, 1) - SINK);
			}
			return Quads.like(quad, corners, quad.direction());
		}
	}
}
