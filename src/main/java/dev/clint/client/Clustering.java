package dev.clint.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Groups points that are within a distance of each other (single linkage). */
public final class Clustering {
    public record Point(int x, int y, int z) {
    }

    private record Cell(int x, int y, int z) {
    }

    public static List<List<Point>> group(List<Point> points, int distance) {
        int size = Math.max(1, distance);
        Map<Cell, List<Point>> grid = new HashMap<>();
        for (Point p : points) {
            grid.computeIfAbsent(cell(p, size), k -> new ArrayList<>()).add(p);
        }
        List<List<Point>> groups = new ArrayList<>();
        var seen = new java.util.HashSet<Point>();
        for (Point start : points) {
            if (!seen.add(start)) {
                continue;
            }
            List<Point> members = new ArrayList<>();
            var queue = new ArrayDeque<Point>();
            queue.add(start);
            while (!queue.isEmpty()) {
                Point p = queue.poll();
                members.add(p);
                Cell c = cell(p, size);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            var near = grid.get(new Cell(c.x + dx, c.y + dy, c.z + dz));
                            if (near == null) {
                                continue;
                            }
                            for (Point other : near) {
                                if (within(p, other, size) && seen.add(other)) {
                                    queue.add(other);
                                }
                            }
                        }
                    }
                }
            }
            groups.add(members);
        }
        return groups;
    }

    private static Cell cell(Point p, int size) {
        return new Cell(Math.floorDiv(p.x, size), Math.floorDiv(p.y, size), Math.floorDiv(p.z, size));
    }

    private static boolean within(Point a, Point b, int distance) {
        long dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
        return dx * dx + dy * dy + dz * dz <= (long) distance * distance;
    }
}
