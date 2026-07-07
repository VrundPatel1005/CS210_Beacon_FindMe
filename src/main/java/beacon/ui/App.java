package beacon.ui;

import beacon.io.GraphLoader;
import beacon.io.GraphSaver;
import beacon.model.Graph;
import beacon.model.Node;
import beacon.model.NodeType;

import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.List;

// The JavaFX application window: header, toolbar, the MapView canvas, the side panel (room search,
// stats, status, directions), and the footer note. Implements MapView.Bridge so the map can push
// updates into the panel.
public class App extends Application implements MapView.Bridge {

    private static final String SAMPLE_RESOURCE = "/beacon-findme-map.txt";

    private MapView mapView;
    private Stage stage;

    // Side-panel controls the bridge methods update.
    private final Label distanceValue = new Label("—");
    private final Label timeValue = new Label("—");
    private final Label statusLabel = new Label();
    private final ObservableList<String> directionItems = FXCollections.observableArrayList();
    private TextField fromField;
    private TextField toField;

    // Builds and shows the window: loads the sample map, lays out the UI, and tries a floor plan.
    @Override
    public void start(Stage stage) {
        this.stage = stage;

        // Load the bundled sample map; fall back to an empty graph on failure.
        Graph graph = loadSampleOrEmpty();
        mapView = new MapView(graph, this);

        BorderPane root = new BorderPane();
        root.setTop(buildTopArea());
        root.setCenter(buildCenter());
        root.setBottom(buildFooter());

        // Try a bundled floor plan; the placeholder grid stays if it's absent.
        tryAutoLoadFloorPlan();
        graphChanged();
        status("Find route: click a start room, then a destination.", false);

        stage.setTitle("Beacon FindMe — University Hall indoor wayfinder");
        stage.setScene(new Scene(root, 1280, 760));
        stage.show();
    }

    // ---------- Top: header + toolbar ----------

    // Builds the header banner stacked above the toolbar.
    private VBox buildTopArea() {
        Label title = new Label("▲ Beacon FindMe");
        title.setFont(Font.font(20));
        title.setStyle("-fx-text-fill: white; -fx-font-weight: bold;");
        Label subtitle = new Label("University Hall indoor wayfinder");
        subtitle.setStyle("-fx-text-fill: #cdd9e5;");
        VBox header = new VBox(2, title, subtitle);
        header.setPadding(new Insets(12, 18, 12, 18));
        header.setStyle("-fx-background-color: #102a43;");

        return new VBox(header, buildToolbar());
    }

    // Builds the toolbar: the four mode toggles, the node-type picker, and the action buttons.
    private HBox buildToolbar() {
        // The four modes share a ToggleGroup so exactly one is active.
        ToggleGroup modeGroup = new ToggleGroup();
        ToggleButton add = modeButton("Add node", MapView.Mode.ADD, modeGroup);
        ToggleButton connect = modeButton("Connect", MapView.Mode.CONNECT, modeGroup);
        ToggleButton delete = modeButton("Delete node", MapView.Mode.DELETE, modeGroup);

        // Node type used only in Add-node mode.
        ChoiceBox<NodeType> typeChoice = new ChoiceBox<>(
                FXCollections.observableArrayList(NodeType.values()));
        typeChoice.setValue(NodeType.ROOM);
        typeChoice.valueProperty().addListener((obs, old, val) -> mapView.setAddType(val));

        Button upload = new Button("Upload floor plan");
        upload.setOnAction(e -> onUpload());
        Button export = new Button("Export map");
        export.setOnAction(e -> onExport());
        Button importBtn = new Button("Import map");
        importBtn.setOnAction(e -> onImport());
        Button clear = new Button("Clear selection");
        clear.setOnAction(e -> mapView.clearSelection());

        // Zoom controls (also: scroll wheel to zoom, drag empty space to pan).
        Button zoomIn = new Button("Zoom +");
        zoomIn.setOnAction(e -> mapView.zoomIn());
        Button zoomOut = new Button("Zoom −");
        zoomOut.setOnAction(e -> mapView.zoomOut());
        Button zoomReset = new Button("Reset view");
        zoomReset.setOnAction(e -> mapView.resetView());

        HBox bar = new HBox(8, add, connect, delete, typeChoice,
                upload, export, importBtn, clear,
                zoomIn, zoomOut, zoomReset);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 18, 10, 18));
        bar.setStyle("-fx-background-color: white; -fx-border-color: #d6cfc0; -fx-border-width: 0 0 1 0;");
        return bar;
    }

    // Builds one mode toggle button that switches the map's mode and shows a hint.
    private ToggleButton modeButton(String text, MapView.Mode mode, ToggleGroup group) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(group);
        btn.setOnAction(e -> {
            // A ToggleGroup can briefly have nothing selected; keep this one on.
            if (!btn.isSelected()) btn.setSelected(true);
            mapView.setMode(mode);
            status(modeHint(mode), false);
        });
        return btn;
    }

    // Returns the one-line hint shown when a mode is selected.
    private String modeHint(MapView.Mode mode) {
        return switch (mode) {
            case ROUTE -> "Find route: click a start node, then a destination.";
            case ADD -> "Add node: pick a type, then click empty space on the map.";
            case CONNECT -> "Connect: click one node, then another to link them.";
            case DELETE -> "Delete node: click a node to remove it and its edges.";
        };
    }

    // ---------- Center: map + side panel ----------

    // Builds the center area: the scrollable map on the left and the side panel on the right.
    private HBox buildCenter() {
        ScrollPane mapScroll = new ScrollPane(mapView.getCanvas());
        mapScroll.setPannable(false);
        HBox.setHgrow(mapScroll, Priority.ALWAYS);

        VBox panel = buildPanel();

        HBox center = new HBox(16, mapScroll, panel);
        center.setPadding(new Insets(16, 18, 16, 18));
        return center;
    }

    // Builds the side panel: room search, distance/time stats, status line, and directions list.
    private VBox buildPanel() {
        // Room search — resolves names through the labelToId symbol table.
        fromField = new TextField();
        fromField.setPromptText("e.g. 1-100");
        toField = new TextField();
        toField.setPromptText("e.g. Main exit");
        Button searchBtn = new Button("Find route");
        searchBtn.setMaxWidth(Double.MAX_VALUE);
        searchBtn.setStyle("-fx-background-color: #f0a202; -fx-font-weight: bold;");
        searchBtn.setOnAction(e -> onSearch());

        VBox search = new VBox(8,
                labeledField("From room", fromField),
                labeledField("To room", toField),
                searchBtn);

        // Stats: distance + walk time.
        VBox distBox = statBox("Distance", distanceValue);
        VBox timeBox = statBox("Walk time", timeValue);
        HBox stats = new HBox(10, distBox, timeBox);
        HBox.setHgrow(distBox, Priority.ALWAYS);
        HBox.setHgrow(timeBox, Priority.ALWAYS);

        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setPadding(new Insets(8, 10, 8, 10));
        statusLabel.setStyle("-fx-background-color: #fbf6e7; -fx-border-color: #ecd9a2; -fx-border-radius: 6;");

        Label dirHeading = new Label("Directions");
        dirHeading.setFont(Font.font(14));
        dirHeading.setStyle("-fx-font-weight: bold;");

        ListView<String> directions = new ListView<>(directionItems);
        directions.setPrefHeight(280);
        VBox.setVgrow(directions, Priority.ALWAYS);
        clearRouteInfo();

        VBox panel = new VBox(12, search, stats, statusLabel, dirHeading, directions);
        panel.setPrefWidth(330);
        panel.setMinWidth(330);
        panel.setPadding(new Insets(14));
        panel.setStyle("-fx-background-color: white; -fx-border-color: #d6cfc0; -fx-border-radius: 8;");
        return panel;
    }

    // Builds one labeled stat box (a caption above a bold value).
    private VBox statBox(String label, Label value) {
        Label l = new Label(label);
        l.setStyle("-fx-text-fill: #5b6b7b; -fx-font-size: 11;");
        value.setStyle("-fx-font-size: 18; -fx-font-weight: bold;");
        VBox box = new VBox(2, l, value);
        box.setPadding(new Insets(8, 10, 8, 10));
        box.setStyle("-fx-background-color: #f7f3ea; -fx-border-color: #d6cfc0; -fx-border-radius: 6;");
        return box;
    }

    // Builds a small caption label stacked above a control.
    private VBox labeledField(String label, Region control) {
        Label l = new Label(label);
        l.setStyle("-fx-text-fill: #5b6b7b; -fx-font-size: 11;");
        control.setMaxWidth(Double.MAX_VALUE);
        return new VBox(2, l, control);
    }

    // Builds the footer note about how distances are estimated.
    private Label buildFooter() {
        Label footer = new Label(
            "A note on distances: All distances and walk times shown by the app are approximate. "
            + "They are derived from the building's floor plan by calibrating a pixels-to-feet scale "
            + "from the plan's printed scale bar, then measuring straight-line distances between "
            + "hand-placed points. Because point placement and scale calibration are done manually "
            + "on a scanned drawing, reported figures should be treated as close estimates, not exact "
            + "measurements. They are accurate enough for wayfinding, which is the app's purpose.");
        footer.setWrapText(true);
        footer.setTextAlignment(TextAlignment.LEFT);
        footer.setPadding(new Insets(14, 22, 14, 22));
        footer.setStyle("-fx-background-color: #1b3a5b; -fx-text-fill: #e8eef5; -fx-font-size: 11;");
        return footer;
    }

    // ---------- Toolbar actions ----------

    // Runs a route from the typed From/To room names, reporting clearly what went wrong.
    private void onSearch() {
        String fromText = fromField.getText().trim();
        String toText = toField.getText().trim();

        // Empty boxes: prompt for input instead of "searching" for a blank name.
        if (fromText.isEmpty() || toText.isEmpty()) {
            status("Type a room name in both the From and To boxes.", true);
            return;
        }

        Integer src = mapView.getGraph().idForLabel(fromText);
        Integer dst = mapView.getGraph().idForLabel(toText);
        if (src == null && dst == null) {
            status("Neither room was found. Check the spelling and try again.", true);
        } else if (src == null) {
            status("Could not find the From room: " + fromText, true);
        } else if (dst == null) {
            status("Could not find the To room: " + toText, true);
        } else if (src.equals(dst)) {
            status("The From and To rooms are the same. Pick two different rooms.", true);
        } else {
            mapView.runRoute(src, dst);
        }
    }

    // Prompts for a floor-plan image and sets it as the map background.
    private void onUpload() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose a floor-plan image");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif"));
        java.io.File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        Image img = new Image(file.toURI().toString());
        if (img.isError()) {
            status("That image could not be displayed.", true);
        } else {
            mapView.setBackground(img);
            status("Floor plan loaded.", false);
        }
    }

    // Prompts for a file and saves the current map to it.
    private void onExport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export map");
        chooser.setInitialFileName("beacon-findme-map.txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text map", "*.txt"));
        java.io.File file = chooser.showSaveDialog(stage);
        if (file == null) return;
        try {
            GraphSaver.saveToFile(mapView.getGraph(), file.toPath());
            status("Map exported to " + file.getName() + ".", false);
        } catch (IOException ex) {
            status("Could not save the map: " + ex.getMessage(), true);
        }
    }

    // Prompts for a map file and loads it, reporting a friendly message on failure.
    private void onImport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import map");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text map", "*.txt"));
        java.io.File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        try {
            Graph imported = GraphLoader.loadFromFile(file.toPath());
            mapView.setGraph(imported);
            status("Map imported successfully.", false);
        } catch (IOException ex) {
            status("Could not read that file: " + ex.getMessage(), true);
        } catch (GraphLoader.GraphFormatException ex) {
            status("That file could not be imported: " + ex.getMessage(), true);
        }
    }

    // ---------- Startup helpers ----------

    // Loads the bundled sample map, or returns an empty graph (and warns) if it can't be read.
    private Graph loadSampleOrEmpty() {
        try {
            return GraphLoader.loadFromResource(SAMPLE_RESOURCE);
        } catch (IOException | GraphLoader.GraphFormatException ex) {
            // Non-fatal: start with an empty map and tell the user.
            status("Could not load the sample map: " + ex.getMessage(), true);
            return new Graph();
        }
    }

    // Loads an optional bundled floor plan; absence is normal and silent.
    private void tryAutoLoadFloorPlan() {
        java.net.URL url = getClass().getResource("/floorplan.png");
        if (url == null) return;
        Image img = new Image(url.toExternalForm());
        if (!img.isError()) mapView.setBackground(img);
    }

    // ---------- MapView.Bridge ----------

    // Shows a status message, styled red for errors and amber otherwise.
    @Override
    public void status(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setStyle(error
                ? "-fx-background-color: #fdecea; -fx-border-color: #f3b6ad; -fx-border-radius: 6; -fx-text-fill: #8c2415;"
                : "-fx-background-color: #fbf6e7; -fx-border-color: #ecd9a2; -fx-border-radius: 6;");
        statusLabel.setPadding(new Insets(8, 10, 8, 10));
    }

    // Fills in the distance, walk time, and directions for a found route.
    @Override
    public void showRoute(int feet, String walkTime, List<String> steps) {
        distanceValue.setText(feet + " ft");
        timeValue.setText(walkTime);
        directionItems.setAll(steps);
    }

    // Clears the stats and directions back to their empty state.
    @Override
    public void clearRouteInfo() {
        distanceValue.setText("—");
        timeValue.setText("—");
        directionItems.setAll("No route yet.");
    }

    // Refreshes the search prompts so they point at real room names.
    @Override
    public void graphChanged() {
        String first = firstLabel();
        if (fromField != null) {
            fromField.setPromptText(first == null ? "type a room name" : "e.g. " + first);
        }
        String randomRoom = randomRoomLabel();
        if (toField != null) {
            toField.setPromptText(randomRoom == null ? "type a room name" : "e.g. " + randomRoom);
        }
    }

    // Returns the first labeled room's name, or null if there are none.
    private String firstLabel() {
        for (Node n : mapView.getGraph().allNodes()) {
            if (!n.label.isEmpty()) return n.label;
        }
        return null;
    }

    // Returns a random room number to use as an example, or null if there are no rooms. Uses
    // reservoir sampling so it picks uniformly in a single pass.
    private String randomRoomLabel() {
        String pick = null;
        int seen = 0;
        for (Node n : mapView.getGraph().allNodes()) {
            if (n.type == NodeType.ROOM && !n.label.isEmpty()) {
                seen++;
                if (Math.random() < 1.0 / seen) pick = n.label;
            }
        }
        return pick;
    }
}
