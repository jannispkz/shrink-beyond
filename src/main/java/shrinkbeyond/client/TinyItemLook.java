package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GrassColor;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.mixin.client.CuboidItemModelAccessor;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** Tiny items look like the normal ones, only smaller. */
public final class TinyItemLook {
	/** Implemented by what the game notes down to draw an item. */
	public interface Sized {
		void shrinkbeyond$setSize(float size);

		boolean shrinkbeyond$isTiny();
	}

	/** The tiny thing being drawn right now, and the normal one whose look it gets. */
	private static ItemStack tiny = ItemStack.EMPTY;
	private static ItemStack normal = ItemStack.EMPTY;

	private TinyItemLook() {
	}

	/** Draws a tiny thing as the normal one. The game only animates the very thing in the hand, so it is told that this is it. */
	public static void drawAs(ItemStack stack, Consumer<ItemStack> draw) {
		ItemStack outerTiny = tiny;
		ItemStack outerNormal = normal;
		tiny = stack;
		normal = TinyItem.grow(stack);
		try {
			draw.accept(normal);
		} finally {
			tiny = outerTiny;
			normal = outerNormal;
		}
	}

	/** What someone holds, or the normal thing drawn in its place right now. */
	public static ItemStack held(ItemStack stack) {
		return !stack.isEmpty() && stack == tiny ? normal : stack;
	}

	/** Draws what was just noted down at the right size, when it is a tiny item. */
	public static void setSize(ItemStackRenderState output, ItemStack stack, ItemDisplayContext context, @Nullable ItemOwner owner) {
		if (!TinyItem.isTiny(stack)) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		float size = switch (context) {
			// Only someone big needs to be shown that these are not normal items.
			case GUI -> client.player != null && TinySize.usesTinyThings(client.player) ? 1.0F : 0.7F;
			// What lies on the floor is made small as a whole, see ItemEntityRendererMixin.
			case GROUND -> 1.0F;
			case FIXED -> 0.25F;
			// It has the right size in the hands of someone tiny.
			default -> owner != null && owner.asLivingEntity() != null && TinySize.usesTinyThings(owner.asLivingEntity()) ? 1.0F : 0.25F;
		};
		((Sized) output).shrinkbeyond$setSize(size);
		// Things in the inventory are drawn once and then kept, so it has to know that this is another picture.
		output.appendModelIdentityElement(size);
	}

	/** Food on a campfire is drawn small already. This makes it as small as a tiny one lying around, and puts it down on the log. */
	public static void layOnFire(PoseStack pose) {
		pose.translate(0.0F, 0.0F, 0.0286F);
		pose.scale(1.0F / 3, 1.0F / 3, 1.0F / 3);
	}

	/** Adds the look of a tiny block that is different from that of the big one. Returns false when there is nothing different about it. */
	public static boolean addTurf(ItemStackRenderState output, ItemStack stack, ItemDisplayContext context) {
		BlockStateModel turf = TurfModels.of(TinyItem.blockOf(stack));
		if (turf == null) {
			return false;
		}
		List<BakedQuad> quads = Models.all(Models.parts(turf, RandomSource.create(0)));
		ItemStackRenderState.LayerRenderState layer = addBlock(output, TinyItem.grow(stack), context, quads, ItemQuads.split(quads));
		layer.tintLayers().add(ARGB.opaque(GrassColor.getDefaultColor()));
		output.appendModelIdentityElement(turf);
		return true;
	}

	/** Adds these faces, held and shown the way this item is. */
	static ItemStackRenderState.LayerRenderState addBlock(
		ItemStackRenderState output, ItemStack like, ItemDisplayContext context, List<BakedQuad> quads, ItemQuads split
	) {
		ItemStackRenderState.LayerRenderState layer = output.newLayer();
		Identifier model = like.get(DataComponents.ITEM_MODEL);
		ModelRenderProperties shown = model == null ? null : shown(model);
		if (shown != null) {
			shown.applyToLayer(layer, context);
		}
		layer.setExtents(() -> CuboidItemModelWrapper.computeExtents(quads));
		layer.setQuads(split);
		return layer;
	}

	@Nullable
	private static ModelRenderProperties shown(Identifier model) {
		return Minecraft.getInstance().getModelManager().getItemModel(model) instanceof CuboidItemModelAccessor block ? block.shrinkbeyond$properties() : null;
	}
}
