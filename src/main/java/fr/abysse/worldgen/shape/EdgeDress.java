package fr.abysse.worldgen.shape;

/**
 * What covers the terraces of layer 1 ({@link EdgeTerrain}) block by block: grass and dirt on
 * the floors, pale cliffs in vertical stripes (calcite, diorite, tuff, andesite, one mix per great
 * cliff), bands of moss and ivy down the faces, roots hanging under the lips, plants on the grass.
 * Pure Java, a function of the position alone like the terrain itself.
 */
public final class EdgeDress {
    /** What the dressing puts at a block. */
    public enum Part {
        /** Leave the block as the terrain wrote it (inner rock, open air). */
        NONE,
        GRASS, DIRT, COARSE_DIRT, ROOTED_DIRT, MOSS,
        CALCITE, DIORITE, POLISHED_DIORITE, ANDESITE, POLISHED_ANDESITE, TUFF, STONE, MOSSY_COBBLE,
        SHORT_GRASS, TALL_GRASS, TALL_GRASS_TOP, FERN, LARGE_FERN, LARGE_FERN_TOP, BUSH,
        DANDELION, POPPY, AZURE_BLUET, OXEYE_DAISY, CORNFLOWER, WILDFLOWERS, MOSS_CARPET,
        /** Vine on the faces of the rock around this air block (the writer finds the faces). */
        VINE,
        HANGING_ROOTS;

        public boolean rock() {
            return ordinal() >= CALCITE.ordinal() && ordinal() <= MOSSY_COBBLE.ordinal();
        }
    }

    /** Mixes of rock for the faces, one per great cliff. */
    private static final Part[][] PALETTES = {
            {Part.CALCITE, Part.DIORITE, Part.CALCITE, Part.POLISHED_DIORITE},
            {Part.DIORITE, Part.ANDESITE, Part.DIORITE, Part.STONE},
            {Part.TUFF, Part.ANDESITE, Part.TUFF, Part.STONE},
            {Part.CALCITE, Part.TUFF, Part.DIORITE, Part.CALCITE},
            {Part.ANDESITE, Part.STONE, Part.DIORITE, Part.POLISHED_ANDESITE},
    };

    private EdgeDress() {
    }

    private static double hash(long a, long b, long c) {
        return AbyssNoise.unit(AbyssNoise.mix(a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L));
    }

    /**
     * Dressing at (x, d, z), 0 ≤ d &lt; {@link EdgeTerrain#END}. Only blocks next to air are
     * dressed; inner rock stays as written.
     */
    public static Part at(EdgeTerrain edge, int x, int d, int z) {
        EdgeTerrain.Column c = edge.column(x, z);
        if (c.radius() < edge.shaft() - 1) {
            return Part.NONE;
        }
        boolean rock = c.rock(d);
        if (rock) {
            return rock(edge, c, x, d, z);
        }
        return air(edge, c, x, d, z);
    }

    private static boolean rockAt(EdgeTerrain edge, int x, int d, int z) {
        if (d < 0) {
            return true;
        }
        return d < EdgeTerrain.END && edge.column(x, z).rock(d);
    }

    private static Part rock(EdgeTerrain edge, EdgeTerrain.Column c, int x, int d, int z) {
        // Depth under the open sky of a floor: grass, then dirt.
        for (int k = 0; k <= 3; k++) {
            if (d - k - 1 >= 0 && !c.rock(d - k - 1)) {
                if (k == 0) {
                    return hash(x, d, z) < 0.04 ? Part.COARSE_DIRT : Part.GRASS;
                }
                boolean side = !rockAt(edge, x + 1, d, z) || !rockAt(edge, x - 1, d, z)
                        || !rockAt(edge, x, d, z + 1) || !rockAt(edge, x, d, z - 1);
                if (side) {
                    // The edge of a floor seen from the side: roots and dirt, then the cliff.
                    return k == 1 ? Part.ROOTED_DIRT : face(edge, c, x, d, z);
                }
                return Part.DIRT;
            }
        }
        boolean exposed = !rockAt(edge, x + 1, d, z) || !rockAt(edge, x - 1, d, z)
                || !rockAt(edge, x, d, z + 1) || !rockAt(edge, x, d, z - 1) || !rockAt(edge, x, d + 1, z);
        return exposed ? face(edge, c, x, d, z) : Part.NONE;
    }

    /** A block of cliff face: vertical stripes of the cliff's mix, bands of moss. */
    static Part face(EdgeTerrain edge, EdgeTerrain.Column c, int x, int d, int z) {
        int palette = c.palette(d);
        double s = c.angle() * c.radius();
        long stripe = (long) Math.floor(s / 2.0);
        long band = (long) Math.floor(s / 7.0);
        long sector = c.sector();
        // Bands of moss down the faces, longer in the lower layers.
        if (hash(band, sector, 11) < 0.16 && hash(band, d / 9, 13) < 0.75) {
            return hash(x, d, z) < 0.15 ? Part.MOSSY_COBBLE : Part.MOSS;
        }
        // Each stripe keeps its block over a run of rows, then may change.
        long run = Math.floorDiv(d + (long) (hash(stripe, sector, 3) * 17), 14);
        Part[] mix = PALETTES[palette];
        return mix[(int) (hash(stripe, run, sector * 31 + palette) * mix.length)];
    }

    private static Part air(EdgeTerrain edge, EdgeTerrain.Column c, int x, int d, int z) {
        boolean ground = c.rock(d + 1) && d + 1 < EdgeTerrain.END;
        if (ground && (d < 0 || !c.rock(d))) {
            // Plants on the grass (the block below is grass: open air over it).
            return plant(c, x, d, z);
        }
        if (!ground && c.rock(d + 2) && d + 2 < EdgeTerrain.END) {
            Part below = plant(c, x, d + 1, z);
            if (below == Part.TALL_GRASS) {
                return Part.TALL_GRASS_TOP;
            }
            if (below == Part.LARGE_FERN) {
                return Part.LARGE_FERN_TOP;
            }
        }
        if (d > 0 && c.rock(d - 1)) {
            // Under a lip or an overhang: roots of the floor above.
            if (hash(x, d, z) < 0.22) {
                return Part.HANGING_ROOTS;
            }
        }
        boolean wall = rockAt(edge, x + 1, d, z) || rockAt(edge, x - 1, d, z) || rockAt(edge, x, d, z + 1) || rockAt(edge, x, d, z - 1);
        if (wall) {
            double s = c.angle() * c.radius();
            long band = (long) Math.floor(s / 5.0);
            // Curtains of ivy down from the top of a face, in bands.
            if (hash(band, c.sector(), 21) < 0.22 && hash(band, d / 6, 23) < 0.8) {
                return Part.VINE;
            }
        }
        return Part.NONE;
    }

    /** Plant on the grass at feet depth d. */
    static Part plant(EdgeTerrain.Column c, int x, int d, int z) {
        double roll = hash(x, d, z * 7L + 1);
        EdgeTerrain.Zone zone = c.zone(d + 1);
        // Patches of flowers: the kind changes from patch to patch.
        double patch = hash(Math.floorDiv(x, 9), d / 4, Math.floorDiv(z, 9));
        switch (zone) {
            case MEADOWS -> {
                if (roll < 0.30) {
                    return Part.SHORT_GRASS;
                }
                if (roll < 0.36) {
                    return Part.TALL_GRASS;
                }
                if (roll < 0.40) {
                    return Part.FERN;
                }
                if (roll < 0.47 && patch < 0.6) {
                    return patch < 0.15 ? Part.DANDELION : patch < 0.3 ? Part.OXEYE_DAISY : patch < 0.42 ? Part.AZURE_BLUET
                            : patch < 0.52 ? Part.POPPY : Part.CORNFLOWER;
                }
                if (roll < 0.50) {
                    return Part.WILDFLOWERS;
                }
                if (roll < 0.515) {
                    return Part.BUSH;
                }
            }
            case CLIFFS -> {
                if (roll < 0.28) {
                    return Part.SHORT_GRASS;
                }
                if (roll < 0.36) {
                    return Part.FERN;
                }
                if (roll < 0.40) {
                    return Part.MOSS_CARPET;
                }
                if (roll < 0.43) {
                    return Part.LARGE_FERN;
                }
                if (roll < 0.45 && patch < 0.5) {
                    return Part.AZURE_BLUET;
                }
            }
            case TRUNKS -> {
                if (roll < 0.30) {
                    return Part.TALL_GRASS;
                }
                if (roll < 0.52) {
                    return Part.SHORT_GRASS;
                }
                if (roll < 0.58) {
                    return Part.LARGE_FERN;
                }
                if (roll < 0.64) {
                    return Part.FERN;
                }
                if (roll < 0.66) {
                    return Part.MOSS_CARPET;
                }
            }
        }
        return Part.NONE;
    }
}
