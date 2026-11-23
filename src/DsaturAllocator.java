import java.util.Arrays;

/**
 * DSATUR (Degree of Saturation) heuristic.
 *
 * Repeatedly:
 *   1. pick the unallocated cell with the highest saturation, i.e. the most
 *      distinct frequencies already used by its conflicting neighbours
 *      (ties: most neighbours, then input order);
 *   2. give it the lowest-interference frequency against its already-allocated
 *      neighbours (zero cost if a conflict-free frequency exists).
 */
public final class DsaturAllocator implements FrequencyAllocator {

    @Override
    public String name() {
        return "DSATUR";
    }

    @Override
    public Allocation allocate(ConflictGraph g, int k) {
        int n = g.size();
        int[] colour = new int[n];
        Arrays.fill(colour, -1);

        int[][] neighbourCount = new int[n][k]; // neighbourCount[i][f] = neighbours of i using f
        int[] saturation = new int[n];          // distinct frequencies around i
        int[] usage = new int[k];               // cells per frequency overall

        for (int step = 0; step < n; step++) {
            int pick = -1;
            for (int i = 0; i < n; i++) {
                if (colour[i] != -1) continue;
                if (pick == -1
                        || saturation[i] > saturation[pick]
                        || (saturation[i] == saturation[pick] && g.degree(i) > g.degree(pick))) {
                    pick = i;
                }
            }

            int f = g.cheapestFrequency(pick, colour, usage, k);
            colour[pick] = f;
            usage[f]++;
            for (int j : g.neighbours(pick)) {
                if (neighbourCount[j][f]++ == 0) saturation[j]++;
            }
        }
        return new Allocation(colour, "");
    }
}
