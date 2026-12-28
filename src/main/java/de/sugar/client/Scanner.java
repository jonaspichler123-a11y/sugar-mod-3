package de.sugar.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest die Clan-Ansicht des Servers mit, waehrend sie offen ist. Klickt nichts an. */
public final class Scanner {
    private static final Pattern TAG = Pattern.compile("\\[(\\w{2,12})\\]");
    private static final Pattern NAME = Pattern.compile("(\\.?\\w{3,16})\\s*$");
    private static String last = "";
    private static long until;

    /** Nach /clan wird jedes geöffnete Fenster mitgeschrieben. */
    public static void command(String command) {
        if (command.toLowerCase(Locale.ROOT).startsWith("clan")) until = System.currentTimeMillis() + 180000;
    }

    public static void scan(Screen screen) {
        List<String> lines = new ArrayList<>();
        add(lines, screen.getTitle());
        walk(screen.children(), lines, 0);
        if (screen instanceof AbstractContainerScreen<?> container) {
            for (Slot slot : container.getMenu().slots) {
                ItemStack stack = slot.getItem();
                if (stack.isEmpty()) continue;
                add(lines, stack.getHoverName());
                ItemLore lore = stack.get(DataComponents.LORE);
                if (lore != null) lore.lines().forEach(line -> add(lines, line));
            }
        }
        String all = String.join("\n", lines);
        String lower = all.toLowerCase(Locale.ROOT);
        boolean clanView = lower.contains("leader") || lower.contains("members");
        if (all.equals(last) || !(clanView || System.currentTimeMillis() < until)) return;
        last = all;
        try {
            Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("sugar-scan.txt"), all);
        } catch (Exception e) {
            SugarClient.LOG.warn("Scan nicht speicherbar", e);
        }
        parse(lines);
    }

    private static void walk(List<? extends GuiEventListener> children, List<String> lines, int depth) {
        if (depth > 8) return;
        for (GuiEventListener child : children) {
            if (child instanceof AbstractWidget widget) add(lines, widget.getMessage());
            if (child instanceof ContainerEventHandler parent) walk(parent.children(), lines, depth + 1);
        }
    }

    private static void add(List<String> lines, Component text) {
        for (String raw : text.getString().split("\n")) {
            String part = Chats.normalize(raw);
            if (!part.isBlank()) lines.add(part);
        }
    }

    private static void parse(List<String> lines) {
        String tag = null, role = null;
        List<String> members = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Matcher t = TAG.matcher(line);
            if (tag == null && t.find()) tag = t.group(1);
            String upper = line.toUpperCase(Locale.ROOT);
            if (upper.startsWith("LEADER")) role = "Leader";
            else if (upper.startsWith("CO-LEADER")) role = "Co-Leader";
            else if (upper.startsWith("MODERATOR")) role = "Moderator";
            else if (upper.startsWith("MEMBERS")) role = "Member";
            else if (role != null && i + 1 < lines.size()) {
                String next = lines.get(i + 1).toLowerCase(Locale.ROOT);
                Matcher n = NAME.matcher(line);
                if ((next.contains("last seen") || next.contains("since")) && n.find()) {
                    members.add(role + ": " + n.group(1));
                }
            }
        }
        if (tag != null && !members.isEmpty()) {
            SugarClient.config.clans.put(tag, members);
            SugarClient.config.save();
        }
    }
}
