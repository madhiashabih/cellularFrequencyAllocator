import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Frequency allocation using the DSATUR (Degree of Saturation) heuristic.
 *
 * Two cells "conflict" if they are within {@code radius} metres of each other.
 * DSATUR repeatedly:
 *   1. picks the unallocated cell with the highest saturation, i.e. the most
 *      distinct frequencies already used by its conflicting neighbours
 *      (ties: most conflicting neighbours, then input order);
 *   2. gives it the frequency with the lowest interference cost against its
 *      already-allocated neighbours. If a conflict-free frequency exists the
 *      cost is zero; otherwise the least-bad one is chosen. Each same-frequency
 *      neighbour contributes 1/distance, so close neighbours hurt more.
 *      Ties are broken in favour of the least-used frequency.
 */
public final class DsaturAllocator {

    private final List<Cell> cells;
    private final int[] frequencies;
    private final int n;
    private final int[][] neighbours;   // neighbours[i] = indices of cells conflicting with i
    private final double[][] weights;   // weights[i][x] = interference weight to neighbours[i][x]

    public DsaturAllocator(List<Cell> cells, int[] frequencies, double radius) {
        if (frequencies.length == 0) throw new IllegalArgumentException("No frequencies supplied");
        this.cells = cells;
        this.frequencies = frequencies;
        this.n = cells.size();

        List<List<Integer>> nb = new ArrayList<>();
        List<List<Double>> wt = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            nb.add(new ArrayList<>());
            wt.add(new ArrayList<>());
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double d = cells.get(i).distanceTo(cells.get(j));
                if (d <= radius) {
                    double w = 1.0 / Math.max(d, 1.0); // floor at 1 m to avoid divide-by-zero
                    nb.get(i).add(j);
                    wt.get(i).add(w);
                    nb.get(j).add(i);
                    wt.get(j).add(w);
                }
            }
        }
        neighbours = new int[n][];
        weights = new double[n][];
        for (int i = 0; i < n; i++) {
            neighbours[i] = nb.get(i).stream().mapToInt(Integer::intValue).toArray();
            weights[i] = wt.get(i).stream().mapToDouble(Double::doubleValue).toArray();
        }
    }

    /**
     * Default interference radius that adapts to the data: a multiple of the
     * median nearest-neighbour distance. Dense and sparse networks therefore
     * both get a sensible neighbourhood without any hard-coded distance.
     */
    public static double defaultRadius(List<Cell> cells, double factor) {
        int n = cells.size();
        if (n < 2) return 0;
        double[] nearest = new double[n];
        for (int i = 0; i < n; i++) {
            double best = Double.MAX_VALUE;
            for (int j = 0; j < n; j++) {
                if (i != j) best = Math.min(best, cells.get(i).distanceTo(cells.get(j)));
            }
            nearest[i] = best;
        }
        Arrays.sort(nearest);
        double median = (n % 2 == 1) ? nearest[n / 2] : (nearest[n / 2 - 1] + nearest[n / 2]) / 2.0;
        return median * factor;
    }

    /** Runs DSATUR and returns, for each cell (in input order), the index into the frequency array. */
    public int[] allocate() {
        int k = frequencies.length;
        int[] colour = new int[n];
        Arrays.fill(colour, -1);

        int[][] neighbourCount = new int[n][k]; // neighbourCount[i][f] = neighbours of i using frequency f
        int[] saturation = new int[n];          // number of distinct frequencies around i
        int[] usage = new int[k];               // how many cells use each frequency overall

        for (int step = 0; step < n; step++) {
            // 1. Select the most saturated unallocated cell.
            int pick = -1;
            for (int i = 0; i < n; i++) {
                if (colour[i] != -1) continue;
                if (pick == -1
                        || saturation[i] > saturation[pick]
                        || (saturation[i] == saturation[pick]
                            && neighbours[i].length > neighbours[pick].length)) {
                    pick = i;
                }
            }

            // 2. Choose the frequency with the lowest interference cost.
            int bestF = 0;
            double bestCost = Double.MAX_VALUE;
            for (int f = 0; f < k; f++) {
                double cost = 0;
                for (int x = 0; x < neighbours[pick].length; x++) {
                    if (colour[neighbours[pick][x]] == f) cost += weights[pick][x];
                }
                boolean better = cost < bestCost - 1e-12
                        || (Math.abs(cost - bestCost) <= 1e-12 && usage[f] < usage[bestF]);
                if (better) {
                    bestCost = cost;
                    bestF = f;
                }
            }

            // 3. Assign and update neighbours' saturation.
            colour[pick] = bestF;
            usage[bestF]++;
            for (int j : neighbours[pick]) {
                if (neighbourCount[j][bestF]++ == 0) saturation[j]++;
            }
        }
        return colour;
    }

    /** Number of conflicting pairs (within radius) that ended up on the same frequency. */
    public int countConflicts(int[] colour) {
        int conflicts = 0;
        for (int i = 0; i < n; i++) {
            for (int j : neighbours[i]) {
                if (j > i && colour[i] == colour[j]) conflicts++;
            }
        }
        return conflicts;
    }

    /** Total number of conflicting pairs (edges in the conflict graph). */
    public int edgeCount() {
        int sum = 0;
        for (int[] nb : neighbours) sum += nb.length;
        return sum / 2;
    }

    /** Cell ID -> frequency, in input order. */
    public Map<String, Integer> toFrequencyMap(int[] colour) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) out.put(cells.get(i).id, frequencies[colour[i]]);
        return out;
    }
}
