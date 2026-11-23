import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads cells from a text file with the columns:
 *   Cell ID, Easting, Northing, Longitude, Latitude
 *
 * - Fields may be separated by spaces, tabs or commas.
 * - A header line is skipped automatically.
 * - Blank lines are ignored.
 * - Only Easting and Northing are used; Longitude/Latitude are ignored.
 */
public final class CellReader {

    private CellReader() {}

    public static List<Cell> read(Path file) throws IOException {
        List<Cell> cells = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        int lineNo = 0;

        for (String raw : Files.readAllLines(file)) {
            lineNo++;
            String line = raw.trim();
            if (line.isEmpty()) continue;

            String[] t = line.split("[\\s,]+");
            if (t.length < 5) {
                if (cells.isEmpty()) continue; // header
                throw new IOException("Line " + lineNo + ": expected 5 fields, got " + t.length);
            }

            try {
                // The last four tokens are numeric: Easting, Northing, Longitude, Latitude.
                // Everything before them is the Cell ID (so IDs may contain spaces).
                int k = t.length;
                double easting = Double.parseDouble(t[k - 4]);
                double northing = Double.parseDouble(t[k - 3]);
                Double.parseDouble(t[k - 2]); // validate longitude
                Double.parseDouble(t[k - 1]); // validate latitude
                String id = String.join(" ", java.util.Arrays.copyOfRange(t, 0, k - 4));

                if (!seenIds.add(id)) {
                    throw new IOException("Line " + lineNo + ": duplicate Cell ID '" + id + "'");
                }
                cells.add(new Cell(id, easting, northing));
            } catch (NumberFormatException ex) {
                if (cells.isEmpty()) continue; // header
                throw new IOException("Line " + lineNo + ": non-numeric value in '" + line + "'");
            }
        }
        return cells;
    }
}
