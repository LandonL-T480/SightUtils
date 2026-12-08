package dev.glacite.core;

import java.util.*;

/** Heart of the Mountain next-level costs, using formulas from the NotEnoughUpdates data repo. */
public final class Upgrades {
	private Upgrades() {}

	public static final class Perk {
		public String id, name, powder, stat;
		public int max, offset;
		public double exp, gain;
		public long[] table;
	}

	public record Option(String name, int level, int max, String powder, long cost, double gain, String stat) {
		public double costPerStat() {
			return gain > 0 ? cost / gain : Double.MAX_VALUE;
		}
	}

	/** Cost of going from {@code level} to {@code level + 1}, or -1 if there is no powder upgrade. */
	public static long cost(Perk p, int level) {
		if (level < 1 || level >= p.max) return -1;
		if (p.table != null) return level < p.table.length && p.table[level] > 0 ? p.table[level] : -1;
		if (p.exp == 0) return -1;
		return (long) Math.floor(Math.pow(level + p.offset, p.exp));
	}

	public static String powder(Perk p, int level) {
		if (p.table == null) return p.powder;
		return level < 4 ? "MITHRIL" : level < 8 ? "GEMSTONE" : "GLACITE";
	}

	/** All unlocked, unmaxed perks, cheapest first. */
	public static List<Option> options(Collection<Perk> perks, Map<String, Integer> levels) {
		List<Option> out = new ArrayList<>();
		for (Perk p : perks) {
			int level = levels.getOrDefault(p.id, 0);
			long cost = cost(p, level);
			if (cost < 0) continue;
			out.add(new Option(p.name, level, p.max, powder(p, level), cost, p.gain, p.stat));
		}
		out.sort(Comparator.comparingLong(Option::cost));
		return out;
	}
}
