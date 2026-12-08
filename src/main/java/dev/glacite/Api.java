package dev.glacite;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Prices and profile data. The API key is only ever sent to api.hypixel.net. */
final class Api {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	static volatile Map<String, Double> prices = Map.of();
	private static volatile Map<String, Double> bazaar = Map.of(), bins = Map.of();

	record Account(Map<String, Integer> levels, Map<String, Long> powder) {}

	private static CompletableFuture<JsonObject> get(String url, String key) {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
				.header("User-Agent", "GlaciteHelper/1.0");
		if (key != null) request.header("API-Key", key);
		return HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
			if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
			return JsonParser.parseString(r.body()).getAsJsonObject();
		});
	}

	/** Bazaar instant-sell prices, plus lowest BIN for items the bazaar does not sell. */
	static void refreshPrices() {
		get("https://api.hypixel.net/v2/skyblock/bazaar", null).thenAccept(json -> {
			Map<String, Double> next = new HashMap<>();
			for (var e : json.getAsJsonObject("products").entrySet()) {
				JsonElement sell = e.getValue().getAsJsonObject().getAsJsonObject("quick_status").get("sellPrice");
				next.put(e.getKey(), sell.getAsDouble());
			}
			bazaar = next;
			merge();
		}).exceptionally(t -> {
			GlaciteHelper.LOG.warn("Bazaar prices unavailable: {}", t.getMessage());
			return null;
		});
		get("https://moulberry.codes/lowestbin.json", null).thenAccept(json -> {
			Map<String, Double> next = new HashMap<>();
			for (var e : json.entrySet()) next.put(e.getKey(), e.getValue().getAsDouble());
			bins = next;
			merge();
		}).exceptionally(t -> {
			GlaciteHelper.LOG.warn("Auction prices unavailable: {}", t.getMessage());
			return null;
		});
	}

	private static synchronized void merge() {
		Map<String, Double> merged = new HashMap<>(bins);
		merged.putAll(bazaar);
		prices = merged;
	}

	static CompletableFuture<Account> account(UUID uuid, String key) {
		String id = uuid.toString().replace("-", "");
		return get("https://api.hypixel.net/v2/skyblock/profiles?uuid=" + id, key).thenApply(json -> {
			for (JsonElement element : json.getAsJsonArray("profiles")) {
				JsonObject profile = element.getAsJsonObject();
				if (!profile.has("selected") || !profile.get("selected").getAsBoolean()) continue;
				return parse(profile.getAsJsonObject("members").getAsJsonObject(id));
			}
			throw new IllegalStateException("no selected SkyBlock profile");
		});
	}

	private static Account parse(JsonObject member) {
		JsonObject tree = child(member, "skill_tree");
		JsonObject slotInfo = child(tree, "selected_skill_tree_slot");
		int slot = slotInfo.has("mining") ? slotInfo.get("mining").getAsInt() : 1;
		JsonObject nodes = child(child(tree, "nodes"), slot == 1 ? "mining" : "mining_" + slot);

		Map<String, Integer> levels = new HashMap<>();
		for (var e : nodes.entrySet()) {
			var value = e.getValue();
			if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) levels.put(e.getKey(), value.getAsInt());
		}
		JsonObject core = child(member, "mining_core");
		Map<String, Long> powder = new HashMap<>();
		for (String type : new String[]{"mithril", "gemstone", "glacite"}) {
			String field = "powder_" + type;
			powder.put(type.toUpperCase(java.util.Locale.ROOT), core.has(field) ? core.get(field).getAsLong() : 0L);
		}
		return new Account(levels, powder);
	}

	private static JsonObject child(JsonObject parent, String name) {
		return parent.has(name) && parent.get(name).isJsonObject() ? parent.getAsJsonObject(name) : new JsonObject();
	}
}
