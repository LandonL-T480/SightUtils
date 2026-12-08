package dev.glacite;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.glacite.core.Profit;
import dev.glacite.core.Text;
import dev.glacite.core.Upgrades;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class GlaciteHelper implements ClientModInitializer {
	static final Logger LOG = LoggerFactory.getLogger("GlaciteHelper");
	static Config config;

	private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)(?:/\\d+)?$");
	private final Profit profit = new Profit();
	private Map<String, String> itemIds;
	private List<Upgrades.Perk> perks;

	private boolean skyblock, mineshaft, miningIsland;
	private List<Text.Commission> commissions = List.of();
	private Map<String, Long> powder = Map.of();
	private String cold = "";
	private String corpseBlock;
	private int ticks;

	@Override
	public void onInitializeClient() {
		config = Config.load();
		itemIds = resource("items.json", new TypeToken<Map<String, String>>() {});
		perks = resource("perks.json", new TypeToken<List<Upgrades.Perk>>() {});
		Api.refreshPrices();

		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			Corpses.clear();
			commissions = List.of();
			corpseBlock = null;
			skyblock = mineshaft = miningIsland = false;
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay && skyblock) chat(message);
			return true;
		});
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || !miningIsland) return;
			if (mineshaft && config.corpses) Corpses.draw(mc);
			if (!mineshaft && config.waypoints) Waypoints.draw(mc, commissions);
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("glacitehelper", "hud"), (graphics, delta) -> hud(graphics));
		commands();
	}

	private static <T> T resource(String name, TypeToken<T> type) {
		try (Reader r = new InputStreamReader(Objects.requireNonNull(
				GlaciteHelper.class.getResourceAsStream("/glacite/" + name)), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(r, type.getType());
		} catch (Exception e) {
			throw new IllegalStateException("Missing bundled data " + name, e);
		}
	}

	static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§b[Glacite] §f" + text));
	}

	private void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
		ticks++;
		if (ticks % (20 * 300) == 0) Api.refreshPrices();
		if (mineshaft && config.corpses && ticks % 5 == 0) Corpses.scan(mc);
		if (ticks % 20 != 0) return;

		var scoreboard = mc.level.getScoreboard();
		Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		skyblock = sidebar != null && Text.strip(sidebar.getDisplayName().getString()).contains("SKYBLOCK");
		if (!skyblock) {
			miningIsland = mineshaft = false;
			return;
		}

		cold = "";
		for (var holder : scoreboard.getTrackedPlayers()) {
			if (!scoreboard.listPlayerScores(holder).containsKey(sidebar)) continue;
			var team = scoreboard.getPlayersTeam(holder.getScoreboardName());
			if (team == null) continue;
			String line = Text.strip(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString()).trim();
			if (line.startsWith("Cold:")) cold = line;
		}

		List<String> tab = mc.getConnection().getOnlinePlayers().stream()
				.sorted(Comparator.comparing((PlayerInfo p) -> p.getTeam() == null ? "" : p.getTeam().getName())
						.thenComparing(p -> p.getProfile().name()))
				.map(p -> p.getTabListDisplayName() == null ? "" : Text.strip(p.getTabListDisplayName().getString()))
				.toList();
		String area = tab.stream().filter(s -> s.startsWith("Area: ")).findFirst().orElse("");
		mineshaft = area.contains("Mineshaft");
		miningIsland = mineshaft || area.contains("Dwarven Mines") || area.contains("Crystal Hollows");
		commissions = Text.commissions(tab);
		Map<String, Long> seen = Text.powders(tab);
		if (!seen.isEmpty()) powder = seen;

		if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen
				&& screen.getTitle().getString().contains("Heart of the Mountain")) readMenu(screen);
	}

	/** Reads perk levels from the open HotM menu; scrolling it picks up the rest. */
	private void readMenu(AbstractContainerScreen<?> screen) {
		boolean changed = false;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = Text.strip(stack.getHoverName().getString()).trim();
			for (Upgrades.Perk perk : perks) {
				if (!perk.name.equals(name)) continue;
				int level = 0;
				if (!stack.is(Items.COAL) && !stack.is(Items.COAL_BLOCK)) {
					level = 1;
					for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
						Matcher m = LEVEL.matcher(Text.strip(line.getString()).trim());
						if (m.matches()) level = Integer.parseInt(m.group(1));
					}
				}
				Integer old = config.hotm.put(perk.id, level);
				changed |= old == null || old != level;
			}
		}
		if (changed) config.save();
	}

	private void chat(Component message) {
		String text = Text.strip(message.getString());
		long now = System.currentTimeMillis();
		Minecraft mc = Minecraft.getInstance();

		String header = Text.corpseHeader(text);
		if (header != null) {
			corpseBlock = header;
			Corpses.Type type = Corpses.Type.valueOf(header);
			if (type.key != null) profit.add(type.key, -1, now);
			Corpses.looted(type, mc.player.position());
			return;
		}
		if (corpseBlock != null) {
			if (text.startsWith("▬")) {
				corpseBlock = null;
				return;
			}
			Text.Stack reward = Text.reward(text);
			if (reward != null && itemIds.containsKey(reward.name())) {
				profit.corpseLoot(itemIds.get(reward.name()), reward.amount(), now);
			}
			return;
		}
		// Ignore sack changes while a menu is open, so moving items around is not counted as income.
		if (miningIsland && text.startsWith("[Sacks]") && !(mc.gui.screen() instanceof AbstractContainerScreen<?>)) {
			Set<String> hovers = new LinkedHashSet<>();
			collectHovers(message, hovers);
			for (String hover : hovers) {
				for (Text.Stack gain : Text.sackGains(hover)) {
					String id = itemIds.get(gain.name());
					if (id != null) profit.sackGain(id, gain.amount(), now);
				}
			}
		}
	}

	private static void collectHovers(Component component, Set<String> out) {
		if (component.getStyle().getHoverEvent() instanceof HoverEvent.ShowText show) out.add(show.value().getString());
		for (Component sibling : component.getSiblings()) collectHovers(sibling, out);
	}

	private void hud(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		if (!miningIsland || mc.player == null) return;

		if (config.commissions && (!commissions.isEmpty() || !cold.isEmpty())) {
			List<String> lines = new ArrayList<>();
			lines.add("§b§lCommissions");
			for (Text.Commission c : commissions) {
				lines.add(c.name() + ": " + (c.progress().equals("DONE") ? "§aDONE" : "§e" + c.progress()));
			}
			if (!cold.isEmpty()) lines.add("§3" + cold);
			draw(graphics, lines, config.commissionX, config.commissionY);
		}
		if (config.profit) {
			long now = System.currentTimeMillis();
			Map<String, Double> prices = Api.prices;
			long seconds = profit.activeMs(now) / 1000;
			List<String> lines = new ArrayList<>();
			lines.add("§6§lMining Profit");
			if (prices.isEmpty()) lines.add("§cWaiting for prices...");
			lines.add("Total: §6" + coins(profit.total(prices)));
			lines.add("Per hour: §6" + coins(profit.perHour(prices, now)));
			lines.add(String.format(Locale.ROOT, "Active: %d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60));
			powder.forEach((type, amount) -> lines.add("§7" + title(type) + " powder: §f" + String.format(Locale.ROOT, "%,d", amount)));
			draw(graphics, lines, config.profitX, config.profitY);
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, List<String> lines, int x, int y) {
		for (String line : lines) {
			graphics.text(Minecraft.getInstance().font, line, x, y, 0xFFFFFFFF, true);
			y += 10;
		}
	}

	private static String coins(double v) {
		double abs = Math.abs(v);
		if (abs >= 1e6) return String.format(Locale.ROOT, "%.2fM", v / 1e6);
		if (abs >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
		return String.format(Locale.ROOT, "%.0f", v);
	}

	private static String title(String s) {
		return s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
	}

	private void commands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("gm")
				.executes(c -> {
					say("/gm upgrades | reset | key <apikey> | toggle <corpses|walls|commissions|waypoints|profit> | move <commissions|profit> <x> <y>");
					return 1;
				})
				.then(literal("upgrades").executes(c -> {
					upgrades();
					return 1;
				}))
				.then(literal("reset").executes(c -> {
					profit.reset();
					say("Profit tracker reset.");
					return 1;
				}))
				.then(literal("key").then(argument("key", StringArgumentType.word()).executes(c -> {
					config.apiKey = StringArgumentType.getString(c, "key");
					config.save();
					say("API key saved.");
					return 1;
				})))
				.then(literal("toggle")
						.then(toggle("corpses", () -> say("Corpse finder: " + (config.corpses = !config.corpses))))
						.then(toggle("walls", () -> say("Through walls: " + (config.throughWalls = !config.throughWalls)
								+ (config.throughWalls ? " §c(against Hypixel rules, can get you banned)" : ""))))
						.then(toggle("commissions", () -> say("Commission overlay: " + (config.commissions = !config.commissions))))
						.then(toggle("waypoints", () -> say("Waypoints: " + (config.waypoints = !config.waypoints))))
						.then(toggle("profit", () -> say("Profit overlay: " + (config.profit = !config.profit)))))
				.then(literal("move")
						.then(move("commissions", p -> {
							config.commissionX = p[0];
							config.commissionY = p[1];
						}))
						.then(move("profit", p -> {
							config.profitX = p[0];
							config.profitY = p[1];
						})))));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> toggle(String name, Runnable action) {
		return literal(name).executes(c -> {
			action.run();
			config.save();
			return 1;
		});
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> move(String name, Consumer<int[]> action) {
		return literal(name).then(argument("x", IntegerArgumentType.integer(0))
				.then(argument("y", IntegerArgumentType.integer(0)).executes(c -> {
					action.accept(new int[]{IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "y")});
					config.save();
					return 1;
				})));
	}

	private void upgrades() {
		Minecraft mc = Minecraft.getInstance();
		if (config.apiKey.isBlank()) {
			if (config.hotm.isEmpty()) say("Open /hotm and scroll through it once, then run this again. Or set /gm key <apikey>.");
			else report(config.hotm, powder, "HotM menu");
			return;
		}
		say("Loading your profile...");
		Api.account(mc.player.getUUID(), config.apiKey).whenComplete((account, error) -> mc.execute(() -> {
			if (error != null) say("§cProfile lookup failed: " + error.getMessage());
			else report(account.levels(), account.powder(), "Hypixel API");
		}));
	}

	private void report(Map<String, Integer> levels, Map<String, Long> have, String source) {
		List<Upgrades.Option> options = Upgrades.options(perks, levels);
		if (options.isEmpty()) {
			say("No powder upgrades found for your unlocked perks.");
			return;
		}
		say("Cheapest next levels (from " + source + "):");
		for (String type : new String[]{"MITHRIL", "GEMSTONE", "GLACITE"}) {
			say("§e" + title(type) + (have.containsKey(type) ? String.format(Locale.ROOT, " (you have %,d)", have.get(type)) : ""));
			options.stream().filter(o -> o.powder().equals(type)).limit(3).forEach(o -> line(o, have));
			options.stream().filter(o -> o.powder().equals(type) && o.gain() > 0)
					.min(Comparator.comparingDouble(Upgrades.Option::costPerStat))
					.ifPresent(o -> say(String.format(Locale.ROOT, "  Best speed/fortune value: %s, +%.0f %s for %,d", o.name(), o.gain(), o.stat(), o.cost())));
		}
	}

	private static void line(Upgrades.Option o, Map<String, Long> have) {
		String color = have.getOrDefault(o.powder(), 0L) >= o.cost() ? "§a" : "§7";
		say(String.format(Locale.ROOT, "  %s%s %d -> %d: %,d", color, o.name(), o.level(), o.level() + 1, o.cost()));
	}
}
