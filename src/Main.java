import java.io.IOException;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * Frequency allocation plan.
 *
 * Compile: javac Cell.java CellReader.java DsaturAllocator.java Main.java
 * Run:     java Main <cells-file> [interference-radius-metres]
 *
 * If no radius is given, it is derived from the data (2 x the median
 * nearest-neighbour distance). The allocation is written to stdout; a summary
 * goes to stderr so the output can be piped or redirected cleanly.
 */
public class Main {

    private static final int[] FREQUENCIES = {110, 111, 112, 113, 114, 115};
    private static final double RADIUS_FACTOR = 2.0;

    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length > 2) {
            System.err.println("Usage: java Main <cells-file> [interference-radius-metres]");
            System.exit(1);
        }

        List<Cell> cells = CellReader.read(Paths.get(args[0]));
        if (cells.isEmpty()) {
            System.err.println("No cells found in file.");
            return;
        }

        double radius = (args.length == 2)
                ? Double.parseDouble(args[1])
                : DsaturAllocator.defaultRadius(cells, RADIUS_FACTOR);

        DsaturAllocator allocator = new DsaturAllocator(cells, FREQUENCIES, radius);
        int[] colour = allocator.allocate();

        System.out.println("Cell ID Frequency");
        for (Map.Entry<String, Integer> e : allocator.toFrequencyMap(colour).entrySet()) {
            System.out.println(e.getKey() + " " + e.getValue());
        }

        System.err.printf("Cells: %d | radius: %.1f m | conflict pairs: %d | same-frequency conflicts: %d%n",
                cells.size(), radius, allocator.edgeCount(), allocator.countConflicts(colour));
    }
}
