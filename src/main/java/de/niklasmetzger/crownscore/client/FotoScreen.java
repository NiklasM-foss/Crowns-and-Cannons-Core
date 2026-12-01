package de.niklasmetzger.crownscore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Reporter-Kamera: Vorschau des Fotos, Bildunterschrift eingeben, einreichen oder verwerfen. */
public class FotoScreen extends Screen {
    private static int zaehler;
    private final byte[] jpg;
    private final String id;
    private EditBox text;

    public FotoScreen(byte[] jpg) {
        super(Component.literal("Foto für die Zeitung"));
        this.jpg = jpg;
        this.id = "vorschau" + (++zaehler);
        ClientZeitung.bild(id, jpg);
    }

    @Override
    protected void init() {
        int w = Math.min(360, width - 20), x = (width - w) / 2, y = height - 56;
        text = new EditBox(font, x, y, w, 18, Component.literal("Bildunterschrift"));
        text.setMaxLength(150);
        text.setHint(Component.literal("Bildunterschrift, z.B. Die neue Brücke von Hafenstadt"));
        addRenderableWidget(text);
        setInitialFocus(text);
        addRenderableWidget(Button.builder(Component.literal("Einreichen"), b -> einreichen(text.getValue())).bounds(x + w - 120, y + 24, 120, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Verwerfen"), b -> onClose()).bounds(x, y + 24, 100, 20).build());
    }

    /** Foto mit Bildunterschrift an die Redaktion schicken und schliessen. */
    public void einreichen(String unterschrift) {
        ClientZeitung.senden(0, jpg, unterschrift.trim());
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, "Foto für die Zeitung", width / 2, 8, 0xFFE8C267);
        ClientZeitung.Bild b = ClientZeitung.BILDER.get(id);
        if (b != null) {
            int maxW = width - 40, maxH = height - 100;
            double s = Math.min(maxW / (double) b.breite(), maxH / (double) b.hoehe());
            int bw = (int) (b.breite() * s), bh = (int) (b.hoehe() * s);
            int x = (width - bw) / 2, y = 22;
            g.fill(x - 2, y - 2, x + bw + 2, y + bh + 2, 0xFFE8C267);
            g.blit(b.tex(), x, y, bw, bh, 0, 0, b.breite(), b.hoehe(), b.breite(), b.hoehe());
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void removed() {
        ClientZeitung.Bild b = ClientZeitung.BILDER.remove(id);
        if (b != null) Minecraft.getInstance().getTextureManager().release(b.tex());
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
