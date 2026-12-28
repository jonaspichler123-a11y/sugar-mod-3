package de.sugar.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Kurzer Trailer beim ersten Server-Beitritt. Klick oder Esc ueberspringt. */
public class IntroScreen extends Screen {
    private static final Identifier LOGO =
            Identifier.fromNamespaceAndPath(SugarClient.ID, "textures/gui/logo.png");
    private static final long SCENE = 2800;
    private static final String[][] SCENES = {
            {"Willkommen bei", "Sugar"},
            {"Unser Clan auf HugoSMP", "Sugar 1  -  Sugar 2  -  Sugar 3  und mehr"},
            {"Zusammen chatten, bauen, kaempfen", "Alles in einem Menue"},
            {"Deine Menue-Taste oeffnet alles", "Viel Spass!"}};

    private long start;
    private int lastScene = -1;

    public IntroScreen() {
        super(Component.literal("Sugar Intro"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (start == 0) start = System.currentTimeMillis();
        long time = System.currentTimeMillis() - start;
        int scene = (int) (time / SCENE);
        if (scene >= SCENES.length) {
            onClose();
            return;
        }
        if (scene != lastScene && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 0.8f + scene * 0.2f);
            lastScene = scene;
        }
        float t = (time % SCENE) / (float) SCENE;
        float fade = Math.min(1f, Math.min(t * 4f, (1f - t) * 4f));
        float ease = 1f - (float) Math.pow(1f - Math.min(1f, t * 2.5f), 3);

        g.fillGradient(0, 0, width, height, 0xF0151324, 0xF03A2540);
        // fallende Zuckerkristalle
        for (int i = 0; i < 40; i++) {
            int x = (i * 97 + 13) % Math.max(1, width);
            int y = (int) ((time / (12 + i % 5 * 4) + i * 53) % Math.max(1, height));
            g.fill(x, y, x + 2, y + 2, i % 3 == 0 ? 0xAAF5A623 : 0x66FFFFFF);
        }

        float size = scene == 0 ? 0.6f + 0.4f * ease : 0.75f;
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, height / 2f - 40);
        g.pose().scale(size, size);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, -98, -14, 0f, 0f, 195, 27, 195, 27);
        g.pose().popMatrix();

        int alpha = Math.max(8, (int) (fade * 255)) << 24;
        int slide = (int) ((1f - ease) * 30);
        g.drawCenteredString(font, SCENES[scene][0], width / 2 - slide, height / 2, alpha | 0xF5A623);
        g.drawCenteredString(font, SCENES[scene][1], width / 2 + slide, height / 2 + 16, alpha | 0xEDEBFA);
        if (scene == 2) {
            ItemStack[] icons = {new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.NETHERITE_SWORD),
                    new ItemStack(Items.END_CRYSTAL), new ItemStack(Items.COMPASS)};
            for (int i = 0; i < icons.length; i++) {
                g.renderItem(icons[i], width / 2 - 52 + i * 30, height / 2 + 36 + slide);
            }
        }
        g.fill(0, height - 2, (int) (width * time / (float) (SCENE * SCENES.length)), height, 0xFFF5A623);
        g.drawString(font, "Klicken zum Ueberspringen", 6, height - 14, 0xFF9893B8, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
