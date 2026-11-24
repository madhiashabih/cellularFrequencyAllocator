# Cellular Frequency Allocation

Assigns one of six frequencies (110–115) to every cell in a network so that nearby cells avoid sharing a frequency. Any list of cells can be supplied; the allocation logic does not change.

## Requirements

JDK 11 or newer (`sudo apt install default-jdk` on Debian-based systems such as Parrot). The visualisation window needs a desktop session.

## Build and run

```
cd src/
javac *.java
```

You may choose to run any of these:

```
java Main ../in/<filename>              # default: best
java Main ../in/<filename> dsatur
java Main ../in/<filename> msisca
java Main ../in/<filename> msisca 300   # optional radius, any order
```

Optional arguments, in any order:

| Option | Meaning |
|---|---|
| `dsatur` / `msisca` | Use one algorithm only. |
| `best` | Default. Run both and keep the plan with fewer conflicts (then lower interference). |
| `<number>` | Interference radius in metres. Default: 2 × the median nearest-neighbour distance. |
| `nogui` | Do not open the visualisation window. |
| `png=<file>` | Save the visualisation as an image. |

## Input and output

**Input:** one cell per line, with an optional header. Only Easting and Northing (metres) are used.

```
Cell ID Easting Northing Longitude Latitude
A 536660 183800 -0.03098 51.53657
```

**Output:** the plan goes to stdout (redirect with `> plan.txt`) and a summary goes to stderr.

```
Cell ID Frequency
A 115
B 110
```

The summary reports the radius, the number of cell pairs within it (constraints), and how many of those pairs share a frequency (conflicts; zero is best).

## Visualisation

A window shows each cell at its Easting/Northing position, coloured by frequency. Grey lines join cells within the radius that have different frequencies. Red lines and rings mark conflicts. Hover over a cell for its details and radius circle.

## How it works

- **Proximity:** Euclidean distance on Easting/Northing, which is already in metres on a flat grid, so no trigonometry is needed. Cells within the radius conflict, weighted by `1/distance`.
- **DSATUR:** repeatedly takes the cell whose neighbours use the most distinct frequencies and gives it the lowest-interference frequency.
- **MSISCA:** builds sequential independent sets by repeatedly picking the lowest-centrality cell and removing its neighbours, then maps the sets to frequencies. If there are more than six sets, the extra cells go to their lowest-interference frequency.

## Files

`Main` (entry point), `Cell`, `CellReader`, `ConflictGraph`, `FrequencyAllocator`, `Allocation`, `DsaturAllocator`, `MsiscaAllocator`, `Visualiser`. To add an algorithm, implement `FrequencyAllocator` and register it in `Main`.
