package beacon.io;

import beacon.model.Graph;
import beacon.model.NodeType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

// Reads a Graph from the plain-text data format. Comment lines (starting with #) and blank lines
// are ignored; an "N,id,type,x,y,label" line is a node (the label may be empty or contain commas)
// and an "E,fromId,toId" line is an undirected edge. Parsing problems are wrapped in a
// GraphFormatException carrying the offending line, so the UI can show a friendly message instead
// of a stack trace.
public final class GraphLoader {

    private GraphLoader() { }

    // Thrown when the data file is malformed. Carries a human-readable reason.
    public static class GraphFormatException extends Exception {
        public GraphFormatException(String message) {
            super(message);
        }
    }

    // Loads from a file on disk (Export/Import and "Reset").
    public static Graph loadFromFile(Path path) throws IOException, GraphFormatException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    // Loads from a classpath resource (the bundled sample map).
    public static Graph loadFromResource(String resourceName) throws IOException, GraphFormatException {
        InputStream in = GraphLoader.class.getResourceAsStream(resourceName);
        if (in == null) {
            throw new IOException("Bundled map resource not found: " + resourceName);
        }
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    // Core parser shared by both load paths. Two passes: nodes first, then edges.
    public static Graph parse(Reader source) throws IOException, GraphFormatException {
        Graph graph = new Graph();
        // Buffer edges so every node exists before we connect them, regardless of line order.
        java.util.List<int[]> edgeLines = new java.util.ArrayList<>();

        try (BufferedReader reader = new BufferedReader(source)) {
            String raw;
            int lineNo = 0;
            while ((raw = reader.readLine()) != null) {
                lineNo++;
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                if (line.startsWith("N,")) {
                    parseNode(graph, line, lineNo);
                } else if (line.startsWith("E,")) {
                    edgeLines.add(parseEdge(line, lineNo));
                } else {
                    throw new GraphFormatException(
                        "Line " + lineNo + ": expected an N (node) or E (edge) line, got: " + raw);
                }
            }
        }

        for (int[] e : edgeLines) {
            // Catch edges that point at a node id no N line ever defined (a typo in the file),
            // instead of silently dropping them. e[2] is the line the edge came from.
            if (!graph.hasNode(e[0]) || !graph.hasNode(e[1])) {
                int missing = graph.hasNode(e[0]) ? e[1] : e[0];
                throw new GraphFormatException(
                    "Line " + e[2] + ": edge uses node id " + missing + ", which no node defines.");
            }
            graph.addEdge(e[0], e[1]);
        }
        return graph;
    }

    // Parses one N line and adds the node to the graph.
    private static void parseNode(Graph graph, String line, int lineNo) throws GraphFormatException {
        // Limit 6 so a label containing commas survives intact in the last field.
        String[] f = line.split(",", 6);
        if (f.length < 5) {
            throw new GraphFormatException("Line " + lineNo + ": a node needs id,type,x,y[,label]: " + line);
        }
        try {
            int id = Integer.parseInt(f[1].trim());
            if (graph.hasNode(id)) {
                throw new GraphFormatException("Line " + lineNo + ": duplicate node id " + id + ".");
            }
            NodeType type = parseType(f[2].trim(), lineNo);
            double x = Double.parseDouble(f[3].trim());
            double y = Double.parseDouble(f[4].trim());
            String label = (f.length == 6) ? f[5].trim() : "";
            graph.addExistingNode(id, type, x, y, label);
        } catch (NumberFormatException ex) {
            throw new GraphFormatException("Line " + lineNo + ": id/x/y must be numbers: " + line);
        }
    }

    // Parses one E line into a {fromId, toId, lineNo} triple (the line number rides along so a
    // dangling-edge error in the second pass can name the offending line).
    private static int[] parseEdge(String line, int lineNo) throws GraphFormatException {
        String[] f = line.split(",");
        if (f.length < 3) {
            throw new GraphFormatException("Line " + lineNo + ": an edge needs fromId,toId: " + line);
        }
        try {
            return new int[]{ Integer.parseInt(f[1].trim()), Integer.parseInt(f[2].trim()), lineNo };
        } catch (NumberFormatException ex) {
            throw new GraphFormatException("Line " + lineNo + ": edge endpoints must be numbers: " + line);
        }
    }

    // Parses a type name into a NodeType, case-insensitively.
    private static NodeType parseType(String name, int lineNo) throws GraphFormatException {
        try {
            return NodeType.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new GraphFormatException("Line " + lineNo + ": unknown node type \"" + name + "\".");
        }
    }
}
