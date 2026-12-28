package de.sugar.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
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
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (g, delta) -> {
            if (!SugarClient.config.crosshair) {
                vanilla.render(g, delta);
                return;
            }
            int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
            g.fill(x - 5, y, x - 1, y + 1, SugarScreen.ACCENT);
            g.fill(x + 2, y, x + 6, y + 1, SugarScreen.ACCENT);
            g.fill(x, y - 5, x + 1, y - 1, SugarScreen.ACCENT);
            g.fill(x, y + 2, x + 1, y + 6, SugarScreen.ACCENT);
        });
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Config c = SugarClient.config;
        int y = 6;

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
        if (c.todoHud && !c.todos.isEmpty()) {
            y = text(g, "To-do", y, SugarScreen.ACCENT);
            for (int i = 0; i < Math.min(4, c.todos.size()); i++) {
                y = text(g, "- " + c.todos.get(i), y, 0xFFEDEBFA);
            }
            y += 3;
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
