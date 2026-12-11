package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import shrinkbeyond.little.LittleHook;
import shrinkbeyond.little.Littles;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/**
 * How little boats, tridents and bobbers look, and how tiny bows, crossbows, tridents and rods move in the hand. The
 * game only animates the very thing in the hand, and what is drawn for a tiny one is a normal sized copy.
 */
final class TinyTravelView {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private TinyTravelView() {
	}

	static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
			event.registerEntityRenderer(Littles.BOAT.get(), Dinghy::new);
			event.registerEntityRenderer(Littles.TRIDENT.get(), Spear::new);
			event.registerEntityRenderer(Littles.HOOK.get(), Bobber::new);
		});
		modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(TinyTravelView::animate));
	}

	private static void animate() {
		ItemProperties.register(Items.BOW, ResourceLocation.withDefaultNamespace("pull"), (stack, level, holder, seed) ->
			inUse(stack, holder) ? (stack.getUseDuration(holder) - holder.getUseItemRemainingTicks()) / 20.0F : 0.0F);
		ItemProperties.register(Items.BOW, ResourceLocation.withDefaultNamespace("pulling"), (stack, level, holder, seed) ->
			inUse(stack, holder) ? 1.0F : 0.0F);
		ItemProperties.register(Items.CROSSBOW, ResourceLocation.withDefaultNamespace("pulling"), (stack, level, holder, seed) ->
			inUse(stack, holder) && !CrossbowItem.isCharged(stack) ? 1.0F : 0.0F);
		ItemProperties.register(Items.CROSSBOW, ResourceLocation.withDefaultNamespace("firework"), (stack, level, holder, seed) -> {
			ChargedProjectiles loaded = stack.get(DataComponents.CHARGED_PROJECTILES);
			return loaded != null && loaded.getItems().stream().anyMatch(shot -> TinyItem.grow(shot).is(Items.FIREWORK_ROCKET)) ? 1.0F : 0.0F;
		});
		ItemProperties.register(Items.TRIDENT, ResourceLocation.withDefaultNamespace("throwing"), (stack, level, holder, seed) ->
			inUse(stack, holder) ? 1.0F : 0.0F);
		ItemProperties.register(Items.FISHING_ROD, ResourceLocation.withDefaultNamespace("cast"), (stack, level, holder, seed) -> {
			if (!(holder instanceof Player player) || player.fishing == null) {
				return 0.0F;
			}
			boolean main = isThis(stack, player.getMainHandItem());
			boolean off = isThis(stack, player.getOffhandItem()) && !player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST);
			return main || off ? 1.0F : 0.0F;
		});
	}

	private static boolean isThis(ItemStack drawn, ItemStack held) {
		return held == drawn || TinyItem.isTiny(held) && ItemStack.isSameItemSameComponents(TinyItem.grow(held), drawn);
	}

	private static boolean inUse(ItemStack drawn, LivingEntity holder) {
		return holder != null && holder.isUsingItem() && isThis(drawn, holder.getUseItem());
	}

	private static final class Dinghy extends BoatRenderer {
		private Dinghy(EntityRendererProvider.Context context) {
			super(context, false);
			this.shadowRadius *= SCALE;
		}

		@Override
		public void render(Boat boat, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(boat, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}
	}

	private static final class Spear extends ThrownTridentRenderer {
		private Spear(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void render(ThrownTrident trident, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.render(trident, yaw, partialTick, pose, buffers, light);
			pose.popPose();
		}
	}

	/** The game's bobber and line, a sixteenth the size, from the hand of someone tiny. */
	private static final class Bobber extends EntityRenderer<LittleHook> {
		private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");
		private static final int PIECES = 16;

		private Bobber(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void render(LittleHook hook, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
			Player player = hook.getPlayerOwner();
			if (player == null) {
				return;
			}
			pose.pushPose();
			pose.pushPose();
			pose.scale(0.5F * SCALE, 0.5F * SCALE, 0.5F * SCALE);
			pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
			PoseStack.Pose face = pose.last();
			VertexConsumer quad = buffers.getBuffer(RenderType.entityCutout(TEXTURE));
			corner(quad, face, light, 0, 0, 0, 1);
			corner(quad, face, light, 1, 0, 1, 1);
			corner(quad, face, light, 1, 1, 1, 0);
			corner(quad, face, light, 0, 1, 0, 0);
			pose.popPose();
			Vec3 line = this.hand(player, partialTick).subtract(hook.getPosition(partialTick).add(0.0, 0.25 * SCALE, 0.0));
			VertexConsumer string = buffers.getBuffer(RenderType.lineStrip());
			PoseStack.Pose at = pose.last();
			for (int piece = 0; piece <= PIECES; piece++) {
				Vec3 from = sag(line, (float) piece / PIECES);
				Vec3 way = sag(line, (float) (piece + 1) / PIECES).subtract(from).normalize();
				string.addVertex(at, (float) from.x, (float) from.y, (float) from.z).setColor(0xFF000000)
					.setNormal(at, (float) way.x, (float) way.y, (float) way.z);
			}
			pose.popPose();
			super.render(hook, yaw, partialTick, pose, buffers, light);
		}

		private static Vec3 sag(Vec3 line, float along) {
			return new Vec3(line.x * along, line.y * (along * along + along) * 0.5 + 0.25 * SCALE, line.z * along);
		}

		private static void corner(VertexConsumer quad, PoseStack.Pose pose, int light, int x, int y, int u, int v) {
			quad.addVertex(pose, x - 0.5F, y - 0.5F, 0.0F).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
		}

		/** Where the rod ends, as the game works it out, by the size of who holds it. */
		private Vec3 hand(Player player, float partialTick) {
			int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
			if (!player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)) {
				side = -side;
			}
			double scale = player.getScale();
			if (this.entityRenderDispatcher.options.getCameraType().isFirstPerson() && player == Minecraft.getInstance().player) {
				float swing = Mth.sin(Mth.sqrt(player.getAttackAnim(partialTick)) * Mth.PI);
				double distance = 960.0 / this.entityRenderDispatcher.options.fov().get();
				Vec3 tip = this.entityRenderDispatcher.camera.getNearPlane().getPointOnPlane(side * 0.525F, -0.1F)
					.scale(distance * scale).yRot(swing * 0.5F).xRot(-swing * 0.7F);
				return player.getEyePosition(partialTick).add(tip);
			}
			float turned = Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
			double sin = Mth.sin(turned);
			double cos = Mth.cos(turned);
			double aside = side * 0.35 * scale;
			double ahead = 0.8 * scale;
			double down = (player.isCrouching() ? -0.1875 : 0.0) * scale - 0.45 * scale;
			return player.getEyePosition(partialTick).add(-cos * aside - sin * ahead, down, -sin * aside + cos * ahead);
		}

		@Override
		public ResourceLocation getTextureLocation(LittleHook hook) {
			return TEXTURE;
		}
	}
}
