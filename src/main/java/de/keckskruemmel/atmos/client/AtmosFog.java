package de.keckskruemmel.atmos.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.Mth;
import org.joml.Vector4f;

public final class AtmosFog {
	public static final String WEATHER = "atmos:weather";
	public static final float CLEAR = 1000;
	private static final float START = 0.08f;
	private static final float SMOOTHING = 0.04f;
	private static final Map<String, Float> SOURCES = new HashMap<>();
	private static float thickness;
	public static float glow;

	private AtmosFog() {
	}

	public static float visibility(float density) {
		float d = Math.max(0, Math.min(1, density));
		return d < 0.01f ? CLEAR : 24 + 200 * (1 - d) * (1 - d);
	}

	public static void set(String source, float blocks) {
		if (blocks >= CLEAR) {
			SOURCES.remove(source);
		} else {
			SOURCES.put(source, Math.max(8, blocks));
		}
	}

	public static void clear(String source) {
		SOURCES.remove(source);
	}

	public static float visibility() {
		return thickness < 1 / CLEAR ? CLEAR : 1 / thickness;
	}

	static void tick() {
		float target = 0;
		for (float v : SOURCES.values()) {
			target = Math.max(target, 1 / v);
		}
		thickness += (target - thickness) * SMOOTHING;
	}

	static void reset() {
		SOURCES.clear();
		thickness = glow = 0;
	}

	public static void tint(Vector4f color) {
		float vis = visibility();
		if (vis >= CLEAR) {
			return;
		}
		float amount = 0.7f * (1 - Math.min(1, (vis - 24) / 300));
		float grey = Math.min(1, 0.3f * color.x + 0.59f * color.y + 0.11f * color.z + 0.08f);
		color.set(Mth.lerp(amount, color.x, grey * 0.97f), Mth.lerp(amount, color.y, grey), Mth.lerp(amount, color.z, grey * 1.02f), color.w);
		if (glow > 0) {
			float k = 1 + 0.7f * glow;
			color.set(Math.min(0.95f, color.x * k), Math.min(0.95f, color.y * k), Math.min(0.97f, color.z * k), color.w);
		}
	}

	public static boolean apply(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog event) {
		float vis = visibility();
		if (vis >= CLEAR || event.getFarPlaneDistance() <= vis) {
			return false;
		}
		event.setFarPlaneDistance(vis);
		event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), vis * START));
		return true;
	}
}
