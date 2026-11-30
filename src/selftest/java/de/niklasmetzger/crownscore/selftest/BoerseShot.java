package de.niklasmetzger.crownscore.selftest;

import de.niklasmetzger.crownscore.boerse.BoerseNetz;
import de.niklasmetzger.crownscore.client.BoerseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Screenshots der Warenboerse: nur mit -Dcrownscore.boerse=1 (./gradlew runClient -PboerseTest). Baut ueber
 * /cctest boersedemo die Ausstellung auf, fotografiert die Anschluesse, die Oberflaeche (Angebote, Gesuche, neuer
 * Auftrag, Preiswahl), die Seite im AE2-Handbuch und die Ponder-Szene. Bilder in run/screenshots/boerse_*.png.
 */
@Mod.EventBusSubscriber(modid = "crownscoretest", value = Dist.CLIENT)
public final class BoerseShot {
    private static final Logger LOG = LoggerFactory.getLogger("CCTEST");
    private static int ticks = -1;

    private BoerseShot() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !"1".equals(System.getProperty("crownscore.boerse"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ticks++;
        try {
            schritt(mc);
        } catch (Throwable t) {
            LOG.error("[CCTEST] FAIL Boerse-Client bei Tick {}: {}", ticks, t.toString(), t);
            ticks = 1990;
        }
    }

    private static void setze(String feld, Object wert) throws Exception {
        Field f = BoerseScreen.class.getDeclaredField(feld);
        f.setAccessible(true);
        f.set(null, wert);
    }

    private static Object hole(String feld) throws Exception {
        Field f = BoerseScreen.class.getDeclaredField(feld);
        f.setAccessible(true);
        return f.get(null);
    }

    private static void schritt(Minecraft mc) throws Exception {
        switch (ticks) {
            case 20 -> {
                if (mc.player.isDeadOrDying()) mc.player.respawn();
            }
            case 40 -> {
                LOG.info("[CCTEST] START Boerse-Client");
                mc.player.connection.sendCommand("gamemode creative");
                mc.player.connection.sendCommand("weather clear");
                mc.player.connection.sendCommand("cctest boersedemo");
            }
            case 60 -> mc.options.hideGui = true;
            case 260 -> shot(mc, "boerse_anschluesse.png");
            case 270 -> {
                mc.options.hideGui = false;
                mc.player.connection.sendCommand("cctest boersedemo oeffnen");
            }
            case 340 -> {
                LOG.info("[CCTEST] {} Boerse offen", mc.screen instanceof BoerseScreen ? "PASS" : "FAIL");
                shot(mc, "boerse_angebote.png");
            }
            case 350 -> {
                setze("reiter", 1);
                mc.setScreen(new BoerseScreen());
            }
            case 370 -> shot(mc, "boerse_gesuche.png");
            case 380 -> {
                // neuer Auftrag: Eichenstamm fuer 10 Diamanten oder 250 Geld
                setze("reiter", 3);
                setze("neuGesuch", false);
                setze("neuWare", new ItemStack(Items.OAK_LOG));
                ItemStack[] items = (ItemStack[]) hole("neuItem");
                items[0] = new ItemStack(Items.DIAMOND);
                String[] geld = (String[]) hole("sGeld"), menge = (String[]) hole("sItemMenge");
                geld[0] = "";
                menge[0] = "10";
                geld[1] = "250";
                setze("preisZeilen", 2);
                setze("pickerZiel", 2);
                setze("sMenge", "32");
                setze("sAnzahl", "2");
                mc.setScreen(new BoerseScreen());
            }
            case 400 -> shot(mc, "boerse_neu.png");
            case 402 -> {
                // Gesuch nach einem bestimmten Verzauberungsbuch: Auswahl aus allen Varianten
                setze("reiter", 3);
                setze("neuGesuch", true);
                setze("pickerZiel", 0);
                setze("sPicker", "mending");
                setze("neuWare", net.minecraft.world.item.EnchantedBookItem.createForEnchantment(
                        new net.minecraft.world.item.enchantment.EnchantmentInstance(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1)));
                mc.setScreen(new BoerseScreen());
                Method m = BoerseScreen.class.getDeclaredMethod("auswahl");
                m.setAccessible(true);
                List<?> l = (List<?>) m.invoke(mc.screen);
                long buecher = l.stream().filter(x -> ((BoerseNetz.Posten) x).item().is(Items.ENCHANTED_BOOK)
                        && !net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(((BoerseNetz.Posten) x).item()).isEmpty()).count();
                LOG.info("[CCTEST] {} Auswahl hat Verzauberungsbuecher ({})", buecher > 0 ? "PASS" : "FAIL", buecher);
            }
            case 408 -> shot(mc, "boerse_buch.png");
            case 410 -> {
                // Preiswahl beim Kauf: erstes Angebot mit mehreren Preisen
                setze("reiter", 0);
                BoerseScreen s = new BoerseScreen();
                mc.setScreen(s);
                Field st = BoerseScreen.class.getDeclaredField("stand");
                st.setAccessible(true);
                BoerseNetz.Stand stand = (BoerseNetz.Stand) st.get(null);
                for (BoerseNetz.Eintrag eintrag : stand.auftraege()) {
                    if (!eintrag.gesuch() && eintrag.preise().size() > 1 && !eintrag.eigen()) {
                        Field w = BoerseScreen.class.getDeclaredField("wahlId");
                        w.setAccessible(true);
                        w.setLong(s, eintrag.id());
                        break;
                    }
                }
            }
            case 430 -> shot(mc, "boerse_preiswahl.png");
            case 440 -> {
                mc.setScreen(null);
                // Seite im AE2-Handbuch (GuideME) per Reflection, GuideME ist nur zur Laufzeit da
                Class<?> anchor = Class.forName("guideme.PageAnchor");
                Object a = anchor.getMethod("page", ResourceLocation.class).invoke(null, new ResourceLocation("crownscore", "boersenanschluss_me.md"));
                Method open = Class.forName("guideme.GuidesCommon").getMethod("openGuide", net.minecraft.world.entity.player.Player.class, ResourceLocation.class, anchor);
                open.invoke(null, mc.player, new ResourceLocation("ae2", "guide"), a);
            }
            case 520 -> shot(mc, "boerse_handbuch.png");
            case 530 -> {
                mc.setScreen(null);
                var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new ResourceLocation("crownscore", "boersenanschluss_create"));
                mc.setScreen(net.createmod.ponder.foundation.ui.PonderUI.of(new ItemStack(item)));
            }
            case 800 -> shot(mc, "boerse_ponder_1.png");
            case 1100 -> shot(mc, "boerse_ponder_2.png");
            case 1400 -> shot(mc, "boerse_ponder_3.png");
            case 1420 -> {
                LOG.info("[CCTEST] Boerse-Client FERTIG");
                mc.stop();
            }
            case 2000 -> mc.stop();
            default -> {
            }
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> LOG.info("[CCTEST] {}", msg.getString()));
    }
}
