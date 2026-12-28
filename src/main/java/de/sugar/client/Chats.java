package de.sugar.client;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Liest Privat- und Clan-Nachrichten, filtert Werbung und sendet Befehle. */
public final class Chats {
    private static final int LIMIT = 200;
    // Nur am Zeilenanfang, damit niemand im oeffentlichen Chat eine PN faelschen kann
    private static final Pattern PRIVATE = Pattern.compile(
            "^(?:\\[[^\\]]{1,20}\\]\\s*){0,3}(\\.?\\w{2,16})\\s*(?:->|\u2192|\u00bb|\u279c|\u27a1)\\s*"
            + "(\\.?\\w{2,16})\\s*[:\u00bb]\\s*(.*)$");
    private static final List<String> SELF = List.of("du", "dir", "mir", "ich", "you", "me");

    private static String clean(String raw) {
        return raw.replaceAll("\u00a7.", "").trim();
    }

    private static boolean isSelf(String name) {
        return SELF.contains(name.toLowerCase(Locale.ROOT))
                || name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
    }

    /** false = Zeile ausblenden */
    public static boolean allow(String raw) {
        Config c = SugarClient.config;
        if (!c.adBlocker) return true;
        String line = clean(raw).toLowerCase(Locale.ROOT);
        if (PRIVATE.matcher(clean(raw)).matches() || line.startsWith("[clan")) return true;
        return c.adWords.stream().noneMatch(w -> !w.isBlank() && line.contains(w.toLowerCase(Locale.ROOT)));
    }

    public static void receive(String raw) {
        Config c = SugarClient.config;
        String line = clean(raw);
        ping(line);
        try {
            Matcher m = PRIVATE.matcher(line);
            if (m.matches()) {
                if (isSelf(m.group(1))) {
                    store(m.group(2), "Du: " + m.group(3));
                    return;
                }
                if (isSelf(m.group(2))) {
                    store(m.group(1), m.group(1) + ": " + m.group(3));
                    return;
                }
            }
            m = Pattern.compile(c.clanRegex).matcher(line);
            if (m.matches()) add(c.clanChat, m.group(1) + ": " + m.group(2));
        } catch (RuntimeException e) {
            SugarClient.LOG.warn("Chat-Muster fehlerhaft", e);
        }
    }

    /** Merkt sich selbst geschriebene /msg, egal wie der Server sie anzeigt. */
    public static void sent(String command) {
        String[] parts = command.split(" ", 3);
        if (parts.length < 3) return;
        String name = parts[0].toLowerCase(Locale.ROOT);
        if (List.of("msg", "message", "tell", "w", "whisper").contains(name)) {
            store(parts[1], "Du: " + parts[2]);
        }
    }

    private static void store(String partner, String entry) {
        var chats = SugarClient.config.chats;
        String key = chats.keySet().stream().filter(k -> k.equalsIgnoreCase(partner)).findFirst().orElse(partner);
        List<String> list = chats.remove(key);
        if (list == null) list = new ArrayList<>();
        chats.put(key, list); // neuester Chat ans Ende
        // Das Echo des Servers nicht doppelt speichern
        if (entry.startsWith("Du: ") && !list.isEmpty() && list.get(list.size() - 1).equals(entry)) return;
        add(list, entry);
    }

    private static void ping(String line) {
        Config c = SugarClient.config;
        var player = Minecraft.getInstance().player;
        if (!c.pricePings || player == null) return;
        String lower = line.toLowerCase(Locale.ROOT);
        if (c.pingWords.stream().anyMatch(w -> !w.isBlank() && lower.contains(w.toLowerCase(Locale.ROOT)))) {
            player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 1.5f);
        }
    }

    private static void add(List<String> list, String entry) {
        list.add(entry);
        while (list.size() > LIMIT) list.remove(0);
        SugarClient.config.save();
    }

    public static void command(String command) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand(command);
    }
}
