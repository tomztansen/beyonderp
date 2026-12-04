package com.vaadinerp.components;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.customfield.CustomField;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.grid.editor.Editor;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.grid.HeaderRow;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadinerp.meta.FieldMeta;
import com.vaadinerp.meta.FormMeta;
import com.vaadinerp.service.DynamicDataService;
import com.vaadinerp.util.FormulaEvaluator;
import com.vaadin.flow.data.provider.ListDataProvider;

import java.util.*;
import java.util.stream.Collectors;

public class SubformGridField extends CustomField<List<Map<String, Object>>> {

    // Desktop: isi sisa layar lalu potong sebesar luapan container scroll (satu scrollbar); HP <=600px: 60% layar.
    private static final String FIT_HEIGHT_JS = """
            const g = this;
            const set = h => { g.style.height = Math.max(300, Math.round(h)) + 'px'; };
            const overflowingAncestor = () => {
              for (let n = g.parentNode || g.host; n; n = n.parentNode || n.host) {
                if (n.nodeType !== 1) continue;
                const oy = getComputedStyle(n).overflowY;
                if ((oy === 'auto' || oy === 'scroll') && n.scrollHeight > n.clientHeight + 1) return n;
              }
              const d = document.scrollingElement;
              return d && d.scrollHeight > d.clientHeight + 1 ? d : null;
            };
            const fit = () => {
              if (!g.isConnected) { window.removeEventListener('resize', fit); return; }
              window.addEventListener('resize', fit);
              if (g.allRowsVisible) { g.style.height = ''; return; }
              const vh = window.innerHeight;
              if (window.matchMedia('(max-width: 600px)').matches) { set(vh * 0.6); return; }
              set(vh - g.getBoundingClientRect().top);
              const sc = overflowingAncestor();
              if (sc) set(g.offsetHeight - (sc.scrollHeight - sc.clientHeight));
            };
            g.__sfFit = fit;
            let w = -1;
            new ResizeObserver(e => {
              const nw = e[0].contentRect.width;
              if (nw !== w) { w = nw; fit(); }
            }).observe(g);
            """;

    private final DynamicDataService dataService;
    private final FieldMeta fieldMeta;
    private FormMeta childFormDef;

    public FieldMeta getFieldMeta() {
        return fieldMeta;
    }

    private final List<Map<String, Object>> items = new ArrayList<>();
    private final List<Map<String, Object>> deletedItems = new ArrayList<>();
    private final Grid<Map<String, Object>> grid = new Grid<>();
    private final Button btnAdd = new com.vaadinerp.components.SafeButton("Add Row", VaadinIcon.PLUS.create());
    private final Button btnDelete = new com.vaadinerp.components.SafeButton("Delete Row", VaadinIcon.TRASH.create());
    private final HorizontalLayout extraActionsContainer = new HorizontalLayout();
    private final Map<String, Component> editorComponents = new HashMap<>();

    /** Field child form yang memakai LOV Switch: nama field -> konfigurasi. Diisi ulang di buildGridColumns(). */
    private final Map<String, ComponentFactory.LovSwitch> lovSwitches = new HashMap<>();
    /** LOV yang berlaku untuk field ini di baris ini (LOV Switch), atau lov_code biasa. */
    private String lovCodeFor(FieldMeta field, Map<String, Object> row) {
        return lovCodeFor(field, headerRecordSupplier != null ? headerRecordSupplier.get() : null, row);
    }

    private String lovCodeFor(FieldMeta field, Map<String, Object> header, Map<String, Object> row) {
        return ComponentFactory.resolveLovCode(field, lovSwitches.get(field.getFieldName()), header, row);
    }

    /** Salinan header dengan satu field diganti -- supaya tidak bergantung pada urutan listener binder. */
    private Map<String, Object> headerWith(String fieldName, Object value) {
        Map<String, Object> copy = new HashMap<>();
        Map<String, Object> header = headerRecordSupplier != null ? headerRecordSupplier.get() : null;
        if (header != null) {
            copy.putAll(header);
        }
        putCaseInsensitiveVal(copy, fieldName, value);
        return copy;
    }

    /**
     * Field header berubah: pasang ulang LOV editor field ber-switch, dan kalau user yang
     * mengubahnya, kosongkan nilai di baris yang LOV-nya ikut berganti (nilai dari LOV lama
     * tidak bermakna di LOV baru). Dibandingkan per baris, jadi berlaku untuk kedua mode.
     */
    private void applyHeaderLovSwitches(String parentFieldName, Object oldValue, Object value, boolean fromClient) {
        boolean switched = false;
        for (FieldMeta field : childFormDef.getFields()) {
            ComponentFactory.LovSwitch sw = lovSwitches.get(field.getFieldName());
            if (sw == null || (!sw.isScript()
                    && !(sw.fromHeader() && sw.sourceField().equalsIgnoreCase(parentFieldName)))) {
                continue;
            }
            switched = true;
            Map<String, Object> newHeader = headerWith(parentFieldName, value);
            Map<String, Object> editing = grid.getEditor().isOpen() ? grid.getEditor().getItem() : null;
            ComponentFactory.switchLov(editorComponents.get(field.getFieldName()),
                    lovCodeFor(field, newHeader, editing), dataService);
            if (fromClient) {
                clearWhereLovChanged(field, headerWith(parentFieldName, oldValue), newHeader);
            }
        }
        if (switched) {
            // Label sel yang tidak sedang diedit ikut dirender ulang dari LOV baru.
            grid.getDataProvider().refreshAll();
        }
    }

    private void clearWhereLovChanged(FieldMeta field, Map<String, Object> oldHeader, Map<String, Object> newHeader) {
        int cleared = 0;
        Map<String, Object> editing = grid.getEditor().isOpen() ? grid.getEditor().getItem() : null;
        boolean clearEditor = false;
        for (Map<String, Object> row : items) {
            if (getCaseInsensitiveVal(row, field.getFieldName()) != null && !java.util.Objects
                    .equals(lovCodeFor(field, oldHeader, row), lovCodeFor(field, newHeader, row))) {
                putCaseInsensitiveVal(row, field.getFieldName(), null);
                cleared++;
                clearEditor |= row == editing;
            }
        }
        Component editorComp = editorComponents.get(field.getFieldName());
        if (clearEditor && editorComp instanceof HasValue<?, ?> hv && !hv.isEmpty()) {
            hv.clear();
        }
        if (cleared > 0) {
            updateValue();
            Notification.show(field.getFieldLabel() + " cleared on " + cleared
                    + " line(s) because the header value changed.", 4000, Notification.Position.BOTTOM_END);
        }
    }

    /** Pasang LOV yang tepat ke editor field ber-switch untuk baris yang sedang diedit. */
    private void applyRowLovSwitches(Map<String, Object> row) {
        if (row == null || childFormDef == null) {
            return;
        }
        for (FieldMeta field : childFormDef.getFields()) {
            if (lovSwitches.containsKey(field.getFieldName())) {
                ComponentFactory.switchLov(editorComponents.get(field.getFieldName()), lovCodeFor(field, row),
                        dataService);
            }
        }
    }

    /**
     * Script ON_CHANGE milik field child form (meta_form_action, scope ON_CHANGE),
     * dijalankan per baris saat user mengubah sel di editor grid. Key = nama field
     * pemicu (lowercase).
     */
    private final Map<String, com.vaadinerp.meta.FormActionMeta> rowChangeActions = new LinkedHashMap<>();

    /**
     * Status readonly yang dipasang script (toolbar, on-add, on-change). Editor grid
     * hanya punya satu komponen per kolom dan applyReadonlyMode mengembalikan semua
     * kolom ke default metadata setiap baris dibuka, jadi tanpa catatan ini efek
     * script hilang begitu user mengklik baris. Berlaku sampai record lain dimuat.
     */
    private final Map<String, Boolean> scriptReadonlyOverrides = new LinkedHashMap<>();

    /**
     * Baris yang terakhir dibuka di editor. Editor non-buffered melakukan commit
     * saat blur, dan blur karena klik baris lain bisa saja sampai ke server setelah
     * editor ditutup — saat itu {@code editor.getItem()} sudah null. Referensi ini
     * sengaja tidak dikosongkan saat editor tutup supaya script ON_CHANGE tetap
     * dapat barisnya. Aman karena hanya komponen editor yang menghasilkan
     * value-change, dan editItem berikutnya akan menimpanya.
     */
    private Map<String, Object> editingItem;

    private final Map<String, FilterCriteria> filterValues = new HashMap<>();
    /** Kolom -> aksi mengosongkan kotak filternya, diisi saat baris filter dibangun. */
    private final Map<String, Runnable> filterResets = new HashMap<>();
    private final Map<Grid.Column<Map<String, Object>>, String> columnToFieldNameMap = new HashMap<>();
    private final Map<Grid.Column<Map<String, Object>>, java.util.function.Function<Map<String, Object>, String>> colGetterMap = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, java.util.function.Function<Map<String, Object>, String>> fieldNameToGetterMap = new HashMap<>();
    private Map<String, Object> draggedItem;

    // Line Number feature
    private Grid.Column<Map<String, Object>> lineNoCol;

    // Registrations for listener deduplication
    private com.vaadin.flow.shared.Registration gridDragStartReg;
    private com.vaadin.flow.shared.Registration gridDropReg;
    private com.vaadin.flow.shared.Registration gridDragEndReg;
    private com.vaadin.flow.shared.Registration gridColReorderReg;
    private com.vaadin.flow.shared.Registration gridColResizeReg;

    // Lebar kolom per user disimpan di app_user_grid_preferences dengan grid_id ini, isi "field=px,field=px".
    private static final String WIDTH_GRID_ID = "subformGridWidths";
    private final Map<String, Integer> savedWidths = new HashMap<>();
    private final java.util.Set<String> bandboxColumns = new java.util.HashSet<>();
    private java.util.function.Supplier<Map<String, Object>> headerRecordSupplier;
    private java.util.function.BiConsumer<String, Object> updateParentFieldValueCallback;

    public void setHeaderRecordSupplier(java.util.function.Supplier<Map<String, Object>> supplier) {
        this.headerRecordSupplier = supplier;
    }

    public void setUpdateParentFieldValueCallback(java.util.function.BiConsumer<String, Object> callback) {
        this.updateParentFieldValueCallback = callback;
    }

    public com.vaadin.flow.component.Component findParentView() {
        com.vaadin.flow.component.Component c = this;
        while (c != null) {
            if (c instanceof com.vaadinerp.views.GenericFormView
                    || c instanceof com.vaadinerp.views.GenericMasterDetailFormView) {
                return c;
            }
            c = c.getParent().orElse(null);
        }
        return null;
    }

    public void setComponentEnabled(String fieldName, boolean enabled) {
        if (fieldName == null)
            return;
        String name = fieldName;
        
        if (name.startsWith("header.")) {
            String headerField = name.substring(7);
            java.util.Optional<com.vaadin.flow.component.Component> parent = getParent();
            while (parent.isPresent()) {
                if (parent.get() instanceof com.vaadinerp.views.GenericMasterDetailFormView mv) {
                    mv.setComponentEnabled(headerField, enabled);
                    return;
                } else if (parent.get() instanceof com.vaadinerp.views.GenericFormView fv) {
                    fv.setComponentEnabled(headerField, enabled);
                    return;
                }
                parent = parent.get().getParent();
            }
            return;
        }
        
        if (name.startsWith("detail.") || name.startsWith("row.")) {
            name = name.substring(name.indexOf('.') + 1);
        }
        Component comp = findEditorComponent(name);
        if (comp != null) {
            // Field yang "dimatikan" tetap harus terbaca. Vaadin sengaja merender
            // komponen disabled dengan kontras rendah -- tidak layak untuk
            // menampilkan informasi -- jadi pakai readonly, yang mengunci tanpa
            // memudarkan. Komponen yang bukan field tetap jatuh ke setEnabled di
            // cabang terakhir setComponentReadOnly.
            com.vaadinerp.components.ComponentFactory.setComponentReadOnly(comp, !enabled);
            scriptReadonlyOverrides.put(name, !enabled);
        }
    }

    public void setComponentReadOnly(String fieldName, boolean readOnly) {
        if (fieldName == null)
            return;
        String name = fieldName;
        
        if (name.startsWith("header.")) {
            String headerField = name.substring(7);
            java.util.Optional<com.vaadin.flow.component.Component> parent = getParent();
            while (parent.isPresent()) {
                if (parent.get() instanceof com.vaadinerp.views.GenericMasterDetailFormView mv) {
                    mv.setComponentReadOnly(headerField, readOnly);
                    return;
                } else if (parent.get() instanceof com.vaadinerp.views.GenericFormView fv) {
                    fv.setComponentReadOnly(headerField, readOnly);
                    return;
                }
                parent = parent.get().getParent();
            }
            return;
        }
        
        if (name.startsWith("detail.") || name.startsWith("row.")) {
            name = name.substring(name.indexOf('.') + 1);
        }
        Component comp = findEditorComponent(name);
        if (comp != null) {
            com.vaadinerp.components.ComponentFactory.setComponentReadOnly(comp, readOnly);
            scriptReadonlyOverrides.put(name, readOnly);
        }
    }

    /**
     * Beda dari setComponentEnabled/setComponentReadOnly (yang cuma menyentuh editor baris
     * aktif): ini menyembunyikan SELURUH KOLOM -- header + semua baris, termasuk yang tidak
     * sedang diedit -- karena tampilan normal grid dirender lewat valueGetter (String), bukan
     * komponen editor. Grid.Column.setVisible() sudah live-state, client langsung sinkron
     * tanpa refresh data apa pun, jadi tidak ada state tambahan yang perlu disimpan/dibersihkan.
     */
    public void setColumnVisible(String fieldName, boolean visible) {
        if (fieldName == null)
            return;
        String name = fieldName;

        if (name.startsWith("header.")) {
            String headerField = name.substring(7);
            java.util.Optional<Component> parent = getParent();
            while (parent.isPresent()) {
                if (parent.get() instanceof com.vaadinerp.views.GenericMasterDetailFormView mv) {
                    mv.setComponentVisible(headerField, visible);
                    return;
                } else if (parent.get() instanceof com.vaadinerp.views.GenericFormView fv) {
                    fv.setComponentVisible(headerField, visible);
                    return;
                }
                parent = parent.get().getParent();
            }
            return;
        }

        if (name.startsWith("detail.") || name.startsWith("row.")) {
            name = name.substring(name.indexOf('.') + 1);
        }
        try {
            Grid.Column<Map<String, Object>> col = grid.getColumnByKey(name);
            if (col != null) {
                col.setVisible(visible);
            }
        } catch (IllegalArgumentException ignored) {
            // Nama kolom tidak ditemukan -- diamkan, sama seperti pola comp == null di method lain.
        }
    }

    /**
     * Pasang default readonly dari metadata untuk semua kolom, lalu pasang ulang
     * status yang sudah dipilih script. Urutannya wajib begini: metadata dulu,
     * script belakangan, supaya script selalu punya kata terakhir.
     */
    private void applyRowReadonlyModes(boolean isNewRecord) {
        if (childFormDef == null || childFormDef.getFields() == null)
            return;
        for (com.vaadinerp.meta.FieldMeta field : childFormDef.getFields()) {
            Component comp = editorComponents.get(field.getFieldName());
            if (comp != null) {
                com.vaadinerp.components.ComponentFactory.applyReadonlyMode(comp, field, isNewRecord);
            }
        }
        scriptReadonlyOverrides.forEach((name, readOnly) -> {
            Component comp = findEditorComponent(name);
            if (comp != null) {
                com.vaadinerp.components.ComponentFactory.setComponentReadOnly(comp, readOnly);
            }
        });
    }

    /**
     * Cari komponen editor kolom. Script ditulis manusia, jadi pencocokan nama
     * dilonggarkan seperti di subformUpdateFieldValue: exact dulu, lalu abaikan
     * besar-kecil huruf dan pemisah (_, spasi, -).
     */
    private Component findEditorComponent(String name) {
        if (name == null)
            return null;
        Component comp = editorComponents.get(name);
        if (comp != null)
            return comp;
        String clean = name.replaceAll("[_\\s-]+", "");
        for (Map.Entry<String, Component> e : editorComponents.entrySet()) {
            if (e.getKey() == null)
                continue;
            if (e.getKey().equalsIgnoreCase(name)
                    || e.getKey().replaceAll("[_\\s-]+", "").equalsIgnoreCase(clean)) {
                return e.getValue();
            }
        }
        System.out.println("[SUBFORM-SCRIPT] komponen '" + name + "' TIDAK ketemu. Tersedia: "
                + editorComponents.keySet());
        return null;
    }

    private static class FilterCriteria {
        String operator = "Contains";
        String value = "";
    }

    public SubformGridField(String label, FieldMeta fieldMeta, DynamicDataService dataService) {
        this.dataService = dataService;
        this.fieldMeta = fieldMeta;

        // Caption/label tidak dirender di sini: di runtime, GenericFormView membungkus
        // subform dalam panel Details yang bisa di-collapse, dan judul (summary) panel
        // itulah caption-nya (ber-style sesuai displayFormat). Menaruh label di sini
        // hanya akan dobel dengan summary Details.

        VerticalLayout layout = new VerticalLayout();
        layout.setWidthFull();
        layout.setPadding(false);
        layout.setSpacing(true);

        // Fetch child FormMeta
        if (fieldMeta.getLovCode() != null) {
            this.childFormDef = dataService.getFormMetaRepository()
                    .findById(fieldMeta.getLovCode()).orElse(null);
        }

        // Toolbar
        HorizontalLayout toolbar = new HorizontalLayout();
        toolbar.addClassName("form-toolbar");
        toolbar.setWidthFull();
        toolbar.setSpacing(true);

        // btnAdd.addThemeVariants(ButtonVariant.LUMO_TERTIARY,
        // ButtonVariant.LUMO_SMALL);
        // btnAdd.getStyle().set("font-weight", "500").set("color", "#374151");
        // if (btnAdd.getIcon() instanceof com.vaadin.flow.component.icon.Icon icAdd) {
        // icAdd.getStyle().set("color", "#22c55e").set("font-size", "1.1rem");
        // }

        // btnDelete.addThemeVariants(ButtonVariant.LUMO_TERTIARY,
        // ButtonVariant.LUMO_SMALL);
        // btnDelete.getStyle().set("font-weight", "500").set("color", "#374151");
        // if (btnDelete.getIcon() instanceof com.vaadin.flow.component.icon.Icon icDel)
        // {
        // icDel.getStyle().set("color", "#ef4444").set("font-size", "1.1rem");
        // }

        // Button btnResetSubformGrid = new com.vaadinerp.components.SafeButton("Reset Layout Grid",
        // VaadinIcon.ROTATE_LEFT.create());
        // btnResetSubformGrid.addThemeVariants(ButtonVariant.LUMO_TERTIARY,
        // ButtonVariant.LUMO_SMALL);
        // btnResetSubformGrid.getStyle().set("font-weight", "500").set("color",
        // "#374151");
        // if (btnResetSubformGrid.getIcon() instanceof
        // com.vaadin.flow.component.icon.Icon icReset) {
        // icReset.getStyle().set("color", "#3b82f6").set("font-size", "1.1rem");
        // }
        // btnResetSubformGrid.addClickListener(e -> {
        // if (childFormDef != null) {
        // dataService.resetUserGridOrder(childFormDef.getFormCode(), "subformGrid");
        // grid.setSelectionMode(Grid.SelectionMode.MULTI);
        // columnToFieldNameMap.clear();
        // colGetterMap.clear();
        // editorComponents.clear();
        // filterValues.clear();
        // buildGridColumns();
        // Notification.show("Subform grid layout reset to default!", 2000,
        // Notification.Position.BOTTOM_END);
        // }
        // });

        // extraActionsContainer.setSpacing(true);

        btnAdd.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_SMALL);

        btnDelete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);

        Button btnClearSelection = new Button("Clear Selection", e -> grid.deselectAll());
        btnClearSelection.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        btnClearSelection.setEnabled(false);

        Button btnResetSubformGrid = new com.vaadinerp.components.SafeButton("Reset Layout Grid", VaadinIcon.ROTATE_LEFT.create());
        btnResetSubformGrid.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        btnResetSubformGrid.addClickListener(e -> {
            if (childFormDef != null) {
                dataService.resetUserGridOrder(childFormDef.getFormCode(), "subformGrid");
                dataService.resetUserGridOrder(childFormDef.getFormCode(), WIDTH_GRID_ID);
                columnToFieldNameMap.clear();
                colGetterMap.clear();
                editorComponents.clear();
                filterValues.clear();
                buildGridColumns();
                Notification.show("Subform grid layout reset to default!", 2000,
                        Notification.Position.BOTTOM_END);
            }
        });

        Button btnClearFilter = new Button("Clear Filter", VaadinIcon.CLOSE_CIRCLE_O.create(), e -> clearFilters());
        btnClearFilter.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);

        toolbar.add(btnAdd, btnDelete, btnClearSelection, btnClearFilter, extraActionsContainer);

        refreshExtraActions();

        com.vaadin.flow.component.html.Anchor btnExportSubformExcel = com.vaadinerp.components.StandardGridUtils
                .createExportExcelButton(grid,
                        this.fieldMeta != null && this.fieldMeta.getFieldName() != null
                                ? this.fieldMeta.getFieldName() + "_export"
                                : "subform_export",
                        colGetterMap);
        btnExportSubformExcel.getStyle().set("margin-left", "auto");
        toolbar.add(btnExportSubformExcel, btnResetSubformGrid);

        // Setup Grid
        grid.setWidthFull();
        grid.addThemeVariants(GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_COMPACT);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        // Klik baris hanya membuka editor: tombol Delete subform tanpa konfirmasi. Shift+klik tetap memilih rentang.
        com.vaadinerp.components.StandardGridUtils.enableRowClickSelection(grid, false);
        grid.addSelectionListener(event -> {
            int count = event.getAllSelectedItems().size();
            btnClearSelection.setText(count == 0 ? "Clear Selection" : "Clear Selection (" + count + ")");
            btnClearSelection.setEnabled(count > 0);
        });
        grid.setMultiSort(true);
        grid.setAllRowsVisible(true);
        grid.setPageSize(50);
        grid.getElement().executeJs(FIT_HEIGHT_JS);
        grid.setDataProvider(createDataProvider());
        com.vaadinerp.components.StandardGridUtils.enableCellClipboardCopy(grid);

        if (childFormDef != null) {
            buildGridColumns();
        }

        if (this.fieldMeta != null && this.fieldMeta.isShowLineNo()) {
            addLineNoColumn();
        }

        // Add Context Menu to open in new tab
        com.vaadin.flow.component.grid.contextmenu.GridContextMenu<Map<String, Object>> gridMenu = grid
                .addContextMenu();
        // Klik kanan di kolom isian editor, atau saat ada teks tersorot di grid: biarkan menu bawaan
        // browser (Copy/Paste) yang muncul. Event dihentikan di fase capture pada grid sebelum sampai
        // ke listener vaadin-context-menu; preventDefault tidak dipanggil, jadi menu browser tampil.
        grid.addAttachListener(ev -> grid.getElement().executeJs(
                "if (this.__nativeCtxGuard) return; this.__nativeCtxGuard = true; const grid = this;"
                        + "this.addEventListener('contextmenu', function(e) {"
                        + "  const editable = e.composedPath().some(function(el) {"
                        + "    return el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable); });"
                        + "  const sel = window.getSelection ? window.getSelection() : null;"
                        + "  const selected = sel && String(sel) && grid.contains(sel.anchorNode);"
                        + "  if (editable || selected) e.stopPropagation();"
                        + "}, true);"));
        gridMenu.addItem("Open in New Tab", e -> {
            if (e.getItem().isPresent()) {
                Map<String, Object> selectedRow = e.getItem().get();
                Object pkValue = null;
                if (childFormDef != null && childFormDef.getPrimaryKey() != null) {
                    pkValue = selectedRow.get(childFormDef.getPrimaryKey());
                }
                if (pkValue == null) {
                    pkValue = selectedRow.get("id"); // fallback
                }

                if (pkValue != null && childFormDef != null) {
                    com.vaadin.flow.component.Component parent = this.getParent().orElse(null);
                    com.vaadinerp.views.PortalView portalView = null;
                    while (parent != null) {
                        if (parent instanceof com.vaadinerp.views.PortalView) {
                            portalView = (com.vaadinerp.views.PortalView) parent;
                            break;
                        }
                        parent = parent.getParent().orElse(null);
                    }
                    if (portalView != null) {
                        com.vaadinerp.security.entity.AppMenu mockMenu = new com.vaadinerp.security.entity.AppMenu();
                        mockMenu.setMenuCode(childFormDef.getFormCode());
                        mockMenu.setMenuTitle(childFormDef.getFormTitle());
                        String tabId = childFormDef.getFormCode() + "_EDIT_" + pkValue.toString();
                        portalView.openMenuTab(mockMenu, pkValue, tabId);
                    } else {
                        Notification.show("Cannot find main PortalView.", 3000, Notification.Position.MIDDLE);
                    }
                } else {
                    Notification.show("Data is not saved yet (no ID). Cannot open in a new tab.", 4000,
                            Notification.Position.MIDDLE);
                }
            }
        });

        layout.add(toolbar, grid);
        add(layout);
        setupGridListeners();
    }

    public void refreshExtraActions() {
        extraActionsContainer.removeAll();
        if (dataService == null)
            return;
        List<com.vaadinerp.meta.FormActionMeta> actions = new ArrayList<>();
        if (fieldMeta.getLovCode() != null) {
            actions.addAll(dataService.getFormActions(fieldMeta.getLovCode(), "DETAIL_TOOLBAR"));
        }
        if (fieldMeta.getFormMeta() != null && fieldMeta.getFormMeta().getFormCode() != null) {
            for (com.vaadinerp.meta.FormActionMeta act : dataService
                    .getFormActions(fieldMeta.getFormMeta().getFormCode(), "DETAIL_TOOLBAR")) {
                if (actions.stream().noneMatch(a -> (a.getId() != null && a.getId().equals(act.getId()))
                        || (a.getActionCode() != null && a.getActionCode().equalsIgnoreCase(act.getActionCode())))) {
                    actions.add(act);
                }
            }
        }
        java.util.Map<String, java.util.List<com.vaadinerp.meta.FormActionMeta>> groupedActions = new java.util.LinkedHashMap<>();
        List<com.vaadinerp.meta.FormActionMeta> standaloneActions = new ArrayList<>();

        for (com.vaadinerp.meta.FormActionMeta act : actions) {
            if (act.getMenuGroup() != null && !act.getMenuGroup().isBlank()) {
                groupedActions.computeIfAbsent(act.getMenuGroup().trim(), k -> new ArrayList<>()).add(act);
            } else {
                standaloneActions.add(act);
            }
        }

        for (com.vaadinerp.meta.FormActionMeta act : standaloneActions) {
            com.vaadin.flow.component.icon.Icon icon = null;
            if (act.getIconName() != null && !act.getIconName().isBlank()) {
                try {
                    icon = com.vaadin.flow.component.icon.VaadinIcon.valueOf(act.getIconName().toUpperCase()).create();
                } catch (Exception ignored) {
                }
            }
            if (icon != null) {
                icon.getStyle().set("color", "white").set("font-size", "1.1rem");
            }
            Button actBtn = icon != null ? new com.vaadinerp.components.SafeButton(act.getActionLabel(), icon) : new com.vaadinerp.components.SafeButton(act.getActionLabel());
            actBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            actBtn.addClickListener(e -> {
                if ("GROOVY_SCRIPT".equalsIgnoreCase(act.getActionType())) {
                    if (dataService != null && dataService.getScriptExecutorService() != null) {
                        Map<String, Object> headerBean = headerRecordSupplier != null && headerRecordSupplier.get() != null
                                ? headerRecordSupplier.get() : new HashMap<>();
                        dataService.getScriptExecutorService().executeActionScript(act, headerBean, null, SubformGridField.this);
                    }
                } else {
                    if (grid.getEditor().isOpen()) {
                        grid.getEditor().cancel();
                    }
                    Map<String, Object> headerBean = headerRecordSupplier != null && headerRecordSupplier.get() != null
                            ? headerRecordSupplier.get()
                            : new HashMap<>();
                    DynamicPickerPopupDialog dlg = new DynamicPickerPopupDialog(act, dataService, headerBean,
                            selectedRecords -> {
                                clearFilters();
                                for (Map<String, Object> srcRec : selectedRecords) {
                                    Map<String, Object> newRow = new HashMap<>();
                                    newRow.put("_tempId", java.util.UUID.randomUUID().toString());
                                    newRow.put("lineno", getMaxLineNoFromItems(items));
                                    applyTargetMapping(newRow, srcRec, act.getTargetMapping());
                                    items.add(newRow);
                                }
                                grid.getDataProvider().refreshAll();
                                updateValue();
                                
                                // Eksekusi post-action script jika ada
                                if (act.getScriptContent() != null && !act.getScriptContent().isBlank()) {
                                    if (dataService != null && dataService.getScriptExecutorService() != null) {
                                        dataService.getScriptExecutorService().executeActionScript(
                                            act, headerBean, selectedRecords, SubformGridField.this
                                        );
                                    }
                                }
                            });
                    dlg.open();
                }
            });
            extraActionsContainer.add(actBtn);
        }

        for (Map.Entry<String, List<com.vaadinerp.meta.FormActionMeta>> entry : groupedActions.entrySet()) {
            com.vaadin.flow.component.menubar.MenuBar menuBar = new com.vaadin.flow.component.menubar.MenuBar();
            menuBar.addThemeVariants(com.vaadin.flow.component.menubar.MenuBarVariant.LUMO_SMALL,
                    com.vaadin.flow.component.menubar.MenuBarVariant.LUMO_PRIMARY);

            HorizontalLayout menuBtnLayout = new HorizontalLayout();
            menuBtnLayout.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
            menuBtnLayout.setSpacing(true);
            com.vaadin.flow.component.icon.Icon grpIcon = VaadinIcon.FILE_TEXT.create();
            grpIcon.getStyle().set("color", "white").set("font-size", "1.1rem");
            com.vaadin.flow.component.icon.Icon chevronIcon = VaadinIcon.CHEVRON_DOWN.create();
            chevronIcon.setSize("12px");
            chevronIcon.getStyle().set("color", "white");
            com.vaadin.flow.component.html.Span grpSpan = new com.vaadin.flow.component.html.Span(entry.getKey());
            grpSpan.getStyle().set("font-weight", "500").set("color", "white");
            menuBtnLayout.add(grpIcon, grpSpan, chevronIcon);
            com.vaadin.flow.component.contextmenu.MenuItem parentItem = menuBar.addItem(menuBtnLayout);

            com.vaadin.flow.component.contextmenu.SubMenu subMenu = parentItem.getSubMenu();
            for (com.vaadinerp.meta.FormActionMeta act : entry.getValue()) {
                com.vaadin.flow.component.icon.Icon icon = null;
                if (act.getIconName() != null && !act.getIconName().isBlank()) {
                    try {
                        icon = VaadinIcon.valueOf(act.getIconName().toUpperCase()).create();
                    } catch (Exception ignored) {
                    }
                }
                if (icon == null) {
                    icon = VaadinIcon.FILE_TEXT.create();
                }
                icon.getStyle().set("color", "#2563eb").set("font-size", "1rem");
                subMenu.addItem(
                        new HorizontalLayout(icon, new com.vaadin.flow.component.html.Span(act.getActionLabel())),
                        e -> {
                            if ("GROOVY_SCRIPT".equalsIgnoreCase(act.getActionType())) {
                                if (dataService != null && dataService.getScriptExecutorService() != null) {
                                    Map<String, Object> headerBean = headerRecordSupplier != null && headerRecordSupplier.get() != null
                                            ? headerRecordSupplier.get() : new HashMap<>();
                                    dataService.getScriptExecutorService().executeActionScript(act, headerBean, null, SubformGridField.this);
                                }
                            } else {
                                if (grid.getEditor().isOpen()) {
                                    grid.getEditor().cancel();
                                }
                                Map<String, Object> headerBean = headerRecordSupplier != null
                                        && headerRecordSupplier.get() != null ? headerRecordSupplier.get()
                                                : new HashMap<>();
                                DynamicPickerPopupDialog dlg = new DynamicPickerPopupDialog(act, dataService, headerBean,
                                        selectedRecords -> {
                                            clearFilters();
                                            for (Map<String, Object> srcRec : selectedRecords) {
                                                Map<String, Object> newRow = new HashMap<>();
                                                newRow.put("_tempId", java.util.UUID.randomUUID().toString());
                                                newRow.put("lineno", getMaxLineNoFromItems(items));
                                                applyTargetMapping(newRow, srcRec, act.getTargetMapping());
                                                items.add(newRow);
                                            }
                                            grid.getDataProvider().refreshAll();
                                            updateValue();
                                            
                                            // Eksekusi post-action script jika ada
                                            if (act.getScriptContent() != null && !act.getScriptContent().isBlank()) {
                                                if (dataService != null && dataService.getScriptExecutorService() != null) {
                                                    dataService.getScriptExecutorService().executeActionScript(
                                                        act, headerBean, selectedRecords, SubformGridField.this
                                                    );
                                                }
                                            }
                                        });
                                dlg.open();
                            }
                        });
            }
            extraActionsContainer.add(menuBar);
        }
    }

    private void setupGridListeners() {
        grid.getEditor().addOpenListener(event -> {
            editingItem = event.getItem();
            // Editor dipakai bergantian antar baris, jadi LOV-nya disetel per baris.
            applyRowLovSwitches(editingItem);
            replayRowChangeScripts(editingItem);
        });

        grid.addItemClickListener(event -> {
            if (isReadOnly()) {
                return;
            }
            Map<String, Object> item = event.getItem();
            if (item != null) {
                Editor<Map<String, Object>> editor = grid.getEditor();
                if (editor.isOpen() && editor.getItem() == item) {
                    return; // already editing
                }
                
                boolean isNewRecord = item.containsKey("_tempId") || (item.get("id") == null && item.get("ID") == null);
                applyRowReadonlyModes(isNewRecord);

                editor.editItem(item);
            }
        });

        btnAdd.addClickListener(e -> {
            if (grid.getEditor().isOpen()) {
                grid.getEditor().cancel();
            }
            clearFilters();
            Map<String, Object> newRow = new HashMap<>();
            newRow.put("_tempId", java.util.UUID.randomUUID().toString());

            int currentRowIndex = items.size() + 1;
            Map<String, Object> headerData = null;
            if (headerRecordSupplier != null) {
                headerData = headerRecordSupplier.get();
            }
            // Default readonly dari metadata dipasang LEBIH DULU, baru script jalan.
            // Kalau dibalik, setElementReadonly/setElementEnabled di dalam script
            // langsung ditimpa applyReadonlyMode -- dulu tidak terasa karena script
            // dieksekusi di thread lain sehingga efeknya mendarat setelah handler ini
            // selesai. Sekarang script jalan inline, jadi urutannya harus benar.
            applyRowReadonlyModes(true);

            if (dataService != null && dataService.getScriptExecutorService() != null && this.fieldMeta != null
                    && this.fieldMeta.getOnAddScript() != null) {
                try {
                    dataService.getScriptExecutorService().executeOnAddScript(
                            this.fieldMeta, newRow, currentRowIndex, headerData, items, this);
                } catch (Exception ex) {
                    com.vaadin.flow.component.notification.Notification.show(
                            "Error eksekusi On-Add-Row script: " + ex.getMessage(),
                            4000, com.vaadin.flow.component.notification.Notification.Position.BOTTOM_START);
                }
            }

            items.add(newRow);
            grid.getDataProvider().refreshAll();

            grid.getEditor().editItem(newRow);

            Component firstCompToFocus = null;
            if (childFormDef != null && !childFormDef.getFields().isEmpty()) {
                String firstFieldName = null;
                List<String> userOrder = dataService.getUserGridOrder(childFormDef.getFormCode(), "subformGrid");
                if (userOrder != null && !userOrder.isEmpty()) {
                    for (String fname : userOrder) {
                        if (editorComponents.containsKey(fname) && editorComponents.get(fname) != null) {
                            firstFieldName = fname;
                            break;
                        }
                    }
                }
                if (firstFieldName == null) {
                    List<FieldMeta> childFields = childFormDef.getFields().stream()
                            .filter(f -> f.isShowInGrid() && !f.isHideInForm()
                                    && !"HIDDEN".equalsIgnoreCase(f.getComponentType()))
                            .collect(Collectors.toList());

                    childFields.sort((f1, f2) -> {
                        Integer o1 = f1.getColOrder() != null ? f1.getColOrder() : Integer.MAX_VALUE;
                        Integer o2 = f2.getColOrder() != null ? f2.getColOrder() : Integer.MAX_VALUE;
                        return o1.compareTo(o2);
                    });

                    if (!childFields.isEmpty()) {
                        firstFieldName = childFields.get(0).getFieldName();
                    }
                }
                if (firstFieldName != null) {
                    firstCompToFocus = editorComponents.get(firstFieldName);
                }
            }

            UI.getCurrent().getPage().executeJs(
                    "var grid = $0; var targetIdx = $1; var firstEditor = $2; " +
                            "if (grid && typeof grid.scrollToIndex === 'function') { " +
                            "  grid.scrollToIndex(targetIdx); " +
                            "} " +
                            "if (firstEditor) { " +
                            "  function waitAndFocus(attempt) { " +
                            "    var isAttached = firstEditor.isConnected; " +
                            "    if (!isAttached && document.body.contains(firstEditor)) isAttached = true; " +
                            "    if (isAttached) { " +
                            "      setTimeout(function() { " +
                            "        try { " +
                            "          var focusable = firstEditor.querySelector('vaadin-text-field:not([readonly]), vaadin-combo-box:not([readonly]), vaadin-integer-field:not([readonly]), vaadin-big-decimal-field:not([readonly]), vaadin-button, input:not([readonly])'); "
                            +
                            "          var target = focusable || firstEditor.focusElement || firstEditor.inputElement || "
                            +
                            "             (firstEditor.shadowRoot && firstEditor.shadowRoot.querySelector('input:not([readonly]),textarea:not([readonly])')) || "
                            +
                            "             firstEditor; " +
                            "          if (target && typeof target.focus === 'function') { target.focus(); } " +
                            "        } catch(e){} " +
                            "      }, 150); " +
                            "    } else { " +
                            "      if (attempt < 60) setTimeout(function(){ waitAndFocus(attempt + 1); }, 50); " +
                            "    } " +
                            "  } " +
                            "  waitAndFocus(0); " +
                            "}",
                    grid.getElement(), items.size() - 1,
                    firstCompToFocus != null ? firstCompToFocus.getElement() : null);

            updateValue();
        });

        btnDelete.addClickListener(e -> {
            java.util.Set<Map<String, Object>> selectedItems = grid.getSelectedItems();
            if (selectedItems != null && !selectedItems.isEmpty()) {
                if (grid.getEditor().isOpen()) {
                    grid.getEditor().cancel();
                }
                items.removeAll(selectedItems);
                if (childFormDef != null) {
                    String pk = childFormDef.getPrimaryKey() != null ? childFormDef.getPrimaryKey() : "id";
                    for (Map<String, Object> selected : selectedItems) {
                        if (selected.containsKey(pk) && selected.get(pk) != null
                                && !selected.get(pk).toString().trim().isEmpty()) {
                            deletedItems.add(selected);
                        }
                    }
                }
                grid.getDataProvider().refreshAll();
                grid.deselectAll();
                updateValue();
            } else {
                Notification.show("Please select a detail row first.", 3000, Notification.Position.MIDDLE);
            }
        });
    }

    /**
     * Kosongkan semua filter header. Dipakai tombol Clear Filter, saat data record dimuat, dan sebelum baris
     * ditambahkan: tanpa ini filter lama menyembunyikan baris record lain atau baris yang baru dibuat.
     */
    private void clearFilters() {
        filterResets.values().forEach(Runnable::run);
        applyFilters();
    }

    private void applyFilters() {
        if (!(grid.getDataProvider() instanceof ListDataProvider)) {
            return;
        }
        @SuppressWarnings("unchecked")
        ListDataProvider<Map<String, Object>> dp = (ListDataProvider<Map<String, Object>>) grid.getDataProvider();

        dp.setFilter(item -> {
            for (Map.Entry<String, FilterCriteria> entry : filterValues.entrySet()) {
                String fieldName = entry.getKey();
                FilterCriteria criteria = entry.getValue();

                String op = criteria.operator;
                String query = criteria.value;

                // Kotak filter kosong tidak menyaring apa pun: lewati sebelum teks tampilan (label LOV)
                // disusun. Tanpa ini setiap pengambilan data menyusun label semua kolom untuk semua baris.
                if (!"Blank".equals(op) && !"Not blank".equals(op) && (query == null || query.trim().isEmpty())) {
                    continue;
                }

                Object val = getCaseInsensitiveVal(item, fieldName);
                java.util.function.Function<Map<String, Object>, String> getter = fieldNameToGetterMap.get(fieldName);
                String strVal = getter != null ? getter.apply(item).toLowerCase()
                        : (val != null ? val.toString().toLowerCase() : "");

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

                if (query == null || query.trim().isEmpty()) {
                    continue;
                }

                // Rentang tanggal dari filter Between: nilainya "yyyy-MM-dd|yyyy-MM-dd"
                if (StandardGridUtils.DATE_OP_BETWEEN.equals(op)) {
                    String[] parts = query.trim().split("\\|");
                    if (parts.length != 2)
                        continue;
                    try {
                        java.time.LocalDate from = java.time.LocalDate.parse(parts[0]);
                        java.time.LocalDate to = java.time.LocalDate.parse(parts[1]);
                        java.time.LocalDate itemDate = toLocalDate(val);
                        if (itemDate == null || itemDate.isBefore(from) || itemDate.isAfter(to))
                            return false;
                    } catch (Exception e) {
                        continue;
                    }
                    continue;
                }

                // Penanganan khusus untuk operator tanggal (≥ / ≤)
                if (op.startsWith("\u2265") || op.startsWith("\u2264")) {
                    try {
                        java.time.LocalDate filterDate = java.time.LocalDate.parse(query.trim());
                        java.time.LocalDate itemDate = toLocalDate(val);
                        if (itemDate == null) return false;
                        if (op.startsWith("\u2265")) {
                            if (itemDate.isBefore(filterDate)) return false;
                        } else {
                            if (itemDate.isAfter(filterDate)) return false;
                        }
                    } catch (Exception e) {
                        return false;
                    }
                    continue;
                }

                // Penanganan Equals untuk tanggal (query format ISO yyyy-MM-dd)
                if ("Equals".equals(op) && query.trim().matches("\\d{4}-\\d{2}-\\d{2}")) {
                    try {
                        java.time.LocalDate filterDate = java.time.LocalDate.parse(query.trim());
                        java.time.LocalDate itemDate = toLocalDate(val);
                        if (itemDate == null) return false;
                        if (!itemDate.equals(filterDate)) return false;
                    } catch (Exception e) {
                        return false;
                    }
                    continue;
                }

                query = query.toLowerCase();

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
                }
            }
            return true;
        });
    }

    private static java.time.LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof java.time.LocalDate ld) return ld;
        if (val instanceof java.time.LocalDateTime ldt) return ldt.toLocalDate();
        if (val instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        if (val instanceof java.sql.Date sd) return sd.toLocalDate();
        String s = val.toString().trim();
        if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            try {
                return java.time.LocalDate.parse(s.substring(0, 10));
            } catch (Exception e) { /* ignore */ }
        }
        return null;
    }

    private int findIndexByReference(List<Map<String, Object>> list, Map<String, Object> item) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == item) {
                return i;
            }
        }
        return -1;
    }

    private void buildGridColumns() {
        if (gridDragStartReg != null)
            gridDragStartReg.remove();
        if (gridDropReg != null)
            gridDropReg.remove();
        if (gridDragEndReg != null)
            gridDragEndReg.remove();
        if (gridColReorderReg != null)
            gridColReorderReg.remove();
        if (gridColResizeReg != null)
            gridColResizeReg.remove();
        bandboxColumns.clear();
        loadSavedWidths();

        com.vaadinerp.components.StandardGridUtils.cleanGridBeforeRebuild(grid);
        grid.setMultiSort(true);

        List<FieldMeta> childFields = childFormDef.getFields().stream()
                .filter(f -> f.isShowInGrid())
                .collect(Collectors.toList());

        // Sort by colOrder
        childFields.sort((f1, f2) -> {
            Integer o1 = f1.getColOrder() != null ? f1.getColOrder() : Integer.MAX_VALUE;
            Integer o2 = f2.getColOrder() != null ? f2.getColOrder() : Integer.MAX_VALUE;
            return o1.compareTo(o2);
        });

        Editor<Map<String, Object>> editor = grid.getEditor();
        Binder<Map<String, Object>> gridBinder = new Binder<>();
        editor.setBinder(gridBinder);
        editor.setBuffered(false);

        loadRowChangeActions();

        Map<String, Grid.Column<Map<String, Object>>> columnsMap = new LinkedHashMap<>();

        java.util.function.BiConsumer<String, Object> subformUpdateFieldValue = (targetFieldName, val) -> {
            Component targetComp = editorComponents.get(targetFieldName);
            if (targetComp == null) {
                String cleanTarget = targetFieldName != null ? targetFieldName.replaceAll("[_\\s-]+", "") : "";
                for (java.util.Map.Entry<String, Component> e : editorComponents.entrySet()) {
                    if (e.getKey() != null && (e.getKey().equalsIgnoreCase(targetFieldName)
                            || e.getKey().replaceAll("[_\\s-]+", "").equalsIgnoreCase(cleanTarget))) {
                        targetComp = e.getValue();
                        break;
                    }
                }
            }
            if (targetComp instanceof HasValue) {
                @SuppressWarnings("unchecked")
                HasValue<?, Object> hv = (HasValue<?, Object>) targetComp;
                Object convertedVal = convertToFieldValue(val, targetComp);
                if (convertedVal != null && !convertedVal.equals(hv.getValue())
                        || (convertedVal == null && hv.getValue() != null)) {
                    hv.setValue(convertedVal);
                }
            }
            if (grid.getEditor().isOpen() && grid.getEditor().getItem() != null) {
                Map<String, Object> activeItem = grid.getEditor().getItem();
                activeItem.put(targetFieldName, val);
                evaluateRowFormulas(activeItem);
            }
        };

        lovSwitches.clear();
        for (FieldMeta field : childFields) {
            ComponentFactory.LovSwitch sw = ComponentFactory.lovSwitchOf(field);
            if (sw != null) {
                lovSwitches.put(field.getFieldName(), sw);
            }
        }

        for (FieldMeta field : childFields) {
            String fieldName = field.getFieldName();
            java.util.function.Function<Map<String, Object>, String> valueGetter = map -> {
                String formatted = ComponentFactory.formatFieldValueWithLov(field, lovCodeFor(field, map),
                        getCaseInsensitiveVal(map, fieldName), dataService);
                return formatted != null ? formatted : "";
            };
            Grid.Column<Map<String, Object>> col = grid
                    .addColumn(valueGetter::apply)
                    .setHeader(field.getFieldLabel())
                    .setAutoWidth(true)
                    .setFlexGrow(1)
                    .setResizable(true)
                    .setKey(fieldName);
            colGetterMap.put(col, valueGetter);
            fieldNameToGetterMap.put(fieldName, valueGetter);

            String fType = field.getComponentType() != null ? field.getComponentType().toUpperCase() : "";
            if ("INTBOX".equals(fType) || "DECIMALBOX".equals(fType)) {
                col.setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
            }
            if ("BANDBOX".equals(fType)) {
                bandboxColumns.add(fieldName);
            }

            if (field.isHideInForm() || "HIDDEN".equalsIgnoreCase(field.getComponentType())) {
                col.setVisible(false);
            }

            columnsMap.put(fieldName, col);
            columnToFieldNameMap.put(col, fieldName);

            // Editor component
            Component editorComp = ComponentFactory.create(field, dataService, subformUpdateFieldValue, true);
            col.setEditorComponent(editorComp);
            editorComponents.put(fieldName, editorComp);

            if (field.getFilters() != null) {
                for (com.vaadinerp.meta.FieldFilterMeta filter : field.getFilters()) {
                    if ("STATIC".equalsIgnoreCase(filter.getSourceType())) {
                        Object staticVal = filter.getSourceName();
                        String lookupKey = staticVal != null ? staticVal.toString() : "";
                        // Resolve kata kunci khusus terlebih dahulu ($CURRENT_USER, dll)
                        if (dataService != null) {
                            staticVal = dataService.resolveFilterKeyword(staticVal);
                        }
                        if (staticVal != null && !staticVal.equals(filter.getSourceName())) {
                            // sudah di-resolve ke nilai khusus, langsung pakai
                        } else if (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header.")
                                || lookupKey.startsWith("detail.") || lookupKey.startsWith("\"detail.")) {
                            if (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header.")) {
                                lookupKey = lookupKey.replaceAll("[\"']", "")
                                        .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                            } else {
                                lookupKey = lookupKey.replaceAll("[\"']", "")
                                        .substring(lookupKey.indexOf("detail.") + "detail.".length()).trim();
                            }
                            if (headerRecordSupplier != null && headerRecordSupplier.get() != null) {
                                Object hv = getCaseInsensitiveVal(headerRecordSupplier.get(), lookupKey);
                                if (hv == null && ("unique".equalsIgnoreCase(lookupKey)
                                        || "isunique".equalsIgnoreCase(lookupKey))) {
                                    hv = getCaseInsensitiveVal(headerRecordSupplier.get(),
                                            "unique".equalsIgnoreCase(lookupKey) ? "isunique" : "unique");
                                }
                                if (hv != null)
                                    staticVal = hv;
                            }
                        }
                        FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                filter.getFilterColumn(), staticVal, filter.getLogicalOperator(),
                                filter.getComparisonOperator());
                        applyFilterToSubformEditor(editorComp, condition);
                    } else if ("FIELD".equalsIgnoreCase(filter.getSourceType())) {
                        String sourceFieldName = filter.getSourceName();
                        String lookupKey = sourceFieldName;
                        if (lookupKey != null
                                && (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header."))) {
                            lookupKey = lookupKey.replaceAll("[\"']", "")
                                    .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                        } else if (lookupKey != null
                                && (lookupKey.startsWith("detail.") || lookupKey.startsWith("\"detail."))) {
                            lookupKey = lookupKey.replaceAll("[\"']", "")
                                    .substring(lookupKey.indexOf("detail.") + "detail.".length()).trim();
                        }
                        Component sourceComp = lookupKey != null ? editorComponents.get(lookupKey) : null;
                        if (sourceComp == null && sourceFieldName != null)
                            sourceComp = editorComponents.get(sourceFieldName);
                        if (sourceComp == null
                                && ("unique".equalsIgnoreCase(lookupKey) || "isunique".equalsIgnoreCase(lookupKey))) {
                            sourceComp = editorComponents.get("unique");
                            if (sourceComp == null)
                                sourceComp = editorComponents.get("isunique");
                        }
                        if (sourceComp instanceof HasValue) {
                            // Juga saat masih kosong: LOV tidak menampilkan data sebelum sumbernya diisi.
                            Object val = ((HasValue<?, ?>) sourceComp).getValue();
                            FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                    filter.getFilterColumn(), val, filter.getLogicalOperator(),
                                    filter.getComparisonOperator());
                            applyFilterToSubformEditor(editorComp, condition);
                        } else {
                            // Sumber header.x/detail.x yang nilainya belum ada = kosong, bukan teks "header.x".
                            Object fallbackVal = isRecordRef(sourceFieldName) ? null : filter.getSourceName();
                            if (headerRecordSupplier != null && headerRecordSupplier.get() != null
                                    && lookupKey != null) {
                                Object hv = getCaseInsensitiveVal(headerRecordSupplier.get(), lookupKey);
                                if (hv == null && ("unique".equalsIgnoreCase(lookupKey)
                                        || "isunique".equalsIgnoreCase(lookupKey))) {
                                    hv = getCaseInsensitiveVal(headerRecordSupplier.get(),
                                            "unique".equalsIgnoreCase(lookupKey) ? "isunique" : "unique");
                                }
                                if (hv != null)
                                    fallbackVal = hv;
                            }
                            FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                    filter.getFilterColumn(), fallbackVal, filter.getLogicalOperator(),
                                    filter.getComparisonOperator());
                            applyFilterToSubformEditor(editorComp, condition);
                        }
                    }
                }
            }

            @SuppressWarnings("unchecked")
            HasValue<?, Object> hasValue = (HasValue<?, Object>) editorComp;
            Binder.BindingBuilder<Map<String, Object>, Object> builder = gridBinder.forField(hasValue);
            if (field.isRequired()) {
                builder.asRequired(field.getFieldLabel() + " wajib diisi");
            }
            builder.bind(map -> convertToFieldValue(getCaseInsensitiveVal(map, fieldName), editorComp),
                    (map, val) -> {
                        Object storeVal = (editorComp instanceof com.vaadin.flow.component.checkbox.Checkbox
                                && val instanceof Boolean
                                && getCaseInsensitiveVal(map, fieldName) instanceof Number)
                                        ? (Boolean.TRUE.equals(val) ? 1 : 0)
                                        : val;
                        putCaseInsensitiveVal(map, fieldName, storeVal);
                        evaluateRowFormulas(map);
                        if (!grid.getEditor().isOpen() || grid.getEditor().getItem() != map) {
                            if (grid.getDataProvider() instanceof ListDataProvider) {
                                @SuppressWarnings("unchecked")
                                ListDataProvider<Map<String, Object>> dp = (ListDataProvider<Map<String, Object>>) grid
                                        .getDataProvider();
                                dp.refreshItem(map);
                            }
                        }
                        updateValue();
                    });

            // Listener didaftarkan SETELAH binder.bind(), jadi saat script jalan nilai baru
            // sudah tertulis ke map baris. Hanya perubahan dari user yang memicu — nilai
            // yang ditulis server (formula, target LOV, sinkronisasi hasil script) diabaikan
            // supaya tidak terjadi pemicuan berantai.
            com.vaadinerp.meta.FormActionMeta changeAct = rowChangeActions.get(fieldName.toLowerCase());
            if (changeAct != null) {
                hasValue.addValueChangeListener(ev -> {
                    if (ev.isFromClient()) {
                        // Jangan bergantung pada urutan listener Binder: kolom yang tidak ada di DB
                        // (mis. checkbox pembantu) bisa belum tertulis ke map saat script membacanya.
                        // Kolom bernilai angka (checkbox 1/0) sudah ditangani setter binder -- jangan ditimpa Boolean.
                        Map<String, Object> editRow = grid.getEditor().getItem() != null ? grid.getEditor().getItem()
                                : editingItem;
                        if (editRow != null && !(getCaseInsensitiveVal(editRow, fieldName) instanceof Number)) {
                            putCaseInsensitiveVal(editRow, fieldName, ev.getValue());
                        }
                        runRowChangeScript(changeAct);
                    }
                });
            }

            // Setup Comparator and Sortable AFTER editor binding to prevent override
            col.setComparator((map1, map2) -> {
                Object val1 = getCaseInsensitiveVal(map1, fieldName);
                Object val2 = getCaseInsensitiveVal(map2, fieldName);
                if (val1 == null && val2 == null)
                    return 0;
                if (val1 == null)
                    return -1;
                if (val2 == null)
                    return 1;
                String lovCode = field.getLovCode();
                if ((lovCode != null && !lovCode.trim().isEmpty()) || lovSwitches.containsKey(fieldName)) {
                    String s1 = ComponentFactory.formatFieldValueWithLov(field, lovCodeFor(field, map1), val1,
                            dataService);
                    String s2 = ComponentFactory.formatFieldValueWithLov(field, lovCodeFor(field, map2), val2,
                            dataService);
                    return s1.compareToIgnoreCase(s2);
                }
                if (val1 instanceof Comparable && val2 instanceof Comparable) {
                    @SuppressWarnings("unchecked")
                    Comparable<Object> comp1 = (Comparable<Object>) val1;
                    return comp1.compareTo(val2);
                }
                return val1.toString().compareTo(val2.toString());
            });
            col.setSortable(true);
        }

        // LOV Switch bersumber kolom lain di baris yang sama (detail.x): begitu user
        // mengganti kolom sumber, LOV field target ikut ganti dan nilai lamanya
        // dikosongkan -- nilai dari LOV lama tidak bermakna di LOV baru.
        // Mode script bisa membaca kolom mana pun, jadi semua editor lain di baris jadi pemicu.
        // Didaftarkan setelah semua binder.bind(), jadi map baris sudah berisi nilai baru.
        for (FieldMeta field : childFields) {
            ComponentFactory.LovSwitch sw = lovSwitches.get(field.getFieldName());
            if (sw == null || sw.fromHeader()) {
                continue;
            }
            Component targetComp = editorComponents.get(field.getFieldName());
            if (!(targetComp instanceof HasValue)) {
                continue;
            }
            List<Component> triggers = editorComponents.entrySet().stream()
                    .filter(e -> e.getValue() != targetComp
                            && (sw.isScript() || e.getKey().equalsIgnoreCase(sw.sourceField())))
                    .map(Map.Entry::getValue).collect(Collectors.toList());
            for (Component trigger : triggers) {
                if (!(trigger instanceof HasValue)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                HasValue<?, Object> triggerValue = (HasValue<?, Object>) trigger;
                triggerValue.addValueChangeListener(ev -> {
                    Map<String, Object> row = grid.getEditor().getItem();
                    if (!ev.isFromClient() || row == null) {
                        return;
                    }
                    if (ComponentFactory.switchLov(targetComp, lovCodeFor(field, row), dataService)) {
                        HasValue<?, ?> target = (HasValue<?, ?>) targetComp;
                        if (!target.isEmpty()) {
                            target.clear();
                        }
                    }
                });
            }
        }

        // 2. Setup Header Filter Row
        HeaderRow filterRow = grid.appendHeaderRow();
        filterResets.clear();
        columnsMap.forEach((fieldName, col) -> {
            FilterCriteria criteria = new FilterCriteria();
            filterValues.put(fieldName, criteria);

            FieldMeta field = childFormDef.getFields().stream().filter(f -> f.getFieldName().equals(fieldName)).findFirst().orElse(null);
            boolean isBoolean = field != null && ("CHECKBOX".equalsIgnoreCase(field.getComponentType()) 
                    || "YN".equalsIgnoreCase(field.getLovCode()) || "Y/N".equalsIgnoreCase(field.getLovCode()));
            String compType = field != null && field.getComponentType() != null ? field.getComponentType().toUpperCase() : "";
            boolean isDate = "DATEBOX".equals(compType) || "DATETIMEBOX".equals(compType);

            if (isBoolean) {
                com.vaadin.flow.component.combobox.ComboBox<String> filterCombo = new com.vaadin.flow.component.combobox.ComboBox<>();
                filterCombo.setItems("Y", "N");
                filterCombo.setClearButtonVisible(true);
                filterCombo.setPlaceholder("Filter...");
                filterCombo.setWidthFull();
                filterCombo.getElement().getThemeList().add("small");

                Button filterButton = new Button(VaadinIcon.FILTER.create());
                filterButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
                filterButton.getStyle().set("cursor", "pointer");
                filterButton.getElement().setProperty("title", "Equals");
                filterCombo.setPrefixComponent(filterButton);

                criteria.operator = "Equals";
                filterResets.put(fieldName, () -> {
                    filterCombo.clear();
                    criteria.value = "";
                });

                filterCombo.addValueChangeListener(e -> {
                    if (grid.getEditor().isOpen()) {
                        grid.getEditor().cancel();
                    }
                    if ("Y".equals(e.getValue())) {
                        criteria.value = "y";
                    } else if ("N".equals(e.getValue())) {
                        criteria.value = "n";
                    } else {
                        criteria.value = "";
                    }
                    applyFilters();
                });

                filterRow.getCell(col).setComponent(filterCombo);
            } else if (isDate) {
                criteria.operator = StandardGridUtils.DATE_OP_EQUALS;
                filterRow.getCell(col).setComponent(StandardGridUtils.buildDateFilterCell(
                        op -> criteria.operator = op,
                        v -> criteria.value = v,
                        () -> {
                            if (grid.getEditor().isOpen()) {
                                grid.getEditor().cancel();
                            }
                            applyFilters();
                        },
                        reset -> filterResets.put(fieldName, reset)));
            } else {
                TextField filterField = new TextField();
                filterField.setPlaceholder("Filter...");
                filterField.setValueChangeMode(com.vaadin.flow.data.value.ValueChangeMode.EAGER);
                filterField.setWidthFull();
                filterField.addThemeVariants(com.vaadin.flow.component.textfield.TextFieldVariant.LUMO_SMALL);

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

                filterResets.put(fieldName, () -> {
                    criteria.operator = "Contains";
                    criteria.value = "";
                    applyOperatorUI.run(); // lepas readonly sisa operator Blank / Not blank
                    filterField.clear();
                });

                com.vaadin.flow.component.ComponentEventListener<com.vaadin.flow.component.ClickEvent<MenuItem>> listener = event -> {
                    if (event.getSource().getText() != null) {
                        criteria.operator = event.getSource().getText();
                        applyOperatorUI.run();
                        applyFilters();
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

                contextMenu.addItem(new com.vaadin.flow.component.html.Hr(), e -> {
                });
                contextMenu.addItem(col.isFrozen() ? "Unfreeze Column" : "Freeze Column", event -> {
                    boolean nextFrozen = !col.isFrozen();
                    col.setFrozen(nextFrozen);
                    event.getSource().setText(nextFrozen ? "Unfreeze Column" : "Freeze Column");
                    com.vaadin.flow.component.notification.Notification.show(
                            nextFrozen ? "Column frozen" : "Column unfrozen", 2000,
                            com.vaadin.flow.component.notification.Notification.Position.BOTTOM_END);
                });

                filterField.addValueChangeListener(e -> {
                    if (grid.getEditor().isOpen()) {
                        grid.getEditor().cancel();
                    }
                    criteria.value = e.getValue();
                    applyFilters();
                });

                filterRow.getCell(col).setComponent(filterField);
            }
        });

        // 3. Row Drag and Drop
        grid.setRowsDraggable(true);
        // Baris yang sedang diedit tidak ikut draggable, supaya drag di dalam input
        // editor menyeleksi teks, bukan memulai drag baris. Editor Vaadin me-refresh
        // baris itu saat dibuka/ditutup (field edited di-set lebih dulu), sehingga
        // filter ini dievaluasi ulang otomatis tanpa perlu toggle rowsDraggable.
        // Pakai perbandingan referensi: dua baris Map bisa sama isinya.
        grid.setDragFilter(row -> row != grid.getEditor().getItem());
        gridDragStartReg = grid.addDragStartListener(event -> {
            if (!event.getDraggedItems().isEmpty()) {
                draggedItem = event.getDraggedItems().get(0);
                grid.setDropMode(com.vaadin.flow.component.grid.dnd.GridDropMode.BETWEEN);
            }
        });

        gridDropReg = grid.addDropListener(event -> {
            Map<String, Object> targetItem = event.getDropTargetItem().orElse(null);
            if (targetItem != null && draggedItem != null && targetItem != draggedItem) {
                int indexDragged = findIndexByReference(items, draggedItem);
                int indexTarget = findIndexByReference(items, targetItem);

                if (indexDragged >= 0 && indexTarget >= 0) {
                    items.remove(indexDragged);
                    int newIndex = findIndexByReference(items, targetItem);
                    if (event.getDropLocation() == com.vaadin.flow.component.grid.dnd.GridDropLocation.BELOW) {
                        items.add(newIndex + 1, draggedItem);
                    } else {
                        items.add(newIndex, draggedItem);
                    }
                    grid.getDataProvider().refreshAll();
                    updateValue();
                }
            }
            draggedItem = null;
        });

        gridDragEndReg = grid.addDragEndListener(event -> {
            draggedItem = null;
            grid.setDropMode(null);
        });

        // 4. Column Reordering
        grid.setColumnReorderingAllowed(true);


        if (grid.getDataProvider() != null) {
            grid.getDataProvider().refreshAll();
        }
        List<String> subformUserOrder = dataService.getUserGridOrder(childFormDef.getFormCode(), "subformGrid");
        com.vaadinerp.components.StandardGridUtils.applySafeColumnOrder(grid, columnToFieldNameMap, subformUserOrder);
        
        gridColReorderReg = grid.addColumnReorderListener(event -> {
            List<Grid.Column<Map<String, Object>>> newOrder = event.getColumns();
            List<String> orderedFieldNames = new ArrayList<>();
            for (Grid.Column<Map<String, Object>> col : newOrder) {
                String fieldName = columnToFieldNameMap.get(col);
                if (fieldName != null) {
                    orderedFieldNames.add(fieldName);
                }
            }
            try {
                dataService.saveUserGridOrder(childFormDef.getFormCode(), "subformGrid", orderedFieldNames);
                Notification.show("Detail column order saved", 1500, Notification.Position.BOTTOM_END);
            } catch (Exception ex) {
                Notification.show("Failed to save column order: " + ex.getMessage(), 3000,
                        Notification.Position.MIDDLE);
            }
        });

        gridColResizeReg = grid.addColumnResizeListener(event -> {
            Grid.Column<Map<String, Object>> col = event.getResizedColumn();
            String fieldName = col != null ? columnToFieldNameMap.get(col) : null;
            String width = col != null ? col.getWidth() : null;
            if (fieldName == null || width == null || !width.matches("\\d+(\\.\\d+)?px")) {
                return;
            }
            savedWidths.put(fieldName, clampWidth((int) Math.round(Double.parseDouble(width.replace("px", "")))));
            List<String> tokens = new ArrayList<>();
            savedWidths.forEach((f, px) -> tokens.add(f + "=" + px));
            dataService.saveUserGridOrder(childFormDef.getFormCode(), WIDTH_GRID_ID, tokens);
        });

        applyColumnWidths();
    }

    private static int clampWidth(int px) {
        return Math.max(60, Math.min(1200, px));
    }

    private void loadSavedWidths() {
        savedWidths.clear();
        for (String token : dataService.getUserGridOrder(childFormDef.getFormCode(), WIDTH_GRID_ID)) {
            int eq = token.indexOf('=');
            if (eq < 1) {
                continue;
            }
            try {
                savedWidths.put(token.substring(0, eq), clampWidth(Integer.parseInt(token.substring(eq + 1).trim())));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /**
     * Prioritas: lebar tersimpan user (tetap, tidak ikut melebar) > kolom BANDBOX dihitung dari label
     * terpanjang (label x ~7px + ~100px untuk tombol X dan panah, 160-480px) > autoWidth bawaan.
     * ponytail: 7px per karakter hanya perkiraan; label di atas 480px tetap terpotong sampai user melebarkan.
     */
    private void applyColumnWidths() {
        for (Map.Entry<Grid.Column<Map<String, Object>>, String> e : columnToFieldNameMap.entrySet()) {
            Grid.Column<Map<String, Object>> col = e.getKey();
            String fieldName = e.getValue();
            Integer saved = savedWidths.get(fieldName);
            if (saved != null) {
                col.setAutoWidth(false).setWidth(saved + "px").setFlexGrow(0);
            } else if (bandboxColumns.contains(fieldName)) {
                java.util.function.Function<Map<String, Object>, String> getter = fieldNameToGetterMap.get(fieldName);
                int longest = 0;
                if (getter != null) {
                    for (Map<String, Object> row : items) {
                        longest = Math.max(longest, getter.apply(row).length());
                    }
                }
                col.setAutoWidth(false).setWidth(Math.max(160, Math.min(480, longest * 7 + 100)) + "px");
            }
        }
    }

    private Object convertToFieldValue(Object rawVal, Component comp) {
        if (rawVal == null) {
            if (comp instanceof TextField || comp instanceof com.vaadin.flow.component.textfield.TextArea) {
                return "";
            }
            if (comp instanceof com.vaadin.flow.component.checkbox.Checkbox) {
                return Boolean.FALSE;
            }
            return null;
        }
        if (comp instanceof com.vaadin.flow.component.checkbox.Checkbox) {
            if (rawVal instanceof Boolean) {
                return rawVal;
            }
            if (rawVal instanceof Number) {
                return ((Number) rawVal).intValue() != 0;
            }
            String str = rawVal.toString().trim().toLowerCase();
            return "true".equals(str) || "1".equals(str) || "t".equals(str) || "yes".equals(str) || "y".equals(str)
                    || "on".equals(str);
        }
        // ChosenBox (multi-select) butuh Set, tapi di database tersimpan sebagai teks "1, 2, 3"
        // (lihat DynamicDataService.sanitizeJdbcValue). Tanpa ini teksnya lolos mentah ke
        // setValue -> ClassCastException String ke Set saat baris dibuka. Pola sama dengan
        // GenericFormView untuk form utama.
        if (comp instanceof com.vaadin.flow.component.combobox.MultiSelectComboBox) {
            if (rawVal instanceof java.util.Set) {
                return rawVal;
            }
            if (rawVal instanceof java.util.Collection<?> col) {
                return new java.util.HashSet<>(col);
            }
            java.util.Set<String> set = new java.util.HashSet<>();
            for (String part : rawVal.toString().split(",")) {
                if (!part.trim().isEmpty()) {
                    set.add(part.trim());
                }
            }
            return set;
        }
        if (comp instanceof TextField || comp instanceof com.vaadin.flow.component.textfield.TextArea ||
                comp instanceof com.vaadin.flow.component.combobox.ComboBox ||
                comp instanceof com.vaadin.flow.component.select.Select ||
                comp instanceof com.vaadin.flow.component.listbox.ListBox ||
                comp instanceof com.vaadin.flow.component.radiobutton.RadioButtonGroup) {
            return rawVal.toString();
        }
        if (comp instanceof com.vaadin.flow.component.textfield.IntegerField
                || comp instanceof com.vaadinerp.components.FormattedIntegerField) {
            if (rawVal instanceof Number) {
                return ((Number) rawVal).intValue();
            }
            try {
                return Integer.parseInt(rawVal.toString());
            } catch (Exception e) {
                return null;
            }
        }
        if (comp instanceof com.vaadin.flow.component.textfield.BigDecimalField
                || comp instanceof com.vaadinerp.components.FormattedBigDecimalField) {
            if (rawVal instanceof java.math.BigDecimal) {
                return rawVal;
            }
            try {
                return new java.math.BigDecimal(rawVal.toString());
            } catch (Exception e) {
                return null;
            }
        }
        if (comp instanceof com.vaadin.flow.component.datepicker.DatePicker) {
            if (rawVal instanceof java.time.LocalDate) {
                return rawVal;
            }
            if (rawVal instanceof java.sql.Date) {
                return ((java.sql.Date) rawVal).toLocalDate();
            }
            if (rawVal instanceof java.util.Date) {
                return new java.sql.Date(((java.util.Date) rawVal).getTime()).toLocalDate();
            }
            try {
                return java.time.LocalDate.parse(rawVal.toString());
            } catch (Exception e) {
                return null;
            }
        }
        // JDBC mengembalikan java.sql.Timestamp/Time, sementara DateTimePicker butuh LocalDateTime
        // dan TimePicker butuh LocalTime. Tanpa konversi ini nilainya lolos mentah ke setValue
        // -> ClassCastException "Timestamp cannot be cast to LocalDateTime". Pola sama dengan
        // GenericFormView.convertToFieldValue untuk form utama.
        if (comp instanceof com.vaadin.flow.component.datetimepicker.DateTimePicker) {
            if (rawVal instanceof java.time.LocalDateTime) {
                return rawVal;
            }
            if (rawVal instanceof java.time.LocalDate ld) {
                return ld.atStartOfDay();
            }
            if (rawVal instanceof java.sql.Timestamp ts) {
                return ts.toLocalDateTime();
            }
            if (rawVal instanceof java.util.Date d) {
                return new java.sql.Timestamp(d.getTime()).toLocalDateTime();
            }
            try {
                return java.time.LocalDateTime.parse(rawVal.toString().replace(" ", "T"));
            } catch (Exception e) {
                try {
                    return java.time.LocalDate.parse(rawVal.toString()).atStartOfDay();
                } catch (Exception ex) {
                    return null;
                }
            }
        }
        if (comp instanceof com.vaadin.flow.component.timepicker.TimePicker) {
            if (rawVal instanceof java.time.LocalTime) {
                return rawVal;
            }
            if (rawVal instanceof java.sql.Time t) {
                return t.toLocalTime();
            }
            if (rawVal instanceof java.sql.Timestamp ts) {
                return ts.toLocalDateTime().toLocalTime();
            }
            try {
                return java.time.LocalTime.parse(rawVal.toString());
            } catch (Exception e) {
                return null;
            }
        }
        return rawVal;
    }

    public List<Map<String, Object>> getDeletedValues() {
        return new ArrayList<>(deletedItems);
    }

    public List<Map<String, Object>> getItems() {
        return new ArrayList<>(items);
    }

    public void setParentFieldValue(String parentFieldName, Object value) {
        setParentFieldValue(parentFieldName, null, value, false);
    }

    /**
     * @param oldValue   nilai header sebelum berubah (untuk tahu baris mana yang LOV-nya berganti).
     * @param fromClient true kalau nilai header diubah user; false kalau diisi program
     *                   (record dimuat, clear form). Hanya perubahan dari user yang
     *                   mengosongkan nilai baris karena LOV-nya berganti.
     */
    public void setParentFieldValue(String parentFieldName, Object oldValue, Object value, boolean fromClient) {
        if (childFormDef == null || parentFieldName == null)
            return;
        applyHeaderLovSwitches(parentFieldName, oldValue, value, fromClient);
        for (FieldMeta field : childFormDef.getFields()) {
            if (field.getFilters() != null) {
                for (com.vaadinerp.meta.FieldFilterMeta filter : field.getFilters()) {
                    if ("FIELD".equalsIgnoreCase(filter.getSourceType())) {
                        Component editorComp = editorComponents.get(field.getFieldName());
                        if (editorComp != null) {
                            String srcName = filter.getSourceName();
                            String lookupKey = srcName;
                            if (lookupKey != null
                                    && (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header."))) {
                                lookupKey = lookupKey.replaceAll("[\"']", "")
                                        .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                            } else if (lookupKey != null
                                    && (lookupKey.startsWith("detail.") || lookupKey.startsWith("\"detail."))) {
                                lookupKey = lookupKey.replaceAll("[\"']", "")
                                        .substring(lookupKey.indexOf("detail.") + "detail.".length()).trim();
                            }
                            boolean isMatch = parentFieldName.equalsIgnoreCase(srcName)
                                    || (lookupKey != null && parentFieldName.equalsIgnoreCase(lookupKey))
                                    || ("unique".equalsIgnoreCase(parentFieldName)
                                            && "isunique".equalsIgnoreCase(lookupKey))
                                    || ("isunique".equalsIgnoreCase(parentFieldName)
                                            && "unique".equalsIgnoreCase(lookupKey));

                            if (isMatch) {
                                FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                        filter.getFilterColumn(), value, filter.getLogicalOperator(),
                                        filter.getComparisonOperator());
                                applyFilterToSubformEditor(editorComp, condition);
                            } else if (lookupKey != null && editorComponents.get(lookupKey) == null
                                    && (srcName == null || editorComponents.get(srcName) == null)) {
                                Object fallbackVal = srcName;
                                boolean foundInSupplier = false;
                                if (headerRecordSupplier != null && headerRecordSupplier.get() != null) {
                                    Object hv = getCaseInsensitiveVal(headerRecordSupplier.get(), lookupKey);
                                    if (hv == null && ("unique".equalsIgnoreCase(lookupKey)
                                            || "isunique".equalsIgnoreCase(lookupKey))) {
                                        hv = getCaseInsensitiveVal(headerRecordSupplier.get(),
                                                "unique".equalsIgnoreCase(lookupKey) ? "isunique" : "unique");
                                    }
                                    if (hv != null) {
                                        fallbackVal = hv;
                                        foundInSupplier = true;
                                    }
                                }
                                // Sumber header.x yang kini kosong: kondisi ikut kosong, jangan tinggalkan nilai lama.
                                if (foundInSupplier || isRecordRef(srcName)) {
                                    FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                            filter.getFilterColumn(), foundInSupplier ? fallbackVal : null,
                                            filter.getLogicalOperator(), filter.getComparisonOperator());
                                    applyFilterToSubformEditor(editorComp, condition);
                                }
                            }
                        }
                    } else if ("STATIC".equalsIgnoreCase(filter.getSourceType())) {
                        Component editorComp = editorComponents.get(field.getFieldName());
                        if (editorComp != null) {
                            Object staticVal = filter.getSourceName();
                            String lookupKey = staticVal != null ? staticVal.toString() : "";
                            if (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header.")
                                    || lookupKey.startsWith("detail.") || lookupKey.startsWith("\"detail.")) {
                                if (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header.")) {
                                    lookupKey = lookupKey.replaceAll("[\"']", "")
                                            .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                                } else {
                                    lookupKey = lookupKey.replaceAll("[\"']", "")
                                            .substring(lookupKey.indexOf("detail.") + "detail.".length()).trim();
                                }
                                if (headerRecordSupplier != null && headerRecordSupplier.get() != null) {
                                    Object hv = getCaseInsensitiveVal(headerRecordSupplier.get(), lookupKey);
                                    if (hv == null && ("unique".equalsIgnoreCase(lookupKey)
                                            || "isunique".equalsIgnoreCase(lookupKey))) {
                                        hv = getCaseInsensitiveVal(headerRecordSupplier.get(),
                                                "unique".equalsIgnoreCase(lookupKey) ? "isunique" : "unique");
                                    }
                                    if (hv != null)
                                        staticVal = hv;
                                }
                            }
                            FilterCondition condition = new FilterCondition(String.valueOf(filter.getId()),
                                    filter.getFilterColumn(), staticVal, filter.getLogicalOperator(),
                                    filter.getComparisonOperator());
                            applyFilterToSubformEditor(editorComp, condition);
                        }
                    }
                }
            }
        }
    }

    /** Sumber filter berupa rujukan ke record (header.x / detail.x), bukan nilai tetap. */
    private static boolean isRecordRef(String src) {
        if (src == null)
            return false;
        String s = src.replace("\"", "").trim();
        return s.startsWith("header.") || s.startsWith("detail.");
    }

    private void applyFilterToSubformEditor(Component editorComp, FilterCondition condition) {
        if (editorComp == null)
            return;
        if (editorComp instanceof BandboxField) {
            ((BandboxField<?, ?>) editorComp).setFilterValue(condition);
        } else if (editorComp instanceof LovComboBox) {
            ((LovComboBox) editorComp).setFilterValue(condition);
        } else if (editorComp instanceof LovSelect) {
            ((LovSelect) editorComp).setFilterValue(condition);
        } else if (editorComp instanceof LovChosenBox) {
            ((LovChosenBox) editorComp).setFilterValue(condition);
        }
    }

    public void clearDeletedValues() {
        deletedItems.clear();
    }

    public boolean validateRows() {
        if (grid.getEditor().isOpen()) {
            boolean ok = grid.getEditor().getBinder().validate().isOk();
            if (!ok)
                return false;
        }
        if (childFormDef == null)
            return true;
        for (Map<String, Object> row : items) {
            for (FieldMeta field : childFormDef.getFields()) {
                if (field.isRequired()) {
                    Object val = getCaseInsensitiveVal(row, field.getFieldName());
                    if (val == null || val.toString().trim().isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Override
    protected List<Map<String, Object>> generateModelValue() {
        // On-save sync: jika Save to DB aktif dari metadata, sync lineno
        if (this.fieldMeta != null && this.fieldMeta.isSaveLineNoToDb()) {
            for (int i = 0; i < items.size(); i++) {
                putCaseInsensitiveVal(items.get(i), "lineno", i + 1);
            }
        }
        return new ArrayList<>(items);
    }

    /** Adds a frozen line number column at the first position */
    private void addLineNoColumn() {
        if (lineNoCol != null) return;
        java.util.function.Function<Map<String, Object>, String> lineNo = item -> {
            // Cocokkan berdasarkan identitas, bukan items.indexOf (equals membandingkan isi tiap Map baris:
            // puluhan ribu baris jadi lambat, dan dua baris yang isinya sama mendapat nomor yang sama).
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i) == item) {
                    return String.valueOf(i + 1);
                }
            }
            return "";
        };
        lineNoCol = grid.addColumn(lineNo::apply).setHeader("#")
          .setWidth("60px")
          .setFlexGrow(0)
          .setFrozen(false)
          .setSortable(false)
          .setResizable(false)
          .setKey("_lineNo");
        colGetterMap.put(lineNoCol, lineNo); // tanpa ini nomor baris terekspor kosong
        // Move to first position
        List<Grid.Column<Map<String, Object>>> allCols = new ArrayList<>(grid.getColumns());
        allCols.remove(lineNoCol);
        allCols.add(0, lineNoCol);
        grid.setColumnOrder(allCols);
        grid.getDataProvider().refreshAll();
    }



    /**
     * Memuat script ON_CHANGE milik child form. Konfigurasinya lewat Form Builder
     * child form (tombol ⚡ On-Change Script), sama seperti form biasa — bedanya di
     * sini scope-nya baris grid, bukan header.
     */
    private void loadRowChangeActions() {
        rowChangeActions.clear();
        if (dataService == null || childFormDef == null)
            return;
        for (com.vaadinerp.meta.FormActionMeta act : dataService.getFormActions(childFormDef.getFormCode(),
                "ON_CHANGE")) {
            // getFormActions ikut meloloskan action tanpa scope, jadi disaring ulang.
            if (!"ON_CHANGE".equalsIgnoreCase(act.getTargetScope()))
                continue;
            if (act.getTriggerField() == null || act.getTriggerField().trim().isEmpty())
                continue;
            if (act.getScriptContent() == null || act.getScriptContent().trim().isEmpty())
                continue;
            rowChangeActions.putIfAbsent(act.getTriggerField().trim().toLowerCase(), act);
        }
    }

    /**
     * Menjalankan script ON_CHANGE untuk baris yang sedang diedit. Binding-nya sama
     * dengan On-Add-Row Script: row, rowIndex, header, items, db.
     */
    private void runRowChangeScript(com.vaadinerp.meta.FormActionMeta act) {
        Map<String, Object> row = grid.getEditor().getItem();
        if (row == null)
            row = editingItem;
        runRowChangeScript(act, row);
    }

    /**
     * Putar ulang semua script ON_CHANGE untuk baris yang baru dibuka di editor.
     * Aturan status kolom (setElementReadonly/setElementEnabled) tidak bisa
     * dititipkan pada script sekali jalan, karena applyReadonlyMode menetapkan
     * ulang semua kolom setiap baris dibuka. Dijalankan dari openListener, jadi
     * selalu sesudah reset itu.
     */
    /** FieldMeta kolom child form; dipakai untuk menyiapkan variabel `self`. */
    public FieldMeta findChildField(String fieldName) {
        if (childFormDef == null || childFormDef.getFields() == null || fieldName == null) {
            return null;
        }
        String clean = fieldName.trim();
        // Script sering ditulis 'row.serialid' / 'detail.serialid' mengikuti gaya
        // setElementReadonly; tanpa ini hasilnya null tanpa penjelasan.
        if (clean.startsWith("row.") || clean.startsWith("detail.")) {
            clean = clean.substring(clean.indexOf('.') + 1);
        }
        for (FieldMeta field : childFormDef.getFields()) {
            if (field.getFieldName() != null && field.getFieldName().trim().equalsIgnoreCase(clean)) {
                return field;
            }
        }
        return null;
    }

    private void replayRowChangeScripts(Map<String, Object> row) {
        if (row == null || rowChangeActions.isEmpty())
            return;
        for (com.vaadinerp.meta.FormActionMeta act : rowChangeActions.values()) {
            runRowChangeScript(act, row);
        }
    }

    private void runRowChangeScript(com.vaadinerp.meta.FormActionMeta act, Map<String, Object> row) {
        if (dataService == null || dataService.getScriptExecutorService() == null)
            return;
        // Baris yang sudah dihapus tidak perlu diproses.
        int rowIndex = findIndexByReference(items, row);
        if (row == null || rowIndex < 0)
            return;
        Map<String, Object> headerData = headerRecordSupplier != null ? headerRecordSupplier.get() : null;
        try {
            // Script dieksekusi di dalam value-change listener; exception yang lolos akan
            // mematikan sesi Vaadin, jadi wajib ditahan di sini.
            dataService.getScriptExecutorService().executeScript(
                    "rowchg_" + (act.getId() != null ? act.getId() : act.getActionCode()) + "_"
                            + act.getScriptContent().hashCode(),
                    act.getScriptContent(), row, rowIndex + 1, headerData, items, this,
                    findChildField(act.getTriggerField()));
        } catch (Exception ex) {
            Notification.show(
                    "On-Change script [" + act.getActionCode() + "]: "
                            + (ex.getMessage() != null ? ex.getMessage() : ex.toString()),
                    5000, Notification.Position.MIDDLE);
            return;
        }
        refreshEditorFromRow(row);
    }

    /** Menyalin nilai baris (yang mungkin diubah script) balik ke editor & grid. */
    private void refreshEditorFromRow(Map<String, Object> row) {
        if (childFormDef == null || row == null)
            return;
        for (FieldMeta field : childFormDef.getFields()) {
            Component comp = editorComponents.get(field.getFieldName());
            if (!(comp instanceof HasValue))
                continue;
            @SuppressWarnings("unchecked")
            HasValue<?, Object> hasValue = (HasValue<?, Object>) comp;
            Object converted = convertToFieldValue(getCaseInsensitiveVal(row, field.getFieldName()), comp);
            Object current = hasValue.getValue();
            if (converted == null ? current != null : !converted.equals(current)) {
                hasValue.setValue(converted);
            }
        }
        evaluateRowFormulas(row);
        // Baris yang sedang dibuka di editor sengaja TIDAK di-refresh: refresh membuat
        // Vaadin merender ulang barisnya, dan status komponen yang baru dipasang script
        // (setElementReadonly / setElementEnabled) ikut hilang. Nilainya sudah terlihat
        // lewat setValue di atas, dan sel grid ikut diperbarui saat editor ditutup.
        // Penjaga yang sama dipakai setter binder di buildGridColumns().
        boolean editingThisRow = grid.getEditor().isOpen() && grid.getEditor().getItem() == row;
        if (!editingThisRow && grid.getDataProvider() instanceof ListDataProvider) {
            @SuppressWarnings("unchecked")
            ListDataProvider<Map<String, Object>> dp = (ListDataProvider<Map<String, Object>>) grid.getDataProvider();
            dp.refreshItem(row);
        }
        updateValue();
    }

    private void evaluateRowFormulas(Map<String, Object> row) {
        if (childFormDef == null)
            return;
        for (FieldMeta field : childFormDef.getFields()) {
            if (field.getFormula() != null && !field.getFormula().trim().isEmpty()) {
                try {
                    double calculated = FormulaEvaluator.evaluate(field.getFormula(), row);
                    row.put(field.getFieldName(), calculated);

                    Component editorComp = editorComponents.get(field.getFieldName());
                    if (editorComp instanceof com.vaadin.flow.component.HasValue) {
                        @SuppressWarnings("unchecked")
                        com.vaadin.flow.component.HasValue<?, Object> hasValue = (com.vaadin.flow.component.HasValue<?, Object>) editorComp;
                        Object converted = convertToFieldValue(calculated, editorComp);
                        if (converted != null && !converted.equals(hasValue.getValue())) {
                            hasValue.setValue(converted);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    private ListDataProvider<Map<String, Object>> createDataProvider() {
        return new ListDataProvider<Map<String, Object>>(items) {
            @Override
            public Object getId(Map<String, Object> item) {
                if (item == null) {
                    return 0;
                }
                return System.identityHashCode(item);
            }
        };
    }

    @Override
    protected void setPresentationValue(List<Map<String, Object>> newPresentationValue) {
        // Saat read-only, Flow menolak perubahan dari client (event change checkbox seleksi grid ikut
        // menjalar ke CustomField) dan memulihkan nilai lama. Isinya baris yang sama, jadi jangan bangun
        // ulang grid: data provider baru menghapus centang yang baru saja dibuat user.
        if (newPresentationValue != null && !items.isEmpty() && newPresentationValue.size() == items.size()) {
            boolean sameRows = true;
            for (int i = 0; i < items.size() && sameRows; i++) {
                sameRows = newPresentationValue.get(i) == items.get(i);
            }
            if (sameRows) {
                return;
            }
        }
        items.clear();
        deletedItems.clear();
        // Record lain dimuat: status pilihan script dari record sebelumnya tidak
        // berlaku lagi, biarkan default metadata yang menentukan.
        scriptReadonlyOverrides.clear();
        if (newPresentationValue != null) {
            for (Map<String, Object> row : newPresentationValue) {
                if (row != null) {
                    evaluateRowFormulas(row);
                    items.add(row);
                }
            }
        }
        primeLovLabels();
        applyColumnWidths();
        // allRowsVisible mematikan virtualisasi; ratusan baris butuh beberapa detik di browser.
        // Sampai 15 baris tinggi (~500px) kira-kira sama dengan tinggi isi-layar, jadi grid kecil tetap
        // ringkas dan lompatan tampilan di batasnya minimal; di atasnya scroll ada di dalam grid.
        grid.setAllRowsVisible(items.size() <= 15);
        grid.getElement().executeJs("requestAnimationFrame(() => this.__sfFit && this.__sfFit())");
        java.util.List<com.vaadin.flow.component.grid.GridSortOrder<Map<String, Object>>> currentSort = grid
                .getSortOrder();
        grid.setDataProvider(createDataProvider());
        if (currentSort != null && !currentSort.isEmpty()) {
            grid.sort(currentSort);
        }
        clearFilters();
    }

    /**
     * Ambil label semua kolom LOV sekaligus (satu query IN per kolom) lalu isi cache
     * label, sama seperti grid utama di fetchGridDataPaged. Tanpa ini tiap baris
     * dengan ID berbeda memicu fetchLovRecord sendiri-sendiri (3 query per baris).
     */
    private void primeLovLabels() {
        if (dataService == null || childFormDef == null || childFormDef.getFields() == null || items.isEmpty())
            return;
        for (FieldMeta field : childFormDef.getFields()) {
            if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType()))
                continue;
            // Dikelompokkan per LOV: dengan LOV Switch tiap baris bisa memakai LOV berbeda,
            // tetap satu query per LOV.
            Map<String, java.util.Set<Object>> idsByLov = new HashMap<>();
            for (Map<String, Object> row : items) {
                String lovCode = lovCodeFor(field, row);
                if (lovCode == null || lovCode.isBlank())
                    continue;
                java.util.Set<Object> ids = idsByLov.computeIfAbsent(lovCode.trim(), k -> new java.util.HashSet<>());
                Object val = getCaseInsensitiveVal(row, field.getFieldName());
                if (val == null)
                    continue;
                String s = val.toString().trim();
                if (s.isEmpty())
                    continue;
                if (s.contains(",")) {
                    for (String part : s.split(",")) {
                        if (!part.trim().isEmpty())
                            ids.add(part.trim());
                    }
                } else {
                    ids.add(val);
                }
            }
            idsByLov.forEach((lov, ids) -> {
                if (!ids.isEmpty()) {
                    ComponentFactory.primeLovLabelCache(lov, dataService.fetchLovLabelsBatch(lov, ids));
                }
            });
        }
    }

    @Override
    protected void onAttach(com.vaadin.flow.component.AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        syncReadOnlyState();
    }

    // setReadOnly bisa dipanggil setelah attach (mis. role tanpa hak Edit Detail),
    // jadi tombol dan editor harus disinkronkan di sini juga, bukan hanya di onAttach.
    // Bukan super.setReadOnly(): CustomField hanya mewarisi default method HasValueAndElement,
    // dan compiler Eclipse menolak super-call ke default method interface. Isinya sama persis.
    @Override
    public void setReadOnly(boolean readOnly) {
        getElement().setProperty("readonly", readOnly);
        syncReadOnlyState();
    }

    private void syncReadOnlyState() {
        boolean readOnly = isReadOnly();
        btnAdd.setEnabled(!readOnly);
        btnDelete.setEnabled(!readOnly);
        if (readOnly && grid.getEditor().isOpen()) {
            grid.getEditor().cancel();
        }
    }

    private void applyTargetMapping(Map<String, Object> destRow, Map<String, Object> srcRecord, String targetMapping) {
        if (targetMapping == null || targetMapping.trim().isEmpty())
            return;
        String clean = targetMapping.trim();
        if (clean.startsWith("{") && clean.endsWith("}")) {
            clean = clean.substring(1, clean.length() - 1).trim();
        }
        String[] pairs = FormulaEvaluator.splitTopLevelComma(clean);
        for (String pair : pairs) {
            String[] kv = pair.split(":", 2);
            if (kv.length < 2)
                kv = pair.split("=", 2);
            if (kv.length == 2) {
                String destCol = kv[0].replaceAll("[\"']", "").trim();
                String srcCol = kv[1].replaceAll("[\"']", "").trim();
                if (srcCol.toLowerCase().startsWith("source.")) {
                    srcCol = srcCol.substring(7);
                }
                if (destCol.toLowerCase().startsWith("detail.")) {
                    destCol = destCol.substring(7);
                }

                boolean isHeaderTarget = false;
                if (destCol.toLowerCase().startsWith("header.")) {
                    destCol = destCol.substring(7);
                    isHeaderTarget = true;
                }

                Object val = null;
                if (srcRecord != null && !srcCol.toLowerCase().contains("coalesce(")
                        && !srcCol.toLowerCase().contains("ifnull(") && !srcCol.contains("+") && !srcCol.contains("*")
                        && !srcCol.contains("/")) {
                    val = getCaseInsensitiveVal(srcRecord, srcCol);
                }
                if (val == null && srcCol != null && !srcCol.isBlank()) {
                    if (srcCol.toLowerCase().contains("coalesce(") || srcCol.toLowerCase().contains("ifnull(")
                            || ((srcCol.contains("+") || srcCol.contains("*") || srcCol.contains("/")
                                    || (srcCol.contains("-") && !srcCol.startsWith("-")))
                                    && srcCol.matches(".*[a-zA-Z\\(\\)].*"))) {
                        val = FormulaEvaluator.evaluateTargetExpression(srcCol, srcRecord, destRow);
                    } else if ((srcCol.startsWith("'") && srcCol.endsWith("'"))
                            || (srcCol.startsWith("\"") && srcCol.endsWith("\""))) {
                        if (srcCol.length() >= 2)
                            val = srcCol.substring(1, srcCol.length() - 1);
                    } else if ("true".equalsIgnoreCase(srcCol) || "false".equalsIgnoreCase(srcCol)) {
                        val = Boolean.parseBoolean(srcCol);
                    } else if ("null".equalsIgnoreCase(srcCol)) {
                        val = null;
                    } else {
                        try {
                            if (srcCol.contains(".")) {
                                val = new java.math.BigDecimal(srcCol);
                            } else {
                                val = Integer.parseInt(srcCol);
                            }
                        } catch (Exception e) {
                            try {
                                val = Long.parseLong(srcCol);
                            } catch (Exception e2) {
                                // Bukan angka literal, biarkan val null
                            }
                        }
                    }
                }

                if (isHeaderTarget) {
                    if (updateParentFieldValueCallback != null) {
                        updateParentFieldValueCallback.accept(destCol, val);
                    }
                    if (headerRecordSupplier != null && headerRecordSupplier.get() != null) {
                        putCaseInsensitiveVal(headerRecordSupplier.get(), destCol, val);
                    }
                } else {
                    putCaseInsensitiveVal(destRow, destCol, val);
                }
            }
        }
    }

    private int getMaxLineNoFromItems(List<Map<String, Object>> list) {
        if (list == null || list.isEmpty())
            return 0;
        int max = 0;
        for (Map<String, Object> row : list) {
            if (row != null) {
                Object val = getCaseInsensitiveVal(row, "lineno");
                if (val == null)
                    val = getCaseInsensitiveVal(row, "seq");
                if (val == null)
                    val = getCaseInsensitiveVal(row, "no");
                if (val instanceof Number) {
                    if (((Number) val).intValue() > max)
                        max = ((Number) val).intValue();
                } else if (val != null) {
                    try {
                        int v = Integer.parseInt(val.toString());
                        if (v > max)
                            max = v;
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return max;
    }

    private void putCaseInsensitiveVal(Map<String, Object> map, String key, Object value) {
        if (map == null || key == null)
            return;
        for (String k : map.keySet()) {
            if (k != null && k.equalsIgnoreCase(key)) {
                map.put(k, value);
                return;
            }
        }
        String cleanKey = key.replaceAll("[_\\s-]+", "");
        for (String k : map.keySet()) {
            if (k != null && k.replaceAll("[_\\s-]+", "").equalsIgnoreCase(cleanKey)) {
                map.put(k, value);
                return;
            }
        }
        map.put(key, value);
    }

    private Object getCaseInsensitiveVal(Map<String, Object> map, String key) {
        if (map == null || key == null)
            return null;
        if (map.containsKey(key))
            return map.get(key);
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key))
                return e.getValue();
        }
        String cleanKey = key.replaceAll("[_\\s-]+", "");
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey() != null && e.getKey().replaceAll("[_\\s-]+", "").equalsIgnoreCase(cleanKey))
                return e.getValue();
        }
        return null;
    }
}
