package de.sugar.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Files;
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
    private static final Pattern TAGGED = Pattern.compile(
            "^\\[(?:Nachricht|MSG|PN|PM)\\]\\s*(.*?)\\s*(?:->|\u2192|\u00bb|\u279c|\u27a1)\\s*(.*?)\\s*:\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FROM_TO = Pattern.compile(
            "^(Von|From|An|To)\\s+(?:.{0,20}?\\s)??(\\.?\\w{2,16})\\s*:\\s*(.*)$");
    private static long captureUntil;
    private static final List<String> captured = new ArrayList<>();
    private static final List<String> SELF = List.of("du", "dir", "mir", "ich", "you", "me");

    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘʀꜱᴛᴜᴠᴡʏᴢ";
    private static final String PLAIN = "abcdefghijklmnoprstuvwyz";

    public static String normalize(String raw) {
        return clean(raw);
    }

    private static String clean(String raw) {
        String text = raw.replaceAll("\u00a7.", "");
        // Server schreiben oft in kleinen Grossbuchstaben, z.B. ᴅᴜ oder ᴍɪʀ
        StringBuilder out = new StringBuilder();
        for (char ch : text.toCharArray()) {
            int i = SMALL.indexOf(ch);
            out.append(i < 0 ? ch : PLAIN.charAt(i));
        }
        return out.toString().trim();
    }

    private static boolean isSelf(String name) {
        return SELF.contains(name.toLowerCase(Locale.ROOT))
                || name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
    }

    public static void receive(String raw) {
        Config c = SugarClient.config;
        String line = clean(raw);
        ping(line);
        capture(line);
        try {
            Matcher t = TAGGED.matcher(line);
            if (t.matches()) {
                String from = lastWord(t.group(1)), to = lastWord(t.group(2));
                if (isSelf(from)) {
                    store(to, "Du: " + t.group(3));
                    return;
                }
                if (isSelf(to)) {
                    store(from, from + ": " + t.group(3));
                    return;
                }
            }
            Matcher v = FROM_TO.matcher(line);
            if (v.matches()) {
                boolean own = v.group(1).equals("An") || v.group(1).equals("To");
                store(v.group(2), (own ? "Du" : v.group(2)) + ": " + v.group(3));
                return;
            }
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
            if (m.matches()) {
                add(c.clanChat, m.group(1) + ": " + m.group(2));
                return;
            }
            fallback(line);
        } catch (RuntimeException e) {
            SugarClient.LOG.warn("Chat-Muster fehlerhaft", e);
        }
    }

    /** Unbekanntes Format: Zeilen mit Pfeil, die den Namen eines offenen Chats enthalten. */
    private static void fallback(String line) {
        if (!line.matches(".*(->|→|»|➜|➡|\\[(?i:msg|pm|pn|nachricht)).*")) return;
        int colon = line.indexOf(':');
        if (colon < 0) return;
        String head = line.substring(0, colon), body = line.substring(colon + 1).trim();
        if (head.matches("(?i).*\\b(du|you)\\b\\s*(->|→|»|➜|➡).*")) return; // eigenes Echo
        for (String partner : List.copyOf(SugarClient.config.chats.keySet())) {
            if (head.matches("(?i).*(^|[^\\w.])" + Pattern.quote(partner) + "($|[^\\w]).*")) {
                store(partner, partner + ": " + body);
                return;
            }
        }
    }

    private static String lastWord(String text) {
        String[] words = text.trim().split("\\s+");
        return words[words.length - 1];
    }

    /** Nach einem /msg die Chatzeilen mitschreiben, damit das Serverformat sichtbar wird. */
    private static void capture(String line) {
        if (System.currentTimeMillis() > captureUntil) return;
        captured.add(line);
        while (captured.size() > 40) captured.remove(0);
        try {
            Files.write(FabricLoader.getInstance().getConfigDir().resolve("sugar-chat.txt"), captured);
        } catch (Exception e) {
            SugarClient.LOG.warn("Chatprotokoll", e);
        }
    }

    /** Merkt sich selbst geschriebene /msg, egal wie der Server sie anzeigt. */
    public static void sent(String command) {
        String[] parts = command.split(" ", 3);
        if (parts.length < 3) return;
        String name = parts[0].toLowerCase(Locale.ROOT);
        if (List.of("msg", "message", "tell", "w", "whisper", "r", "reply").contains(name)) {
            captureUntil = System.currentTimeMillis() + 60000;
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
