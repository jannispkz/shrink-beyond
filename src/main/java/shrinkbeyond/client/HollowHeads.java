package shrinkbeyond.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.interact.Rooms;

/**
 * Heads are not drawn from block models. The game still draws them itself, with a copy of the mob's texture that has
 * the eyes cut out. It shows both sides of every face, so the inside is there as well.
 */
public final class HollowHeads {
	private static final Map<SkullBlock.Type, RenderType> TYPES = new HashMap<>();
	private static final int[] EYE_COLUMNS = {1, 2, 5, 6};

	private HollowHeads() {
	}

	public static void register(IEventBus modBus) {
		// A resource pack may change what the mobs look like.
		modBus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener((ResourceManagerReloadListener) resources -> TYPES.clear()));
	}

	/** How to draw a head with eye holes, or null when this one has none. */
	@Nullable
	public static RenderType of(BlockState state) {
		int row = Rooms.eyeRow(state);
		return row < 0 ? null : TYPES.computeIfAbsent(((AbstractSkullBlock) state.getBlock()).getType(), type -> cutOut(type, row));
	}

	private static RenderType cutOut(SkullBlock.Type type, int row) {
		ResourceLocation texture = ShrinkBeyond.id("hollow_head/" + type.getSerializedName());
		try (InputStream file = Minecraft.getInstance().getResourceManager().open(SkullBlockRenderer.SKIN_BY_TYPE.get(type))) {
			NativeImage image = NativeImage.read(file);
			// Resource packs may have bigger textures.
			int size = image.getWidth() / 64;
			for (int up = row * size; up < (row + 3) * size; up++) {
				for (int column : EYE_COLUMNS) {
					for (int right = column * size; right < (column + 1) * size; right++) {
						// The face, and the layer worn over it.
						image.setPixelRGBA(8 * size + right, 8 * size + up, 0);
						image.setPixelRGBA(40 * size + right, 8 * size + up, 0);
					}
				}
			}
			Minecraft.getInstance().getTextureManager().register(texture, new DynamicTexture(image));
		} catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		return RenderType.entityCutoutNoCullZOffset(texture);
	}
}
