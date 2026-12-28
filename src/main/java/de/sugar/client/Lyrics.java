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
    private static volatile long started, pausedAt;
    private static volatile boolean playing;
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
                    if (c.skyLyrics || c.pvpLyrics
                            || Minecraft.getInstance().screen instanceof SugarScreen) poll();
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

    private static final String MANAGER = "Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager";
    private static final String PRELUDE = "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
            + "Add-Type -AssemblyName System.Runtime.WindowsRuntime; "
            + "$null=[" + MANAGER + ",Windows.Media.Control,ContentType=WindowsRuntime]; "
            + "$as=([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {$_.Name -eq 'AsTask' "
            + "-and $_.GetParameters().Count -eq 1 "
            + "-and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]; "
            + "function w($o,$t){$k=$as.MakeGenericMethod($t).Invoke($null,@($o)); $null=$k.Wait(4000); $k.Result}; "
            + "$m=w ([" + MANAGER + "]::RequestAsync()) ([" + MANAGER + "]); "
            + "$s=$m.GetCurrentSession(); if($s){ ";
    private static final String READ =
            "$p=w ($s.TryGetMediaPropertiesAsync()) "
            + "([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]); "
            + "$t=$s.GetTimelineProperties(); $pos=$t.Position.TotalMilliseconds; $f=0; "
            + "if($s.GetPlaybackInfo().PlaybackStatus -eq 'Playing'){$f=1; "
            + "$pos+=([DateTimeOffset]::Now-$t.LastUpdatedTime).TotalMilliseconds}; "
            + "Write-Output ($p.Artist+'|#|'+$p.Title+'|#|'+[long]$pos+'|#|'+$f) }";

    private static boolean windows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    /** Fragt die Windows-Mediensteuerung (Spotify, Browser-Videos, andere Player). */
    private static String powershell(String script) throws Exception {
        Process process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        if (!process.waitFor(8, TimeUnit.SECONDS)) {
            process.destroy();
            return "";
        }
        return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    }

    /** action: TrySkipNextAsync, TrySkipPreviousAsync oder TryTogglePlayPauseAsync */
    public static void control(String action) {
        if (!windows()) return;
        Thread thread = new Thread(() -> {
            try {
                powershell(PRELUDE + "$null=w ($s." + action + "()) ([bool]) }");
            } catch (Exception e) {
                SugarClient.LOG.warn("Mediensteuerung", e);
            }
        }, "sugar-media");
        thread.setDaemon(true);
        thread.start();
    }

    public static String song() {
        return song;
    }

    private static void poll() throws Exception {
        if (!windows()) {
            status = "Geht nur unter Windows";
            return;
        }
        String[] info = powershell(PRELUDE + READ).split("\\|#\\|");
        if (info.length < 4 || info[1].isBlank()) {
            song = "";
            lines = List.of();
            status = "Gerade läuft nichts";
            return;
        }
        long position = Long.parseLong(info[2].trim());
        playing = info[3].trim().equals("1");
        pausedAt = position;
        started = System.currentTimeMillis() - position;
        String title = info[0] + " - " + info[1];
        if (title.equals(song)) return;
        lines = List.of();
        status = "Suche: " + title;
        String url = "https://lrclib.net/api/search?artist_name=" + encode(info[0])
                + "&track_name=" + encode(info[1]);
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
        offset = 0;
        lines = found;
        song = title;
        status = found.isEmpty() ? "Kein Text gefunden: " + title : title;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String current() {
        long time = (playing ? System.currentTimeMillis() - started : pausedAt) + offset;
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
        // Immer sichtbar oben in der Mitte, damit man sieht, ob etwas ankommt
        g.drawCenteredString(mc.font, "\u266a " + (text.isEmpty() ? status : text), g.guiWidth() / 2, 22,
                SugarScreen.ACCENT);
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
    static void draw(GuiGraphics g, String text, Vec3 d, float partial, float size) {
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
