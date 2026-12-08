package dev.glacite.core;

import java.util.*;

/** Session earnings. Time only counts while you are earning: gaps over five minutes pause the clock. */
public final class Profit {
	static final long IDLE_MS = 300_000;
	private final Map<String, Long> items = new HashMap<>();
	/** Corpse loot already counted, so the sack message that follows does not count it twice. */
	private final Map<String, Long> credit = new HashMap<>();
	private long activeMs, last = -1, creditAt;

	public void corpseLoot(String id, long amount, long now) {
		add(id, amount, now);
		credit.merge(id, amount, Long::sum);
		creditAt = now;
	}

	public void sackGain(String id, long amount, long now) {
		if (now - creditAt > 60_000) credit.clear();
		long already = Math.min(amount, credit.getOrDefault(id, 0L));
		if (already > 0) credit.merge(id, -already, Long::sum);
		if (amount > already) add(id, amount - already, now);
	}

	/** A negative amount records a cost, such as a corpse key. */
	public void add(String id, long amount, long now) {
		if (last >= 0 && now - last < IDLE_MS) activeMs += now - last;
		last = now;
		items.merge(id, amount, Long::sum);
	}

	public double total(Map<String, Double> prices) {
		double sum = 0;
		for (var e : items.entrySet()) sum += e.getValue() * prices.getOrDefault(e.getKey(), 0.0);
		return sum;
	}

	public long activeMs(long now) {
		return activeMs + (last >= 0 && now - last < IDLE_MS ? now - last : 0);
	}

	/** Zero until there is a minute of data, to avoid wild early figures. */
	public double perHour(Map<String, Double> prices, long now) {
		long ms = activeMs(now);
		return ms < 60_000 ? 0 : total(prices) * 3_600_000.0 / ms;
	}

	public void reset() {
		items.clear();
		credit.clear();
		activeMs = 0;
		last = -1;
	}
}
