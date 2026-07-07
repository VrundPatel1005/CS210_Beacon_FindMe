package beacon.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The building modeled as an undirected, weighted graph, stored using an adjacency list.
// nodes maps id to Node (a LinkedHashMap to keep a stable draw/save order), adjacency maps id to
// its list of Edges (the structure Dijkstra walks over), and labelToId is the hash/symbol table
// mapping a lowercased room label to a node id, which powers the typed From/To room search.
public class Graph {

    private final Map<Integer, Node> nodes = new LinkedHashMap<>();     // id -> node
    private final Map<Integer, List<Edge>> adjacency = new HashMap<>(); // id -> its edges
    private final Map<String, Integer> labelToId = new HashMap<>();     // symbol table: label -> id
    private int nextId = 0;                                             // next free node id

    // Adds a brand-new node, assigning it the next free id.
    public Node addNode(NodeType type, double x, double y, String label) {
        int id = nextId++;
        return insert(id, type, x, y, label);
    }

    // Adds a node that already has an id (used by the file loader). Keeps nextId ahead of every id
    // so future additions never collide.
    public Node addExistingNode(int id, NodeType type, double x, double y, String label) {
        Node node = insert(id, type, x, y, label);
        if (id >= nextId) nextId = id + 1;
        return node;
    }

    // Inserts a node into the node map, adjacency map, and symbol table.
    private Node insert(int id, NodeType type, double x, double y, String label) {
        Node node = new Node(id, type, x, y, label);
        nodes.put(id, node);
        adjacency.put(id, new ArrayList<>());
        if (!node.label.isEmpty()) {
            labelToId.put(node.label.toLowerCase(), id);
        }
        return node;
    }

    // Adds an undirected edge between two nodes, weighted by the straight-line distance in feet.
    // Self-loops and duplicates are ignored. Returns true if a new edge was created.
    public boolean addEdge(int a, int b) {
        if (a == b) return false;
        Node na = nodes.get(a);
        Node nb = nodes.get(b);
        if (na == null || nb == null) return false;
        if (areConnected(a, b)) return false;

        double weightFeet = na.distanceTo(nb) * Config.FEET_PER_PIXEL;
        adjacency.get(a).add(new Edge(b, weightFeet)); // store both directions:
        adjacency.get(b).add(new Edge(a, weightFeet)); // the graph is undirected
        return true;
    }

    // Returns true if an edge already runs from a to b.
    private boolean areConnected(int a, int b) {
        for (Edge e : adjacency.get(a)) {
            if (e.toId == b) return true;
        }
        return false;
    }

    // Removes a node and every edge touching it, keeping the symbol table in sync.
    public boolean removeNode(int id) {
        Node node = nodes.remove(id);
        if (node == null) return false;
        if (!node.label.isEmpty()) labelToId.remove(node.label.toLowerCase());
        adjacency.remove(id);
        // Drop any edge that pointed back at the removed node.
        for (List<Edge> list : adjacency.values()) {
            list.removeIf(e -> e.toId == id);
        }
        return true;
    }

    // Returns the node with the given id, or null if there is none.
    public Node nodeById(int id) {
        return nodes.get(id);
    }

    // Returns true if a node with the given id exists.
    public boolean hasNode(int id) {
        return nodes.containsKey(id);
    }

    // Returns all nodes, in insertion order.
    public List<Node> allNodes() {
        return new ArrayList<>(nodes.values());
    }

    // Returns the adjacency list Dijkstra walks over.
    public Map<Integer, List<Edge>> buildAdjacency() {
        return adjacency;
    }

    // Looks up a node id from a room label using the symbol table; returns null if unknown.
    public Integer idForLabel(String label) {
        if (label == null) return null;
        return labelToId.get(label.trim().toLowerCase());
    }

    // Returns each connection once, as {fromId, toId} with from < to. Used for saving so a single
    // undirected edge is written exactly once.
    public List<int[]> undirectedEdges() {
        List<int[]> pairs = new ArrayList<>();
        for (Map.Entry<Integer, List<Edge>> entry : adjacency.entrySet()) {
            int from = entry.getKey();
            for (Edge e : entry.getValue()) {
                if (from < e.toId) pairs.add(new int[]{from, e.toId});
            }
        }
        return pairs;
    }
}
