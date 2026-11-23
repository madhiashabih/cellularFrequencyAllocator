import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Conflict graph: one node per cell, and an edge between two cells that are
 * within {@code radius} metres of each other (using Easting/Northing).
 * Each edge carries an interference weight of 1/distance, so closer cells
 * count as worse conflicts. Shared by every allocation algorithm.
 */
public final class ConflictGraph {

    private final List<Cell> cells;
    private final int[][] neighbours;   // neighbours[i] = cells conflicting with i
    private final double[][] weights;   // weights[i][x] = interference weight of edge i -> neighbours[i][x]

    public ConflictGraph(List<Cell> cells, double radius) {
        this.cells = cells;
        int n = cells.size();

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
     * median nearest-neighbour distance.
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

    public int size() { return cells.size(); }

    public Cell cell(int i) { return cells.get(i); }

    public int[] neighbours(int i) { return neighbours[i]; }

    public double[] weights(int i) { return weights[i]; }

    public int degree(int i) { return neighbours[i].length; }

    /** Number of edges (pairs of cells close enough to interfere). */
    public int edgeCount() {
        int sum = 0;
        for (int[] nb : neighbours) sum += nb.length;
        return sum / 2;
    }

    /** Number of edges whose two cells ended up on the same frequency. */
    public int countConflicts(int[] colour) {
        int conflicts = 0;
        for (int i = 0; i < size(); i++) {
            for (int j : neighbours[i]) {
                if (j > i && colour[i] == colour[j]) conflicts++;
            }
        }
        return conflicts;
    }

    /** Total interference: sum of edge weights over same-frequency edges. Lower is better. */
    public double interference(int[] colour) {
        double total = 0;
        for (int i = 0; i < size(); i++) {
            for (int x = 0; x < neighbours[i].length; x++) {
                int j = neighbours[i][x];
                if (j > i && colour[i] == colour[j]) total += weights[i][x];
            }
        }
        return total;
    }

    /**
     * The frequency (0..k-1) with the lowest interference cost for {@code node},
     * considering only neighbours that already have a frequency (colour >= 0).
     * Ties go to the least-used frequency, which spreads usage evenly.
     */
    public int cheapestFrequency(int node, int[] colour, int[] usage, int k) {
        int bestF = 0;
        double bestCost = Double.MAX_VALUE;
        for (int f = 0; f < k; f++) {
            double cost = 0;
            for (int x = 0; x < neighbours[node].length; x++) {
                if (colour[neighbours[node][x]] == f) cost += weights[node][x];
            }
            boolean better = cost < bestCost - 1e-12
                    || (Math.abs(cost - bestCost) <= 1e-12 && usage[f] < usage[bestF]);
            if (better) {
                bestCost = cost;
                bestF = f;
            }
        }
        return bestF;
    }
}
