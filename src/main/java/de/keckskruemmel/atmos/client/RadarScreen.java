package de.keckskruemmel.atmos.client;

import com.mojang.blaze3d.platform.NativeImage;
import de.keckskruemmel.atmos.Atmos;
import de.keckskruemmel.atmos.net.RadarPayload;
import de.keckskruemmel.atmos.net.RadarRequestPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public class RadarScreen extends Screen {
	private static final int[] SCALES = {4, 8, 16, 32, 64};
	private static final int[] RAIN = {0x04E9E7, 0x019FF4, 0x0300F4, 0x02FD02, 0x01C501, 0x008E00, 0xFDF802, 0xE5BC00, 0xFD9500, 0xFD0000,
			0xD40000, 0xBC0000, 0xF800FD, 0x9854C6, 0xFDFDFD};
	private static final int[] SNOW = {0xB8E0FF, 0x9ED2FF, 0x7FBFFF, 0x6AAEFF, 0x5090FF, 0x3F7FFF, 0x3366E6, 0x2E4FD9, 0x4A3CC6, 0x5E2EB3,
			0x8A35C9, 0xC040FF, 0xE08CFF, 0xF2C6FF, 0xFFFFFF};
	private static final int[] TERRAIN = {0xFF121922, 0xFF0A1424, 0xFF0D1B2E, 0xFF13263C, 0xFF3A382C, 0xFF1E291E, 0xFF172318, 0xFF372F22,
			0xFF3B4148, 0xFF2C2D2E, 0xFF132519, 0xFF1B251F};
	private static final int COAST = 0xFF4F6A88, RING = 0x5578A0C0, SPOKE = 0x2878A0C0, LABEL = 0xFF8FA6BF;
	private static final int[] FRONT_COLORS = {0xC03A7BFF, 0xC0FF4545, 0xC0B050FF};
	private static final int TEX = 256;
	private static final ResourceLocation TEXTURE = Atmos.id("radar_screen");

	final BlockPos pos;
	private RadarPayload data;
	private byte[] terrain = new byte[0];
	private int terrainScale;
	private int scale;
	private int ticks;
	private int left, top, mapPx;
	private DynamicTexture texture;

	RadarScreen(RadarPayload data) {
		super(Component.translatable("atmos.radar.title"));
		this.pos = data.pos();
		this.scale = data.scale();
		update(data);
	}

	void update(RadarPayload payload) {
		data = payload;
		if (payload.terrain().length > 0) {
			terrain = payload.terrain();
			terrainScale = payload.scale();
		}
		paint();
	}

	@Override
	protected void init() {
		mapPx = Math.max(128, Math.min(height - 16, width - 190));
		left = 12;
		top = (height - mapPx) / 2;
		int bx = left + mapPx - 46, by = top + 4;
		addRenderableWidget(Button.builder(Component.literal("-"), b -> zoom(1)).bounds(bx, by, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal("+"), b -> zoom(-1)).bounds(bx + 22, by, 20, 20).build());
	}

	private void zoom(int dir) {
		int i = 0;
		while (i < SCALES.length - 1 && SCALES[i] < scale) {
			i++;
		}
		scale = SCALES[Math.max(0, Math.min(SCALES.length - 1, i + dir))];
		request();
	}

	private void request() {
		de.keckskruemmel.atmos.net.AtmosNet.sendToServer(new RadarRequestPayload(pos, scale, terrain.length == 0 || terrainScale != scale));
	}

	@Override
	public void tick() {
		if (++ticks % 40 == 0) {
			request();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		if (texture != null) {
			minecraft.getTextureManager().release(TEXTURE);
			texture = null;
		}
	}

	private static int echo(float v, int flags, float grain) {
		if (v < 0.05f) {
			return 0;
		}
		float dbz = 5 + 55 * v + grain * 3;
		if (dbz < 8) {
			return 0;
		}
		if ((flags & RadarPayload.FLAG_HAIL) != 0) {
			dbz += 5;
		}
		dbz = Math.min(dbz, 72);
		int[] table = (flags & RadarPayload.FLAG_SNOW) != 0 ? SNOW : RAIN;
		float f = Mth.clamp((dbz - 5) / 5, 0, table.length - 1.001f);
		int i = (int) f;
		int c = SeasonColors.mix(table[i], table[i + 1], f - i);
		int alpha = dbz < 20 ? 0x99 : 0xE6;
		return alpha << 24 | c & 0xFFFFFF;
	}

	private float value(int x, int y) {
		int n = data.size();
		x = Mth.clamp(x, 0, n - 1);
		y = Mth.clamp(y, 0, n - 1);
		return (data.precip()[y * n + x] & 0xFF) / 210f;
	}

	private static int abgr(int argb) {
		return argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF;
	}

	private void paint() {
		if (texture == null) {
			texture = new DynamicTexture(TEX, TEX, false);
			net.minecraft.client.Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
		}
		NativeImage img = texture.getPixels();
		int n = data.size(), tn = (int) Math.round(Math.sqrt(terrain.length));
		boolean map = tn > 0 && terrainScale == data.scale();
		double blocksPerTexel = (double) data.scale() * n / TEX;
		for (int ty = 0; ty < TEX; ty++) {
			for (int tx = 0; tx < TEX; tx++) {
				int base = TERRAIN[0];
				if (map) {
					int mx = tx * tn / TEX, my = ty * tn / TEX;
					int k = terrain[my * tn + mx];
					base = TERRAIN[Math.max(0, Math.min(TERRAIN.length - 1, k))];
					if (water(k) && (!water(cell(mx + 1, my, tn)) || !water(cell(mx - 1, my, tn)) || !water(cell(mx, my + 1, tn)) || !water(cell(mx, my - 1, tn)))
							&& edge(tx, ty, mx, my, tn)) {
						base = COAST;
					}
				}
				float gx = (tx + 0.5f) * n / TEX - 0.5f, gy = (ty + 0.5f) * n / TEX - 0.5f;
				int x0 = Mth.floor(gx), y0 = Mth.floor(gy);
				float fx = gx - x0, fy = gy - y0;
				float v = Mth.lerp(fy, Mth.lerp(fx, value(x0, y0), value(x0 + 1, y0)), Mth.lerp(fx, value(x0, y0 + 1), value(x0 + 1, y0 + 1)));
				int fl = data.flags()[Mth.clamp(Math.round(gy), 0, n - 1) * n + Mth.clamp(Math.round(gx), 0, n - 1)];
				long wx = Math.round(data.cx() + (tx - TEX / 2) * blocksPerTexel), wz = Math.round(data.cz() + (ty - TEX / 2) * blocksPerTexel);
				float grain = grain(wx, wz) * (v < 0.25f ? 1.6f : 0.8f);
				int c = echo(v, fl, grain);
				img.setPixelRGBA(tx, ty, abgr(c == 0 ? base : blend(base, c)));
			}
		}
		texture.upload();
	}

	private static boolean water(int k) {
		return k >= RadarPayload.TERRAIN_DEEP && k <= RadarPayload.TERRAIN_RIVER;
	}

	private int cell(int x, int y, int tn) {
		return x < 0 || y < 0 || x >= tn || y >= tn ? terrain[Mth.clamp(y, 0, tn - 1) * tn + Mth.clamp(x, 0, tn - 1)] : terrain[y * tn + x];
	}

	private boolean edge(int tx, int ty, int mx, int my, int tn) {
		int s = TEX / tn;
		int lx = tx - mx * s, ly = ty - my * s;
		return lx == s - 1 && !water(cell(mx + 1, my, tn)) || lx == 0 && !water(cell(mx - 1, my, tn))
				|| ly == s - 1 && !water(cell(mx, my + 1, tn)) || ly == 0 && !water(cell(mx, my - 1, tn));
	}

	private static float grain(long x, long z) {
		long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
		h ^= h >>> 29;
		h *= 0xBF58476D1CE4E5B9L;
		h ^= h >>> 32;
		return ((h & 0xFFFF) / 32767.5f) - 1;
	}

	private static int blend(int base, int over) {
		float a = (over >>> 24) / 255f;
		return 0xFF000000 | SeasonColors.mix(base, over, a) & 0xFFFFFF;
	}

	private double pixelsPerBlock() {
		return (double) mapPx / (data.scale() * data.size());
	}

	private int sx(double wx) {
		return left + mapPx / 2 + (int) Math.round((wx - data.cx()) * pixelsPerBlock());
	}

	private int sz(double wz) {
		return top + mapPx / 2 + (int) Math.round((wz - data.cz()) * pixelsPerBlock());
	}

	private void line(GuiGraphics g, int x0, int y0, int x1, int y1, int w, int color, int dash) {
		double dx = x1 - x0, dy = y1 - y0, t0 = 0, t1 = 1;
		double[] p = {-dx, dx, -dy, dy}, q = {x0 - left, left + mapPx - x0, y0 - top, top + mapPx - y0};
		for (int i = 0; i < 4; i++) {
			if (p[i] == 0) {
				if (q[i] < 0) {
					return;
				}
			} else if (p[i] < 0) {
				t0 = Math.max(t0, q[i] / p[i]);
			} else {
				t1 = Math.min(t1, q[i] / p[i]);
			}
		}
		if (t0 > t1) {
			return;
		}
		double len = Math.hypot(dx, dy), from = t0 * len, to = t1 * len;
		g.pose().pushPose();
		g.pose().translate(x0, y0, 0);
		g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.atan2(dy, dx)));
		if (dash <= 0) {
			g.fill((int) from, 0, (int) to + 1, w, color);
		} else {
			for (double d = Math.floor(from / (dash * 2)) * dash * 2; d < to; d += dash * 2) {
				int a = (int) Math.max(d, from), b = (int) Math.min(d + dash, to + 1);
				if (b > a) {
					g.fill(a, 0, b, w, color);
				}
			}
		}
		g.pose().popPose();
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		g.fill(left - 2, top - 2, left + mapPx + 2, top + mapPx + 2, 0xFF3A4656);
		g.enableScissor(left, top, left + mapPx, top + mapPx);
		g.blit(TEXTURE, left, top, mapPx, mapPx, 0, 0, TEX, TEX, TEX, TEX);
		drawRings(g);
		for (RadarPayload.FrontLine f : data.fronts()) {
			int color = FRONT_COLORS[Math.max(0, Math.min(2, f.type()))];
			for (int i = 0; i + 1 < f.xs().length; i++) {
				line(g, sx(f.xs()[i]), sz(f.zs()[i]), sx(f.xs()[i + 1]), sz(f.zs()[i + 1]), 1, color, f.type() == 2 ? 0 : 5);
			}
		}
		drawMarkers(g);
		drawSweep(g);
		int cx = left + mapPx / 2, cy = top + mapPx / 2;
		for (int row = 0; row < 4; row++) {
			g.fill(cx - row, cy - 2 + row, cx + row + 1, cy - 1 + row, 0xFFFFFFFF);
		}
		drawLegend(g);
		g.drawString(font, Component.translatable("atmos.radar.product"), left + 4, top + mapPx - 11, LABEL);
		g.disableScissor();
		drawPanel(g);
		super.render(g, mouseX, mouseY, partial);
	}

	private void drawRings(GuiGraphics g) {
		int cx = left + mapPx / 2, cy = top + mapPx / 2;
		double radius = data.scale() * data.size() / 2.0;
		int step = 250;
		for (int s : new int[]{250, 500, 1000, 2000, 4000, 8000}) {
			if (radius / s >= 3) {
				step = s;
			}
		}
		for (int d = step; d <= radius * 1.42; d += step) {
			int r = (int) Math.round(d * pixelsPerBlock());
			int dashes = Math.max(24, (int) (r * Math.PI / 4));
			for (int i = 0; i < dashes; i++) {
				double a = i * Math.PI * 2 / dashes, b = (i + 0.2) * Math.PI * 2 / dashes;
				line(g, cx + (int) Math.round(Math.cos(a) * r), cy + (int) Math.round(Math.sin(a) * r),
						cx + (int) Math.round(Math.cos(b) * r), cy + (int) Math.round(Math.sin(b) * r), 1, RING, 0);
			}
			String label = d >= 1000 ? (d / 1000.0 == Math.floor(d / 1000.0) ? (d / 1000) + " km" : String.format("%.1f km", d / 1000.0)) : d + " m";
			g.drawString(font, label, cx + (int) (r * 0.71) + 2, cy - (int) (r * 0.71) - 9, LABEL, false);
		}
		for (int k = 0; k < 12; k++) {
			double a = k * Math.PI / 6;
			line(g, cx, cy, cx + (int) (Math.cos(a) * mapPx), cy + (int) (Math.sin(a) * mapPx), 1, SPOKE, 0);
		}
		g.drawString(font, "N", cx - 2, top + 16, 0xFFC0CCDA);
	}

	private void drawSweep(GuiGraphics g) {
		int cx = left + mapPx / 2, cy = top + mapPx / 2, r = (int) (mapPx * 0.72);
		double a = (System.currentTimeMillis() % 6000) / 6000.0 * Math.PI * 2;
		for (int i = 18; i >= 1; i--) {
			double b = a - i * 0.025;
			int alpha = (int) (0x50 * (1 - i / 19.0));
			line(g, cx, cy, cx + (int) (Math.cos(b) * r), cy + (int) (Math.sin(b) * r), 1, alpha << 24 | 0x60FF9A, 0);
		}
		line(g, cx, cy, cx + (int) (Math.cos(a) * r), cy + (int) (Math.sin(a) * r), 1, 0xC0A0FFC0, 0);
	}

	private void drawMarkers(GuiGraphics g) {
		double ppb = pixelsPerBlock();
		for (RadarPayload.Marker m : data.markers()) {
			int x = sx(m.x()), y = sz(m.z());
			switch (m.kind()) {
				case RadarPayload.LOW -> {
					g.drawCenteredString(font, "T", x, y - 9, 0xFFFF5050);
					g.drawCenteredString(font, m.label(), x, y + 1, 0xFFFF8080);
				}
				case RadarPayload.HIGH -> {
					g.drawCenteredString(font, "H", x, y - 9, 0xFF5090FF);
					g.drawCenteredString(font, m.label(), x, y + 1, 0xFF80B0FF);
				}
				case RadarPayload.SUPERCELL -> {
					int r = Math.max(4, (int) (160 * ppb));
					for (int i = 0; i < 48; i++) {
						double a = i / 48.0 * Math.PI * 2;
						int px = x + (int) (Math.cos(a) * r), py = y + (int) (Math.sin(a) * r);
						g.fill(px, py, px + 1, py + 1, 0xFFFFE040);
					}
					g.drawString(font, m.label(), x + r + 2, y - 4, 0xFFFFA040);
				}
				case RadarPayload.TORNADO -> {
					int ex = sx(m.x() + m.vx() * 5), ey = sz(m.z() + m.vz() * 5);
					int w = Math.max(5, (int) (200 * ppb));
					double len = Math.hypot(ex - x, ey - y) + 0.01;
					int nx = (int) (-(ey - y) / len * w), ny = (int) ((ex - x) / len * w);
					line(g, x + nx, y + ny, ex + nx * 2, ey + ny * 2, 1, 0xFFFF3030, 0);
					line(g, x - nx, y - ny, ex - nx * 2, ey - ny * 2, 1, 0xFFFF3030, 0);
					line(g, ex + nx * 2, ey + ny * 2, ex - nx * 2, ey - ny * 2, 1, 0xFFFF3030, 0);
					line(g, x, y, ex, ey, 1, 0xFFFF3030, 3);
					for (int row = 0; row < 6; row++) {
						g.fill(x - 5 + row, y - 4 + row, x + 6 - row, y - 3 + row, 0xFFFF2020);
					}
					g.drawString(font, m.label(), x + 7, y - 4, 0xFFFFFFFF);
				}
				case RadarPayload.HURRICANE -> {
					int ex = sx(m.x() + m.vx() * 10), ey = sz(m.z() + m.vz() * 10);
					line(g, x, y, ex, ey, 1, 0xFFFF60FF, 3);
					for (int arm = 0; arm < 2; arm++) {
						for (int i = 0; i < 14; i++) {
							double a = arm * Math.PI + i * 0.22, r = 3 + i * 0.55;
							int px = x + (int) Math.round(Math.cos(a) * r), py = y + (int) Math.round(Math.sin(a) * r);
							g.fill(px, py, px + 2, py + 2, 0xFFFF60FF);
						}
					}
					g.drawString(font, m.label(), x + 9, y - 4, 0xFFFFFFFF);
				}
				default -> {
				}
			}
		}
	}

	private void drawLegend(GuiGraphics g) {
		int h = Math.min(120, mapPx / 2), x = left + mapPx - 30, y = top + mapPx - h - 8;
		g.fill(x - 4, y - 14, x + 28, y + h + 4, 0xB0101620);
		g.drawString(font, "dBZ", x - 1, y - 11, LABEL, false);
		for (int i = 0; i < h; i++) {
			float dbz = 70 - 62f * i / h;
			int c = echo((dbz - 5) / 55, 0, 0);
			g.fill(x, y + i, x + 6, y + i + 1, 0xFF000000 | c);
		}
		for (int d = 10; d <= 70; d += 10) {
			int yy = y + Math.round((70 - d) / 62f * h);
			g.fill(x + 6, yy, x + 9, yy + 1, LABEL);
			g.drawString(font, String.valueOf(d), x + 10, yy - 3, LABEL, false);
		}
	}

	private void drawPanel(GuiGraphics g) {
		int x = left + mapPx + 12, y = top, w = width - x - 8;
		g.drawString(font, title, x, y, 0xFFFFFFFF);
		y += 12;
		for (Component c : new Component[]{Component.translatable("atmos.radar.position", pos.getX(), pos.getZ(), data.scale()),
				Component.translatable("atmos.radar.legend")}) {
			for (FormattedCharSequence part : font.split(c, w)) {
				g.drawString(font, part, x, y, 0xFFA0A8B8);
				y += 10;
			}
		}
		y += 6;
		for (RadarPayload.Line l : data.lines()) {
			if (l.text().getString().isEmpty()) {
				y += 5;
				continue;
			}
			for (FormattedCharSequence part : font.split(l.text(), w)) {
				g.drawString(font, part, x, y, l.color());
				y += 10;
			}
		}
	}
}
