import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Malatya Sequential Independent Set Coloring Algorithm (MSISCA).
 *
 * The graph is split into a sequence of independent sets (sets of cells with
 * no conflicts between them); each set later receives one frequency.
 *
 * To build one independent set from the cells not yet coloured:
 *   - for every remaining candidate v compute the centrality
 *         psi(v) = sum over remaining neighbours u of  degree(v) / degree(u)
 *     where degrees are measured in the remaining candidate subgraph;
 *   - select the candidate with the LOWEST psi, add it to the set, and remove
 *     it and all its neighbours from the candidates;
 *   - repeat until no candidates remain (cells left with no remaining
 *     neighbours have psi = 0, so they are picked and join the set).
 * The set is then removed from the graph and the process repeats on what is left.
 *
 * Why 6 may not be enough: MSISCA uses as many sets as it needs, which can
 * exceed the number of available frequencies. The first k sets get frequencies
 * 0..k-1. Cells in any later sets are then placed one by one on the
 * lowest-interference frequency (the same rule DSATUR uses), so every cell
 * still gets one of the k frequencies.
 */
public final class MsiscaAllocator implements FrequencyAllocator {

    @Override
    public String name() {
        return "MSISCA";
    }

    @Override
    public Allocation allocate(ConflictGraph g, int k) {
        int n = g.size();
        int[] colour = new int[n];
        Arrays.fill(colour, -1);

        List<List<Integer>> sets = new ArrayList<>();
        boolean[] done = new boolean[n]; // already placed in an earlier independent set
        int remaining = n;

        while (remaining > 0) {
            // Candidates for this set: everything not yet placed.
            boolean[] candidate = new boolean[n];
            int[] degree = new int[n]; // degree within the candidate subgraph
            for (int i = 0; i < n; i++) candidate[i] = !done[i];
            for (int i = 0; i < n; i++) {
                if (!candidate[i]) continue;
                for (int j : g.neighbours(i)) if (candidate[j]) degree[i]++;
            }

            List<Integer> set = new ArrayList<>();
            int candidatesLeft = remaining;

            while (candidatesLeft > 0) {
                // Select the candidate with the lowest centrality psi (ties: input order).
                int best = -1;
                double bestPsi = Double.MAX_VALUE;
                for (int i = 0; i < n; i++) {
                    if (!candidate[i]) continue;
                    double psi = 0;
                    for (int j : g.neighbours(i)) {
                        if (candidate[j]) psi += (double) degree[i] / degree[j];
                    }
                    if (best == -1 || psi < bestPsi - 1e-12) {
                        best = i;
                        bestPsi = psi;
                    }
                }

                set.add(best);

                // Remove the selected cell and its candidate neighbours.
                List<Integer> removed = new ArrayList<>();
                removed.add(best);
                for (int j : g.neighbours(best)) if (candidate[j]) removed.add(j);
                for (int v : removed) candidate[v] = false;
                candidatesLeft -= removed.size();

                // Update degrees of the candidates that lost a neighbour.
                for (int v : removed) {
                    for (int u : g.neighbours(v)) if (candidate[u]) degree[u]--;
                }
            }

            for (int v : set) done[v] = true;
            remaining -= set.size();
            sets.add(set);
        }

        // The first k independent sets map directly to frequencies.
        int[] usage = new int[k];
        for (int s = 0; s < Math.min(k, sets.size()); s++) {
            for (int v : sets.get(s)) {
                colour[v] = s;
                usage[s]++;
            }
        }

        // Cells in any further sets go to their lowest-interference frequency.
        int overflow = 0;
        for (int s = k; s < sets.size(); s++) {
            for (int v : sets.get(s)) {
                int f = g.cheapestFrequency(v, colour, usage, k);
                colour[v] = f;
                usage[f]++;
                overflow++;
            }
        }

        String note = sets.size() + " independent sets found";
        if (sets.size() > k) {
            note += " (more than " + k + " frequencies; " + overflow
                    + " cells in the extra sets placed by lowest interference)";
        }
        return new Allocation(colour, note);
    }
}
