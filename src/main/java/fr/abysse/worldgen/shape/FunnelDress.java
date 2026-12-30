package fr.abysse.worldgen.shape;

/**
 * What covers layer 2 ({@link FunnelTerrain}) block by block: a dark jungle floor (grass, podzol, moss, rooted dirt,
 * leaf litter) on the plateaus, mossy cliffs in stripes with bands of roots and curtains of vines, ferns and
 * undergrowth, roots and glowing cave vines under the roof and the ceiling of the cavern, glow lichen and spore
 * blossoms in the inverted forest. Pure Java, a function of the position alone like the terrain itself.
 */
public final class FunnelDress {
    /** What the dressing puts at a block. */
    public enum Part {
        NONE,
        GRASS, PODZOL, MOSS, ROOTED_DIRT, COARSE_DIRT, DIRT,
        STONE, ANDESITE, TUFF, DEEPSLATE, MOSSY_COBBLE, MOSSY_STONE_BRICKS, MUDDY_ROOTS,
        SHORT_GRASS, TALL_GRASS, TALL_GRASS_TOP, FERN, LARGE_FERN, LARGE_FERN_TOP, BUSH, FIREFLY_BUSH, MOSS_CARPET,
        AZALEA, FLOWERING_AZALEA, BROWN_MUSHROOM, RED_MUSHROOM, LEAF_LITTER, SMALL_DRIPLEAF,
        /** Vine on the faces of the rock around this air block (the writer finds the faces). */
        VINE,
        /** Glow lichen on the faces of the rock around this air block. */
        GLOW_LICHEN,
        HANGING_ROOTS, CAVE_VINES, CAVE_VINES_BERRIES, CAVE_VINES_HEAD, SPORE_BLOSSOM;

        public boolean rock() {
            return ordinal() >= STONE.ordinal() && ordinal() <= MUDDY_ROOTS.ordinal();
        }
    }

    /** Mixes of rock for the faces, one per sector. */
    private static final Part[][] PALETTES = {
            {Part.STONE, Part.ANDESITE, Part.STONE, Part.TUFF},
            {Part.TUFF, Part.DEEPSLATE, Part.TUFF, Part.STONE},
            {Part.ANDESITE, Part.STONE, Part.MOSSY_COBBLE, Part.ANDESITE},
            {Part.DEEPSLATE, Part.TUFF, Part.DEEPSLATE, Part.ANDESITE},
    };

    private FunnelDress() {
    }

    static double hash(long a, long b, long c) {
        return AbyssNoise.unit(AbyssNoise.mix(a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L));
    }

    /** Dressing at (x, d, z), {@link FunnelTerrain#TOP} ≤ d &lt; {@link FunnelTerrain#END}. Only blocks next to air change. */
    public static Part at(FunnelTerrain funnel, int x, int d, int z) {
        FunnelTerrain.Column c = funnel.column(x, z);
        if (c.rock(d)) {
            return rock(funnel, c, x, d, z);
        }
        return air(funnel, c, x, d, z);
    }

    /** Rock at a block of the layer; above it is layer 1 (rock for the dressing), below it layer 3 (rock). */
    private static boolean rockAt(FunnelTerrain funnel, int x, int d, int z) {
        if (d < FunnelTerrain.TOP || d >= FunnelTerrain.END) {
            return true;
        }
        return funnel.column(x, z).rock(d);
    }

    private static boolean rockAt(FunnelTerrain.Column c, int d) {
        return d < FunnelTerrain.TOP || d >= FunnelTerrain.END || c.rock(d);
    }

    /** Whether depth d of this column lies in the cavern of the inverted forest (under the bowl). */
    static boolean cavern(FunnelTerrain.Column c, int d) {
        return c.cavernTop() >= 0 && d >= c.cavernTop() - 2 || d >= FunnelTerrain.CEILING + 40;
    }

    private static Part rock(FunnelTerrain funnel, FunnelTerrain.Column c, int x, int d, int z) {
        for (int k = 0; k <= 2; k++) {
            if (!rockAt(c, d - k - 1)) {
                if (k == 0) {
                    return ground(c, x, d, z);
                }
                boolean side = !rockAt(funnel, x + 1, d, z) || !rockAt(funnel, x - 1, d, z)
                        || !rockAt(funnel, x, d, z + 1) || !rockAt(funnel, x, d, z - 1);
                if (side) {
                    return k == 1 ? Part.ROOTED_DIRT : face(c, x, d, z);
                }
                return cavern(c, d) ? Part.NONE : Part.DIRT;
            }
        }
        if (!rockAt(c, d + 1)) {
            // Underside of a plateau, of the roof or of the ceiling of the cavern: moss and roots.
            double roll = hash(x, d, z * 3L + 5);
            return roll < 0.45 ? Part.MOSS : roll < 0.75 ? Part.ROOTED_DIRT : roll < 0.85 ? Part.MUDDY_ROOTS : face(c, x, d, z);
        }
        boolean exposed = !rockAt(funnel, x + 1, d, z) || !rockAt(funnel, x - 1, d, z)
                || !rockAt(funnel, x, d, z + 1) || !rockAt(funnel, x, d, z - 1);
        return exposed ? face(c, x, d, z) : Part.NONE;
    }

    /** Top of a floor: the dark floor of the jungle, mossier in the shade of the roof and on the ledges of the cavern. */
    private static Part ground(FunnelTerrain.Column c, int x, int d, int z) {
        double roll = hash(x, d, z);
        double patch = hash(Math.floorDiv(x, 7), d / 8, Math.floorDiv(z, 7));
        if (cavern(c, d)) {
            return roll < 0.55 ? Part.MOSS : roll < 0.8 ? Part.ROOTED_DIRT : Part.MOSSY_COBBLE;
        }
        boolean shade = c.roof() > FunnelTerrain.TOP + 2;
        if (patch < (shade ? 0.35 : 0.18)) {
            return roll < 0.8 ? Part.MOSS : Part.ROOTED_DIRT;
        }
        if (patch < (shade ? 0.6 : 0.38)) {
            return roll < 0.85 ? Part.PODZOL : Part.COARSE_DIRT;
        }
        return roll < 0.06 ? Part.ROOTED_DIRT : roll < 0.09 ? Part.COARSE_DIRT : Part.GRASS;
    }

    /** A block of cliff face: stripes of the sector's mix, broad bands of moss and of roots. */
    static Part face(FunnelTerrain.Column c, int x, int d, int z) {
        double s = c.angle() * c.radius();
        long stripe = (long) Math.floor(s / 2.0);
        long band = (long) Math.floor(s / 6.0);
        long sector = c.sector();
        double moss = hash(band, sector, 11);
        if (moss < 0.3 && hash(band, d / 8, 13) < 0.8) {
            double k = hash(x, d, z);
            return k < 0.2 ? Part.MOSSY_COBBLE : k < 0.27 ? Part.MOSSY_STONE_BRICKS : Part.MOSS;
        }
        if (moss < 0.42 && hash(band, d / 10, 17) < 0.7) {
            // Roots of the plateau above grown down the face.
            return hash(x, d, z) < 0.6 ? Part.ROOTED_DIRT : Part.MUDDY_ROOTS;
        }
        long run = Math.floorDiv(d + (long) (hash(stripe, sector, 3) * 17), 12);
        Part[] mix = PALETTES[(int) (sector % PALETTES.length)];
        return mix[(int) (hash(stripe, run, sector * 31) * mix.length)];
    }

    private static Part air(FunnelTerrain funnel, FunnelTerrain.Column c, int x, int d, int z) {
        boolean ground = rockAt(c, d + 1) && d + 1 < FunnelTerrain.END;
        if (ground) {
            return plant(c, x, d, z);
        }
        if (rockAt(c, d + 2) && d + 2 < FunnelTerrain.END) {
            Part below = plant(c, x, d + 1, z);
            if (below == Part.TALL_GRASS) {
                return Part.TALL_GRASS_TOP;
            }
            if (below == Part.LARGE_FERN) {
                return Part.LARGE_FERN_TOP;
            }
        }
        Part hanging = hanging(c, x, d, z);
        if (hanging != Part.NONE) {
            return hanging;
        }
        boolean wall = rockAt(funnel, x + 1, d, z) || rockAt(funnel, x - 1, d, z) || rockAt(funnel, x, d, z + 1) || rockAt(funnel, x, d, z - 1);
        if (wall) {
            double s = c.angle() * c.radius();
            long band = (long) Math.floor(s / 4.0);
            if (cavern(c, d) && hash(x, d, z * 5L + 9) < 0.05) {
                return Part.GLOW_LICHEN;
            }
            // Curtains of vines down the cliffs and the wall of the hole, in bands.
            if (hash(band, c.sector(), 21) < 0.35 && hash(band, d / 7, 23) < 0.85) {
                return Part.VINE;
            }
        }
        return Part.NONE;
    }

    /** What hangs from the rock above: roots, strands of cave vines (some with glowing berries), spore blossoms. */
    private static Part hanging(FunnelTerrain.Column c, int x, int d, int z) {
        int up = 0;
        while (up < 9 && !rockAt(c, d - up - 1)) {
            up++;
        }
        if (up >= 9 || d - up - 1 < FunnelTerrain.TOP && c.roof() == FunnelTerrain.TOP) {
            // Nothing above within reach, or the open sky of layer 1.
            return Part.NONE;
        }
        int top = d - up;
        if (up == 0) {
            double roll = hash(x, d, z * 7L + 3);
            if (roll < 0.2) {
                return Part.HANGING_ROOTS;
            }
            if (cavern(c, d) && roll < 0.205) {
                return Part.SPORE_BLOSSOM;
            }
        }
        double strand = hash(x, top, z * 11L + 1);
        if (strand < (cavern(c, d) ? 0.07 : 0.045)) {
            int length = 2 + (int) (hash(x, top, z * 13L + 2) * 7);
            if (up < length) {
                return Part.CAVE_VINES;
            }
            if (up == length) {
                return hash(x, d, z) < 0.45 ? Part.CAVE_VINES_BERRIES : Part.CAVE_VINES_HEAD;
            }
        }
        return Part.NONE;
    }

    /** Plant on the floor at feet depth d. */
    static Part plant(FunnelTerrain.Column c, int x, int d, int z) {
        double roll = hash(x, d, z * 7L + 1);
        if (cavern(c, d)) {
            if (roll < 0.25) {
                return Part.MOSS_CARPET;
            }
            if (roll < 0.33) {
                return Part.FERN;
            }
            if (roll < 0.36) {
                return Part.FIREFLY_BUSH;
            }
            return Part.NONE;
        }
        boolean shade = c.roof() > FunnelTerrain.TOP + 2;
        if (roll < 0.22) {
            return shade ? Part.FERN : Part.SHORT_GRASS;
        }
        if (roll < 0.34) {
            return Part.FERN;
        }
        if (roll < 0.42) {
            return Part.LARGE_FERN;
        }
        if (roll < 0.47) {
            return shade ? Part.MOSS_CARPET : Part.TALL_GRASS;
        }
        if (roll < 0.52) {
            return Part.LEAF_LITTER;
        }
        if (roll < 0.55) {
            return Part.BUSH;
        }
        if (roll < 0.575) {
            return Part.MOSS_CARPET;
        }
        if (roll < 0.59) {
            return shade ? Part.BROWN_MUSHROOM : Part.AZALEA;
        }
        if (roll < 0.598) {
            return shade ? Part.RED_MUSHROOM : Part.FLOWERING_AZALEA;
        }
        if (roll < 0.608) {
            return Part.FIREFLY_BUSH;
        }
        if (roll < 0.615) {
            return Part.SMALL_DRIPLEAF;
        }
        return Part.NONE;
    }
}
