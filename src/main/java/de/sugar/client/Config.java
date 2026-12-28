package de.sugar.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Einstellungen und gespeicherte Daten in config/sugarclient.json. */
public class Config {
    public boolean totemCounter = true, armorWarning = true;
    public boolean pricePings = false, todoHud = true;
    /** 0 = &#RRGGBB, 1 = <#RRGGBB>, 2 = &x&R&R&G&G&B&B */
    public int codeFormat = 0;
    /** Hex ohne #, leer = Originalfarbe */
    public String totemHex = "", swordHex = "";
    public float popScale = 1.0f;
    public int holdUp = 0;
    public boolean skyLyrics = false, pvpLyrics = false;
    public float totemScale = 1.0f;
    public boolean lowFire = false;
    public boolean introSeen = false;

    // Gruppe 1 = Name, Gruppe 2 = Text
    public String clanRegex = "^\\[?(?:Clan|CLAN)\\]?\\s*\\|?\\s*(.+?)\\s*(?::|\u00bb|>>)\\s*(.*)$";
    public String clanCommand = "cc";

    public LinkedHashMap<String, List<String>> chats = new LinkedHashMap<>();
    public List<String> clanChat = new ArrayList<>();
    public Set<String> favorites = new LinkedHashSet<>();
    public List<String> pingWords = new ArrayList<>();
    public List<String> todos = new ArrayList<>();
    public List<String> marketPrices = new ArrayList<>();
    public List<String> spawnerPrices = new ArrayList<>();
    public List<Waypoint> waypoints = new ArrayList<>();
    public Waypoint target;
    /** Clan-Tag -> Zeilen "Rolle: Name" */
    public LinkedHashMap<String, List<String>> clans = new LinkedHashMap<>();

    public static class Waypoint {
        public String name, dimension;
        public int x, y = 64, z;
        public boolean rtp;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("sugarclient.json");
    }

    public static Config load() {
        try {
            if (Files.exists(file())) {
                Config c = GSON.fromJson(Files.readString(file()), Config.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            SugarClient.LOG.warn("Konfiguration nicht lesbar", e);
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (Exception e) {
            SugarClient.LOG.warn("Konfiguration nicht speicherbar", e);
        }
    }
}
