package fr.abysse.worldgen.shape;

/**
 * The hollow stem of a giant mushroom (layer 4), climbed down from the inside: a 5×5 ring of stem
 * around a 3×3 shaft, a small room at the top under a cap, a hatch with a ladder against the side
 * facing the void, and doors at the top and at the foot on the three other sides.
 */
final class HollowStemPiece extends RoutePiece {
    /** The stem goes on below the lower door. */
    static final int BELOW = 8;

    final int cx;
    final int cz;
    final int top;
    final int bottom;
    /** Axis direction from the centre towards the ladder (towards the void). */
    final int lx;
    final int lz;
    final RoutePart ladder;

    HollowStemPiece(Frame frame, double a, double r, int top, int bottom) {
        this.cx = frame.blockX(a, r);
        this.cz = frame.blockZ(a, r);
        this.top = top;
        this.bottom = bottom;
        int[] axis = frame.radialAxis(a, true);
        this.lx = axis[0];
        this.lz = axis[1];
        // The ladder is in the shaft, its support is the ring one block further.
        this.ladder = RoutePart.ladderFacingAwayFrom(lx, lz);
        double margin = 6.5;
        this.aLo = a - margin / (r - margin);
        this.aHi = a + margin / (r - margin);
        this.rLo = r - margin;
        this.rHi = r + margin;
        this.dLo = top - 5;
        this.dHi = bottom + 1 + BELOW;
        this.x0 = cx - 6;
        this.x1 = cx + 6;
        this.z0 = cz - 6;
        this.z1 = cz + 6;
        this.worldBoxSet = true;
    }

    @Override
    java.util.List<double[]> hull() {
        double a = (aLo + aHi) / 2.0;
        double r = (rLo + rHi) / 2.0;
        double ring = 3.5;
        return java.util.List.of(
                new double[] {aLo, aHi, rLo, rHi, top - 5, top - 4},
                new double[] {a - ring / r, a + ring / r, r - ring, r + ring, top - 4, dHi});
    }

    @Override
    RoutePart part(int x, int d, int z, double r, double a) {
        int dx = x - cx;
        int dz = z - cz;
        int ring = Math.max(Math.abs(dx), Math.abs(dz));
        if (d == top - 5) {
            return dx * dx + dz * dz <= 30 ? RoutePart.CAP : RoutePart.NONE;
        }
        if (ring > 2) {
            return RoutePart.NONE;
        }
        if (dx == lx && dz == lz && d >= top && d <= bottom) {
            return ladder;
        }
        if (ring == 2) {
            boolean door = (d >= top - 2 && d <= top) || (d >= bottom - 2 && d <= bottom);
            // Doors: the middle three blocks of each side but the ladder's.
            boolean ladderSide = (lx != 0 && dx == 2 * lx) || (lz != 0 && dz == 2 * lz);
            boolean middle = Math.abs(dx) <= 1 || Math.abs(dz) <= 1;
            if (door && middle && !ladderSide) {
                return RoutePart.OPENING;
            }
            return RoutePart.STEM;
        }
        // Inside the ring.
        if (d <= top - 4 || d == top + 1 || d >= bottom + 1) {
            return RoutePart.STEM;
        }
        return RoutePart.OPENING;
    }
}
