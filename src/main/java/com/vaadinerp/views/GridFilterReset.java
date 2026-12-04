package com.vaadinerp.views;

import com.vaadinerp.views.GenericFormView.FilterCriteria;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Tombol Clear Filter: filter yang diketik user dihapus, saringan dari link/menu ({@code FILTER_*}) dipertahankan.
 * Kelas ini murni (tanpa Vaadin/Spring) supaya bisa diuji sendiri.
 */
final class GridFilterReset {

    private GridFilterReset() {
    }

    /** Salinan kriteria kolom-kolom {@code keys}; dipakai untuk mengingat saringan dari link. */
    static Map<String, FilterCriteria> snapshot(Map<String, FilterCriteria> filters, Collection<String> keys) {
        Map<String, FilterCriteria> out = new HashMap<>();
        for (String key : keys) {
            FilterCriteria source = filters.get(key);
            if (source != null) {
                FilterCriteria copy = new FilterCriteria();
                copy.operator = source.operator;
                copy.value = source.value;
                out.put(key, copy);
            }
        }
        return out;
    }

    /**
     * Dipanggil sebelum parameter link diterapkan: kolom yang disebut {@code FILTER_*} / {@code FILTER_OP_*}
     * dikembalikan ke default, supaya link tidak mewarisi operator sisa pemakaian sebelumnya di tab yang sama.
     */
    static void clearForLink(Map<String, FilterCriteria> filters, Collection<?> paramKeys,
            Map<String, Runnable> resets) {
        for (Object raw : paramKeys) {
            String key = raw == null ? "" : raw.toString().trim();
            String upper = key.toUpperCase();
            if (!upper.startsWith("FILTER_")) {
                continue;
            }
            String column = key.substring(upper.startsWith("FILTER_OP_") ? 10 : 7);
            resets.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(column)).findFirst()
                    .ifPresentOrElse(e -> e.getValue().run(),
                            () -> filters.keySet().removeIf(k -> k.equalsIgnoreCase(column)));
        }
    }

    /**
     * @param filters kriteria yang sedang dipakai grid (diubah di tempat)
     * @param link    saringan dari link, hasil {@link #snapshot}
     * @param resets  kolom yang tampil -> aksi mengosongkan kotak filternya (termasuk operator default)
     * @return true bila hasil query berubah, jadi grid perlu dimuat ulang
     */
    static boolean run(Map<String, FilterCriteria> filters, Map<String, FilterCriteria> link,
            Map<String, Runnable> resets) {
        Map<String, String> before = active(filters);
        resets.values().forEach(Runnable::run);
        filters.keySet().retainAll(resets.keySet()); // kriteria tersembunyi yang bukan dari link dibuang
        link.forEach((key, saved) -> {
            // Objek lama diubah di tempat: listener kotak filter memegang referensinya
            FilterCriteria c = filters.computeIfAbsent(key, k -> new FilterCriteria());
            c.operator = saved.operator;
            c.value = saved.value;
        });
        return !before.equals(active(filters));
    }

    /** Hanya kriteria yang benar-benar menyaring; Blank / Not blank menyaring tanpa nilai. */
    private static Map<String, String> active(Map<String, FilterCriteria> filters) {
        Map<String, String> out = new HashMap<>();
        filters.forEach((key, c) -> {
            if ("Blank".equals(c.operator) || "Not blank".equals(c.operator)) {
                out.put(key, c.operator);
            } else if (c.value != null && !c.value.isBlank()) {
                out.put(key, c.operator + "\n" + c.value);
            }
        });
        return out;
    }
}
