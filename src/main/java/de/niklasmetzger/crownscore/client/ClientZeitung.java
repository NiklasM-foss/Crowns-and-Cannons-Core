package de.niklasmetzger.crownscore.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import de.niklasmetzger.crownscore.CrownsCore;
import de.niklasmetzger.crownscore.config.CrownsClientConfig;
import de.niklasmetzger.crownscore.net.CcNetwork;
import de.niklasmetzger.crownscore.zeitung.ZeitungNetz;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Zeitung im Client: Ausgaben und Fotos vom Server zwischenspeichern, Fotos aufnehmen (Reporter-Kamera oder auf
 * Anfrage des Servers) und hochladen. Aufgenommen wird nur das Spielbild ohne Bedienelemente.
 */
@Mod.EventBusSubscriber(modid = CrownsCore.MODID, value = Dist.CLIENT)
public final class ClientZeitung {
    /** Fotos als Texturen: ID -> {Textur, Breite, Hoehe}. */
    record Bild(ResourceLocation tex, int breite, int hoehe) {}

    static final Map<String, Bild> BILDER = new HashMap<>();
    static final Map<Integer, JsonObject> AUSGABEN = new HashMap<>();
    /** Zuletzt angezeigte neueste Ausgabe (fuer Anfrage nr 0). */
    static int neueste;

    // Aufnahme: warten (Bilder, bis die Bedienelemente weg sind), dann fotografieren
    private static int warten = -1;
    private static long token;
    private static boolean kamera, altHide;
    /** Server-Anfrage, waehrend ein Fenster offen war: noch so viele Ticks warten. */
    private static long offenToken;
    private static int offenTicks;

    private ClientZeitung() {}

    // ---------------------------------------------------------------- Lesen

    public static void lesen(int nr) {
        List<String> habe = new ArrayList<>(BILDER.keySet());
        CcNetwork.CHANNEL.sendToServer(new ZeitungNetz.Anfrage(nr, habe.size() > 200 ? habe.subList(0, 200) : habe));
        Minecraft.getInstance().setScreen(new ZeitungScreen(nr));
    }

    public static void inhalt(int nr, String json, boolean oeffnen) {
        JsonObject o = null;
        if (!json.isEmpty()) {
            try {
                o = JsonParser.parseString(json).getAsJsonObject();
                AUSGABEN.put(nr, o);
            } catch (RuntimeException e) {
                CrownsCore.LOGGER.warn("Zeitung: Ausgabe {} nicht lesbar", nr);
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ZeitungScreen z && (z.nr == nr || z.nr == 0)) z.setzen(nr, o);
        else if (oeffnen) {
            ZeitungScreen z = new ZeitungScreen(nr);
            mc.setScreen(z);
            z.setzen(nr, o);
        }
    }

    public static void bild(String id, byte[] jpg) {
        if (BILDER.containsKey(id)) return;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpg));
            if (img == null) return;
            NativeImage n = new NativeImage(img.getWidth(), img.getHeight(), false);
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int argb = img.getRGB(x, y);
                    // NativeImage erwartet ABGR
                    int abgr = 0xFF000000 | ((argb & 0xFF) << 16) | (argb & 0xFF00) | ((argb >> 16) & 0xFF);
                    n.setPixelRGBA(x, y, abgr);
                }
            }
            ResourceLocation rl = new ResourceLocation(CrownsCore.MODID, "zeitung/" + id);
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(n));
            BILDER.put(id, new Bild(rl, img.getWidth(), img.getHeight()));
        } catch (Exception e) {
            CrownsCore.LOGGER.warn("Zeitung: Foto {} nicht lesbar: {}", id, e.toString());
        }
    }

    public static void leeren() {
        for (Bild b : BILDER.values()) Minecraft.getInstance().getTextureManager().release(b.tex());
        BILDER.clear();
        AUSGABEN.clear();
    }

    // ---------------------------------------------------------------- Fotografieren

    /** Reporter-Kamera: Foto machen, danach Bildunterschrift. */
    public static void kamera() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || warten >= 0) return;
        starten(0, true);
    }

    /** Der Server bittet um ein Foto (Ereignis oder unterwegs). */
    public static void fotoAnfrage(long t, String anlass) {
        if (!CrownsClientConfig.ZEITUNG_FOTOS.get() || warten >= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            // Erst wenn das Fenster zu ist (hoechstens 10 Sekunden warten)
            offenToken = t;
            offenTicks = 200;
            return;
        }
        starten(t, false);
    }

    private static void starten(long t, boolean k) {
        Minecraft mc = Minecraft.getInstance();
        token = t;
        kamera = k;
        altHide = mc.options.hideGui;
        mc.options.hideGui = true;
        warten = 3;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || offenTicks <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        offenTicks--;
        if (mc.screen == null && mc.player != null && warten < 0) {
            offenTicks = 0;
            starten(offenToken, false);
        }
    }

    @SubscribeEvent
    public static void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || warten < 0) return;
        if (warten-- > 0) return;
        Minecraft mc = Minecraft.getInstance();
        NativeImage bild;
        try {
            bild = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        } catch (Exception ex) {
            mc.options.hideGui = altHide;
            CrownsCore.LOGGER.warn("Zeitung: Foto fehlgeschlagen: {}", ex.toString());
            return;
        } finally {
            warten = -1;
        }
        mc.options.hideGui = altHide;
        final long t = token;
        final boolean k = kamera;
        // In BufferedImage kopieren (NativeImage nur auf diesem Thread), verkleinern und kodieren im Hintergrund
        int w = bild.getWidth(), h = bild.getHeight();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = bild.getPixelRGBA(x, y);
                px[y * w + x] = ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 0xFF);
            }
        }
        bild.close();
        CompletableFuture.supplyAsync(() -> jpeg(px, w, h)).thenAccept(jpg -> mc.execute(() -> {
            if (jpg == null) return;
            if (k) {
                mc.setScreen(new FotoScreen(jpg));
            } else {
                senden(t, jpg, "");
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("§8[Zeitung] Foto für die Zeitung aufgenommen (abschaltbar in config/crownscore-client.toml)"), false);
                }
            }
        }));
    }

    /** Auf hoechstens 960 Pixel Breite verkleinern und als JPEG kodieren. */
    static byte[] jpeg(int[] px, int w, int h) {
        try {
            BufferedImage src = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            src.setRGB(0, 0, w, h, px, 0, w);
            int nw = Math.min(960, w), nh = Math.max(1, h * nw / w);
            BufferedImage dst = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, nw, nh, null);
            g.dispose();
            ImageWriter wr = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam p = wr.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.82f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
                wr.setOutput(ios);
                wr.write(null, new IIOImage(dst, null, null), p);
            }
            wr.dispose();
            return out.toByteArray();
        } catch (Exception e) {
            CrownsCore.LOGGER.warn("Zeitung: Foto nicht kodiert: {}", e.toString());
            return null;
        }
    }

    /** In Stuecken an den Server. */
    static void senden(long t, byte[] jpg, String unterschrift) {
        int teile = (jpg.length + ZeitungNetz.TEIL - 1) / ZeitungNetz.TEIL;
        for (int i = 0; i < teile; i++) {
            int von = i * ZeitungNetz.TEIL, bis = Math.min(jpg.length, von + ZeitungNetz.TEIL);
            byte[] d = java.util.Arrays.copyOfRange(jpg, von, bis);
            CcNetwork.CHANNEL.sendToServer(new ZeitungNetz.FotoTeil(t, i, teile, d, i == 0 ? unterschrift : ""));
        }
    }
}
