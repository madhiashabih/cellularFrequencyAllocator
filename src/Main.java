import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Frequency allocation plan.
 *
 * Compile: javac *.java
 * Run:     java Main <cells-file> [dsatur|msisca|best] [radius-metres] [nogui] [png=<file>]
 *
 *   dsatur  - use DSATUR only
 *   msisca  - use MSISCA only
 *   best    - (default) run both and output the better plan: fewest
 *             same-frequency conflicts, then lowest total interference
 *   radius  - interference radius in metres (default: 2 x the median
 *             nearest-neighbour distance)
 *   nogui   - do not open the visualisation window
 *   png=... - also save the visualisation as a PNG image
 *
 * Optional arguments may be given in any order. The plan goes to stdout; the
 * summary goes to stderr. A window showing cell locations, allocated
 * frequencies and interference constraints opens unless nogui is given.
 */
public class Main {

    private static final int[] FREQUENCIES = {110, 111, 112, 113, 114, 115};
    private static final double RADIUS_FACTOR = 2.0;

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            usage();
            return;
        }

        String mode = "best";
        Double radiusArg = null;
        boolean gui = true;
        String pngPath = null;
        for (int i = 1; i < args.length; i++) {
            String a = args[i].toLowerCase();
            if (a.equals("dsatur") || a.equals("msisca") || a.equals("best")) {
                mode = a;
            } else if (a.equals("nogui")) {
                gui = false;
            } else if (a.startsWith("png=")) {
                pngPath = args[i].substring(4);
            } else {
                try {
                    radiusArg = Double.parseDouble(args[i]);
                } catch (NumberFormatException e) {
                    usage();
                    return;
                }
            }
        }

        List<Cell> cells = CellReader.read(Paths.get(args[0]));
        if (cells.isEmpty()) {
            System.err.println("No cells found in file.");
            return;
        }

        double radius = (radiusArg != null) ? radiusArg : ConflictGraph.defaultRadius(cells, RADIUS_FACTOR);
        ConflictGraph graph = new ConflictGraph(cells, radius);

        List<FrequencyAllocator> algorithms = new ArrayList<>();
        if (!mode.equals("msisca")) algorithms.add(new DsaturAllocator());
        if (!mode.equals("dsatur")) algorithms.add(new MsiscaAllocator());

        System.err.printf("Cells: %d | radius: %.1f m | conflict pairs: %d%n",
                cells.size(), radius, graph.edgeCount());

        FrequencyAllocator chosen = null;
        Allocation chosenResult = null;
        int chosenConflicts = 0;
        double chosenInterference = 0;

        for (FrequencyAllocator algo : algorithms) {
            Allocation result = algo.allocate(graph, FREQUENCIES.length);
            int conflicts = graph.countConflicts(result.colour);
            double interference = graph.interference(result.colour);

            System.err.printf("%-7s same-frequency conflicts: %d | interference: %.4f%s%n",
                    algo.name() + ":", conflicts, interference,
                    result.note.isEmpty() ? "" : " | " + result.note);

            boolean better = chosen == null
                    || conflicts < chosenConflicts
                    || (conflicts == chosenConflicts && interference < chosenInterference - 1e-12);
            if (better) {
                chosen = algo;
                chosenResult = result;
                chosenConflicts = conflicts;
                chosenInterference = interference;
            }
        }

        if (algorithms.size() > 1) System.err.println("Output plan from: " + chosen.name());

        System.out.println("Cell ID Frequency");
        for (int i = 0; i < graph.size(); i++) {
            System.out.println(graph.cell(i).id + " " + FREQUENCIES[chosenResult.colour[i]]);
        }

        // Visualisation
        Visualiser vis = new Visualiser(graph, chosenResult.colour, FREQUENCIES, radius,
                "Frequency allocation (" + chosen.name() + ")");
        if (pngPath != null) {
            vis.savePng(new File(pngPath));
            System.err.println("Saved visualisation to " + pngPath);
        }
        if (gui) {
            if (GraphicsEnvironment.isHeadless()) {
                System.err.println("No display available, so no window was opened. "
                        + "Use png=<file> to save the visualisation as an image.");
            } else {
                vis.show();
            }
        }
    }

    private static void usage() {
        System.err.println("Usage: java Main <cells-file> [dsatur|msisca|best] [radius-metres] [nogui] [png=<file>]");
    }
}
