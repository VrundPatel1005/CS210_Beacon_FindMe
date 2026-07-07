# Beacon FindMe

An indoor wayfinding desktop app for UMass Boston's University Hall (Level 1). Pick a start room and a destination, and Beacon FindMe finds the shortest walking route, draws it over the floor plan, and gives step by step directions with distance in feet and an estimated walk time.

Built in Java with JavaFX. The graph, Dijkstra's shortest path, and the binary min heap priority queue are all written by hand.

## Features

- Shortest path routing between any two rooms using Dijkstra's algorithm.
- Turn by turn directions with graded turns (bear, turn, turn sharply, U turn) and merged straight runs.
- Distance in feet and an estimated walk time, calibrated from the floor plan scale bar.
- Route by clicking two rooms, or by typing room numbers.
- Map editor: add, connect, delete, and drag points.
- Zoom and pan over the floor plan.
- Save and load maps as plain text files, with clear error messages for bad data.

## Getting started

Requires JDK 21. From the project folder:

```bash
mvn javafx:run
```

Maven downloads JavaFX on the first run. A bundled University Hall map loads automatically.

## How to use

- Route: click a start room, then a destination. Or type room numbers in the From and To boxes and press Find route.
- Add node: choose a type, then click empty space.
- Connect: click one node, then another.
- Delete: click a node, or right click any node.
- Drag any node to move it. Drag empty space to pan. Scroll to zoom.
- Export map and Import map save or load a map file.

## Tech stack

- Java 21
- JavaFX for the GUI (the only third party dependency)
- Maven for the build

## How it works

| Concept | Where in the code |
| --- | --- |
| Undirected weighted graph (adjacency list) | [model/Graph.java](src/main/java/beacon/model/Graph.java) |
| Dijkstra's shortest path | [algo/Dijkstra.java](src/main/java/beacon/algo/Dijkstra.java) |
| Binary min heap priority queue (hand written) | [algo/MinHeap.java](src/main/java/beacon/algo/MinHeap.java) |
| Room name lookup (hash map) | [model/Graph.java](src/main/java/beacon/model/Graph.java) |
| Turn by turn directions | [algo/Directions.java](src/main/java/beacon/algo/Directions.java) |
| Pixels to feet and walk time | [model/Config.java](src/main/java/beacon/model/Config.java) |
| Canvas drawing, mouse, zoom, pan | [ui/MapView.java](src/main/java/beacon/ui/MapView.java) |
| Window, toolbar, search, panels | [ui/App.java](src/main/java/beacon/ui/App.java) |
| Text map loader and saver | [io/GraphLoader.java](src/main/java/beacon/io/GraphLoader.java), [io/GraphSaver.java](src/main/java/beacon/io/GraphSaver.java) |

## Project structure

```
src/main/java/beacon/
  Main.java            entry point
  model/               Graph, Node, Edge, NodeType, Config
  algo/                Dijkstra, MinHeap, Directions
  io/                  GraphLoader, GraphSaver
  ui/                  App, MapView
src/main/resources/    bundled map data
tools/                 ConvertMap (standalone web-map converter)
```

## Map file format

Plain text. Lines starting with # are comments.

```
N,id,type,x,y,label     a node; type is ROOM, JUNCTION, STAIR, ELEVATOR, or EXIT
E,fromId,toId           an undirected edge
```

## Author

Vrund Patel
