package com.floodguard.controller;

import com.floodguard.app.AppServices;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Top-level desktop application shell coordinating sidebar navigation across all 7 modules,
 * top header metadata, and live MySQL connection status.
 */
public class MainLayoutController {

    private final AppServices services;
    private final BorderPane root = new BorderPane();
    private final StackPane contentArea = new StackPane();
    private final Label headerTitle = new Label();
    private final Label headerSubtitle = new Label();
    private final Label dbStatusPill = new Label();

    private final Map<String, ModuleView> views = new LinkedHashMap<>();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private String activeKey;

    public MainLayoutController(AppServices services) {
        this.services = services;
        registerViews();
        buildShell();
        checkDbStatus();
        navigateTo("dashboard");
    }

    public BorderPane getRoot() {
        return root;
    }

    private void registerViews() {
        views.put("dashboard", new DashboardController(services));
        views.put("drainage", new DrainageController(services));
        views.put("floods", new FloodController(services));
        views.put("inspections", new InspectionController(services, () -> refreshView("risk")));
        views.put("risk", new RiskController(services));
        views.put("maintenance", new MaintenanceController(services));
        views.put("reports", new ReportController(services));
    }

    private void buildShell() {
        VBox sidebar = new VBox();
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(225);

        Label brand = new Label("FLOODGUARD");
        brand.getStyleClass().add("brand-title");
        Label subtitle = new Label("Bengaluru Drainage DSS");
        subtitle.getStyleClass().add("brand-subtitle");
        sidebar.getChildren().addAll(brand, subtitle);

        addNavButton(sidebar, "dashboard", "Dashboard");
        addNavButton(sidebar, "drainage", "Drainage Registry");
        addNavButton(sidebar, "floods", "Flood Incidents");
        addNavButton(sidebar, "inspections", "Inspections");
        addNavButton(sidebar, "risk", "Risk Assessment");
        addNavButton(sidebar, "maintenance", "Maintenance");
        addNavButton(sidebar, "reports", "Analytics & Reports");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label footerNote = new Label("Academic OOP Prototype\nJavaFX + MySQL JDBC");
        footerNote.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11px; -fx-padding: 8;");
        sidebar.getChildren().addAll(spacer, footerNote);

        headerTitle.getStyleClass().add("page-title");
        headerSubtitle.getStyleClass().add("page-subtitle");
        VBox titleBox = new VBox(2, headerTitle, headerSubtitle);

        Button refreshBtn = new Button("Refresh");
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setOnAction(e -> {
            checkDbStatus();
            if (activeKey != null) {
                refreshView(activeKey);
            }
        });

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);

        HBox topbar = new HBox(12, titleBox, topSpacer, dbStatusPill, refreshBtn);
        topbar.getStyleClass().add("topbar");
        topbar.setAlignment(Pos.CENTER_LEFT);

        contentArea.setPadding(new Insets(18));
        BorderPane centerWrapper = new BorderPane(contentArea, topbar, null, null, null);

        root.setLeft(sidebar);
        root.setCenter(centerWrapper);
    }

    private void addNavButton(VBox sidebar, String key, String label) {
        Button btn = new Button(label);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("nav-button");
        btn.setOnAction(e -> navigateTo(key));
        navButtons.put(key, btn);
        sidebar.getChildren().add(btn);
    }

    public void navigateTo(String key) {
        ModuleView view = views.get(key);
        if (view == null) {
            return;
        }
        activeKey = key;
        navButtons.forEach((k, b) -> {
            b.getStyleClass().remove("nav-button-active");
            if (k.equals(key)) {
                b.getStyleClass().add("nav-button-active");
            }
        });
        headerTitle.setText(view.getTitle());
        headerSubtitle.setText(view.getSubtitle());

        Node node = view.getView();
        contentArea.getChildren().setAll(node);
        view.refresh();
    }

    private void refreshView(String key) {
        ModuleView view = views.get(key);
        if (view != null) {
            view.refresh();
        }
    }

    private void checkDbStatus() {
        UiSupport.runAsync(
            () -> services.getDb().testConnection(),
            ok -> {
                dbStatusPill.getStyleClass().setAll(ok ? "status-pill-ok" : "status-pill-err");
                dbStatusPill.setText(ok ? "MySQL: Connected" : "MySQL: Disconnected");
            },
            err -> {
                dbStatusPill.getStyleClass().setAll("status-pill-err");
                dbStatusPill.setText("MySQL: Error");
            }
        );
    }
}
