package dev.clint.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Reads .litematic files (gzipped NBT). Pure Java so it can be tested without the game. */
public final class Litematic {
    /** A block to place, relative to the lowest corner of the whole schematic. */
    public record Cell(int x, int y, int z, String id, Map<String, String> properties) {
    }

    private static final int MAX_VOLUME = 4_000_000;
    private static final int MAX_BLOCKS = 500_000;

    private record Raw(int x, int y, int z, String id, Map<String, String> properties) {
    }

    /** Cells sorted from the bottom layer up. */
    public static List<Cell> read(InputStream in) throws IOException {
        try (DataInputStream data = new DataInputStream(new BufferedInputStream(new GZIPInputStream(in)))) {
            if (data.readByte() != 10) {
                throw new IOException("Not a schematic file");
            }
            data.readUTF();
            Map<String, Object> root = compound(tag(data, 10, 0));
            return cells(compound(root.get("Regions")));
        }
    }

    private static List<Cell> cells(Map<String, Object> regions) throws IOException {
        List<Raw> all = new ArrayList<>();
        long total = 0;
        for (Object value : regions.values()) {
            Map<String, Object> region = compound(value);
            int[] size = vector(region.get("Size"));
            int[] position = vector(region.get("Position"));
            int sx = Math.abs(size[0]), sy = Math.abs(size[1]), sz = Math.abs(size[2]);
            total += (long) sx * sy * sz;
            if (total > MAX_VOLUME) {
                throw new IOException("Schematic is too large");
            }
            // A negative size means the region extends backwards from its position.
            int ox = position[0] + (size[0] < 0 ? size[0] + 1 : 0);
            int oy = position[1] + (size[1] < 0 ? size[1] + 1 : 0);
            int oz = position[2] + (size[2] < 0 ? size[2] + 1 : 0);
            if (!(region.get("BlockStatePalette") instanceof List<?> palette)
                    || !(region.get("BlockStates") instanceof long[] states) || palette.isEmpty()) {
                throw new IOException("Damaged schematic region");
            }
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
            long volume = (long) sx * sy * sz;
            if (states.length < (volume * bits + 63) / 64) {
                throw new IOException("Damaged schematic data");
            }
            for (int i = 0; i < volume; i++) {
                int index = unpack(states, bits, i);
                if (index >= palette.size()) {
                    throw new IOException("Damaged schematic palette");
                }
                Map<String, Object> entry = compound(palette.get(index));
                String id = String.valueOf(entry.get("Name"));
                if (id.endsWith(":air") || id.endsWith("_air")) {
                    continue;
                }
                Map<String, String> properties = new LinkedHashMap<>();
                if (entry.get("Properties") instanceof Map<?, ?> map) {
                    map.forEach((k, v) -> properties.put(String.valueOf(k), String.valueOf(v)));
                }
                all.add(new Raw(ox + i % sx, oy + i / (sx * sz), oz + (i / sx) % sz, id, properties));
                if (all.size() > MAX_BLOCKS) {
                    throw new IOException("Schematic has too many blocks");
                }
            }
        }
        int minX = all.stream().mapToInt(Raw::x).min().orElse(0);
        int minY = all.stream().mapToInt(Raw::y).min().orElse(0);
        int minZ = all.stream().mapToInt(Raw::z).min().orElse(0);
        return all.stream()
                .map(r -> new Cell(r.x - minX, r.y - minY, r.z - minZ, r.id, r.properties))
                .sorted(Comparator.comparingInt(Cell::y).thenComparingInt(Cell::z).thenComparingInt(Cell::x))
                .toList();
    }

    /** Litematica packs entries tightly, so one entry may span two longs. */
    static int unpack(long[] data, int bits, long index) {
        long start = index * bits;
        int word = (int) (start >>> 6);
        int offset = (int) (start & 63);
        long value = data[word] >>> offset;
        if (offset + bits > 64) {
            value |= data[word + 1] << (64 - offset);
        }
        return (int) (value & ((1L << bits) - 1));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> compound(Object value) throws IOException {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new IOException("Not a schematic file (missing data)");
    }

    private static int[] vector(Object value) throws IOException {
        Map<String, Object> map = compound(value);
        if (map.get("x") instanceof Integer x && map.get("y") instanceof Integer y
                && map.get("z") instanceof Integer z) {
            return new int[] {x, y, z};
        }
        throw new IOException("Damaged region size");
    }

    private static int length(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 8_000_000) {
            throw new IOException("Damaged file");
        }
        return n;
    }

    private static Object tag(DataInputStream in, int type, int depth) throws IOException {
        if (depth > 64) {
            throw new IOException("Damaged file");
        }
        switch (type) {
            case 1:
                return in.readByte();
            case 2:
                return in.readShort();
            case 3:
                return in.readInt();
            case 4:
                return in.readLong();
            case 5:
                return in.readFloat();
            case 6:
                return in.readDouble();
            case 7: {
                byte[] bytes = new byte[length(in)];
                in.readFully(bytes);
                return bytes;
            }
            case 8:
                return in.readUTF();
            case 9: {
                int inner = in.readByte();
                int n = length(in);
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    list.add(tag(in, inner, depth + 1));
                }
                return list;
            }
            case 10: {
                Map<String, Object> map = new LinkedHashMap<>();
                for (int next = in.readByte(); next != 0; next = in.readByte()) {
                    String name = in.readUTF();
                    map.put(name, tag(in, next, depth + 1));
                }
                return map;
            }
            case 11: {
                int[] ints = new int[length(in)];
                for (int i = 0; i < ints.length; i++) {
                    ints[i] = in.readInt();
                }
                return ints;
            }
            case 12: {
                long[] longs = new long[length(in)];
                for (int i = 0; i < longs.length; i++) {
                    longs[i] = in.readLong();
                }
                return longs;
            }
            default:
                throw new IOException("Unknown data type " + type);
        }
    }
}
