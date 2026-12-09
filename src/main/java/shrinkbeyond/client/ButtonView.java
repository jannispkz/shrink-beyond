package shrinkbeyond.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.interact.TinyShapes;
import shrinkbeyond.size.TinySize;

/** A button on the floor gives way a little under someone tiny standing on it, before it is pressed. */
final class ButtonView {
	private static final ModelProperty<Boolean> SUNK = new ModelProperty<>();
	/** From two pixels high down to where their feet are. */
	private static final float SINK = 0.75F / 16.0F;
	private static final Set<BlockPos> STOOD_ON = ConcurrentHashMap.newKeySet();

	private ButtonView() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((ModelEvent.ModifyBakingResult event) -> {
			for (Block block : BuiltInRegistries.BLOCK) {
				if (!(block instanceof ButtonBlock)) {
					continue;
				}
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					if (state.getValue(ButtonBlock.FACE) == AttachFace.FLOOR && !state.getValue(ButtonBlock.POWERED)) {
						event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (key, model) -> new Sinking(model));
					}
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent.Post event) -> tick(Minecraft.getInstance().level));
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

	private static final class Sinking extends BakedModelWrapper<BakedModel> {
		Sinking(BakedModel model) {
			super(model);
		}

		@Override
		public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
			return STOOD_ON.contains(pos) ? data.derive().with(SUNK, true).build() : data;
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
			List<BakedQuad> quads = super.getQuads(state, side, random, data, type);
			return data.has(SUNK) ? quads.stream().map(Sinking::lower).toList() : quads;
		}

		private static BakedQuad lower(BakedQuad quad) {
			int[] vertices = quad.getVertices().clone();
			int stride = vertices.length / 4;
			for (int at = 1; at < vertices.length; at += stride) {
				vertices[at] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[at]) - SINK);
			}
			return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
		}
	}
}
