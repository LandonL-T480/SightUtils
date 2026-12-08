package dev.glacite.core;

import java.util.*;
import java.util.regex.*;

/** Parsers for the text Hypixel sends. No Minecraft imports, so these are testable on their own. */
public final class Text {
	private Text() {}

	public record Commission(String name, String progress) {}
	public record Stack(String name, long amount) {}

	private static final Pattern COMMISSION = Pattern.compile("^ (.+?): (DONE|[\\d.]+%)$");
	private static final Pattern POWDER = Pattern.compile("^ *(Mithril|Gemstone|Glacite): ([\\d,]+)$");
	private static final Pattern SACK = Pattern.compile("\\+([\\d,]+) (.+?) \\(.*Sacks?.*\\)");
	private static final Pattern REWARD = Pattern.compile("^ {4}(.+?)(?: x([\\d,]+))?$");
	private static final Pattern CORPSE = Pattern.compile("^ *(LAPIS|UMBER|TUNGSTEN|VANGUARD) CORPSE LOOT! *$");

	public static String strip(String s) {
		return s.replaceAll("§.", "");
	}

	/** Drops stat icons such as the gemstone symbols so names match the item table. */
	public static String itemName(String s) {
		return strip(s).replaceAll("[^ -~]", "").trim();
	}

	public static List<Commission> commissions(List<String> tab) {
		List<Commission> out = new ArrayList<>();
		boolean inside = false;
		for (String raw : tab) {
			String line = strip(raw);
			if (line.startsWith("Commissions")) {
				inside = true;
				continue;
			}
			if (!inside) continue;
			Matcher m = COMMISSION.matcher(line.stripTrailing());
			if (!m.matches()) break;
			out.add(new Commission(m.group(1), m.group(2)));
		}
		return out;
	}

	public static Map<String, Long> powders(List<String> tab) {
		Map<String, Long> out = new LinkedHashMap<>();
		boolean inside = false;
		for (String raw : tab) {
			String line = strip(raw).stripTrailing();
			if (line.startsWith("Powders")) {
				inside = true;
				continue;
			}
			if (!inside) continue;
			Matcher m = POWDER.matcher(line);
			if (!m.matches()) break;
			out.put(m.group(1).toUpperCase(Locale.ROOT), number(m.group(2)));
		}
		return out;
	}

	/** Gains listed in the hover text of a "[Sacks]" message. */
	public static List<Stack> sackGains(String hover) {
		List<Stack> out = new ArrayList<>();
		Matcher m = SACK.matcher(strip(hover));
		while (m.find()) out.add(new Stack(itemName(m.group(2)), number(m.group(1))));
		return out;
	}

	public static String corpseHeader(String line) {
		Matcher m = CORPSE.matcher(strip(line));
		return m.matches() ? m.group(1) : null;
	}

	public static Stack reward(String line) {
		Matcher m = REWARD.matcher(strip(line).stripTrailing());
		if (!m.matches()) return null;
		String name = itemName(m.group(1));
		if (name.isEmpty() || name.contains("HOTM Experience") || name.endsWith("Powder")) return null;
		return new Stack(name, m.group(2) == null ? 1 : number(m.group(2)));
	}

	private static long number(String s) {
		return Long.parseLong(s.replace(",", ""));
	}
}
