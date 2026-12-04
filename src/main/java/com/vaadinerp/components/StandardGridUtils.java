package com.vaadinerp.components;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.HeaderRow;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.textfield.TextFieldVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadinerp.service.XlsxExport;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class StandardGridUtils {

    public static class FilterCriteria {
        public String operator = "Contains";
        public String value = "";
    }

    // Label operator filter tanggal. Dipakai bersama oleh header grid dan
    // DynamicDataService.buildWhereClause -- jangan diubah di satu sisi saja.
    public static final String DATE_OP_EQUALS = "Equals";
    public static final String DATE_OP_FROM = "\u2265 From date";
    public static final String DATE_OP_TO = "\u2264 To date";
    public static final String DATE_OP_BETWEEN = "Between";

    /**
     * Sel filter tanggal untuk header row grid. Operator biasa (Equals, >=, <=, Blank)
     * memakai satu DatePicker seperti kolom lain. Operator "Between" menukar isi sel
     * jadi field teks read-only berisi rentang yang dipilih, dan dua DatePicker-nya
     * pindah ke dalam Popover yang dibuka lewat ikon kalender di kanan field. Popover
     * dipilih ketimbang picker kedua inline karena sel header grid terlalu sempit untuk
     * dua field, sementara overlay tidak terikat lebar sel.
     *
     * Tiap view punya kelas FilterCriteria-nya sendiri (ada 6 salinan di proyek ini),
     * jadi helper ini tidak menyentuh kriteria langsung -- operator dan nilainya
     * disetor lewat consumer, lalu {@code onChange} memicu applyFilters milik
     * pemanggil.
     *
     * Nilai Between dikirim sebagai {@code "yyyy-MM-dd|yyyy-MM-dd"} dan hanya berubah
     * lewat tombol Apply, jadi satu rentang = satu query, bukan dua. Rentang setengah
     * matang tidak pernah terkirim karena Apply baru aktif setelah dua sisi terisi --
     * tapi format tetap diperiksa ulang di
     * {@code DynamicDataService.parseDateFilterRange}, karena nilai filter juga bisa
     * datang dari deep-link yang tidak lewat UI ini.
     */
    public static Component buildDateFilterCell(Consumer<String> operatorSink, Consumer<String> valueSink,
            Runnable onChange) {
        return buildDateFilterCell(operatorSink, valueSink, onChange, reset -> {
        });
    }

    /**
     * Sama dengan di atas, plus menyetor aksi "kosongkan sel ini" lewat {@code resetSink} (dipakai tombol
     * Clear Filter). Aksi itu mengembalikan operator ke Equals dan mengosongkan nilai tanpa memicu
     * {@code onChange}, supaya pemanggil cukup query sekali setelah semua kolom dikosongkan.
     */
    public static Component buildDateFilterCell(Consumer<String> operatorSink, Consumer<String> valueSink,
            Runnable onChange, Consumer<Runnable> resetSink) {
        DatePicker singlePicker = buildSmallDatePicker("Filter...");

        Button filterButton = new Button(VaadinIcon.FILTER.create());
        filterButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        filterButton.getStyle().set("cursor", "pointer");
        filterButton.getElement().setProperty("title", DATE_OP_EQUALS);
        singlePicker.setPrefixComponent(filterButton);

        TextField rangeField = new TextField();
        rangeField.setReadOnly(true);
        rangeField.setPlaceholder("From - To");
        rangeField.setWidthFull();
        rangeField.addThemeVariants(TextFieldVariant.LUMO_SMALL);
        rangeField.setVisible(false);

        Button calendarButton = new Button(VaadinIcon.CALENDAR.create());
        calendarButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        calendarButton.getStyle().set("cursor", "pointer");
        calendarButton.getElement().setProperty("title", "Pick date range");
        rangeField.setSuffixComponent(calendarButton);

        DatePicker fromPicker = buildSmallDatePicker("From");
        DatePicker toPicker = buildSmallDatePicker("To");

        Button applyButton = new Button("Apply");
        applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        applyButton.setEnabled(false);
        Button clearButton = new Button("Clear");
        clearButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);

        VerticalLayout popoverContent = new VerticalLayout(fromPicker, toPicker,
                new HorizontalLayout(applyButton, clearButton));
        popoverContent.setPadding(false);
        popoverContent.setSpacing(false);
        popoverContent.getThemeList().add("spacing-s");

        Popover rangePopover = new Popover();
        rangePopover.setTarget(calendarButton);
        rangePopover.setPosition(PopoverPosition.BOTTOM_END);
        rangePopover.setWidth("15em");
        rangePopover.add(popoverContent);

        String[] uiOperator = { DATE_OP_EQUALS };
        // Nilai Between disimpan terpisah: ia hanya berubah lewat Apply/Clear, bukan
        // setiap kali salah satu picker di popover disentuh.
        String[] rangeValue = { "" };

        Runnable emit = () -> {
            String op = uiOperator[0];
            if (DATE_OP_BETWEEN.equals(op)) {
                operatorSink.accept(DATE_OP_BETWEEN);
                valueSink.accept(rangeValue[0]);
            } else {
                operatorSink.accept(op);
                LocalDate picked = singlePicker.getValue();
                valueSink.accept(picked != null ? picked.toString() : "");
            }
            onChange.run();
        };

        Runnable applyOperatorUi = () -> {
            String op = uiOperator[0];
            filterButton.getElement().setProperty("title", op);
            boolean between = DATE_OP_BETWEEN.equals(op);
            rangeField.setVisible(between);
            singlePicker.setVisible(!between);
            // Ikon filternya dipindahkan, bukan diduplikasi: satu komponen cuma boleh
            // punya satu induk, dan ContextMenu-nya tetap menempel ke tombol yang sama.
            if (between) {
                singlePicker.setPrefixComponent(null);
                rangeField.setPrefixComponent(filterButton);
            } else {
                rangeField.setPrefixComponent(null);
                singlePicker.setPrefixComponent(filterButton);
            }
            boolean needsInput = !("Blank".equals(op) || "Not blank".equals(op));
            if (!needsInput) {
                singlePicker.clear();
                singlePicker.setPlaceholder(op);
                singlePicker.setReadOnly(true);
            } else {
                singlePicker.setPlaceholder("Filter...");
                singlePicker.setReadOnly(false);
            }
        };

        ContextMenu dateCtx = new ContextMenu(filterButton);
        dateCtx.setOpenOnClick(true);
        for (String op : new String[] { DATE_OP_EQUALS, DATE_OP_FROM, DATE_OP_TO, DATE_OP_BETWEEN, "Blank",
                "Not blank" }) {
            dateCtx.addItem(op, event -> {
                uiOperator[0] = op;
                // Pindah operator membuang nilai operator sebelumnya, supaya yang tampil
                // di sel selalu sama dengan filter yang benar-benar jalan di grid.
                rangeValue[0] = "";
                rangeField.clear();
                fromPicker.clear();
                toPicker.clear();
                applyOperatorUi.run();
                emit.run();
                if (DATE_OP_BETWEEN.equals(op)) {
                    rangePopover.setOpened(true);
                }
            });
        }

        Runnable syncRangeBounds = () -> {
            LocalDate from = fromPicker.getValue();
            LocalDate to = toPicker.getValue();
            // Batas dijaga lewat komponennya, bukan validasi di kode.
            toPicker.setMin(from);
            fromPicker.setMax(to);
            applyButton.setEnabled(from != null && to != null);
        };
        fromPicker.addValueChangeListener(e -> syncRangeBounds.run());
        toPicker.addValueChangeListener(e -> syncRangeBounds.run());

        applyButton.addClickListener(e -> {
            LocalDate from = fromPicker.getValue();
            LocalDate to = toPicker.getValue();
            if (from == null || to == null) {
                return;
            }
            rangeValue[0] = from + "|" + to;
            rangeField.setValue(from + " \u2192 " + to);
            rangePopover.close();
            emit.run();
        });

        clearButton.addClickListener(e -> {
            fromPicker.clear();
            toPicker.clear();
            rangeValue[0] = "";
            rangeField.clear();
            rangePopover.close();
            emit.run();
        });

        singlePicker.addValueChangeListener(e -> {
            if (e.isFromClient())
                emit.run();
        });

        HorizontalLayout cell = new HorizontalLayout(singlePicker, rangeField, rangePopover);
        cell.setPadding(false);
        cell.setSpacing(false);
        cell.setWidthFull();
        cell.setFlexGrow(1, singlePicker);
        cell.setFlexGrow(1, rangeField);

        resetSink.accept(() -> {
            uiOperator[0] = DATE_OP_EQUALS;
            rangeValue[0] = "";
            rangeField.clear();
            fromPicker.clear();
            toPicker.clear();
            singlePicker.clear();
            applyOperatorUi.run();
            operatorSink.accept(DATE_OP_EQUALS);
            valueSink.accept("");
        });
        return cell;
    }

    private static DatePicker buildSmallDatePicker(String placeholder) {
        DatePicker picker = new DatePicker();
        picker.setPlaceholder(placeholder);
        picker.setClearButtonVisible(true);
        picker.setWidthFull();
        picker.getElement().getThemeList().add("small");
        picker.setLocale(java.util.Locale.ENGLISH);
        return picker;
    }

    /**
     * Returns the global client-side JavaScript snippet that enables 1-click &
     * Alt-click
     * cell clipboard copy on every <vaadin-grid-cell-content> across all grids.
     */
    public static String getGlobalCellCopyJs() {
        return "if (window._vaadinGridCellCopyInitialized) return;\n"
                + "window._vaadinGridCellCopyInitialized = true;\n"
                + "const style = document.createElement('style');\n"
                + "style.innerHTML = `\n"
                + "  vaadin-grid-cell-content { position: relative !important; }\n"
                + "  .grid-cell-copy-btn {\n"
                + "    position: absolute; right: 4px; top: 50%; transform: translateY(-50%);\n"
                + "    width: 22px; height: 22px; background-color: rgba(241, 245, 249, 0.95);\n"
                + "    border: 1px solid #cbd5e1; border-radius: 4px; display: flex;\n"
                + "    align-items: center; justify-content: center; cursor: pointer;\n"
                + "    z-index: 10; color: #475569; font-size: 11px;\n"
                + "    box-shadow: 0 1px 3px rgba(0,0,0,0.1); transition: all 0.15s ease;\n"
                + "  }\n"
                + "  .grid-cell-copy-btn:hover { background-color: #e2e8f0; color: #1e293b; transform: translateY(-50%) scale(1.08); }\n"
                + "  .grid-cell-copy-btn.at-start { right: auto; left: 4px; }\n"
                + "  .grid-cell-copy-btn.in-header { width: 18px; height: 18px; font-size: 10px; }\n"
                + "  #grid-cell-copy-toast {\n"
                + "    position: fixed; bottom: 24px; right: 24px; background: #1e293b; color: #f8fafc;\n"
                + "    padding: 10px 16px; border-radius: 8px; font-size: 13px; font-family: sans-serif;\n"
                + "    box-shadow: 0 10px 15px -3px rgba(0,0,0,0.3); z-index: 999999;\n"
                + "    transition: opacity 0.3s ease, transform 0.3s ease; opacity: 0; transform: translateY(10px);\n"
                + "    pointer-events: none; display: flex; align-items: center; gap: 8px;\n"
                + "  }\n"
                + "`;\n"
                + "document.head.appendChild(style);\n"
                + "window.showGridCopyToast = function(message) {\n"
                + "  let toast = document.getElementById('grid-cell-copy-toast');\n"
                + "  if (!toast) { toast = document.createElement('div'); toast.id = 'grid-cell-copy-toast'; document.body.appendChild(toast); }\n"
                + "  toast.innerHTML = '<span style=\"font-size: 16px;\">📋</span> <span>' + message + '</span>';\n"
                + "  toast.style.opacity = '1'; toast.style.transform = 'translateY(0)';\n"
                + "  if (toast.timeoutId) clearTimeout(toast.timeoutId);\n"
                + "  toast.timeoutId = setTimeout(() => { toast.style.opacity = '0'; toast.style.transform = 'translateY(10px)'; }, 2500);\n"
                + "};\n"
                + "function extractCellText(cellContent) {\n"
                + "  if (!cellContent) return '';\n"
                + "  const clone = cellContent.cloneNode(true);\n"
                + "  const btns = clone.querySelectorAll('.grid-cell-copy-btn, vaadin-checkbox, button, input');\n"
                + "  btns.forEach(b => b.remove());\n"
                + "  return (clone.innerText || clone.textContent || '').trim();\n"
                + "}\n"
                + "// Isi sel Grid ada di light DOM (slotted), jadi thead/tfoot hanya terlihat dari elemen sel pembungkusnya.\n"
                + "function cellKind(cellContent) {\n"
                + "  const cell = cellContent.assignedSlot ? cellContent.assignedSlot.parentElement : null;\n"
                + "  if (!cell) return 'body';\n"
                + "  if (cell.closest('tfoot')) return 'footer';\n"
                + "  if (cell.closest('thead')) return 'header';\n"
                + "  return 'body';\n"
                + "}\n"
                + "function copyTextToClipboard(text) {\n"
                + "  if (!text) return;\n"
                + "  if (navigator.clipboard && navigator.clipboard.writeText) {\n"
                + "    navigator.clipboard.writeText(text).then(() => {\n"
                + "      const shortText = text.length > 35 ? text.substring(0, 35) + '...' : text;\n"
                + "      window.showGridCopyToast('Disalin ke clipboard: \"' + shortText + '\"');\n"
                + "    }).catch(() => fallbackCopy(text));\n"
                + "  } else { fallbackCopy(text); }\n"
                + "}\n"
                + "function fallbackCopy(text) {\n"
                + "  const textArea = document.createElement('textarea');\n"
                + "  textArea.value = text; textArea.style.position = 'fixed'; textArea.style.left = '-999999px';\n"
                + "  document.body.appendChild(textArea); textArea.focus(); textArea.select();\n"
                + "  try { document.execCommand('copy'); const shortText = text.length > 35 ? text.substring(0, 35) + '...' : text; window.showGridCopyToast('Disalin ke clipboard: \"' + shortText + '\"'); } catch (err) {}\n"
                + "  document.body.removeChild(textArea);\n"
                + "}\n"
                + "window._vaadinGridCopyActiveCell = null;\n"
                + "function removeActiveCopyBtn() {\n"
                + "  const active = window._vaadinGridCopyActiveCell;\n"
                + "  if (!active) return;\n"
                + "  if (active.btn && active.btn.parentNode) active.btn.parentNode.removeChild(active.btn);\n"
                + "  if (active.leaveHandler) active.cellContent.removeEventListener('mouseleave', active.leaveHandler);\n"
                + "  window._vaadinGridCopyActiveCell = null;\n"
                + "}\n"
                + "document.addEventListener('mouseover', function(e) {\n"
                + "  const path = e.composedPath ? e.composedPath() : [e.target];\n"
                + "  const cellContent = path.find(el => el && el.tagName && el.tagName.toLowerCase() === 'vaadin-grid-cell-content');\n"
                + "  if (!cellContent) return;\n"
                + "  // Tombol yang sudah aktif untuk sel ini persis -> tidak perlu diapa-apakan.\n"
                + "  if (window._vaadinGridCopyActiveCell && window._vaadinGridCopyActiveCell.cellContent === cellContent) return;\n"
                + "  // Pindah ke sel lain (termasuk sel di grid bersarang) -> lepas dulu tombol lama\n"
                + "  // supaya tidak pernah ada lebih dari satu tombol hidup di DOM sekaligus, walau\n"
                + "  // elemen sel lama sempat di-recycle oleh virtualisasi Grid untuk baris lain.\n"
                + "  removeActiveCopyBtn();\n"
                + "  const kind = cellKind(cellContent);\n"
                + "  if (kind === 'footer') return;\n"
                + "  if (cellContent.querySelector('vaadin-checkbox, button, input')) return;\n"
                + "  const text = extractCellText(cellContent);\n"
                + "  if (!text) return;\n"
                + "  // Tombol di ujung yang berlawanan dengan arah teks supaya tidak menutup label, ikon sort, atau angka.\n"
                + "  const align = getComputedStyle(cellContent).textAlign;\n"
                + "  const btn = document.createElement('div');\n"
                + "  btn.className = 'grid-cell-copy-btn' + (kind === 'header' ? ' in-header' : '') + ((align === 'end' || align === 'right') ? ' at-start' : '');\n"
                + "  btn.innerHTML = '📋'; btn.title = kind === 'header' ? 'Salin nama kolom' : 'Salin teks cell (atau Alt+Klik pada cell)';\n"
                + "  btn.addEventListener('click', function(clickEvent) { clickEvent.stopPropagation(); clickEvent.preventDefault(); const textToCopy = extractCellText(cellContent); if (textToCopy) copyTextToClipboard(textToCopy); });\n"
                + "  cellContent.appendChild(btn);\n"
                + "  const leaveHandler = function() { removeActiveCopyBtn(); };\n"
                + "  cellContent.addEventListener('mouseleave', leaveHandler);\n"
                + "  window._vaadinGridCopyActiveCell = { cellContent: cellContent, btn: btn, leaveHandler: leaveHandler };\n"
                + "}, true);\n"
                + "document.addEventListener('click', function(e) {\n"
                + "  if (e.altKey || e.ctrlKey) {\n"
                + "    const path = e.composedPath ? e.composedPath() : [e.target];\n"
                + "    const cellContent = path.find(el => el && el.tagName && el.tagName.toLowerCase() === 'vaadin-grid-cell-content');\n"
                + "    if (!cellContent) return;\n"
                + "    if (cellKind(cellContent) !== 'body') return;\n"
                + "    const textToCopy = extractCellText(cellContent);\n"
                + "    if (textToCopy) { e.stopPropagation(); e.preventDefault(); copyTextToClipboard(textToCopy); }\n"
                + "  }\n"
                + "}, true);\n"
                + "document.addEventListener('contextmenu', function(e) {\n"
                + "  const path = e.composedPath ? e.composedPath() : [e.target];\n"
                + "  const cellContent = path.find(el => el && el.tagName && el.tagName.toLowerCase() === 'vaadin-grid-cell-content');\n"
                + "  if (!cellContent) return;\n"
                + "  if (cellKind(cellContent) !== 'body') return;\n"
                + "  const textToCopy = extractCellText(cellContent);\n"
                + "  if (textToCopy) {\n"
                + "    window._lastHoveredCellText = textToCopy;\n"
                + "  }\n"
                + "}, true);";
    }

    /**
     * Enables cell clipboard copy feature on any Grid.
     * Attaches both client-side hover/click copy and right-click context menu
     * support.
     */
    public static void enableCellClipboardCopy(Grid<?> grid) {
        if (grid == null)
            return;
        try {
            grid.getElement().executeJs(getGlobalCellCopyJs());
        } catch (Exception ignored) {
        }
    }

    /**
     * Cleans up extra header rows (such as filter rows) and removes all columns.
     * This prevents accumulating empty header rows whenever a Grid is rebuilt.
     * 
     * IMPORTANT: Always call this before rebuilding grid columns to prevent
     * header row accumulation and memory leaks.
     */
    public static void cleanGridBeforeRebuild(Grid<?> grid) {
        if (grid == null)
            return;
        enableCellClipboardCopy(grid);

        // Save current grid configuration
        Grid.SelectionMode selectionMode = grid.getSelectionMode();

        // Temporarily set selection mode to NONE to cleanly detach multi-selection RPC
        // model
        grid.setSelectionMode(Grid.SelectionMode.NONE);

        // Remove all header rows except the first one (default header)
        List<HeaderRow> headerRows = new ArrayList<>(grid.getHeaderRows());
        for (int i = headerRows.size() - 1; i >= 1; i--) {
            grid.removeHeaderRow(headerRows.get(i));
        }

        // Remove all columns
        grid.removeAllColumns();

        // Restore selection mode
        if (selectionMode != null) {
            grid.setSelectionMode(selectionMode);
        }
    }

    /**
     * Safely appends a header row by ensuring no duplicate filter rows exist.
     * Always call this instead of grid.appendHeaderRow() directly when adding
     * filter rows.
     */
    public static HeaderRow safeAppendHeaderRow(Grid<?> grid) {
        if (grid == null)
            return null;

        // Remove any extra header rows (keep only default)
        while (grid.getHeaderRows().size() > 1) {
            grid.removeHeaderRow(grid.getHeaderRows().get(grid.getHeaderRows().size() - 1));
        }

        // Now it's safe to append a new header row
        return grid.appendHeaderRow();
    }

    /**
     * Generic method to attach standard search filter header row, sorting, and
     * column reordering to any Grid<T>.
     * Returns a Runnable that can be called to re-apply filtering and refresh grid
     * items from dataSupplier.
     */
    public static <T> Runnable attachGridFilters(
            Grid<T> grid,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap,
            Supplier<List<T>> dataSupplier) {

        if (grid == null || colGetterMap == null || colGetterMap.isEmpty()) {
            return () -> {
            };
        }

        enableCellClipboardCopy(grid);

        // Enable column reordering and sorting
        grid.setColumnReorderingAllowed(true);
        colGetterMap.keySet().forEach(col -> {
            if (col != null) {
                col.setSortable(true);
                col.setResizable(true);
            }
        });

        // Safely add filter header row
        HeaderRow filterRow = safeAppendHeaderRow(grid);
        Map<Grid.Column<T>, FilterCriteria> filterValues = new LinkedHashMap<>();

        // Create filter application logic
        Runnable applyFilters = () -> {
            List<T> masterList = dataSupplier.get();
            if (masterList == null) {
                grid.setItems(new ArrayList<>());
                return;
            }

            // Check if any filter is active
            boolean hasActiveFilter = filterValues.values().stream().anyMatch(criteria -> {
                if ("Blank".equals(criteria.operator) || "Not blank".equals(criteria.operator)) {
                    return true;
                }
                return criteria.value != null && !criteria.value.trim().isEmpty();
            });

            if (!hasActiveFilter) {
                // No active filters, show all items
                grid.setItems(new ArrayList<>(masterList));
                return;
            }

            // Apply filters
            List<T> filtered = masterList.stream().filter(item -> {
                for (Map.Entry<Grid.Column<T>, FilterCriteria> entry : filterValues.entrySet()) {
                    Grid.Column<T> col = entry.getKey();
                    FilterCriteria criteria = entry.getValue();

                    if (col == null)
                        continue;

                    String op = criteria.operator;
                    String query = criteria.value != null ? criteria.value.trim().toLowerCase() : "";

                    Function<T, String> getter = colGetterMap.get(col);
                    if (getter == null)
                        continue;

                    String rawVal = getter.apply(item);
                    String strVal = rawVal != null ? rawVal.toLowerCase() : "";

                    // Handle Blank/Not blank first
                    if ("Blank".equals(op)) {
                        if (!strVal.isEmpty())
                            return false;
                        continue;
                    }
                    if ("Not blank".equals(op)) {
                        if (strVal.isEmpty())
                            return false;
                        continue;
                    }

                    // Skip if no query value for other operators
                    if (query.isEmpty())
                        continue;

                    // Apply operator
                    switch (op) {
                        case "Contains":
                            if (!strVal.contains(query))
                                return false;
                            break;
                        case "Not contains":
                            if (strVal.contains(query))
                                return false;
                            break;
                        case "Equals":
                            if (!strVal.equals(query))
                                return false;
                            break;
                        case "Not equal":
                            if (strVal.equals(query))
                                return false;
                            break;
                        case "Starts with":
                            if (!strVal.startsWith(query))
                                return false;
                            break;
                        case "Ends with":
                            if (!strVal.endsWith(query))
                                return false;
                            break;
                        default:
                            break;
                    }
                }
                return true;
            }).collect(Collectors.toList());

            grid.setItems(filtered);
        };

        for (Map.Entry<Grid.Column<T>, Function<T, String>> entry : colGetterMap.entrySet()) {
            Grid.Column<T> col = entry.getKey();
            if (col == null)
                continue;
            FilterCriteria criteria = new FilterCriteria();
            filterValues.put(col, criteria);

            TextField filterField = new TextField();
            filterField.setPlaceholder("Filter...");
            filterField.setValueChangeMode(ValueChangeMode.EAGER);
            filterField.setWidthFull();
            filterField.addThemeVariants(TextFieldVariant.LUMO_SMALL);

            Button filterButton = new Button(VaadinIcon.FILTER.create());
            filterButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            filterButton.getStyle().set("cursor", "pointer");
            filterButton.getElement().setProperty("title", "Contains");
            filterField.setPrefixComponent(filterButton);

            ContextMenu contextMenu = new ContextMenu(filterButton);
            contextMenu.setOpenOnClick(true);

            Runnable applyOperatorUI = () -> {
                String op = criteria.operator;
                filterButton.getElement().setProperty("title", op);
                boolean needsInput = !("Blank".equals(op) || "Not blank".equals(op));
                if (!needsInput) {
                    filterField.setValue("");
                    filterField.setPlaceholder(op);
                    filterField.setReadOnly(true);
                } else {
                    filterField.setPlaceholder("Filter...");
                    filterField.setReadOnly(false);
                }
            };

            com.vaadin.flow.component.ComponentEventListener<com.vaadin.flow.component.ClickEvent<com.vaadin.flow.component.contextmenu.MenuItem>> listener = e -> {
                if (e.getSource().getText() != null) {
                    criteria.operator = e.getSource().getText();
                    applyOperatorUI.run();
                    applyFilters.run();
                }
            };

            contextMenu.addItem("Contains", listener);
            contextMenu.addItem("Not contains", listener);
            contextMenu.addItem("Equals", listener);
            contextMenu.addItem("Not equal", listener);
            contextMenu.addItem("Starts with", listener);
            contextMenu.addItem("Ends with", listener);
            contextMenu.addItem("Blank", listener);
            contextMenu.addItem("Not blank", listener);

            filterField.addValueChangeListener(e -> {
                criteria.value = e.getValue();
                applyFilters.run();
            });

            filterRow.getCell(col).setComponent(filterField);
        }

        return applyFilters;
    }

    /**
     * Attaches standard search filters in header row, column sorting, and column
     * reordering
     * to a Grid<Map<String, Object>>. Returns a Runnable to refresh grid items.
     */
    public static Runnable attachMapGridFilters(
            Grid<Map<String, Object>> grid,
            Map<Grid.Column<Map<String, Object>>, String> colKeyMap,
            Supplier<List<Map<String, Object>>> dataSupplier) {

        Map<Grid.Column<Map<String, Object>>, Function<Map<String, Object>, String>> getterMap = new HashMap<>();
        colKeyMap.forEach((col, key) -> getterMap.put(col, map -> map.get(key) != null ? map.get(key).toString() : ""));
        return attachGridFilters(grid, getterMap, dataSupplier);
    }

    /**
     * Lebar kolom tersimpan per user: daftar token "field=px" (disimpan lewat saveUserGridOrder dengan grid_id
     * tersendiri). Token rusak diabaikan; lebar dibatasi 60-1200px.
     */
    public static Map<String, Integer> parseColumnWidths(List<String> tokens) {
        Map<String, Integer> out = new HashMap<>();
        if (tokens == null) {
            return out;
        }
        for (String token : tokens) {
            int eq = token == null ? -1 : token.indexOf('=');
            if (eq < 1) {
                continue;
            }
            try {
                out.put(token.substring(0, eq), clampColumnWidth(Integer.parseInt(token.substring(eq + 1).trim())));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static List<String> formatColumnWidths(Map<String, Integer> widths) {
        List<String> tokens = new ArrayList<>();
        widths.forEach((field, px) -> tokens.add(field + "=" + px));
        return tokens;
    }

    /** "212px" atau "212.5px" (nilai Column.getWidth() setelah resize) menjadi px bulat; selain itu null. */
    public static Integer columnWidthPx(String cssWidth) {
        if (cssWidth == null || !cssWidth.matches("\\d+(\\.\\d+)?px")) {
            return null;
        }
        return clampColumnWidth((int) Math.round(Double.parseDouble(cssWidth.replace("px", ""))));
    }

    private static int clampColumnWidth(int px) {
        return Math.max(60, Math.min(1200, px));
    }

    /** Kolom yang punya lebar tersimpan diberi lebar itu dan tidak ikut melebar; kolom lain tidak disentuh. */
    public static <T> void applyColumnWidths(Map<Grid.Column<T>, String> columnToFieldName,
            Map<String, Integer> widths) {
        for (Map.Entry<Grid.Column<T>, String> e : columnToFieldName.entrySet()) {
            Integer px = widths.get(e.getValue());
            if (px != null) {
                e.getKey().setAutoWidth(false).setWidth(px + "px").setFlexGrow(0);
            }
        }
    }

    /**
     * Menerapkan urutan kolom tersimpan user ke Grid secara aman.
     * Mengabaikan kolom yang sudah dihapus di metadata dan otomatis menaruh kolom
     * baru di akhir urutan.
     */
    public static <T> void applySafeColumnOrder(
            Grid<T> grid,
            Map<Grid.Column<T>, String> columnToFieldNameMap,
            List<String> savedUserFieldOrder) {
        if (savedUserFieldOrder == null || savedUserFieldOrder.isEmpty()) {
            return;
        }

        Map<String, Grid.Column<T>> fieldNameToColMap = new HashMap<>();
        for (Map.Entry<Grid.Column<T>, String> entry : columnToFieldNameMap.entrySet()) {
            fieldNameToColMap.put(entry.getValue(), entry.getKey());
        }

        List<Grid.Column<T>> reconciledOrder = new ArrayList<>();
        Set<Grid.Column<T>> processedCols = new HashSet<>();

        // 1. Identifikasi dan letakkan kolom non-metadata (seperti kolom seleksi
        // checkbox internal) di depan
        for (Grid.Column<T> col : grid.getColumns()) {
            if (!columnToFieldNameMap.containsKey(col)) {
                reconciledOrder.add(col);
                processedCols.add(col);
            }
        }

        // 2. Tambahkan kolom yang sesuai dengan urutan user
        for (String fieldName : savedUserFieldOrder) {
            Grid.Column<T> col = fieldNameToColMap.get(fieldName);
            if (col != null && !processedCols.contains(col)) {
                reconciledOrder.add(col);
                processedCols.add(col);
            }
        }

        // 3. Tambahkan kolom lain di Grid yang belum masuk (kolom baru dari metadata /
        // kolom sistem)
        for (Grid.Column<T> col : grid.getColumns()) {
            if (!processedCols.contains(col)) {
                reconciledOrder.add(col);
            }
        }

        // 4. Terapkan ke Grid
        if (!reconciledOrder.isEmpty() && reconciledOrder.size() == grid.getColumns().size()) {
            grid.setColumnOrder(reconciledOrder);
        }
    }

    /**
     * Membuat tombol Export Excel (berupa Anchor yang mengemas Button) untuk Grid
     * apapun.
     * Mengunduh isi Grid beserta header sebagai file .xlsx (lihat XlsxExport):
     * teks tetap teks, angka tetap angka, tanggal tetap tanggal.
     */
    public static <T> Anchor createExportExcelButton(Grid<T> grid, String fileNamePrefix) {
        return createExportExcelButton(grid, fileNamePrefix, null);
    }

    public static <T> Anchor createExportExcelButton(Grid<T> grid, String fileNamePrefix,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap) {
        return createExportExcelButton(grid, fileNamePrefix, colGetterMap, null);
    }

    /**
     * allRows: untuk grid berhalaman (datanya tidak ada di memori), dipanggil saat tidak ada baris terpilih
     * untuk mengambil semua baris sesuai filter. Null = baca isi grid.
     */
    public static <T> Anchor createExportExcelButton(Grid<T> grid, String fileNamePrefix,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap, Supplier<List<T>> allRows) {
        Button btnExport = new com.vaadinerp.components.SafeButton("Export Excel", VaadinIcon.FILE_TABLE.create());
        btnExport.addThemeVariants(ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        btnExport.getStyle().set("cursor", "pointer");

        DownloadHandler downloadHandler = DownloadHandler.fromInputStream(event -> {
            try {
                List<Grid.Column<T>> columns = new ArrayList<>();
                List<String> headers = new ArrayList<>();

                for (Grid.Column<T> col : grid.getColumns()) {
                    if (!col.isVisible())
                        continue;
                    String headerText = col.getHeaderText();
                    String key = col.getKey();
                    if ((headerText == null || headerText.trim().isEmpty()) && (key == null || key.trim().isEmpty())) {
                        continue;
                    }
                    columns.add(col);
                    headers.add(headerText != null && !headerText.trim().isEmpty() ? headerText.trim() : key);
                }

                // Data Rows
                List<T> items = new ArrayList<>();
                Set<T> selected = grid.getSelectedItems();
                if (selected != null && !selected.isEmpty()) {
                    items.addAll(selected);
                } else if (allRows != null) {
                    // Filter dan hak akses dibaca dari state view dan sesi: jalankan di bawah kunci sesi.
                    event.getUI().accessSynchronously(() -> items.addAll(allRows.get()));
                } else {
                    try {
                        grid.getListDataView().getItems().forEach(items::add);
                    } catch (Exception ignored) {
                        if (grid.getDataProvider() instanceof com.vaadin.flow.data.provider.ListDataProvider) {
                            @SuppressWarnings("unchecked")
                            com.vaadin.flow.data.provider.ListDataProvider<T> ldp = (com.vaadin.flow.data.provider.ListDataProvider<T>) grid
                                    .getDataProvider();
                            items.addAll(ldp.getItems());
                        }
                    }
                }

                // Baris Excel dibuat saat ditulis, supaya data besar tidak digandakan di memori.
                Iterable<List<XlsxExport.Value>> rows = () -> items.stream()
                        .filter(java.util.Objects::nonNull)
                        .map(item -> exportRow(item, columns, colGetterMap))
                        .iterator();

                byte[] finalBytes = XlsxExport.build(headers, rows);
                String exportFileName = fileNamePrefix + "_" + System.currentTimeMillis() + ".xlsx";
                return new DownloadResponse(
                        new ByteArrayInputStream(finalBytes),
                        exportFileName,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        finalBytes.length);
            } catch (Exception e) {
                byte[] errBytes = (e instanceof XlsxExport.Rejected ? e.getMessage() : "Error exporting data")
                        .getBytes(StandardCharsets.UTF_8);
                return new DownloadResponse(
                        new ByteArrayInputStream(errBytes),
                        "error.txt",
                        "text/plain",
                        errBytes.length);
            }
        });

        btnExport.addClickListener(e -> {
            Set<T> sel = grid.getSelectedItems();
            if (sel != null && !sel.isEmpty()) {
                com.vaadin.flow.component.notification.Notification.show(
                        "Exporting " + sel.size() + " selected rows to Excel...", 2500,
                        com.vaadin.flow.component.notification.Notification.Position.BOTTOM_END);
            } else {
                com.vaadin.flow.component.notification.Notification.show(
                        "Exporting all rows to Excel...", 2000,
                        com.vaadin.flow.component.notification.Notification.Position.BOTTOM_END);
            }
        });

        Anchor anchor = new Anchor(downloadHandler, "");
        anchor.getElement().setAttribute("download", true);
        anchor.add(btnExport);
        return anchor;
    }

    private static <T> List<XlsxExport.Value> exportRow(T item, List<Grid.Column<T>> columns,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap) {
        List<XlsxExport.Value> row = new ArrayList<>(columns.size());
        for (Grid.Column<T> col : columns) {
            String val = extractCellValue(item, col, colGetterMap);
            Object raw = "_lineNo".equals(col.getKey()) && !val.isEmpty()
                    ? Integer.valueOf(val)
                    : rawValue(item, col.getKey());
            row.add(new XlsxExport.Value(val, raw));
        }
        return row;
    }

    private static <T> String extractCellValue(T item, Grid.Column<T> col,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap) {
        if (colGetterMap != null && colGetterMap.containsKey(col) && colGetterMap.get(col) != null) {
            String res = colGetterMap.get(col).apply(item);
            return res != null ? res : "";
        }
        Object val = rawValue(item, col.getKey());
        return val != null ? val.toString() : "";
    }

    /** Nilai mentah kolom: isi Map (nama tidak peka huruf besar/kecil), getter, atau field. */
    @SuppressWarnings("unchecked")
    private static Object rawValue(Object item, String key) {
        if (key == null) {
            return null;
        }
        if (item instanceof Map) {
            Object val = ((Map<String, Object>) item).get(key);
            if (val == null) {
                for (Map.Entry<String, Object> entry : ((Map<String, Object>) item).entrySet()) {
                    if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                        val = entry.getValue();
                        break;
                    }
                }
            }
            return val;
        }
        if (!key.trim().isEmpty()) {
            try {
                String getterName = "get" + key.substring(0, 1).toUpperCase() + key.substring(1);
                return item.getClass().getMethod(getterName).invoke(item);
            } catch (Exception ignored) {
                try {
                    java.lang.reflect.Field field = item.getClass().getDeclaredField(key);
                    field.setAccessible(true);
                    return field.get(item);
                } catch (Exception ignored2) {
                }
            }
        }
        return null;
    }

    public static <T> void attachSelectAllHeader(Grid<T> grid,
            java.util.function.Supplier<java.util.List<T>> pageItemsSupplier) {
        if (grid == null || !(grid
                .getSelectionModel() instanceof com.vaadin.flow.component.grid.GridMultiSelectionModel<?> multiSel)) {
            return;
        }
        multiSel.setSelectAllCheckboxVisibility(
                com.vaadin.flow.component.grid.GridMultiSelectionModel.SelectAllCheckboxVisibility.HIDDEN);
        try {
            Grid.Column<T> selCol = grid.getColumns().stream()
                    .filter(c -> "vaadin-grid-selection-column".equals(c.getKey())
                            || (c.getKey() != null && c.getKey().contains("selection")))
                    .findFirst()
                    .orElse(null);
            if (selCol != null) {
                for (HeaderRow row : grid.getHeaderRows()) {
                    HeaderRow.HeaderCell cell = row.getCell(selCol);
                    if (cell != null) {
                        cell.setComponent(null);
                        cell.setText("");
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    // private static <T> int findIndexById(Grid<T> grid, java.util.List<T> items, T
    // target) {
    // if (items == null || target == null)
    // return -1;
    // Object targetId = grid.getDataProvider().getId(target);
    // for (int i = 0; i < items.size(); i++) {
    // if (java.util.Objects.equals(grid.getDataProvider().getId(items.get(i)),
    // targetId)) {
    // return i;
    // }
    // }
    // return -1;
    // }

    public static <T> void enableRowClickSelection(Grid<T> grid) {
        enableRowClickSelection(grid, true);
    }

    /**
     * @param toggleOnClick false: klik biasa tidak mencentang (subform: klik hanya membuka editor);
     *                      Shift+klik rentang tetap jalan.
     */
    public static <T> void enableRowClickSelection(Grid<T> grid, boolean toggleOnClick) {
        if (grid == null
                || !(grid.getSelectionModel() instanceof com.vaadin.flow.component.grid.GridMultiSelectionModel))
            return;

        // 1. Java Listener for Normal Clicks (Single Selection Toggle)
        if (toggleOnClick) {
            grid.addItemClickListener(event -> {
                if (!event.isShiftKey()) {
                    if (grid.getSelectedItems().contains(event.getItem())) {
                        grid.deselect(event.getItem());
                    } else {
                        grid.select(event.getItem());
                    }
                }
            });
        }

        // 2. JS Listener untuk Shift+klik (pilih rentang). Titik awal = baris yang terakhir diklik; sesudah
        // Shift+klik, titik awal pindah ke baris yang diklik itu. Shift+klik tanpa titik awal memilih baris itu saja.
        grid.getElement().executeJs("""
                var grid = this;
                if (grid.$rowClickListenerAdded) return;
                grid.$rowClickListenerAdded = true;

                // Target klik: baris (tr), elemen interaktif, kotak centang, baris di body (bukan header),
                // dan apakah klik berasal dari grid ini sendiri (bukan grid bersarang di detail baris).
                var info = function(e) {
                  var path = e.composedPath();
                  var r = {tr: null, interactive: false, checkbox: false, body: false, own: false};
                  for (var i = 0; i < path.length; i++) {
                    var tag = path[i].tagName;
                    if (tag === 'VAADIN-CHECKBOX') { r.checkbox = true; }
                    else if (tag === 'VAADIN-BUTTON' || tag === 'BUTTON' || tag === 'A' || tag === 'INPUT') { r.interactive = true; }
                    if (tag === 'TR') { r.tr = path[i]; }
                    if (tag === 'VAADIN-GRID') { r.own = (path[i] === grid); break; }
                  }
                  r.body = !!(r.tr && r.tr.parentElement && r.tr.parentElement.tagName === 'TBODY');
                  return r;
                };
                // Urutan baris menurut index data (urutan DOM bergeser setelah scroll). Baris tanpa index
                // (baris sisa/tersembunyi) bernilai -1 supaya tidak ikut terpilih.
                var pos = function(row) { return typeof row.index === 'number' ? row.index : -1; };
                var rowCheckbox = function(row) {
                  var slots = row.querySelectorAll('slot');
                  for (var k = 0; k < slots.length; k++) {
                    var nodes = slots[k].assignedNodes({flatten: true});
                    for (var j = 0; j < nodes.length; j++) {
                      if (nodes[j] && nodes[j].tagName === 'VAADIN-GRID-CELL-CONTENT') {
                        var cb = nodes[j].querySelector('vaadin-checkbox');
                        if (cb) return cb;
                      }
                    }
                  }
                  return null;
                };

                // Cegah browser menyorot teks saat Shift+klik pada baris.
                grid.addEventListener('mousedown', function(e) {
                  if (!e.shiftKey) return;
                  var i = info(e);
                  if (i.own && i.body && !i.interactive) e.preventDefault();
                }, true);

                grid.addEventListener('click', function(e) {
                  if (grid.$rangeBusy) return; // klik buatan dari loop rentang di bawah
                  var i = info(e);
                  if (!i.own || !i.tr || !i.body || (i.interactive && !i.checkbox)) return;
                  var tr = i.tr;
                  if (!e.shiftKey) {
                    grid.$lastClickedTr = tr;
                    grid.$lastClickedIdx = (typeof tr.index === 'number') ? tr.index : null;
                    return;
                  }
                  e.stopPropagation();
                  e.preventDefault();
                  var rows = Array.prototype.slice.call(tr.parentElement.children);
                  var a = grid.$lastClickedTr;
                  var anchorOk = a && a.isConnected && a.parentElement === tr.parentElement
                      && (grid.$lastClickedIdx === null || a.index === grid.$lastClickedIdx);
                  var to = pos(tr);
                  var from = anchorOk ? pos(a) : to;
                  if (to < 0 || from < 0) { from = to; } // tanpa index: hanya baris yang diklik
                  var min = Math.min(from, to);
                  var max = Math.max(from, to);
                  grid.$lastClickedTr = tr;
                  grid.$lastClickedIdx = (typeof tr.index === 'number') ? tr.index : null;
                  setTimeout(function() {
                    grid.$rangeBusy = true;
                    try {
                      rows.forEach(function(row) {
                        if (to < 0) { if (row !== tr) return; }
                        else { var p = pos(row); if (p < min || p > max) return; }
                        var cb = rowCheckbox(row);
                        if (cb && !cb.checked) cb.click();
                      });
                    } finally {
                      grid.$rangeBusy = false;
                    }
                  }, 10);
                }, true);
                """);
    }

    public static <T> Runnable attachTreeGridFilters(
            com.vaadin.flow.component.treegrid.TreeGrid<T> treeGrid,
            Map<Grid.Column<T>, Function<T, String>> colGetterMap,
            Supplier<List<T>> dataSupplier,
            Function<T, String> idGetter,
            Function<T, String> parentIdGetter,
            java.util.Comparator<T> sortComparator) {

        if (treeGrid == null || colGetterMap == null || colGetterMap.isEmpty()) {
            return () -> {};
        }

        enableCellClipboardCopy(treeGrid);
        
        HeaderRow filterRow = safeAppendHeaderRow(treeGrid);
        Map<Grid.Column<T>, FilterCriteria> filterValues = new LinkedHashMap<>();

        Runnable applyFilters = () -> {
            List<T> allItems = dataSupplier.get();
            if (allItems == null) {
                treeGrid.setDataProvider(new com.vaadin.flow.data.provider.hierarchy.TreeDataProvider<>(new com.vaadin.flow.data.provider.hierarchy.TreeData<>()));
                return;
            }

            boolean hasActiveFilter = filterValues.values().stream().anyMatch(criteria -> {
                if ("Blank".equals(criteria.operator) || "Not blank".equals(criteria.operator)) return true;
                return criteria.value != null && !criteria.value.trim().isEmpty();
            });

            com.vaadin.flow.data.provider.hierarchy.TreeData<T> treeData = new com.vaadin.flow.data.provider.hierarchy.TreeData<>();

            if (!hasActiveFilter) {
                Map<String, List<T>> childrenMap = new HashMap<>();
                List<T> roots = new ArrayList<>();
                for (T item : allItems) {
                    String parentId = parentIdGetter.apply(item);
                    if (parentId == null || parentId.isEmpty()) {
                        roots.add(item);
                    } else {
                        childrenMap.computeIfAbsent(parentId, k -> new ArrayList<>()).add(item);
                    }
                }
                treeData.addItems(null, roots);
                java.util.function.Consumer<List<T>> addChildren = new java.util.function.Consumer<List<T>>() {
                    @Override
                    public void accept(List<T> parents) {
                        for (T p : parents) {
                            List<T> kids = childrenMap.get(idGetter.apply(p));
                            if (kids != null && !kids.isEmpty()) {
                                treeData.addItems(p, kids);
                                this.accept(kids);
                            }
                        }
                    }
                };
                addChildren.accept(roots);
                treeGrid.setDataProvider(new com.vaadin.flow.data.provider.hierarchy.TreeDataProvider<>(treeData));
                treeGrid.expand(roots);
            } else {
                Set<T> matchedAndParents = new HashSet<>();
                Map<String, T> itemMap = new HashMap<>();
                for (T m : allItems) itemMap.put(idGetter.apply(m), m);

                for (T item : allItems) {
                    boolean matchesAll = true;
                    for (Map.Entry<Grid.Column<T>, FilterCriteria> entry : filterValues.entrySet()) {
                        Grid.Column<T> col = entry.getKey();
                        FilterCriteria criteria = entry.getValue();
                        String op = criteria.operator;
                        String query = criteria.value != null ? criteria.value.trim().toLowerCase() : "";
                        Function<T, String> getter = colGetterMap.get(col);
                        if (getter == null) continue;
                        String rawVal = getter.apply(item);
                        String strVal = rawVal != null ? rawVal.toLowerCase() : "";

                        if ("Blank".equals(op)) {
                            if (!strVal.isEmpty()) { matchesAll = false; break; }
                            continue;
                        }
                        if ("Not blank".equals(op)) {
                            if (strVal.isEmpty()) { matchesAll = false; break; }
                            continue;
                        }
                        if (query.isEmpty()) continue;

                        switch (op) {
                            case "Contains": if (!strVal.contains(query)) matchesAll = false; break;
                            case "Not contains": if (strVal.contains(query)) matchesAll = false; break;
                            case "Equals": if (!strVal.equals(query)) matchesAll = false; break;
                            case "Not equal": if (strVal.equals(query)) matchesAll = false; break;
                            case "Starts with": if (!strVal.startsWith(query)) matchesAll = false; break;
                            case "Ends with": if (!strVal.endsWith(query)) matchesAll = false; break;
                        }
                        if (!matchesAll) break;
                    }
                    if (matchesAll) {
                        T curr = item;
                        while (curr != null) {
                            matchedAndParents.add(curr);
                            String parentId = parentIdGetter.apply(curr);
                            if (parentId != null && !parentId.isEmpty()) {
                                curr = itemMap.get(parentId);
                            } else {
                                curr = null;
                            }
                        }
                    }
                }

                List<T> matchedList = new ArrayList<>(matchedAndParents);
                if (sortComparator != null) {
                    matchedList.sort(sortComparator);
                }

                Map<String, List<T>> childrenMap = new HashMap<>();
                List<T> roots = new ArrayList<>();
                for (T m : matchedList) {
                    String parentId = parentIdGetter.apply(m);
                    if (parentId == null || parentId.isEmpty() || !matchedAndParents.contains(itemMap.get(parentId))) {
                        roots.add(m);
                    } else {
                        childrenMap.computeIfAbsent(parentId, k -> new ArrayList<>()).add(m);
                    }
                }
                treeData.addItems(null, roots);
                java.util.function.Consumer<List<T>> addChildren = new java.util.function.Consumer<List<T>>() {
                    @Override
                    public void accept(List<T> parents) {
                        for (T p : parents) {
                            List<T> kids = childrenMap.get(idGetter.apply(p));
                            if (kids != null && !kids.isEmpty()) {
                                treeData.addItems(p, kids);
                                this.accept(kids);
                            }
                        }
                    }
                };
                addChildren.accept(roots);
                treeGrid.setDataProvider(new com.vaadin.flow.data.provider.hierarchy.TreeDataProvider<>(treeData));
                treeGrid.expand(matchedList);
            }
        };

        colGetterMap.keySet().forEach(col -> {
            FilterCriteria criteria = new FilterCriteria();
            filterValues.put(col, criteria);

            TextField filterField = new TextField();
            filterField.setPlaceholder("Filter...");
            filterField.setValueChangeMode(ValueChangeMode.EAGER);
            filterField.setWidthFull();
            filterField.addThemeVariants(TextFieldVariant.LUMO_SMALL);

            Button filterButton = new Button(VaadinIcon.FILTER.create());
            filterButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
            filterButton.getStyle().set("cursor", "pointer");
            filterButton.getElement().setProperty("title", "Contains");
            filterField.setPrefixComponent(filterButton);

            ContextMenu contextMenu = new ContextMenu(filterButton);
            contextMenu.setOpenOnClick(true);

            Runnable applyOperatorUI = () -> {
                String op = criteria.operator;
                filterButton.getElement().setProperty("title", op);
                boolean needsInput = !("Blank".equals(op) || "Not blank".equals(op));
                if (!needsInput) {
                    filterField.setValue("");
                    filterField.setPlaceholder(op);
                    filterField.setReadOnly(true);
                } else {
                    filterField.setPlaceholder("Filter...");
                    filterField.setReadOnly(false);
                }
            };

            com.vaadin.flow.component.ComponentEventListener<com.vaadin.flow.component.ClickEvent<com.vaadin.flow.component.contextmenu.MenuItem>> listener = event -> {
                if (event.getSource().getText() != null) {
                    criteria.operator = event.getSource().getText();
                    applyOperatorUI.run();
                    applyFilters.run();
                }
            };

            contextMenu.addItem("Contains", listener);
            contextMenu.addItem("Not contains", listener);
            contextMenu.addItem("Equals", listener);
            contextMenu.addItem("Not equal", listener);
            contextMenu.addItem("Starts with", listener);
            contextMenu.addItem("Ends with", listener);
            contextMenu.addItem("Blank", listener);
            contextMenu.addItem("Not blank", listener);

            filterField.addValueChangeListener(e -> {
                criteria.value = e.getValue();
                applyFilters.run();
            });

            filterRow.getCell(col).setComponent(filterField);
        });

        return applyFilters;
    }

}
