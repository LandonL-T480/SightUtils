package dev.glacite;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Frozen corpses are armor stands wearing a known helmet. */
final class Corpses {
	enum Type {
		LAPIS("LAPIS_ARMOR_HELMET", null, 0xFF5555FF),
		UMBER("ARMOR_OF_YOG_HELMET", "UMBER_KEY", 0xFFFFAA00),
		TUNGSTEN("MINERAL_HELMET", "TUNGSTEN_KEY", 0xFFAAAAAA),
		VANGUARD("VANGUARD_HELMET", "SKELETON_KEY", 0xFF55FFFF);

		final String helmet, key;
		final int color;

		Type(String helmet, String key, int color) {
			this.helmet = helmet;
			this.key = key;
			this.color = color;
		}
	}

	static final class Corpse {
		final Type type;
		final Vec3 pos;
		boolean seen, looted;

		Corpse(Type type, Vec3 pos) {
			this.type = type;
			this.pos = pos;
		}
	}

	private static final Map<Long, Corpse> FOUND = new HashMap<>();

	static void clear() {
		FOUND.clear();
	}

	static void scan(Minecraft mc) {
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand)) continue;
			if (stand.hasCustomName() || stand.isInvisible() || stand.showBasePlate()) continue;
			Type type = typeOf(stand.getItemBySlot(EquipmentSlot.HEAD));
			if (type == null) continue;
			Corpse corpse = FOUND.computeIfAbsent(stand.blockPosition().asLong(), k -> new Corpse(type, stand.position()));
			if (!corpse.seen && mc.player.hasLineOfSight(stand)) {
				corpse.seen = true;
				GlaciteHelper.say("Found a " + type.name() + " corpse at " + stand.blockPosition().toShortString());
			}
		}
	}

	private static String skyblockId(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr("id", "");
	}

	private static Type typeOf(ItemStack helmet) {
		String id = skyblockId(helmet);
		for (Type type : Type.values()) if (type.helmet.equals(id)) return type;
		return null;
	}

	/** Marks the closest corpse of this type as done after its loot message. */
	static void looted(Type type, Vec3 player) {
		Corpse best = null;
		for (Corpse c : FOUND.values()) {
			if (c.type != type || c.looted) continue;
			if (best == null || c.pos.distanceToSqr(player) < best.pos.distanceToSqr(player)) best = c;
		}
		if (best != null) best.looted = true;
	}

	static void draw(Minecraft mc) {
		for (Corpse c : FOUND.values()) {
			if (c.looted || !(c.seen || GlaciteHelper.config.throughWalls)) continue;
			AABB box = new AABB(c.pos.x - 0.5, c.pos.y, c.pos.z - 0.5, c.pos.x + 0.5, c.pos.y + 2, c.pos.z + 0.5);
			Gizmos.cuboid(box, GizmoStyle.stroke(c.type.color, 3.0f)).setAlwaysOnTop();
			String label = c.type.name() + " " + (int) Math.sqrt(c.pos.distanceToSqr(mc.player.position())) + "m";
			Gizmos.billboardText(label, c.pos.add(0, 2.6, 0), TextGizmo.Style.forColorAndCentered(c.type.color)).setAlwaysOnTop();
		}
	}
}
