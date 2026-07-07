package beacon.algo;

import beacon.model.Edge;
import beacon.model.Graph;
import beacon.model.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Dijkstra's shortest-path algorithm over the graph's adjacency list, using MinHeap as the
// frontier (priority queue).
public final class Dijkstra {

    private Dijkstra() { }

    // The outcome of a search: the node path and its total length in feet.
    public static final class Result {
        public final List<Node> path; // nodes from source to destination
        public final double feet;      // total route length in feet
        public Result(List<Node> path, double feet) {
            this.path = path;
            this.feet = feet;
        }
    }

    // Finds the shortest walking route from srcId to dstId. Returns a Result, or null if the
    // destination is unreachable.
    public static Result shortestPath(Graph graph, int srcId, int dstId) {
        if (!graph.hasNode(srcId) || !graph.hasNode(dstId)) return null;

        Map<Integer, List<Edge>> adj = graph.buildAdjacency();
        Map<Integer, Double> dist = new HashMap<>();   // id -> best known distance (feet)
        Map<Integer, Integer> prev = new HashMap<>();  // id -> previous id on the best path
        Set<Integer> done = new HashSet<>();           // ids whose distance is final

        for (Integer id : adj.keySet()) dist.put(id, Double.POSITIVE_INFINITY);
        dist.put(srcId, 0.0);

        MinHeap frontier = new MinHeap();
        frontier.push(srcId, 0.0);

        while (!frontier.isEmpty()) {
            int u = frontier.pop();
            if (done.contains(u)) continue;   // skip stale heap entries
            done.add(u);
            if (u == dstId) break;            // reached the goal early

            for (Edge edge : adj.get(u)) {
                double alt = dist.get(u) + edge.weightFeet;
                if (alt < dist.get(edge.toId)) {
                    dist.put(edge.toId, alt);
                    prev.put(edge.toId, u);
                    frontier.push(edge.toId, alt); // lazy decrease-key: push a fresh entry
                }
            }
        }

        if (!done.contains(dstId)) return null; // no route

        // Reconstruct the path by walking prev from destination back to source.
        List<Node> path = new ArrayList<>();
        Integer cur = dstId;
        while (cur != null) {
            path.add(graph.nodeById(cur));
            if (cur == srcId) break;
            cur = prev.get(cur);
        }
        Collections.reverse(path);
        return new Result(path, dist.get(dstId));
    }
}
