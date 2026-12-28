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
    public static final String[] COLOR_NAMES = {"Original", "Sugar-Gelb", "Pink", "Blau", "Gruen", "Weiss"};
    private static final int[] COLORS = {0, 0xFFD23F, 0xFF6FB5, 0x4DA6FF, 0x5BE37D, 0xF5F5F5};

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

            tint("item/totem_of_undying", c.totemColor, textures);
            tint("item/netherite_sword", c.swordColor, textures);
            tint("item/diamond_sword", c.swordColor, textures);

            float s = 0.68f * c.totemScale;
            String scale = "\"scale\":[" + s + "," + s + "," + s + "]";
            Files.writeString(models.resolve("totem_of_undying.json"),
                    "{\"parent\":\"minecraft:item/generated\","
                    + "\"textures\":{\"layer0\":\"minecraft:item/totem_of_undying\"},\"display\":{"
                    + "\"firstperson_righthand\":{\"rotation\":[0,-90,25],\"translation\":[1.13,3.2,1.13]," + scale + "},"
                    + "\"firstperson_lefthand\":{\"rotation\":[0,90,-25],\"translation\":[1.13,3.2,1.13]," + scale + "}}}");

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

    private static void tint(String name, int color, Path textures) throws Exception {
        Path target = textures.resolve(name + ".png");
        if (color == 0) {
            Files.deleteIfExists(target);
            return;
        }
        int rgb = COLORS[color];
        try (NativeImage image = vanilla(name)) {
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int p = image.getPixel(x, y);
                    int r = p >> 16 & 255, gr = p >> 8 & 255, b = p & 255;
                    int light = Math.min(255, (r * 3 + gr * 6 + b) / 10 + 50);
                    int nr = (rgb >> 16 & 255) * light / 255;
                    int ng = (rgb >> 8 & 255) * light / 255;
                    int nb = (rgb & 255) * light / 255;
                    image.setPixel(x, y, (p & 0xFF000000) | nr << 16 | ng << 8 | nb);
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
