package fr.abysse.worldgen.shape;

/**
 * Horizontal centre of the one Abyss of a world.
 *
 * @param centerX block X of the centre of the hole
 * @param centerZ block Z of the centre of the hole
 */
public record AbyssLocation(int centerX, int centerZ) {
    /** Default distance between (0, 0) and the centre of the Abyss. */
    public static final int DEFAULT_DISTANCE = 4000;

    /**
     * Centre placed {@code distance} blocks away from the origin, in a direction drawn from the
     * Abyss seed.
     */
    public static AbyssLocation fromSeed(long abyssSeed, int distance) {
        double angle = AbyssNoise.unit(AbyssNoise.mix(abyssSeed ^ 0x6C6F636174696F6EL)) * Math.PI * 2.0;
        return new AbyssLocation((int) Math.round(Math.cos(angle) * distance), (int) Math.round(Math.sin(angle) * distance));
    }

    public double distance(double x, double z) {
        double dx = x - centerX;
        double dz = z - centerZ;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Smallest horizontal distance from the centre to any point of the box [x0, x1] × [z0, z1]. */
    public double minDistance(double x0, double z0, double x1, double z1) {
        double dx = Math.max(Math.max(x0 - centerX, 0), centerX - x1);
        double dz = Math.max(Math.max(z0 - centerZ, 0), centerZ - z1);
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Largest horizontal distance from the centre to any point of the box [x0, x1] × [z0, z1]. */
    public double maxDistance(double x0, double z0, double x1, double z1) {
        double dx = Math.max(Math.abs(x0 - centerX), Math.abs(x1 - centerX));
        double dz = Math.max(Math.abs(z0 - centerZ), Math.abs(z1 - centerZ));
        return Math.sqrt(dx * dx + dz * dz);
    }
}
