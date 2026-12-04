package com.vaadinerp.views;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;

import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.Route;
import com.vaadinerp.components.ComponentFactory;
import com.vaadinerp.components.LovComboBox;
import com.vaadinerp.components.LovSelect;
import com.vaadinerp.components.BandboxField;
import com.vaadinerp.components.SubformGridField;
import com.vaadinerp.meta.FieldMeta;
import com.vaadinerp.meta.FormMeta;
import com.vaadinerp.meta.FormMetaRepository;
import com.vaadinerp.meta.FieldFilterMeta;

import com.vaadinerp.service.DynamicDataService;
import com.vaadinerp.util.FormulaEvaluator;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.grid.dnd.GridDropLocation;
import com.vaadin.flow.component.grid.dnd.GridDropMode;

import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.icon.Icon;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Route("generic")
public class GenericFormView extends VerticalLayout implements HasUrlParameter<String> {

    private final FormMetaRepository formMetaRepository;
    private final DynamicDataService dynamicDataService;
    private com.vaadinerp.security.service.SessionSecurityService securityService;
    private Binder<Map<String, Object>> formBinder;

    private VerticalLayout formLayout;
    private Grid<Map<String, Object>> grid;
    private HorizontalLayout toolbar;
    private final HorizontalLayout extraActionsContainer = new HorizontalLayout();
    private HorizontalLayout gridToolbar;
    private H3 title;
    /** True saat record dibuka lewat tombol View (semua field readonly). */
    private boolean viewMode = false;
    /** Penanda mode entri (New/Edit/View) di ujung kanan toolbar. */
    private final com.vaadin.flow.component.html.Span modeBadge = new com.vaadin.flow.component.html.Span();

    private TabSheet tabSheet;
    private Tab historisTab;
    private Tab transaksiTab;
    private VerticalLayout historisLayout;
    private VerticalLayout transaksiLayout;

    @SuppressWarnings("unused")
    private Runnable closeHandler;

    public void setCloseHandler(Runnable closeHandler) {
        this.closeHandler = closeHandler;
    }

    /**
     * Menyembunyikan judul H3 di dalam view.
     * Dipanggil ketika view di-embed di dalam tab portal yang sudah menampilkan
     * judul.
     */
    public void hideTitle() {
        title.setVisible(false);
    }

    /**
     * Menyembunyikan tab Historis dan langsung mengarahkan tampilan ke tab
     * Transaksi.
     */
    public void hideHistorisTab() {
        if (historisTab != null) {
            historisTab.setVisible(false);
        }
        if (tabSheet != null && transaksiTab != null) {
            tabSheet.setSelectedTab(transaksiTab);
        }
    }

    public void refreshBinderBean(Map<String, Object> updatedBean) {
        if (formBinder != null && updatedBean != null) {
            formBinder.readBean(updatedBean);
        }
    }

    public void setComponentEnabled(String fieldName, boolean enabled) {
        String name = fieldName;
        if (name != null && name.startsWith("header.")) {
            name = name.substring(7);
        }
        Component comp = formComponents != null ? formComponents.get(name) : null;
        if (comp != null) {
            // Field yang "dimatikan" tetap harus terbaca. Vaadin sengaja merender
            // komponen disabled dengan kontras rendah -- tidak layak untuk
            // menampilkan informasi -- jadi pakai readonly, yang mengunci tanpa
            // memudarkan. Komponen yang bukan field tetap jatuh ke setEnabled di
            // cabang terakhir setComponentReadOnly.
            com.vaadinerp.components.ComponentFactory.setComponentReadOnly(comp, !enabled);
        }
    }

    public void setComponentReadOnly(String fieldName, boolean readOnly) {
        String name = fieldName;
        if (name != null && name.startsWith("header.")) {
            name = name.substring(7);
        }
        Component comp = formComponents != null ? formComponents.get(name) : null;
        if (comp != null) {
            com.vaadinerp.components.ComponentFactory.setComponentReadOnly(comp, readOnly);
        }
    }

    public void setComponentVisible(String fieldName, boolean visible) {
        String name = fieldName;
        if (name != null && name.startsWith("header.")) {
            name = name.substring(7);
        }
        Component comp = formComponents != null ? formComponents.get(name) : null;
        if (comp != null) {
            if (enableUniversalWrapperHiding && comp.getParent().isPresent()) {
                Component parent = comp.getParent().get();
                // Jika komponen adalah Checkbox, pembungkus utamanya (cbWrapper) berada 2
                // tingkat ke atas
                if (comp instanceof com.vaadin.flow.component.checkbox.Checkbox && parent.getParent().isPresent()) {
                    if (visible) {
                        parent.getParent().get().getStyle().remove("visibility");
                    } else {
                        parent.getParent().get().getStyle().set("visibility", "hidden");
                    }
                } else {
                    if (visible) {
                        parent.getStyle().remove("visibility");
                    } else {
                        parent.getStyle().set("visibility", "hidden");
                    }
                }
            } else {
                if (visible) {
                    comp.getStyle().remove("visibility");
                } else {
                    comp.getStyle().set("visibility", "hidden");
                }
            }
        }
    }

    public void setFieldValue(String fieldName, Object value) {
        String name = fieldName;
        if (name != null && name.startsWith("header.")) {
            name = name.substring(7);
        }
        Component comp = formComponents != null ? formComponents.get(name) : null;
        if (comp != null && comp instanceof com.vaadin.flow.component.HasValue) {
            @SuppressWarnings("unchecked")
            com.vaadin.flow.component.HasValue<?, Object> hasValue = (com.vaadin.flow.component.HasValue<?, Object>) comp;
            Object converted = convertToFieldValue(value, comp);
            try {
                if (converted != null && !converted.equals(hasValue.getValue())
                        || (converted == null && hasValue.getValue() != null)) {
                    hasValue.setValue(converted);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private java.util.List<Map<String, Object>> gridItems = new java.util.ArrayList<>();
    private java.util.List<Map<String, Object>> allGridItems = new java.util.ArrayList<>();

    public static class FilterCriteria {
        public String operator = "Contains";
        public String value = "";
    }

    private java.util.Map<String, FilterCriteria> filterValues = new java.util.HashMap<>();

    /** Saringan dari link/menu (FILTER_*); tetap berlaku setelah Clear Filter. */
    private java.util.Map<String, FilterCriteria> linkFilters = new java.util.HashMap<>();
    /** Kolom -> aksi mengosongkan kotak filternya, diisi saat baris filter dibangun. */
    private final java.util.Map<String, Runnable> filterResets = new java.util.LinkedHashMap<>();

    /** Kolom terkunci dari parameter awal _FIXED_<kolom>=<nilai> (lihat FixedParams). */
    private Map<String, String> fixedValues = new java.util.LinkedHashMap<>();

    /** filterValues ditimpa kolom terkunci; dipakai untuk SEMUA query grid. Tanpa kolom terkunci = filterValues. */
    private java.util.Map<String, FilterCriteria> effectiveFilters() {
        return FixedParams.overlay(filterValues, fixedValues);
    }
    private Map<String, Object> draggedItem;
    private Map<String, Object> currentlyOpenDetailItem = null;
    private com.vaadinerp.components.PaginationBar paginationBar;
    private String currentSortField;
    private String currentSortDir;

    // Peta untuk menyimpan referensi komponen form untuk update lintas-field
    private Map<String, Component> formComponents = new HashMap<>();

    // Action ON_CHANGE per field pemicu (lowercase), dimuat sekali per form
    private Map<String, List<com.vaadinerp.meta.FormActionMeta>> onChangeActions = new HashMap<>();

    private Button btnNew;
    private Button btnEdit;
    private Button btnView;
    private Button btnDelete;
    private Button btnSave;
    private Button btnCancel;
    private Button btnPrint;
    /** Panah di samping Print: menu "Export to Excel" (hanya report Jasper). */
    private Button btnPrintMore;
    private final HorizontalLayout printGroup = new HorizontalLayout();
    /** Format yang sedang dicetak: PDF (tombol Print) atau XLSX (menu panah). Dibaca launchPrint. */
    private String printFormat = "PDF";
    /** Bar loading tema + penjaga: report cetak yang sama tidak dijalankan dua kali bersamaan. */
    private final com.vaadinerp.components.RunIndicator printIndicator = new com.vaadinerp.components.RunIndicator();
    private Button btnRefresh;
    private Button btnDebug;
    private com.vaadinerp.components.StandardActionToolbar.MenuAccessAuthority auth;

    // ====== TAMBAHAN UNTUK COLUMN REORDERING ======
    // Mapping dari Grid.Column -> nama field, dipakai saat event reorder terjadi
    // untuk menerjemahkan urutan Column kembali ke nama field metadata.
    private Map<Grid.Column<Map<String, Object>>, String> columnToFieldNameMap = new HashMap<>();
    private String currentFormCode;
    // Kode menu yang diklik (alias bisa beda dari form code); otoritas diambil dari sini
    private String authorityMenuCode;

    public void setAuthorityMenuCode(String menuCode) {
        this.authorityMenuCode = menuCode;
    }
    private FormMeta currentFormDef;

    private final Map<String, String> fieldNameToLovCodeMap = new HashMap<>();

    // === TOGGLE PENGAMAN HIDE/SHOW ===
    // Ubah menjadi false jika Anda ingin mengembalikan perilaku lama (hanya hide
    // input-nya saja)
    private boolean enableUniversalWrapperHiding = true;

    // Flag to prevent cascading filter listeners from clearing child LOV values
    // during data loading
    private boolean isLoadingExistingData = false;

    // Registrations for listener deduplication
    private com.vaadin.flow.shared.Registration gridDoubleClickReg;
    private com.vaadin.flow.shared.Registration gridDragStartReg;
    private com.vaadin.flow.shared.Registration gridDropReg;
    private com.vaadin.flow.shared.Registration gridDragEndReg;
    private com.vaadin.flow.shared.Registration gridColReorderReg;
    private com.vaadin.flow.shared.Registration gridColResizeReg;
    private com.vaadin.flow.shared.Registration gridSelectAllReg;
    private com.vaadin.flow.shared.Registration gridSortReg;
    private FormMeta detailsRendererFormDef;

    // Lebar kolom grid utama per user (app_user_grid_preferences, grid_id ini): token "field=px".
    private static final String GRID_WIDTHS_ID = "mainGridWidths";
    private final Map<String, Integer> savedColWidths = new HashMap<>();

    private String getLovDisplayLabel(String lovCode, String val) {
        if (val == null || val.trim().isEmpty() || lovCode == null || lovCode.trim().isEmpty())
            return val != null ? val : "";

        com.vaadinerp.meta.FieldMeta dummyMeta = new com.vaadinerp.meta.FieldMeta();
        dummyMeta.setLovCode(lovCode);

        return com.vaadinerp.components.ComponentFactory.formatFieldValueWithLov(dummyMeta, val, dynamicDataService);
    }

    private boolean isEvaluatingFormulas = false;
    private final java.util.Map<Grid.Column<Map<String, Object>>, java.util.function.Function<Map<String, Object>, String>> colGetterMap = new java.util.concurrent.ConcurrentHashMap<>();

    public GenericFormView(FormMetaRepository formMetaRepository, DynamicDataService dynamicDataService) {
        this(formMetaRepository, dynamicDataService, null);
    }

    public GenericFormView(FormMetaRepository formMetaRepository, DynamicDataService dynamicDataService,
            com.vaadinerp.security.service.SessionSecurityService securityService) {
        this.formMetaRepository = formMetaRepository;
        this.dynamicDataService = dynamicDataService;
        this.securityService = securityService;
        setSizeFull();
        setPadding(false);
        setSpacing(false);
        getStyle().set("gap", "4px");

        title = new H3("Loading...");
        title.getStyle().set("margin", "0").set("padding", "0");
        toolbar = new HorizontalLayout();
        toolbar.addClassName("form-toolbar");
        toolbar.setWidthFull();
        toolbar.setSpacing(false);

        formLayout = new VerticalLayout();
        formLayout.setWidthFull();
        formLayout.setPadding(false);
        formLayout.setSpacing(false);
        formLayout.getStyle().set("gap", "6px");

        gridToolbar = new HorizontalLayout();

        grid = new Grid<>();
        grid.setSizeFull();
        grid.setMinHeight("300px");
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        com.vaadinerp.components.StandardGridUtils.enableRowClickSelection(grid);
        grid.setPageSize(75);
        com.vaadinerp.components.StandardGridUtils.enableCellClipboardCopy(grid);

        // Setup TabSheet layouts
        historisLayout = new VerticalLayout();
        historisLayout.setSizeFull();
        historisLayout.setPadding(false);
        historisLayout.setSpacing(false);
        historisLayout.getStyle().set("gap", "4px");
        paginationBar = new com.vaadinerp.components.PaginationBar(e -> applyFilters());
        historisLayout.add(gridToolbar, grid, paginationBar);
        historisLayout.expand(grid);

        transaksiLayout = new VerticalLayout();
        transaksiLayout.setSizeFull();
        transaksiLayout.setPadding(false);
        transaksiLayout.setSpacing(false);
        transaksiLayout.getStyle().set("gap", "6px");
        transaksiLayout.getStyle().set("overflow-y", "auto");
        transaksiLayout.add(formLayout);

        tabSheet = new TabSheet();
        tabSheet.setSizeFull();
        historisTab = tabSheet.add("Header", historisLayout);
        transaksiTab = tabSheet.add("Detail", transaksiLayout);

        tabSheet.addSelectedChangeListener(event -> {
            if (currentFormDef != null) {
                if (event.getSelectedTab() == historisTab) {
                    refreshGridData(currentFormDef);
                    resetToolbarButtonsToInitialState();
                }
                refreshMode();
            }
        });

        add(title, toolbar, tabSheet);
        expand(tabSheet);
    }

    @Override
    public void setParameter(BeforeEvent event, String formCode) {
        FormMeta formDef = formMetaRepository.findById(formCode).orElse(null);
        if (formDef == null) {
            title.setText("Form " + formCode + " not found!");
            return;
        }

        this.currentFormCode = formCode;
        this.currentFormDef = formDef;

        // Cek otoritas SEBELUM membangun form/grid: tanpa hak layar, tidak ada komponen maupun data yang dibuat
        // (sebelumnya cek ada di buildToolbar dan hanya keluar dari toolbar; grid tetap terisi data).
        if (securityService != null) {
            auth = securityService.getAuthorityForMenu(authorityMenuCode != null ? authorityMenuCode : formCode);
        }
        if (auth != null && !auth.canAccessScreen) {
            title.setText(formDef.getFormTitle() != null ? formDef.getFormTitle() : formCode);
            com.vaadin.flow.component.html.Span noAccess = new com.vaadin.flow.component.html.Span(
                    "Access denied. You do not have permission to view this screen.");
            noAccess.getStyle().set("color", "var(--lumo-error-color)");
            add(noAccess);
            return;
        }

        formBinder = new Binder<>();
        formBinder.setBean(new HashMap<>());
        formBinder.addValueChangeListener(e -> evaluateFormulas());

        title.setText(formDef.getFormTitle() != null ? formDef.getFormTitle() : "Form: " + formCode);

        buildToolbar(formDef);
        buildForm(formDef, event != null ? event.getLocation().getQueryParameters() : null);
        buildInlineEditingGrid(formDef);
        // ON_LOAD_NEW sengaja TIDAK dipanggil di sini. Saat form dibuka, tab aktif
        // adalah daftar (historisTab), bukan tab entri — user harus menekan New atau
        // Edit dulu. Memanggilnya di sini membuat script jalan dua kali dan tidak bisa
        // dibedakan dari penekanan tombol New.
    }

    private void buildToolbar(FormMeta formDef) {
        toolbar.removeAll();
        toolbar.getStyle()
                .set("background-color", "#f3f4f6")
                .set("border", "1px solid #e5e7eb")
                .set("border-radius", "6px")
                .set("padding", "2px 12px")
                .set("align-items", "center")
                .set("gap", "15px");

        // 1. TAMBAH BUTTON
        btnNew = new com.vaadinerp.components.SafeButton("Add");
        Icon iconNew = VaadinIcon.PLUS_CIRCLE.create();
        iconNew.getStyle().set("color", "#22c55e").set("font-size", "1.2rem");
        btnNew.setIcon(iconNew);
        btnNew.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnNew.getStyle().set("font-weight", "500").set("color", "#374151");
        btnNew.addClickListener(e -> {
            viewMode = false;
            formBinder.setBean(new HashMap<>());
            clearAllComponents();
            setAllFieldsReadOnly(false); // Reset forced read-only
            updateFieldsReadonlyStatus(true);
            if (auth != null) {
                btnSave.setVisible(auth.canAdd);
                btnCancel.setVisible(auth.canAdd || auth.canEdit);
                btnEdit.setVisible(auth.canEdit);
            }
            tabSheet.setSelectedTab(transaksiTab);
            refreshMode();
            executeOnLoadActions("ON_LOAD_NEW");
            applyFixedValuesToForm();
        });

        // 1.5. EDIT BUTTON
        btnEdit = new com.vaadinerp.components.SafeButton("Edit");
        Icon iconEdit = VaadinIcon.EDIT.create();
        iconEdit.getStyle().set("color", "#3b82f6").set("font-size", "1.2rem");
        btnEdit.setIcon(iconEdit);
        btnEdit.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnEdit.getStyle().set("font-weight", "500").set("color", "#374151");
        btnEdit.addClickListener(e -> {
            if (tabSheet.getSelectedTab() == historisTab) {
                java.util.Set<Map<String, Object>> selectedItems = grid.getSelectedItems();
                if (selectedItems == null || selectedItems.isEmpty()) {
                    Notification.show("Please select data from the History tab to edit!", 3000,
                            Notification.Position.MIDDLE);
                    return;
                }
                loadAndEditData(selectedItems.iterator().next());
            } else {
                Notification.show("Please select a record on the History tab first.", 3000,
                        Notification.Position.MIDDLE);
                tabSheet.setSelectedTab(historisTab);
            }
        });

        // 1.6. VIEW BUTTON
        btnView = new com.vaadinerp.components.SafeButton("View");
        Icon iconView = VaadinIcon.SEARCH.create();
        iconView.getStyle().set("color", "#10b981").set("font-size", "1.2rem");
        btnView.setIcon(iconView);
        btnView.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnView.getStyle().set("font-weight", "500").set("color", "#374151");
        btnView.addClickListener(e -> {
            if (tabSheet.getSelectedTab() == historisTab) {
                java.util.Set<Map<String, Object>> selectedItems = grid.getSelectedItems();
                if (selectedItems == null || selectedItems.isEmpty()) {
                    Notification.show("Please select data from the History tab to view!", 3000,
                            Notification.Position.MIDDLE);
                    return;
                }
                loadAndViewData(selectedItems.iterator().next());
            } else {
                Notification.show("Please select a record on the History tab first.", 3000,
                        Notification.Position.MIDDLE);
                tabSheet.setSelectedTab(historisTab);
            }
        });

        // 2. HAPUS BUTTON
        btnDelete = new com.vaadinerp.components.SafeButton("Delete");
        Icon iconDelete = VaadinIcon.CLOSE_CIRCLE.create();
        iconDelete.getStyle().set("color", "#ef4444").set("font-size", "1.2rem");
        btnDelete.setIcon(iconDelete);
        btnDelete.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnDelete.getStyle().set("font-weight", "500").set("color", "#374151");
        btnDelete.addClickListener(e -> {
            if (tabSheet.getSelectedTab() == historisTab) {
                java.util.Set<Map<String, Object>> selectedItems = grid.getSelectedItems();
                if (selectedItems != null && !selectedItems.isEmpty()) {
                    showConfirmDialog("Confirm Delete",
                            "Are you sure you want to delete " + selectedItems.size() + " data that was selected?",
                            () -> {
                                toolbar.setEnabled(false);
                                try {
                                    for (Map<String, Object> selected : selectedItems) {
                                        dynamicDataService.deleteData(formDef, selected);
                                    }
                                    Notification.show("Data deleted successfully!", 3000,
                                            Notification.Position.TOP_CENTER);
                                    refreshGridData(formDef);
                                    grid.deselectAll();
                                } catch (Exception ex) {
                                    Notification.show("Failed to delete: " + ex.getMessage(), 5000,
                                            Notification.Position.MIDDLE);
                                } finally {
                                    toolbar.setEnabled(true);
                                }
                            });
                } else {
                    Notification.show("Please select a row from the grid first to delete.", 3000,
                            Notification.Position.MIDDLE);
                }
            } else {
                Map<String, Object> bean = formBinder.getBean();
                String pk = formDef.getPrimaryKey() != null ? formDef.getPrimaryKey() : "id";
                if (bean != null && bean.containsKey(pk) && bean.get(pk) != null
                        && !bean.get(pk).toString().trim().isEmpty()) {
                    showConfirmDialog("Confirm Delete", "Are you sure you want to delete this transaction data?",
                            () -> {
                                toolbar.setEnabled(false);
                                try {
                                    dynamicDataService.deleteData(formDef, bean);
                                    Notification.show("Data successfully deleted!", 3000,
                                            Notification.Position.TOP_CENTER);
                                    formBinder.setBean(new HashMap<>());
                                    clearAllComponents();
                                    refreshGridData(formDef);
                                    tabSheet.setSelectedTab(historisTab);
                                } catch (Exception ex) {
                                    Notification.show("Failed to delete: " + ex.getMessage(), 5000,
                                            Notification.Position.MIDDLE);
                                } finally {
                                    toolbar.setEnabled(true);
                                }
                            });
                } else {
                    Notification.show("No stored data has been selected for deletion.", 3000,
                            Notification.Position.MIDDLE);
                }
            }
        });

        // 3. SIMPAN BUTTON
        btnSave = new com.vaadinerp.components.SafeButton("Save");
        Icon iconSave = VaadinIcon.DOWNLOAD.create(); // matches floppy disk design
        iconSave.getStyle().set("color", "#3b82f6").set("font-size", "1.2rem");
        btnSave.setIcon(iconSave);
        btnSave.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnSave.getStyle().set("font-weight", "600").set("color", "#3b82f6");
        btnSave.setDisableOnClick(true);
        btnSave.addClickListener(e -> {
            toolbar.setEnabled(false);
            // true setelah commit: error sesudahnya BUKAN gagal simpan (lihat catch di bawah).
            final boolean[] committed = { false };
            try {
                // Save hanya bermakna di tab entri. Di tab daftar form masih kosong (belum Add/Edit): memprosesnya
                // memunculkan error "field wajib" palsu, dan form tanpa field wajib bisa menyimpan baris kosong.
                if (tabSheet.getSelectedTab() != transaksiTab) {
                    Notification.show("⚠️ Press Add, or select a record and press Edit, before saving.", 4000,
                            Notification.Position.MIDDLE)
                            .addThemeVariants(com.vaadin.flow.component.notification.NotificationVariant.LUMO_ERROR);
                    return;
                }
                boolean binderOk = formBinder.validate().isOk();
                boolean requiredOk = true;

                // Programmatic double-check for all required fields
                boolean rulesOk = true;
                for (FieldMeta field : formDef.getFields()) {
                    Component comp = formComponents.get(field.getFieldName());
                    if (comp != null && !com.vaadinerp.components.ComponentFactory.validateFieldRule(field, comp)) {
                        rulesOk = false;
                    }
                    if (field.isRequired() && !"CHECKBOX".equalsIgnoreCase(field.getComponentType())) {
                        if (comp instanceof com.vaadin.flow.component.HasValue) {
                            Object val = ((com.vaadin.flow.component.HasValue<?, ?>) comp).getValue();
                            if (val == null || val.toString().trim().isEmpty()) {
                                requiredOk = false;
                                if (comp instanceof com.vaadin.flow.component.HasValidation) {
                                    ((com.vaadin.flow.component.HasValidation) comp).setInvalid(true);
                                    ((com.vaadin.flow.component.HasValidation) comp)
                                            .setErrorMessage(field.getFieldLabel() + " is required");
                                }
                            }
                        }
                    }
                }

                // Subform validation check
                boolean subformsOk = true;
                for (FieldMeta field : formDef.getFields()) {
                    if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType())) {
                        Component comp = formComponents.get(field.getFieldName());
                        if (comp instanceof SubformGridField) {
                            SubformGridField subformField = (SubformGridField) comp;
                            if (!subformField.validateRows()) {
                                subformsOk = false;
                                break;
                            }
                        }
                    }
                }

                if (binderOk && requiredOk && rulesOk && subformsOk) {
                    Map<String, Object> parentData = formBinder.getBean();
                    // Inject active and deleted records into the parent data map before saving
                    for (FieldMeta field : formDef.getFields()) {
                        if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType())) {
                            Component comp = formComponents.get(field.getFieldName());
                            if (comp instanceof SubformGridField) {
                                SubformGridField subformField = (SubformGridField) comp;
                                parentData.put(field.getFieldName(), subformField.getItems());
                                parentData.put(field.getFieldName() + "_deleted", subformField.getDeletedValues());
                            }
                        }
                    }

                    // Mode simpan dihitung SEBELUM saveData (sesudahnya id sudah terisi); dipakai script sebagai isNew/saveMode.
                    final boolean saveIsNew = com.vaadinerp.service.ScriptExecutorService.resolveIsNew(formDef, parentData, null);
                    boolean groovyOk = true;
                    java.util.List<com.vaadinerp.meta.FormActionMeta> saveActions = dynamicDataService
                            .getFormActions(formDef.getFormCode(), null);
                    if (saveActions != null) {
                        for (com.vaadinerp.meta.FormActionMeta act : saveActions) {
                            if ("BEFORE_SAVE".equalsIgnoreCase(act.getTargetScope())) {
                                if (dynamicDataService.getScriptExecutorService() != null) {
                                    groovyOk = dynamicDataService.getScriptExecutorService().executeActionScript(act,
                                            parentData, null, GenericFormView.this, saveIsNew);
                                    if (!groovyOk)
                                        break;
                                }
                            }
                        }
                    }
                    if (!groovyOk) {
                        return;
                    }

                    stripSubformDataIfDetailLocked(formDef, parentData);
                    FixedParams.force(parentData, fixedValues);
                    // ON_SAVE: script di dalam transaksi simpan (atomik). Form tanpa ON_SAVE memakai jalur lama.
                    java.util.List<com.vaadinerp.meta.FormActionMeta> onSaveActs = com.vaadinerp.service.DynamicDataService
                            .onSaveActions(saveActions);
                    if (onSaveActs.isEmpty() || dynamicDataService.getScriptExecutorService() == null) {
                        dynamicDataService.saveData(formDef, parentData);
                        committed[0] = true;
                    } else {
                        java.util.List<Runnable> deferredUi = new java.util.ArrayList<>();
                        dynamicDataService.saveDataAtomic(formDef, parentData,
                                () -> dynamicDataService.getScriptExecutorService().executeOnSaveScripts(onSaveActs,
                                        parentData, null, GenericFormView.this, saveIsNew, deferredUi));
                        committed[0] = true;
                        // Baru setelah commit: dialog/notifikasi/tab dari script ON_SAVE.
                        com.vaadinerp.service.ActionContext.runDeferred(deferredUi);
                    }

                    // Baru sekarang record-nya benar-benar tersimpan -- file yang tadi
                    // ditandai Delete/diganti boleh dihapus fisik (lihat FileUploadField).
                    for (Component comp : formComponents.values()) {
                        if (comp instanceof com.vaadinerp.components.FileUploadField fu) {
                            fu.commitPendingDeletes();
                        } else if (comp instanceof com.vaadinerp.components.SignaturePadField sp) {
                            sp.commitPendingDeletes();
                        }
                    }

                    // === AFTER_SAVE scripts ===
                    if (saveActions != null) {
                        for (com.vaadinerp.meta.FormActionMeta act : saveActions) {
                            if ("AFTER_SAVE".equalsIgnoreCase(act.getTargetScope())) {
                                if (dynamicDataService.getScriptExecutorService() != null) {
                                    dynamicDataService.getScriptExecutorService().executeActionScript(act, parentData,
                                            null, GenericFormView.this, saveIsNew);
                                }
                            }
                        }
                    }

                    Notification.show("Data successfully saved!", 3000, Notification.Position.TOP_CENTER);
                    refreshMode();

                    formBinder.setBean(new HashMap<>());
                    clearAllComponents();
                    refreshGridData(formDef);
                    tabSheet.setSelectedTab(historisTab);
                } else {
                    java.util.List<String> errMsgs = new java.util.ArrayList<>();
                    if (!binderOk) {
                        formBinder.validate().getValidationErrors().forEach(err -> errMsgs.add(err.getErrorMessage()));
                    }
                    if (!requiredOk) {
                        errMsgs.add("The required field is incomplete");
                    }
                    if (!rulesOk) {
                        errMsgs.add("There are entries that do not meet the validation rules.");
                    }
                    if (!subformsOk) {
                        errMsgs.add("Detail data is incomplete");
                    }
                    String finalMsg = errMsgs.isEmpty() ? "Please check your form entries again."
                            : String.join(" | ", errMsgs);
                    Notification n = Notification.show("⚠️ Failed to Save: " + finalMsg, 6000,
                            Notification.Position.MIDDLE);
                    n.addThemeVariants(com.vaadin.flow.component.notification.NotificationVariant.LUMO_ERROR);
                }
            } catch (Exception ex) {
                Throwable rootCause = ex;
                while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
                    rootCause = rootCause.getCause();
                }
                // Ke log server (stderr saja tidak masuk server.log), selain ditampilkan ke user di bawah.
                org.slf4j.LoggerFactory.getLogger(GenericFormView.class).error(committed[0]
                        ? "Langkah sesudah simpan gagal (data sudah tersimpan): {}"
                        : "Simpan form gagal: {}", rootCause.getMessage(), ex);
                String cleanMsg = rootCause.getMessage();
                if (cleanMsg != null) {
                    if (cleanMsg.contains("ERROR:"))
                        cleanMsg = cleanMsg.substring(cleanMsg.indexOf("ERROR:") + 6);
                    if (cleanMsg.contains("Where: PL/pgSQL"))
                        cleanMsg = cleanMsg.substring(0, cleanMsg.indexOf("Where: PL/pgSQL"));
                    cleanMsg = cleanMsg.trim();
                } else {
                    cleanMsg = "An error occurred in the internal system.";
                }
                if (committed[0]) {
                    // Data SUDAH tersimpan; yang gagal langkah sesudahnya. Dulu dilaporkan sebagai gagal simpan dan
                    // form tidak dikosongkan, sehingga form memegang version lama dan simpan ulang berakhir
                    // "Data conflict". Sekarang diberi tahu apa adanya lalu form dimuat ulang seperti simpan sukses.
                    Notification n = Notification.show("Data saved, but a follow-up step failed: " + cleanMsg, 8000,
                            Notification.Position.MIDDLE);
                    n.addThemeVariants(com.vaadin.flow.component.notification.NotificationVariant.LUMO_CONTRAST);
                    try {
                        formBinder.setBean(new HashMap<>());
                        clearAllComponents();
                        refreshGridData(formDef);
                        tabSheet.setSelectedTab(historisTab);
                    } catch (Exception reloadEx) {
                        org.slf4j.LoggerFactory.getLogger(GenericFormView.class)
                                .warn("Muat ulang form sesudah simpan gagal: {}", reloadEx.getMessage());
                    }
                    return;
                }
                Notification n = Notification.show("⚠️ " + cleanMsg, 8000, Notification.Position.MIDDLE);
                n.addThemeVariants(com.vaadin.flow.component.notification.NotificationVariant.LUMO_ERROR);
            } finally {
                toolbar.setEnabled(true);
                btnSave.setEnabled(true);
            }
        });

        // 4. BATAL BUTTON
        btnCancel = new com.vaadinerp.components.SafeButton("Cancel");
        Icon iconCancel = VaadinIcon.BAN.create();
        iconCancel.getStyle().set("color", "#ef4444").set("font-size", "1.2rem");
        btnCancel.setIcon(iconCancel);
        btnCancel.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnCancel.getStyle().set("font-weight", "500").set("color", "#374151");
        btnCancel.addClickListener(e -> {
            formBinder.setBean(new HashMap<>());
            clearAllComponents();
            tabSheet.setSelectedTab(historisTab);
        });

        // 5. CETAK / PRINT BUTTON
        btnPrint = new com.vaadinerp.components.SafeButton("Print");
        Icon iconPrint = VaadinIcon.PRINT.create();
        iconPrint.getStyle().set("color", "#6b7280").set("font-size", "1.2rem");
        btnPrint.setIcon(iconPrint);
        btnPrint.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnPrint.getStyle().set("font-weight", "500").set("color", "#374151");
        btnPrint.addClickListener(e -> openPrintDialog("PDF"));

        // Panah di samping Print (split button): klik Print = PDF, klik panah = menu Export to Excel.
        // Button biasa, bukan SafeButton: tombol ini hanya membuka menu, tidak perlu disable-on-click.
        btnPrintMore = new Button(VaadinIcon.ANGLE_DOWN.create());
        btnPrintMore.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnPrintMore.setTooltipText("More print options");
        btnPrintMore.getElement().setAttribute("aria-label", "More print options");
        btnPrintMore.getStyle().set("color", "#374151").set("min-width", "0").set("padding", "0 0.25rem")
                .set("margin-left", "-0.5rem");
        com.vaadin.flow.component.contextmenu.ContextMenu printMenu =
                new com.vaadin.flow.component.contextmenu.ContextMenu(btnPrintMore);
        printMenu.setOpenOnClick(true);
        printMenu.addItem("Export to Excel", e -> openPrintDialog("XLSX"));
        printGroup.setSpacing(false);
        printGroup.setPadding(false);
        printGroup.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        printGroup.add(btnPrint);
        if (com.vaadinerp.report.ReportLauncher.TOOLBAR_EXCEL_MENU) {
            printGroup.add(btnPrintMore);
        }

        // 6. REFRESH BUTTON
        btnRefresh = new com.vaadinerp.components.SafeButton("Refresh");
        Icon iconRefresh = VaadinIcon.REFRESH.create();
        iconRefresh.getStyle().set("color", "#6b7280").set("font-size", "1.2rem");
        btnRefresh.setIcon(iconRefresh);
        btnRefresh.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnRefresh.getStyle().set("font-weight", "500").set("color", "#374151");
        btnRefresh.setDisableOnClick(true);
        btnRefresh.addClickListener(e -> {
            try {
                refreshExtraToolbarButtons();
                if (formComponents != null) {
                    for (Component comp : formComponents.values()) {
                        if (comp instanceof com.vaadinerp.components.SubformGridField subGrid) {
                            subGrid.refreshExtraActions();
                        }
                    }
                }
                if (tabSheet.getSelectedTab() == historisTab) {
                    refreshGridData(formDef);
                    Notification.show("Data successfully updated!", 1500, Notification.Position.BOTTOM_END);
                    refreshMode();
                } else {
                    Map<String, Object> bean = formBinder.getBean();
                    String pk = formDef.getPrimaryKey() != null ? formDef.getPrimaryKey() : "id";
                    if (bean != null && bean.containsKey(pk) && bean.get(pk) != null
                            && !bean.get(pk).toString().trim().isEmpty()) {
                        Object idVal = bean.get(pk);
                        String srcTable = (formDef.getViewTable() != null && !formDef.getViewTable().trim().isEmpty())
                                ? formDef.getViewTable().trim()
                                : formDef.getTableName();
                        Map<String, Object> freshRecord = dynamicDataService.fetchLovRecord(srcTable, pk,
                                idVal);
                        if (freshRecord != null) {
                            formBinder.setBean(new HashMap<>(freshRecord));
                            loadSubformGridData(freshRecord);
                            evaluateFormulas();
                            Notification.show("Data successfully refreshed!", 1500, Notification.Position.BOTTOM_END);
                        } else {
                            Notification.show("Failed to refresh: Data not found in database.", 3000,
                                    Notification.Position.MIDDLE);
                        }
                    } else {
                        formBinder.setBean(new HashMap<>());
                        clearAllComponents();
                        Notification.show("Form cleared!", 1500, Notification.Position.BOTTOM_END);
                    }
                }
            } catch (Exception ex) {
                Notification.show("Failed to refresh: " + ex.getMessage(), 3000, Notification.Position.MIDDLE);
            } finally {
                btnRefresh.setEnabled(true);
            }
        });

        // Retrieve Security Otoritas
        // Sudah dihitung di setParameter; hitung di sini hanya bila view dibangun tanpa setParameter
        if (auth == null) {
            auth = securityService != null && currentFormCode != null
                    ? securityService.getAuthorityForMenu(authorityMenuCode != null ? authorityMenuCode : currentFormCode)
                    : com.vaadinerp.components.StandardActionToolbar.MenuAccessAuthority.fullAccess();
        }

        if (!auth.canAccessScreen) {
            com.vaadin.flow.component.html.Span noAccess = new com.vaadin.flow.component.html.Span(
                    "Access denied. You do not have permission to view this screen.");
            noAccess.getStyle().set("color", "var(--lumo-error-color)");
            add(noAccess);
            return;
        }

        if (!auth.canView) {
            btnView.setVisible(false);
            btnView.setEnabled(false);
        }
        if (!auth.canAdd) {
            btnNew.setVisible(false);
            btnNew.setEnabled(false);
        }
        if (!auth.canEdit) {
            btnSave.setVisible(false);
            btnSave.setEnabled(false);
            btnEdit.setVisible(false);
            btnEdit.setEnabled(false);
        }
        if (!auth.canDelete) {
            btnDelete.setVisible(false);
            btnDelete.setEnabled(false);
        }
        if (!auth.canPrint) {
            btnPrint.setVisible(false);
            btnPrint.setEnabled(false);
            btnPrintMore.setVisible(false);
        }

        if (!auth.canAdd && !auth.canEdit) {
            btnCancel.setVisible(false);
            btnCancel.setEnabled(false);
        }

        if (!auth.canAccessScreen && !auth.canAdd && !auth.canEdit) {
            transaksiTab.setVisible(false);
        }

        // 8. DEBUG CONTEXT BUTTON
        btnDebug = new com.vaadinerp.components.SafeButton("Debug Context");
        Icon iconDebug = VaadinIcon.BUG.create();
        iconDebug.getStyle().set("color", "#8b5cf6").set("font-size", "1.2rem");
        btnDebug.setIcon(iconDebug);
        btnDebug.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
        btnDebug.getStyle().set("font-weight", "500").set("color", "#6b7280");
        btnDebug.setVisible(securityService != null && securityService.isSuperAdmin());
        btnDebug.addClickListener(e -> {
            Map<String, Object> bean = formBinder != null ? formBinder.getBean() : null;
            com.vaadinerp.components.FormDebugUtils.showDebugDialog(bean);
        });

        modeBadge.getStyle().set("margin-left", "auto");
        modeBadge.setVisible(false);

        toolbar.add(btnView, btnNew, btnEdit, btnDelete, btnSave, btnCancel, btnRefresh, printGroup, btnDebug,
                extraActionsContainer, modeBadge);
        refreshExtraToolbarButtons();
    }

    private void loadAndEditData(Map<String, Object> selectedRow) {
        if (selectedRow != null && currentFormDef != null) {
            String pk = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey() : "id";
            Object pkVal = getValueCaseInsensitive(selectedRow, pk);
            Map<String, Object> freshRow = selectedRow;
            if (pkVal != null && !pkVal.toString().trim().isEmpty()) {
                try {
                    String srcTable = (currentFormDef.getViewTable() != null
                            && !currentFormDef.getViewTable().trim().isEmpty()) ? currentFormDef.getViewTable().trim()
                                    : currentFormDef.getTableName();
                    Map<String, Object> dbRow = dynamicDataService.fetchLovRecord(srcTable, pk, pkVal);
                    if (dbRow != null && !dbRow.isEmpty()) {
                        freshRow = dbRow;
                    }
                } catch (Exception ex) {
                    Notification.show("Error loading data: " + ex.getMessage(), 5000, Notification.Position.MIDDLE);
                }
            }
            Map<String, Object> formValues = new HashMap<>(freshRow);

            isLoadingExistingData = true;
            try {
                formBinder.setBean(formValues);
            } finally {
                isLoadingExistingData = false;
            }
            setAllFieldsReadOnly(false);
            updateFieldsReadonlyStatus(false);
            if (auth != null) {
                btnSave.setVisible(auth.canEdit);
                btnCancel.setVisible(auth.canAdd || auth.canEdit);
                btnEdit.setVisible(auth.canEdit);
            }
            loadSubformGridData(formValues);
            evaluateFormulas();
            viewMode = false;
            tabSheet.setSelectedTab(transaksiTab);
            refreshMode();
            executeOnLoadActions("ON_LOAD_EDIT");
        }
    }

    private void loadAndViewData(Map<String, Object> selectedRow) {
        if (selectedRow != null && currentFormDef != null) {
            String pk = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey() : "id";
            Object pkVal = getValueCaseInsensitive(selectedRow, pk);
            Map<String, Object> freshRow = selectedRow;
            if (pkVal != null && !pkVal.toString().trim().isEmpty()) {
                try {
                    String srcTable = (currentFormDef.getViewTable() != null
                            && !currentFormDef.getViewTable().trim().isEmpty()) ? currentFormDef.getViewTable().trim()
                                    : currentFormDef.getTableName();
                    Map<String, Object> dbRow = dynamicDataService.fetchLovRecord(srcTable, pk, pkVal);
                    if (dbRow != null && !dbRow.isEmpty()) {
                        freshRow = dbRow;
                    }
                } catch (Exception ex) {
                    Notification.show("Error loading data: " + ex.getMessage(), 5000, Notification.Position.MIDDLE);
                }
            }
            Map<String, Object> formValues = new HashMap<>(freshRow);

            isLoadingExistingData = true;
            try {
                formBinder.setBean(formValues);
            } finally {
                isLoadingExistingData = false;
            }
            updateFieldsReadonlyStatus(false);
            setAllFieldsReadOnly(true);
            if (btnSave != null) {
                btnSave.setVisible(false);
                btnCancel.setVisible(false);
                btnEdit.setVisible(false);
            }
            if (btnNew != null) {
                btnNew.setVisible(false);
            }
            if (btnDelete != null) {
                btnDelete.setVisible(false);
            }
            loadSubformGridData(formValues);
            evaluateFormulas();
            viewMode = true;
            tabSheet.setSelectedTab(transaksiTab);
            refreshMode();
            executeOnLoadActions("ON_LOAD_VIEW");
        }
    }

    private void refreshExtraToolbarButtons() {
        extraActionsContainer.removeAll();
        if (currentFormDef == null || dynamicDataService == null)
            return;
        List<com.vaadinerp.meta.FormActionMeta> masterActions = dynamicDataService.getFormActions(
                currentFormDef.getFormCode(),
                "MASTER_TOOLBAR");
        if (masterActions == null || masterActions.isEmpty())
            return;

        java.util.Map<String, java.util.List<com.vaadinerp.meta.FormActionMeta>> groupedActions = new java.util.LinkedHashMap<>();
        List<com.vaadinerp.meta.FormActionMeta> standaloneActions = new ArrayList<>();

        for (com.vaadinerp.meta.FormActionMeta act : masterActions) {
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
                    icon = VaadinIcon.valueOf(act.getIconName().toUpperCase()).create();
                } catch (Exception ignored) {
                }
            }
            if (icon != null) {
                icon.getStyle().set("color", "#2563eb").set("font-size", "1.2rem");
            }
            Button actBtn = icon != null ? new com.vaadinerp.components.SafeButton(act.getActionLabel(), icon)
                    : new com.vaadinerp.components.SafeButton(act.getActionLabel());
            actBtn.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);
            actBtn.getStyle().set("font-weight", "500").set("color", "#374151");
            actBtn.addClickListener(e -> executeToolbarAction(act));
            extraActionsContainer.add(actBtn);
        }

        for (Map.Entry<String, List<com.vaadinerp.meta.FormActionMeta>> entry : groupedActions.entrySet()) {
            com.vaadin.flow.component.menubar.MenuBar menuBar = new com.vaadin.flow.component.menubar.MenuBar();
            menuBar.addThemeVariants(com.vaadin.flow.component.menubar.MenuBarVariant.LUMO_TERTIARY);

            HorizontalLayout menuBtnLayout = new HorizontalLayout();
            menuBtnLayout.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
            menuBtnLayout.setSpacing(true);
            com.vaadin.flow.component.icon.Icon grpIcon = VaadinIcon.FILE_TEXT.create();
            grpIcon.getStyle().set("color", "#2563eb").set("font-size", "1.2rem");
            com.vaadin.flow.component.icon.Icon chevronIcon = VaadinIcon.CHEVRON_DOWN.create();
            chevronIcon.setSize("14px");
            com.vaadin.flow.component.html.Span grpSpan = new com.vaadin.flow.component.html.Span(entry.getKey());
            grpSpan.getStyle().set("font-weight", "500").set("color", "#374151");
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
                        e -> executeToolbarAction(act));
            }
            extraActionsContainer.add(menuBar);
        }
    }

    /**
     * Report yang boleh dicetak dari form ini, untuk baris yang sedang tercentang.
     */
    private void openPrintDialog(String format) {
        printFormat = format;
        if (currentFormDef == null) {
            Notification.show("Form definition is not loaded yet.", 3000, Notification.Position.MIDDLE);
            return;
        }
        String sourceKey = currentFormDef.reportSourceKey();
        if (sourceKey == null) {
            Notification.show("This form has no table or view to report on.", 3000, Notification.Position.MIDDLE);
            return;
        }

        java.util.List<com.vaadinerp.meta.ReportMeta> available;
        try {
            com.vaadinerp.meta.ReportMetaRepository reportRepo = com.vaadinerp.config.SpringContextHolder
                    .getBean(com.vaadinerp.meta.ReportMetaRepository.class);
            com.vaadinerp.report.ReportAccessService access = com.vaadinerp.config.SpringContextHolder
                    .getBean(com.vaadinerp.report.ReportAccessService.class);
            available = reportRepo.findAll().stream()
                    .filter(r -> r.isPrintableFrom(currentFormDef))
                    .filter(r -> r.isUsableFrom("FORM"))
                    .filter(access::canAccess)
                    // Excel hanya untuk report Jasper (renderer lain tidak diekspor lewat jalur ini)
                    .filter(r -> !"XLSX".equals(format) || "JASPER".equalsIgnoreCase(r.getEngineType()))
                    .toList();
        } catch (Exception ex) {
            Notification.show("Failed to load the report list.", 3000, Notification.Position.MIDDLE);
            return;
        }

        if (available.isEmpty()) {
            Notification.show("XLSX".equals(format)
                    ? "No Jasper report is available for Excel export on this form."
                    : "No report is configured for this form.", 3000, Notification.Position.MIDDLE);
            return;
        }
        if (available.size() == 1) {
            preparePrint(available.get(0));
            return;
        }

        com.vaadin.flow.component.dialog.Dialog chooser = new com.vaadin.flow.component.dialog.Dialog();
        chooser.setHeaderTitle("Select Report");
        VerticalLayout list = new VerticalLayout();
        for (com.vaadinerp.meta.ReportMeta rep : available) {
            com.vaadinerp.components.SafeButton pick = new com.vaadinerp.components.SafeButton(
                    rep.getReportTitle() != null ? rep.getReportTitle() : rep.getReportCode(),
                    ev -> {
                        chooser.close();
                        preparePrint(rep);
                    });
            pick.setWidthFull();
            list.add(pick);
        }
        chooser.add(list);
        chooser.open();
    }

    /**
     * Kumpulkan nilai parameter dari baris tercentang, tanyakan parameter
     * USER_INPUT
     * bila ada, lalu jalankan. Parameter FORM_FIELD dan SYSTEM tidak ditampilkan -
     * keduanya terisi sendiri.
     */
    private void preparePrint(com.vaadinerp.meta.ReportMeta report) {
        java.util.List<Map<String, Object>> rows = new ArrayList<>();
        if (tabSheet != null && tabSheet.getSelectedTab() != historisTab) {
            // Di tab detail yang dicetak adalah record yang sedang terbuka, bukan baris yang kebetulan tercentang di History.
            Map<String, Object> bean = formBinder != null ? formBinder.getBean() : null;
            String pk = currentFormDef != null && currentFormDef.getPrimaryKey() != null
                    ? currentFormDef.getPrimaryKey()
                    : "id";
            Object pkVal = bean != null ? getValueCaseInsensitive(bean, pk) : null;
            if (pkVal == null || pkVal.toString().isBlank() || "0".equals(pkVal.toString().trim())) {
                Notification.show("Please save the record before printing.", 3000, Notification.Position.MIDDLE);
                return;
            }
            rows.add(bean);
        } else if (grid != null && grid.getSelectedItems() != null) {
            rows.addAll(grid.getSelectedItems());
        }

        // BOTH yang punya source_key diisi dari baris; tanpa baris tidak ditanyakan lewat dialog (user tidak tahu ID-nya).
        boolean needsRows = report.getParams() != null && report.getParams().stream().anyMatch(p -> {
            String src = p.getSource() == null ? "" : p.getSource().trim();
            boolean fromRow = "FORM_FIELD".equalsIgnoreCase(src)
                    || ("BOTH".equalsIgnoreCase(src) && p.getSourceKey() != null && !p.getSourceKey().isBlank());
            return fromRow && p.isRequired();
        });
        if (needsRows && rows.isEmpty()) {
            Notification.show("Please select at least one row.", 3000, Notification.Position.MIDDLE);
            return;
        }

        String user = null;
        try {
            com.vaadinerp.security.service.SessionSecurityService sec = com.vaadinerp.config.SpringContextHolder
                    .getBean(com.vaadinerp.security.service.SessionSecurityService.class);
            if (sec.getCurrentUser() != null)
                user = sec.getCurrentUser().getUsername();
        } catch (Exception ignored) {
            // tanpa user: parameter SYSTEM $CURRENT_USER tetap null, bukan alasan
            // membatalkan cetak
        }

        Map<String, Object> values = new HashMap<>(
                com.vaadinerp.report.ReportParamResolver.resolveFromRows(report.getParams(), rows, user));

        // Param BOTH yang sudah otomatis terisi dari record/baris tidak perlu ditanya lagi.
        java.util.List<com.vaadinerp.meta.ReportParamMeta> asked = com.vaadinerp.report.ReportParamResolver
                .paramsToAsk(report.getParams(), values);
        if (asked.isEmpty()) {
            launchPrint(report, values);
            return;
        }

        com.vaadin.flow.component.dialog.Dialog paramDialog = new com.vaadin.flow.component.dialog.Dialog();
        paramDialog.setHeaderTitle("Report Parameters");
        com.vaadinerp.components.ReportParameterForm form = new com.vaadinerp.components.ReportParameterForm(
                report.getParams(), dynamicDataService);
        com.vaadinerp.components.SafeButton run = new com.vaadinerp.components.SafeButton("Print", ev -> {
            // Cuma tulis balik param yang benar-benar ditanya -- param BOTH yang sudah kena
            // baris tercentang tidak boleh ketimpa kosong oleh widget kembarnya di form ini
            // (ReportParameterForm merender semua userInputParams, termasuk yang tidak ditanya).
            Map<String, Object> collected = form.collectValues();
            for (com.vaadinerp.meta.ReportParamMeta p : asked) {
                values.put(p.getParamName(), collected.get(p.getParamName()));
            }
            if (!validateRequired(report, values))
                return;
            paramDialog.close();
            launchPrint(report, values);
        });
        run.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_PRIMARY);
        com.vaadinerp.components.SafeButton cancel = new com.vaadinerp.components.SafeButton("Cancel",
                ev -> paramDialog.close());
        paramDialog.add(form);
        paramDialog.getFooter().add(cancel, run);
        paramDialog.open();
    }

    /**
     * Isi default untuk parameter kosong, lalu pastikan yang required benar-benar
     * terisi.
     */
    private boolean validateRequired(com.vaadinerp.meta.ReportMeta report, Map<String, Object> values) {
        if (report.getParams() == null)
            return true;
        for (com.vaadinerp.meta.ReportParamMeta p : report.getParams()) {
            values.putIfAbsent(p.getParamName(), p.getDefaultValue());
            if (!p.isRequired())
                continue;
            Object v = values.get(p.getParamName());
            boolean empty = v == null
                    || (v instanceof String s && s.isBlank())
                    || (v instanceof java.util.Collection<?> c && c.isEmpty());
            if (empty) {
                Notification.show("Parameter '"
                        + (p.getParamLabel() != null ? p.getParamLabel() : p.getParamName())
                        + "' is required.", 3000, Notification.Position.MIDDLE);
                return false;
            }
        }
        return true;
    }

    private void launchPrint(com.vaadinerp.meta.ReportMeta report, Map<String, Object> values) {
        if (!validateRequired(report, values))
            return;
        try {
            com.vaadinerp.report.ReportRunService runService = com.vaadinerp.config.SpringContextHolder
                    .getBean(com.vaadinerp.report.ReportRunService.class);
            // PDF dari tombol Print, XLSX dari menu panah di sebelahnya (lihat printFormat).
            // Bar loading tema tampil sampai report selesai (berhasil maupun gagal). Status tombol tidak diubah;
            // klik Print lagi saat masih berjalan diabaikan.
            Runnable done = printIndicator.tryStart(com.vaadin.flow.component.UI.getCurrent());
            if (done == null) {
                Notification.show("A report is still being generated. Please wait.", 3000,
                        Notification.Position.MIDDLE);
                return;
            }
            try {
                com.vaadinerp.report.ReportLauncher.runAndOpenTab(this, runService, report, values, printFormat, done);
            } catch (RuntimeException ex) {
                done.run();
                throw ex;
            }
        } catch (Exception ex) {
            Notification.show("Failed to start the report: "
                    + (ex.getMessage() != null ? ex.getMessage() : ex.toString()),
                    4000, Notification.Position.MIDDLE);
        }
    }

    private void executeToolbarAction(com.vaadinerp.meta.FormActionMeta act) {
        Map<String, Object> headerBean = formBinder != null ? formBinder.getBean() : new HashMap<>();
        List<Map<String, Object>> selectedRows = new ArrayList<>();
        if (grid != null && grid.getSelectedItems() != null) {
            selectedRows.addAll(grid.getSelectedItems());
        }
        if ("GROOVY_SCRIPT".equalsIgnoreCase(act.getActionType())) {
            if (dynamicDataService != null && dynamicDataService.getScriptExecutorService() != null) {
                dynamicDataService.getScriptExecutorService().executeActionScript(act, headerBean, selectedRows, this);
            }
        } else {
            com.vaadinerp.components.DynamicPickerPopupDialog dlg = new com.vaadinerp.components.DynamicPickerPopupDialog(
                    act, dynamicDataService, headerBean, selectedRecords -> {
                        for (Map<String, Object> srcRec : selectedRecords) {
                            applyTargetMapping(headerBean, srcRec, act.getTargetMapping());
                        }
                        if (formBinder != null)
                            formBinder.readBean(headerBean);

                        // Eksekusi post-action script jika ada
                        if (act.getScriptContent() != null && !act.getScriptContent().isBlank()) {
                            if (dynamicDataService != null && dynamicDataService.getScriptExecutorService() != null) {
                                dynamicDataService.getScriptExecutorService().executeActionScript(
                                        act, headerBean, selectedRows, GenericFormView.this);
                            }
                        }
                    });
            dlg.open();
        }
    }

    private void executeOnLoadActions(String scope) {
        if (currentFormDef == null || dynamicDataService == null)
            return;
        List<com.vaadinerp.meta.FormActionMeta> actions = dynamicDataService.getFormActions(currentFormCode, scope);
        Map<String, Object> headerBean = formBinder != null ? formBinder.getBean() : new HashMap<>();
        for (com.vaadinerp.meta.FormActionMeta act : actions != null ? actions
                : java.util.Collections.<com.vaadinerp.meta.FormActionMeta>emptyList()) {
            try {
                if ("GROOVY_SCRIPT".equalsIgnoreCase(act.getActionType())) {
                    if (dynamicDataService.getScriptExecutorService() != null) {
                        dynamicDataService.getScriptExecutorService().executeActionScript(act, headerBean, null, this);
                    }
                } else {
                    List<Map<String, Object>> fetchedRecords = dynamicDataService.fetchLovDataWithActionFilters(
                            act.getSourceLovCode(),
                            act.getFilterMapping(),
                            headerBean,
                            "");
                    if (fetchedRecords != null && !fetchedRecords.isEmpty()) {
                        Map<String, Object> srcRec = fetchedRecords.get(0);
                        if (headerBean != null) {
                            applyTargetMapping(headerBean, srcRec, act.getTargetMapping());
                            if (formBinder != null) {
                                isLoadingExistingData = true;
                                try {
                                    formBinder.readBean(headerBean);
                                } finally {
                                    isLoadingExistingData = false;
                                }
                            }
                            evaluateFormulas();
                        }
                    }
                }
            } catch (Exception ex) {
                System.err.println("Error executing OnLoad action [" + act.getActionCode() + "] in scope [" + scope
                        + "]: " + ex.getMessage());
            }
        }

    }

    /**
     * Memuat action ON_CHANGE satu kali per form, dikelompokkan per field pemicu.
     */
    private void loadOnChangeActions(FormMeta formDef) {
        onChangeActions.clear();
        if (formDef == null || dynamicDataService == null)
            return;
        List<com.vaadinerp.meta.FormActionMeta> actions = dynamicDataService.getFormActions(formDef.getFormCode(),
                "ON_CHANGE");
        if (actions == null)
            return;
        for (com.vaadinerp.meta.FormActionMeta act : actions) {
            String trigger = act.getTriggerField();
            if (trigger == null || trigger.trim().isEmpty())
                continue;
            onChangeActions.computeIfAbsent(trigger.trim().toLowerCase(), k -> new ArrayList<>()).add(act);
        }
    }

    /** Menjalankan action ON_CHANGE milik satu field pemicu. */
    private void runOnChangeActions(String fieldName) {
        if (fieldName == null || onChangeActions.isEmpty())
            return;
        runOnChangeActions(onChangeActions.get(fieldName.trim().toLowerCase()));
    }

    private void runOnChangeActions(List<com.vaadinerp.meta.FormActionMeta> acts) {
        if (acts == null || acts.isEmpty() || dynamicDataService == null
                || dynamicDataService.getScriptExecutorService() == null)
            return;
        Map<String, Object> headerBean = formBinder != null ? formBinder.getBean() : null;
        if (headerBean == null)
            return;
        for (com.vaadinerp.meta.FormActionMeta act : acts) {
            // Script dieksekusi di dalam value-change listener; exception yang lolos akan
            // mematikan sesi Vaadin, jadi wajib ditahan di sini.
            try {
                dynamicDataService.getScriptExecutorService().executeActionScript(act, headerBean, null, this);
            } catch (Exception ex) {
                Notification.show(
                        "On-Change script [" + act.getActionCode() + "]: "
                                + (ex.getMessage() != null ? ex.getMessage() : ex.toString()),
                        5000, Notification.Position.MIDDLE);
            }
        }
    }

    private void applyTargetMapping(Map<String, Object> destRow, Map<String, Object> srcRecord, String targetMapping) {
        if (targetMapping == null || targetMapping.trim().isEmpty())
            return;
        String clean = targetMapping.trim();
        if (clean.startsWith("{") && clean.endsWith("}")) {
            clean = clean.substring(1, clean.length() - 1).trim();
        }
        String[] pairs = com.vaadinerp.util.FormulaEvaluator.splitTopLevelComma(clean);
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
                Object val = null;
                if (srcRecord != null && !srcCol.toLowerCase().contains("coalesce(")
                        && !srcCol.toLowerCase().contains("ifnull(") && !srcCol.contains("+") && !srcCol.contains("*")
                        && !srcCol.contains("/")) {
                    val = getValueCaseInsensitive(srcRecord, srcCol);
                }
                if (val == null && srcCol != null && !srcCol.isBlank()) {
                    if (srcCol.toLowerCase().contains("coalesce(") || srcCol.toLowerCase().contains("ifnull(")
                            || ((srcCol.contains("+") || srcCol.contains("*") || srcCol.contains("/")
                                    || (srcCol.contains("-") && !srcCol.startsWith("-")))
                                    && srcCol.matches(".*[a-zA-Z\\(\\)].*"))) {
                        val = com.vaadinerp.util.FormulaEvaluator.evaluateTargetExpression(srcCol, srcRecord, destRow);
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
                putValueCaseInsensitive(destRow, destCol, val);
            }
        }
    }

    private void applyFilterToComponent(Component targetComponent, com.vaadinerp.components.FilterCondition condition) {
        if (targetComponent == null) {
            return;
        }
        if (targetComponent instanceof LovComboBox) {
            LovComboBox combo = (LovComboBox) targetComponent;
            combo.setFilterValue(condition);
            if (!isLoadingExistingData) {
                combo.clear();
            }
        } else if (targetComponent instanceof LovSelect) {
            LovSelect select = (LovSelect) targetComponent;
            select.setFilterValue(condition);
            if (!isLoadingExistingData) {
                select.clear();
            }
        } else if (targetComponent instanceof com.vaadinerp.components.LovChosenBox) {
            com.vaadinerp.components.LovChosenBox chosen = (com.vaadinerp.components.LovChosenBox) targetComponent;
            chosen.setFilterValue(condition);
            if (!isLoadingExistingData) {
                chosen.clear();
            }
        } else if (targetComponent instanceof BandboxField) {
            BandboxField<?, ?> bandbox = (BandboxField<?, ?>) targetComponent;
            bandbox.setFilterValue(condition);
            if (!isLoadingExistingData) {
                bandbox.clear();
            }
        }
    }

    public void applyInitialParameters(Object extra) {
        if (extra == null)
            return;
        boolean originalLoadingState = isLoadingExistingData;
        try {
            isLoadingExistingData = true;
            if (extra instanceof String strExtra) {
                String trimmed = strExtra.trim();
                if ("HIDE_HISTORIS".equalsIgnoreCase(trimmed) || "HIDE_HISTORY".equalsIgnoreCase(trimmed)) {
                    hideHistorisTab();
                    return;
                }
                if (trimmed.contains("=")) {
                    String[] pairs = trimmed.split("[&,]");
                    for (String pair : pairs) {
                        String[] kv = pair.split("=");
                        if (kv.length == 2) {
                            applySingleParameter(kv[0].trim(), kv[1].trim());
                        }
                    }
                }
            } else if (extra instanceof Map<?, ?> mapExtra) {
                boolean needsFilterApply = false;
                java.util.Set<String> linkKeys = new java.util.LinkedHashSet<>();
                if (FixedParams.has(mapExtra)) {
                    // Parameter terkunci menggantikan yang lama (tab yang sama bisa dibuka ulang untuk kategori lain).
                    fixedValues = FixedParams.parse(mapExtra);
                    needsFilterApply = true;
                }
                GridFilterReset.clearForLink(filterValues, mapExtra.keySet(), filterResets);
                for (Map.Entry<?, ?> entry : mapExtra.entrySet()) {
                    String key = entry.getKey() != null ? entry.getKey().toString().trim() : "";
                    Object val = entry.getValue();
                    if (key.isEmpty())
                        continue;
                    if ("HIDE_HISTORIS".equalsIgnoreCase(key) || "HIDE_HISTORY".equalsIgnoreCase(key)
                            || "HIDEHISTORIS".equalsIgnoreCase(key.replace("_", ""))
                            || "HIDEHISTORY".equalsIgnoreCase(key.replace("_", ""))) {
                        if (val == null || "true".equalsIgnoreCase(val.toString())
                                || "HIDE_HISTORIS".equalsIgnoreCase(val.toString()) || "1".equals(val.toString())) {
                            hideHistorisTab();
                        }
                    } else if ("_SHOW_DETAIL".equalsIgnoreCase(key)) {
                        // Buka langsung tab Detail tanpa menyembunyikan History (beda dengan HIDE_HISTORIS)
                        if (val == null || "true".equalsIgnoreCase(val.toString()) || "1".equals(val.toString())) {
                            if (tabSheet != null && transaksiTab != null) {
                                tabSheet.setSelectedTab(transaksiTab);
                            }
                        }
                    } else if (key.regionMatches(true, 0, FixedParams.PREFIX, 0, FixedParams.PREFIX.length())) {
                        // sudah dibaca lewat FixedParams.parse di atas
                    } else if (key.toUpperCase().startsWith("FILTER_OP_")) {
                        String fieldName = key.substring(10);
                        FilterCriteria criteria = filterValues.get(fieldName);
                        if (criteria == null) {
                            for (Map.Entry<String, FilterCriteria> fEntry : filterValues.entrySet()) {
                                if (fEntry.getKey().equalsIgnoreCase(fieldName)) {
                                    fieldName = fEntry.getKey();
                                    criteria = fEntry.getValue();
                                    break;
                                }
                            }
                        }
                        if (criteria == null) {
                            criteria = new FilterCriteria();
                            filterValues.put(fieldName, criteria);
                        }
                        criteria.operator = val != null ? val.toString() : "Contains";
                        linkKeys.add(fieldName);
                        needsFilterApply = true;
                    } else if (key.toUpperCase().startsWith("FILTER_")) {
                        String fieldName = key.substring(7);
                        FilterCriteria criteria = filterValues.get(fieldName);
                        if (criteria == null) {
                            for (Map.Entry<String, FilterCriteria> fEntry : filterValues.entrySet()) {
                                if (fEntry.getKey().equalsIgnoreCase(fieldName)) {
                                    fieldName = fEntry.getKey();
                                    criteria = fEntry.getValue();
                                    break;
                                }
                            }
                        }
                        if (criteria == null) {
                            criteria = new FilterCriteria();
                            filterValues.put(fieldName, criteria);
                        }
                        criteria.value = val != null ? val.toString() : "";
                        linkKeys.add(fieldName);
                        needsFilterApply = true;
                        com.vaadin.flow.component.notification.Notification.show(
                                "Filter applied: " + fieldName + " " + criteria.operator + " " + criteria.value, 3000,
                                com.vaadin.flow.component.notification.Notification.Position.BOTTOM_END);
                    } else {
                        applySingleParameter(key, val);
                    }
                }
                if (!linkKeys.isEmpty()) {
                    linkFilters = GridFilterReset.snapshot(filterValues, linkKeys);
                }
                if (needsFilterApply) {
                    if (paginationBar != null)
                        paginationBar.resetPage();
                    applyFilters();

                    // Jika Historis disembunyikan dan ada filter, otomatis load record pertama
                    // (jika ada)
                    if (historisTab != null && !historisTab.isVisible() && grid != null) {
                        try {
                            // Grid memakai CallbackDataProvider (berhalaman), jadi ambil 1 baris terfilter
                            // langsung dari service -- cast ke ListDataProvider yang lama selalu gagal diam-diam.
                            java.util.List<Map<String, Object>> firstPage = dynamicDataService.fetchGridDataPaged(
                                    currentFormDef, 0, 1, effectiveFilters(), currentSortField, currentSortDir);
                            if (firstPage != null && !firstPage.isEmpty()) {
                                // Ikuti otoritas: tanpa hak Edit -> mode View (field readonly, tanpa Save)
                                if (auth != null && !auth.canEdit) {
                                    loadAndViewData(firstPage.get(0));
                                } else {
                                    loadAndEditData(firstPage.get(0));
                                }
                            }
                        } catch (Exception ex) {
                            Notification.show("Cannot open record: " + ex.getMessage(), 4000,
                                    Notification.Position.BOTTOM_END);
                        }
                    }
                }
            }
        } finally {
            isLoadingExistingData = originalLoadingState;
        }
    }

    private void applySingleParameter(String key, Object val) {
        if (formComponents == null || key == null || key.isEmpty() || val == null)
            return;
        Component comp = formComponents.get(key);
        if (comp == null) {
            for (Map.Entry<String, Component> entry : formComponents.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(key)) {
                    comp = entry.getValue();
                    break;
                }
            }
        }
        if (comp instanceof com.vaadin.flow.component.HasValue) {
            presetFieldFromQuery(comp, val);
        }
    }

    /** Isi kolom terkunci pada form yang sedang terbuka (record baru), sesudah script ON_LOAD_NEW. */
    private void applyFixedValuesToForm() {
        fixedValues.forEach(this::applySingleParameter);
    }

    private void presetFieldFromQuery(Component targetComponent, Object value) {
        if (targetComponent instanceof com.vaadin.flow.component.HasValue && value != null) {
            @SuppressWarnings("unchecked")
            com.vaadin.flow.component.HasValue<?, Object> hasValue = (com.vaadin.flow.component.HasValue<?, Object>) targetComponent;
            Object converted = convertToFieldValue(value, targetComponent);
            if (converted != null) {
                try {
                    hasValue.setValue(converted);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void buildForm(FormMeta formDef, com.vaadin.flow.router.QueryParameters queryParameters) {
        formLayout.removeAll();
        formComponents.clear();

        java.util.function.BiConsumer<String, Object> updateFieldValue = (targetFieldName, value) -> {
            if (isLoadingExistingData)
                return;
            Component targetComponent = formComponents.get(targetFieldName);
            if (targetComponent instanceof com.vaadin.flow.component.HasValue) {
                @SuppressWarnings("unchecked")
                com.vaadin.flow.component.HasValue<?, Object> hasValue = (com.vaadin.flow.component.HasValue<?, Object>) targetComponent;

                if (value == null) {
                    if (targetComponent instanceof com.vaadin.flow.component.textfield.TextField ||
                            targetComponent instanceof com.vaadin.flow.component.textfield.TextArea) {
                        hasValue.setValue("");
                    } else {
                        // For other components, we try to set null, but catch if it fails
                        try {
                            hasValue.setValue(null);
                        } catch (Exception ignored) {
                        }
                    }
                } else {
                    Object convertedValue = convertToFieldValue(value, targetComponent);
                    try {
                        hasValue.setValue(convertedValue);
                    } catch (Exception ignored) {
                    }
                }
            }
        };

        // 1. Build and bind all form fields first, grouped by rowGroup
        Map<Integer, List<FieldMeta>> groups = new HashMap<>();
        List<Integer> rowGroupsOrder = new ArrayList<>();
        for (FieldMeta field : formDef.getFields()) {
            int rg = field.getRowGroup() != null ? field.getRowGroup() : 1;
            groups.computeIfAbsent(rg, k -> new ArrayList<>()).add(field);
            if (!rowGroupsOrder.contains(rg)) {
                rowGroupsOrder.add(rg);
            }
        }
        rowGroupsOrder.sort((i1, i2) -> i1.compareTo(i2));

        // Detect if form has SubformGrid — if yes, split header into collapsible
        // Details
        boolean hasSubformGrid = formDef.getFields().stream()
                .anyMatch(f -> "SUBFORM_GRID".equalsIgnoreCase(f.getComponentType()));
        VerticalLayout headerSection = null;
        VerticalLayout subformSection = null;
        if (hasSubformGrid) {
            headerSection = new VerticalLayout();
            headerSection.setWidthFull();
            headerSection.setPadding(false);
            headerSection.setSpacing(false);
            headerSection.getStyle().set("gap", "6px");
            subformSection = new VerticalLayout();
            subformSection.setWidthFull();
            subformSection.setPadding(false);
            subformSection.setSpacing(false);
            subformSection.getStyle().set("gap", "6px");
        }

        int maxColsInForm = com.vaadinerp.components.FormLayoutUtils.calculateMaxColsInForm(formDef.getFields());

        for (Integer rg : rowGroupsOrder) {
            List<FieldMeta> groupFields = groups.get(rg);
            FormLayout rowLayout = new FormLayout();
            rowLayout.setWidthFull();

            com.vaadinerp.components.FormLayoutUtils.RowLayoutConfig rowConfig = com.vaadinerp.components.FormLayoutUtils
                    .calculateRowConfig(groupFields, maxColsInForm);
            int cols = rowConfig.getCols();
            com.vaadinerp.components.FormLayoutUtils.applyResponsiveSteps(rowLayout, cols);

            if (formDef.getLabelWidth() != null && !formDef.getLabelWidth().trim().isEmpty()) {
                rowLayout.getElement().getStyle().set("--vaadin-form-layout-label-width", formDef.getLabelWidth());
            }

            groupFields.sort(java.util.Comparator.comparingInt(f -> f.getColOrder() != null ? f.getColOrder() : 1));

            int currentVisCol = 1;
            for (FieldMeta field : groupFields) {
                int colIndex = field.getColOrder() != null ? field.getColOrder() : 1;
                while (currentVisCol < colIndex && currentVisCol <= cols) {
                    com.vaadin.flow.component.textfield.TextField emptySpace = new com.vaadin.flow.component.textfield.TextField();
                    emptySpace.setLabel("\u00A0"); // Paksa Vaadin render cell utuh
                    emptySpace.getStyle().set("visibility", "hidden");
                    rowLayout.add(emptySpace);
                    rowLayout.setColspan(emptySpace, 1);
                    currentVisCol++;
                }

                Component input = ComponentFactory.create(field, dynamicDataService, updateFieldValue);

                int span = rowConfig.getSpan(field);

                Component componentToAdd;

                // Checkbox: bungkus dengan Div agar label muncul di ATAS (sama persis seperti
                // TextField/ComboBox)
                // sehingga checkbox square sejajar satu baris dengan input box di sampingnya
                if (input instanceof com.vaadin.flow.component.checkbox.Checkbox cb) {
                    String cbLabel = cb.getLabel();
                    cb.setLabel(null); // hapus label dari checkbox agar tidak duplikat

                    com.vaadin.flow.component.html.Span labelSpan = new com.vaadin.flow.component.html.Span(
                            cbLabel != null ? cbLabel : "");
                    labelSpan.getStyle()
                            .set("color", "var(--lumo-secondary-text-color)")
                            .set("font-weight", "500")
                            .set("font-size", "var(--lumo-font-size-s)")
                            .set("line-height", "1")
                            .set("padding-top", "var(--lumo-space-m)")
                            .set("padding-bottom", "var(--lumo-space-xs)")
                            .set("overflow", "hidden")
                            .set("white-space", "nowrap")
                            .set("text-overflow", "ellipsis")
                            .set("align-self", "flex-start");

                    com.vaadin.flow.component.html.Div cbBox = new com.vaadin.flow.component.html.Div(cb);
                    cbBox.getStyle()
                            .set("height", "var(--lumo-size-m, 36px)")
                            .set("min-height", "var(--lumo-size-m, 36px)")
                            .set("display", "flex")
                            .set("align-items", "center")
                            .set("justify-content", "flex-start")
                            .set("width", "100%");

                    com.vaadin.flow.component.html.Div cbWrapper = new com.vaadin.flow.component.html.Div(labelSpan,
                            cbBox);
                    cbWrapper.getStyle()
                            .set("display", "flex")
                            .set("flex-direction", "column")
                            .set("justify-content", "flex-start")
                            .set("align-items", "flex-start")
                            .set("width", "100%");

                    componentToAdd = cbWrapper;
                } else {
                    com.vaadin.flow.component.html.Div wrapper = new com.vaadin.flow.component.html.Div(input);
                    wrapper.getStyle()
                            .set("width", "100%")
                            .set("display", "flex")
                            .set("align-items", "flex-start");

                    componentToAdd = wrapper;
                }

                if (field.isHideInForm()) {
                    if (enableUniversalWrapperHiding) {
                        componentToAdd.getStyle().set("visibility", "hidden");
                    } else {
                        input.getStyle().set("visibility", "hidden");
                    }
                }

                rowLayout.add(componentToAdd);
                if (span > 1) {
                    rowLayout.setColspan(componentToAdd, Math.min(span, Math.max(1, cols - currentVisCol + 1)));
                }

                currentVisCol += span;
                formComponents.put(field.getFieldName(), input);
                bindComponent(formBinder, input, field);
                if ("TEXTAREA".equalsIgnoreCase(field.getComponentType())
                        && input instanceof com.vaadin.flow.component.textfield.TextArea ta) {
                    ta.getStyle().set("resize", "vertical");
                }
            }

            while (currentVisCol <= cols) {
                com.vaadin.flow.component.textfield.TextField emptySpace = new com.vaadin.flow.component.textfield.TextField();
                emptySpace.setLabel("\u00A0"); // Paksa Vaadin render cell utuh
                emptySpace.getStyle().set("visibility", "hidden");
                rowLayout.add(emptySpace);
                rowLayout.setColspan(emptySpace, 1);
                currentVisCol++;
            }

            // Field yang disembunyikan memakai visibility:hidden, yang tetap memakan
            // ruang. Kalau seluruh field di baris ini hidden, barisnya ikut
            // disembunyikan (display:none) supaya tidak menyisakan baris kosong.
            // Komponennya tetap dibuat dan di-bind, jadi formula, LOV target dan
            // setElementValue masih menemukannya lewat formComponents.
            if (!groupFields.isEmpty() && groupFields.stream().allMatch(FieldMeta::isHideInForm)) {
                rowLayout.setVisible(false);
            }

            if (hasSubformGrid) {
                FieldMeta subformField = groupFields.stream()
                        .filter(f -> "SUBFORM_GRID".equalsIgnoreCase(f.getComponentType()))
                        .findFirst().orElse(null);
                if (subformField != null) {
                    // Tiap subform dibungkus Details sendiri supaya bisa di-collapse
                    // seperti Header. Judul panel = caption subform (label + style
                    // displayFormat: HEADING/BOLD/normal, sama seperti komponen LABEL).
                    String capText = subformField.getFieldLabel() != null ? subformField.getFieldLabel()
                            : subformField.getFieldName();
                    com.vaadin.flow.component.html.Span capSpan = new com.vaadin.flow.component.html.Span(
                            capText != null ? capText : "");
                    String capStyle = subformField.getDisplayFormat();
                    if ("HEADING".equalsIgnoreCase(capStyle)) {
                        capSpan.getStyle().set("font-size", "1.05em").set("font-weight", "700");
                    } else if ("BOLD".equalsIgnoreCase(capStyle)) {
                        capSpan.getStyle().set("font-weight", "600");
                    }
                    com.vaadin.flow.component.details.Details subformDetails = new com.vaadin.flow.component.details.Details(
                            capSpan, rowLayout);
                    subformDetails.setOpened(true);
                    subformDetails.setWidthFull();
                    if (subformSection != null)
                        subformSection.add(subformDetails);
                } else {
                    if (headerSection != null)
                        headerSection.add(rowLayout);
                }
            } else {
                formLayout.add(rowLayout);
            }
        }

        // Assemble collapsible header + subform section
        if (hasSubformGrid) {
            com.vaadin.flow.component.details.Details headerDetails = new com.vaadin.flow.component.details.Details(
                    "Header", headerSection);
            headerDetails.setOpened(true);
            headerDetails.setWidthFull();
            // headerDetails.getStyle()
            // .set("border", "0px solid var(--lumo-contrast-20pct)")
            // .set("border-radius", "var(--lumo-border-radius-m)")
            // .set("padding", "0 var(--lumo-space-s)");
            formLayout.add(headerDetails);
            formLayout.add(subformSection);
        }

        // 2. Setup cascading listeners and initial/static/query filters
        for (FieldMeta field : formDef.getFields()) {
            if (field.getFilters() != null) {
                for (FieldFilterMeta filter : field.getFilters()) {
                    Component targetComponent = formComponents.get(field.getFieldName());
                    if (targetComponent == null)
                        continue;

                    if ("FIELD".equalsIgnoreCase(filter.getSourceType())) {
                        String sourceFieldName = filter.getSourceName();
                        String lookupKey = sourceFieldName;
                        if (lookupKey != null
                                && (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header."))) {
                            lookupKey = lookupKey.replaceAll("[\"']", "")
                                    .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                        }
                        Component sourceComponent = lookupKey != null ? formComponents.get(lookupKey) : null;
                        if (sourceComponent == null && sourceFieldName != null)
                            sourceComponent = formComponents.get(sourceFieldName);
                        if (sourceComponent == null
                                && ("unique".equalsIgnoreCase(lookupKey) || "isunique".equalsIgnoreCase(lookupKey))) {
                            sourceComponent = formComponents.get("unique");
                            if (sourceComponent == null)
                                sourceComponent = formComponents.get("isunique");
                        }
                        if (sourceComponent instanceof com.vaadin.flow.component.HasValue) {
                            @SuppressWarnings("unchecked")
                            com.vaadin.flow.component.HasValue<?, Object> hasValueSource = (com.vaadin.flow.component.HasValue<?, Object>) sourceComponent;
                            hasValueSource.addValueChangeListener(event -> {
                                Object newValue = event.getValue();
                                com.vaadinerp.components.FilterCondition condition = new com.vaadinerp.components.FilterCondition(
                                        String.valueOf(filter.getId()), filter.getFilterColumn(), newValue,
                                        filter.getLogicalOperator(), filter.getComparisonOperator());
                                applyFilterToComponent(targetComponent, condition);
                            });
                            // Apply initial value immediately -- juga saat masih kosong, supaya LOV
                            // tidak menampilkan data sebelum sumbernya diisi.
                            Object initVal = hasValueSource.getValue();
                            com.vaadinerp.components.FilterCondition condition = new com.vaadinerp.components.FilterCondition(
                                    String.valueOf(filter.getId()), filter.getFilterColumn(), initVal,
                                    filter.getLogicalOperator(), filter.getComparisonOperator());
                            applyFilterToComponent(targetComponent, condition);
                        } else {
                            Map<String, Object> currentRecordData = formBinder != null ? formBinder.getBean() : null;
                            Object fallbackVal = filter.getSourceName();
                            if (currentRecordData != null && lookupKey != null
                                    && currentRecordData.containsKey(lookupKey)) {
                                fallbackVal = currentRecordData.get(lookupKey);
                            }
                            com.vaadinerp.components.FilterCondition condition = new com.vaadinerp.components.FilterCondition(
                                    String.valueOf(filter.getId()), filter.getFilterColumn(), fallbackVal,
                                    filter.getLogicalOperator(), filter.getComparisonOperator());
                            applyFilterToComponent(targetComponent, condition);
                        }
                    } else if ("STATIC".equalsIgnoreCase(filter.getSourceType())) {
                        Object staticVal = filter.getSourceName();
                        String lookupKey = staticVal != null ? staticVal.toString() : "";
                        // Resolve kata kunci khusus terlebih dahulu
                        staticVal = dynamicDataService.resolveFilterKeyword(staticVal);
                        if (staticVal != null && staticVal != filter.getSourceName()
                                && !staticVal.equals(filter.getSourceName())) {
                            // sudah di-resolve ke nilai khusus, langsung pakai
                        } else if (lookupKey.startsWith("header.") || lookupKey.startsWith("\"header.")) {
                            lookupKey = lookupKey.replaceAll("[\"']", "")
                                    .substring(lookupKey.indexOf("header.") + "header.".length()).trim();
                            Component sc = formComponents.get(lookupKey);
                            if (sc == null && ("unique".equalsIgnoreCase(lookupKey)
                                    || "isunique".equalsIgnoreCase(lookupKey))) {
                                sc = formComponents.get("unique");
                                if (sc == null)
                                    sc = formComponents.get("isunique");
                            }
                            Map<String, Object> currentRecordData = formBinder != null ? formBinder.getBean() : null;
                            if (sc instanceof com.vaadin.flow.component.HasValue<?, ?> hv) {
                                staticVal = hv.getValue();
                            } else if (currentRecordData != null && currentRecordData.containsKey(lookupKey)) {
                                staticVal = currentRecordData.get(lookupKey);
                            }
                        }
                        com.vaadinerp.components.FilterCondition condition = new com.vaadinerp.components.FilterCondition(
                                String.valueOf(filter.getId()), filter.getFilterColumn(), staticVal,
                                filter.getLogicalOperator(), filter.getComparisonOperator());
                        applyFilterToComponent(targetComponent, condition);

                    } else if ("QUERY".equalsIgnoreCase(filter.getSourceType())) {
                        String paramName = filter.getSourceName();
                        if (queryParameters != null && queryParameters.getParameters().containsKey(paramName)) {
                            java.util.List<String> vals = queryParameters.getParameters().get(paramName);
                            if (vals != null && !vals.isEmpty()) {
                                com.vaadinerp.components.FilterCondition condition = new com.vaadinerp.components.FilterCondition(
                                        String.valueOf(filter.getId()), filter.getFilterColumn(), vals.get(0),
                                        filter.getLogicalOperator(), filter.getComparisonOperator());
                                applyFilterToComponent(targetComponent, condition);
                            }
                        }
                    }
                }
            }
        }

        loadOnChangeActions(formDef);

        // Setup cascading from parent fields to SubformGrid fields
        for (FieldMeta field : formDef.getFields()) {
            Component sourceComponent = formComponents.get(field.getFieldName());
            if (sourceComponent instanceof com.vaadin.flow.component.HasValue) {
                @SuppressWarnings("unchecked")
                com.vaadin.flow.component.HasValue<?, Object> hasValueSource = (com.vaadin.flow.component.HasValue<?, Object>) sourceComponent;
                hasValueSource.addValueChangeListener(event -> {
                    Object newValue = event.getValue();
                    for (Component comp : formComponents.values()) {
                        if (comp instanceof SubformGridField) {
                            ((SubformGridField) comp).setParentFieldValue(field.getFieldName(), event.getOldValue(), newValue,
                                    event.isFromClient());
                        }
                    }
                    // Hanya perubahan dari user yang memicu ON_CHANGE. Nilai yang ditulis server
                    // (formula, isian target LOV, setElementValue dari script) sengaja diabaikan
                    // supaya tidak terjadi pemicuan berantai.
                    if (event.isFromClient()) {
                        runOnChangeActions(field.getFieldName());
                    }
                });
            }
        }

        // LOV Switch untuk field di header (sumber: field header lain). Juga jalan saat
        // record dimuat (event bukan dari user) supaya LOV & labelnya sudah benar; nilai
        // lama hanya dikosongkan kalau user sendiri yang mengganti sumbernya.
        for (FieldMeta field : formDef.getFields()) {
            com.vaadinerp.components.ComponentFactory.LovSwitch sw = com.vaadinerp.components.ComponentFactory
                    .lovSwitchOf(field);
            if (sw == null || (!sw.isScript() && !sw.fromHeader())) {
                continue;
            }
            Component targetComp = formComponents.get(field.getFieldName());
            if (!(targetComp instanceof com.vaadin.flow.component.HasValue)) {
                continue;
            }
            // Mode script bisa membaca field header mana pun, jadi semuanya jadi pemicu
            // (kecuali field itu sendiri dan subform, yang nilainya berubah tiap baris diedit).
            for (Map.Entry<String, Component> entry : formComponents.entrySet()) {
                Component trigger = entry.getValue();
                if (trigger == targetComp || trigger instanceof SubformGridField
                        || !(trigger instanceof com.vaadin.flow.component.HasValue)
                        || (!sw.isScript() && !entry.getKey().equalsIgnoreCase(sw.sourceField()))) {
                    continue;
                }
                String triggerName = entry.getKey();
                @SuppressWarnings("unchecked")
                com.vaadin.flow.component.HasValue<?, Object> source = (com.vaadin.flow.component.HasValue<?, Object>) trigger;
                source.addValueChangeListener(ev -> {
                    // Salinan bean dengan nilai baru, supaya tidak bergantung pada urutan listener binder.
                    Map<String, Object> header = formBinder.getBean() != null ? new HashMap<>(formBinder.getBean())
                            : new HashMap<>();
                    putValueCaseInsensitive(header, triggerName, ev.getValue());
                    String lov = com.vaadinerp.components.ComponentFactory.resolveLovCode(field, sw, header, null);
                    if (com.vaadinerp.components.ComponentFactory.switchLov(targetComp, lov, dynamicDataService)
                            && ev.isFromClient()) {
                        com.vaadin.flow.component.HasValue<?, ?> target = (com.vaadin.flow.component.HasValue<?, ?>) targetComp;
                        if (!target.isEmpty()) {
                            target.clear();
                        }
                    }
                });
            }
        }

        // 4. Preset field values from URL query parameters (memicu cascading secara
        // otomatis)
        if (queryParameters != null && !queryParameters.getParameters().isEmpty()) {
            Map<String, Object> bean = formBinder.getBean();
            if (bean == null) {
                bean = new HashMap<>();
                formBinder.setBean(bean);
            }
            for (Map.Entry<String, java.util.List<String>> entry : queryParameters.getParameters().entrySet()) {
                String fieldName = entry.getKey();
                Component comp = formComponents.get(fieldName);
                if (comp instanceof com.vaadin.flow.component.HasValue && entry.getValue() != null
                        && !entry.getValue().isEmpty()) {
                    presetFieldFromQuery(comp, entry.getValue().get(0));
                }
            }
        }
    }

    private void buildInlineEditingGrid(FormMeta formDef) {
        if (gridDoubleClickReg != null)
            gridDoubleClickReg.remove();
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
        if (gridSelectAllReg != null)
            gridSelectAllReg.remove();
        if (gridSortReg != null)
            gridSortReg.remove();

        com.vaadinerp.components.StandardGridUtils.cleanGridBeforeRebuild(grid);
        // grid.setSelectionMode(Grid.SelectionMode.MULTI);

        columnToFieldNameMap.clear(); // reset mapping setiap kali grid dibangun ulang
        colGetterMap.clear();

        // 1. Konfigurasi Toolbar Grid
        gridToolbar.removeAll();
        gridToolbar.setWidthFull();
        gridToolbar.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);

        com.vaadin.flow.component.html.H4 sectionTitle = new com.vaadin.flow.component.html.H4("");
        sectionTitle.getStyle().set("margin", "0");
        sectionTitle.getStyle().set("flex-grow", "1");

        Button btnResetGridToolbar = new com.vaadinerp.components.SafeButton("Reset Layout Grid",
                VaadinIcon.ROTATE_LEFT.create());
        btnResetGridToolbar.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY,
                com.vaadin.flow.component.button.ButtonVariant.LUMO_SMALL);
        btnResetGridToolbar.addClickListener(e -> {
            dynamicDataService.resetUserGridOrder(currentFormCode, "mainGrid");
            dynamicDataService.resetUserGridOrder(currentFormCode, GRID_WIDTHS_ID);
            buildInlineEditingGrid(formDef);
            Notification.show("Grid layout reset to default!", 2000, Notification.Position.BOTTOM_END);
        });

        // Clear Filter tidak membangun ulang grid, jadi centang, sort, freeze, dan lebar kolom tetap.
        filterResets.clear();
        Button btnClearFilter = new com.vaadinerp.components.SafeButton("Clear Filter",
                VaadinIcon.CLOSE_CIRCLE_O.create());
        btnClearFilter.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY,
                com.vaadin.flow.component.button.ButtonVariant.LUMO_SMALL);
        btnClearFilter.addClickListener(e -> {
            boolean changed = GridFilterReset.run(filterValues, linkFilters, filterResets);
            // Hasil sama dan sudah di halaman pertama: tidak perlu query ulang
            if (!changed && (paginationBar == null || paginationBar.getOffset() == 0))
                return;
            if (paginationBar != null)
                paginationBar.resetPage();
            applyFilters();
        });

        com.vaadin.flow.component.html.Anchor btnExportExcel = com.vaadinerp.components.StandardGridUtils
                .createExportExcelButton(grid, currentFormCode != null ? currentFormCode + "_export" : "data_export",
                        colGetterMap,
                        () -> com.vaadinerp.service.XlsxExport.allRows(
                                () -> dynamicDataService.countGridData(currentFormDef, effectiveFilters()),
                                max -> dynamicDataService.fetchGridDataPaged(currentFormDef, 0, max,
                                        effectiveFilters(), currentSortField, currentSortDir)));

        com.vaadin.flow.component.checkbox.Checkbox cbPilihSemuaHalIni = new com.vaadin.flow.component.checkbox.Checkbox();
        com.vaadin.flow.component.html.Span lblPilihSemuaHalIni = new com.vaadin.flow.component.html.Span(
                "Select All (This Page)");
        lblPilihSemuaHalIni.getStyle().set("font-size", "var(--lumo-font-size-s)").set("font-weight", "500")
                .set("cursor", "pointer").set("user-select", "none").set("white-space", "nowrap");
        lblPilihSemuaHalIni.addClickListener(
                e -> cbPilihSemuaHalIni.setValue(!Boolean.TRUE.equals(cbPilihSemuaHalIni.getValue())));

        HorizontalLayout boxHalIni = new HorizontalLayout(cbPilihSemuaHalIni, lblPilihSemuaHalIni);
        boxHalIni.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        boxHalIni.setSpacing(false);
        boxHalIni.getStyle().set("gap", "4px").set("margin-left", "10px");

        com.vaadin.flow.component.checkbox.Checkbox cbPilihSemua = new com.vaadin.flow.component.checkbox.Checkbox();
        com.vaadin.flow.component.html.Span lblPilihSemua = new com.vaadin.flow.component.html.Span("Select All");
        lblPilihSemua.getStyle().set("font-size", "var(--lumo-font-size-s)").set("font-weight", "500")
                .set("cursor", "pointer").set("user-select", "none").set("white-space", "nowrap");
        lblPilihSemua.addClickListener(e -> cbPilihSemua.setValue(!Boolean.TRUE.equals(cbPilihSemua.getValue())));

        HorizontalLayout boxAll = new HorizontalLayout(cbPilihSemua, lblPilihSemua);
        boxAll.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        boxAll.setSpacing(false);
        boxAll.getStyle().set("gap", "4px").set("margin-left", "12px");

        cbPilihSemuaHalIni.addValueChangeListener(e -> {
            if (e.isFromClient() && currentFormDef != null) {
                if (Boolean.TRUE.equals(e.getValue())) {
                    int offset = paginationBar != null ? paginationBar.getOffset() : 0;
                    int limit = paginationBar != null ? paginationBar.getLimit() : 1000;
                    java.util.List<Map<String, Object>> pageItems = dynamicDataService.fetchGridDataPaged(
                            currentFormDef, offset, limit, effectiveFilters(), currentSortField, currentSortDir);
                    grid.asMultiSelect().select(pageItems);
                    Notification.show("Selected " + pageItems.size() + " rows on this page.", 1500,
                            Notification.Position.BOTTOM_END);
                } else {
                    if (!cbPilihSemua.getValue()) {
                        grid.deselectAll();
                    } else {
                        cbPilihSemua.setValue(false);
                        grid.deselectAll();
                    }
                }
            }
        });

        cbPilihSemua.addValueChangeListener(e -> {
            if (e.isFromClient() && currentFormDef != null) {
                if (Boolean.TRUE.equals(e.getValue())) {
                    java.util.List<Map<String, Object>> allItems = dynamicDataService.fetchGridDataPaged(
                            currentFormDef, 0, Integer.MAX_VALUE, effectiveFilters(), currentSortField, currentSortDir);
                    grid.asMultiSelect().select(allItems);
                    cbPilihSemuaHalIni.setValue(true);
                    Notification.show("Selected all " + allItems.size() + " rows.", 2000,
                            Notification.Position.BOTTOM_END);
                } else {
                    cbPilihSemuaHalIni.setValue(false);
                    grid.deselectAll();
                }
            }
        });

        Button btnClearSelection = new Button("Clear Selection", e -> grid.deselectAll());
        btnClearSelection.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY,
                com.vaadin.flow.component.button.ButtonVariant.LUMO_SMALL);
        java.util.function.IntConsumer showSelectedCount = count -> {
            btnClearSelection.setText(count > 0 ? "Clear Selection (" + count + ")" : "Clear Selection");
            btnClearSelection.setEnabled(count > 0);
        };
        showSelectedCount.accept(grid.getSelectedItems().size());

        gridSelectAllReg = grid.addSelectionListener(e -> {
            int count = e.getAllSelectedItems().size();
            showSelectedCount.accept(count);
            if (count == 0) {
                cbPilihSemuaHalIni.setValue(false);
                cbPilihSemua.setValue(false);
            }
        });

        gridToolbar.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        gridToolbar.getStyle().set("flex-wrap", "nowrap").set("overflow-x", "auto");
        gridToolbar.add(sectionTitle, boxHalIni, boxAll, btnClearSelection, btnClearFilter, btnExportExcel,
                btnResetGridToolbar);

        // Double Click Listener to load data into form and switch tab
        auth = securityService != null
                && currentFormCode != null
                        ? securityService.getAuthorityForMenu(authorityMenuCode != null ? authorityMenuCode : currentFormCode)
                        : com.vaadinerp.components.StandardActionToolbar.MenuAccessAuthority.fullAccess();

        gridDoubleClickReg = grid.addItemDoubleClickListener(event -> {
            if (auth.canEdit) {
                loadAndEditData(event.getItem());
            } else if (auth.canAccessScreen) {
                loadAndViewData(event.getItem());
            } else {
                Notification.show("You do not have permission to open this record", 3000,
                        Notification.Position.MIDDLE);
            }
        });

        // LinkedHashMap to hold columns for Header Filter Row
        java.util.Map<String, Grid.Column<Map<String, Object>>> columnsMap = new java.util.LinkedHashMap<>();

        // Urutkan field berdasarkan colOrder (kalau ada), supaya urutan kolom
        // saat render awal mengikuti urutan yang sudah pernah disimpan dari reorder
        // sebelumnya.
        java.util.List<FieldMeta> sortedFields = new java.util.ArrayList<>(formDef.getFields());
        sortedFields.sort((f1, f2) -> {
            Integer o1 = f1.getColOrder() != null ? f1.getColOrder() : Integer.MAX_VALUE;
            Integer o2 = f2.getColOrder() != null ? f2.getColOrder() : Integer.MAX_VALUE;
            return o1.compareTo(o2);
        });

        for (FieldMeta field : sortedFields) {
            if (field.isShowInGrid()) {
                String fieldName = field.getFieldName();
                String lovCode = field.getLovCode();
                if (lovCode != null && !lovCode.trim().isEmpty()) {
                    fieldNameToLovCodeMap.put(fieldName, lovCode);
                }

                com.vaadinerp.components.ComponentFactory.LovSwitch lovSwitch = com.vaadinerp.components.ComponentFactory
                        .lovSwitchOf(field);
                java.util.function.Function<Map<String, Object>, String> valueGetter = map -> {
                    // _label dihitung batch dari lov_code default, jadi tidak berlaku untuk LOV Switch.
                    if (lovSwitch == null && lovCode != null && !lovCode.trim().isEmpty()) {
                        Object labelObj = getValueCaseInsensitive(map, fieldName + "_label");
                        if (labelObj != null && !labelObj.toString().trim().isEmpty()) {
                            return labelObj.toString();
                        }
                    }
                    Object valObj = getValueCaseInsensitive(map, fieldName);
                    // ponytail: field ber-switch di-resolve per baris (label dicache per LOV, tapi baris
                    // pertama tiap id tetap 1 query). Batch per LOV di fetchGridDataPaged kalau History-nya besar.
                    // Baris History = record header, jadi dia sendiri yang jadi "header".
                    String lovForRow = lovSwitch == null ? lovCode
                            : com.vaadinerp.components.ComponentFactory.resolveLovCode(field, lovSwitch, map, null);
                    String formatted = com.vaadinerp.components.ComponentFactory.formatFieldValueWithLov(field,
                            lovForRow, valObj, dynamicDataService);
                    return formatted != null ? formatted : "";
                };
                Grid.Column<Map<String, Object>> col;
                if (field.getHyperlinkTargetForm() != null && !field.getHyperlinkTargetForm().isBlank()) {
                    col = grid.addColumn(new com.vaadin.flow.data.renderer.ComponentRenderer<>(map -> {
                        String text = valueGetter.apply(map);
                        if (text == null || text.isBlank())
                            return new com.vaadin.flow.component.html.Span();

                        com.vaadin.flow.component.html.Span link = new com.vaadin.flow.component.html.Span(text);
                        link.getStyle().set("color", "var(--lumo-primary-color)");
                        link.getStyle().set("cursor", "pointer");
                        link.getStyle().set("text-decoration", "underline");

                        link.addClickListener(e -> {
                            java.util.Map<String, Object> extra = new java.util.HashMap<>();
                            String targetForm = field.getHyperlinkTargetForm();

                            // parse JSON mapping
                            String mappingJson = field.getHyperlinkFilterMapping();
                            if (mappingJson != null && !mappingJson.isBlank()) {
                                try {
                                    com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                                    java.util.Map<String, String> mapConfig = mapper.readValue(mappingJson,
                                            new com.fasterxml.jackson.core.type.TypeReference<java.util.Map<String, String>>() {
                                            });
                                    for (java.util.Map.Entry<String, String> entry : mapConfig.entrySet()) {
                                        String k = entry.getKey();
                                        String v = entry.getValue();
                                        if (v != null) {
                                            if (v.startsWith("row.")) {
                                                String rowCol = v.substring(4);
                                                Object rowVal = getValueCaseInsensitive(map, rowCol);
                                                extra.put(k, rowVal);
                                            } else {
                                                if ("_TAB_TITLE".equals(k)) {
                                                    String titleStr = v;
                                                    java.util.regex.Matcher m = java.util.regex.Pattern
                                                            .compile("\\{row\\.([a-zA-Z0-9_\\.]+)\\}")
                                                            .matcher(titleStr);
                                                    while (m.find()) {
                                                        String colName = m.group(1);
                                                        Object rowVal = getValueCaseInsensitive(map, colName);
                                                        String replacement = rowVal != null ? rowVal.toString() : "";
                                                        titleStr = titleStr.replace(m.group(0), replacement);
                                                    }
                                                    extra.put(k, titleStr);
                                                } else {
                                                    extra.put(k, v); // static
                                                }
                                            }
                                        }
                                    }
                                } catch (Exception ex) {
                                    ex.printStackTrace();
                                }
                            }

                            com.vaadin.flow.component.Component comp = GenericFormView.this;
                            com.vaadinerp.views.PortalView portal = null;
                            while (comp != null) {
                                if (comp instanceof com.vaadinerp.views.PortalView pv) {
                                    portal = pv;
                                    break;
                                }
                                comp = comp.getParent().orElse(null);
                            }
                            if (portal == null) {
                                com.vaadin.flow.component.UI ui = com.vaadin.flow.component.UI.getCurrent();
                                if (ui != null) {
                                    for (com.vaadin.flow.component.Component c : ui.getChildren().toList()) {
                                        if (c instanceof com.vaadinerp.views.PortalView pv) {
                                            portal = pv;
                                            break;
                                        }
                                    }
                                }
                            }
                            if (portal != null) {
                                String finalTabTitle = targetForm;
                                if (extra.containsKey("_TAB_TITLE")) {
                                    finalTabTitle = extra.get("_TAB_TITLE").toString();
                                }
                                String uniqueTabId = targetForm + "_" + map.get("id");
                                extra.put("_TAB_ID", uniqueTabId);
                                portal.openTabByCode(targetForm, uniqueTabId, finalTabTitle, extra);
                            } else {
                                com.vaadin.flow.component.notification.Notification.show(
                                        "Cannot find PortalView to open Tab", 3000,
                                        com.vaadin.flow.component.notification.Notification.Position.MIDDLE);
                            }
                        });
                        return link;
                    }));
                } else {
                    col = grid.addColumn(valueGetter::apply);
                }

                col.setHeader(field.getFieldLabel())
                        .setAutoWidth(true)
                        .setFlexGrow(1)
                        .setResizable(true)
                        .setKey(fieldName); // setKey supaya bisa diakses ulang kalau perlu

                String fType = field.getComponentType() != null ? field.getComponentType().toUpperCase() : "";
                if ("INTBOX".equals(fType) || "DECIMALBOX".equals(fType)) {
                    col.setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
                }

                colGetterMap.put(col, valueGetter);

                // Setup Comparator for Sorting
                col.setComparator((map1, map2) -> {
                    if (lovCode != null && !lovCode.trim().isEmpty()) {
                        Object lbl1 = getValueCaseInsensitive(map1, fieldName + "_label");
                        Object lbl2 = getValueCaseInsensitive(map2, fieldName + "_label");
                        String s1 = "";
                        if (lbl1 != null && !lbl1.toString().trim().isEmpty()) {
                            s1 = lbl1.toString();
                        } else {
                            Object val1 = getValueCaseInsensitive(map1, fieldName);
                            s1 = (val1 != null) ? getLovDisplayLabel(lovCode, val1.toString()) : "";
                        }

                        String s2 = "";
                        if (lbl2 != null && !lbl2.toString().trim().isEmpty()) {
                            s2 = lbl2.toString();
                        } else {
                            Object val2 = getValueCaseInsensitive(map2, fieldName);
                            s2 = (val2 != null) ? getLovDisplayLabel(lovCode, val2.toString()) : "";
                        }
                        return s1.compareToIgnoreCase(s2);
                    }

                    Object val1 = getValueCaseInsensitive(map1, fieldName);
                    Object val2 = getValueCaseInsensitive(map2, fieldName);
                    if (val1 == null && val2 == null)
                        return 0;
                    if (val1 == null)
                        return -1;
                    if (val2 == null)
                        return 1;
                    if (val1 instanceof Comparable && val2 instanceof Comparable) {
                        @SuppressWarnings("unchecked")
                        Comparable<Object> comp1 = (Comparable<Object>) val1;
                        return comp1.compareTo(val2);
                    }
                    return val1.toString().compareTo(val2.toString());
                });
                col.setSortable(field.isSortable());

                columnsMap.put(fieldName, col);
                columnToFieldNameMap.put(col, fieldName); // <-- daftarkan mapping untuk reorder
            }
        }

        // 2. Setup Header Filter Row (Pencarian per kolom)
        com.vaadin.flow.component.grid.HeaderRow filterRow = grid.appendHeaderRow();
        columnsMap.forEach((fieldName, col) -> {
            FilterCriteria criteria = new FilterCriteria();
            filterValues.put(fieldName, criteria);

            com.vaadinerp.meta.FieldMeta field = formDef.getFields().stream()
                    .filter(f -> f.getFieldName().equals(fieldName)).findFirst().orElse(null);
            boolean isBoolean = field != null && ("CHECKBOX".equalsIgnoreCase(field.getComponentType())
                    || "YN".equalsIgnoreCase(field.getLovCode()) || "Y/N".equalsIgnoreCase(field.getLovCode()));
            String compType = field != null && field.getComponentType() != null ? field.getComponentType().toUpperCase()
                    : "";
            boolean isDate = "DATEBOX".equals(compType) || "DATETIMEBOX".equals(compType);

            if (isBoolean) {
                com.vaadin.flow.component.combobox.ComboBox<String> filterCombo = new com.vaadin.flow.component.combobox.ComboBox<>();
                filterCombo.setItems("Y", "N");
                filterCombo.setClearButtonVisible(true);
                filterCombo.setPlaceholder("Filter...");
                filterCombo.setWidthFull();
                filterCombo.getElement().getThemeList().add("small");

                Button filterButton = new Button(com.vaadin.flow.component.icon.VaadinIcon.FILTER.create());
                filterButton.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY_INLINE);
                filterButton.getStyle().set("cursor", "pointer");
                filterButton.getElement().setProperty("title", "Equals");
                filterCombo.setPrefixComponent(filterButton);

                criteria.operator = "Equals";
                filterResets.put(fieldName, () -> {
                    filterCombo.clear();
                    criteria.operator = "Equals";
                    criteria.value = "";
                });

                filterCombo.addValueChangeListener(e -> {
                    if (e.isFromClient()) {
                        criteria.operator = "Equals"; // sesuai kontrol, bukan sisa saringan dari link
                        if ("Y".equals(e.getValue())) {
                            criteria.value = "true";
                        } else if ("N".equals(e.getValue())) {
                            criteria.value = "false";
                        } else {
                            criteria.value = "";
                        }
                        if (paginationBar != null)
                            paginationBar.resetPage();
                        applyFilters();
                    }
                });

                filterRow.getCell(col).setComponent(filterCombo);
            } else if (isDate) {
                criteria.operator = com.vaadinerp.components.StandardGridUtils.DATE_OP_EQUALS;
                filterRow.getCell(col).setComponent(com.vaadinerp.components.StandardGridUtils.buildDateFilterCell(
                        op -> criteria.operator = op,
                        v -> criteria.value = v,
                        () -> {
                            if (paginationBar != null)
                                paginationBar.resetPage();
                            applyFilters();
                        },
                        reset -> filterResets.put(fieldName, reset)));
            } else {
                TextField filterField = new TextField();
                filterField.setPlaceholder("Filter...");
                filterField.setValueChangeMode(com.vaadin.flow.data.value.ValueChangeMode.EAGER);
                filterField.setWidthFull();
                filterField.addThemeVariants(com.vaadin.flow.component.textfield.TextFieldVariant.LUMO_SMALL);

                // Buat icon filter sebagai prefix di TextField
                Button filterButton = new Button(com.vaadin.flow.component.icon.VaadinIcon.FILTER.create());
                filterButton.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY_INLINE);
                filterButton.getStyle().set("cursor", "pointer");
                filterButton.getElement().setProperty("title", "Contains"); // tooltip default
                filterField.setPrefixComponent(filterButton);

                // Menu popup ketika icon diklik
                com.vaadin.flow.component.contextmenu.ContextMenu contextMenu = new com.vaadin.flow.component.contextmenu.ContextMenu(
                        filterButton);
                contextMenu.setOpenOnClick(true);

                Runnable applyOperatorUI = () -> {
                    String op = criteria.operator;
                    filterButton.getElement().setProperty("title", op); // Update tooltip
                    boolean needsInput = !("Blank".equals(op) || "Not blank".equals(op));
                    if (!needsInput) {
                        filterField.setValue("");
                        filterField.setPlaceholder(op); // Tampilkan info Blank/Not blank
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

                com.vaadin.flow.component.ComponentEventListener<com.vaadin.flow.component.ClickEvent<com.vaadin.flow.component.contextmenu.MenuItem>> listener = event -> {
                    if (event.getSource().getText() != null) {
                        criteria.operator = event.getSource().getText();
                        applyOperatorUI.run();
                        if (paginationBar != null)
                            paginationBar.resetPage();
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
                    if (e.isFromClient()) {
                        // Operator yang tampil di kontrol; saringan dari link tidak mengubah tampilan itu
                        criteria.operator = filterButton.getElement().getProperty("title");
                        criteria.value = e.getValue();
                        if (paginationBar != null)
                            paginationBar.resetPage();
                        applyFilters();
                    }
                });

                filterRow.getCell(col).setComponent(filterField);
            }
        });

        // 3. Konfigurasi Drag and Drop untuk Row Reordering
        grid.setRowsDraggable(true);

        gridDragStartReg = grid.addDragStartListener(event -> {
            if (!event.getDraggedItems().isEmpty()) {
                draggedItem = event.getDraggedItems().get(0);
                grid.setDropMode(GridDropMode.BETWEEN);
            }
        });

        gridDropReg = grid.addDropListener(event -> {
            Map<String, Object> targetItem = event.getDropTargetItem().orElse(null);
            if (targetItem != null && draggedItem != null && targetItem != draggedItem) {
                int indexDragged = findIndexByReference(allGridItems, draggedItem);
                int indexTarget = findIndexByReference(allGridItems, targetItem);

                if (indexDragged >= 0 && indexTarget >= 0) {
                    allGridItems.remove(indexDragged);
                    int newIndex = findIndexByReference(allGridItems, targetItem);
                    if (event.getDropLocation() == GridDropLocation.BELOW) {
                        allGridItems.add(newIndex + 1, draggedItem);
                    } else {
                        allGridItems.add(newIndex, draggedItem);
                    }
                    updateGridDataProvider();
                }
            }
            draggedItem = null;
        });

        gridDragEndReg = grid.addDragEndListener(event -> {
            draggedItem = null;
            grid.setDropMode(null);
        });

        gridSortReg = grid.addSortListener(event -> {
            if (!event.getSortOrder().isEmpty()) {
                com.vaadin.flow.component.grid.GridSortOrder<Map<String, Object>> order = event.getSortOrder().get(0);
                if (order.getSorted().getKey() != null) {
                    currentSortField = order.getSorted().getKey();
                    currentSortDir = order.getDirection() == com.vaadin.flow.data.provider.SortDirection.DESCENDING
                            ? "DESC"
                            : "ASC";
                    if (paginationBar != null)
                        paginationBar.resetPage();
                    applyFilters();
                }
            } else {
                currentSortField = null;
                currentSortDir = null;
                if (paginationBar != null)
                    paginationBar.resetPage();
                applyFilters();
            }
        });

        // ====== 4. AKTIFKAN COLUMN REORDERING (Drag-and-drop GESER KOLOM) ======
        grid.setColumnReorderingAllowed(true);

        // =========================================================================

        // Set Grid Items dari database
        refreshGridData(formDef);

        // Terapkan preferensi urutan kolom per user jika ada
        java.util.List<String> userOrder = dynamicDataService.getUserGridOrder(currentFormCode, "mainGrid");
        com.vaadinerp.components.StandardGridUtils.applySafeColumnOrder(grid, columnToFieldNameMap, userOrder);

        // Listener dipasang SETELAH applySafeColumnOrder agar tidak tertrigger saat
        // loading awal
        gridColReorderReg = grid.addColumnReorderListener(event -> {
            java.util.List<Grid.Column<Map<String, Object>>> newOrder = event.getColumns();
            java.util.List<String> orderedFieldNames = new java.util.ArrayList<>();
            for (Grid.Column<Map<String, Object>> col : newOrder) {
                String fieldName = columnToFieldNameMap.get(col);
                if (fieldName != null) {
                    orderedFieldNames.add(fieldName);
                }
            }
            try {
                dynamicDataService.saveUserGridOrder(currentFormCode, "mainGrid", orderedFieldNames);
                Notification.show("Column order saved", 1500, Notification.Position.BOTTOM_END);
            } catch (Exception ex) {
                Notification.show("Failed to save column order: " + ex.getMessage(),
                        3000, Notification.Position.MIDDLE);
            }
        });

        // Lebar kolom tersimpan user (opsional: tanpa data tersimpan, kolom tetap autoWidth seperti sebelumnya).
        savedColWidths.clear();
        savedColWidths.putAll(com.vaadinerp.components.StandardGridUtils
                .parseColumnWidths(dynamicDataService.getUserGridOrder(currentFormCode, GRID_WIDTHS_ID)));
        com.vaadinerp.components.StandardGridUtils.applyColumnWidths(columnToFieldNameMap, savedColWidths);
        gridColResizeReg = grid.addColumnResizeListener(event -> {
            Grid.Column<Map<String, Object>> resized = event.getResizedColumn();
            String fieldName = resized != null ? columnToFieldNameMap.get(resized) : null;
            Integer px = resized != null
                    ? com.vaadinerp.components.StandardGridUtils.columnWidthPx(resized.getWidth())
                    : null;
            if (fieldName == null || px == null) {
                return;
            }
            savedColWidths.put(fieldName, px);
            dynamicDataService.saveUserGridOrder(currentFormCode, GRID_WIDTHS_ID,
                    com.vaadinerp.components.StandardGridUtils.formatColumnWidths(savedColWidths));
        });

        com.vaadinerp.components.StandardGridUtils.attachSelectAllHeader(grid, () -> {
            if (currentFormDef == null)
                return java.util.Collections.emptyList();
            int offset = paginationBar != null ? paginationBar.getOffset() : 0;
            int limit = paginationBar != null ? paginationBar.getLimit() : 1000;
            return dynamicDataService.fetchGridDataPaged(currentFormDef, offset, limit, effectiveFilters(), currentSortField,
                    currentSortDir);
        });

        // ====== 5. FITUR EXPANDABLE ROW (SUBFORM PREVIEW) ======
        java.util.List<FieldMeta> subformFields = formDef.getFields().stream()
                .filter(f -> "SUBFORM_GRID".equalsIgnoreCase(f.getComponentType()) && f.getLovCode() != null)
                .toList();

        if (!subformFields.isEmpty()) {
            grid.setDetailsVisibleOnClick(false);
            // Vaadin tidak melepas data generator renderer lama di setItemDetailsRenderer,
            // jadi pasang sekali per formDef, bukan tiap rebuild.
            if (detailsRendererFormDef != formDef) {
                detailsRendererFormDef = formDef;
                grid.setItemDetailsRenderer(new com.vaadin.flow.data.renderer.ComponentRenderer<>(item -> {
                    com.vaadin.flow.component.orderedlayout.VerticalLayout layout = new com.vaadin.flow.component.orderedlayout.VerticalLayout();
                    layout.setPadding(true);
                    layout.setSpacing(true);
                    layout.getStyle().set("background-color", "#f8fafc").set("border-bottom", "1px solid #e2e8f0")
                            .set("border-radius", "0 0 8px 8px");

                    for (FieldMeta subformField : subformFields) {
                        String detailFormId = subformField.getLovCode();
                        FormMeta detailFormMeta = formMetaRepository.findById(detailFormId).orElse(null);

                        if (detailFormMeta != null) {
                            com.vaadin.flow.component.html.H5 title = new com.vaadin.flow.component.html.H5(
                                    subformField.getFieldLabel());
                            title.getStyle().set("margin", "0").set("color", "#475569");
                            layout.add(title);

                            String pkColumn = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey()
                                    : "id";
                            Object pkValue = item.get(pkColumn);

                            java.util.List<Map<String, Object>> childData = new java.util.ArrayList<>();
                            if (pkValue != null && subformField.getFormula() != null) {
                                String childTable = (detailFormMeta.getViewTable() != null
                                        && !detailFormMeta.getViewTable().trim().isEmpty())
                                                ? detailFormMeta.getViewTable().trim()
                                                : detailFormMeta.getTableName();
                                String childFkColumn = subformField.getFormula();
                                childData = dynamicDataService.fetchDetailTableData(childTable, childFkColumn, pkValue);
                                // Label LOV satu query per LOV, bukan satu per baris. Tanpa ini tiap baris anak
                                // mencari labelnya sendiri (fetchLovRecord = 2 query); untuk LOV dari view berat
                                // seperti v_production_serial itu ~4 detik per baris (booking 38 baris ~ 2,5 menit).
                                java.util.Map<String, java.util.Set<Object>> idsByLov = new java.util.HashMap<>();
                                for (FieldMeta childF : detailFormMeta.getFields()) {
                                    if (!childF.isShowInGrid()) {
                                        continue;
                                    }
                                    for (Map<String, Object> row : childData) {
                                        String lov = com.vaadinerp.components.ComponentFactory.resolveLovCode(childF,
                                                item, row);
                                        Object v = getValueCaseInsensitive(row, childF.getFieldName());
                                        if (lov == null || lov.isBlank() || v == null || v.toString().isBlank()) {
                                            continue;
                                        }
                                        java.util.Set<Object> ids = idsByLov.computeIfAbsent(lov.trim(),
                                                k -> new java.util.HashSet<>());
                                        String s = v.toString().trim();
                                        // Id yang labelnya sudah di cache tidak di-query lagi: panel ini dibangun
                                        // ulang juga saat pindah tab atau dibuka ulang.
                                        if (s.contains(",")) {
                                            for (String part : s.split(",")) {
                                                if (!part.trim().isEmpty() && !com.vaadinerp.components.ComponentFactory
                                                        .hasCachedLovLabel(lov, part)) {
                                                    ids.add(part.trim());
                                                }
                                            }
                                        } else if (!com.vaadinerp.components.ComponentFactory.hasCachedLovLabel(lov, v)) {
                                            ids.add(v);
                                        }
                                    }
                                }
                                idsByLov.forEach((lov, ids) -> {
                                    if (!ids.isEmpty()) {
                                        com.vaadinerp.components.ComponentFactory.primeLovLabelCache(lov,
                                                dynamicDataService.fetchLovLabelsBatch(lov, ids));
                                    }
                                });
                            }

                            com.vaadin.flow.component.grid.Grid<Map<String, Object>> childGrid = new com.vaadin.flow.component.grid.Grid<>();
                            childGrid.setHeight("250px");
                            childGrid.addThemeVariants(com.vaadin.flow.component.grid.GridVariant.LUMO_COMPACT,
                                    com.vaadin.flow.component.grid.GridVariant.LUMO_ROW_STRIPES);

                            // Nomor baris seperti subform: dicocokkan per objek baris (bukan indexOf, yang
                            // membandingkan isi Map), jadi nomor tetap melekat ke barisnya saat kolom diurutkan.
                            java.util.Map<Map<String, Object>, Integer> lineNoOf = new java.util.IdentityHashMap<>();
                            for (int i = 0; i < childData.size(); i++) {
                                lineNoOf.put(childData.get(i), i + 1);
                            }
                            childGrid.addColumn(r -> {
                                Integer n = lineNoOf.get(r);
                                return n != null ? String.valueOf(n) : "";
                            }).setHeader("#").setWidth("60px").setFlexGrow(0).setSortable(false).setResizable(false)
                                    .setKey("_lineNo");

                            java.util.List<FieldMeta> sortedChildFields = new java.util.ArrayList<>(
                                    detailFormMeta.getFields());
                            sortedChildFields.sort((f1, f2) -> {
                                Integer o1 = f1.getColOrder() != null ? f1.getColOrder() : Integer.MAX_VALUE;
                                Integer o2 = f2.getColOrder() != null ? f2.getColOrder() : Integer.MAX_VALUE;
                                return o1.compareTo(o2);
                            });

                            for (FieldMeta childF : sortedChildFields) {
                                if (childF.isShowInGrid()) {
                                    com.vaadin.flow.component.grid.Grid.Column<Map<String, Object>> col = childGrid
                                            .addColumn(row -> {
                                                Object valObj = getValueCaseInsensitive(row, childF.getFieldName());
                                                // LOV Switch: header-nya baris History yang sedang dibuka (item).
                                                String formatted = com.vaadinerp.components.ComponentFactory
                                                        .formatFieldValueWithLov(childF,
                                                                com.vaadinerp.components.ComponentFactory
                                                                        .resolveLovCode(childF, item, row),
                                                                valObj, dynamicDataService);
                                                return formatted != null ? formatted : "";
                                            }).setHeader(childF.getFieldLabel()).setAutoWidth(true).setResizable(true);

                                    String fType = childF.getComponentType() != null
                                            ? childF.getComponentType().toUpperCase()
                                            : "";
                                    if ("INTBOX".equals(fType) || "DECIMALBOX".equals(fType)) {
                                        col.setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
                                    }
                                }
                            }

                            childGrid.setItems(childData);
                            layout.add(childGrid);
                        }
                    }
                    return layout;
                }));
            }

            // Ikon chevron digambar di browser (model.detailsOpened), jadi buka/tutup tidak perlu menyegarkan
            // data provider. Dulu tiap klik memanggil refreshAll(): query hitung + halaman grid utama diulang
            // dan satu komponen ikon dibuat di server untuk tiap baris.
            com.vaadin.flow.component.grid.Grid.Column<Map<String, Object>> expandCol = grid
                    .addColumn(com.vaadin.flow.data.renderer.LitRenderer.<Map<String, Object>>of(
                            "<vaadin-icon .icon=\"${model.detailsOpened ? 'vaadin:chevron-down' : 'vaadin:chevron-right'}\""
                                    + " style=\"width:10px;height:10px;cursor:pointer;color:var(--lumo-primary-color)\""
                                    + " @click=\"${toggle}\"></vaadin-icon>")
                            .withFunction("toggle", item -> {
                                String pkCol = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey()
                                        : "id";
                                boolean isSameRow = false;
                                if (currentlyOpenDetailItem != null && item != null) {
                                    Object currentPk = currentlyOpenDetailItem.get(pkCol);
                                    Object newPk = item.get(pkCol);
                                    if (currentPk != null && currentPk.equals(newPk)) {
                                        isSameRow = true;
                                    }
                                }

                                if (currentlyOpenDetailItem != null && !isSameRow) {
                                    grid.setDetailsVisible(currentlyOpenDetailItem, false);
                                }

                                boolean visible = !grid.isDetailsVisible(item);
                                // Status Vaadin bisa terlepas dari baris yang sama setelah data dimuat ulang
                                if (isSameRow) {
                                    visible = false;
                                }

                                grid.setDetailsVisible(item, visible);
                                currentlyOpenDetailItem = visible ? item : null;
                            }))
                    .setHeader("").setWidth("18px").setFlexGrow(0).setFrozen(false);

            java.util.List<com.vaadin.flow.component.grid.Grid.Column<Map<String, Object>>> cols = new java.util.ArrayList<>();
            cols.add(expandCol);
            grid.getColumns().stream().filter(c -> c != expandCol).forEach(cols::add);
            grid.setColumnOrder(cols);
        }
    }

    private void refreshGridData(FormMeta formDef) {
        if (currentSortField == null && formDef != null) {
            currentSortField = formDef.getDefaultSortField();
            currentSortDir = formDef.getDefaultSortDirection();
        }
        applyFilters();
    }

    private void applyFilters() {
        if (currentFormDef == null)
            return;
        // Jumlah baris TIDAK dihitung di sini: refreshAll()/setDataProvider() membuat grid memanggil callback ukuran
        // data provider (updateGridDataProvider), yang menghitung sekali dan mengisi bilah halaman.
        com.vaadin.flow.data.provider.DataProvider<Map<String, Object>, ?> dp = grid.getDataProvider();
        if (dp instanceof com.vaadin.flow.data.provider.CallbackDataProvider) {
            dp.refreshAll();
        } else {
            updateGridDataProvider();
        }
    }

    private void updateGridDataProvider() {
        if (currentFormDef == null)
            return;
        // Grid meminta jumlah baris juga saat baris dicentang/dilepas. Hasil hitung disimpan sampai datanya
        // diminta dimuat ulang (refreshAll / data provider baru), supaya centang tidak menjalankan query.
        java.util.concurrent.atomic.AtomicReference<Long> cachedTotal = new java.util.concurrent.atomic.AtomicReference<>();
        com.vaadin.flow.data.provider.CallbackDataProvider<Map<String, Object>, Void> dataProvider = new com.vaadin.flow.data.provider.CallbackDataProvider<>(
                query -> {
                    int queryOffset = query.getOffset();
                    int queryLimit = query.getLimit();
                    int effectiveOffset = (paginationBar != null ? paginationBar.getOffset() : 0) + queryOffset;

                    String sortField = currentSortField;
                    String sortDir = currentSortDir;
                    if (!query.getSortOrders().isEmpty()) {
                        com.vaadin.flow.data.provider.QuerySortOrder order = query.getSortOrders().get(0);
                        sortField = order.getSorted();
                        sortDir = order.getDirection() == com.vaadin.flow.data.provider.SortDirection.DESCENDING
                                ? "DESC"
                                : "ASC";
                    }

                    java.util.List<Map<String, Object>> chunk = dynamicDataService.fetchGridDataPaged(
                            currentFormDef, effectiveOffset, queryLimit, effectiveFilters(), sortField, sortDir);

                    allGridItems.clear();
                    allGridItems.addAll(chunk);
                    gridItems.clear();
                    gridItems.addAll(chunk);
                    com.vaadin.flow.component.ComponentUtil.setData(grid, "currentItems", chunk);

                    return chunk.stream();
                },
                query -> {
                    Long total = cachedTotal.get();
                    if (total == null) {
                        total = dynamicDataService.countGridData(currentFormDef, effectiveFilters());
                        cachedTotal.set(total);
                        if (paginationBar != null)
                            paginationBar.setTotalRecords(total);
                    }
                    if (paginationBar != null)
                        return paginationBar.getCurrentPageRecordCount();
                    return (int) Math.min(total, Integer.MAX_VALUE);
                },
                item -> {
                    if (item == null)
                        return 0;
                    String pk = currentFormDef != null && currentFormDef.getPrimaryKey() != null
                            ? currentFormDef.getPrimaryKey()
                            : "id";
                    Object pkVal = item.get(pk);
                    return pkVal != null ? pkVal : System.identityHashCode(item);
                });
        dataProvider.addDataProviderListener(e -> cachedTotal.set(null));
        grid.setDataProvider(dataProvider);
        com.vaadinerp.components.StandardGridUtils.attachSelectAllHeader(grid, () -> {
            if (currentFormDef == null)
                return java.util.Collections.emptyList();
            int offset = paginationBar != null ? paginationBar.getOffset() : 0;
            int limit = paginationBar != null ? paginationBar.getLimit() : 1000;
            return dynamicDataService.fetchGridDataPaged(currentFormDef, offset, limit, effectiveFilters(), currentSortField,
                    currentSortDir);
        });
    }

    private void evaluateFormulas() {
        if (isEvaluatingFormulas || currentFormDef == null || formBinder.getBean() == null) {
            return;
        }
        isEvaluatingFormulas = true;
        try {
            Map<String, Object> bean = formBinder.getBean();
            // sync component values to bean
            for (Map.Entry<String, Component> entry : formComponents.entrySet()) {
                String fieldName = entry.getKey();
                Component comp = entry.getValue();
                if (comp instanceof com.vaadin.flow.component.HasValue) {
                    bean.put(fieldName, ((com.vaadin.flow.component.HasValue<?, ?>) comp).getValue());
                }
            }

            for (FieldMeta field : currentFormDef.getFields()) {
                if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType()) ||
                        "LABEL".equalsIgnoreCase(field.getComponentType())) {
                    continue;
                }
                if (field.getFormula() != null && !field.getFormula().trim().isEmpty()) {
                    double calculated = FormulaEvaluator.evaluate(field.getFormula(), bean);
                    bean.put(field.getFieldName(), calculated);
                    Component comp = formComponents.get(field.getFieldName());
                    if (comp instanceof com.vaadin.flow.component.HasValue) {
                        @SuppressWarnings("unchecked")
                        com.vaadin.flow.component.HasValue<?, Object> hasValue = (com.vaadin.flow.component.HasValue<?, Object>) comp;
                        Object converted = convertToFieldValue(calculated, comp);
                        if (converted != null && !converted.equals(hasValue.getValue())) {
                            hasValue.setValue(converted);
                        }
                    }
                }
            }
        } finally {
            isEvaluatingFormulas = false;
        }
    }

    @SuppressWarnings("unchecked")
    private <V> V convertToFieldValue(Object value, Component component) {
        if (component instanceof SubformGridField) {
            if (value instanceof List) {
                return (V) value;
            }
            return (V) new ArrayList<Map<String, Object>>();
        }
        if (value == null) {
            if (component instanceof com.vaadin.flow.component.checkbox.Checkbox) {
                return (V) Boolean.FALSE;
            }
            if (component instanceof com.vaadin.flow.component.textfield.TextField ||
                    component instanceof com.vaadin.flow.component.textfield.TextArea) {
                return (V) "";
            }
            return null;
        }
        if (component instanceof com.vaadin.flow.component.datepicker.DatePicker) {
            if (value instanceof java.time.LocalDate) {
                return (V) value;
            }
            if (value instanceof java.time.LocalDateTime) {
                return (V) ((java.time.LocalDateTime) value).toLocalDate();
            }
            if (value instanceof java.sql.Timestamp) {
                return (V) ((java.sql.Timestamp) value).toLocalDateTime().toLocalDate();
            }
            if (value instanceof java.sql.Date) {
                return (V) ((java.sql.Date) value).toLocalDate();
            }
            if (value instanceof java.util.Date) {
                return (V) new java.sql.Date(((java.util.Date) value).getTime()).toLocalDate();
            }
            try {
                return (V) java.time.LocalDate.parse(value.toString());
            } catch (Exception e) {
                return null;
            }
        }
        if (component instanceof com.vaadin.flow.component.datetimepicker.DateTimePicker) {
            if (value instanceof java.time.LocalDateTime) {
                return (V) value;
            }
            if (value instanceof java.time.LocalDate) {
                return (V) ((java.time.LocalDate) value).atStartOfDay();
            }
            if (value instanceof java.sql.Timestamp) {
                return (V) ((java.sql.Timestamp) value).toLocalDateTime();
            }
            if (value instanceof java.util.Date) {
                return (V) new java.sql.Timestamp(((java.util.Date) value).getTime()).toLocalDateTime();
            }
            try {
                return (V) java.time.LocalDateTime.parse(value.toString().replace(" ", "T"));
            } catch (Exception e) {
                try {
                    return (V) java.time.LocalDate.parse(value.toString()).atStartOfDay();
                } catch (Exception ex) {
                    return null;
                }
            }
        }
        if (component instanceof com.vaadin.flow.component.timepicker.TimePicker) {
            if (value instanceof java.time.LocalTime) {
                return (V) value;
            }
            if (value instanceof java.sql.Time) {
                return (V) ((java.sql.Time) value).toLocalTime();
            }
            try {
                return (V) java.time.LocalTime.parse(value.toString());
            } catch (Exception e) {
                return null;
            }
        }
        if (component instanceof com.vaadin.flow.component.textfield.BigDecimalField
                || component instanceof com.vaadinerp.components.FormattedBigDecimalField) {
            if (value instanceof java.math.BigDecimal) {
                return (V) value;
            }
            try {
                return (V) new java.math.BigDecimal(value.toString());
            } catch (Exception e) {
                return null;
            }
        }
        if (component instanceof com.vaadin.flow.component.textfield.IntegerField
                || component instanceof com.vaadinerp.components.FormattedIntegerField) {
            if (value instanceof Integer) {
                return (V) value;
            }
            if (value instanceof Number) {
                return (V) Integer.valueOf(((Number) value).intValue());
            }
            try {
                return (V) Integer.valueOf(Integer.parseInt(value.toString()));
            } catch (Exception e) {
                return null;
            }
        }
        if (component instanceof com.vaadin.flow.component.checkbox.Checkbox) {
            if (value instanceof Boolean) {
                return (V) value;
            }
            return (V) Boolean.valueOf(value.toString().equalsIgnoreCase("true") || value.toString().equals("1"));
        }
        if (component instanceof com.vaadin.flow.component.combobox.MultiSelectComboBox) {
            if (value instanceof java.util.Set) {
                return (V) value;
            }
            if (value instanceof java.util.Collection) {
                return (V) new java.util.HashSet<>((java.util.Collection<?>) value);
            }
            java.util.Set<String> set = new java.util.HashSet<>();
            String[] parts = value.toString().split(",");
            for (String part : parts) {
                if (!part.trim().isEmpty()) {
                    set.add(part.trim());
                }
            }
            return (V) set;
        }
        if (component instanceof com.vaadin.flow.component.textfield.TextField ||
                component instanceof com.vaadin.flow.component.textfield.TextArea ||
                component instanceof com.vaadin.flow.component.combobox.ComboBox ||
                component instanceof com.vaadin.flow.component.select.Select ||
                component instanceof com.vaadin.flow.component.listbox.ListBox ||
                component instanceof com.vaadin.flow.component.radiobutton.RadioButtonGroup ||
                component instanceof com.vaadinerp.components.LovComboBox ||
                component instanceof com.vaadinerp.components.LovSelect ||
                component instanceof com.vaadinerp.components.BandboxField) {
            return (V) (value != null ? value.toString() : null);
        }
        try {
            return (V) value;
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private <V> void bindComponent(Binder<Map<String, Object>> binder, Component editComponent, FieldMeta field) {
        if (editComponent instanceof com.vaadinerp.components.SubformGridField subformGrid) {
            subformGrid.setHeaderRecordSupplier(() -> binder.getBean());
        }
        com.vaadin.flow.component.HasValue<?, V> hasValue = (com.vaadin.flow.component.HasValue<?, V>) editComponent;
        Binder.BindingBuilder<Map<String, Object>, V> builder = binder.forField(hasValue);
        if (field.isRequired()) {
            builder.asRequired(field.getFieldLabel() + " is required");
        }
        builder.bind(
                map -> convertToFieldValue(getValueCaseInsensitive(map, field.getFieldName()), editComponent),
                (map, value) -> {
                    Object storeValue = (editComponent instanceof com.vaadin.flow.component.checkbox.Checkbox
                            && value instanceof Boolean
                            && getValueCaseInsensitive(map, field.getFieldName()) instanceof Number)
                                    ? (Boolean.TRUE.equals(value) ? 1 : 0)
                                    : value;
                    putValueCaseInsensitive(map, field.getFieldName(), storeValue);
                    if (storeValue != null && !(storeValue instanceof Map)) {
                        putValueCaseInsensitive(map, field.getFieldName() + ".id", storeValue);
                    }
                    String dispLabel = null;
                    Map<String, Object> selMap = null;
                    if (editComponent instanceof com.vaadinerp.components.BandboxField<?, ?> bandbox) {
                        dispLabel = bandbox.getDisplayLabel();
                        Object selItem = bandbox.getSelectedItem();
                        if (selItem instanceof Map)
                            selMap = (Map<String, Object>) selItem;
                    } else if (editComponent instanceof com.vaadinerp.components.LovComboBox lovCombo) {
                        dispLabel = lovCombo.getDisplayLabel();
                        selMap = lovCombo.getSelectedRecord();
                    } else if (editComponent instanceof com.vaadinerp.components.LovSelect lovSel) {
                        dispLabel = lovSel.getDisplayLabel();
                        selMap = lovSel.getSelectedRecord();
                    } else if (editComponent instanceof com.vaadinerp.components.LovChosenBox lovChosen) {
                        dispLabel = lovChosen.getDisplayLabel();
                    }
                    if (dispLabel != null) {
                        putValueCaseInsensitive(map, field.getFieldName() + "_label", dispLabel);
                    }
                    if (selMap != null) {
                        putValueCaseInsensitive(map, field.getFieldName() + "_record", selMap);
                        for (Map.Entry<String, Object> entry : selMap.entrySet()) {
                            if (entry.getKey() != null && entry.getValue() != null) {
                                putValueCaseInsensitive(map, field.getFieldName() + "." + entry.getKey(),
                                        entry.getValue());
                            }
                        }
                    }
                });
        hasValue.addValueChangeListener(e -> {
            Map<String, Object> bean = binder.getBean();
            if (bean != null) {
                Object liveValue = (editComponent instanceof com.vaadin.flow.component.checkbox.Checkbox
                        && e.getValue() instanceof Boolean
                        && getValueCaseInsensitive(bean, field.getFieldName()) instanceof Number)
                                ? (Boolean.TRUE.equals(e.getValue()) ? 1 : 0)
                                : e.getValue();
                putValueCaseInsensitive(bean, field.getFieldName(), liveValue);
                if (e.getValue() != null && !(e.getValue() instanceof Map)) {
                    putValueCaseInsensitive(bean, field.getFieldName() + ".id", e.getValue());
                }
                String dispLabel = null;
                Map<String, Object> selMap = null;
                if (editComponent instanceof com.vaadinerp.components.BandboxField<?, ?> bandbox) {
                    dispLabel = bandbox.getDisplayLabel();
                    Object selItem = bandbox.getSelectedItem();
                    if (selItem instanceof Map)
                        selMap = (Map<String, Object>) selItem;
                } else if (editComponent instanceof com.vaadinerp.components.LovComboBox lovCombo) {
                    dispLabel = lovCombo.getDisplayLabel();
                    selMap = lovCombo.getSelectedRecord();
                } else if (editComponent instanceof com.vaadinerp.components.LovSelect lovSel) {
                    dispLabel = lovSel.getDisplayLabel();
                    selMap = lovSel.getSelectedRecord();
                } else if (editComponent instanceof com.vaadinerp.components.LovChosenBox lovChosen) {
                    dispLabel = lovChosen.getDisplayLabel();
                }
                if (dispLabel != null) {
                    putValueCaseInsensitive(bean, field.getFieldName() + "_label", dispLabel);
                }
                if (selMap != null) {
                    putValueCaseInsensitive(bean, field.getFieldName() + "_record", selMap);
                    for (Map.Entry<String, Object> entry : selMap.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            putValueCaseInsensitive(bean, field.getFieldName() + "." + entry.getKey(),
                                    entry.getValue());
                        }
                    }
                }
            }
        });
    }

    private Object getValueCaseInsensitive(Map<String, Object> map, String key) {
        if (map == null || key == null)
            return null;
        if (map.containsKey(key))
            return map.get(key);
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private void putValueCaseInsensitive(Map<String, Object> map, String key, Object value) {
        if (map == null || key == null)
            return;
        for (String k : map.keySet()) {
            if (k != null && k.equalsIgnoreCase(key)) {
                map.put(k, value);
                return;
            }
        }
        map.put(key, value);
    }

    private int findIndexByReference(java.util.List<Map<String, Object>> list, Map<String, Object> item) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == item) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Segarkan judul dan badge mode dari isi bean saat ini. Dipanggil dari setiap
     * transisi mode, bukan hanya dari perubahan tab — menekan New saat sudah berada
     * di tab entri tidak memicu event tab, sehingga badge dulu tertinggal di nilai
     * lama.
     */
    private void refreshMode() {
        if (currentFormDef == null)
            return;
        Map<String, Object> bean = formBinder != null ? formBinder.getBean() : null;
        String pk = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey() : "id";
        boolean isUpdate = bean != null && bean.get(pk) != null
                && !bean.get(pk).toString().trim().isEmpty();
        updateTitle(currentFormDef, isUpdate);
    }

    private void updateTitle(FormMeta formDef, boolean isUpdate) {
        if (formDef == null)
            return;
        String baseTitle = formDef.getFormTitle() != null ? formDef.getFormTitle() : "Form: " + formDef.getFormCode();
        if (tabSheet.getSelectedTab() == transaksiTab) {
            String mode = viewMode ? "View" : (isUpdate ? "Edit" : "New");
            String badgeTheme = viewMode ? "badge" : (isUpdate ? "badge contrast" : "badge success");
            title.setText(baseTitle + " - [Mode: " + mode + "]");
            modeBadge.setText(mode);
            modeBadge.getElement().setAttribute("theme", badgeTheme);
            modeBadge.setVisible(true);
        } else {
            title.setText(baseTitle);
            modeBadge.setVisible(false);
        }
    }

    private void showConfirmDialog(String titleText, String message, Runnable confirmAction) {
        com.vaadin.flow.component.dialog.Dialog dialog = new com.vaadin.flow.component.dialog.Dialog();
        dialog.setHeaderTitle(titleText);
        dialog.add(new com.vaadin.flow.component.html.Paragraph(message));

        Button btnConfirm = new com.vaadinerp.components.SafeButton("Yes, Delete", event -> {
            confirmAction.run();
            dialog.close();
        });
        btnConfirm.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_PRIMARY,
                com.vaadin.flow.component.button.ButtonVariant.LUMO_ERROR);

        Button btnCancel = new com.vaadinerp.components.SafeButton("Cancel", event -> dialog.close());
        btnCancel.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_TERTIARY);

        dialog.getFooter().add(btnCancel, btnConfirm);
        dialog.open();
    }

    private void loadSubformGridData(Map<String, Object> parentValues) {
        if (currentFormDef == null)
            return;
        String pk = currentFormDef.getPrimaryKey() != null ? currentFormDef.getPrimaryKey() : "id";
        Object parentPkValue = parentValues.get(pk);

        for (FieldMeta field : currentFormDef.getFields()) {
            if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType())) {
                Component comp = formComponents.get(field.getFieldName());
                if (comp instanceof SubformGridField) {
                    SubformGridField subformField = (SubformGridField) comp;

                    // Pre-populate parent filter values
                    for (FieldMeta parentField : currentFormDef.getFields()) {
                        Component parentComp = formComponents.get(parentField.getFieldName());
                        if (parentComp instanceof com.vaadin.flow.component.HasValue) {
                            Object val = ((com.vaadin.flow.component.HasValue<?, ?>) parentComp).getValue();
                            subformField.setParentFieldValue(parentField.getFieldName(), val);
                        }
                    }

                    List<Map<String, Object>> childData = new ArrayList<>();
                    if (parentPkValue != null && field.getLovCode() != null && field.getFormula() != null) {
                        FormMeta childForm = formMetaRepository.findById(field.getLovCode()).orElse(null);
                        if (childForm != null) {
                            String childTableName = (childForm.getViewTable() != null
                                    && !childForm.getViewTable().trim().isEmpty())
                                            ? childForm.getViewTable().trim()
                                            : childForm.getTableName();
                            String childFkColumn = field.getFormula();
                            childData = dynamicDataService.fetchDetailTableData(childTableName, childFkColumn,
                                    parentPkValue);
                        }
                    }
                    subformField.setValue(childData);
                    subformField.clearDeletedValues();
                }
            }
        }
    }

    private void clearAllComponents() {
        if (formComponents != null) {
            for (Component comp : formComponents.values()) {
                if (comp instanceof com.vaadin.flow.component.HasValue) {
                    ((com.vaadin.flow.component.HasValue<?, ?>) comp).clear();
                } else if (comp instanceof SubformGridField) {
                    ((SubformGridField) comp).setValue(new ArrayList<>());
                }

                if (comp instanceof com.vaadin.flow.component.HasEnabled hasEnabled) {
                    hasEnabled.setEnabled(true);
                }
            }
        }
        clearSubformGrids();
        updateFieldsReadonlyStatus(true);
    }

    /**
     * Guard sisi server untuk hak "Edit Detail": saat mengedit record lama, baris subform
     * (aktif maupun yang dihapus) dibuang dari map sebelum saveData sehingga hanya header
     * yang ditulis -- meski script BEFORE_SAVE atau UI mencoba menyisipkan detail.
     */
    private void stripSubformDataIfDetailLocked(FormMeta formDef, Map<String, Object> data) {
        if (auth == null || auth.canEditDetail) return;
        String pk = formDef.getPrimaryKey() != null ? formDef.getPrimaryKey() : "id";
        Object pkVal = data.get(pk);
        boolean isNewRecord = pkVal == null || pkVal.toString().trim().isEmpty() || "0".equals(pkVal.toString().trim())
                || pkVal.toString().trim().startsWith("[AUTO");
        if (isNewRecord) return;
        for (FieldMeta field : formDef.getFields()) {
            if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType())) {
                data.remove(field.getFieldName());
                data.remove(field.getFieldName() + "_deleted");
            }
        }
    }

    private void updateFieldsReadonlyStatus(boolean isNewRecord) {
        if (currentFormDef != null && formComponents != null) {
            for (FieldMeta field : currentFormDef.getFields()) {
                Component comp = formComponents.get(field.getFieldName());
                if (comp != null) {
                    com.vaadinerp.components.ComponentFactory.applyReadonlyMode(comp, field, isNewRecord);
                    // Hak "Edit Detail" hanya membatasi record lama; record baru mengikuti hak Add
                    if (comp instanceof SubformGridField sgf && !isNewRecord && auth != null && !auth.canEditDetail) {
                        sgf.setReadOnly(true);
                    }
                }
            }
        }
    }

    private void setAllFieldsReadOnly(boolean readOnly) {
        if (currentFormDef != null && formComponents != null) {
            for (FieldMeta field : currentFormDef.getFields()) {
                Component comp = formComponents.get(field.getFieldName());
                if (comp instanceof com.vaadin.flow.component.HasValue<?, ?> hasValue) {
                    hasValue.setReadOnly(readOnly);
                } else if (comp instanceof com.vaadinerp.components.SubformGridField gridComp) {
                    gridComp.setReadOnly(readOnly);
                }
            }
        }
    }

    private void resetToolbarButtonsToInitialState() {
        if (auth == null)
            return;
        if (btnView != null)
            btnView.setVisible(auth.canView);
        if (btnNew != null)
            btnNew.setVisible(auth.canAdd);
        if (btnEdit != null)
            btnEdit.setVisible(auth.canEdit);
        if (btnDelete != null)
            btnDelete.setVisible(auth.canDelete);
        if (btnPrint != null) {
            btnPrint.setVisible(auth.canPrint);
            btnPrintMore.setVisible(auth.canPrint);
        }

        if (btnSave != null)
            btnSave.setVisible(auth.canEdit);
        if (btnCancel != null)
            btnCancel.setVisible(auth.canAdd || auth.canEdit);
    }

    private void clearSubformGrids() {
        if (currentFormDef == null)
            return;
        for (FieldMeta field : currentFormDef.getFields()) {
            if ("SUBFORM_GRID".equalsIgnoreCase(field.getComponentType())) {
                Component comp = formComponents.get(field.getFieldName());
                if (comp instanceof SubformGridField) {
                    SubformGridField subformField = (SubformGridField) comp;
                    subformField.setValue(new ArrayList<>());
                    subformField.clearDeletedValues();

                    // Clear parent filter values
                    for (FieldMeta parentField : currentFormDef.getFields()) {
                        subformField.setParentFieldValue(parentField.getFieldName(), null);
                    }
                }
            }
        }
    }

    /**
     * Explicit memory cleanup called by PortalView when the tab is closed.
     * Severs strong references to aid Garbage Collection and prevent memory leaks.
     */
    public void cleanup() {
        if (formComponents != null) {
            formComponents.clear();
        }
        if (formBinder != null) {
            formBinder.setBean(null);
        }
        if (grid != null) {
            grid.setItems(new ArrayList<>());
        }
        this.closeHandler = null;
        this.currentFormDef = null;
        this.removeAll();
    }
}
