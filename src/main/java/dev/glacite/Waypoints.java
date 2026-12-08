package dev.glacite;

import dev.glacite.core.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/** Fixed Glacite Tunnels gemstone spots (public coordinates, as used by Skyblocker). */
final class Waypoints {
	private static final Map<String, int[][]> SPOTS = Map.of(
			"Aquamarine", new int[][]{{20, 136, 370}, {-14, 132, 386}, {6, 137, 411}, {50, 117, 302}},
			"Onyx", new int[][]{{4, 127, 307}, {-3, 139, 434}, {77, 118, 411}, {-68, 130, 404}},
			"Peridot", new int[][]{{66, 144, 284}, {94, 154, 284}, {-62, 147, 303}, {-77, 119, 283}, {87, 122, 394}, {-73, 122, 456}},
			"Citrine", new int[][]{{-86, 143, 261}, {74, 150, 327}, {63, 137, 343}, {38, 119, 386}, {55, 150, 400}, {-45, 127, 415}, {-60, 144, 424}, {-54, 132, 410}});

	static void draw(Minecraft mc, List<Text.Commission> commissions) {
		// The Glacite area is at high Z; do not draw these in the rest of the Dwarven Mines.
		if (mc.player.getZ() < 180) return;
		for (Text.Commission commission : commissions) {
			if (commission.progress().equals("DONE")) continue;
			for (var spot : SPOTS.entrySet()) {
				if (!commission.name().contains(spot.getKey())) continue;
				for (int[] p : spot.getValue()) label(mc, spot.getKey(), p);
			}
		}
		if (!commissions.isEmpty()) label(mc, "Base Camp", new int[]{-7, 126, 229});
	}

	private static void label(Minecraft mc, String name, int[] p) {
		Vec3 pos = new Vec3(p[0] + 0.5, p[1] + 1.5, p[2] + 0.5);
		Vec3 eye = mc.player.getEyePosition();
		double distance = Math.sqrt(pos.distanceToSqr(eye));
		// Keep far labels readable by drawing them 12 blocks away in the same direction.
		Vec3 draw = distance > 12 ? eye.add(pos.subtract(eye).scale(12 / distance)) : pos;
		Gizmos.billboardText(name + " " + (int) distance + "m", draw, TextGizmo.Style.forColorAndCentered(0xFFFFFFFF)).setAlwaysOnTop();
	}
}
