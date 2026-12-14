package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.AbstractBoatRenderer;
import net.minecraft.client.renderer.entity.AbstractMinecartRenderer;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.CushionRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.entity.SpectralArrowRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.client.renderer.entity.TntMinecartRenderer;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.entity.state.CushionRenderState;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.entity.state.MinecartTntRenderState;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.entity.state.ThrownTridentRenderState;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import shrinkbeyond.little.LittleArrow;
import shrinkbeyond.little.LittleBoat;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.little.LittleThrown;
import shrinkbeyond.little.Littles;
import shrinkbeyond.size.TinySize;

/** Draws little minecarts, boats and things in the air as the normal ones, a sixteenth the size. */
final class LittleRenderers {
	private static final float SCALE = (float) TinySize.TINY_SCALE;

	private LittleRenderers() {
	}

	static void register() {
		ClientObjects.entity(Littles.CART, Cart::new);
		ClientObjects.entity(Littles.ARROW, Bolt::new);
		ClientObjects.entity(Littles.THROWN, Thrown::new);
		ClientObjects.entity(Littles.BOAT, Dinghy::new);
		ClientObjects.entity(Littles.CUSHION, Pad::new);
		ClientObjects.entity(Littles.TRIDENT, Spear::new);
		ClientObjects.entity(Littles.HOOK, Bobber::new);
		ClientObjects.entity(Littles.TNT, Tnt::new);
		ClientObjects.particle(Littles.SMOKE, (type, level, x, y, z, dx, dy, dz, random) -> {
			Particle smoke = bigSmoke().createParticle(ParticleTypes.SMOKE, level, x, y, z, dx, dy, dz, random);
			((TinyParticles.Resizable) smoke).shrinkbeyond$resize(SCALE);
			return smoke;
		});
	}

	@SuppressWarnings("unchecked")
	private static ParticleProvider<SimpleParticleType> bigSmoke() {
		return (ParticleProvider<SimpleParticleType>) BuiltInClientRegistries.PARTICLE_PROVIDER.getValue(BuiltInRegistries.PARTICLE_TYPE.getKey(ParticleTypes.SMOKE));
	}

	private static final class Thrown extends ThrownItemRenderer<LittleThrown> {
		private Thrown(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void submit(ThrownItemRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}
	}

	private static final class Tnt extends TntRenderer {
		private Tnt(EntityRendererProvider.Context context) {
			super(context);
			this.shadowRadius *= SCALE;
		}

		@Override
		public void submit(TntRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}
	}

	private static final class Cart extends AbstractMinecartRenderer<LittleCart, MinecartTntRenderState> {
		private Cart(EntityRendererProvider.Context context) {
			super(context, ModelLayers.MINECART);
			this.shadowRadius *= SCALE;
		}

		@Override
		public MinecartTntRenderState createRenderState() {
			return new MinecartTntRenderState();
		}

		@Override
		public void extractRenderState(LittleCart cart, MinecartTntRenderState state, float partialTick) {
			super.extractRenderState(cart, state, partialTick);
			state.fuseRemainingInTicks = cart.kind() == LittleCart.Kind.TNT && cart.fuse() >= 0 ? cart.fuse() - partialTick + 1.0F : -1.0F;
		}

		@Override
		public void submit(MinecartTntRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}

		/** A lit cart of TNT swells and flashes like the big one. */
		@Override
		protected void submitMinecartContents(MinecartTntRenderState state, BlockModelRenderState block, PoseStack pose, SubmitNodeCollector drawing, int light) {
			float left = state.fuseRemainingInTicks;
			if (left < 0.0F) {
				super.submitMinecartContents(state, block, pose, drawing, light);
				return;
			}
			if (left < 10.0F) {
				float swell = TntRenderer.getSwellAmount(left);
				pose.translate(-swell * 0.5F, 0.0F, -swell * 0.5F);
				pose.scale(1.0F + swell, 1.0F + swell, 1.0F + swell);
			}
			TntMinecartRenderer.submitWhiteSolidBlock(block, pose, drawing, light, TntRenderer.isLit(left), state.outlineColor);
		}
	}

	private static final class BoltState extends ArrowRenderState {
		private Identifier texture = TippableArrowRenderer.NORMAL_ARROW_LOCATION;
	}

	private static final class Bolt extends ArrowRenderer<LittleArrow, BoltState> {
		private Bolt(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public BoltState createRenderState() {
			return new BoltState();
		}

		@Override
		public void extractRenderState(LittleArrow arrow, BoltState state, float partialTick) {
			super.extractRenderState(arrow, state, partialTick);
			state.texture = arrow.isSpectral() ? SpectralArrowRenderer.SPECTRAL_ARROW_LOCATION
				: arrow.getColor() > 0 ? TippableArrowRenderer.TIPPED_ARROW_LOCATION : TippableArrowRenderer.NORMAL_ARROW_LOCATION;
		}

		@Override
		public void submit(BoltState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}

		@Override
		protected Identifier getTextureLocation(BoltState state) {
			return state.texture;
		}
	}

	private static final class DinghyState extends BoatRenderState {
		private Item wood = Items.OAK_BOAT;
	}

	/** Each kind of wood has a model and a picture of its own. */
	private static final class Dinghy extends BoatRenderer {
		private final EntityRendererProvider.Context context;
		private final Map<Item, EntityRenderer<AbstractBoat, BoatRenderState>> woods = new HashMap<>();

		private Dinghy(EntityRendererProvider.Context context) {
			super(context, ModelLayers.OAK_BOAT);
			this.context = context;
			this.shadowRadius *= SCALE;
		}

		@Override
		public BoatRenderState createRenderState() {
			return new DinghyState();
		}

		@Override
		public void extractRenderState(AbstractBoat boat, BoatRenderState state, float partialTick) {
			super.extractRenderState(boat, state, partialTick);
			((DinghyState) state).wood = ((LittleBoat) boat).wood();
		}

		@Override
		public void submit(BoatRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			this.woods.computeIfAbsent(((DinghyState) state).wood, this::big).submit(state, pose, drawing, camera);
			pose.popPose();
		}

		/** How the game draws a normal boat of this wood. The creature has the same name as the item. */
		@SuppressWarnings("unchecked")
		private EntityRenderer<AbstractBoat, BoatRenderState> big(Item wood) {
			EntityRendererProvider<?> renderer = BuiltInClientRegistries.ENTITY_RENDERER.getValue(BuiltInRegistries.ITEM.getKey(wood));
			return renderer != null && renderer.create(this.context) instanceof AbstractBoatRenderer boat
				? boat : new BoatRenderer(this.context, ModelLayers.OAK_BOAT);
		}
	}

	private static final class Pad extends CushionRenderer {
		private Pad(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void submit(CushionRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}
	}

	private static final class Spear extends ThrownTridentRenderer {
		private Spear(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void submit(ThrownTridentRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}
	}

	/** The game's bobber and line, a sixteenth the size, from the hand of someone tiny. */
	private static final class Bobber extends FishingHookRenderer {
		private Bobber(EntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public void extractRenderState(FishingHook hook, FishingHookRenderState state, float partialTick) {
			super.extractRenderState(hook, state, partialTick);
			Player player = hook.getPlayerOwner();
			if (player != null) {
				// All of it is drawn a sixteenth the size, and the hand is where it is.
				state.lineOriginOffset = this.hand(player, partialTick).subtract(hook.getPosition(partialTick).add(0.0, 0.25 * SCALE, 0.0)).scale(1.0 / SCALE);
			}
		}

		@Override
		public void submit(FishingHookRenderState state, PoseStack pose, SubmitNodeCollector drawing, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(SCALE, SCALE, SCALE);
			super.submit(state, pose, drawing, camera);
			pose.popPose();
		}

		/** Where the rod ends, as the game works it out, by the size of who holds it. */
		private Vec3 hand(Player player, float partialTick) {
			int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
			if (!player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)) {
				side = -side;
			}
			double scale = player.getScale();
			if (this.entityRenderDispatcher.options.getCameraType().isFirstPerson() && player == Minecraft.getInstance().player) {
				float swing = Mth.sin(Mth.sqrt(player.getSwingAnimation(partialTick)) * Mth.PI);
				int fov = this.entityRenderDispatcher.options.fov().get();
				Vec3 tip = this.entityRenderDispatcher.camera.getNearPlane(fov).getPointOnPlane(side * 0.525F, -0.1F)
					.scale(960.0 / fov * scale).yRot(swing * 0.5F).xRot(-swing * 0.7F);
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
	}
}
