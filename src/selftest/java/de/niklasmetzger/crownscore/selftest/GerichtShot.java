package de.niklasmetzger.crownscore.selftest;

import de.niklasmetzger.crownscore.client.GerichtScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Screenshots des Gerichts: nur mit -Dcrownscore.gericht=1 (./gradlew runClient -PboerseTest -PgerichtTest). Baut mit
 * /cctest gerichtdemo einen Gerichtssaal mit laufender Verhandlung (Discord gespielt) und fotografiert Saal und Richterpult.
 */
@Mod.EventBusSubscriber(modid = "crownscoretest", value = Dist.CLIENT)
public final class GerichtShot {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static int ticks = -1;

    private GerichtShot() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !"1".equals(System.getProperty("crownscore.gericht"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        try {
            switch (ticks) {
                case 20 -> {
                    if (mc.player.isDeadOrDying()) mc.player.respawn();
                }
                case 40 -> {
                    LOG.info("[CCTEST] START Gericht-Client");
                    mc.player.connection.sendCommand("gamemode creative");
                    mc.player.connection.sendCommand("weather clear");
                    mc.player.connection.sendCommand("cctest gerichtdemo");
                }
                case 60 -> mc.options.hideGui = true;
                case 240 -> shot(mc, "gericht_saal.png");
                case 250 -> {
                    mc.options.hideGui = false;
                    mc.player.connection.sendCommand("cctest gerichtdemo oeffnen");
                }
                case 320 -> {
                    LOG.info("[CCTEST] {} Richterpult offen", mc.screen instanceof GerichtScreen ? "PASS" : "FAIL");
                    shot(mc, "gericht_pult.png");
                }
                case 340 -> {
                    LOG.info("[CCTEST] Gericht-Client FERTIG");
                    mc.stop();
                }
                case 2000 -> mc.stop();
                default -> {
                }
            }
        } catch (Throwable t) {
            LOG.error("[CCTEST] FAIL Gericht-Client bei Tick {}: {}", ticks, t.toString(), t);
            ticks = 1990;
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("[CCTEST] {}", msg.getString()));
    }
}
