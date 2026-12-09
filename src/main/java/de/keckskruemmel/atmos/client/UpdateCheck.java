package de.keckskruemmel.atmos.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.keckskruemmel.atmos.Atmos;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import net.minecraftforge.fml.ModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

public final class UpdateCheck {
	private static final URI LATEST = URI.create("https://api.github.com/repos/KecksKruemmel/atmos/releases/latest");
	private static CompletableFuture<Release> result;
	private static boolean shown;

	record Release(String version, String url) {}

	private UpdateCheck() {}

	public static void onJoin(Minecraft mc) {
		if (result == null) {
			result = CompletableFuture.supplyAsync(UpdateCheck::fetch);
		}
		result.thenAccept(release -> {
			if (release != null && !shown) {
				shown = true;
				mc.execute(() -> announce(mc, release));
			}
		});
	}

	private static Release fetch() {
		try {
			HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
			HttpRequest request = HttpRequest.newBuilder(LATEST).timeout(Duration.ofSeconds(8))
					.header("Accept", "application/vnd.github+json").header("User-Agent", "atmos-update-check").build();
			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) {
				return null;
			}
			JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
			String latest = json.get("tag_name").getAsString().replaceFirst("^v", "");
			String url = json.get("html_url").getAsString();
			return isNewer(latest, current()) && url.startsWith("https://github.com/") ? new Release(latest, url) : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static String current() {
		return ModList.get().getModContainerById(Atmos.MOD_ID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("0");
	}

	static boolean isNewer(String latest, String current) {
		return new DefaultArtifactVersion(latest).compareTo(new DefaultArtifactVersion(current)) > 0;
	}

	private static void announce(Minecraft mc, Release release) {
		if (mc.player == null) {
			return;
		}
		Component link = Component.translatable("atmos.update.download").withStyle(style -> style
				.withColor(ChatFormatting.AQUA).withUnderlined(true)
				.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, release.url()))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(release.url()))));
		mc.player.displayClientMessage(Component.translatable("atmos.update.available", release.version(), current())
				.withStyle(ChatFormatting.GOLD).append(" ").append(link), false);
	}
}
