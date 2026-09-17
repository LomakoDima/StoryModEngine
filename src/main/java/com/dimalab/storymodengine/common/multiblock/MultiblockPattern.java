package com.dimalab.storymodengine.common.multiblock;

import com.dimalab.storymodengine.api.multiblock.matcher.PatternMatcher;

import java.util.List;
import java.util.Map;

public final class MultiblockPattern {

    private final int width;
    private final int height;
    private final int depth;
    private final PatternMatcher[][][] grid;

    private MultiblockPattern(int width, int height, int depth, PatternMatcher[][][] grid) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.grid = grid;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int depth() {
        return depth;
    }

    PatternMatcher matcherAt(int x, int y, int z) {
        return grid[y][z][x];
    }

    static MultiblockPattern compile(String name, List<String[]> layers, Map<Character, PatternMatcher> matchers) {
        if (layers.isEmpty()) {
            throw new IllegalStateException(
                    "Multiblock '" + name + "': pattern is empty — call layer(...) at least once before build()");
        }

        int height = layers.size();
        String[] firstLayer = layers.get(0);
        int depth = firstLayer.length;
        if (depth == 0) {
            throw new IllegalStateException("Multiblock '" + name + "': layer 0 has no rows");
        }
        int width = firstLayer[0].length();
        if (width == 0) {
            throw new IllegalStateException("Multiblock '" + name + "': layer 0 row 0 is empty");
        }

        PatternMatcher[][][] grid = new PatternMatcher[height][depth][width];
        for (int y = 0; y < height; y++) {
            String[] rows = layers.get(y);
            if (rows.length != depth) {
                throw new IllegalStateException("Multiblock '" + name + "': layer " + y + " has "
                        + rows.length + " row(s), expected " + depth);
            }
            for (int z = 0; z < depth; z++) {
                String row = rows[z];
                if (row.length() != width) {
                    throw new IllegalStateException("Multiblock '" + name + "': layer " + y + " row " + z
                            + " has length " + row.length() + ", expected " + width);
                }
                for (int x = 0; x < width; x++) {
                    char symbol = row.charAt(x);
                    PatternMatcher matcher = matchers.get(symbol);
                    if (matcher == null) {
                        throw new IllegalStateException("Multiblock '" + name + "': unknown pattern symbol '"
                                + symbol + "' at layer " + y + ", row " + z + ", column " + x
                                + " — no matcher registered via where('" + symbol + "', ...)");
                    }
                    grid[y][z][x] = matcher;
                }
            }
        }
        return new MultiblockPattern(width, height, depth, grid);
    }
}
