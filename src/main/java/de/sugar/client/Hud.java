package de.sugar.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class Hud {
    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SugarClient.ID, "hud"),
                (g, delta) -> render(g));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SugarClient.ID, "lyrics"),
                Lyrics::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SugarClient.ID, "waypoints"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            float partial = delta.getGameTimeDeltaPartialTick(false);
            String dimension = mc.player.level().dimension().toString();
            for (Config.Waypoint p : SugarClient.config.waypoints) {
                if (p.rtp || !p.dimension.equals(dimension)) continue;
                var d = new net.minecraft.world.phys.Vec3(p.x + 0.5, p.y + 1.5, p.z + 0.5)
                        .subtract(mc.player.getEyePosition(partial));
                Lyrics.draw(g, "\u25c6 " + p.name + " " + (int) d.length() + "m", d, partial, 1.0f);
            }
        });
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Config c = SugarClient.config;
        int y = 6;

        // To-dos oben rechts
        if (c.todoHud && !c.todos.isEmpty()) {
            int count = Math.min(5, c.todos.size());
            int tw = mc.font.width("To-dos");
            for (int i = 0; i < count; i++) tw = Math.max(tw, mc.font.width("- " + c.todos.get(i)));
            int tx = g.guiWidth() - tw - 8;
            g.fill(tx - 4, 4, g.guiWidth() - 4, 8 + (count + 1) * 11, 0x90231208);
            g.drawString(mc.font, "To-dos", tx, 8, SugarScreen.ACCENT, true);
            for (int i = 0; i < count; i++) {
                g.drawString(mc.font, "- " + c.todos.get(i), tx, 19 + i * 11, 0xFFFFF6DC, true);
            }
        }

        // Wegpunkt: Entfernung und Richtung
        Config.Waypoint w = c.target;
        if (w != null && w.dimension.equals(mc.player.level().dimension().toString())) {
            double dx = w.x - mc.player.getX(), dz = w.z - mc.player.getZ();
            double angle = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYRot();
            angle = ((angle % 360) + 540) % 360 - 180;
            String where = Math.abs(angle) < 20 ? "geradeaus" : Math.abs(angle) > 160 ? "hinter dir"
                    : angle > 0 ? "rechts" : "links";
            y = text(g, w.name + ": " + (int) Math.sqrt(dx * dx + dz * dz) + " m, " + where, y,
                    SugarScreen.ACCENT) + 2;
        }
        if (c.totemCounter) {
            int totems = 0;
            var inventory = mc.player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack.is(Items.TOTEM_OF_UNDYING)) totems += stack.getCount();
            }
            // Mittig ueber der Hotbar, zwischen Herzen und Hunger
            int cx = g.guiWidth() / 2, ty = g.guiHeight() - 50;
            g.pose().pushMatrix();
            g.pose().translate(cx - 11, ty);
            g.pose().scale(0.75f, 0.75f);
            g.renderItem(new ItemStack(Items.TOTEM_OF_UNDYING), 0, 0);
            g.pose().popMatrix();
            g.drawString(mc.font, String.valueOf(totems), cx + 2, ty + 3,
                    totems == 0 ? 0xFFFF5555 : SugarScreen.ACCENT, true);
        }
        if (c.armorWarning) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (!stack.isDamageableItem()) continue;
                int left = stack.getMaxDamage() - stack.getDamageValue();
                if (left * 100 / stack.getMaxDamage() < 15) {
                    g.renderItem(stack, 6, y);
                    g.drawString(mc.font, "Fast kaputt: " + left, 26, y + 4, 0xFFFF5555, true);
                    y += 20;
                }
            }
        }
    }

    private static int text(GuiGraphics g, String value, int y, int color) {
        g.drawString(Minecraft.getInstance().font, value, 6, y, color, true);
        return y + 11;
    }
}
