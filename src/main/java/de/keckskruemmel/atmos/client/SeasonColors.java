package de.keckskruemmel.atmos.client;

import de.keckskruemmel.atmos.sim.Season;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

public final class SeasonColors {
	private static final int STEPS = 48;
	private static final int[] AUTUMN = {0xE07B24, 0xC23B22, 0xE8B830, 0xD9822B};
	private static final int BARE = 0x8A7550, STRAW = 0xB8A65C, DULL = 0x9C9A78, FRESH = 0x78C850;
	private static volatile float shown = -1;

	private SeasonColors() {
	}

	static void tick(Minecraft mc) {
		float y = Season.clientYear;
		float step = y < 0 ? -1 : (float) Math.floor(y * STEPS) / STEPS;
		if (step == shown) {
			return;
		}
		shown = step;
		if (mc.level != null && mc.player != null) {
			SectionPos c = SectionPos.of(mc.player.blockPosition());
			int r = mc.options.getEffectiveRenderDistance() + 1;
			mc.levelRenderer.setBlocksDirty((c.x() - r) * 16, mc.level.getMinBuildHeight(), (c.z() - r) * 16, (c.x() + r) * 16 + 15, mc.level.getMaxBuildHeight() - 1, (c.z() + r) * 16 + 15);
		}
	}

	public static int foliage(int base, BlockPos pos) {
		float y = shown;
		if (y < 0) {
			return base;
		}
		int s = Season.of(y);
		float p = y * 4 - s;
		int autumn = AUTUMN[Math.floorMod((int) (pos.asLong() * 0x9E3779B97F4A7C15L >>> 40), AUTUMN.length)];
		return switch (s) {
			case Season.AUTUMN -> mix(base, autumn, smooth(p) * 0.85f);
			case Season.WINTER -> mix(mix(base, autumn, 0.85f), BARE, Math.min(1, p * 3) * 0.8f);
			case Season.SPRING -> mix(mix(base, BARE, 0.68f * (1 - smooth(Math.min(1, p * 2)))), FRESH, 0.3f * (1 - p));
			default -> base;
		};
	}

	public static int grass(int base) {
		float y = shown;
		if (y < 0) {
			return base;
		}
		int s = Season.of(y);
		float p = y * 4 - s;
		return switch (s) {
			case Season.AUTUMN -> mix(base, STRAW, smooth(p) * 0.35f);
			case Season.WINTER -> mix(mix(base, STRAW, 0.35f), DULL, Math.min(1, p * 3) * 0.5f);
			case Season.SPRING -> mix(mix(base, DULL, 0.5f * (1 - smooth(Math.min(1, p * 2)))), FRESH, 0.25f * (1 - p));
			default -> base;
		};
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (a & 0xFF000000) | r << 16 | g << 8 | bl;
	}
}
