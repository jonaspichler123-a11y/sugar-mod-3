package de.sugar.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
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

public class SugarScreen extends Screen {
    public static final int ACCENT = 0xFFECB115;
    private static final int BG = 0xF01C0F06, PANEL = 0xE02E1B0A, TILE = 0xF0432A10, HOVER = 0xFF603C14;
    private static final int TEXT = 0xFFFFF6DC, MUTED = 0xFFC4AD86, OWN = 0xFF7A4E0C, OFF = 0xFF7D6E57;
    private static final int ORANGE = 0xFFEC9E02, YELLOW = 0xFFECEC50, GREY = 0xFF9E9E9E;
    private static final Identifier LOGO =
            Identifier.fromNamespaceAndPath(SugarClient.ID, "textures/gui/logo.png");
    private static final String[] GROUPS = {"Chat", "Trading", "Clan & Welt", "Extras", "PvP"};
    private static final String[] CODE_COLORS = {"FFD23F", "F5A623", "FF5555", "FF6FB5", "B06CFF",
            "4DA6FF", "55FFFF", "5BE37D", "FFFFFF"};

    private static String page = "home";
    private static String partner = null;
    private static String clan = null;
    private static String query = "";
    private static String codeText = "Sugar";
    private static int codeFrom = 0, codeTo = 1, recipe = 0, amount = 1;
    private static boolean paintSword = false;
    private int[][] totemPixels, swordPixels;

    private record Area(int x, int y, int w, int h, Runnable action) {}
    private record Entry(String group, String name, String info, Item icon, String target,
                         Boolean on, Runnable toggle) {}
    private record Line(FormattedCharSequence text, int width, boolean own, boolean first, boolean last) {}

    private final List<Area> areas = new ArrayList<>();
    private EditBox input;
    private int left, top, w, h, scroll, mx, my;

    public SugarScreen() {
        super(Component.literal("Sugar"));
    }

    @Override
    protected void init() {
        w = Math.min(640, width - 12);
        h = Math.min(330, height - 12);
        left = (width - w) / 2;
        top = (height - h) / 2;
        input = null;
        switch (page) {
            case "home" -> {
                input = field(left + 124, top + 11, w - 132, "Suchen... (einfach tippen)");
                input.setValue(query);
                input.setResponder(value -> {
                    query = value;
                    scroll = 0;
                });
            }
            case "messages" -> input = field(left + 126, top + h - 20, w - 140, "Nachricht schreiben...");
            case "clanchat" -> input = field(left + 14, top + h - 20, w - 28, "An den Clan...");
            case "adblock" -> input = bottom("Wort oder Link blockieren, dann Enter");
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
        box.setHint(Component.literal(hint).withColor(MUTED & 0xFFFFFF));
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

    private static void round(GuiGraphics g, int x, int y, int rw, int rh, int color) {
        g.fill(x + 2, y, x + rw - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + rw - 1, y + 2, color);
        g.fill(x, y + 2, x + rw, y + rh - 2, color);
        g.fill(x + 1, y + rh - 2, x + rw - 1, y + rh - 1, color);
        g.fill(x + 2, y + rh - 1, x + rw - 2, y + rh, color);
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
            g.drawString(font, letter, x, y, blend((float) i / Math.max(1, text.length() - 1)), true);
            x += font.width(letter);
        }
        return x;
    }

    private boolean hovered(int x, int y, int bw, int bh) {
        return mx >= x && mx < x + bw && my >= y && my < y + bh;
    }

    private String cut(String text, int max) {
        return font.plainSubstrByWidth(text, Math.max(0, max));
    }

    private void button(GuiGraphics g, String label, int x, int y, int bw, int bh, boolean on, Runnable action) {
        round(g, x, y, bw, bh, hovered(x, y, bw, bh) ? HOVER : TILE);
        if (on) g.fill(x + 4, y + bh - 2, x + bw - 4, y + bh - 1, ACCENT);
        g.drawString(font, cut(label, bw - 8), x + 6, y + (bh - 8) / 2, on ? ACCENT : TEXT, false);
        areas.add(new Area(x, y, bw, bh, action));
    }

    private List<Entry> entries() {
        Config c = SugarClient.config;
        List<Entry> e = new ArrayList<>();
        e.add(new Entry("Chat", "Messages", "Deine Privatchats", Items.WRITABLE_BOOK, "messages", null, null));
        e.add(new Entry("Chat", "Sugar-Chat", "Nur euer Clan", Items.BELL, "clanchat", null, null));
        e.add(new Entry("Chat", "Ad-Blocker", "Werbung ausblenden", Items.BARRIER, "adblock",
                c.adBlocker, () -> c.adBlocker = !c.adBlocker));
        e.add(new Entry("Chat", "Color Codes", "Bunte Namen bauen", Items.NAME_TAG, "codes", null, null));
        e.add(new Entry("Trading", "Marktpreise", "Deine Preisliste", Items.EMERALD, "market", null, null));
        e.add(new Entry("Trading", "Price Pings", "Ton bei Suchwort", Items.NOTE_BLOCK, "pings",
                c.pricePings, () -> c.pricePings = !c.pricePings));
        e.add(new Entry("Trading", "Spawner", "Spawner-Preise", Items.SPAWNER, "spawners", null, null));
        e.add(new Entry("Clan & Welt", "Members", "Clans und Leute", Items.PLAYER_HEAD, "clans", null, null));
        e.add(new Entry("Clan & Welt", "RTP-Karte", "Deine RTP-Punkte", Items.FILLED_MAP, "rtp", null, null));
        e.add(new Entry("Clan & Welt", "Waypoints", "Orte merken", Items.COMPASS, "waypoints", null, null));
        e.add(new Entry("Extras", "To-dos", "Mit Erinnerung", Items.PAPER, "todos", null, null));
        e.add(new Entry("Extras", "Calculator", "Crafting-Rechner", Items.CRAFTING_TABLE, "calc", null, null));
        e.add(new Entry("Extras", "Intro", "Trailer ansehen", Items.FIREWORK_ROCKET, "intro", null, null));
        e.add(new Entry("Extras", "Sky Lyrics", "Text am Himmel", Items.MUSIC_DISC_CAT, "lyrics",
                c.skyLyrics, () -> c.skyLyrics = !c.skyLyrics));
        e.add(new Entry("PvP", "Totem-Zähler", "Über der Hotbar", Items.TOTEM_OF_UNDYING, null,
                c.totemCounter, () -> c.totemCounter = !c.totemCounter));
        e.add(new Entry("PvP", "Armor Warning", "Bevor es bricht", Items.DIAMOND_CHESTPLATE, null,
                c.armorWarning, () -> c.armorWarning = !c.armorWarning));
        e.add(new Entry("PvP", "Anti-Leak", "Bedrock und Erze", Items.BEDROCK, null,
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
        e.add(new Entry("PvP", "PvP-Lyrics", "Beim Gegner", Items.JUKEBOX, "lyrics",
                c.pvpLyrics, () -> c.pvpLyrics = !c.pvpLyrics));
        return e;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        areas.clear();
        mx = mouseX;
        my = mouseY;
        gradient(g, left - 2, top - 2, w + 4, h + 4);
        round(g, left, top, w, h, BG);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 28; i++) {
            int sx = left + 4 + (i * 89 + 31) % Math.max(1, w - 8);
            int sy = top + 2 + (int) ((now / (40 + i % 5 * 12) + i * 47) % Math.max(1, h - 6));
            g.fill(sx, sy, sx + 2, sy + 2, i % 3 == 0 ? 0x66ECEC50 : 0x40FFFFFF);
        }
        gradient(g, left + 8, top + 27, w - 16, 2);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, left + 9, top + 8, 0f, 0f, 98, 14, 195, 27, 195, 27);
        if (page.equals("home")) {
            round(g, left + 118, top + 7, w - 126, 18, TILE);
            home(g);
        } else {
            button(g, "< Zurück", left + w - 70, top + 7, 62, 18, false, () -> open("home"));
            String title = entries().stream().filter(e -> page.equals(e.target()))
                    .map(Entry::name).findFirst().orElse("");
            g.drawString(font, title, left + 118, top + 12, ACCENT, false);
            page(g);
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void home(GuiGraphics g) {
        Config c = SugarClient.config;
        String search = query.toLowerCase(Locale.ROOT).trim();
        int cw = (w - 16 - 4 * 4) / GROUPS.length;
        int rows = (h - 56) / 22;
        int longest = 0;
        List<Entry> all = entries();
        for (int col = 0; col < GROUPS.length; col++) {
            String group = GROUPS[col];
            int x = left + 8 + col * (cw + 4);
            round(g, x, top + 30, cw, h - 36, PANEL);
            gradient(g, x + 2, top + 30, cw - 4, 2);
            g.drawString(font, "[", x + 5, top + 36, GREY, true);
            String label = cut(group.toUpperCase(Locale.ROOT), cw - 20);
            int end = gradientText(g, label, x + 11, top + 36);
            g.drawString(font, "]", end + 1, top + 36, GREY, true);
            List<Entry> list = all.stream()
                    .filter(e -> e.group().equals(group))
                    .filter(e -> (e.name() + " " + e.info()).toLowerCase(Locale.ROOT).contains(search))
                    .sorted(Comparator.comparing((Entry e) -> !c.favorites.contains(e.name())))
                    .toList();
            longest = Math.max(longest, list.size());
            for (int i = scroll; i < list.size() && i < scroll + rows; i++) {
                row(g, list.get(i), x + 2, top + 48 + (i - scroll) * 22, cw - 4);
            }
        }
        scroll = Math.max(0, Math.min(scroll, longest - rows));
    }

    private void row(GuiGraphics g, Entry e, int x, int y, int rw) {
        Config c = SugarClient.config;
        boolean soon = e.target() == null && e.toggle() == null;
        boolean on = Boolean.TRUE.equals(e.on());
        round(g, x, y, rw, 20, !soon && hovered(x, y, rw, 20) ? HOVER : TILE);
        if (on) g.fill(x, y + 3, x + 2, y + 17, ACCENT);
        g.renderItem(new ItemStack(e.icon()), x + 3, y + 2);
        g.drawString(font, cut(e.name(), rw - 32), x + 22, y + 2, soon ? OFF : TEXT, false);
        String info = e.on() == null ? e.info() : (on ? "an - " : "aus - ") + e.info();
        g.pose().pushMatrix();
        g.pose().translate(x + 22, y + 12);
        g.pose().scale(0.7f, 0.7f);
        g.drawString(font, cut(info, (int) ((rw - 24) / 0.7f)), 0, 0, on ? ACCENT : soon ? OFF : MUTED, false);
        g.pose().popMatrix();
        if (soon) return;
        boolean favorite = c.favorites.contains(e.name());
        g.drawString(font, "\u2764", x + rw - 9, y + 2, favorite ? ACCENT : OFF, false);
        // Herz zuerst, damit es Vorrang vor der Zeile hat
        areas.add(new Area(x + rw - 12, y, 12, 12, () -> {
            if (!c.favorites.remove(e.name())) c.favorites.add(e.name());
            c.save();
        }));
        // Module mit Seite: Symbol schaltet an/aus, Rest oeffnet die Seite
        if (e.toggle() != null) {
            areas.add(new Area(x, y, e.target() == null ? rw : 21, 20, () -> {
                e.toggle().run();
                c.save();
            }));
        }
        if (e.target() != null) areas.add(new Area(x, y, rw, 20, () -> open(e.target())));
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
            case "adblock" -> {
                button(g, "Ad-Blocker: " + (c.adBlocker ? "an" : "aus"), x, top + 32, pw, 18, c.adBlocker,
                        () -> c.adBlocker = !c.adBlocker);
                list(g, c.adWords, top + 56);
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
            g.drawString(font, cut(entries.get(i), w - 56), left + 16, y + 4, TEXT, false);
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

    private void waypoints(GuiGraphics g) {
        Config c = SugarClient.config;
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
            g.drawString(font, p.name, px + 4, py - 4, TEXT, true);
        }
        g.drawString(font, "Rand: " + range + " Blöcke, Mitte: 0 / 0", x + 6, y + mh - 11, MUTED, false);
        round(g, left + 10, top + h - 25, w - 20, 18, TILE);
    }

    private void clans(GuiGraphics g) {
        Config c = SugarClient.config;
        if (c.clans.isEmpty()) {
            g.drawString(font, "Noch nichts gespeichert.", left + 12, top + 36, TEXT, false);
            g.drawString(font, "Öffne /clan und klicke einen Clan an.", left + 12, top + 50, MUTED, false);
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
        g.drawString(font, "Sugar gesamt: " + total, left + 12, top + 33, ACCENT, false);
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
            g.drawString(font, member + (online ? "  (hier online)" : ""), left + 130, y,
                    online ? 0xFF5BE37D : TEXT, false);
            y += 11;
        }
    }

    private void calculator(GuiGraphics g) {
        int x = left + 10, pw = w - 20, n = Recipes.CHOICES.size();
        button(g, "<", x, top + 32, 20, 18, false, () -> recipe = (recipe + n - 1) % n);
        button(g, Recipes.CHOICES.get(recipe), x + 24, top + 32, pw - 48, 18, true,
                () -> recipe = (recipe + 1) % n);
        button(g, ">", x + pw - 20, top + 32, 20, 18, false, () -> recipe = (recipe + 1) % n);
        int[] steps = {-64, -10, -1, 1, 10, 64};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            button(g, (step > 0 ? "+" : "") + step, x + i * 40, top + 54, 36, 16, false,
                    () -> amount = Math.max(1, Math.min(6400, amount + step)));
        }
        g.drawString(font, "Du brauchst für " + amount + " x " + Recipes.CHOICES.get(recipe) + ":",
                x, top + 78, ACCENT, false);
        int y = top + 92;
        for (String line : Recipes.solve(Recipes.CHOICES.get(recipe), amount)) {
            g.drawString(font, line, x + 6, y, TEXT, false);
            y += 12;
        }
    }

    private String coded() {
        int a = Integer.parseInt(CODE_COLORS[codeFrom], 16), b = Integer.parseInt(CODE_COLORS[codeTo], 16);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < codeText.length(); i++) {
            out.append("&#").append(String.format("%06X", mix(a, b, i))).append(codeText.charAt(i));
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
        int x = left + 10, n = CODE_COLORS.length;
        round(g, x, top + 36, w - 20, 18, TILE);
        button(g, "Farbe 1: #" + CODE_COLORS[codeFrom], x, top + 60, 120, 18, false,
                () -> codeFrom = (codeFrom + 1) % n);
        button(g, "Farbe 2: #" + CODE_COLORS[codeTo], x + 124, top + 60, 120, 18, false,
                () -> codeTo = (codeTo + 1) % n);
        int a = Integer.parseInt(CODE_COLORS[codeFrom], 16), b = Integer.parseInt(CODE_COLORS[codeTo], 16);
        int px = x;
        for (int i = 0; i < codeText.length() && px < left + w - 20; i++) {
            String letter = String.valueOf(codeText.charAt(i));
            g.drawString(font, letter, px, top + 90, 0xFF000000 | mix(a, b, i), true);
            px += font.width(letter);
        }
        button(g, "Code kopieren", x, top + 108, 120, 20, true,
                () -> minecraft.keyboardHandler.setClipboard(coded()));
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
            g.drawString(font, "Kontakt wählen oder unten", left + 122, top + 38, MUTED, false);
            g.drawString(font, "\"Name Nachricht\" eingeben.", left + 122, top + 50, MUTED, false);
        } else {
            g.drawString(font, partner, left + 122, top + 34, ACCENT, false);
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
            List<FormattedCharSequence> parts = font.split(FormattedText.of(text), cw * 3 / 4);
            int widest = 0;
            for (FormattedCharSequence part : parts) widest = Math.max(widest, font.width(part));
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
            g.drawString(font, line.text(), bx + 5, bottom + (line.first() ? 4 : 1), TEXT, false);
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
        g.drawString(font, "Farbcode #", gx, top + 125, MUTED, false);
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
        g.drawString(font, "Wie groß das Totem beim Poppen erscheint:", x, top + 36, TEXT, false);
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
        g.drawString(font, cut(name, sw), x, y, MUTED, false);
        button(g, "-", x, y + 11, 16, 16, false, less);
        g.drawString(font, value, x + 22, y + 15, TEXT, false);
        button(g, "+", x + sw - 18, y + 11, 16, 16, false, more);
    }

    private void lyrics(GuiGraphics g) {
        Config c = SugarClient.config;
        int x = left + 10, pw = w - 20;
        button(g, "Sky Lyrics: " + (c.skyLyrics ? "an" : "aus"), x, top + 34, pw, 20, c.skyLyrics,
                () -> c.skyLyrics = !c.skyLyrics);
        button(g, "PvP-Lyrics: " + (c.pvpLyrics ? "an" : "aus"), x, top + 58, pw, 20, c.pvpLyrics,
                () -> c.pvpLyrics = !c.pvpLyrics);
        g.drawString(font, cut(Lyrics.status(), pw), x, top + 88, ACCENT, false);
        g.drawString(font, "Spotify-App auf Windows. Song neu starten,", x, top + 104, MUTED, false);
        g.drawString(font, "wenn der Text nicht passt, oder verschieben:", x, top + 115, MUTED, false);
        button(g, "Text früher", x, top + 130, 80, 18, false, () -> Lyrics.offset += 1000);
        button(g, "Text später", x + 84, top + 130, 80, 18, false, () -> Lyrics.offset -= 1000);
        g.drawString(font, "Künstler und Titel gehen an lrclib.net.", x, top + 156, MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Area a : List.copyOf(areas)) {
            if (event.x() >= a.x() && event.x() < a.x() + a.w()
                    && event.y() >= a.y() && event.y() < a.y() + a.h()) {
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
            case "adblock" -> c.adWords.add(text);
            case "pings" -> c.pingWords.add(text);
            case "market" -> c.marketPrices.add(text);
            case "spawners" -> c.spawnerPrices.add(text);
            case "todos" -> c.todos.add(text);
            case "waypoints", "rtp" -> {
                if (minecraft.player == null) return;
                Config.Waypoint p = new Config.Waypoint();
                p.name = text;
                p.dimension = dimension();
                p.x = minecraft.player.blockPosition().getX();
                p.z = minecraft.player.blockPosition().getZ();
                p.rtp = page.equals("rtp");
                c.waypoints.add(p);
            }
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
