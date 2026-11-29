package de.niklasmetzger.crownscore.boerse;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Ein angeschlossenes Lager (Truhen, AE2-Netz, QIO, Create ...). Jede Lager-Mod bekommt eine eigene Umsetzung,
 * die Boerse kennt nur diese Schnittstelle. Anzahlen sind long, weil Netze mehr als int halten koennen.
 */
public interface Lager {
    /** Alles, was im Lager liegt, je Gegenstand zusammengefasst. */
    List<BoerseData.Posten> bestand();

    /** Wie viele von genau diesem Gegenstand (gleiche NBT) da sind. */
    default long menge(ItemStack proto) {
        long n = 0;
        for (BoerseData.Posten p : bestand()) if (ItemStack.isSameItemSameTags(p.proto, proto)) n += p.anzahl;
        return n;
    }

    /** Nimmt bis zu anzahl Stueck heraus und gibt zurueck, wie viele es wirklich waren. simulieren = nur pruefen. */
    long entnehmen(ItemStack proto, long anzahl, boolean simulieren);

    /** Legt anzahl Stueck hinein und gibt zurueck, wie viele NICHT hineinpassten. */
    long einlagern(ItemStack proto, long anzahl, boolean simulieren);

    /** Ist das Lager gerade erreichbar (Netz an, Nachbar vorhanden)? */
    boolean bereit();

    /** Kurzer Name fuer die Oberflaeche, z.B. "Truhen (3)" oder "ME-Netz". */
    String beschreibung();
}
