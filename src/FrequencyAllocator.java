/** A strategy for assigning one of k frequencies to every cell in a conflict graph. */
public interface FrequencyAllocator {
    String name();

    Allocation allocate(ConflictGraph graph, int frequencyCount);
}
