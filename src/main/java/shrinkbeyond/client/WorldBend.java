package shrinkbeyond.client;

import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.FrustumIntersection;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import shrinkbeyond.giant.Bend;
import shrinkbeyond.giant.GiantSize;
import shrinkbeyond.mixin.client.ShadersAccessor;

/**
 * Curves the world away from a giant. The shaders that draw things in the world move every point, culling and the
 * crosshair do the same sum, and the sky stays where it is. The clouds curve around the world with everything else.
 */
public final class WorldBend {
	private static final String MAIN = "void main()";
	private static final String FUNCTION = """
		uniform float shrinkbeyond_curve;
		uniform vec3 shrinkbeyond_middle;

		// Around a bent world the fog only counts how far to the side something is, not how far down.
		vec3 shrinkbeyond_level(vec3 point) {
		    return shrinkbeyond_curve > 0.0 ? vec3(point.x, 0.0, point.z) : point;
		}

		vec3 shrinkbeyond_bend(vec3 point) {
		    if (shrinkbeyond_curve <= 0.0) {
		        return point;
		    }
		    vec3 spot = point - shrinkbeyond_middle;
		    float angle = min(3.14159, length(spot.xz) * shrinkbeyond_curve);
		    float stretch = (angle < 0.001 ? 1.0 : sin(angle) / angle) * (1.0 + spot.y * shrinkbeyond_curve);
		    float halfway = sin(angle * 0.5);
		    float drop = 2.0 * halfway * halfway / shrinkbeyond_curve;
		    return shrinkbeyond_middle + vec3(spot.x * stretch, spot.y * cos(angle) - drop, spot.z * stretch);
		}

		""";
	private static final String CLOUDS = "rendertype_clouds";
	/** The game hands the clouds over turned towards the camera already, so they are turned back first. */
	private static final String CLOUD_SPOT = "vec4 pos = ModelViewMat * vec4(Position, 1.0);";
	private static final String BENT_CLOUD_SPOT = CLOUD_SPOT + """

		    vec3 shrinkbeyond_flat = transpose(shrinkbeyond_view) * pos.xyz;
		    pos = vec4(shrinkbeyond_view * shrinkbeyond_bend(shrinkbeyond_flat), 1.0);
		""";
	private static final String CLOUD_COLOUR = "vertexColor = Color;";
	/** The sheet of clouds is square and not very big, so around a bent world it thins out before its edge shows. */
	private static final String FADED_CLOUD_COLOUR = CLOUD_COLOUR + """

		    if (shrinkbeyond_curve > 0.0) {
		        // Hardly at all while the world is hardly bent.
		        float shrinkbeyond_thinning = smoothstep(200.0, 370.0, length(shrinkbeyond_flat.xz));
		        vertexColor.a *= 1.0 - shrinkbeyond_thinning * min(1.0, shrinkbeyond_curve * 1200.0);
		    }
		""";
	/** How quickly the bend follows a change. */
	private static final double SETTLES_IN = 150.0;

	private static final float[] VIEW = new float[9];
	private static double curve;
	/** The spot on the ground the world curves away from. */
	private static Vec3 middle = Vec3.ZERO;
	private static double ground;
	private static double target;
	private static long lastFrame;

	private WorldBend() {
	}

	/** Whether this shader draws things that are somewhere in the world. */
	private static boolean isWorldShader(String name) {
		return name.equals("particle")
			|| name.startsWith("rendertype_") && !name.startsWith("rendertype_gui") && !name.equals("rendertype_clouds");
	}

	/** Adds the bend to the half of a shader that places points. */
	public static String patch(String name, String source) {
		if (name.equals(CLOUDS) && source.contains(MAIN) && source.contains(CLOUD_SPOT)) {
			return source.replace(CLOUD_SPOT, BENT_CLOUD_SPOT)
				.replace(CLOUD_COLOUR, FADED_CLOUD_COLOUR)
				.replace(MAIN, "uniform mat3 shrinkbeyond_view;\n" + FUNCTION + MAIN);
		}
		if (!isWorldShader(name) || !source.contains(MAIN)) {
			return source;
		}
		String bent = source
			.replace("ModelViewMat * vec4(Position, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(Position), 1.0)")
			.replace("ModelViewMat * vec4(pos, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(pos), 1.0)")
			.replace("ModelViewMat * vec4(Position + Normal, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(Position + Normal), 1.0)")
			.replace("fog_distance(pos, FogShape)", "fog_distance(shrinkbeyond_level(pos), FogShape)")
			.replace("fog_distance(Position, FogShape)", "fog_distance(shrinkbeyond_level(Position), FogShape)");
		return bent.equals(source) ? source : bent.replace(MAIN, FUNCTION + MAIN);
	}

	/** Called before the world is drawn. */
	static void begin(Camera camera) {
		Entity entity = camera.getEntity();
		float partialTick = camera.getPartialTickTime();
		Vec3 feet = entity.getPosition(partialTick);
		long now = Util.getMillis();
		double step = Math.min(1.0, (now - lastFrame) / SETTLES_IN);
		lastFrame = now;

		double wanted = Bend.curveFor(entity.level(), GiantSize.scaleOf(entity));
		if (wanted != target) {
			target = wanted;
			// Other parts of the world are in view now.
			Minecraft.getInstance().levelRenderer.needsUpdate();
		}
		// Whoever arrives from another world sees this one the way it is from the first moment.
		if (curve == 0.0 || TravelView.isActive()) {
			ground = feet.y;
		}
		curve = TravelView.isActive() ? wanted : curve + (wanted - curve) * step;
		if (wanted == 0.0 && curve < 1.0E-5) {
			curve = 0.0;
			return;
		}
		// Jumping must not move the ground, so it only counts when standing on something or going down.
		double floor = entity.onGround() ? feet.y : Math.min(ground, feet.y);
		ground += (floor - ground) * step;
		middle = new Vec3(feet.x, ground, feet.z);
		new Matrix3f().rotation(camera.rotation().conjugate(new Quaternionf())).get(VIEW);
		upload(curve, middle.subtract(camera.getPosition()));
	}

	/** How far to the side of the giant this spot is. */
	static double behind(Vec3 camera) {
		return curve <= 0.0 ? 0.0 : camera.subtract(middle).horizontalDistance();
	}

	public static boolean isCurved() {
		return curve > 0.0;
	}

	/** The middle of the ball the world looks like right now, or null while it is flat. */
	@Nullable
	static Vec3 planet() {
		return curve <= 0.0 ? null : middle.subtract(0.0, 1.0 / curve, 0.0);
	}

	/** The radius of that ball in blocks. */
	static double radius() {
		return 1.0 / curve;
	}

	/** Called when the world is done, because the same shaders also draw the screens. */
	static void end() {
		if (curve > 0.0) {
			upload(0.0, Vec3.ZERO);
		}
	}

	static void reset() {
		end();
		curve = 0.0;
		target = 0.0;
	}

	private static void upload(double curve, Vec3 middle) {
		int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		for (ShaderInstance shader : ((ShadersAccessor) Minecraft.getInstance().gameRenderer).shrinkbeyond$getShaders().values()) {
			boolean clouds = shader.getName().equals(CLOUDS);
			if (!clouds && !isWorldShader(shader.getName())) {
				continue;
			}
			int program = shader.getId();
			GL20.glUseProgram(program);
			if (clouds) {
				GL20.glUniformMatrix3fv(GL20.glGetUniformLocation(program, "shrinkbeyond_view"), false, VIEW);
			}
			GL20.glUniform1f(GL20.glGetUniformLocation(program, "shrinkbeyond_curve"), (float) curve);
			GL20.glUniform3f(GL20.glGetUniformLocation(program, "shrinkbeyond_middle"), (float) middle.x, (float) middle.y, (float) middle.z);
		}
		GL20.glUseProgram(current);
	}

	/** Whether a box that looked out of view is in view after bending it. */
	public static boolean isVisible(
		FrustumIntersection view, double cameraX, double cameraY, double cameraZ,
		double minX, double minY, double minZ, double maxX, double maxY, double maxZ
	) {
		if (curve <= 0.0) {
			return false;
		}
		double lowX = Double.MAX_VALUE;
		double lowY = Double.MAX_VALUE;
		double lowZ = Double.MAX_VALUE;
		double highX = -Double.MAX_VALUE;
		double highY = -Double.MAX_VALUE;
		double highZ = -Double.MAX_VALUE;
		for (int corner = 0; corner < 8; corner++) {
			Vec3 spot = new Vec3((corner & 1) == 0 ? minX : maxX, (corner & 2) == 0 ? minY : maxY, (corner & 4) == 0 ? minZ : maxZ);
			Vec3 bent = Bend.bend(spot.subtract(middle), curve).add(middle);
			lowX = Math.min(lowX, bent.x);
			lowY = Math.min(lowY, bent.y);
			lowZ = Math.min(lowZ, bent.z);
			highX = Math.max(highX, bent.x);
			highY = Math.max(highY, bent.y);
			highZ = Math.max(highZ, bent.z);
		}
		// A little extra, because the sides of the box curve out between the corners.
		return view.testAab(
			(float) (lowX - cameraX - 1.0), (float) (lowY - cameraY - 1.0), (float) (lowZ - cameraZ - 1.0),
			(float) (highX - cameraX + 1.0), (float) (highY - cameraY + 1.0), (float) (highZ - cameraZ + 1.0)
		);
	}

	/** What the player looks at while the world is bent, or null when it is not. */
	@Nullable
	public static HitResult pick(Entity entity, double range, float partialTick, boolean fluids) {
		if (curve <= 0.0 || !entity.level().isClientSide || entity != Minecraft.getInstance().getCameraEntity()) {
			return null;
		}
		Vec3 eye = entity.getEyePosition(partialTick);
		Vec3 view = entity.getViewVector(partialTick);
		Vec3 from = eye;
		for (double far = 0.0; far < range; far += Bend.PIECE) {
			Vec3 seen = eye.add(view.scale(Math.min(range, far + Bend.PIECE)));
			// The eye itself does not move, only where the line goes from there.
			Vec3 to = Bend.unbend(seen.subtract(middle), curve).add(middle);
			BlockHitResult hit = entity.level().clip(new ClipContext(
				from, to, ClipContext.Block.OUTLINE, fluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, entity
			));
			if (hit.getType() != HitResult.Type.MISS) {
				return hit;
			}
			from = to;
		}
		return BlockHitResult.miss(from, Direction.getNearest(view.x, view.y, view.z), BlockPos.containing(from));
	}

	/**
	 * The same for creatures and friends, which the game only looks for along a straight line.
	 *
	 * @param straight what the game found
	 * @return what is under the crosshair instead, or null to leave it at that
	 */
	@Nullable
	public static HitResult pickEntity(Entity entity, double blockRange, double entityRange, float partialTick, HitResult straight) {
		if (curve <= 0.0 || entity != Minecraft.getInstance().getCameraEntity()) {
			return null;
		}
		Vec3 eye = entity.getEyePosition(partialTick);
		double range = Math.max(blockRange, entityRange);
		EntityHitResult found = Bend.pickEntity(entity, eye, entity.getViewVector(partialTick), range, middle, curve);
		if (found != null) {
			return within(found, eye, entityRange);
		}
		// What is only in the way of the straight line is somewhere else on screen.
		return straight instanceof EntityHitResult ? within(entity.pick(range, partialTick, false), eye, blockRange) : null;
	}

	/** Too far away to touch counts as nothing, as the game has it. */
	private static HitResult within(HitResult hit, Vec3 eye, double range) {
		Vec3 at = hit.getLocation();
		if (at.closerThan(eye, range)) {
			return hit;
		}
		return BlockHitResult.miss(at, Direction.getNearest(at.x - eye.x, at.y - eye.y, at.z - eye.z), BlockPos.containing(at));
	}
}
