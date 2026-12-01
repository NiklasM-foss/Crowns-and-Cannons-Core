package de.niklasmetzger.crownscore.boerse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten zwischen der Oberflaeche der Warenboerse und dem Server. Gegenstaende gehen immer als Einzelstueck plus long. */
public final class BoerseNetz {
    /**
     * Passt ein vorhandenes Stueck zu einem gewuenschten? Gleicher Gegenstand, gleiche Verzauberungen (Reihenfolge egal)
     * und gleiche uebrige Daten. Reparaturkosten vom Amboss zaehlen nicht, sonst passt ein kombiniertes Buch nie.
     */
    public static boolean passt(ItemStack gewollt, ItemStack da) {
        if (gewollt.isEmpty() || da.isEmpty() || !gewollt.is(da.getItem())) return false;
        if (ItemStack.isSameItemSameTags(gewollt, da)) return true;
        if (!EnchantmentHelper.getEnchantments(gewollt).equals(EnchantmentHelper.getEnchantments(da))) return false;
        return rest(gewollt).equals(rest(da));
    }

    private static CompoundTag rest(ItemStack s) {
        CompoundTag t = s.getTag() == null ? new CompoundTag() : s.getTag().copy();
        t.remove("RepairCost");
        t.remove("Enchantments");
        t.remove("StoredEnchantments");
        return t;
    }

    /** Name mit Verzauberungen, z.B. "Verzaubertes Buch (Reparatur)". Uebersetzbar, jeder Client zeigt seine Sprache. */
    public static MutableComponent anzeige(ItemStack s) {
        MutableComponent c = s.getHoverName().copy();
        var e = EnchantmentHelper.getEnchantments(s);
        if (e.isEmpty() || (s.hasCustomHoverName() && !s.is(Items.ENCHANTED_BOOK))) return c;
        c.append(" (");
        boolean erst = true;
        for (var x : e.entrySet()) {
            if (!erst) c.append(", ");
            erst = false;
            Enchantment en = x.getKey();
            c.append(Component.translatable(en.getDescriptionId()));
            if (en.getMaxLevel() > 1 || x.getValue() > 1) c.append(" ").append(Component.translatable("enchantment.level." + x.getValue()));
        }
        return c.append(")");
    }

    private BoerseNetz() {}

    public record Posten(ItemStack item, long anzahl) {}

    /** Ein Preis je Los: Geld und/oder menge x item (item leer = nur Geld). */
    public record Preis(double geld, ItemStack item, int menge) {
        public boolean mitItem() {
            return !item.isEmpty() && menge > 0;
        }

        void write(FriendlyByteBuf b) {
            b.writeDouble(geld);
            b.writeItem(item);
            b.writeVarInt(menge);
        }

        static Preis read(FriendlyByteBuf b) {
            return new Preis(b.readDouble(), b.readItem(), b.readVarInt());
        }

        static void liste(FriendlyByteBuf b, List<Preis> l) {
            b.writeVarInt(l.size());
            for (Preis p : l) p.write(b);
        }

        static List<Preis> liste(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 3);
            List<Preis> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(read(b));
            return l;
        }
    }

    /** frist = Restzeit in ms, 0 = ohne Frist. */
    public record Eintrag(long id, boolean gesuch, String name, ItemStack ware, int menge, List<Preis> preise,
                          int lose, int loseGesamt, boolean eigen, long frist) {}

    /** Server -> Client: alles, was die Oberflaeche zeigt. oeffnen = Fenster aufmachen (sonst nur aktualisieren). */
    public record Stand(boolean oeffnen, String anschluss, boolean lagerBereit, String konto, double kontostand, double gebuehr,
                        List<Posten> bestand, List<Eintrag> auftraege, List<Posten> abholfach, String meldung) {
        public void write(FriendlyByteBuf b) {
            b.writeBoolean(oeffnen);
            b.writeUtf(anschluss, 200);
            b.writeBoolean(lagerBereit);
            b.writeUtf(konto, 100);
            b.writeDouble(kontostand);
            b.writeDouble(gebuehr);
            posten(b, bestand);
            b.writeVarInt(auftraege.size());
            for (Eintrag e : auftraege) {
                b.writeVarLong(e.id());
                b.writeBoolean(e.gesuch());
                b.writeUtf(e.name(), 100);
                b.writeItem(e.ware());
                b.writeVarInt(e.menge());
                Preis.liste(b, e.preise());
                b.writeVarInt(e.lose());
                b.writeVarInt(e.loseGesamt());
                b.writeBoolean(e.eigen());
                b.writeVarLong(e.frist());
            }
            posten(b, abholfach);
            b.writeUtf(meldung, 300);
        }

        public static Stand read(FriendlyByteBuf b) {
            boolean oe = b.readBoolean();
            String an = b.readUtf(200);
            boolean bereit = b.readBoolean();
            String konto = b.readUtf(100);
            double stand = b.readDouble(), geb = b.readDouble();
            List<Posten> best = posten(b);
            int n = Math.min(b.readVarInt(), 2000);
            List<Eintrag> l = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                l.add(new Eintrag(b.readVarLong(), b.readBoolean(), b.readUtf(100), b.readItem(), b.readVarInt(), Preis.liste(b),
                        b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarLong()));
            }
            List<Posten> fach = posten(b);
            return new Stand(oe, an, bereit, konto, stand, geb, best, l, fach, b.readUtf(300));
        }

        private static void posten(FriendlyByteBuf b, List<Posten> l) {
            b.writeVarInt(l.size());
            for (Posten p : l) {
                b.writeItem(p.item());
                b.writeVarLong(p.anzahl());
            }
        }

        private static List<Posten> posten(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 4000);
            List<Posten> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new Posten(b.readItem(), b.readVarLong()));
            return l;
        }
    }

    /** Client -> Server: eine Handlung in der Oberflaeche. */
    /** fristStunden nur beim Erstellen: 0 = ohne Frist. */
    public record Aktion(int art, long id, int lose, int option, boolean gesuch, ItemStack ware, int menge, List<Preis> preise, int fristStunden) {
        public static final int AKTUALISIEREN = 0, ERSTELLEN = 1, ANNEHMEN = 2, ZURUECKZIEHEN = 3, ABHOLEN_LAGER = 4, ABHOLEN_INVENTAR = 5, PREISE = 6;

        public Aktion(int art, long id, int lose, int option, boolean gesuch, ItemStack ware, int menge, List<Preis> preise) {
            this(art, id, lose, option, gesuch, ware, menge, preise, 0);
        }

        public static Aktion einfach(int art, long id, int lose) {
            return new Aktion(art, id, lose, 0, false, ItemStack.EMPTY, 0, List.of(), 0);
        }

        public static Aktion annehmen(long id, int lose, int option) {
            return new Aktion(ANNEHMEN, id, lose, option, false, ItemStack.EMPTY, 0, List.of(), 0);
        }

        public void write(FriendlyByteBuf b) {
            b.writeVarInt(art);
            b.writeVarLong(id);
            b.writeVarInt(lose);
            b.writeVarInt(option);
            b.writeBoolean(gesuch);
            b.writeItem(ware);
            b.writeVarInt(menge);
            Preis.liste(b, preise);
            b.writeVarInt(fristStunden);
        }

        public static Aktion read(FriendlyByteBuf b) {
            return new Aktion(b.readVarInt(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readItem(), b.readVarInt(),
                    Preis.liste(b), b.readVarInt());
        }
    }

    /**
     * Preisverlauf eines Gegenstands (nur Abschluesse gegen reines Geld, Preis je Stueck). tage = Durchschnitt je Tag
     * der letzten 30 Tage, aeltester zuerst, NaN = an dem Tag kein Abschluss.
     */
    public record PreisInfo(ItemStack item, double letzter, double schnitt7, long menge7, long menge30, int abschluesse, double[] tage,
                            double min30, double max30) {}

    /** Server -> Client: Preisverlauf aller gehandelten Gegenstaende, meistgehandelte zuerst. */
    public record Preise(List<PreisInfo> liste) {
        public void write(FriendlyByteBuf b) {
            b.writeVarInt(liste.size());
            for (PreisInfo p : liste) {
                b.writeItem(p.item());
                b.writeDouble(p.letzter());
                b.writeDouble(p.schnitt7());
                b.writeVarLong(p.menge7());
                b.writeVarLong(p.menge30());
                b.writeVarInt(p.abschluesse());
                b.writeVarInt(p.tage().length);
                for (double d : p.tage()) b.writeDouble(d);
                b.writeDouble(p.min30());
                b.writeDouble(p.max30());
            }
        }

        public static Preise read(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 1000);
            List<PreisInfo> l = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                ItemStack it = b.readItem();
                double letzter = b.readDouble(), schnitt = b.readDouble();
                long m7 = b.readVarLong(), m30 = b.readVarLong();
                int ab = b.readVarInt();
                int t = Math.min(b.readVarInt(), 400);
                double[] tage = new double[t];
                for (int k = 0; k < t; k++) tage[k] = b.readDouble();
                l.add(new PreisInfo(it, letzter, schnitt, m7, m30, ab, tage, b.readDouble(), b.readDouble()));
            }
            return new Preise(l);
        }
    }
}
