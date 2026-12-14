package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/** Draws simple coloured shapes into the world that shine by themselves. All positions are relative to the camera. */
final class Glow {
	private Glow() {
	}

	/** @param light whether to add to the colours behind instead of covering them */
	static void draw(boolean light, boolean throughWalls, Consumer<BufferBuilder> shapes) {
		Brush.draw(light ? Brush.Mix.LIGHT : Brush.Mix.GLASS, throughWalls ? Brush.Place.FRONT : Brush.Place.BEHIND, shapes);
	}

	/** A flat strip between two points that always faces the camera. */
	static void streak(BufferBuilder buffer, Vec3 from, Vec3 to, double fromWidth, double toWidth, int fromColour, int toColour) {
		Vec3 side = from.cross(to.subtract(from)).normalize();
		corner(buffer, from.add(side.scale(fromWidth)), fromColour);
		corner(buffer, from.subtract(side.scale(fromWidth)), fromColour);
		corner(buffer, to.subtract(side.scale(toWidth)), toColour);
		corner(buffer, to.add(side.scale(toWidth)), toColour);
	}

	static void corner(BufferBuilder buffer, Vec3 at, int colour) {
		buffer.addVertex((float) at.x, (float) at.y, (float) at.z).setColor(colour);
	}

	static int colour(int rgb, double alpha) {
		return (int) (Math.clamp(alpha, 0.0, 1.0) * 255.0) << 24 | rgb;
	}
}
