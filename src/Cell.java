/** A cellular site, located on the Easting/Northing grid (metres). */
public final class Cell {
    public final String id;
    public final double easting;
    public final double northing;

    public Cell(String id, double easting, double northing) {
        this.id = id;
        this.easting = easting;
        this.northing = northing;
    }

    /** Straight-line (Euclidean) distance to another cell, in metres. */
    public double distanceTo(Cell other) {
        double dx = easting - other.easting;
        double dy = northing - other.northing;
        return Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public String toString() {
        return id;
    }
}
