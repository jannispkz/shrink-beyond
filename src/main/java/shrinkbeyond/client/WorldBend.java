package shrinkbeyond.client;

import java.util.Set;
import net.minecraft.util.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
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
import shrinkbeyond.giant.Bend;
import shrinkbeyond.giant.GiantSize;

/**
 * Curves the world away from a giant. The shaders that draw things in the world move every point, culling and the
 * crosshair do the same sum, and the sky stays where it is. The clouds curve around the world with everything else.
 */
public final class WorldBend {
	private static final String MAIN = "void main()";
	private static final Set<String> WORLD = Set.of(
		"block.vsh", "clouds.vsh", "debug_point.vsh", "entity.vsh", "glint.vsh", "item.vsh", "particle.vsh", "terrain.vsh", "text.vsh", "world_border.vsh"
	);
	private static final String FUNCTION = """
		#include <minecraft:globals.glsl>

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
	private static final String CLOUD_SPOT = "* CellSize) + CloudOffset;";
	private static final String CLOUD_COLOUR = "* CloudColor;";
	/** The sheet of clouds reaches far, and around a bent world it thins out before it would wrap around to the other side. */
	private static final String FADED_CLOUD_COLOUR = CLOUD_COLOUR + """

		    if (shrinkbeyond_curve > 0.0) {
		        // Hardly at all while the world is hardly bent.
		        float shrinkbeyond_thinning = smoothstep(200.0, 370.0, length(shrinkbeyond_flat.xz));
		        vertexColor.a *= 1.0 - shrinkbeyond_thinning * min(1.0, shrinkbeyond_curve * 1200.0);
		    }
		""";
	/** How quickly the bend follows a change. */
	private static final double SETTLES_IN = 150.0;

	private static double curve;
	/** The spot on the ground the world curves away from. */
	private static Vec3 middle = Vec3.ZERO;
	private static double ground;
	private static double target;
	private static long lastFrame;

	private WorldBend() {
	}

	/** Whether this file places the points of things that are somewhere in the world. */
	static boolean isWorldShader(String path) {
		String name = path.substring(path.lastIndexOf('/') + 1);
		return path.startsWith("shaders/core/") && name.endsWith(".vsh") && (name.startsWith("rendertype_") || WORLD.contains(name));
	}

	/** Adds the bend to the half of a shader that places points. */
	public static String patch(String path, String source) {
		if (!isWorldShader(path) || !source.contains(MAIN)) {
			return source;
		}
		String bent = path.endsWith("/clouds.vsh")
			? source.replace(CLOUD_SPOT, CLOUD_SPOT + "\n    vec3 shrinkbeyond_flat = pos;\n    pos = shrinkbeyond_bend(pos);").replace(CLOUD_COLOUR, FADED_CLOUD_COLOUR)
			: source
				.replace("ModelViewMat * vec4(Position, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(Position), 1.0)")
				.replace("ModelViewMat * vec4(pos, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(pos), 1.0)")
				.replace("ModelViewMat * vec4(Position + Normal, 1.0)", "ModelViewMat * vec4(shrinkbeyond_bend(Position + Normal), 1.0)")
				.replace("_distance(pos)", "_distance(shrinkbeyond_level(pos))")
				.replace("_distance(Position)", "_distance(shrinkbeyond_level(Position))");
		return bent.equals(source) ? source : bent.replace(MAIN, FUNCTION + MAIN);
	}

	/** Called before the world is drawn. */
	static void begin(Camera camera, float partialTick) {
		Entity entity = camera.entity();
		Vec3 feet = entity.getPosition(partialTick);
		long now = Util.getMillis();
		double step = Math.min(1.0, (now - lastFrame) / SETTLES_IN);
		lastFrame = now;

		double wanted = Bend.curveFor(entity.level(), GiantSize.scaleOf(entity));
		if (wanted != target) {
			target = wanted;
			// Other parts of the world are in view now.
			Minecraft.getInstance().levelRenderer.sectionOcclusionGraph().invalidate();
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
	}

	/** How much it bends, which is one over the radius of the ball. */
	static double curve() {
		return curve;
	}

	/** The spot it bends away from, as seen from the camera. */
	static Vec3 middle(Vec3 camera) {
		return middle.subtract(camera);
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

	static void reset() {
		curve = 0.0;
		target = 0.0;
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
		if (curve <= 0.0 || !entity.level().isClientSide() || entity != Minecraft.getInstance().getCameraEntity()) {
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
		return BlockHitResult.miss(from, Direction.getApproximateNearest(view.x, view.y, view.z), BlockPos.containing(from));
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
		return BlockHitResult.miss(at, Direction.getApproximateNearest(at.x - eye.x, at.y - eye.y, at.z - eye.z), BlockPos.containing(at));
	}
}
