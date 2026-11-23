/** Result of an allocation run: a frequency index per cell, plus an optional note. */
public final class Allocation {
    /** colour[i] = index (0..k-1) into the frequency list for cell i, in input order. */
    public final int[] colour;
    /** Short human-readable remark about the run (may be empty). */
    public final String note;

    public Allocation(int[] colour, String note) {
        this.colour = colour;
        this.note = note;
    }
}
