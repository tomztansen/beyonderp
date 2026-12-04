package com.vaadinerp.views;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.FlexComponent.JustifyContentMode;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.router.Route;
import com.vaadinerp.meta.FormMeta;
import com.vaadinerp.meta.FormMetaRepository;
import com.vaadinerp.meta.LovMetaRepository;
import com.vaadinerp.meta.ReportMetaRepository;
import com.vaadinerp.security.entity.AppMenu;
import com.vaadinerp.security.entity.AppUser;
import com.vaadinerp.security.entity.RoleMenuPermission;
import com.vaadinerp.security.repository.AppMenuRepository;
import com.vaadinerp.security.repository.AppRoleRepository;
import com.vaadinerp.security.repository.AppUserRepository;
import com.vaadinerp.security.repository.RoleMenuPermissionRepository;
import com.vaadinerp.security.repository.AppUserFavoriteMenuRepository;
import com.vaadinerp.security.entity.AppUserFavoriteMenu;
import com.vaadinerp.security.service.SessionSecurityService;
import com.vaadinerp.meta.SchedulerConfigRepository;
import com.vaadinerp.service.DynamicDataService;
import com.vaadinerp.service.StandardFormatService;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Route("")
public class PortalView extends AppLayout {

    private final FormMetaRepository formMetaRepository;
    private final LovMetaRepository lovMetaRepository;
    private final ReportMetaRepository reportMetaRepository;
    private final DynamicDataService dynamicDataService;
    private final SessionSecurityService securityService;
    private final com.vaadinerp.security.sso.SsoService ssoService;
    private final AppUserRepository appUserRepository;
    private final AppRoleRepository appRoleRepository;
    private final AppMenuRepository appMenuRepository;
    private final RoleMenuPermissionRepository roleMenuPermissionRepository;
    private final AppUserFavoriteMenuRepository appUserFavoriteMenuRepository;
    private final StandardFormatService standardFormatService;
    private final SchedulerConfigRepository schedulerConfigRepository;

    public static final int MAX_OPEN_TABS = 15;

    /** Batas tab terbuka per session: tiap tab = satu view lengkap di heap; cek O(1). */
    private boolean tabLimitReached() {
        if (openTabs.size() < MAX_OPEN_TABS) return false;
        Notification n = Notification.show("Maximum " + MAX_OPEN_TABS + " open tabs reached. Close unused tabs first.",
                4000, Notification.Position.TOP_CENTER);
        n.addThemeVariants(com.vaadin.flow.component.notification.NotificationVariant.LUMO_WARNING);
        return true;
    }
    private String menuSearchText = "";
    private boolean showFavoritesOnly = false;

    // Sidebar elements
    private final VerticalLayout sidebar = new VerticalLayout();
    private final VerticalLayout menuContainer = new VerticalLayout();

    // TabSheet on the right
    private final com.vaadinerp.service.EnvironmentInfo environmentInfo;
    private final TabSheet tabSheet = new TabSheet();
    private final Map<String, Tab> openTabs = new HashMap<>();
    private final List<Div> leafRows = new ArrayList<>();

    public PortalView(FormMetaRepository formMetaRepository, LovMetaRepository lovMetaRepository,
            ReportMetaRepository reportMetaRepository, DynamicDataService dynamicDataService,
            SessionSecurityService securityService,
            AppUserRepository appUserRepository, AppRoleRepository appRoleRepository,
            AppMenuRepository appMenuRepository, RoleMenuPermissionRepository roleMenuPermissionRepository,
            AppUserFavoriteMenuRepository appUserFavoriteMenuRepository,
            StandardFormatService standardFormatService,
            SchedulerConfigRepository schedulerConfigRepository,
            com.vaadinerp.service.EnvironmentInfo environmentInfo,
            com.vaadinerp.security.sso.SsoService ssoService) {
        this.ssoService = ssoService;
        this.environmentInfo = environmentInfo;
        this.formMetaRepository = formMetaRepository;
        this.lovMetaRepository = lovMetaRepository;
        this.reportMetaRepository = reportMetaRepository;
        this.dynamicDataService = dynamicDataService;
        this.securityService = securityService;
        this.appUserRepository = appUserRepository;
        this.appRoleRepository = appRoleRepository;
        this.appMenuRepository = appMenuRepository;
        this.roleMenuPermissionRepository = roleMenuPermissionRepository;
        this.appUserFavoriteMenuRepository = appUserFavoriteMenuRepository;
        this.standardFormatService = standardFormatService;
        this.schedulerConfigRepository = schedulerConfigRepository;

        setPrimarySection(Section.DRAWER);

        setupNavbar();
        setupSidebar();
        setupTabSheet();

        setContent(tabSheet);

        try {
            getElement().executeJs(com.vaadinerp.components.StandardGridUtils.getGlobalCellCopyJs());
        } catch (Exception ignored) {
        }
    }

    private void setupNavbar() {
        DrawerToggle toggle = new DrawerToggle();
        toggle.getStyle().set("color", "#4f46e5").set("cursor", "pointer");

        Span titleSpan = new Span("PT. GROWTH ASIA");
        titleSpan.addClassName("gms-navbar-title");
        titleSpan.getStyle()
                .set("font-weight", "700")
                .set("font-size", "1.25rem")
                .set("color", "#1e293b")
                .set("margin-left", "8px");

        HorizontalLayout leftSection = new HorizontalLayout(toggle, titleSpan);
        leftSection.setAlignItems(FlexComponent.Alignment.CENTER);
        Span envBadge = com.vaadinerp.components.EnvironmentBadge.create(environmentInfo); // null di PROD
        if (envBadge != null) {
            leftSection.add(envBadge);
        }

        // Right Section: IP Badge, User Profile, Change Password, Logout
        HorizontalLayout rightSection = new HorizontalLayout();
        rightSection.setAlignItems(FlexComponent.Alignment.CENTER);
        rightSection.setSpacing(true);
        rightSection.getStyle().set("margin-left", "auto").set("gap", "14px");

        // 1. IP Address Badge
        String ip = com.vaadinerp.security.service.LoginHistoryService.clientIp();

        Div ipBadge = new Div();
        ipBadge.addClassName("gms-navbar-ip");
        Icon globeIcon = VaadinIcon.GLOBE.create();
        globeIcon.getStyle().set("width", "14px").set("height", "14px").set("margin-right", "6px").set("color",
                "#6366f1");
        Span ipText = new Span("IP: " + ip);
        ipBadge.add(globeIcon, ipText);
        ipBadge.getStyle()
                .set("display", "flex")
                .set("align-items", "center")
                .set("background", "#f1f5f9")
                .set("border", "1px solid #cbd5e1")
                .set("border-radius", "20px")
                .set("padding", "4px 12px")
                .set("font-size", "0.75rem")
                .set("font-weight", "600")
                .set("color", "#334155");

        // 2. User Info
        AppUser curr = securityService.getCurrentUser();
        String uName = curr != null ? curr.getFullName() : "Admin Demo";
        String uRole = curr != null && curr.getRoles() != null ? String.join(", ", curr.getRoles()) : "SUPER_ADMIN";

        Div avatar = new Div();
        avatar.getStyle()
                .set("width", "36px")
                .set("height", "36px")
                .set("border-radius", "50%")
                .set("background", "linear-gradient(135deg, #6366f1, #8b5cf6)")
                .set("display", "flex")
                .set("align-items", "center")
                .set("justify-content", "center")
                .set("color", "white")
                .set("font-weight", "700")
                .set("font-size", "0.9rem")
                .set("box-shadow", "0 2px 4px rgba(99, 102, 241, 0.25)");
        avatar.setText(uName != null && !uName.isEmpty() ? uName.substring(0, 1).toUpperCase() : "?");

        VerticalLayout textBlock = new VerticalLayout();
        textBlock.setPadding(false);
        textBlock.setSpacing(false);
        Span nameSpan = new Span(uName);
        nameSpan.addClassName("gms-navbar-username");
        nameSpan.getStyle().set("font-weight", "600").set("font-size", "0.85rem").set("color", "#0f172a")
                .set("line-height", "1.2");
        Span roleSpan = new Span(uRole);
        roleSpan.addClassName("gms-navbar-role");
        roleSpan.getStyle().set("font-size", "0.7rem").set("color", "#64748b").set("line-height", "1.2");
        textBlock.add(nameSpan, roleSpan);

        HorizontalLayout userProfile = new HorizontalLayout(avatar, textBlock);
        userProfile.setAlignItems(FlexComponent.Alignment.CENTER);
        userProfile.setSpacing(true);
        userProfile.getStyle().set("padding", "2px 10px").set("border-right", "1px solid #cbd5e1").set("margin-right",
                "2px");

        // 3. Action Buttons (Change Password & Logout)
        Button changePassBtn = new com.vaadinerp.components.SafeButton("Change Password", VaadinIcon.KEY.create(),
                e -> openChangePasswordDialog());
        changePassBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        changePassBtn.getStyle().set("color", "#4f46e5").set("font-weight", "600").set("cursor", "pointer");

        Button logoutBtn = new com.vaadinerp.components.SafeButton("Logout", VaadinIcon.SIGN_OUT.create(), e -> {
            // Logout aplikasi saja: sesi GMS berakhir, user dialihkan ke portal Authentik; sesi SSO
            // tetap hidup (bisa langsung buka aplikasi lain / logout penuh dari portal). Login manual
            // -> kembali ke form manual.
            com.vaadin.flow.server.VaadinSession s = com.vaadin.flow.server.VaadinSession.getCurrent();
            boolean viaSso = s != null
                    && Boolean.TRUE.equals(s.getAttribute(com.vaadinerp.views.SsoCallbackView.ATTR_SSO_LOGIN));
            String target = "login?manual=1";
            if (viaSso && ssoService != null && ssoService.isEnabled()) {
                String portal = ssoService.portalUrl();
                if (portal != null && !portal.isBlank()) {
                    target = portal;
                }
            }
            securityService.logout();
            final String dest = target;
            getUI().ifPresent(ui -> ui.getPage().setLocation(dest));
        });
        logoutBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        logoutBtn.getStyle().set("color", "#ef4444").set("font-weight", "600").set("cursor", "pointer");

        rightSection.add(ipBadge, userProfile, changePassBtn, logoutBtn);

        HorizontalLayout header = new HorizontalLayout(leftSection, rightSection);
        header.addClassName("gms-navbar");
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.getStyle()
                .set("padding", "0 24px 0 16px")
                .set("height", "48px")
                .set("background", "rgba(255, 255, 255, 0.95)")
                .set("backdrop-filter", "blur(8px)")
                .set("border-bottom", "1px solid #cbd5e1")
                .set("box-shadow", "0 1px 3px 0 rgba(0, 0, 0, 0.05)");

        addToNavbar(header);
    }

    private void setupSidebar() {
        sidebar.setWidth("220px");
        sidebar.setHeightFull();
        sidebar.addClassName("sidebar");
        sidebar.setPadding(false);
        sidebar.setSpacing(false);
        sidebar.getStyle()
                .set("overflow-y", "hidden")
                .set("overflow-x", "hidden")
                .set("box-sizing", "border-box")
                // .set("background", "linear-gradient(180deg, #312e81 0%, #3730a3 30%, #1e1b4b
                // 100%)")
                .set("background", "#5A9BD5")
                .set("border-right", "1px solid rgba(255, 255, 255, 0.10)");

        // === HEADER / LOGO ===
        Div logoDiv = new Div();
        logoDiv.setWidthFull();
        logoDiv.getStyle()
                .set("padding", "22px 18px 16px 18px")
                .set("border-bottom", "1px solid #5A9BD5")
                .set("box-sizing", "border-box");

        Span logoText = new Span("GMS");
        logoText.getStyle()
                .set("font-size", "1.5rem")
                .set("font-weight", "800")
                .set("color", "#ffffff")
                .set("letter-spacing", "2px")
                .set("display", "block")
                .set("text-shadow", "0 0 20px rgba(129, 140, 248, 0.5)");

        Span subtitle = new Span("Growth Manufacturing And Operational System");
        subtitle.getStyle()
                .set("font-size", "0.68rem")
                .set("color", "#ffffffb2")
                .set("letter-spacing", "0.8px")
                .set("text-transform", "uppercase")
                .set("display", "block")
                .set("margin-top", "4px")
                .set("opacity", "0.8");

        logoDiv.add(logoText, subtitle);
        sidebar.add(logoDiv);

        // === SEARCH & FAVORITE TOOLBAR ===
        Div searchToolbar = new Div();
        searchToolbar.setWidthFull();
        searchToolbar.getStyle()
                .set("display", "flex")
                .set("align-items", "center")
                .set("padding", "8px 14px")
                .set("gap", "8px")
                .set("background", "#5A9BD5")
                .set("border-bottom", "1px solid #5A9BD5")
                .set("box-sizing", "border-box")
                .set("overflow", "hidden");

        TextField searchField = new TextField();
        searchField.setPlaceholder("Find menu.....");
        searchField.setWidth("75");
        Icon searchIcon = VaadinIcon.SEARCH.create();
        searchIcon.setSize("13px");
        searchIcon.getStyle().set("color", "#283785ff");
        searchField.setPrefixComponent(searchIcon);
        searchField.getStyle()
                .set("--vaadin-input-field-background", "#5A9BD5")
                .set("--vaadin-input-field-border-color", "rgba(255, 255, 255, 0.15)")
                .set("--vaadin-input-field-value-color", "#283785ff")
                .set("--vaadin-input-field-label-color", "#a5b4fc")
                .set("border-radius", "8px")
                .set("min-width", "0");
        searchField.setValueChangeMode(ValueChangeMode.LAZY);

        Button favButton = new com.vaadinerp.components.SafeButton(VaadinIcon.STAR.create());
        favButton.setTooltipText("Tampilkan Menu Favorit");
        favButton.getStyle()
                .set("background", "rgba(255, 255, 255, 0.10)")
                .set("color", "#c7d2fe")
                .set("border", "1px solid rgba(255, 255, 255, 0.15)")
                .set("border-radius", "8px")
                .set("cursor", "pointer")
                .set("height", "36px")
                .set("width", "36px")
                .set("min-width", "36px")
                .set("padding", "0")
                .set("flex", "0 0 36px")
                .set("transition", "all 0.2s ease");

        favButton.addClickListener(e -> {
            showFavoritesOnly = !showFavoritesOnly;
            if (showFavoritesOnly) {
                favButton.getStyle()
                        .set("color", "#fbbf24")
                        .set("border", "1px solid rgba(251, 191, 36, 0.5)")
                        .set("background", "rgba(251, 191, 36, 0.15)")
                        .set("box-shadow", "0 0 12px rgba(251, 191, 36, 0.25)");
            } else {
                favButton.getStyle()
                        .set("color", "#c7d2fe")
                        .set("border", "1px solid rgba(255, 255, 255, 0.15)")
                        .set("background", "rgba(255, 255, 255, 0.10)")
                        .set("box-shadow", "none");
            }
            refreshFormMenu();
        });

        searchField.addValueChangeListener(e -> {
            menuSearchText = e.getValue() != null ? e.getValue().trim().toLowerCase() : "";
            refreshFormMenu();
        });

        searchToolbar.add(searchField, favButton);
        sidebar.add(searchToolbar);

        // === CUSTOM TREE MENU (Pure Flexbox Divs - Presisi Matematik Rata Kiri
        // Sempurna) ===
        menuContainer.setPadding(false);
        menuContainer.setSpacing(false);
        menuContainer.setWidthFull();
        menuContainer.getStyle()
                .set("padding", "8px 0")
                .set("overflow-y", "auto")
                .set("overflow-x", "hidden");

        buildMenuTreeInMemory();

        sidebar.add(menuContainer);
        sidebar.setFlexGrow(1, menuContainer);

        addToDrawer(sidebar);
    }

    /** GROUP tampil hanya jika ada ITEM keturunan (di kedalaman berapa pun) yang boleh diakses. */
    private static boolean hasAccessibleLeaf(AppMenu menu, Map<String, List<AppMenu>> menuChildrenMap,
            Set<String> allowedMenus) {
        for (AppMenu c : menuChildrenMap.getOrDefault(menu.getMenuCode(), java.util.Collections.emptyList())) {
            if ("FORM".equalsIgnoreCase(c.getMenuType()))
                continue;
            if ("GROUP".equalsIgnoreCase(c.getMenuType())
                    ? hasAccessibleLeaf(c, menuChildrenMap, allowedMenus)
                    : allowedMenus.contains(c.getMenuCode()))
                return true;
        }
        return false;
    }

    private boolean matchesSearchOrFav(AppMenu menu, Set<String> favMenuCodes,
            Map<String, List<AppMenu>> menuChildrenMap, Set<String> allowedMenus) {
        if ("FORM".equalsIgnoreCase(menu.getMenuType())) {
            return false;
        }

        List<AppMenu> children = menuChildrenMap.getOrDefault(menu.getMenuCode(), java.util.Collections.emptyList());
        List<AppMenu> accessibleChildren = children.stream()
                .filter(c -> !"FORM".equalsIgnoreCase(c.getMenuType()) &&
                        ("GROUP".equalsIgnoreCase(c.getMenuType()) || allowedMenus.contains(c.getMenuCode())))
                .toList();

        boolean isGroup = "GROUP".equalsIgnoreCase(menu.getMenuType());
        if (isGroup) {
            if (!showFavoritesOnly && menuSearchText.isEmpty()) {
                return true;
            }
            if (!menuSearchText.isEmpty() && menu.getMenuTitle() != null
                    && menu.getMenuTitle().toLowerCase().contains(menuSearchText)) {
                return true;
            }
            for (AppMenu child : accessibleChildren) {
                if (matchesSearchOrFav(child, favMenuCodes, menuChildrenMap, allowedMenus)) {
                    return true;
                }
            }
            return false;
        } else {
            if (!allowedMenus.contains(menu.getMenuCode()))
                return false;
            if (showFavoritesOnly && (favMenuCodes == null || !favMenuCodes.contains(menu.getMenuCode()))) {
                return false;
            }
            if (!menuSearchText.isEmpty()
                    && (menu.getMenuTitle() == null || !menu.getMenuTitle().toLowerCase().contains(menuSearchText))) {
                return false;
            }
            return true;
        }
    }

    /**
     * Membangun Tree Sidebar murni menggunakan HTML Flexbox Div.
     * Menggantikan Vaadin Details agar bebas dari gangguan Shadow DOM browser.
     * Indentasi dihitung pasti dalam pixel: BaseIndent = 16 + (depth * 24).
     */
    private void buildCustomMenuTree(String parentCode, VerticalLayout container, int depth,
            Map<String, List<AppMenu>> menuChildrenMap, Set<String> allowedMenus, Set<String> favMenuCodes) {
        AppUser currentUser = securityService.getCurrentUser();
        List<AppMenu> menus = menuChildrenMap.getOrDefault(parentCode, java.util.Collections.emptyList());

        for (AppMenu menu : menus) {
            if ("FORM".equalsIgnoreCase(menu.getMenuType())) {
                continue;
            }

            if (!matchesSearchOrFav(menu, favMenuCodes, menuChildrenMap, allowedMenus)) {
                continue;
            }

            List<AppMenu> children = menuChildrenMap.getOrDefault(menu.getMenuCode(),
                    java.util.Collections.emptyList());
            List<AppMenu> accessibleChildren = children.stream()
                    .filter(c -> !"FORM".equalsIgnoreCase(c.getMenuType()) &&
                            ("GROUP".equalsIgnoreCase(c.getMenuType()) || allowedMenus.contains(c.getMenuCode())))
                    .toList();

            boolean isGroup = "GROUP".equalsIgnoreCase(menu.getMenuType());

            System.out.println("[MENU-TREE] code=" + menu.getMenuCode()
                    + " | type=" + menu.getMenuType()
                    + " | parent=" + menu.getParentMenuCode()
                    + " | isGroup=" + isGroup
                    + " | children=" + children.size()
                    + " | accessibleChildren=" + accessibleChildren.size()
                    + " | hasAccess=" + allowedMenus.contains(menu.getMenuCode()));

            if (isGroup) {
                // GROUP: tampilkan hanya jika punya minimal 1 child yang accessible
                if (!hasAccessibleLeaf(menu, menuChildrenMap, allowedMenus)) {
                    System.out.println("[MENU-TREE]   → SKIPPED (group tanpa item yang boleh diakses)");
                    continue;
                }
            } else {
                // ITEM: cek permission langsung
                if (!allowedMenus.contains(menu.getMenuCode())) {
                    System.out.println("[MENU-TREE]   → SKIPPED (item tanpa permission)");
                    continue;
                }
            }
            System.out.println("[MENU-TREE]   → SHOWN");

            int baseIndent = 12 + (depth * 20);

            if (isGroup) {
                Div groupRow = new Div();
                groupRow.setWidthFull();
                groupRow.getStyle()
                        .set("padding", "11px 14px 11px " + baseIndent + "px")
                        .set("display", "flex")
                        .set("align-items", "center")
                        .set("cursor", "pointer")
                        .set("user-select", "none")
                        .set("transition", "background 0.2s ease")
                        .set("box-sizing", "border-box");

                groupRow.getElement().addEventListener("mouseover", e -> {
                }).addEventData("element.style.background='rgba(255,255,255,0.08)'");
                groupRow.getElement().addEventListener("mouseout", e -> {
                }).addEventData("element.style.background=''");

                Icon chevron = VaadinIcon.CHEVRON_RIGHT.create();
                chevron.setSize("11px");
                chevron.getStyle()
                        .set("color", "rgba(255, 255, 255, 0.30)")
                        .set("margin-right", "8px")
                        .set("flex-shrink", "0")
                        .set("transition", "transform 0.2s ease");

                Icon folder = resolveIcon(menu.getIconName());
                if (folder != null) {
                    folder.setSize("17px");
                    folder.getStyle()
                            .set("color", depth == 0 ? "#c7d2fe" : "#a5b4fc")
                            .set("margin-right", "10px")
                            .set("flex-shrink", "0")
                            .set("opacity", "0.9");
                }

                Span title = new Span(menu.getMenuTitle());
                title.getStyle()
                        .set("font-size", depth == 0 ? "0.82rem" : "0.80rem")
                        .set("font-weight", depth == 0 ? "800" : "700")
                        .set("color", depth == 0 ? "#e0e7ff" : "#c7d2fe")
                        .set("letter-spacing", depth == 0 ? "0.3px" : "0px")
                        .set("display", "-webkit-box")
                        .set("-webkit-line-clamp", "2")
                        .set("-webkit-box-orient", "vertical")
                        .set("overflow", "hidden")
                        .set("line-height", "1.3");

                if (folder != null) {
                    groupRow.add(chevron, folder, title);
                } else {
                    groupRow.add(chevron, title);
                }

                VerticalLayout childBox = new VerticalLayout();
                childBox.setPadding(false);
                childBox.setSpacing(false);
                childBox.setWidthFull();

                boolean isFiltering = !menuSearchText.isEmpty() || showFavoritesOnly;
                boolean isOpenByDefault = isFiltering;
                childBox.setVisible(isOpenByDefault);
                if (isOpenByDefault) {
                    chevron.getStyle().set("transform", "rotate(90deg)");
                }

                groupRow.addClickListener(e -> {
                    boolean nowVisible = !childBox.isVisible();
                    childBox.setVisible(nowVisible);
                    chevron.getStyle().set("transform", nowVisible ? "rotate(90deg)" : "rotate(0deg)");
                });

                buildCustomMenuTree(menu.getMenuCode(), childBox, depth + 1, menuChildrenMap, allowedMenus,
                        favMenuCodes);

                container.add(groupRow, childBox);
            } else {
                // Leaf Clickable Item
                Div leafRow = new Div();
                leafRow.setWidthFull();
                // Indentasi leaf sama persis (baseIndent + 21px) sehingga sejajar sempurna
                // vertikal lurus
                leafRow.getStyle()
                        .set("padding", "10px 14px 10px " + (baseIndent) + "px")
                        .set("display", "flex")
                        .set("align-items", "center")
                        .set("cursor", "pointer")
                        .set("user-select", "none")
                        .set("transition", "all 0.2s ease")
                        .set("color", "#c7d2fe")
                        .set("box-sizing", "border-box")
                        .set("border-left", "3px solid transparent");

                leafRow.getElement().addEventListener("mouseover", e -> {
                }).addEventData("element.style.background='rgba(255,255,255,0.08)'");
                leafRow.getElement().addEventListener("mouseout", e -> {
                }).addEventData("element.style.background=''");

                Icon ic = resolveIcon(menu.getIconName());
                if (ic != null) {
                    ic.setSize("16px");
                    ic.getStyle()
                            .set("color", "rgba(255, 255, 255, 0.55)")
                            .set("margin-right", "10px")
                            .set("flex-shrink", "0");
                }

                Span t = new Span(menu.getMenuTitle());
                t.getStyle()
                        .set("font-size", "0.84rem")
                        .set("font-weight", "600")
                        .set("display", "-webkit-box")
                        .set("-webkit-line-clamp", "2")
                        .set("-webkit-box-orient", "vertical")
                        .set("overflow", "hidden")
                        .set("line-height", "1.3");

                if (ic != null) {
                    leafRow.add(ic, t);
                } else {
                    leafRow.add(t);
                }

                boolean isFav = favMenuCodes.contains(menu.getMenuCode());
                if (isFav) {
                    Icon starIc = VaadinIcon.STAR.create();
                    starIc.setSize("12px");
                    starIc.getStyle().set("color", "#f59e0b").set("margin-left", "auto");
                    leafRow.add(starIc);
                }

                // Context Menu (Klik kanan pada menu yang ada routenya)
                ContextMenu contextMenu = new ContextMenu(leafRow);
                if (isFav) {
                    contextMenu.addItem("❌ Remove from Favorites", ev -> {
                        if (currentUser != null) {
                            appUserFavoriteMenuRepository.deleteByUsernameAndMenuCode(currentUser.getUsername(),
                                    menu.getMenuCode());
                            Notification.show("Removed from favorites: " + menu.getMenuTitle(), 2500,
                                    Notification.Position.BOTTOM_END);
                            refreshFormMenu();
                        }
                    });
                } else {
                    contextMenu.addItem("⭐ Add to Favorite", ev -> {
                        if (currentUser != null) {
                            AppUserFavoriteMenu fav = new AppUserFavoriteMenu();
                            fav.setUsername(currentUser.getUsername());
                            fav.setMenuCode(menu.getMenuCode());
                            appUserFavoriteMenuRepository.save(fav);
                            Notification.show("Ditambahkan ke favorit: " + menu.getMenuTitle(), 2500,
                                    Notification.Position.BOTTOM_END);
                            refreshFormMenu();
                        }
                    });
                }

                leafRow.addClickListener(e -> {
                    setActiveLeaf(leafRow);
                    openMenuTab(menu);
                });

                leafRows.add(leafRow);
                container.add(leafRow);
            }
        }
    }

    private void setActiveLeaf(Div clickedRow) {
        clearActiveLeaves();
        clickedRow.getStyle().set("background", "rgba(255, 255, 255, 0.12)");
        clickedRow.getStyle().set("color", "#ffffff");
        clickedRow.getStyle().set("border-left-color", "#a5b4fc");
    }

    private void clearActiveLeaves() {
        for (Div row : leafRows) {
            row.getStyle().remove("background");
            row.getStyle().set("color", "#c7d2fe");
            row.getStyle().set("border-left-color", "transparent");
        }
    }

    public void openMenuTab(AppMenu menu) {
        openMenuTab(menu, (Object) null);
    }

    public void openMenuTab(AppMenu menu, String extra) {
        openMenuTab(menu, (Object) extra);
    }

    public void openMenuTab(AppMenu menu, Object extra) {
        openMenuTab(menu, extra, null);
    }

    /**
     * Menu alias: satu form boleh muncul di beberapa induk. Baris alias memakai
     * menu_code sendiri (primary key) dan menunjuk form aslinya lewat route_path.
     *
     * Fallback hanya dipakai bila menu_code memang tidak punya form DAN route_path
     * benar-benar sebuah form. Menu bawaan (SECURITY_ADMIN, FORM_BUILDER, dsb.)
     * route_path-nya berupa slug URL, bukan form code, jadi tidak ikut terpengaruh.
     */
    private String resolveMenuTargetCode(AppMenu menu) {
        String code = menu.getMenuCode();
        String route = menu.getRoutePath();
        if (route == null || route.isBlank() || route.trim().equals(code)) {
            return code;
        }
        if (formMetaRepository.findById(code).isPresent()) {
            return code;
        }
        String target = route.trim();
        if (formMetaRepository.findById(target).isPresent()) return target;
        return com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.dashboard.DashboardMetaService.class)
                .exists(target) ? target : code;
    }

    public void openMenuTab(AppMenu menu, Object extra, String forceTabId) {
        String code = resolveMenuTargetCode(menu);
        String title = menu.getMenuTitle();
        // Tab diidentifikasi lewat kode MENU, bukan kode form hasil resolve. Dengan
        // begitu menu alias (mis. FO_PASS_QC -> form FO_PRD_BOOK) tampil di tab sendiri
        // dengan judul menunya ("Foundry Pass QC"), bukan menumpang tab & judul form
        // aslinya ("Production Booking"). Isi tab tetap dibangun dari `code` (form asli).
        String activeTabId = forceTabId != null ? forceTabId : menu.getMenuCode();

        // EARLY EXIT: Mencegah eksekusi query (Eager Evaluation) jika tab sudah terbuka
        if (openTabs.containsKey(activeTabId)) {
            Tab tab = openTabs.get(activeTabId);
            tabSheet.setSelectedTab(tab);
            Component existingContent = tabSheet.getComponent(tab);
            if (existingContent instanceof GenericMasterDetailFormView mdView) {
                mdView.applyInitialParameters(extra);
            } else if (existingContent instanceof GenericFormView gView) {
                gView.applyInitialParameters(extra);
            }
            return;
        }

        if (tabLimitReached()) return;

        Component content = switch (code) {
            case "FORM_BUILDER" -> {
                FormBuilderView fb = new FormBuilderView(formMetaRepository, lovMetaRepository, dynamicDataService,
                        this::refreshFormMenu);
                if (extra instanceof String formCode && !formCode.isBlank()) {
                    formMetaRepository.findById(formCode).ifPresent(fb::loadFormDefinition);
                    fb.setFilterFormCode(formCode);
                }
                yield fb;
            }
            case "DB_EXPLORER" -> new DbExplorerView(dynamicDataService, securityService);
            case "REPORT_DESIGNER" -> new ReportDesignerView(reportMetaRepository, formMetaRepository,
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportResolver.class),
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportRunService.class),
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.JasperUploadService.class),
                    securityService);
            case "REPORT_RUNNER" -> new ReportRunnerView(reportMetaRepository,
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportAccessService.class),
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportRunService.class),
                    dynamicDataService, securityService);
            case "LOV_BUILDER" -> new LovBuilderView(lovMetaRepository, dynamicDataService);
            case "FORM_ACTION_BUILDER" -> new FormActionBuilderView(dynamicDataService.getFormActionMetaRepository(),
                    formMetaRepository, lovMetaRepository, dynamicDataService);
            case "STANDARD_FORMAT" -> new StandardFormatView(standardFormatService);
            case "FIELD_AUDIT_LOG" -> new FieldAuditLogView(dynamicDataService, securityService);
            case "AUDIT_TRAIL_RESTORE" -> new AuditTrailView(dynamicDataService, dynamicDataService.getJdbcTemplate());
            case "PRODUCTION_SCHEDULER" -> new ProductionSchedulerView(dynamicDataService);
            case "SECURITY_ADMIN" -> new UserAuthorityAdminView(appUserRepository, appRoleRepository, appMenuRepository,
                    roleMenuPermissionRepository, appUserFavoriteMenuRepository, formMetaRepository,
                    reportMetaRepository, securityService,
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.security.sso.SsoService.class));
            default -> {
                Optional<FormMeta> optForm = formMetaRepository.findById(code);
                if (optForm.isPresent()) {
                    FormMeta form = optForm.get();
                    if ("MASTER_DETAIL".equalsIgnoreCase(form.getFormType())) {
                        GenericMasterDetailFormView mdView = new GenericMasterDetailFormView(formMetaRepository,
                                dynamicDataService, securityService);
                        mdView.setAuthorityMenuCode(menu.getMenuCode());
                        mdView.setParameter(null, code);
                        mdView.hideTitle();
                        mdView.getStyle().set("padding", "4px");
                        mdView.applyInitialParameters(extra);
                        mdView.setCloseHandler(() -> closeTabById(activeTabId));
                        yield mdView;
                    } else if ("SCHEDULER_SPLIT".equalsIgnoreCase(form.getFormType())) {
                        DynamicSchedulerView schView = new DynamicSchedulerView(formMetaRepository,
                                schedulerConfigRepository, dynamicDataService, securityService,
                                dynamicDataService.getJdbcTemplate());
                        schView.setParameter(null, code);
                        schView.hideTitle();
                        schView.getStyle().set("padding", "4px");
                        schView.applyInitialParameters(extra);
                        schView.setCloseHandler(() -> closeTabById(activeTabId));
                        yield schView;
                    } else {
                        GenericFormView gView = new GenericFormView(formMetaRepository, dynamicDataService,
                                securityService);
                        gView.setAuthorityMenuCode(menu.getMenuCode());
                        gView.setParameter(null, code);
                        gView.hideTitle();
                        gView.getStyle().set("padding", "4px");
                        gView.applyInitialParameters(extra);
                        gView.setCloseHandler(() -> closeTabById(activeTabId));
                        yield gView;
                    }
                }

                com.vaadinerp.dashboard.DashboardMetaService dashMeta = com.vaadinerp.config.SpringContextHolder
                        .getBean(com.vaadinerp.dashboard.DashboardMetaService.class);
                java.util.Optional<com.vaadinerp.dashboard.DashboardModel.DashboardDef> dash = dashMeta.find(code);
                if (dash.isPresent()) {
                    String dashKey = dash.get().dashboardCode();
                    com.vaadinerp.dashboard.DynamicDashboardView dv = new com.vaadinerp.dashboard.DynamicDashboardView(
                            com.vaadinerp.dashboard.DashboardMerger.merge(java.util.List.of(dash.get())),
                            com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportDataService.class),
                            reportMetaRepository,
                            com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportAccessService.class),
                            dynamicDataService,
                            com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportRunService.class),
                            securityService,
                            loadDashboardPrefs(dashKey),
                            dashboardPrefSaver(dashKey));
                    yield dv;
                }

                VerticalLayout placeholder = new VerticalLayout();
                placeholder.setSizeFull();
                placeholder.setAlignItems(Alignment.CENTER);
                placeholder.setJustifyContentMode(JustifyContentMode.CENTER);
                Span ph = new Span("Menu '" + title + "' has no View implementation yet.");
                ph.getStyle().set("color", "#64748b");
                placeholder.add(ph);
                yield placeholder;
            }
        };

        openTab(activeTabId, title, content, code, extra);
    }

    public void openTabByCode(String code, String title) {
        openTabByCode(code, title, (Object) null);
    }

    public void openTabByCode(String code, String title, String extra) {
        openTabByCode(code, title, (Object) extra);
    }

    public void openTabByCode(String code, String title, Object extra) {
        openTabByCode(code, null, title, extra);
    }

    public void openTabByCode(String code, String forceTabId, String title, Object extra) {
        if (code == null || code.isBlank())
            return;

        String activeTabId = forceTabId != null ? forceTabId : code;
        if (openTabs.containsKey(activeTabId)) {
            Tab tab = openTabs.get(activeTabId);
            tabSheet.setSelectedTab(tab);
            Component content = tabSheet.getComponent(tab);
            if (content instanceof GenericMasterDetailFormView mdView) {
                mdView.applyInitialParameters(extra);
            } else if (content instanceof GenericFormView gView) {
                gView.applyInitialParameters(extra);
            }
            return;
        }
        String targetCode = code;
        String targetTitle = title != null && !title.isBlank() ? title : code;

        Optional<FormMeta> optForm = formMetaRepository.findById(targetCode);
        if (optForm.isEmpty()) {
            for (FormMeta fm : formMetaRepository.findAll()) {
                if (fm.getFormCode() != null && fm.getFormCode().equalsIgnoreCase(targetCode)) {
                    optForm = Optional.of(fm);
                    targetCode = fm.getFormCode();
                    break;
                } else if (title != null && fm.getFormTitle() != null
                        && fm.getFormTitle().equalsIgnoreCase(title.trim())) {
                    optForm = Optional.of(fm);
                    targetCode = fm.getFormCode();
                    break;
                }
            }
        }
        if (optForm.isEmpty()) {
            for (AppMenu m : appMenuRepository.findAll()) {
                if (m.getMenuCode() != null && m.getMenuCode().equalsIgnoreCase(targetCode)) {
                    targetCode = m.getMenuCode();
                    if (title == null || title.isBlank())
                        targetTitle = m.getMenuTitle();
                    break;
                } else if (title != null && m.getMenuTitle() != null
                        && m.getMenuTitle().equalsIgnoreCase(title.trim())) {
                    targetCode = m.getMenuCode();
                    targetTitle = m.getMenuTitle();
                    break;
                }
            }
        } else {
            if (title != null && !title.isBlank())
                targetTitle = title;
            else if (optForm.get().getFormTitle() != null)
                targetTitle = optForm.get().getFormTitle();
        }

        AppMenu menu = new AppMenu();
        menu.setMenuCode(targetCode);
        menu.setMenuTitle(targetTitle);
        openMenuTab(menu, extra, forceTabId);
    }

    private void openChangePasswordDialog() {
        AppUser curr = securityService.getCurrentUser();
        if (curr == null) {
            Notification.show("You are not logged in!", 3000, Notification.Position.TOP_CENTER);
            return;
        }

        // Sesi SSO: password ada di Authentik, jadi ganti password dibuka di Authentik (tab baru agar
        // pekerjaan di GMS tidak hilang). Login manual tetap memakai dialog lokal di bawah.
        com.vaadin.flow.server.VaadinSession vs = com.vaadin.flow.server.VaadinSession.getCurrent();
        boolean viaSso = vs != null
                && Boolean.TRUE.equals(vs.getAttribute(com.vaadinerp.views.SsoCallbackView.ATTR_SSO_LOGIN));
        if (viaSso && ssoService != null && ssoService.isEnabled()) {
            String url = ssoService.changePasswordUrl();
            if (url != null && !url.isBlank()) {
                getUI().ifPresent(ui -> ui.getPage().open(url));
                return;
            }
        }

        Dialog dialog = new Dialog();
        dialog.setWidth("400px");
        dialog.setCloseOnEsc(true);
        dialog.setCloseOnOutsideClick(false);

        H3 title = new H3("Change Password");
        title.getStyle().set("margin", "0 0 16px 0").set("color", "#1e293b");

        PasswordField oldPassField = new PasswordField("Current Password");
        oldPassField.setWidthFull();
        PasswordField newPassField = new PasswordField("New Password");
        newPassField.setWidthFull();
        PasswordField confirmPassField = new PasswordField("Confirm New Password");
        confirmPassField.setWidthFull();

        VerticalLayout formLayout = new VerticalLayout(title, oldPassField, newPassField, confirmPassField);
        formLayout.setPadding(false);
        formLayout.setSpacing(true);

        Button btnSimpan = new com.vaadinerp.components.SafeButton("Save", VaadinIcon.CHECK.create(), e -> {
            String oldP = oldPassField.getValue();
            String newP = newPassField.getValue();
            String confP = confirmPassField.getValue();

            if (oldP.isEmpty() || newP.isEmpty() || confP.isEmpty()) {
                Notification.show("All fields are required!", 3000, Notification.Position.TOP_CENTER);
                return;
            }
            if (!newP.equals(confP)) {
                Notification.show("New password and confirmation do not match!", 3000,
                        Notification.Position.TOP_CENTER);
                return;
            }

            String error = securityService.changePassword(curr, oldP, newP);
            if (error != null) {
                Notification.show(error, 3000, Notification.Position.TOP_CENTER);
                return;
            }
            Notification.show("Password changed successfully!", 3000, Notification.Position.TOP_CENTER);
            dialog.close();
        });
        btnSimpan.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        btnSimpan.getStyle().set("background", "#4f46e5");

        Button btnBatal = new com.vaadinerp.components.SafeButton("Cancel", e -> dialog.close());
        btnBatal.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        HorizontalLayout btnLayout = new HorizontalLayout(btnBatal, btnSimpan);
        btnLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        btnLayout.setWidthFull();
        btnLayout.getStyle().set("margin-top", "20px");

        formLayout.add(btnLayout);
        dialog.add(formLayout);
        dialog.open();
    }

    private Icon resolveIcon(String iconName) {
        if (iconName == null || iconName.isBlank())
            return null;
        try {
            return VaadinIcon.valueOf(iconName.toUpperCase().replace("-", "_")).create();
        } catch (IllegalArgumentException e) {
            return switch (iconName.toUpperCase()) {
                case "FILE_TEXT" -> VaadinIcon.FILE_TEXT.create();
                case "FILE_TEXT_O" -> VaadinIcon.FILE_TEXT_O.create();
                case "COG" -> VaadinIcon.COG.create();
                case "BRIEFCASE" -> VaadinIcon.BRIEFCASE.create();
                default -> VaadinIcon.FILE.create();
            };
        }
    }

    private void setupTabSheet() {
        tabSheet.setSizeFull();
        tabSheet.getStyle().set("flex-grow", "1");
        Icon moreDots = VaadinIcon.ELLIPSIS_DOTS_H.create();
        moreDots.setSize("20px");
        Button moreButton = new Button(moreDots);
        moreButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        moreButton.getElement().setAttribute("title", "Tab actions");
        moreButton.getElement().setAttribute("aria-label", "Tab actions");
        ContextMenu moreMenu = new ContextMenu(moreButton);
        moreMenu.setOpenOnClick(true);
        fillTabMenu(moreMenu, tabSheet::getSelectedTab);
        tabSheet.setSuffixComponent(moreButton);
        openWelcomeTab();
    }

    /** Kunci atribut session untuk deep link: SecurityNavigationGuard menaruh kode form dari URL /generic/{kode}. */
    public static final String PENDING_OPEN_CODE = "PENDING_OPEN_CODE";

    @Override
    protected void onAttach(com.vaadin.flow.component.AttachEvent e) {
        super.onAttach(e);
        com.vaadin.flow.server.VaadinSession s = com.vaadin.flow.server.VaadinSession.getCurrent();
        if (s != null && s.getAttribute(PENDING_OPEN_CODE) instanceof String code) {
            s.setAttribute(PENDING_OPEN_CODE, null);
            openTabByCode(code, null);
        }
    }

    private void openWelcomeTab() {
        VerticalLayout welcomeContent = new VerticalLayout();
        welcomeContent.setSizeFull();
        welcomeContent.setPadding(true);
        welcomeContent.setSpacing(true);
        welcomeContent.setJustifyContentMode(JustifyContentMode.CENTER);
        welcomeContent.setAlignItems(Alignment.CENTER);
        welcomeContent.getStyle().set("background", "#ffffff");

        Icon portalIcon = VaadinIcon.GRID_BIG_O.create();
        portalIcon.setSize("70px");
        portalIcon.setColor("#6366f1");

        H1 mainTitle = new H1("Welcome");
        mainTitle.getStyle().set("margin", "10px 0").set("color", "#111827");

        Paragraph desc = new Paragraph(
                "Gunakan menu di sebelah kiri untuk mengelola data form dinamis, membuat form baru menggunakan Form Builder, atau mengeksplorasi tabel fisik yang terbuat di schema database 'dynamic'.");
        desc.getStyle().set("color", "#4b5563").set("text-align", "center").set("max-width", "600px");

        VerticalLayout cards = new VerticalLayout();
        cards.setPadding(false);
        cards.setSpacing(true);
        cards.setMaxWidth("600px");

        cards.add(
                createFeatureCard("Form Builder",
                        "Buat form baru secara interaktif, definisikan field, tipe data, LOV, serta cascading filters secara visual.",
                        VaadinIcon.TOOLS),
                createFeatureCard("Multi-tab Workspace",
                        "Buka beberapa form dinamis sekaligus dalam bentuk tab dan kelola data transaksi secara terisolasi.",
                        VaadinIcon.GRID_BIG),
                createFeatureCard("Database Schema Isolation",
                        "Semua tabel dinamis di-generate dan dikelola dalam schema PostgreSQL terpisah bernama 'dynamic'.",
                        VaadinIcon.DATABASE));

        // welcomeContent.add(portalIcon, mainTitle, desc, cards);
        welcomeContent.add(portalIcon, mainTitle);
        tabSheet.add("Home", buildHomeDashboard().orElse(welcomeContent));
    }

    /**
     * Home = gabungan dashboard (show_on_home) dari semua role user, dedupe widget (DashboardMerger).
     * Kosong bila user tidak punya dashboard atau tabel belum ada -> tampilan Welcome lama.
     */
    private java.util.Optional<com.vaadin.flow.component.Component> buildHomeDashboard() {
        try {
            AppUser u = securityService.getCurrentUser();
            if (u == null || u.getRoles() == null || u.getRoles().isEmpty()) return java.util.Optional.empty();
            java.util.List<com.vaadinerp.dashboard.DashboardModel.DashboardDef> defs = com.vaadinerp.config.SpringContextHolder
                    .getBean(com.vaadinerp.dashboard.DashboardMetaService.class)
                    .forHome(u.getRoles(), u.getRoles().contains("SUPER_ADMIN"));
            if (defs.isEmpty()) return java.util.Optional.empty();
            com.vaadinerp.dashboard.DynamicDashboardView dv = new com.vaadinerp.dashboard.DynamicDashboardView(
                    com.vaadinerp.dashboard.DashboardMerger.merge(defs),
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportDataService.class),
                    reportMetaRepository,
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportAccessService.class),
                    dynamicDataService,
                    com.vaadinerp.config.SpringContextHolder.getBean(com.vaadinerp.report.ReportRunService.class),
                    securityService,
                    loadDashboardPrefs("HOME"),
                    dashboardPrefSaver("HOME"));
            dv.getStyle().set("padding", "4px");
            return java.util.Optional.of(dv);
        } catch (Exception ex) {
            return java.util.Optional.empty(); // Home tidak boleh gagal karena dashboard
        }
    }

    private com.vaadinerp.dashboard.LayoutPrefs loadDashboardPrefs(String key) {
        try {
            AppUser u = securityService.getCurrentUser();
            if (u == null) return new com.vaadinerp.dashboard.LayoutPrefs();
            com.vaadinerp.security.repository.AppUserGridPreferenceRepository repo =
                com.vaadinerp.config.SpringContextHolder.getBean(
                    com.vaadinerp.security.repository.AppUserGridPreferenceRepository.class);
            return repo.findByUsernameAndFormCodeAndGridId(u.getUsername(), "DASHBOARD", key)
                .map(p -> com.vaadinerp.dashboard.LayoutPrefs.parse(p.getColumnOrderJson()))
                .orElse(new com.vaadinerp.dashboard.LayoutPrefs());
        } catch (Exception ex) {
            return new com.vaadinerp.dashboard.LayoutPrefs();
        }
    }

    private java.util.function.Consumer<String> dashboardPrefSaver(String key) {
        try {
            AppUser u = securityService.getCurrentUser();
            if (u == null) return null;
            String username = u.getUsername();
            com.vaadinerp.security.repository.AppUserGridPreferenceRepository repo =
                com.vaadinerp.config.SpringContextHolder.getBean(
                    com.vaadinerp.security.repository.AppUserGridPreferenceRepository.class);
            return json -> {
                if (json == null) {
                    repo.deleteByUsernameAndFormCodeAndGridId(username, "DASHBOARD", key);
                } else {
                    com.vaadinerp.security.entity.AppUserGridPreference pref =
                        repo.findByUsernameAndFormCodeAndGridId(username, "DASHBOARD", key)
                            .orElse(new com.vaadinerp.security.entity.AppUserGridPreference());
                    pref.setUsername(username);
                    pref.setFormCode("DASHBOARD");
                    pref.setGridId(key);
                    pref.setColumnOrderJson(json);
                    pref.setUpdatedAt(java.time.LocalDateTime.now());
                    repo.save(pref);
                }
            };
        } catch (Exception ex) {
            return null;
        }
    }

    private HorizontalLayout createFeatureCard(String title, String desc, VaadinIcon icon) {
        HorizontalLayout card = new HorizontalLayout();
        card.setWidthFull();
        card.setPadding(true);
        card.setSpacing(true);
        card.getStyle()
                .set("background", "#f9fafb")
                .set("border", "1px solid #e5e7eb")
                .set("border-radius", "8px");

        Icon ic = icon.create();
        ic.setColor("#6366f1");
        ic.setSize("30px");

        VerticalLayout textLayout = new VerticalLayout();
        textLayout.setPadding(false);
        textLayout.setSpacing(false);

        Span tSpan = new Span(title);
        tSpan.getStyle().set("font-weight", "600").set("color", "#111827");

        Span dSpan = new Span(desc);
        dSpan.getStyle().set("font-size", "0.85rem").set("color", "#6b7280");

        textLayout.add(tSpan, dSpan);
        card.add(ic, textLayout);
        card.setVerticalComponentAlignment(Alignment.CENTER, ic);
        return card;
    }

    private void openTab(String tabId, String tabTitle, Component content, String originalCode, Object extra) {
        if (openTabs.containsKey(tabId)) {
            tabSheet.setSelectedTab(openTabs.get(tabId));
            return;
        }

        if (tabLimitReached()) return;

        Div headerLayout = new Div();
        headerLayout.getStyle()
                .set("display", "flex")
                .set("align-items", "center")
                .set("gap", "0");

        Span titleSpan = new Span(tabTitle);
        titleSpan.getStyle().set("font-size", "0.9rem");

        Runnable duplicateAction = () -> {
            int copyNum = 2;
            while (openTabs.containsKey(originalCode + "_DUP_" + copyNum)) {
                copyNum++;
            }
            String newTabId = originalCode + "_DUP_" + copyNum;
            AppMenu mockMenu = new AppMenu();
            mockMenu.setMenuCode(originalCode);
            String baseTitle = tabTitle.replaceAll(" \\(\\d+\\)$", "");
            mockMenu.setMenuTitle(baseTitle + " (" + copyNum + ")");

            openMenuTab(mockMenu, extra, newTabId);
        };

        headerLayout.add(titleSpan, createTabCloseButton(() -> closeTabById(tabId)));

        Tab previous = deselectForAdd();
        try {
            Tab tab = tabSheet.add(headerLayout, content);
            openTabs.put(tabId, tab);
            com.vaadin.flow.component.ComponentUtil.setData(tab, TAB_DUP_ACTION, duplicateAction);

            // Context Menu untuk Tab (Klik Kanan)
            com.vaadin.flow.component.contextmenu.ContextMenu contextMenu = new com.vaadin.flow.component.contextmenu.ContextMenu(
                    tab);
            fillTabMenu(contextMenu, () -> tab);
            com.vaadin.flow.component.ComponentUtil.setData(tab, TAB_CONTEXT_MENU, contextMenu);

            tabSheet.setSelectedTab(tab);
        } catch (RuntimeException e) {
            restoreSelection(previous);
            throw e;
        }
    }

    private static final String TAB_DUP_ACTION = "tabDuplicateAction";
    private static final String TAB_CONTEXT_MENU = "tabContextMenu";

    /** Tombol tutup tab: area klik 22px (gaya di styles.css, kelas tab-close), selalu tampil. */
    private Span createTabCloseButton(Runnable onClose) {
        Icon icon = VaadinIcon.CLOSE_SMALL.create();
        icon.setSize("14px");
        Span button = new Span(icon);
        button.addClassName("tab-close");
        button.getElement().setAttribute("title", "Close tab");
        button.getElement().setAttribute("aria-label", "Close tab");
        button.addClickListener(e -> onClose.run());
        return button;
    }

    private Component tabMenuItem(VaadinIcon icon, String text, boolean danger) {
        Icon i = icon.create();
        i.setSize("16px");
        Span label = new Span(text);
        Div row = new Div(i, label);
        row.addClassName("tab-menu-item");
        if (danger) {
            row.addClassName("danger");
        }
        return row;
    }

    /** Isi menu tab (tombol titik tiga dan klik kanan). target = tab yang dikenai aksi. */
    private void fillTabMenu(ContextMenu menu, java.util.function.Supplier<Tab> target) {
        menu.setOverlayClassName("tab-menu");
        menu.addItem(tabMenuItem(VaadinIcon.COPY_O, "Duplicate tab", false), e -> {
            Tab t = target.get();
            Object dup = t == null ? null : com.vaadin.flow.component.ComponentUtil.getData(t, TAB_DUP_ACTION);
            if (dup instanceof Runnable r) {
                r.run();
            } else {
                Notification.show("This tab can't be duplicated", 2500, Notification.Position.BOTTOM_START);
            }
        });
        menu.addSeparator();
        menu.addItem(tabMenuItem(VaadinIcon.CLOSE_CIRCLE_O, "Close other tabs", false), e -> {
            Tab keep = target.get();
            for (Map.Entry<String, Tab> en : new java.util.ArrayList<>(openTabs.entrySet())) {
                if (en.getValue() != keep) {
                    closeTabById(en.getKey());
                }
            }
            if (keep != null) {
                tabSheet.setSelectedTab(keep);
            }
        });
        menu.addItem(tabMenuItem(VaadinIcon.CLOSE, "Close all tabs", true), e -> {
            for (String id : new java.util.ArrayList<>(openTabs.keySet())) {
                closeTabById(id);
            }
        });
    }

    public int getNextDuplicateNumber(String originalCode) {
        int copyNum = 2;
        while (openTabs.containsKey(originalCode + "_DUP_" + copyNum)) {
            copyNum++;
        }
        return copyNum;
    }

    /**
     * Buka Component arbitrer (mis. output report) sebagai tab tertutup. Re-open
     * dengan id sama = refresh.
     */
    public void openComponentTab(String tabId, String title, Component content) {
        boolean refresh = openTabs.containsKey(tabId);
        if (!refresh && tabLimitReached()) {
            return;
        }
        // Pilihan dilepas SEBELUM tab lama ditutup: menghapus tab bisa menggeser pilihan dan memicu reload
        // grid di tab asal, sama seperti add() (lihat deselectForAdd).
        Tab previous = deselectForAdd();
        try {
            if (refresh) {
                closeTabById(tabId); // refresh isi
            }
            Div header = new Div();
            header.getStyle().set("display", "flex").set("align-items", "center").set("gap", "6px");
            Span titleSpan = new Span(title);
            titleSpan.getStyle().set("font-size", "0.9rem");
            header.add(titleSpan, createTabCloseButton(() -> closeTabById(tabId)));
            Tab tab = tabSheet.add(header, content);
            openTabs.put(tabId, tab);
            tabSheet.setSelectedTab(tab);
        } catch (RuntimeException e) {
            restoreSelection(previous);
            throw e;
        }
    }

    /**
     * Lepas pilihan tab sebelum tab baru ditambahkan. TabSheet.add() menjalankan updateContent(), yang memanggil
     * Element.setEnabled(true) pada panel yang sedang terpilih (Vaadin 24.10.7) tanpa memeriksa apakah statusnya
     * berubah; Grid menjawabnya dengan DataCommunicator.reset(), jadi COUNT + halaman pertama grid tab yang
     * ditinggalkan ikut diulang. Panel yang tidak terpilih hanya dinonaktifkan lewat StateNode, tanpa
     * pemberitahuan. Memilih kembali tab lama tetap memuat ulang grid-nya seperti biasa.
     *
     * @return tab yang tadinya terpilih, untuk restoreSelection bila penambahan gagal
     */
    private Tab deselectForAdd() {
        Tab previous = tabSheet.getSelectedTab();
        tabSheet.setSelectedTab(null);
        return previous;
    }

    /** Pulihkan pilihan bila penambahan tab gagal, supaya layar tidak tertinggal tanpa tab terpilih. */
    private void restoreSelection(Tab previous) {
        if (tabSheet.getSelectedTab() != null) {
            return;
        }
        if (previous != null && tabSheet.getIndexOf(previous) >= 0) {
            tabSheet.setSelectedTab(previous);
        } else if (tabSheet.getTabCount() > 0) {
            tabSheet.setSelectedIndex(0);
        }
    }

    public void closeTabById(String tabId) {
        Tab tab = openTabs.remove(tabId);
        if (tab != null) {
            com.vaadin.flow.component.Component content = tabSheet.getComponent(tab);
            tabSheet.remove(tab);

            // ContextMenu tab tidak ikut terhapus saat target dilepas (ia ditempel ke UI): lepas manual
            // supaya tidak tertinggal menu yatim (server dan elemen DOM) untuk tiap tab yang pernah dibuka.
            if (com.vaadin.flow.component.ComponentUtil.getData(tab, TAB_CONTEXT_MENU) instanceof ContextMenu menu) {
                menu.setTarget(null);
                menu.removeFromParent();
            }
            com.vaadin.flow.component.ComponentUtil.setData(tab, TAB_CONTEXT_MENU, null);
            com.vaadin.flow.component.ComponentUtil.setData(tab, TAB_DUP_ACTION, null);

            if (content != null) {
                // Explicit DOM shredding to aid GC
                if (content instanceof com.vaadin.flow.component.HasComponents hasComponents) {
                    hasComponents.removeAll();
                }

                // Call explicit cleanup methods to drop heavy references
                if (content instanceof GenericFormView formView) {
                    formView.cleanup();
                } else if (content instanceof GenericMasterDetailFormView mdView) {
                    mdView.cleanup();
                } else if (content instanceof VisualQueryBuilderView vqbView) {
                    vqbView.cleanup();
                } else if (content instanceof DynamicSchedulerView schedulerView) {
                    schedulerView.cleanup();
                } else if (content instanceof DbExplorerView dbExplorerView) {
                    dbExplorerView.cleanup();
                } else if (content instanceof UserAuthorityAdminView userAdminView) {
                    userAdminView.cleanup();
                }
            }
        }
        if (openTabs.isEmpty()) {
            tabSheet.setSelectedIndex(0);
            clearActiveLeaves();
        }
    }


    private void refreshFormMenu() {
        buildMenuTreeInMemory();
    }

    private void buildMenuTreeInMemory() {
        menuContainer.removeAll();
        leafRows.clear();

        List<AppMenu> allMenus = appMenuRepository.findAllByOrderByDisplayOrderAsc();

        Map<String, List<AppMenu>> menuChildrenMap = new HashMap<>();
        for (AppMenu m : allMenus) {
            String parent = m.getParentMenuCode();
            menuChildrenMap.computeIfAbsent(parent, k -> new ArrayList<>()).add(m);
        }

        AppUser currentUser = securityService.getCurrentUser();
        Set<String> allowedMenus = new java.util.HashSet<>();
        if (currentUser != null && currentUser.getRoles() != null) {
            if (currentUser.getRoles().contains("SUPER_ADMIN")) {
                allowedMenus.addAll(allMenus.stream().map(m -> m.getMenuCode()).collect(Collectors.toSet()));
            } else {
                for (String role : currentUser.getRoles()) {
                    List<RoleMenuPermission> perms = roleMenuPermissionRepository.findByRoleCode(role);
                    for (RoleMenuPermission p : perms) {
                        allowedMenus.add(p.getMenuCode());
                    }
                }
            }
        }

        Set<String> favMenuCodes = currentUser != null
                ? appUserFavoriteMenuRepository.findByUsername(currentUser.getUsername()).stream()
                        .map(m -> m.getMenuCode())
                        .collect(Collectors.toSet())
                : java.util.Collections.emptySet();

        buildCustomMenuTree(null, menuContainer, 0, menuChildrenMap, allowedMenus, favMenuCodes);
    }
}
