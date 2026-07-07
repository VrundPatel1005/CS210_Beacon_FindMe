package beacon.algo;

import java.util.ArrayList;
import java.util.List;

// A real binary min-heap used as Dijkstra's priority queue. We implement it by hand (rather than
// reaching for java.util.PriorityQueue, the standard-library equivalent) so the data structure is
// on display. Each entry stores a value (a node id) and its priority (the tentative distance), and
// pop() always returns the value with the smallest priority. For the entry at index i in the
// backing array, parent = (i - 1) / 2 and children = 2*i + 1 and 2*i + 2; siftUp restores order
// after a push, and siftDown after a pop.
public class MinHeap {

    // One heap entry: a value and the priority it is ordered by.
    private static final class Entry {
        final int value;
        final double priority;
        Entry(int value, double priority) {
            this.value = value;
            this.priority = priority;
        }
    }

    private final List<Entry> heap = new ArrayList<>(); // entries in heap order

    // Returns the number of entries in the heap.
    public int size() {
        return heap.size();
    }

    // Returns true if the heap is empty.
    public boolean isEmpty() {
        return heap.isEmpty();
    }

    // Inserts a value with a priority, then bubbles it up into place.
    public void push(int value, double priority) {
        heap.add(new Entry(value, priority));
        siftUp(heap.size() - 1);
    }

    // Removes and returns the value with the lowest priority.
    public int pop() {
        if (heap.isEmpty()) {
            throw new IllegalStateException("pop() on an empty heap");
        }
        Entry top = heap.get(0);
        Entry last = heap.remove(heap.size() - 1);
        if (!heap.isEmpty()) {
            heap.set(0, last);   // move the last entry to the root...
            siftDown(0);         // ...then push it down to its place
        }
        return top.value;
    }

    // Bubbles the entry at i up while it is smaller than its parent.
    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heap.get(i).priority >= heap.get(parent).priority) break;
            swap(i, parent);
            i = parent;
        }
    }

    // Pushes the entry at i down while a child is smaller.
    private void siftDown(int i) {
        int n = heap.size();
        while (true) {
            int left = 2 * i + 1;
            int right = 2 * i + 2;
            int smallest = i;
            if (left < n && heap.get(left).priority < heap.get(smallest).priority) smallest = left;
            if (right < n && heap.get(right).priority < heap.get(smallest).priority) smallest = right;
            if (smallest == i) break;
            swap(i, smallest);
            i = smallest;
        }
    }

    // Swaps the entries at indices i and j.
    private void swap(int i, int j) {
        Entry tmp = heap.get(i);
        heap.set(i, heap.get(j));
        heap.set(j, tmp);
    }
}
