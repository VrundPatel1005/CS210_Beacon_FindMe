package beacon.model;

// The kinds of places a node can represent on the map. Stored uppercase in the data file (e.g.
// "ROOM"). STAIR and ELEVATOR are vertical connectors, and each produces a "take ..." direction.
public enum NodeType {
    ROOM,     // a labeled room you can start at or route to
    JUNCTION, // an unlabeled hallway/corridor point
    STAIR,    // a stairwell (vertical connector)
    ELEVATOR, // an elevator (vertical connector)
    EXIT      // a building exit
}
