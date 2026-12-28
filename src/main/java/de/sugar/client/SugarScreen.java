package de.sugar.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

public class SugarScreen extends Screen {
    public static final int ACCENT = 0xFFF2B41C;
    private static final int PANEL = 0xA82A1B0B, TILE = 0x90573D1C, HOVER = 0xD07A5622, ICONBOX = 0xB0684A17;
    private static final int TEXT = 0xFFFFF6DC, MUTED = 0xFFC9B38E, OWN = 0xF07A4E0C, OFF = 0xFF8C7C62;
    private static final int ORANGE = 0xFFEC9E02, YELLOW = 0xFFECEC50, GREY = 0xFF9E9E9E, DARK = 0xFF231208;
    private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(SugarClient.ID, "ui")));
    private static final Identifier LOGO =
            Identifier.fromNamespaceAndPath(SugarClient.ID, "textures/gui/logo.png");
    private static final String[] TOP = {"Sugar", "Musik"};
    private static final String[] BOTTOM = {"Chat", "Trading", "Welt", "Extras", "PvP"};
    private static boolean allView = false;
    private static final String[] CODE_COLORS = {"FFD23F", "F5A623", "FF5555", "FF6FB5", "B06CFF",
            "4DA6FF", "55FFFF", "5BE37D", "FFFFFF"};

    private static String page = "home";
    private static String partner = null;
    private static String clan = null;
    private static String query = "";
    private static String codeText = "Sugar";
    private static int codeFrom = 0, codeTo = 1, amount = 1;
    private static boolean paintSword = false;
    private static String calcQuery = "", searched = "", selected = null;
    private static List<String> results = List.of();
    private int[][] totemPixels, swordPixels;

    private record Area(int x, int y, int w, int h, Runnable action) {}
    private record Entry(String group, String name, String info, Item icon, String target,
                         Boolean on, Runnable toggle) {}
    private record Line(FormattedCharSequence text, int width, boolean own, boolean first, boolean last) {}

    private final List<Area> areas = new ArrayList<>();
    private EditBox input;
    private int left, top, w, h, vw, vh, scroll, mx, my;
    private float zoom = 1f;

    public SugarScreen() {
        super(Component.literal("Sugar"));
    }

    @Override
    protected void init() {
        zoom = Math.min(width / 940f, height / 520f);
        vw = Math.round(width / zoom);
        vh = Math.round(height / zoom);
        w = Math.min(640, vw - 20);
        h = Math.min(430, vh - 74);
        left = (vw - w) / 2;
        top = 58;
        input = null;
        switch (page) {
            case "home" -> {
                input = field(vw - 438, 23, 286, "Suchen... (einfach tippen)");
                input.setValue(query);
                input.setResponder(value -> {
                    query = value;
                    scroll = 0;
                });
            }
            case "messages" -> input = field(left + 126, top + h - 20, w - 140, "Nachricht schreiben...");
            case "clanchat" -> input = field(left + 14, top + h - 20, w - 28, "An den Clan...");
            case "pings" -> input = bottom("Suchwort, z.B. spawner, dann Enter");
            case "market" -> input = bottom("z.B. Diamant 100, dann Enter");
            case "spawners" -> input = bottom("z.B. Skelett 2 Mio, dann Enter");
            case "todos" -> input = bottom("Neue Aufgabe, dann Enter");
            case "waypoints" -> input = bottom("Name für deinen Standort, dann Enter");
            case "rtp" -> input = bottom("Name für diesen RTP-Punkt, dann Enter");
            case "studio" -> {
                Config c = SugarClient.config;
                input = field(left + 195, top + 125, 62, "FFD23F");
                input.setMaxLength(6);
                input.setValue(paintSword ? c.swordHex : c.totemHex);
                input.setResponder(value -> {
                    String hex = value.replace("#", "");
                    if (!hex.isEmpty() && Packs.rgb(hex) < 0) return;
                    if (paintSword) c.swordHex = hex;
                    else c.totemHex = hex;
                });
            }
            case "calc" -> {
                input = field(left + 16, top + 39, w - 32, "Item eingeben...");
                input.setValue(calcQuery);
                input.setResponder(value -> calcQuery = value);
            }
            case "codes" -> {
                input = field(left + 14, top + 40, w - 28, "Dein Text");
                input.setValue(codeText);
                input.setResponder(value -> codeText = value);
            }
            default -> { }
        }
    }

    private EditBox bottom(String hint) {
        return field(left + 14, top + h - 20, w - 28, hint);
    }

    private EditBox field(int x, int y, int fw, String hint) {
        EditBox box = new EditBox(font, x, y, fw, 12, Component.literal(hint));
        box.setMaxLength(200);
        box.setBordered(false);
        box.setTextColor(TEXT);
        box.setHint(ui(hint).withColor(MUTED & 0xFFFFFF));
        addRenderableWidget(box);
        setInitialFocus(box);
        return box;
    }

    private void open(String newPage) {
        if (newPage.equals("intro")) {
            minecraft.setScreen(new IntroScreen());
            return;
        }
        page = newPage;
        scroll = 0;
        rebuildWidgets();
    }

    /** Rechteck mit runden Ecken */
    private static void round(GuiGraphics g, int x, int y, int rw, int rh, int color) {
        int r = Math.min(7, Math.min(rw, rh) / 2);
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            g.fill(x + in, y + i, x + rw - in, y + i + 1, color);
            g.fill(x + in, y + rh - 1 - i, x + rw - in, y + rh - i, color);
        }
        g.fill(x, y + r, x + rw, y + rh - r, color);
    }

    private static net.minecraft.network.chat.MutableComponent ui(String text) {
        return Component.literal(text).setStyle(FONT);
    }

    private void str(GuiGraphics g, String text, int x, int y, int color, boolean shadow) {
        g.drawString(font, ui(text), x, y, color, shadow);
    }

    private void str(GuiGraphics g, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        g.drawString(font, text, x, y, color, shadow);
    }

    private int tw(String text) {
        return font.width(ui(text));
    }

    private int tw(FormattedCharSequence text) {
        return font.width(text);
    }

    /** Verlauf von Orange nach Gelb wie im Clan-Tag */
    private static int blend(float f) {
        int r = (int) ((ORANGE >> 16 & 255) * (1 - f) + (YELLOW >> 16 & 255) * f);
        int g = (int) ((ORANGE >> 8 & 255) * (1 - f) + (YELLOW >> 8 & 255) * f);
        int b = (int) ((ORANGE & 255) * (1 - f) + (YELLOW & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void gradient(GuiGraphics g, int x, int y, int gw, int gh) {
        for (int i = 0; i < gw; i += 3) {
            g.fill(x + i, y, x + Math.min(gw, i + 3), y + gh, blend((float) i / gw));
        }
    }

    private int gradientText(GuiGraphics g, String text, int x, int y) {
        for (int i = 0; i < text.length(); i++) {
            String letter = String.valueOf(text.charAt(i));
            str(g, letter, x, y, blend((float) i / Math.max(1, text.length() - 1)), true);
            x += tw(letter);
        }
        return x;
    }

    private boolean hovered(int x, int y, int bw, int bh) {
        return mx >= x && mx < x + bw && my >= y && my < y + bh;
    }

    private String cut(String text, int max) {
        if (tw(text) <= max) return text;
        while (!text.isEmpty() && tw(text + "..") > max) text = text.substring(0, text.length() - 1);
        return text + "..";
    }

    private void button(GuiGraphics g, String label, int x, int y, int bw, int bh, boolean on, Runnable action) {
        round(g, x, y, bw, bh, hovered(x, y, bw, bh) ? HOVER : TILE);
        if (on) g.fill(x + 4, y + bh - 2, x + bw - 4, y + bh - 1, ACCENT);
        str(g, cut(label, bw - 8), x + 6, y + (bh - 8) / 2, on ? ACCENT : TEXT, false);
        areas.add(new Area(x, y, bw, bh, action));
    }

    private List<Entry> entries() {
        Config c = SugarClient.config;
        List<Entry> e = new ArrayList<>();
        e.add(new Entry("Sugar", "Messages", "Deine Privatchats", Items.WRITABLE_BOOK, "messages", null, null));
        e.add(new Entry("Sugar", "Sugar-Chat", "Nur euer Clan", Items.BELL, "clanchat", null, null));
        e.add(new Entry("Chat", "Color Codes", "Bunte Namen bauen", Items.NAME_TAG, "codes", null, null));
        e.add(new Entry("Trading", "Marktpreise", "Selbst eintragen", Items.EMERALD, "market", null, null));
        e.add(new Entry("Trading", "Price Pings", "Ton bei Suchwort", Items.NOTE_BLOCK, "pings",
                c.pricePings, () -> c.pricePings = !c.pricePings));
        e.add(new Entry("Trading", "Spawner", "Selbst eintragen", Items.SPAWNER, "spawners", null, null));
        e.add(new Entry("Sugar", "Members", "Clans und Leute", Items.PLAYER_HEAD, "clans", null, null));
        e.add(new Entry("Welt", "RTP-Karte", "Deine RTP-Punkte", Items.FILLED_MAP, "rtp", null, null));
        e.add(new Entry("Welt", "Waypoints", "Orte merken", Items.COMPASS, "waypoints", null, null));
        e.add(new Entry("Extras", "To-dos", "Mit Erinnerung", Items.PAPER, "todos", null, null));
        e.add(new Entry("Extras", "Calculator", "Crafting-Rechner", Items.CRAFTING_TABLE, "calc", null, null));
        e.add(new Entry("Extras", "Intro", "Trailer ansehen", Items.FIREWORK_ROCKET, "intro", null, null));
        e.add(new Entry("Musik", "Sky Lyrics", "Text am Himmel", Items.MUSIC_DISC_CAT, "lyrics",
                c.skyLyrics, () -> c.skyLyrics = !c.skyLyrics));
        e.add(new Entry("PvP", "Totem-Zähler", "Über der Hotbar", Items.TOTEM_OF_UNDYING, null,
                c.totemCounter, () -> c.totemCounter = !c.totemCounter));
        e.add(new Entry("PvP", "Armor Warning", "Bevor es bricht", Items.DIAMOND_CHESTPLATE, null,
                c.armorWarning, () -> c.armorWarning = !c.armorWarning));
        e.add(new Entry("Sugar", "Anti-Leak", "Bedrock und Erze", Items.BEDROCK, null,
                Packs.isAntiLeak(), Packs::toggleAntiLeak));
        e.add(new Entry("PvP", "Studio", "Farben für Items", Items.NETHERITE_SWORD, "studio", null, null));
        e.add(new Entry("PvP", "Niedriges Feuer", "Freie Sicht", Items.BLAZE_POWDER, null, c.lowFire, () -> {
            c.lowFire = !c.lowFire;
            Packs.applyStudio();
        }));
        e.add(new Entry("PvP", "Totem Pop", "Größe beim Pop", Items.TOTEM_OF_UNDYING, "pop", null, null));
        e.add(new Entry("PvP", "Hold Up Totem", "Totem hochhalten", Items.TOTEM_OF_UNDYING, null, c.holdUp > 0, () -> {
            c.holdUp = c.holdUp > 0 ? 0 : 3;
            Packs.applyStudio();
        }));
        e.add(new Entry("Musik", "PvP-Lyrics", "Beim Gegner", Items.JUKEBOX, "lyrics",
                c.pvpLyrics, () -> c.pvpLyrics = !c.pvpLyrics));
        return e;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        areas.clear();
        mx = (int) (mouseX / zoom);
        my = (int) (mouseY / zoom);
        g.pose().pushMatrix();
        g.pose().scale(zoom, zoom);
        g.fill(0, 0, vw, vh, 0x8C120A03);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 40; i++) {
            int sx = (i * 197 + 31) % Math.max(1, vw);
            int sy = (int) ((now / (40 + i % 5 * 12) + i * 67) % Math.max(1, vh));
            g.fill(sx, sy, sx + 2, sy + 2, i % 3 == 0 ? 0x55ECEC50 : 0x30FFFFFF);
        }
        header(g);
        if (page.equals("home")) {
            home(g);
        } else {
            round(g, left, top, w, h, PANEL);
            gradient(g, left + 8, top + 26, w - 16, 2);
            String title = entries().stream().filter(e -> page.equals(e.target()))
                    .map(Entry::name).findFirst().orElse("");
            str(g, title, left + 12, top + 9, ACCENT, false);
            page(g);
        }
        footer(g);
        super.render(g, mx, my, delta);
        g.pose().popMatrix();
    }

    private void header(GuiGraphics g) {
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, 14, 15, 0f, 0f, 156, 22, 195, 27, 195, 27);
        round(g, 178, 16, 62, 20, ACCENT);
        str(g, "MOD 0.5", 187, 21, DARK, false);
        var server = minecraft.getCurrentServer();
        String name = server == null ? "Offline"
                : server.ip.toLowerCase(Locale.ROOT).contains("hugosmp") ? "HugoSMP" : server.ip;
        name = cut(name, 110);
        round(g, 248, 16, tw(name) + 24, 20, TILE);
        round(g, 255, 23, 6, 6, server == null ? OFF : 0xFF5BE37D);
        str(g, name, 266, 21, TEXT, false);
        if (page.equals("home")) {
            round(g, vw - 448, 16, 302, 22, TILE);
            accent(g, allView ? "Gruppen" : "Alle Module", vw - 136, 16, 122, 22, () -> {
                allView = !allView;
                scroll = 0;
            });
        } else {
            accent(g, "< Zurück", vw - 136, 16, 122, 22, () -> open("home"));
        }
    }

    private void accent(GuiGraphics g, String label, int x, int y, int bw, int bh, Runnable action) {
        round(g, x, y, bw, bh, hovered(x, y, bw, bh) ? 0xFFFFD04A : ACCENT);
        str(g, label, x + (bw - tw(label)) / 2, y + (bh - 8) / 2, DARK, false);
        areas.add(new Area(x, y, bw, bh, action));
    }

    private void footer(GuiGraphics g) {
        int y = vh - 24;
        str(g, "\u2764 = Favorit", 14, y + 6, MUTED, false);
        int x = vw - 196;
        button(g, "Zurück", x, y, 56, 18, false, () -> Lyrics.control("TrySkipPreviousAsync"));
        button(g, "Pause", x + 60, y, 56, 18, false, () -> Lyrics.control("TryTogglePlayPauseAsync"));
        button(g, "Weiter", x + 120, y, 62, 18, false, () -> Lyrics.control("TrySkipNextAsync"));
        String song = Lyrics.song().isEmpty() ? "Keine Musik erkannt" : Lyrics.song();
        song = cut(song, vw - 340);
        str(g, song, x - tw(song) - 10, y + 6, TEXT, false);
    }

    private List<Entry> filtered(String group) {
        Config c = SugarClient.config;
        String search = query.toLowerCase(Locale.ROOT).trim();
        return entries().stream()
                .filter(e -> e.group().equals(group))
                .filter(e -> (e.name() + " " + e.info()).toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparing((Entry e) -> !c.favorites.contains(e.name())))
                .toList();
    }

    private void home(GuiGraphics g) {
        Config c = SugarClient.config;
        // Favoritenleiste
        str(g, "Favoriten", 14, 52, ACCENT, false);
        int fx = 80;
        List<Entry> favorites = entries().stream().filter(e -> c.favorites.contains(e.name())).toList();
        for (Entry e : favorites) {
            int bw = tw(e.name()) + 18;
            if (fx + bw > vw - 14) break;
            button(g, e.name(), fx, 47, bw, 18, Boolean.TRUE.equals(e.on()), () -> activate(e));
            fx += bw + 6;
        }
        if (favorites.isEmpty()) str(g, "Klick auf ein Herz, dann erscheint das Modul hier.", fx, 52, MUTED, false);

        boolean grouped = !allView && query.isBlank();
        String[] groups = BOTTOM;
        int y = 72;
        if (grouped) {
            topPanels(g, y);
            y += 144;
        } else {
            groups = new String[]{TOP[0], TOP[1], BOTTOM[0], BOTTOM[1], BOTTOM[2], BOTTOM[3], BOTTOM[4]};
        }
        int ch = vh - y - 30;
        int cw = (vw - 28 - (groups.length - 1) * 8) / groups.length;
        int rows = Math.max(1, (ch - 28) / 38);
        int longest = 0;
        for (int col = 0; col < groups.length; col++) {
            int x = 14 + col * (cw + 8);
            round(g, x, y, cw, ch, PANEL);
            heading(g, groups[col], x + 10, y + 9);
            List<Entry> list = filtered(groups[col]);
            longest = Math.max(longest, list.size());
            for (int i = scroll; i < list.size() && i < scroll + rows; i++) {
                row(g, list.get(i), x + 6, y + 26 + (i - scroll) * 38, cw - 12);
            }
        }
        scroll = Math.max(0, Math.min(scroll, longest - rows));
    }

    private void heading(GuiGraphics g, String name, int x, int y) {
        str(g, "[", x, y, GREY, false);
        int end = gradientText(g, name, x + tw("[") + 2, y);
        str(g, "]", end + 2, y, GREY, false);
    }

    private void topPanels(GuiGraphics g, int y) {
        int sugar = (vw - 36) * 2 / 3, music = vw - 36 - sugar;
        round(g, 14, y, sugar, 136, PANEL);
        gradient(g, 22, y, sugar - 16, 2);
        heading(g, "Sugar", 24, y + 10);
        List<Entry> list = filtered("Sugar");
        int tile = (sugar - 40) / 4;
        for (int i = 0; i < list.size() && i < 4; i++) {
            Entry e = list.get(i);
            int x = 22 + i * (tile + 8), ty = y + 28;
            round(g, x, ty, tile, 100, TILE);
            round(g, x + 8, ty + 8, 24, 24, ICONBOX);
            g.renderItem(new ItemStack(e.icon()), x + 12, ty + 12);
            str(g, cut(e.name(), tile - 54), x + 38, ty + 16, TEXT, false);
            heart(g, e, x + tile - 14, ty + 6);
            str(g, cut(e.info(), tile - 16), x + 8, ty + 46, MUTED, false);
            if (e.target() != null) {
                accent(g, "Öffnen", x + 8, ty + 70, tile - 16, 22, () -> open(e.target()));
            } else {
                boolean on = Boolean.TRUE.equals(e.on());
                str(g, on ? "Schutz an" : "Schutz aus", x + 10, ty + 77, on ? ACCENT : TEXT, false);
                round(g, x + tile - 42, ty + 74, 34, 16, on ? ACCENT : 0xFF4A3A22);
                round(g, x + tile - (on ? 24 : 40), ty + 76, 12, 12, TEXT);
                areas.add(new Area(x + 8, ty + 70, tile - 16, 22, () -> activate(e)));
            }
        }
        int mxp = 22 + sugar;
        round(g, mxp, y, music, 136, PANEL);
        heading(g, "Musik", mxp + 10, y + 10);
        List<Entry> songs = filtered("Musik");
        for (int i = 0; i < songs.size() && i < 2; i++) row(g, songs.get(i), mxp + 8, y + 28 + i * 40, music - 16);
        str(g, cut(Lyrics.status(), music - 20), mxp + 10, y + 115, MUTED, false);
    }

    private void activate(Entry e) {
        if (e.target() != null) {
            open(e.target());
        } else if (e.toggle() != null) {
            e.toggle().run();
            SugarClient.config.save();
        }
    }

    private void heart(GuiGraphics g, Entry e, int x, int y) {
        Config c = SugarClient.config;
        g.drawString(font, "\u2764", x, y, c.favorites.contains(e.name()) ? ACCENT : OFF, false);
        areas.add(new Area(x - 2, y - 2, 13, 13, () -> {
            if (!c.favorites.remove(e.name())) c.favorites.add(e.name());
            c.save();
        }));
    }

    private void row(GuiGraphics g, Entry e, int x, int y, int rw) {
        boolean on = Boolean.TRUE.equals(e.on());
        round(g, x, y, rw, 34, hovered(x, y, rw, 34) ? HOVER : TILE);
        round(g, x + 5, y + 5, 24, 24, on ? ACCENT : ICONBOX);
        g.renderItem(new ItemStack(e.icon()), x + 9, y + 9);
        str(g, cut(e.name(), rw - 48), x + 35, y + 6, TEXT, false);
        String info = e.on() == null ? e.info() : (on ? "an - " : "aus - ") + e.info();
        g.pose().pushMatrix();
        g.pose().translate(x + 35, y + 20);
        g.pose().scale(0.85f, 0.85f);
        str(g, cut(info, (int) ((rw - 40) / 0.85f)), 0, 0, on ? ACCENT : MUTED, false);
        g.pose().popMatrix();
        heart(g, e, x + rw - 13, y + 5);
        // Module mit Seite: Symbol schaltet an/aus, der Rest öffnet die Seite
        if (e.toggle() != null && e.target() != null) {
            areas.add(new Area(x + 5, y + 5, 24, 24, () -> {
                e.toggle().run();
                SugarClient.config.save();
            }));
        }
        areas.add(new Area(x, y, rw, 34, () -> activate(e)));
    }

    private void page(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10, pw = w - 20;
        switch (page) {
            case "messages" -> messages(g);
            case "clanchat" -> {
                chat(g, c.clanChat, x, top + 34, pw, h - 62, false);
                round(g, x, top + h - 25, pw, 18, TILE);
            }
            case "pings" -> {
                button(g, "Price Pings: " + (c.pricePings ? "an" : "aus"), x, top + 32, pw, 18, c.pricePings,
                        () -> c.pricePings = !c.pricePings);
                list(g, c.pingWords, top + 56);
            }
            case "market" -> list(g, c.marketPrices, top + 34);
            case "spawners" -> list(g, c.spawnerPrices, top + 34);
            case "todos" -> {
                button(g, "Auf dem Bildschirm zeigen: " + (c.todoHud ? "an" : "aus"), x, top + 32, pw, 18,
                        c.todoHud, () -> c.todoHud = !c.todoHud);
                list(g, c.todos, top + 56);
            }
            case "waypoints" -> waypoints(g);
            case "rtp" -> rtp(g);
            case "clans" -> clans(g);
            case "calc" -> calculator(g);
            case "codes" -> codes(g);
            case "lyrics" -> lyrics(g);
            case "pop" -> totemPop(g);
            default -> studio(g);
        }
    }

    /** Liste mit X zum Loeschen, Eingabe unten. */
    private void list(GuiGraphics g, List<String> entries, int y) {
        int rows = Math.max(1, (top + h - 30 - y) / 18);
        scroll = Math.max(0, Math.min(scroll, entries.size() - rows));
        for (int i = scroll; i < entries.size() && i < scroll + rows; i++) {
            int index = i;
            round(g, left + 10, y, w - 44, 16, TILE);
            str(g, cut(entries.get(i), w - 56), left + 16, y + 4, TEXT, false);
            button(g, "X", left + w - 30, y, 20, 16, false, () -> {
                entries.remove(index);
                SugarClient.config.save();
            });
            y += 18;
        }
        round(g, left + 10, top + h - 25, w - 20, 18, TILE);
    }

    private String dimension() {
        return minecraft.player == null ? "" : minecraft.player.level().dimension().toString();
    }

    private void savePoint(String name, boolean rtp) {
        if (minecraft.player == null) return;
        Config c = SugarClient.config;
        Config.Waypoint p = new Config.Waypoint();
        p.name = name;
        p.dimension = dimension();
        p.x = minecraft.player.blockPosition().getX();
        p.y = minecraft.player.blockPosition().getY();
        p.z = minecraft.player.blockPosition().getZ();
        p.rtp = rtp;
        c.waypoints.add(p);
        if (!rtp) c.target = p;
        c.save();
    }

    private void waypoints(GuiGraphics g) {
        Config c = SugarClient.config;
        accent(g, "+ Hier speichern", left + w - 130, top + 5, 120, 18,
                () -> savePoint("Punkt " + (c.waypoints.size() + 1), false));
        List<Config.Waypoint> points = c.waypoints.stream().filter(p -> !p.rtp).toList();
        int rows = Math.max(1, (h - 62) / 18);
        scroll = Math.max(0, Math.min(scroll, points.size() - rows));
        int y = top + 34;
        for (int i = scroll; i < points.size() && i < scroll + rows; i++) {
            Config.Waypoint p = points.get(i);
            boolean active = c.target != null && c.target.name.equals(p.name)
                    && c.target.x == p.x && c.target.z == p.z;
            button(g, p.name + "  (" + p.x + " / " + p.z + ")", left + 10, y, w - 44, 16, active,
                    () -> c.target = active ? null : p);
            button(g, "X", left + w - 30, y, 20, 16, false, () -> {
                c.waypoints.remove(p);
                if (active) c.target = null;
                c.save();
            });
            y += 18;
        }
        round(g, left + 10, top + h - 25, w - 20, 18, TILE);
    }

    private void rtp(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10, y = top + 32, mw = w - 20, mh = h - 62;
        round(g, x, y, mw, mh, PANEL);
        List<Config.Waypoint> points = c.waypoints.stream()
                .filter(p -> p.rtp && p.dimension.equals(dimension())).toList();
        int range = 1000;
        for (Config.Waypoint p : points) range = Math.max(range, Math.max(Math.abs(p.x), Math.abs(p.z)));
        int cx = x + mw / 2, cy = y + mh / 2;
        g.fill(cx, y + 3, cx + 1, y + mh - 3, OFF);
        g.fill(x + 3, cy, x + mw - 3, cy + 1, OFF);
        double scale = (Math.min(mw, mh) / 2.0 - 12) / range;
        for (Config.Waypoint p : points) {
            int px = cx + (int) (p.x * scale), py = cy + (int) (p.z * scale);
            g.fill(px - 2, py - 2, px + 2, py + 2, ACCENT);
            str(g, p.name, px + 4, py - 4, TEXT, true);
        }
        str(g, "Rand: " + range + " Blöcke, Mitte: 0 / 0", x + 6, y + mh - 11, MUTED, false);
        round(g, left + 10, top + h - 25, w - 20, 18, TILE);
    }

    private void clans(GuiGraphics g) {
        Config c = SugarClient.config;
        if (c.clans.isEmpty()) {
            str(g, "Noch nichts gespeichert.", left + 12, top + 36, TEXT, false);
            str(g, "Öffne /clan und klicke einen Clan an.", left + 12, top + 50, MUTED, false);
            return;
        }
        List<String> tags = new ArrayList<>(c.clans.keySet());
        tags.sort(Comparator.comparing((String t) -> !t.toLowerCase(Locale.ROOT).contains("sugar"))
                .thenComparing(t -> t.toLowerCase(Locale.ROOT)));
        if (clan == null || !c.clans.containsKey(clan)) clan = tags.get(0);
        int total = 0;
        for (String t : tags) {
            if (t.toLowerCase(Locale.ROOT).contains("sugar")) total += c.clans.get(t).size();
        }
        str(g, "Sugar gesamt: " + total, left + 12, top + 33, ACCENT, false);
        int y = top + 46;
        for (int i = 0; i < tags.size() && y < top + h - 20; i++) {
            String t = tags.get(i);
            button(g, t + " (" + c.clans.get(t).size() + ")", left + 10, y, 110, 16, t.equals(clan), () -> {
                clan = t;
                scroll = 0;
            });
            y += 18;
        }
        List<String> members = c.clans.get(clan);
        int rows = Math.max(1, (h - 44) / 11);
        scroll = Math.max(0, Math.min(scroll, members.size() - rows));
        y = top + 34;
        for (int i = scroll; i < members.size() && i < scroll + rows; i++) {
            String member = members.get(i);
            String name = member.substring(member.indexOf(": ") + 2);
            boolean online = minecraft.getConnection() != null
                    && minecraft.getConnection().getPlayerInfo(name) != null;
            str(g, member + (online ? "  (hier online)" : ""), left + 130, y,
                    online ? 0xFF5BE37D : TEXT, false);
            y += 11;
        }
    }

    private void calculator(GuiGraphics g) {
        int x = left + 10, pw = w - 20;
        round(g, x, top + 34, pw, 18, TILE);
        int[] steps = {-64, -10, -1, 1, 10, 64};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            button(g, (step > 0 ? "+" : "") + step, x + i * 44, top + 58, 40, 16, false,
                    () -> amount = Math.max(1, Math.min(6400, amount + step)));
        }
        str(g, "Anzahl: " + amount, x + 274, top + 62, ACCENT, false);
        if (!calcQuery.equals(searched)) {
            searched = calcQuery;
            results = Recipes.search(calcQuery);
            selected = results.isEmpty() ? null : results.get(0);
        }
        if (selected == null) {
            str(g, "Gib oben ein Item ein, z.B. Trichter oder Beacon.", x, top + 84, MUTED, false);
            return;
        }
        int y = top + 82;
        for (int i = 0; i < results.size() && i < 12 && y < top + h - 18; i++) {
            String id = results.get(i);
            button(g, Recipes.name(id), x, y, 170, 16, id.equals(selected), () -> selected = id);
            y += 18;
        }
        g.renderItem(new ItemStack(Recipes.item(selected)), x + 182, top + 82);
        str(g, cut(amount + " x " + Recipes.name(selected), pw - 208), x + 204, top + 86, ACCENT, false);
        y = top + 106;
        for (String line : Recipes.solve(selected, amount)) {
            if (y > top + h - 14) break;
            str(g, cut(line, pw - 190), x + 186, y, TEXT, false);
            y += 12;
        }
    }

    private String coded() {
        int a = Integer.parseInt(CODE_COLORS[codeFrom], 16), b = Integer.parseInt(CODE_COLORS[codeTo], 16);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < codeText.length(); i++) {
            String hex = String.format("%06X", mix(a, b, i));
            switch (SugarClient.config.codeFormat) {
                case 1 -> out.append("<#").append(hex).append('>');
                case 2 -> {
                    out.append("&x");
                    for (char digit : hex.toCharArray()) out.append('&').append(digit);
                }
                default -> out.append("&#").append(hex);
            }
            out.append(codeText.charAt(i));
        }
        return out.toString();
    }

    private int mix(int a, int b, int i) {
        float f = codeText.length() < 2 ? 0 : (float) i / (codeText.length() - 1);
        int r = (int) ((a >> 16 & 255) * (1 - f) + (b >> 16 & 255) * f);
        int gr = (int) ((a >> 8 & 255) * (1 - f) + (b >> 8 & 255) * f);
        int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return r << 16 | gr << 8 | bl;
    }

    private void codes(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10;
        round(g, x, top + 36, w - 20, 18, TILE);
        swatches(g, "Von", x, top + 64, codeFrom, i -> codeFrom = i);
        swatches(g, "Bis", x, top + 92, codeTo, i -> codeTo = i);
        round(g, x, top + 122, w - 20, 40, ICONBOX);
        int a = Integer.parseInt(CODE_COLORS[codeFrom], 16), b = Integer.parseInt(CODE_COLORS[codeTo], 16);
        g.pose().pushMatrix();
        g.pose().translate(x + 12, top + 134);
        g.pose().scale(2f, 2f);
        int px = 0;
        for (int i = 0; i < codeText.length() && px < (w - 48) / 2; i++) {
            String letter = String.valueOf(codeText.charAt(i));
            str(g, letter, px, 0, 0xFF000000 | mix(a, b, i), true);
            px += tw(letter);
        }
        g.pose().popMatrix();
        String[] formats = {"&#RRGGBB", "<#RRGGBB>", "&x&R&R..."};
        button(g, "Format: " + formats[c.codeFormat], x, top + 172, 190, 20, false,
                () -> c.codeFormat = (c.codeFormat + 1) % formats.length);
        accent(g, "Code kopieren", x + 198, top + 172, 130, 20,
                () -> minecraft.keyboardHandler.setClipboard(coded()));
    }

    private void swatches(GuiGraphics g, String label, int x, int y, int chosen, IntConsumer pick) {
        str(g, label, x, y + 6, MUTED, false);
        for (int i = 0; i < CODE_COLORS.length; i++) {
            int index = i, sx = x + 30 + i * 26;
            if (i == chosen) round(g, sx - 2, y - 2, 24, 24, TEXT);
            round(g, sx, y, 20, 20, 0xFF000000 | Integer.parseInt(CODE_COLORS[i], 16));
            areas.add(new Area(sx, y, 20, 20, () -> pick.accept(index)));
        }
    }

    private void messages(GuiGraphics g) {
        Config c = SugarClient.config;
        round(g, left + 8, top + 32, 106, h - 39, PANEL);
        button(g, "+ Neuer Chat", left + 11, top + 35, 100, 16, partner == null, () -> {
            partner = null;
            scroll = 0;
        });
        List<String> names = new ArrayList<>(c.chats.keySet());
        int y = top + 55;
        for (int i = names.size() - 1; i >= 0 && y < top + h - 26; i--) {
            String name = names.get(i);
            button(g, name, left + 11, y, 100, 18, name.equals(partner), () -> {
                partner = name;
                scroll = 0;
            });
            y += 21;
        }
        if (partner == null) {
            str(g, "Kontakt wählen oder unten", left + 122, top + 38, MUTED, false);
            str(g, "\"Name Nachricht\" eingeben.", left + 122, top + 50, MUTED, false);
        } else {
            str(g, partner, left + 122, top + 34, ACCENT, false);
            chat(g, c.chats.getOrDefault(partner, List.of()), left + 120, top + 46, w - 128, h - 74, true);
        }
        round(g, left + 120, top + h - 25, w - 128, 18, TILE);
    }

    private void chat(GuiGraphics g, List<String> messages, int x, int y, int cw, int ch, boolean hideNames) {
        List<Line> lines = new ArrayList<>();
        for (String message : messages) {
            boolean own = message.startsWith("Du: ")
                    || message.startsWith(minecraft.getUser().getName() + ": ");
            String text = hideNames ? message.substring(message.indexOf(": ") + 2) : message;
            List<FormattedCharSequence> parts = font.split(ui(text), cw * 3 / 4);
            int widest = 0;
            for (FormattedCharSequence part : parts) widest = Math.max(widest, tw(part));
            for (int i = 0; i < parts.size(); i++) {
                lines.add(new Line(parts.get(i), widest, own, i == 0, i == parts.size() - 1));
            }
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.size() - 3)));
        g.enableScissor(x, y, x + cw, y + ch);
        int bottom = y + ch - 2;
        for (int i = lines.size() - 1 - scroll; i >= 0 && bottom > y; i--) {
            Line line = lines.get(i);
            int height = 10 + (line.first() ? 3 : 0) + (line.last() ? 3 : 0);
            bottom -= height;
            int bw = line.width() + 10;
            int bx = line.own() ? x + cw - bw : x;
            g.fill(bx, bottom, bx + bw, bottom + height, line.own() ? OWN : TILE);
            str(g, line.text(), bx + 5, bottom + (line.first() ? 4 : 1), TEXT, false);
            if (line.first()) bottom -= 3;
        }
        g.disableScissor();
    }

    private void studio(GuiGraphics g) {
        Config c = SugarClient.config;
        if (totemPixels == null) {
            totemPixels = Packs.pixels("item/totem_of_undying");
            swordPixels = Packs.pixels("item/netherite_sword");
        }
        int x = left + 10;
        button(g, "Totem", x, top + 34, 54, 16, !paintSword, () -> {
            paintSword = false;
            rebuildWidgets();
        });
        button(g, "Schwert", x + 58, top + 34, 54, 16, paintSword, () -> {
            paintSword = true;
            rebuildWidgets();
        });

        // Live-Vorschau
        round(g, x, top + 54, 112, 112, PANEL);
        int[][] pixels = paintSword ? swordPixels : totemPixels;
        int color = Packs.rgb(paintSword ? c.swordHex : c.totemHex);
        for (int px = 0; px < pixels.length; px++) {
            for (int py = 0; py < pixels[px].length; py++) {
                int p = pixels[px][py];
                if ((p >>> 24) == 0) continue;
                if (color >= 0) p = Packs.tinted(p, color);
                g.fill(x + 8 + px * 6, top + 62 + py * 6, x + 14 + px * 6, top + 68 + py * 6, p);
            }
        }

        // Farbpalette: 18 Farbtöne in 6 Helligkeiten, unten Graustufen
        int gx = x + 122, gy = top + 34, cell = Math.max(6, Math.min(12, (w - 142) / 18));
        for (int col = 0; col < 18; col++) {
            for (int row = 0; row < 7; row++) {
                float sat = row < 3 ? 0.35f + row * 0.3f : 1f;
                float val = row < 3 ? 1f : 1f - (row - 2) * 0.17f;
                int rgb = row == 6 ? grey(col * 15) : java.awt.Color.HSBtoRGB(col / 18f, sat, val) & 0xFFFFFF;
                int cx = gx + col * cell, cy = gy + row * cell;
                g.fill(cx, cy, cx + cell - 1, cy + cell - 1, 0xFF000000 | rgb);
                areas.add(new Area(cx, cy, cell - 1, cell - 1, () -> {
                    if (input != null) input.setValue(String.format("%06X", rgb));
                }));
            }
        }
        str(g, "Farbcode #", gx, top + 125, MUTED, false);
        round(g, gx + 58, top + 120, 70, 17, TILE);
        button(g, "Original", gx + 132, top + 120, 56, 17, false, () -> {
            if (input != null) input.setValue("");
        });

        int by = top + 172;
        stepper(g, "Größe in der Hand", Math.round(c.totemScale * 100) + "%", x, by, 130,
                () -> c.totemScale = Math.max(0.25f, c.totemScale - 0.25f),
                () -> c.totemScale = Math.min(1.5f, c.totemScale + 0.25f));
        button(g, "Übernehmen", x, by + 32, w - 20, 20, true, () -> {
            c.save();
            Packs.applyStudio();
        });
    }

    private void totemPop(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10;
        str(g, "Wie groß das Totem beim Poppen erscheint:", x, top + 36, TEXT, false);
        stepper(g, "Größe", Math.round(c.popScale * 100) + "%", x, top + 52, 130,
                () -> c.popScale = Math.max(0.25f, c.popScale - 0.25f),
                () -> c.popScale = Math.min(2f, c.popScale + 0.25f));
        g.pose().pushMatrix();
        g.pose().translate(x + 190, top + 120);
        g.pose().scale(3f * c.popScale, 3f * c.popScale);
        g.renderItem(new ItemStack(Items.TOTEM_OF_UNDYING), -8, -8);
        g.pose().popMatrix();
        button(g, "Übernehmen", x, top + 180, w - 20, 20, true, () -> {
            c.save();
            Packs.applyStudio();
        });
    }

    private static int grey(int v) {
        return v << 16 | v << 8 | v;
    }

    private void stepper(GuiGraphics g, String name, String value, int x, int y, int sw,
                         Runnable less, Runnable more) {
        str(g, cut(name, sw), x, y, MUTED, false);
        button(g, "-", x, y + 11, 16, 16, false, less);
        str(g, value, x + 22, y + 15, TEXT, false);
        button(g, "+", x + sw - 18, y + 11, 16, 16, false, more);
    }

    private void lyrics(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10, pw = w - 20;
        button(g, "Sky Lyrics: " + (c.skyLyrics ? "an" : "aus"), x, top + 34, pw, 20, c.skyLyrics,
                () -> c.skyLyrics = !c.skyLyrics);
        button(g, "PvP-Lyrics: " + (c.pvpLyrics ? "an" : "aus"), x, top + 58, pw, 20, c.pvpLyrics,
                () -> c.pvpLyrics = !c.pvpLyrics);
        str(g, cut(Lyrics.status(), pw), x, top + 88, ACCENT, false);
        str(g, "Spotify-App auf Windows. Song neu starten,", x, top + 104, MUTED, false);
        str(g, "wenn der Text nicht passt, oder verschieben:", x, top + 115, MUTED, false);
        button(g, "Text früher", x, top + 130, 80, 18, false, () -> Lyrics.offset += 1000);
        button(g, "Text später", x + 84, top + 130, 80, 18, false, () -> Lyrics.offset -= 1000);
        str(g, "Künstler und Titel gehen an lrclib.net.", x, top + 156, MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() / zoom, y = event.y() / zoom;
        for (Area a : List.copyOf(areas)) {
            if (x >= a.x() && x < a.x() + a.w() && y >= a.y() && y < a.y() + a.h()) {
                a.action().run();
                if (input != null) setFocused(input);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Im Chat heisst hoch = aeltere Nachrichten, in Listen hoch = nach oben
        int step = (int) Math.signum(scrollY);
        scroll += page.equals("messages") || page.equals("clanchat") ? step * 2 : -step;
        scroll = Math.max(0, scroll);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (input != null && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            submit(input.getValue().trim());
            return true;
        }
        return super.keyPressed(event);
    }

    private void submit(String text) {
        Config c = SugarClient.config;
        if (text.isEmpty()) return;
        switch (page) {
            case "clanchat" -> Chats.command(c.clanCommand + " " + text);
            case "messages" -> {
                if (partner != null) {
                    Chats.command("msg " + partner + " " + text);
                } else {
                    String[] parts = text.split(" ", 2);
                    if (parts.length < 2) return;
                    partner = parts[0];
                    Chats.command("msg " + parts[0] + " " + parts[1]);
                }
            }
            case "pings" -> {
                c.pingWords.add(text);
                c.pricePings = true;
            }
            case "market" -> c.marketPrices.add(text);
            case "spawners" -> c.spawnerPrices.add(text);
            case "todos" -> c.todos.add(text);
            case "waypoints", "rtp" -> savePoint(text, page.equals("rtp"));
            default -> {
                return;
            }
        }
        c.save();
        input.setValue("");
        scroll = 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
