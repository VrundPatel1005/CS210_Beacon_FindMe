package beacon.model;

// One place in the building: a room, hallway junction, stairwell, elevator, or exit. Coordinates
// are in the canvas's internal pixel space, and the weight of an edge is derived from the
// straight-line distance between its two nodes.
public class Node {
    public final int id;  // unique node id
    public NodeType type; // what kind of place this is
    public double x;      // x position in canvas pixels
    public double y;      // y position in canvas pixels
    public String label;  // room name, or "" for an unlabeled junction

    // Constructs a node with the given id, type, position, and label.
    public Node(int id, NodeType type, double x, double y, String label) {
        this.id = id;
        this.type = type;
        this.x = x;
        this.y = y;
        this.label = (label == null) ? "" : label;
    }

    // Returns the straight-line pixel distance from this node to the other.
    public double distanceTo(Node other) {
        return Math.hypot(this.x - other.x, this.y - other.y);
    }

    // Returns the label if present, and a generic "node id" fallback otherwise.
    public String displayName() {
        if (label != null && !label.isEmpty()) return label;
        return "node " + id;
    }
}
