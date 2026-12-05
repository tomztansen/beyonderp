package com.vaadinerp.components;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;

import java.util.Map;

/**
 * Detail pilihan dropdown LOV pada bean header: {@code <field>.id}, {@code <field>_label}, {@code <field>_record} dan
 * {@code <field>.<kolom>}. Dibaca filter popup/subform dan script (header.resourceid.msresourceid).
 * <p>
 * Dipanggil saat nilai dropdown berubah DAN sesudah record dimuat: record baru dengan nilai yang sama tidak memicu
 * value-change, sehingga detailnya tidak pernah terisi.
 */
public final class LovHeaderDetail {

    private LovHeaderDetail() {
    }

    public static void syncAll(Map<String, Object> bean, Map<String, Component> components) {
        components.forEach((field, component) -> sync(bean, field, component));
    }

    /** Buang detail lama lalu tulis ulang dari pilihan saat ini. Nilai utama {@code bean.get(field)} tidak disentuh. */
    public static void sync(Map<String, Object> bean, String field, Component component) {
        if (bean == null || !(component instanceof BandboxField || component instanceof LovComboBox
                || component instanceof LovSelect || component instanceof LovChosenBox)) {
            return;
        }
        // Dihapus lebih dulu: bila pembacaan record gagal, popup lebih baik kosong daripada memakai pilihan lama.
        String prefix = field + ".";
        bean.keySet().removeIf(key -> key != null && (key.equalsIgnoreCase(field + "_record")
                || key.equalsIgnoreCase(field + "_label")
                || key.regionMatches(true, 0, prefix, 0, prefix.length())));

        HasValue<?, ?> input = (HasValue<?, ?>) component;
        if (input.isEmpty()) {
            return;
        }
        Object value = input.getValue();
        if (!(value instanceof Map)) {
            bean.put(prefix + "id", value);
        }

        String label = null;
        Object record = null;
        if (component instanceof BandboxField<?, ?> bandbox) {
            label = bandbox.getDisplayLabel();
            record = bandbox.getSelectedItem();
        } else if (component instanceof LovComboBox combo) {
            label = combo.getDisplayLabel();
            record = combo.getSelectedRecord();
        } else if (component instanceof LovSelect select) {
            label = select.getDisplayLabel();
            record = select.getSelectedRecord();
        } else if (component instanceof LovChosenBox chosen) {
            label = chosen.getDisplayLabel();
        }
        if (label != null) {
            bean.put(field + "_label", label);
        }
        if (record instanceof Map<?, ?> columns) {
            bean.put(field + "_record", columns);
            columns.forEach((column, v) -> {
                if (column != null && v != null) {
                    // kolom "id" milik record boleh menimpa <field>.id di atas, sama seperti perilaku lama
                    bean.keySet().removeIf(key -> key != null && key.equalsIgnoreCase(prefix + column));
                    bean.put(prefix + column, v);
                }
            });
        }
    }
}
