package de.keckskruemmel.atmos.client;

import java.util.ArrayList;
import java.util.List;

import de.keckskruemmel.atmos.net.SettingsChangePayload;
import de.keckskruemmel.atmos.net.SettingsPayload;
import de.keckskruemmel.atmos.sim.Setting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
	private static final int COLUMN = 160, GAP = 8, ROW = 24;
	private final Screen parent;
	private SettingsPayload settings;

	public SettingsScreen(Screen parent, SettingsPayload settings) {
		super(Component.translatable("atmos.settings.title"));
		this.parent = parent;
		this.settings = settings;
	}

	public static void request() {
		if (ClientPlayNetworking.canSend(SettingsChangePayload.TYPE)) {
			ClientPlayNetworking.send(new SettingsChangePayload(-1, 0));
		}
	}

	void update(SettingsPayload settings) {
		this.settings = settings;
		rebuildWidgets();
	}

	@Override
	protected void init() {
		text(title, 16);
		if (settings == null) {
			text(Component.translatable(ClientPlayNetworking.canSend(SettingsChangePayload.TYPE) ? "atmos.settings.loading" : "atmos.settings.no_world"), 60);
			request();
		} else {
			buttons();
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	private void buttons() {
		Setting[] all = Setting.values();
		int left = width / 2 - COLUMN - GAP / 2, top = 40;
		for (Setting s : all) {
			int i = s.ordinal();
			List<Integer> levels = new ArrayList<>();
			for (int v = 0; v <= s.max; v++) {
				levels.add(v);
			}
			CycleButton<Integer> button = CycleButton.builder((Integer v) -> label(s, v), settings.values()[i])
					.withValues(levels)
					.withTooltip(v -> Tooltip.create(Component.translatable("atmos.setting." + s.key() + ".tooltip")))
					.create(left + (i % 2) * (COLUMN + GAP), top + (i / 2) * ROW, COLUMN, 20, Component.translatable("atmos.setting." + s.key()),
							(b, v) -> ClientPlayNetworking.send(new SettingsChangePayload(i, v)));
			button.active = settings.editable();
			addRenderableWidget(button);
		}
		if (!settings.editable()) {
			text(Component.translatable("atmos.settings.read_only"), top + (all.length + 1) / 2 * ROW + 6);
		}
	}

	private static Component label(Setting s, int v) {
		if (s == Setting.SEASON_LENGTH) {
			return Component.translatable("atmos.setting.days", de.keckskruemmel.atmos.sim.Season.DAYS[v]);
		}
		return s.max == 1 ? CommonComponents.optionStatus(v > 0) : Component.translatable("atmos.setting.level." + v);
	}

	private void text(Component c, int y) {
		addRenderableWidget(new StringWidget((width - font.width(c)) / 2, y, font.width(c), font.lineHeight, c, font));
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
