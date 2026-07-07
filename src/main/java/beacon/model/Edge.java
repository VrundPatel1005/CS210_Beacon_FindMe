package beacon.model;

// One entry in a node's adjacency list: a neighbor id and the walking weight (in feet) to reach it.
// The graph is undirected, so each connection produces two Edge entries, one in each node's list.
public class Edge {
    public final int toId;          // id of the neighbor this edge points to
    public final double weightFeet; // walking distance to that neighbor, in feet

    // Constructs an edge to the given neighbor with the given weight.
    public Edge(int toId, double weightFeet) {
        this.toId = toId;
        this.weightFeet = weightFeet;
    }
}
