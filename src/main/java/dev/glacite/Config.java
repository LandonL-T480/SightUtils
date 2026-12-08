package dev.glacite;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class Config {
	public boolean corpses = true;
	/** Off by default: showing corpses you have not seen breaks Hypixel's rules. */
	public boolean throughWalls = false;
	public boolean commissions = true;
	public boolean waypoints = true;
	public boolean profit = true;
	public String apiKey = "";
	public int commissionX = 6, commissionY = 6;
	public int profitX = 6, profitY = 110;
	/** HotM levels read from the in-game menu, used when no API key is set. */
	public Map<String, Integer> hotm = new HashMap<>();

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("glacitehelper.json");

	static Config load() {
		try {
			if (Files.exists(FILE)) {
				Config c = GSON.fromJson(Files.readString(FILE), Config.class);
				if (c != null) return c;
			}
		} catch (IOException | RuntimeException e) {
			GlaciteHelper.LOG.warn("Could not read config, using defaults", e);
		}
		return new Config();
	}

	void save() {
		try {
			Files.writeString(FILE, GSON.toJson(this));
		} catch (IOException e) {
			GlaciteHelper.LOG.warn("Could not save config", e);
		}
	}
}
