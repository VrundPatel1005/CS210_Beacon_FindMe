package beacon.algo;

import beacon.model.Config;
import beacon.model.Node;
import beacon.model.NodeType;

import java.util.ArrayList;
import java.util.List;

// Turns a node path into plain-language, turn-by-turn directions. Distance is accumulated across
// straight segments and emitted as its own "Continue straight for N ft" step, so a long straight
// run (even one that passes through several intersections) collapses to a single line instead of a
// stream of tiny steps. Maneuvers are graded by angle: a gentle bend reads as "bear", a real corner
// as "turn", a hard corner as "turn sharply", and a reversal as "make a U-turn".
public final class Directions {

    private Directions() { }

    private static final double MIN_MEANINGFUL_FEET = 3.0; // below this, a straight run gets no line

    // Angle bands (degrees of heading change) that separate the maneuvers.
    private static final double STRAIGHT_MAX = 20;   // < this: dead ahead
    private static final double SLIGHT_MAX   = 45;   // < this: a gentle bend
    private static final double TURN_MAX     = 135;  // < this: a normal corner
    private static final double SHARP_MAX    = 160;  // < this: a hard corner; beyond: a U-turn

    // Builds the step list for a route. Returns an empty list for an empty path.
    public static List<String> build(List<Node> path) {
        List<String> steps = new ArrayList<>();
        if (path == null || path.isEmpty()) return steps;

        steps.add("Start at " + labelOr(path.get(0), "your start") + ".");

        // Start == destination: nothing to walk.
        if (path.size() == 1) {
            steps.add("You are already at your destination.");
            return steps;
        }

        double acc = 0;           // feet accumulated since the last emitted line
        boolean movedYet = false; // any distance/maneuver emitted? (picks "Walk" vs "Continue straight")

        for (int i = 1; i < path.size(); i++) {
            Node prev = path.get(i - 1);
            Node node = path.get(i);
            acc += prev.distanceTo(node) * Config.FEET_PER_PIXEL;

            // Final node: fold the last straight run into the arrival line.
            if (i == path.size() - 1) {
                steps.add(arrivalLine(acc, movedYet, labelOr(node, "your destination")));
                break;
            }

            boolean connector = node.type == NodeType.STAIR
                    || node.type == NodeType.ELEVATOR
                    || node.type == NodeType.EXIT;
            String maneuver = classify(prev, node, path.get(i + 1));

            // A plain junction we pass straight through emits nothing; its distance keeps
            // accumulating so the straight run stays a single line.
            if (!connector && maneuver.equals("straight")) {
                continue;
            }

            // Otherwise flush the straight run so far, then the action at this node.
            String walk = walkLine(acc, movedYet);
            if (walk != null) steps.add(walk);
            acc = 0;
            steps.add(connector ? connectorLine(node) : turnLine(maneuver));
            movedYet = true;
        }
        return steps;
    }

    // Returns a distance line, or null when the run is too short to mention.
    private static String walkLine(double accFeet, boolean movedYet) {
        if (accFeet < MIN_MEANINGFUL_FEET) return null;
        String verb = movedYet ? "Continue straight for " : "Walk ";
        return verb + Config.feetRound(accFeet) + " ft.";
    }

    // Returns the combined distance + arrival line, degrading gracefully when there's no distance.
    private static String arrivalLine(double accFeet, boolean movedYet, String label) {
        if (accFeet < MIN_MEANINGFUL_FEET) {
            return "Arrive at " + label + ".";
        }
        String verb = movedYet ? "Continue straight for " : "Walk ";
        return verb + Config.feetRound(accFeet) + " ft and arrive at " + label + ".";
    }

    // Returns the action line for a stairwell, elevator, or exit node.
    private static String connectorLine(Node node) {
        return switch (node.type) {
            case STAIR    -> "Take " + labelOr(node, "the stairs") + ".";
            case ELEVATOR -> "Take " + labelOr(node, "the elevator") + ".";
            case EXIT     -> "Exit through " + labelOr(node, "the exit") + ".";
            default       -> "Continue.";
        };
    }

    // Returns the instruction line for a turn maneuver code.
    private static String turnLine(String maneuver) {
        return switch (maneuver) {
            case "slight-left"  -> "Bear left.";
            case "left"         -> "Turn left.";
            case "sharp-left"   -> "Turn sharply left.";
            case "slight-right" -> "Bear right.";
            case "right"        -> "Turn right.";
            case "sharp-right"  -> "Turn sharply right.";
            case "uturn"        -> "Make a U-turn.";
            default             -> "Continue straight.";
        };
    }

    // Returns the node's label if present, and the fallback otherwise.
    private static String labelOr(Node node, String fallback) {
        return node.label.isEmpty() ? fallback : node.label;
    }

    // Classifies the maneuver at b, arriving from a and heading to c, as one of: straight,
    // slight-left/right, left/right, sharp-left/right, or uturn.
    static String classify(Node a, Node b, Node c) {
        double ax = b.x - a.x;
        double ay = b.y - a.y;
        double bx = c.x - b.x;
        double by = c.y - b.y;

        // Zero-length segment (coincident nodes): no meaningful heading change.
        if ((ax == 0 && ay == 0) || (bx == 0 && by == 0)) return "straight";

        double cross = ax * by - ay * bx;   // sign: left vs right
        double dot   = ax * bx + ay * by;   // sign: forward vs back
        double deg   = Math.toDegrees(Math.atan2(cross, dot));
        double mag   = Math.abs(deg);

        if (mag < STRAIGHT_MAX) return "straight";
        if (mag >= SHARP_MAX)   return "uturn";

        // Screen y grows downward, so a positive cross product means a right turn.
        String side = deg > 0 ? "right" : "left";
        if (mag < SLIGHT_MAX) return "slight-" + side;
        if (mag < TURN_MAX)   return side;
        return "sharp-" + side;
    }
}
