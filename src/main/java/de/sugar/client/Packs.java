package de.sugar.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Schaltet das Anti-Leak-Pack und erzeugt das Studio-Pack. */
public final class Packs {
    private static final String ANTI_LEAK = SugarClient.ID + ":antileak";
    private static final String STUDIO = "file/SugarStudio";
    public static boolean isAntiLeak() {
        return Minecraft.getInstance().getResourcePackRepository().getSelectedIds().contains(ANTI_LEAK);
    }

    public static void toggleAntiLeak() {
        Minecraft mc = Minecraft.getInstance();
        var repo = mc.getResourcePackRepository();
        if (isAntiLeak()) repo.removePack(ANTI_LEAK);
        else repo.addPack(ANTI_LEAK);
        mc.options.updateResourcePacks(repo);
    }

    public static void applyStudio() {
        Minecraft mc = Minecraft.getInstance();
        Config c = SugarClient.config;
        try {
            Path root = mc.gameDirectory.toPath().resolve("resourcepacks/SugarStudio");
            Path textures = root.resolve("assets/minecraft/textures");
            Path models = root.resolve("assets/minecraft/models/item");
            Files.createDirectories(textures.resolve("item"));
            Files.createDirectories(textures.resolve("block"));
            Files.createDirectories(models);
            Files.writeString(root.resolve("pack.mcmeta"),
                    "{\"pack\":{\"description\":\"Sugar Studio\",\"min_format\":75,\"max_format\":75}}");

            tint("item/totem_of_undying", c.totemHex, textures);
            tint("item/netherite_sword", c.swordHex, textures);
            tint("item/diamond_sword", c.swordHex, textures);

            float s = 0.68f * c.totemScale;
            String scale = "\"scale\":[" + s + "," + s + "," + s + "]";
            float up = 3.2f + c.holdUp * 1.6f;
            float in = 1.13f - c.holdUp * 0.8f;
            String pop = "\"scale\":[" + c.popScale + "," + c.popScale + "," + c.popScale + "]";
            Files.writeString(models.resolve("totem_of_undying.json"),
                    "{\"parent\":\"minecraft:item/generated\","
                    + "\"textures\":{\"layer0\":\"minecraft:item/totem_of_undying\"},\"display\":{"
                    + "\"fixed\":{\"rotation\":[0,180,0]," + pop + "},"
                    + "\"firstperson_righthand\":{\"rotation\":[0,-90,25],\"translation\":[" + in + "," + up + ",1.13]," + scale + "},"
                    + "\"firstperson_lefthand\":{\"rotation\":[0,90,-25],\"translation\":[" + in + "," + up + ",1.13]," + scale + "}}}");

            lowFire("block/fire_0", c.lowFire, textures);
            lowFire("block/fire_1", c.lowFire, textures);

            var repo = mc.getResourcePackRepository();
            repo.reload();
            boolean active = repo.getSelectedIds().contains(STUDIO);
            repo.addPack(STUDIO);
            if (active) mc.reloadResourcePacks();
            else mc.options.updateResourcePacks(repo);
        } catch (Exception e) {
            SugarClient.LOG.warn("Studio-Pack konnte nicht erstellt werden", e);
        }
    }

    /** Liest immer die Originaltextur, damit sich Farben nicht ueberlagern. */
    private static NativeImage vanilla(String name) throws Exception {
        var supplier = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES,
                Identifier.withDefaultNamespace("textures/" + name + ".png"));
        try (InputStream in = supplier.get()) {
            return NativeImage.read(in);
        }
    }

    public static int tinted(int pixel, int rgb) {
        int r = pixel >> 16 & 255, gr = pixel >> 8 & 255, b = pixel & 255;
        int light = Math.min(255, (r * 3 + gr * 6 + b) / 10 + 50);
        int nr = (rgb >> 16 & 255) * light / 255;
        int ng = (rgb >> 8 & 255) * light / 255;
        int nb = (rgb & 255) * light / 255;
        return (pixel & 0xFF000000) | nr << 16 | ng << 8 | nb;
    }

    /** -1 bedeutet Originalfarbe */
    public static int rgb(String hex) {
        return hex != null && hex.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(hex, 16) : -1;
    }

    /** Pixel der Originaltextur fuer die Vorschau im Studio */
    public static int[][] pixels(String name) {
        try (NativeImage image = vanilla(name)) {
            int[][] out = new int[image.getWidth()][image.getHeight()];
            for (int x = 0; x < out.length; x++) {
                for (int y = 0; y < out[x].length; y++) out[x][y] = image.getPixel(x, y);
            }
            return out;
        } catch (Exception e) {
            SugarClient.LOG.warn("Vorschau nicht lesbar", e);
            return new int[0][0];
        }
    }

    private static void tint(String name, String hex, Path textures) throws Exception {
        Path target = textures.resolve(name + ".png");
        int color = rgb(hex);
        if (color < 0) {
            Files.deleteIfExists(target);
            return;
        }
        try (NativeImage image = vanilla(name)) {
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    image.setPixel(x, y, tinted(image.getPixel(x, y), color));
                }
            }
            image.writeToFile(target);
        }
    }

    private static void lowFire(String name, boolean on, Path textures) throws Exception {
        Path target = textures.resolve(name + ".png");
        Path meta = textures.resolve(name + ".png.mcmeta");
        if (!on) {
            Files.deleteIfExists(target);
            Files.deleteIfExists(meta);
            return;
        }
        try (NativeImage image = vanilla(name)) {
            int frame = image.getWidth();
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    if (y % frame < frame / 2) image.setPixel(x, y, 0);
                }
            }
            image.writeToFile(target);
            Files.writeString(meta, "{\"animation\":{}}");
        }
    }
}
