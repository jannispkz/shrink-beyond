package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.GiantLooks;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.net.Network;
import shrinkbeyond.size.TinyNameTag;

/**
 * The biggest giants as everyone sees them where the game itself does not show them: walking far away, taller than the
 * clouds, and going up into the sky for a while after they jumped off the world.
 */
public final class Titans {
	/** The model of a player is this much smaller than what they bump into. */
	private static final float MODEL = 0.9375F;
	private static final int LEAVING_TICKS = 140;
	/** How many ticks pass between two messages about where a giant is. */
	private static final float BETWEEN = 2.0F;

	private static final Map<UUID, Titan> TITANS = new HashMap<>();
	@Nullable
	private static PlayerModel<LivingEntity> wide;
	@Nullable
	private static PlayerModel<LivingEntity> slim;

	private static final class Titan {
		private Vec3 from;
		private Vec3 spot;
		private float fromYaw;
		private float yaw;
		private float scale;
		private long heardAt;
		/** When they took off, or 0 while they are on the ground. */
		private long jumpedAt;
		/** How far the legs have swung, and how hard they are swinging. */
		private float walked;
		private float pace;
		private float fromWalked;
		private float fromPace;

		private Titan(Network.Titan first, long now) {
			this.from = this.spot = new Vec3(first.x(), first.y(), first.z());
			this.fromYaw = this.yaw = first.yaw();
			this.scale = first.scale();
			this.heardAt = now;
		}

		private void walkTo(Network.Titan next, long now) {
			this.from = this.spot;
			this.fromYaw = this.yaw;
			this.fromWalked = this.walked;
			this.fromPace = this.pace;
			this.spot = new Vec3(next.x(), next.y(), next.z());
			this.yaw = next.yaw();
			this.scale = next.scale();
			this.heardAt = now;
			// The same long, slow steps the game gives giants up close.
			float speed = Math.min(1.0F, (float) (this.spot.subtract(this.from).horizontalDistance() / BETWEEN / this.scale * 4.0 * Math.sqrt(this.scale)));
			this.pace += (speed - this.pace) * 0.4F;
			this.walked += this.pace * BETWEEN / (float) Math.sqrt(this.scale);
		}
	}

	private Titans() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
				draw(event.getCamera().getPosition(), event.getPartialTick());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> TITANS.clear());
	}

	public static void update(Network.Titan titan) {
		Minecraft client = Minecraft.getInstance();
		if (titan.state() == Network.Titan.GONE || client.level == null) {
			TITANS.remove(titan.id());
			return;
		}
		long now = client.level.getGameTime();
		Titan known = TITANS.get(titan.id());
		if (known == null || known.jumpedAt != 0) {
			known = new Titan(titan, now);
			TITANS.put(titan.id(), known);
		} else {
			known.walkTo(titan, now);
		}
		if (titan.state() == Network.Titan.JUMPED) {
			known.jumpedAt = now;
		}
	}

	private static void draw(Vec3 camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		if (TITANS.isEmpty() || client.level == null || client.getConnection() == null || client.level.dimension() != Level.OVERWORLD) {
			return;
		}
		long now = client.level.getGameTime();
		TITANS.values().removeIf(titan -> titan.jumpedAt != 0 && now - titan.jumpedAt > LEAVING_TICKS);

		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		float fogStart = RenderSystem.getShaderFogStart();
		float fogEnd = RenderSystem.getShaderFogEnd();
		// Like a mountain on a clear day, they can be seen from far away.
		RenderSystem.setShaderFogStart(100000.0F);
		RenderSystem.setShaderFogEnd(200000.0F);
		TITANS.forEach((id, titan) -> {
			// Nobody sees themselves that way, and whoever is close enough is shown by the game.
			if (client.player != null && id.equals(client.player.getUUID()) || titan.jumpedAt == 0 && client.level.getPlayerByUUID(id) != null) {
				return;
			}
			double since = titan.jumpedAt == 0 ? 0.0 : Math.max(0.0, now - titan.jumpedAt + partialTick);
			float along = Mth.clamp((now - titan.heardAt + partialTick) / BETWEEN, 0.0F, 1.0F);
			Vec3 spot = titan.from.lerp(titan.spot, along);
			float size = titan.scale * MODEL;
			PlayerInfo info = client.getConnection().getPlayerInfo(id);
			PlayerSkin skin = info == null ? DefaultPlayerSkin.get(id) : info.getSkin();
			PlayerModel<LivingEntity> model = model(skin.model());
			swing(model, Mth.lerp(along, titan.fromWalked, titan.walked), titan.jumpedAt == 0 ? Mth.lerp(along, titan.fromPace, titan.pace) : 0.0F);

			PoseStack stack = new PoseStack();
			stack.translate(spot.x - camera.x, spot.y - camera.y + 0.04 * since * since, spot.z - camera.z);
			stack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(along, titan.fromYaw, titan.yaw)));
			stack.scale(-size, -size, size);
			stack.translate(0.0F, -1.501F, 0.0F);
			RenderType type = RenderType.entityCutoutNoCull(skin.texture());
			model.renderToBuffer(stack, buffers.getBuffer(type), LightTexture.pack(0, 15), OverlayTexture.NO_OVERLAY);
			buffers.endBatch(type);
			if (info != null && titan.jumpedAt == 0 && Minecraft.renderNames()) {
				name(info, spot.subtract(camera), titan.scale, buffers);
			}
		});
		RenderSystem.setShaderFogStart(fogStart);
		RenderSystem.setShaderFogEnd(fogEnd);
	}

	/** Their name over their head, the same as the game shows it when they are close enough. */
	private static void name(PlayerInfo info, Vec3 feet, float scale, MultiBufferSource.BufferSource buffers) {
		Minecraft client = Minecraft.getInstance();
		PlayerTeam team = info.getTeam();
		if (team != null) {
			boolean ours = client.player != null && client.player.getTeam() != null && team.isAlliedTo(client.player.getTeam());
			Team.Visibility shown = team.getNameTagVisibility();
			if (shown == Team.Visibility.NEVER || shown == Team.Visibility.HIDE_FOR_OTHER_TEAMS && !ours
				|| shown == Team.Visibility.HIDE_FOR_OWN_TEAM && ours) {
				return;
			}
		}
		Component name = PlayerTeam.formatNameForTeam(team, Component.literal(info.getProfile().getName()));
		Entity reader = client.getCameraEntity();
		double letters = GiantLooks.letters(scale, reader == null ? 1.0 : GiantSize.scaleOf(reader));
		float size = (float) (0.025 * letters);
		PoseStack stack = new PoseStack();
		stack.translate(feet.x, feet.y + TinyNameTag.height(1.8 * scale, scale, letters), feet.z);
		stack.mulPose(client.getEntityRenderDispatcher().cameraOrientation());
		stack.scale(size, -size, size);
		int behind = (int) (client.options.getBackgroundOpacity(0.25F) * 255.0F) << 24;
		client.font.drawInBatch(
			name, -client.font.width(name) / 2.0F, 0.0F, -1, false, stack.last().pose(), buffers, Font.DisplayMode.NORMAL, behind, LightTexture.pack(15, 15)
		);
		buffers.endBatch();
	}

	/** Arms and legs the way the game swings them for someone walking. */
	private static void swing(PlayerModel<LivingEntity> model, float walked, float pace) {
		float legs = Mth.cos(walked * 0.6662F) * 1.4F * pace;
		model.rightLeg.xRot = legs;
		model.leftLeg.xRot = -legs;
		model.rightArm.xRot = -legs * 0.5F;
		model.leftArm.xRot = legs * 0.5F;
		model.rightPants.copyFrom(model.rightLeg);
		model.leftPants.copyFrom(model.leftLeg);
		model.rightSleeve.copyFrom(model.rightArm);
		model.leftSleeve.copyFrom(model.leftArm);
	}

	private static PlayerModel<LivingEntity> model(PlayerSkin.Model shape) {
		if (wide == null) {
			wide = bake(false);
			slim = bake(true);
		}
		return shape == PlayerSkin.Model.SLIM ? slim : wide;
	}

	private static PlayerModel<LivingEntity> bake(boolean thinArms) {
		PlayerModel<LivingEntity> model = new PlayerModel<>(
			Minecraft.getInstance().getEntityModels().bakeLayer(thinArms ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), thinArms
		);
		model.young = false;
		return model;
	}
}
