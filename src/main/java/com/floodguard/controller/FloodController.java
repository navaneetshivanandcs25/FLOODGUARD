package com.floodguard.controller;

import com.floodguard.app.AppServices;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;

/**
 * Module 3 – Flood Incident Registry viewing imported KML hotspots and allowing manual incident recording
 * with optional spatial linking to the nearest registered drain.
 */
public class FloodController implements ModuleView {

    private final AppServices services;
    private final VBox root = new VBox(12);
    private final TableView<FloodIncident> table = new TableView<>();
    private final Label countLabel = new Label("0 incidents");

    private final TextField searchField = new TextField();
    private final ComboBox<SeverityLevel> filterSeverity = new ComboBox<>();
    private final ComboBox<String> filterZone = new ComboBox<>();

    private final TextField nameField = new TextField();
    private final TextField wardField = new TextField();
    private final TextField zoneField = new TextField();
    private final TextField latField = new TextField();
    private final TextField lonField = new TextField();
    private final ComboBox<SeverityLevel> severityBox = new ComboBox<>();
    private final ComboBox<IncidentCategory> categoryBox = new ComboBox<>();
    private final DatePicker datePicker = new DatePicker();
    private final TextField notesField = new TextField();
    private final CheckBox autoLinkCheck = new CheckBox("Auto-link nearest drain (<= 500m)");

    public FloodController(AppServices services) {
        this.services = services;
        buildUi();
    }

    private void buildUi() {
        searchField.setPromptText("Search flood location, zone, or notes...");
        searchField.setPrefWidth(220);
        searchField.setOnAction(e -> applySearch());
        filterSeverity.setPromptText("All Severities");
        filterSeverity.getItems().setAll(SeverityLevel.values());
        filterZone.setPromptText("All BBMP Zones");
        filterZone.getItems().setAll("Bommanahalli", "Dasarahalli", "East", "Mahadevapura",
            "RR Nagar", "South", "West", "Yelahanka");

        Button searchBtn = new Button("Search / Filter");
        searchBtn.getStyleClass().add("btn-primary");
        searchBtn.setMinWidth(Region.USE_PREF_SIZE);
        searchBtn.setOnAction(e -> applySearch());

        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setMinWidth(Region.USE_PREF_SIZE);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            filterSeverity.setValue(null);
            filterZone.setValue(null);
            refresh();
        });
        countLabel.setMinWidth(Region.USE_PREF_SIZE);

        FlowPane filterBar = new FlowPane(10, 8, searchField, filterSeverity, filterZone, searchBtn, resetBtn, countLabel);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("card");

        configureTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(filterBar, table, buildFormCard());
    }

    @SuppressWarnings("unchecked")
    private void configureTable() {
        TableColumn<FloodIncident, String> nameCol = new TableColumn<>("Location");
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getLocationName()));
        TableColumn<FloodIncident, String> zoneCol = new TableColumn<>("Zone");
        zoneCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getZoneName() == null ? "-" : c.getValue().getZoneName()));
        TableColumn<FloodIncident, String> wardCol = new TableColumn<>("Ward");
        wardCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getWardNum() == null ? "-" : String.valueOf(c.getValue().getWardNum())));
        TableColumn<FloodIncident, String> sevCol = new TableColumn<>("Severity");
        sevCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSeverityLevel().name()));
        TableColumn<FloodIncident, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getIncidentCategory().name()));
        TableColumn<FloodIncident, String> linkCol = new TableColumn<>("Linked Drain");
        linkCol.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getLinkedDrainId() == null
                ? "Unlinked"
                : "#" + c.getValue().getLinkedDrainId() + " (" + c.getValue().getLinkDistanceMeters() + " m)"));
        TableColumn<FloodIncident, DataSourceType> srcCol = new TableColumn<>("Provenance");
        srcCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getDataSource()));
        srcCol.setCellFactory(UiSupport.provenanceBadgeCell());

        table.getColumns().setAll(nameCol, zoneCol, wardCol, sevCol, catCol, linkCol, srcCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private Node buildFormCard() {
        severityBox.getItems().setAll(SeverityLevel.values());
        severityBox.setValue(SeverityLevel.MODERATE);
        categoryBox.getItems().setAll(IncidentCategory.values());
        categoryBox.setValue(IncidentCategory.ROAD_FLOOD);
        autoLinkCheck.setSelected(true);

        nameField.setPromptText("Junction / Layout name");
        wardField.setPromptText("1..198 (optional)");
        zoneField.setPromptText("e.g., South, East");
        latField.setPromptText("12.80..13.20");
        lonField.setPromptText("77.40..77.85");
        notesField.setPromptText("Observed flooding context");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, UiSupport.formLabel("Location*"), nameField, UiSupport.formLabel("Severity*"), severityBox,
            UiSupport.formLabel("Category*"), categoryBox);
        grid.addRow(1, UiSupport.formLabel("Latitude*"), latField, UiSupport.formLabel("Longitude*"), lonField,
            UiSupport.formLabel("Ward #"), wardField);
        grid.addRow(2, UiSupport.formLabel("Zone"), zoneField, UiSupport.formLabel("Date"), datePicker,
            UiSupport.formLabel("Notes"), notesField);

        Button saveBtn = new Button("Record Flood Incident");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setMinWidth(Region.USE_PREF_SIZE);
        saveBtn.setOnAction(e -> handleCreate());

        HBox actions = new HBox(14, autoLinkCheck, saveBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        Label heading = new Label("Record Additional Flood Incident (Manual Entry)");
        heading.getStyleClass().add("section-heading");

        VBox card = new VBox(10, heading, grid, actions);
        card.getStyleClass().add("card");
        return card;
    }

    private void handleCreate() {
        try {
            double lat = UiSupport.parseRequiredDouble(latField, "Latitude");
            double lon = UiSupport.parseRequiredDouble(lonField, "Longitude");
            FloodIncident inc = new FloodIncident(
                nameField.getText().trim(), lat, lon,
                severityBox.getValue(), categoryBox.getValue(), DataSourceType.MANUAL_ENTRY);
            inc.setWardNum(UiSupport.parseOptionalPositiveInt(wardField, "Ward #"));
            if (!zoneField.getText().isBlank()) {
                inc.setZoneName(zoneField.getText().trim());
            }
            inc.setIncidentDate(datePicker.getValue());
            inc.setSourceFile("GUI_ENTRY");
            inc.setNotes(notesField.getText().trim());

            services.getFloodIncidentService().recordIncident(inc, autoLinkCheck.isSelected());
            UiSupport.showInfo("Flood Incident Saved",
                "Recorded incident '" + inc.getLocationName() + "'"
                    + (inc.getLinkedDrainId() == null ? " (no drain within 500m)" : " linked to drain #" + inc.getLinkedDrainId()));
            nameField.clear();
            latField.clear();
            lonField.clear();
            wardField.clear();
            zoneField.clear();
            notesField.clear();
            datePicker.setValue(null);
            refresh();
        } catch (Exception ex) {
            UiSupport.showValidationWarning(ex.getMessage());
        }
    }

    private void applySearch() {
        SeverityLevel sev = filterSeverity.getValue();
        String zone = filterZone.getValue();
        String kw = searchField.getText();
        UiSupport.runAsync(
            () -> services.getFloodIncidentService().search(sev, zone, kw),
            this::setTableItems,
            err -> UiSupport.showError("Search Failed", err)
        );
    }

    private void setTableItems(List<FloodIncident> list) {
        table.setItems(FXCollections.observableArrayList(list));
        countLabel.setText(String.format(Locale.ROOT, "%,d incidents", list.size()));
    }

    @Override
    public Node getView() {
        return root;
    }

    @Override
    public String getTitle() {
        return "Flood Incident Registry";
    }

    @Override
    public String getSubtitle() {
        return "Historical KML flood-prone hotspots and manually reported waterlogging incidents";
    }

    @Override
    public void refresh() {
        UiSupport.runAsync(
            () -> services.getFloodIncidentService().findAllAsDomain(),
            this::setTableItems,
            err -> UiSupport.showError("Load Flood Incidents Failed", err)
        );
    }
}
