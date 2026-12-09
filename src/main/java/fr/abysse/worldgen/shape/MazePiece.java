package fr.abysse.worldgen.shape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * A three-dimensional labyrinth carved in the rock of the Great Fault (layer 3).
 *
 * <p>Local frame: {@code s} along the wall (in the walking direction), {@code q} into the rock,
 * levels going down. Cells are 4×4 blocks with 2-wide corridors and 2-thick walls; a level is 3
 * rows of air over 2 rows of rock, so levels are 5 m apart. Each level is a connected maze
 * (randomised depth-first search, then a few loops and sometimes a room) and one or two ladder
 * shafts lead down to the next one, so the way down is always reachable and no dead end needs
 * more than one level (5 m) of climbing. No straight corridor is longer than {@link #MAX_RUN}
 * cells (20 blocks). The entrance is at level 0 on the near side, the exit on the last level at the
 * far side, both in the row nearest the void.
 */
final class MazePiece extends RoutePiece {
    static final int CELL = 4;
    static final int PITCH = 5;
    static final int MAX_RUN = 5;

    final double aA;
    final int sigma;
    final double qBase;
    final int top;
    final int ns;
    final int nq;
    final int nl;
    final boolean[][][] openS;
    final boolean[][][] openQ;
    final boolean[][][] room;
    /** Shafts: {level, i, j, ladderX, ladderZ, supportX, supportZ}. */
    final List<int[]> shafts = new ArrayList<>();
    private final RoutePart[] ladderParts;

    /**
     * @param aA    angle of local s = 0
     * @param sigma +1 if s grows with the angle, -1 otherwise
     * @param qBase radius of local q = 0
     * @param top   feet depth of level 0
     */
    MazePiece(Frame frame, double aA, int sigma, double qBase, int top, int ns, int nq, int nl, SplittableRandom random) {
        this.aA = aA;
        this.sigma = sigma;
        this.qBase = qBase;
        this.top = top;
        this.ns = ns;
        this.nq = nq;
        this.nl = nl;
        this.openS = new boolean[nl][ns][nq];
        this.openQ = new boolean[nl][ns][nq];
        this.room = new boolean[nl][ns][nq];
        for (int level = 0; level < nl; level++) {
            for (int attempt = 0; attempt < 200; attempt++) {
                carveLevel(level, random, attempt < 100);
                if (maxRun(level) <= MAX_RUN) {
                    break;
                }
            }
        }
        for (int level = 0; level + 1 < nl; level++) {
            int count = 1 + (ns * nq >= 24 && random.nextInt(2) == 0 ? 1 : 0);
            List<Integer> used = new ArrayList<>();
            while (used.size() < count) {
                int cell = random.nextInt(ns * nq);
                if (!used.contains(cell)) {
                    used.add(cell);
                    addShaft(frame, level, cell / nq, cell % nq);
                }
            }
        }
        this.ladderParts = new RoutePart[shafts.size()];
        for (int k = 0; k < shafts.size(); k++) {
            int[] shaft = shafts.get(k);
            ladderParts[k] = RoutePart.ladderFacingAwayFrom(shaft[5] - shaft[3], shaft[6] - shaft[4]);
        }
        double sMin = -1.0;
        double sMax = CELL * ns + 1.0;
        double a0 = aA + sigma * sMin / qBase;
        double a1 = aA + sigma * sMax / qBase;
        this.aLo = Math.min(a0, a1);
        this.aHi = Math.max(a0, a1);
        this.rLo = qBase - 0.5;
        this.rHi = qBase + CELL * nq + 0.5;
        this.dLo = top - 3;
        this.dHi = bottom() + 2;
    }

    /** Feet depth of the last level (the exit). */
    int bottom() {
        return top + PITCH * (nl - 1);
    }

    /** Local s of the entrance (just outside the box). */
    static double entryS() {
        return -1.0;
    }

    double exitS() {
        return CELL * ns + 1.0;
    }

    /** Local q of the entrance and exit: middle of the corridor of the first row. */
    static double doorQ() {
        return 2.0;
    }

    /** Angle of local s. */
    double angleAt(double s) {
        return aA + sigma * s / qBase;
    }

    /** Length of corridor actually walked, roughly: along every level once and a half. */
    double walkLength() {
        return CELL * ns * nl * 1.5;
    }

    // ---------------------------------------------------------------- generation

    private void carveLevel(int level, SplittableRandom random, boolean limitRuns) {
        for (int i = 0; i < ns; i++) {
            java.util.Arrays.fill(openS[level][i], false);
            java.util.Arrays.fill(openQ[level][i], false);
            java.util.Arrays.fill(room[level][i], false);
        }
        boolean[][] seen = new boolean[ns][nq];
        // Iterative depth-first search; each stack entry: {i, j, direction of arrival, run length}.
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        int si = random.nextInt(ns);
        int sj = random.nextInt(nq);
        seen[si][sj] = true;
        stack.push(new int[] {si, sj, -1, 0});
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] cur = stack.peek();
            List<Integer> options = new ArrayList<>(4);
            for (int dir = 0; dir < 4; dir++) {
                int ni = cur[0] + steps[dir][0];
                int nj = cur[1] + steps[dir][1];
                if (ni >= 0 && ni < ns && nj >= 0 && nj < nq && !seen[ni][nj]) {
                    options.add(dir);
                }
            }
            if (options.isEmpty()) {
                stack.pop();
                continue;
            }
            if (limitRuns && cur[2] >= 0 && cur[3] >= MAX_RUN - 2 && options.size() > 1) {
                options.remove(Integer.valueOf(cur[2]));
            }
            int dir = options.get(random.nextInt(options.size()));
            int ni = cur[0] + steps[dir][0];
            int nj = cur[1] + steps[dir][1];
            open(level, cur[0], cur[1], ni, nj);
            seen[ni][nj] = true;
            stack.push(new int[] {ni, nj, dir, dir == cur[2] ? cur[3] + 1 : 1});
        }
        // Loops: a few extra openings, as long as they make no long straight corridor.
        int loops = ns * nq / 6;
        for (int k = 0; k < loops; k++) {
            int i = random.nextInt(ns);
            int j = random.nextInt(nq);
            boolean alongS = random.nextBoolean();
            if (alongS && i + 1 < ns && !openS[level][i][j]) {
                openS[level][i][j] = true;
                if (maxRun(level) > MAX_RUN) {
                    openS[level][i][j] = false;
                }
            } else if (!alongS && j + 1 < nq && !openQ[level][i][j]) {
                openQ[level][i][j] = true;
                if (maxRun(level) > MAX_RUN) {
                    openQ[level][i][j] = false;
                }
            }
        }
        // Sometimes a room of 2×2 cells.
        if (ns >= 3 && nq >= 2 && random.nextInt(3) == 0) {
            int i = random.nextInt(ns - 1);
            int j = random.nextInt(nq - 1);
            room[level][i][j] = true;
            openS[level][i][j] = true;
            openS[level][i][j + 1] = true;
            openQ[level][i][j] = true;
            openQ[level][i + 1][j] = true;
        }
    }

    private void open(int level, int i, int j, int ni, int nj) {
        if (ni != i) {
            openS[level][Math.min(i, ni)][j] = true;
        } else {
            openQ[level][i][Math.min(j, nj)] = true;
        }
    }

    /** Longest straight line of connected cells on a level. */
    int maxRun(int level) {
        int best = 1;
        for (int j = 0; j < nq; j++) {
            int run = 1;
            for (int i = 0; i + 1 < ns; i++) {
                run = openS[level][i][j] ? run + 1 : 1;
                best = Math.max(best, run);
            }
        }
        for (int i = 0; i < ns; i++) {
            int run = 1;
            for (int j = 0; j + 1 < nq; j++) {
                run = openQ[level][i][j] ? run + 1 : 1;
                best = Math.max(best, run);
            }
        }
        return best;
    }

    private void addShaft(Frame frame, int level, int i, int j) {
        double s = CELL * i + 2.0;
        double q = CELL * j + 2.0;
        double a = angleAt(s);
        double r = qBase + q;
        int x = frame.blockX(a, r);
        int z = frame.blockZ(a, r);
        int[][] axes = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int[] chosen = frame.radialAxis(a, false);
        for (int[] axis : axes) {
            int sx = x + axis[0];
            int sz = z + axis[1];
            double sa = frame.angle(sx, sz);
            double sr = frame.radius(sx, sz);
            double ls = localS(sa);
            double lq = sr - qBase;
            if (!air(ls, lq, level) && !air(ls, lq, level + 1) && inBox(ls, lq)) {
                chosen = axis;
                break;
            }
        }
        shafts.add(new int[] {level, i, j, x, z, x + chosen[0], z + chosen[1]});
    }

    // ---------------------------------------------------------------- shape

    double localS(double a) {
        return sigma * (a - aA) * qBase;
    }

    private boolean inBox(double s, double q) {
        return s >= 0 && s < CELL * ns && q >= 0 && q < CELL * nq;
    }

    /** Whether local point (s, q) is in a corridor or room of {@code level} (shafts aside). */
    boolean air(double s, double q, int level) {
        if (!inBox(s, q)) {
            return false;
        }
        int i = (int) Math.floor(s / CELL);
        int j = (int) Math.floor(q / CELL);
        double ls = s - CELL * i;
        double lq = q - CELL * j;
        boolean corS = ls >= 1 && ls < 3;
        boolean corQ = lq >= 1 && lq < 3;
        if (corS && corQ) {
            return true;
        }
        if (corQ) {
            if (ls >= 3) {
                return i + 1 < ns ? openS[level][i][j] : level == nl - 1 && j == 0;
            }
            if (ls < 1) {
                return i > 0 ? openS[level][i - 1][j] : level == 0 && j == 0;
            }
        }
        if (corS) {
            if (lq >= 3) {
                return j + 1 < nq && openQ[level][i][j];
            }
            if (lq < 1) {
                return j > 0 && openQ[level][i][j - 1];
            }
        }
        for (int ri = Math.max(0, i - 1); ri <= i; ri++) {
            for (int rj = Math.max(0, j - 1); rj <= j; rj++) {
                if (room[level][ri][rj] && s >= CELL * ri + 1 && s < CELL * ri + 7 && q >= CELL * rj + 1 && q < CELL * rj + 7) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    RoutePart part(int x, int d, int z, double r, double a) {
        for (int k = 0; k < shafts.size(); k++) {
            int[] shaft = shafts.get(k);
            int f = top + PITCH * shaft[0];
            if (d >= f && d <= f + PITCH) {
                if (x == shaft[3] && z == shaft[4]) {
                    return ladderParts[k];
                }
                if (x == shaft[5] && z == shaft[6]) {
                    return RoutePart.SUPPORT;
                }
            }
        }
        double s = localS(a);
        double q = r - qBase;
        if (!inBox(s, q)) {
            return RoutePart.NONE;
        }
        int dd = d - top;
        if (dd < -3 || d > dHi) {
            return RoutePart.NONE;
        }
        if (dd == -3) {
            return RoutePart.FLOOR;
        }
        int level = Math.floorDiv(dd + 2, PITCH);
        int rel = dd - PITCH * level;
        if (rel <= 0 && air(s, q, level)) {
            return RoutePart.AIR;
        }
        return RoutePart.FLOOR;
    }

    @Override
    RouteDress dress(int x, int d, int z, double r, double a, Frame frame) {
        if (RouteDress.zone(top) != RouteDress.GREAT_FAULT) {
            return RouteDress.NONE;
        }
        double s = localS(a);
        double q = r - qBase;
        int dd = d - top;
        if (dd < -2) {
            return RouteDress.NONE;
        }
        int level = Math.floorDiv(dd + 2, PITCH);
        int rel = dd - PITCH * level;
        long hash = RouteDress.block(Double.doubleToLongBits(aA) + top, x, d, z);
        if (rel == -1 && !air(s, q, level)
                && (air(s + 1, q, level) || air(s - 1, q, level) || air(s, q + 1, level) || air(s, q - 1, level))) {
            // Marks the explorers chiselled at eye height to find their way back.
            return Math.floorMod(hash, 14L) == 0 ? RouteDress.MARK : RouteDress.NONE;
        }
        if (rel == 0 && air(s, q, level)) {
            int k = (int) Math.floorMod(hash, 90L);
            return k == 0 ? RouteDress.BURNT_TORCH : k == 1 ? RouteDress.SKULL : RouteDress.NONE;
        }
        return RouteDress.NONE;
    }

    /** Whether the exit can be reached from the entrance (breadth-first search over cells and shafts). */
    boolean solvable() {
        boolean[][][] seen = new boolean[nl][ns][nq];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {0, 0, 0});
        seen[0][0][0] = true;
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            int l = c[0];
            int i = c[1];
            int j = c[2];
            if (l == nl - 1 && i == ns - 1 && j == 0) {
                return true;
            }
            List<int[]> next = new ArrayList<>();
            if (i + 1 < ns && openS[l][i][j]) {
                next.add(new int[] {l, i + 1, j});
            }
            if (i > 0 && openS[l][i - 1][j]) {
                next.add(new int[] {l, i - 1, j});
            }
            if (j + 1 < nq && openQ[l][i][j]) {
                next.add(new int[] {l, i, j + 1});
            }
            if (j > 0 && openQ[l][i][j - 1]) {
                next.add(new int[] {l, i, j - 1});
            }
            for (int[] shaft : shafts) {
                if (shaft[0] == l && shaft[1] == i && shaft[2] == j) {
                    next.add(new int[] {l + 1, i, j});
                }
            }
            for (int[] n : next) {
                if (!seen[n[0]][n[1]][n[2]]) {
                    seen[n[0]][n[1]][n[2]] = true;
                    queue.add(n);
                }
            }
        }
        return false;
    }
}
