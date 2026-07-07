package beacon.io;

import beacon.model.Graph;
import beacon.model.Node;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

// Writes a Graph back out in the same plain-text format GraphLoader reads. Nodes first, then edges.
public final class GraphSaver {

    private GraphSaver() { }

    // Saves the graph to the given file, writing a header, then all nodes, then all edges.
    public static void saveToFile(Graph graph, Path path) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            w.write("# Beacon FindMe map data");
            w.newLine();
            w.write("# N,id,type,x,y,label");
            w.newLine();
            w.write("# E,fromId,toId");
            w.newLine();

            for (Node n : graph.allNodes()) {
                // Round coordinates to whole pixels to keep the file tidy.
                w.write("N," + n.id + "," + n.type.name() + ","
                        + Math.round(n.x) + "," + Math.round(n.y) + "," + n.label);
                w.newLine();
            }
            for (int[] e : graph.undirectedEdges()) {
                w.write("E," + e[0] + "," + e[1]);
                w.newLine();
            }
        }
    }
}
