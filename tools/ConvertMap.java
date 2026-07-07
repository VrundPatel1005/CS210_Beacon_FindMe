import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One-off converter: turns the web app's {@code beacon_map.json} into the
 * Beacon FindMe text data format ({@code beacon-findme-map.txt}).
 *
 * <p>Standalone, no libraries. The JSON we expect is small and flat:
 * <pre>
 *   { "graph": { "nodes": [ {id,type,x,y,label}, ... ],
 *                "edges": [ {a,b}, ... ] },
 *     "nextId": n }
 * </pre>
 * Because node and edge objects never nest, a tiny regex scan is enough: we
 * grab every {@code { ... }} object, then decide if it is a node (has x/y) or
 * an edge (has a/b). No real JSON parser required.
 *
 * <p>Run from the project root:
 * <pre>
 *   javac tools/ConvertMap.java
 *   java -cp tools ConvertMap beacon_map.json src/main/resources/beacon-findme-map.txt
 * </pre>
 * Both arguments are optional (defaults shown above).
 */
public class ConvertMap {

    // One flat JSON object: no nested braces inside, so [^{}]* is safe.
    private static final Pattern OBJECT = Pattern.compile("\\{[^{}]*\\}");

    public static void main(String[] args) {
        String inPath = args.length > 0 ? args[0] : "beacon_map.json";
        String outPath = args.length > 1 ? args[1] : "src/main/resources/beacon-findme-map.txt";

        String json;
        try {
            json = Files.readString(Path.of(inPath), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.err.println("Could not read input file \"" + inPath + "\": " + ex.getMessage());
            System.err.println("Pass the path to your beacon_map.json as the first argument.");
            return;
        }

        List<String> nodeLines = new ArrayList<>();
        List<String> edgeLines = new ArrayList<>();

        Matcher m = OBJECT.matcher(json);
        while (m.find()) {
            String obj = m.group();
            if (has(obj, "x") && has(obj, "y") && has(obj, "id")) {
                String id = num(obj, "id");
                String type = str(obj, "type", "junction").toUpperCase();
                long x = Math.round(Double.parseDouble(num(obj, "x")));
                long y = Math.round(Double.parseDouble(num(obj, "y")));
                String label = str(obj, "label", "");
                nodeLines.add("N," + id + "," + type + "," + x + "," + y + "," + label);
            } else if (has(obj, "a") && has(obj, "b")) {
                edgeLines.add("E," + num(obj, "a") + "," + num(obj, "b"));
            }
        }

        if (nodeLines.isEmpty()) {
            System.err.println("No nodes found in " + inPath + " — is it the right file?");
            return;
        }

        StringBuilder out = new StringBuilder();
        out.append("# Converted from ").append(inPath).append(" by tools/ConvertMap.java\n");
        out.append("# N,id,type,x,y,label   E,fromId,toId\n");
        for (String line : nodeLines) out.append(line).append('\n');
        for (String line : edgeLines) out.append(line).append('\n');

        try {
            Files.writeString(Path.of(outPath), out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.err.println("Could not write \"" + outPath + "\": " + ex.getMessage());
            return;
        }
        System.out.println("Wrote " + nodeLines.size() + " nodes and "
                + edgeLines.size() + " edges to " + outPath);
    }

    private static boolean has(String obj, String key) {
        return Pattern.compile("\"" + key + "\"\\s*:").matcher(obj).find();
    }

    /** Read a numeric field (returned as text so ints stay int-like). */
    private static String num(String obj, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(obj);
        return m.find() ? m.group(1) : "0";
    }

    /** Read a string field, or fall back to a default if it is missing. */
    private static String str(String obj, String key, String fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(obj);
        return m.find() ? m.group(1) : fallback;
    }
}
