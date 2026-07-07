package beacon.ui;

import beacon.algo.Dijkstra;
import beacon.algo.Directions;
import beacon.model.Config;
import beacon.model.Graph;
import beacon.model.Node;
import beacon.model.NodeType;

import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// The interactive map: a JavaFX Canvas that draws the graph and floor plan, plus the mouse handling
// for the four editing/routing modes. Panel updates (status text, stats, directions) are pushed
// back to App through the Bridge interface so this class stays focused on the map.
public class MapView {

    // The four interaction modes; only one is active at a time.
    public enum Mode { ROUTE, ADD, CONNECT, DELETE }

    // How the map talks back to the surrounding window.
    public interface Bridge {
        void status(String message, boolean error);
        void showRoute(int feet, String walkTime, List<String> steps);
        void clearRouteInfo();
        void graphChanged();   // a node/edge/label changed, so refresh the search list
    }

    static final int WIDTH = 1000;
    static final int HEIGHT = 680;
    private static final double HIT_RADIUS = 12; // px tolerance for clicking a node
    private static final double NODE_R = 7;      // node dot radius
    private static final double RING_R = 12;     // selection highlight ring radius
    private static final double MIN_ZOOM = 0.3;
    private static final double MAX_ZOOM = 6.0;
    private static final double ZOOM_STEP = 1.2; // per button press / wheel notch

    // Node colors by type, plus the route color.
    private static final Color ROOM_COLOR     = Color.web("#2f6fed"); // blue
    private static final Color JUNCTION_COLOR = Color.web("#8a94a6"); // gray
    private static final Color STAIR_COLOR    = Color.web("#f0a202"); // amber
    private static final Color ELEVATOR_COLOR = Color.web("#7b5cd6"); // purple
    private static final Color EXIT_COLOR     = Color.web("#0fa3a3"); // teal
    private static final Color ROUTE_COLOR    = Color.web("#ff6b5e"); // coral

    private final Canvas canvas = new Canvas(WIDTH, HEIGHT);
    private final GraphicsContext gc = canvas.getGraphicsContext2D();
    private final Bridge bridge;

    private Graph graph;
    private Image background;              // floor plan, or null for the placeholder grid
    private List<Node> routePath;          // highlighted route, or null
    private final List<Integer> selection = new ArrayList<>(); // clicked node ids

    private Mode mode = Mode.ROUTE;
    private NodeType addType = NodeType.ROOM;

    // Drag-to-move state.
    private Node draggingNode;     // node currently being dragged, or null
    private boolean didDrag;       // movement happened since press (suppresses the stray click)
    private double grabDx, grabDy; // offset from the node center to the press point

    // Zoom + pan: a view transform laid over the fixed-size canvas. World coordinates (the node x/y
    // in the map file) are unchanged; screen = world * zoom + pan.
    private double zoom = 1.0;
    private double panX = 0, panY = 0;
    private boolean panning;            // dragging empty space to pan the view
    private double lastScreenX, lastScreenY;

    // Constructs the map view over a graph, wiring up the mouse and scroll handlers.
    public MapView(Graph graph, Bridge bridge) {
        this.graph = graph;
        this.bridge = bridge;
        canvas.setOnMouseClicked(this::onClick);
        canvas.setOnMousePressed(this::onPress);
        canvas.setOnMouseDragged(this::onDrag);
        canvas.setOnMouseReleased(this::onRelease);
        canvas.setOnMouseMoved(this::onHover);
        canvas.setOnScroll(this::onScroll);
        draw();
    }

    // Returns the canvas node so the window can place it in the layout.
    public Canvas getCanvas() {
        return canvas;
    }

    // Returns the graph currently displayed.
    public Graph getGraph() {
        return graph;
    }

    // Swaps in a different graph (import / reset). Clears any route and selection.
    public void setGraph(Graph graph) {
        this.graph = graph;
        selection.clear();
        routePath = null;
        bridge.clearRouteInfo();
        bridge.graphChanged();
        draw();
    }

    // Switches the interaction mode, clearing the selection.
    public void setMode(Mode mode) {
        this.mode = mode;
        selection.clear();
        if (mode != Mode.ROUTE) routePath = null;
        draw();
    }

    // Sets the node type used when adding nodes in Add mode.
    public void setAddType(NodeType type) {
        this.addType = type;
    }

    // Sets the floor-plan background image and redraws.
    public void setBackground(Image image) {
        this.background = image;
        draw();
    }

    // Clears the current selection and route.
    public void clearSelection() {
        selection.clear();
        routePath = null;
        bridge.clearRouteInfo();
        draw();
    }

    // ---------- Mouse handling ----------

    // Handles a mouse click: right-click deletes, otherwise the active mode decides what happens.
    private void onClick(javafx.scene.input.MouseEvent evt) {
        // A drag just moved a node, so swallow the click so it isn't also treated as a
        // route/connect/delete on the node.
        if (didDrag) {
            didDrag = false;
            return;
        }
        double wx = toWorldX(evt.getX());
        double wy = toWorldY(evt.getY());
        Node node = hitTest(wx, wy);

        // Right-click deletes a node in any mode (with confirmation).
        if (evt.getButton() == MouseButton.SECONDARY) {
            if (node == null) {
                bridge.status("Right-click directly on a node to delete it.", false);
            } else {
                confirmAndDelete(node);
            }
            return;
        }

        switch (mode) {
            case ADD -> handleAdd(wx, wy, node);
            case CONNECT -> handleConnect(node);
            case DELETE -> handleDelete(node);
            case ROUTE -> handleRouteClick(node);
        }
    }

    // ---------- Drag a node to move it, or drag empty space to pan ----------

    // Records what the press landed on: a node to drag, or empty space to start a pan.
    private void onPress(javafx.scene.input.MouseEvent evt) {
        didDrag = false;
        draggingNode = null;
        panning = false;
        // Right-click is reserved for delete (handled in onClick); only drag with the left button.
        if (evt.getButton() != MouseButton.PRIMARY) return;
        Node node = hitTest(toWorldX(evt.getX()), toWorldY(evt.getY()));
        if (node != null) {
            draggingNode = node;
            grabDx = node.x - toWorldX(evt.getX());
            grabDy = node.y - toWorldY(evt.getY());
        } else {
            // Pressing empty space starts a pan.
            panning = true;
            lastScreenX = evt.getX();
            lastScreenY = evt.getY();
        }
    }

    // Moves the grabbed node, or pans the view, as the mouse is dragged.
    private void onDrag(javafx.scene.input.MouseEvent evt) {
        if (draggingNode != null) {
            // Keep the grab offset so the node doesn't jump under the cursor, and clamp to the map
            // so a node can't be dragged out of bounds.
            draggingNode.x = clamp(toWorldX(evt.getX()) + grabDx, 0, WIDTH);
            draggingNode.y = clamp(toWorldY(evt.getY()) + grabDy, 0, HEIGHT);
            didDrag = true;
            canvas.setCursor(Cursor.CLOSED_HAND);
            draw();
        } else if (panning) {
            // Pan by the raw screen delta (pan lives in screen space).
            panX += evt.getX() - lastScreenX;
            panY += evt.getY() - lastScreenY;
            lastScreenX = evt.getX();
            lastScreenY = evt.getY();
            didDrag = true;
            canvas.setCursor(Cursor.MOVE);
            draw();
        }
    }

    // Finishes a drag/pan and reports a moved node.
    private void onRelease(javafx.scene.input.MouseEvent evt) {
        if (draggingNode != null && didDrag) {
            bridge.status("Moved " + draggingNode.displayName()
                    + ". Re-run the route to update the distance.", false);
        }
        draggingNode = null;
        panning = false;
        canvas.setCursor(hitTest(toWorldX(evt.getX()), toWorldY(evt.getY())) != null
                ? Cursor.OPEN_HAND : Cursor.DEFAULT);
    }

    // Updates the cursor to hint that nodes are draggable: a hand over a node, an arrow elsewhere.
    private void onHover(javafx.scene.input.MouseEvent evt) {
        canvas.setCursor(hitTest(toWorldX(evt.getX()), toWorldY(evt.getY())) != null
                ? Cursor.OPEN_HAND : Cursor.DEFAULT);
    }

    // ---------- Zoom ----------

    // Zooms in on a wheel-up and out on a wheel-down, anchored at the cursor.
    private void onScroll(ScrollEvent evt) {
        double factor = evt.getDeltaY() >= 0 ? ZOOM_STEP : 1 / ZOOM_STEP;
        zoomAt(evt.getX(), evt.getY(), factor);
        evt.consume();  // don't let the surrounding ScrollPane also scroll
    }

    // Zooms in toward the center of the canvas (toolbar "Zoom +").
    public void zoomIn()  { zoomAt(WIDTH / 2.0, HEIGHT / 2.0, ZOOM_STEP); }

    // Zooms out away from the center of the canvas (toolbar "Zoom -").
    public void zoomOut() { zoomAt(WIDTH / 2.0, HEIGHT / 2.0, 1 / ZOOM_STEP); }

    // Resets the view to 100% with no pan (toolbar "Reset view").
    public void resetView() {
        zoom = 1.0;
        panX = 0;
        panY = 0;
        draw();
    }

    // Scales by factor while keeping the world point under (sx, sy) fixed on screen.
    private void zoomAt(double sx, double sy, double factor) {
        double newZoom = clamp(zoom * factor, MIN_ZOOM, MAX_ZOOM);
        if (newZoom == zoom) return;
        // World point under the cursor must stay under the cursor after scaling.
        double wx = (sx - panX) / zoom;
        double wy = (sy - panY) / zoom;
        panX = sx - wx * newZoom;
        panY = sy - wy * newZoom;
        zoom = newZoom;
        draw();
    }

    // Converts a screen x to a world x.
    private double toWorldX(double screenX) { return (screenX - panX) / zoom; }

    // Converts a screen y to a world y.
    private double toWorldY(double screenY) { return (screenY - panY) / zoom; }

    // Clamps v into the range [lo, hi].
    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // Returns the nearest node within HIT_RADIUS of (x, y), or null.
    private Node hitTest(double x, double y) {
        Node best = null;
        double bestDist = HIT_RADIUS;
        for (Node n : graph.allNodes()) {
            double d = Math.hypot(n.x - x, n.y - y);
            if (d <= bestDist) {
                bestDist = d;
                best = n;
            }
        }
        return best;
    }

    // Adds a node of the current type at (x, y), unless a node is already there.
    private void handleAdd(double x, double y, Node existing) {
        if (existing != null) {
            bridge.status("There is already a node here. Switch to Connect to link it.", false);
            return;
        }
        String label = switch (addType) {
            case ROOM -> promptRoomLabel();
            case STAIR -> "Stair";
            case ELEVATOR -> "Elevator";
            case EXIT -> "Exit";
            case JUNCTION -> "";
        };
        // A room needs a name to be searchable; cancelling or leaving it blank cancels the add.
        if (addType == NodeType.ROOM && label.isEmpty()) {
            bridge.status("Add cancelled — a room needs a label.", false);
            return;
        }
        graph.addNode(addType, x, y, label);
        bridge.status("Added a " + addType.name().toLowerCase() + ".", false);
        bridge.graphChanged();
        draw();
    }

    // Prompts for a room label and returns it (empty string if cancelled).
    private String promptRoomLabel() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Add room");
        dialog.setHeaderText(null);
        dialog.setContentText("Room label (e.g. 1-201):");
        Optional<String> result = dialog.showAndWait();
        return result.map(String::trim).orElse("");
    }

    // Handles a click in Connect mode: selects one node, then links it to the next.
    private void handleConnect(Node node) {
        if (node == null) {
            bridge.status("Click directly on a node to connect it.", false);
            return;
        }
        selection.add(node.id);
        if (selection.size() == 2) {
            boolean ok = graph.addEdge(selection.get(0), selection.get(1));
            bridge.status(ok ? "Connected the two nodes."
                             : "Those nodes are already connected (or it was a self-loop).", !ok);
            selection.clear();
            bridge.graphChanged();
        } else {
            bridge.status("Now click the node to connect to.", false);
        }
        draw();
    }

    // Handles a click in Delete mode: removes the clicked node after confirmation.
    private void handleDelete(Node node) {
        if (node == null) {
            bridge.status("Click directly on a node to delete it.", false);
            return;
        }
        confirmAndDelete(node);
    }

    // Confirms with the user, then removes the node and any route that ran through it.
    private void confirmAndDelete(Node node) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete " + node.displayName() + " and its connections?",
                ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(null);
        Optional<ButtonType> choice = alert.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.OK) return;

        int removedId = node.id;
        String label = node.displayName();
        graph.removeNode(removedId);
        selection.remove(Integer.valueOf(removedId));

        // Clear the route if it ran through the deleted node.
        if (routePath != null && routePath.stream().anyMatch(n -> n.id == removedId)) {
            routePath = null;
            bridge.clearRouteInfo();
        }
        bridge.status("Deleted " + label + ".", false);
        bridge.graphChanged();
        draw();
    }

    // Handles a click in Route mode: picks a start, then a destination, then runs the route.
    private void handleRouteClick(Node node) {
        if (node == null) {
            bridge.status("Click directly on a node to route from it.", false);
            return;
        }
        selection.add(node.id);
        if (selection.size() == 2) {
            runRoute(selection.get(0), selection.get(1));
        } else {
            routePath = null;
            bridge.status("Start: " + node.displayName() + ". Now click your destination.", false);
            draw();
        }
    }

    // Runs Dijkstra by node id (used by both clicking and the From/To search).
    public void runRoute(int srcId, int dstId) {
        Dijkstra.Result result = Dijkstra.shortestPath(graph, srcId, dstId);
        if (result == null) {
            routePath = null;
            selection.clear();
            bridge.status("No route between those two points. Add connecting edges and try again.", true);
            bridge.clearRouteInfo();
            draw();
            return;
        }
        routePath = result.path;
        selection.clear();
        selection.add(srcId);
        selection.add(dstId);

        int feet = Config.feetRound(result.feet);
        String walkTime = Config.formatTime(result.feet / Config.WALK_FEET_PER_SEC);
        bridge.showRoute(feet, walkTime, Directions.build(result.path));
        bridge.status("Route found: " + result.path.size() + " stops.", false);
        draw();
    }

    // ---------- Rendering ----------

    // Redraws everything: backdrop, floor plan, edges, route, and nodes, under the zoom/pan view.
    public void draw() {
        // Backdrop fills the whole canvas in screen space so areas outside the (possibly
        // zoomed-out) plan look intentional rather than transparent.
        gc.clearRect(0, 0, WIDTH, HEIGHT);
        gc.setFill(Color.web("#cfd6df"));
        gc.fillRect(0, 0, WIDTH, HEIGHT);

        // Everything below is drawn in world space under the zoom/pan transform.
        gc.save();
        gc.translate(panX, panY);
        gc.scale(zoom, zoom);

        if (background != null) {
            gc.drawImage(background, 0, 0, WIDTH, HEIGHT);
        } else {
            drawPlaceholderGrid();
        }
        drawEdges();
        drawRoute();
        drawNodes();

        gc.restore();
    }

    // Draws the placeholder grid shown when no floor plan is loaded.
    private void drawPlaceholderGrid() {
        gc.setFill(Color.web("#fbf8f1"));
        gc.fillRect(0, 0, WIDTH, HEIGHT);
        gc.setStroke(Color.web("#e7e0d2"));
        gc.setLineWidth(1);
        for (int x = 0; x <= WIDTH; x += 40) gc.strokeLine(x, 0, x, HEIGHT);
        for (int y = 0; y <= HEIGHT; y += 40) gc.strokeLine(0, y, WIDTH, y);
        gc.setFill(Color.web("#9aa3b0"));
        gc.setFont(Font.font(15));
        gc.fillText("No floor plan loaded — using a placeholder grid. "
                + "Click “Upload floor plan” to add one.", 20, 24);
    }

    // Draws every edge as a line between its two nodes.
    private void drawEdges() {
        gc.setStroke(Color.web("#b9c0cc"));
        gc.setLineWidth(2);
        for (int[] e : graph.undirectedEdges()) {
            Node a = graph.nodeById(e[0]);
            Node b = graph.nodeById(e[1]);
            if (a == null || b == null) continue;
            gc.strokeLine(a.x, a.y, b.x, b.y);
        }
    }

    // Draws the highlighted route as a thick line through its nodes.
    private void drawRoute() {
        if (routePath == null || routePath.size() < 2) return;
        gc.setStroke(ROUTE_COLOR);
        gc.setLineWidth(6);
        gc.beginPath();
        gc.moveTo(routePath.get(0).x, routePath.get(0).y);
        for (int i = 1; i < routePath.size(); i++) {
            gc.lineTo(routePath.get(i).x, routePath.get(i).y);
        }
        gc.stroke();
    }

    // Draws every node as a colored dot with a selection ring and label where present.
    private void drawNodes() {
        gc.setFont(Font.font(12));
        for (Node node : graph.allNodes()) {
            // Selection highlight ring.
            if (selection.contains(node.id)) {
                gc.setStroke(ROUTE_COLOR);
                gc.setLineWidth(3);
                gc.strokeOval(node.x - RING_R, node.y - RING_R, RING_R * 2, RING_R * 2);
            }
            // The node dot, colored by type, with a white outline.
            gc.setFill(colorFor(node.type));
            gc.fillOval(node.x - NODE_R, node.y - NODE_R, NODE_R * 2, NODE_R * 2);
            gc.setStroke(Color.WHITE);
            gc.setLineWidth(2);
            gc.strokeOval(node.x - NODE_R, node.y - NODE_R, NODE_R * 2, NODE_R * 2);
            // Label (rooms, stairs, elevators, exits carry one; junctions usually do not).
            if (!node.label.isEmpty()) {
                gc.setFill(Color.web("#1c2733"));
                gc.fillText(node.label, node.x + 10, node.y - 8);
            }
        }
    }

    // Returns the dot color for a node type.
    private Color colorFor(NodeType type) {
        return switch (type) {
            case ROOM -> ROOM_COLOR;
            case JUNCTION -> JUNCTION_COLOR;
            case STAIR -> STAIR_COLOR;
            case ELEVATOR -> ELEVATOR_COLOR;
            case EXIT -> EXIT_COLOR;
        };
    }
}
