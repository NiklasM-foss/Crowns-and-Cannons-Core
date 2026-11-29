package de.niklasmetzger.crownscore.boerse;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Nachrichten zwischen der Oberflaeche der Warenboerse und dem Server. Gegenstaende gehen immer als Einzelstueck plus long. */
public final class BoerseNetz {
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

    public record Eintrag(long id, boolean gesuch, String name, ItemStack ware, int menge, List<Preis> preise,
                          int lose, int loseGesamt, boolean eigen) {}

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
                        b.readVarInt(), b.readVarInt(), b.readBoolean()));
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
    public record Aktion(int art, long id, int lose, int option, boolean gesuch, ItemStack ware, int menge, List<Preis> preise) {
        public static final int AKTUALISIEREN = 0, ERSTELLEN = 1, ANNEHMEN = 2, ZURUECKZIEHEN = 3, ABHOLEN_LAGER = 4, ABHOLEN_INVENTAR = 5;

        public static Aktion einfach(int art, long id, int lose) {
            return new Aktion(art, id, lose, 0, false, ItemStack.EMPTY, 0, List.of());
        }

        public static Aktion annehmen(long id, int lose, int option) {
            return new Aktion(ANNEHMEN, id, lose, option, false, ItemStack.EMPTY, 0, List.of());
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
        }

        public static Aktion read(FriendlyByteBuf b) {
            return new Aktion(b.readVarInt(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readItem(), b.readVarInt(),
                    Preis.liste(b));
        }
    }
}
