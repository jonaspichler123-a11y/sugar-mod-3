package de.sugar.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest den Fenstertitel der Spotify-App (nur Windows, keine Anmeldung) und holt den
 * zeitgesteuerten Songtext von lrclib.net. Dorthin gehen nur Künstler und Titel.
 */
public final class Lyrics {
    private record Line(long at, String text) {}

    private static final Pattern LRC = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\](.*)");
    private static volatile List<Line> lines = List.of();
    private static volatile String song = "";
    private static volatile String status = "Aus";
    private static volatile long started;
    public static long offset = 0;

    private static Entity opponent;
    private static long opponentUntil;
    private static String skyLine = "";
    private static float skyYaw;

    public static void start() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    Config c = SugarClient.config;
                    if (c.skyLyrics || c.pvpLyrics) poll();
                    else {
                        song = "";
                        status = "Aus";
                    }
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    status = "Fehler beim Laden";
                    SugarClient.LOG.warn("Lyrics", e);
                    try {
                        Thread.sleep(10000);
                    } catch (InterruptedException stop) {
                        return;
                    }
                }
            }
        }, "sugar-lyrics");
        thread.setDaemon(true);
        thread.start();
    }

    public static String status() {
        return status;
    }

    public static void attack(Entity entity) {
        opponent = entity;
        opponentUntil = System.currentTimeMillis() + 10000;
    }

    private static String spotifyTitle() throws Exception {
        if (!System.getProperty("os.name").toLowerCase().contains("win")) return null;
        Process process = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
                + "Get-Process Spotify -ErrorAction SilentlyContinue | "
                + "Where-Object {$_.MainWindowTitle} | ForEach-Object {$_.MainWindowTitle}").start();
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroy();
            return "";
        }
        return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    }

    private static void poll() throws Exception {
        String title = spotifyTitle();
        if (title == null) {
            status = "Geht nur unter Windows";
            return;
        }
        int split = title.indexOf(" - ");
        if (split < 0) {
            song = "";
            lines = List.of();
            status = "Spotify spielt gerade nichts";
            return;
        }
        if (title.equals(song)) return;
        long begin = System.currentTimeMillis();
        lines = List.of();
        status = "Suche: " + title;
        String url = "https://lrclib.net/api/search?artist_name=" + encode(title.substring(0, split))
                + "&track_name=" + encode(title.substring(split + 3));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", "SugarClient/0.4").build();
        String body = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();
        List<Line> found = new ArrayList<>();
        for (JsonElement element : JsonParser.parseString(body).getAsJsonArray()) {
            JsonElement synced = element.getAsJsonObject().get("syncedLyrics");
            if (synced == null || synced.isJsonNull()) continue;
            for (String row : synced.getAsString().split("\n")) {
                Matcher m = LRC.matcher(row);
                if (m.matches()) {
                    long at = Long.parseLong(m.group(1)) * 60000 + (long) (Double.parseDouble(m.group(2)) * 1000);
                    found.add(new Line(at, m.group(3).trim()));
                }
            }
            break;
        }
        started = begin;
        offset = 0;
        lines = found;
        song = title;
        status = found.isEmpty() ? "Kein Text gefunden: " + title : title;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String current() {
        long time = System.currentTimeMillis() - started + offset;
        String text = "";
        for (Line line : lines) {
            if (line.at() > time) break;
            text = line.text();
        }
        return text;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Config c = SugarClient.config;
        if (mc.player == null || (!c.skyLyrics && !c.pvpLyrics)) return;
        String text = current();
        if (text.isEmpty()) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);

        if (c.skyLyrics) {
            // Jede neue Zeile erscheint dort, wohin man gerade schaut, und bleibt am Himmel stehen
            if (!text.equals(skyLine)) {
                skyLine = text;
                skyYaw = mc.player.getViewYRot(partial);
            }
            double yaw = Math.toRadians(skyYaw), pitch = Math.toRadians(-28);
            Vec3 direction = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch),
                    Math.cos(yaw) * Math.cos(pitch));
            draw(g, text, direction.scale(40), partial, 2.0f);
        }
        if (c.pvpLyrics && opponent != null && opponent.isAlive()
                && System.currentTimeMillis() < opponentUntil) {
            Vec3 head = opponent.getPosition(partial).add(0, opponent.getBbHeight() + 0.7, 0);
            draw(g, text, head.subtract(mc.player.getEyePosition(partial)), partial, 1.0f);
        }
    }

    /** Rechnet eine Richtung vom Auge aus in Bildschirmkoordinaten um. */
    private static void draw(GuiGraphics g, String text, Vec3 d, float partial, float size) {
        Minecraft mc = Minecraft.getInstance();
        double yaw = Math.toRadians(mc.player.getViewYRot(partial));
        double pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 forward = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch),
                Math.cos(yaw) * Math.cos(pitch));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(forward);
        double depth = d.dot(forward);
        if (depth < 0.2) return;
        double focal = g.guiHeight() / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        float x = (float) (g.guiWidth() / 2.0 + d.dot(right) / depth * focal);
        float y = (float) (g.guiHeight() / 2.0 - d.dot(up) / depth * focal);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size, size);
        g.drawCenteredString(mc.font, text, 0, 0, SugarScreen.ACCENT);
        g.pose().popMatrix();
    }
}
