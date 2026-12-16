package fr.abysse.worldgen.shape;

import fr.abysse.worldgen.shape.HouseBuilder.House;
import fr.abysse.worldgen.shape.HouseBuilder.Sink;
import fr.abysse.worldgen.shape.RingCity.Line;
import fr.abysse.worldgen.shape.RingCity.Place;
import fr.abysse.worldgen.shape.RingCity.Resident;
import fr.abysse.worldgen.shape.RingCity.Sign;
import fr.abysse.worldgen.shape.RingCity.Spot;
import fr.abysse.worldgen.shape.RingTerrain.District;
import fr.abysse.worldgen.shape.RingTerrain.Summit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The great buildings of Orth, drawn by hand: the square of the East with its fountain and engraved map,
 * the descent platform (a round tower on a pillar over the void, its bridge and golden dome), the guild,
 * the relic market, the forge, the inn, the orphanage, the museum, the avenue, the tunnel, the road and
 * the port with its lighthouse, the windmills of the summits, the walls of the South and the houses on
 * stilts over the hole. The civic buildings are drawn in the frame of the civic axis: {@code a} across,
 * {@code b} out from the rim (local directions 0 out, 1 towards +a, 2 in towards the hole, 3 towards -a).
 */
final class OrthLandmarks {
    private static final int G = RingTerrain.RIM_TOP;
    private static final int OUT = 0;
    private static final int PLUS_A = 1;
    private static final int IN = 2;
    private static final int MINUS_A = 3;

    private final RingCity city;
    private final RingTerrain ring;
    private final AbyssLocation location;
    private final int f;

    private OrthLandmarks(RingCity city) {
        this.city = city;
        this.ring = city.ring;
        this.location = city.location;
        this.f = ring.facing();
    }

    static void build(RingCity city) {
        new OrthLandmarks(city).run();
    }

    private void run() {
        square();
        platform();
        guild();
        market();
        inn();
        forge();
        orphanage();
        museum();
        avenue();
        tunnel();
        port();
        lighthouse();
        mills();
        walls();
        stilts();
        viewpoints();
    }

    // ------------------------------------------------------------------ the civic frame

    int dir(int local) {
        return (f + local) & 3;
    }

    int[] w(int a, int b) {
        return ring.world(a, b);
    }

    /** A sink in the civic frame; never touches the trench down to the trailhead. */
    final class C {
        final Sink sink;

        C(Sink sink) {
            this.sink = sink;
        }

        void put(int a, int y, int b, int code) {
            int[] p = w(a, b);
            if (ring.rampFloor(p[0], p[1], null) != Integer.MIN_VALUE) {
                return;
            }
            sink.put(p[0], y, p[1], code);
        }

        void put(int a, int y, int b, OrthPart part) {
            put(a, y, b, part.code());
        }

        void put(int a, int y, int b, OrthPart part, int variant, int local) {
            put(a, y, b, part.code(variant, dir(local)));
        }

        void put(int a, int y, int b, OrthPart part, int variant) {
            put(a, y, b, part.code(variant, 0));
        }

        void fill(int a0, int b0, int a1, int b1, int y0, int y1, int code) {
            for (int a = a0; a <= a1; a++) {
                for (int b = b0; b <= b1; b++) {
                    for (int y = y0; y <= y1; y++) {
                        put(a, y, b, code);
                    }
                }
            }
        }
    }

    private void civic(int a0, int b0, int a1, int b1, boolean solid, Consumer<C> draw) {
        int[] p = w(a0, b0);
        int[] q = w(a1, b1);
        city.piece(p[0], p[1], q[0], q[1], solid, sink -> draw.accept(new C(sink)));
    }

    /** Feet position {x, y, z} at a column of the civic frame. */
    private int[] feet(int a, int b, int y) {
        int[] p = w(a, b);
        return new int[] {p[0], y, p[1]};
    }

    private Place place(String id, int a0, int b0, int a1, int b1, int y0, int y1, int[] entry) {
        int[] p = w(a0, b0);
        int[] q = w(a1, b1);
        Place place = new Place(id, new int[] {Math.min(p[0], q[0]), y0, Math.min(p[1], q[1])},
                new int[] {Math.max(p[0], q[0]), y1, Math.max(p[1], q[1])}, entry);
        city.places.add(place);
        return place;
    }

    /** A house of the centre drawn by {@link HouseBuilder} on a box of the civic frame, its front on a local side. */
    private House civicHouse(int a0, int b0, int a1, int b1, int localFront, int storeys, int roof, long salt) {
        int[] p = w(a0, b0);
        int[] q = w(a1, b1);
        House house = new House(Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.max(p[0], q[0]), Math.max(p[1], q[1]),
                dir(localFront), G, HouseBuilder.NORMAL, District.EAST, HouseBuilder.mix(city.seed + salt));
        house.storeys = storeys;
        house.roof = roof;
        house.turret = false;
        int[] door = RingCity.wallColumn(house, 0, house.width() / 2);
        house.doorX = door[0];
        house.doorZ = door[1];
        house.doorDir = house.front;
        return house;
    }

    private void drawHouse(House house, boolean solid) {
        city.piece(house.x0, house.z0, house.x1, house.z1, solid, sink -> HouseBuilder.draw(house, sink, city::built));
    }

    /** A standing name board in front of a door, and the banner of the place above it. */
    private void nameBoard(String id, int a, int b, int localFacing) {
        int[] p = w(a, b);
        int d = dir(localFacing);
        city.signPost(p[0], G, p[1], new Sign(RingCity.rotation(RingTerrain.dx(d), RingTerrain.dz(d)), false,
                List.of(Line.literal(""), Line.of("abysse.place." + id), Line.literal(""), Line.literal(""))));
    }

    private void banner(String id, int a, int y, int b, int localFacing) {
        int[] p = w(a, b);
        city.fix(p[0], y, p[1], OrthPart.BANNER.code(0, dir(localFacing)), new RingCity.Banner(id));
    }

    // ------------------------------------------------------------------ the square

    private void square() {
        civic(-30, 1, 30, 40, false, c -> {
            // The map engraved in coloured concrete: the hole, the town by quarter, the mountain, the sea.
            int mb = 10;
            double scale = (RingTerrain.LAND_MAX * ring.scale() + 60.0) / 7.5;
            for (int da = -8; da <= 8; da++) {
                for (int db = -8; db <= 8; db++) {
                    double d = Math.hypot(da, db);
                    if (d > 7.9) {
                        continue;
                    }
                    double wx = (da * RingTerrain.dx(dir(PLUS_A)) + db * RingTerrain.dx(dir(OUT))) * scale;
                    double wz = (da * RingTerrain.dz(dir(PLUS_A)) + db * RingTerrain.dz(dir(OUT))) * scale;
                    double r = Math.hypot(wx, wz);
                    double angle = Math.atan2(wz, wx);
                    int colour;
                    if (r < city.rim) {
                        colour = 15;
                    } else if (r < ring.foot(angle)) {
                        District q = ring.district(angle);
                        colour = q == District.SOUTH ? 12 : q == District.EAST ? 14 : q == District.NORTH ? 1 : 6;
                    } else if (r < ring.ridgeOuter(angle)) {
                        colour = 7;
                    } else if (r < ring.coast(angle)) {
                        colour = 13;
                    } else {
                        colour = 3;
                    }
                    c.put(da, G, mb + db, OrthPart.MOSAIC.code(colour >> 2, colour & 3));
                }
            }
            // You are here, in gold, and the avenue in white.
            int here = (int) Math.round((city.rim + 20.0) / scale);
            for (int db = here; db <= 7; db++) {
                c.put(0, G, mb + db, OrthPart.MOSAIC.code(0, 0));
            }
            c.put(0, G, mb + here, OrthPart.GOLD);
            // The fountain: a round basin, a column, water falling from a bowl.
            int fb = 26;
            for (int da = -5; da <= 5; da++) {
                for (int db = -5; db <= 5; db++) {
                    double d = Math.hypot(da, db);
                    if (d > 4.6) {
                        continue;
                    }
                    if (d > 3.6) {
                        c.put(da, G + 1, fb + db, OrthPart.SLAB_TOP);
                        c.put(da, G, fb + db, OrthPart.CHISELED);
                    } else {
                        c.put(da, G, fb + db, OrthPart.WATER);
                        c.put(da, G - 1, fb + db, OrthPart.POLISHED);
                    }
                }
            }
            for (int y = G; y <= G + 3; y++) {
                c.put(0, y, fb, OrthPart.QUARTZ_PILLAR);
            }
            for (int da = -1; da <= 1; da++) {
                for (int db = -1; db <= 1; db++) {
                    if (da != 0 || db != 0) {
                        c.put(da, G + 4, fb + db, OrthPart.SLAB_TOP);
                    }
                }
            }
            c.put(0, G + 4, fb, OrthPart.WATER);
            // Benches round the fountain, trees and lamps at the corners.
            for (int k = -1; k <= 1; k += 2) {
                for (int db = -1; db <= 1; db++) {
                    c.put(k * 8, G + 1, fb + db, OrthPart.WOOD_STAIR, 1, k < 0 ? MINUS_A : PLUS_A);
                }
                for (int da = -1; da <= 1; da++) {
                    c.put(da, G + 1, fb + k * 8, OrthPart.WOOD_STAIR, 1, k < 0 ? IN : OUT);
                }
                for (int tb : new int[] {8, 34}) {
                    tree(c, k * 21, tb, 5, 0);
                }
                for (int lb : new int[] {3, 20, 38}) {
                    lamp(c, k * 28, lb);
                }
            }
            for (int la = -18; la <= 18; la += 12) {
                lamp(c, la, 39);
            }
        });
        // Spawn of the square: on the map's edge, looking at the guild.
        city.squareFeet = feet(0, 3, G + 1);
        city.squareYaw = yaw(dir(OUT));
        place("square", -30, 0, 30, 40, G - 2, G + 12, city.squareFeet);
    }

    /** Minecraft yaw (degrees) of a horizontal direction. */
    static int yawTo(double dx, double dz) {
        return (int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)));
    }

    static float yaw(int dir) {
        return switch (dir & 3) {
            case 0 -> 180.0F;
            case 1 -> -90.0F;
            case 2 -> 0.0F;
            default -> 90.0F;
        };
    }

    private void tree(C c, int a, int b, int height, int kind) {
        c.put(a, G, b, OrthPart.GRASS);
        for (int y = G + 1; y <= G + height; y++) {
            c.put(a, y, b, OrthPart.TRUNK.code(kind == 1 ? 1 : 0, 0));
        }
        for (int y = G + height - 1; y <= G + height + 2; y++) {
            int r = y == G + height + 2 ? 1 : 2;
            for (int da = -r; da <= r; da++) {
                for (int db = -r; db <= r; db++) {
                    if ((da != 0 || db != 0 || y > G + height) && !(Math.abs(da) == r && Math.abs(db) == r)) {
                        c.put(a + da, y, b + db, OrthPart.LEAVES.code(kind == 1 ? 1 : kind == 3 ? 3 : 0, 0));
                    }
                }
            }
        }
    }

    private void lamp(C c, int a, int b) {
        for (int y = G + 1; y <= G + 3; y++) {
            c.put(a, y, b, OrthPart.FENCE.code(1, 0));
        }
        c.put(a, G + 4, b, OrthPart.LANTERN);
    }

    // ------------------------------------------------------------------ the descent platform

    private void platform() {
        // Centre of the tower: 24 blocks inside the rim, on the axis.
        int tb = -1;
        while (tb > -80) {
            int[] p = w(0, tb);
            if (location.distance(p[0] + 0.5, p[1] + 0.5) <= city.rim - 24.0) {
                break;
            }
            tb--;
        }
        final int cb = tb;
        final int radius = 7;
        int[] centre = w(0, cb);
        double cx = centre[0] + 0.5;
        double cz = centre[1] + 0.5;
        // The pillar goes down into the void until it would touch a route.
        int bottom = 40;
        while (bottom < G - 10 && city.shape.routes().mayTouch(centre[0] - 6, centre[1] - 6, centre[0] + 6, centre[1] + 6, 64 - G, 64 - bottom + 10)) {
            bottom += 4;
        }
        final int pillarFoot = bottom;
        int top = G + 30;
        city.piece(centre[0] - 10, centre[1] - 10, centre[0] + 10, centre[1] + 10, true, sink -> {
            for (int dx = -10; dx <= 10; dx++) {
                for (int dz = -10; dz <= 10; dz++) {
                    int x = centre[0] + dx;
                    int z = centre[1] + dz;
                    double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
                    // Pillar, its foot tapering to a point, its head widening under the deck.
                    for (int y = pillarFoot - 8; y < G; y++) {
                        double r = y < pillarFoot ? 4.0 * (y - pillarFoot + 8) / 8.0 : y >= G - 7 ? 4.0 + (y - (G - 7)) * 0.5 : 4.0;
                        if (d <= r) {
                            sink.put(x, y, z, (y & 7) == 0 ? OrthPart.CHISELED.code() : OrthPart.WALL.code());
                        }
                    }
                    if (d <= radius + 0.5) {
                        sink.put(x, G, z, d < 2.5 ? OrthPart.MOSAIC.code(1, 0) : OrthPart.DECK.code());
                    }
                    // The walls of the tower: pale stone with brass bands, arched openings.
                    if (d > radius - 1.0 && d <= radius + 0.5) {
                        for (int y = G + 1; y <= top; y++) {
                            int code = (y - G) % 8 == 0 ? OrthPart.CUT_COPPER.code(0, 0) : OrthPart.PLASTER.code(0, 0);
                            int level = (y - G - 1) % 8;
                            int ox = RingTerrain.dx(dir(OUT));
                            int oz = RingTerrain.dz(dir(OUT));
                            int along = dx * ox + dz * oz;
                            int across = Math.abs(dx * oz - dz * ox);
                            if (y < G + 8) {
                                if (along > 0 && across <= 1 && level <= 3) {
                                    code = OrthPart.AIR.code();
                                }
                            } else if ((Math.abs(dx) <= 1 || Math.abs(dz) <= 1) && level >= 2 && level <= 4) {
                                code = OrthPart.WINDOW.code();
                            }
                            sink.put(x, y, z, code);
                        }
                    } else if (d <= radius - 1.0) {
                        for (int y = G + 1; y <= top; y++) {
                            sink.put(x, y, z, (y - G) % 8 == 0 && d > 1.5 ? OrthPart.PLANKS.code(1, 0) : OrthPart.AIR.code());
                        }
                    }
                    // Balcony rings with brass rails.
                    for (int ry : new int[] {G + 8, G + 16, G + 24}) {
                        if (d > radius + 0.5 && d <= radius + 2.5) {
                            sink.put(x, ry, z, OrthPart.CUT_COPPER.code(0, 0));
                            sink.put(x, ry - 1, z, OrthPart.STAIR_TOP.code(0, 0));
                            if (d > radius + 1.5) {
                                sink.put(x, ry + 1, z, OrthPart.COPPER_BARS.code());
                            }
                        }
                    }
                    // The golden dome and its spire.
                    for (int dy = 0; dy <= radius + 1; dy++) {
                        double r = Math.sqrt(Math.max(0.0, (radius + 0.6) * (radius + 0.6) - dy * dy));
                        if (d <= r && d > r - 1.4) {
                            sink.put(x, top + 1 + dy, z, dy % 3 == 2 ? OrthPart.COPPER.code(0, 0) : OrthPart.GOLD.code());
                        }
                    }
                }
            }
            // Ladders up the floors, against the side away from the bridge.
            int[] l = w(0, cb - radius + 2);
            for (int y = G + 1; y <= top - 1; y++) {
                sink.put(l[0], y, l[1], OrthPart.LADDER.code(0, dir(OUT)));
            }
            for (int y = top + radius + 1; y <= top + radius + 7; y++) {
                sink.put(centre[0], y, centre[1], y < top + radius + 5 ? OrthPart.GOLD.code() : OrthPart.END_ROD.code());
            }
            for (int y = G + 1; y <= G + 7; y += 6) {
                sink.put(centre[0], y + 5, centre[1], OrthPart.HANGING_LANTERN.code());
            }
        });
        // The long bridge from the square to the tower: red carpet, golden posts and brass rails.
        civic(-3, cb + radius - 1, 3, 0, true, c -> {
            for (int b = cb + radius - 1; b <= 0; b++) {
                for (int a = -3; a <= 3; a++) {
                    c.put(a, G, b, OrthPart.DECK);
                    c.put(a, G - 1, b, Math.abs(a) == 3 ? OrthPart.STAIR_TOP.code(0, dir(Integer.signum(a) > 0 ? MINUS_A : PLUS_A)) : OrthPart.TIMBER.code(1, (dir(OUT) & 1) == 0 ? 2 : 1));
                    if (Math.abs(a) <= 1) {
                        c.put(a, G + 1, b, OrthPart.CARPET, 1);
                    }
                    if (Math.abs(a) == 3) {
                        boolean post = Math.floorMod(b, 4) == 0;
                        c.put(a, G + 1, b, post ? OrthPart.GOLD.code() : OrthPart.COPPER_BARS.code());
                        if (post) {
                            c.put(a, G + 2, b, OrthPart.LANTERN);
                        }
                    }
                }
            }
        });
        city.platformEnd = new int[] {centre[0], G + 1, centre[1]};
        int[] p = w(-radius - 3, cb - radius - 3);
        int[] q = w(radius + 3, 0);
        city.places.add(new Place("platform", new int[] {Math.min(p[0], q[0]), G - 4, Math.min(p[1], q[1])},
                new int[] {Math.max(p[0], q[0]), top + 16, Math.max(p[1], q[1])}, feet(0, -1, G + 1)));
        int[] s = w(5, 1);
        city.signPost(s[0], G, s[1], new Sign(RingCity.rotation(RingTerrain.dx(dir(OUT)), RingTerrain.dz(dir(OUT))), false,
                List.of(Line.literal(""), Line.of("abysse.place.platform"), Line.of("abysse.sign.layer_one"), Line.literal(""))));
    }

    // ------------------------------------------------------------------ the guild

    private void guild() {
        double[][] towers = {{-25, 64, 8.2, 46}, {-37, 57, 4.6, 26}, {-13, 57, 5.2, 32}, {-36, 73, 4.6, 22}, {-14, 73, 4.6, 28}};
        civic(-42, 46, -8, 78, true, c -> {
            // The hall in front, light stone with big arched windows.
            int h0 = 47;
            int h1 = 56;
            int a0 = -40;
            int a1 = -10;
            for (int a = a0; a <= a1; a++) {
                for (int b = h0; b <= h1; b++) {
                    boolean edge = a == a0 || a == a1 || b == h0 || b == h1;
                    for (int y = G + 1; y <= G + 14; y++) {
                        int code;
                        if (!edge) {
                            code = y == G + 7 && (a < -31 || a > -19) ? OrthPart.PLANKS.code(1, 0) : OrthPart.AIR.code();
                        } else if (y == G + 1) {
                            code = OrthPart.SOCLE.code(0, 0);
                        } else if (y == G + 14) {
                            code = OrthPart.CUT_COPPER.code(3, 0);
                        } else {
                            int along = b == h0 || b == h1 ? a - a0 : b - h0;
                            boolean window = along % 4 >= 1 && along % 4 <= 2 && y >= G + 3 && y <= G + 11 && !(b == h1 && a > -33 && a < -17);
                            code = window ? (y == G + 11 ? OrthPart.STAIR_TOP.code(0, 0) : OrthPart.GLASS.code()) : OrthPart.PLASTER.code(3, 0);
                        }
                        c.put(a, y, b, code);
                    }
                    c.put(a, G, b, edge ? OrthPart.SOCLE.code(0, 0) : OrthPart.POLISHED.code());
                    if (edge) {
                        c.put(a, G + 15, b, OrthPart.PARAPET);
                    } else {
                        c.put(a, G + 14, b, OrthPart.SMOOTH_STONE);
                    }
                }
            }
            // The doors under an arch, facing the square.
            for (int a = -26; a <= -24; a++) {
                for (int y = G + 1; y <= G + 4; y++) {
                    c.put(a, y, h0, OrthPart.AIR);
                }
                c.put(a, G + 5, h0, OrthPart.CHISELED);
            }
            c.put(-26, G + 1, h0, OrthPart.DOOR_LOWER, 1, IN);
            c.put(-26, G + 2, h0, OrthPart.DOOR_UPPER, 1, IN);
            c.put(-24, G + 1, h0, OrthPart.DOOR_LOWER, 1, IN);
            c.put(-24, G + 2, h0, OrthPart.DOOR_UPPER, 1, IN);
            for (int a = -27; a <= -23; a++) {
                c.put(a, G, h0 - 1, OrthPart.STAIR.code(0, dir(OUT)));
            }
            // Inside: a long table, lecterns, bookshelves, the master's desk.
            for (int b = h0 + 3; b <= h1 - 2; b++) {
                c.put(-25, G + 1, b, OrthPart.WOOD_SLAB_TOP, 1);
                c.put(-27, G + 1, b, OrthPart.WOOD_STAIR, 1, PLUS_A);
                c.put(-23, G + 1, b, OrthPart.WOOD_STAIR, 1, MINUS_A);
            }
            for (int a = a0 + 1; a <= a1 - 1; a += 2) {
                c.put(a, G + 1, h1 - 1, OrthPart.BOOKSHELF);
                c.put(a, G + 2, h1 - 1, OrthPart.BOOKSHELF);
            }
            c.put(-34, G + 1, h0 + 2, OrthPart.LECTERN, 0, IN);
            c.put(-16, G + 1, h0 + 2, OrthPart.CARTOGRAPHY);
            c.put(-38, G + 1, h1 - 2, OrthPart.BED_HEAD, 2, OUT);
            c.put(-38, G + 1, h1 - 3, OrthPart.BED_FOOT, 2, OUT);
            for (int a = -35; a <= -15; a += 10) {
                c.put(a, G + 12, (h0 + h1) / 2, OrthPart.CHAIN);
                c.put(a, G + 11, (h0 + h1) / 2, OrthPart.HANGING_LANTERN);
            }
            // The whistle, the emblem of the guild, in gold on the great tower above the hall.
            for (int y = G + 18; y <= G + 26; y++) {
                c.put(-25, y, 55, OrthPart.GOLD);
            }
            for (int a = -26; a <= -24; a++) {
                c.put(a, G + 27, 55, OrthPart.GOLD);
                c.put(a, G + 29, 55, OrthPart.GOLD);
            }
            c.put(-26, G + 28, 55, OrthPart.GOLD);
            c.put(-24, G + 28, 55, OrthPart.GOLD);
            c.put(-25, G + 18, 54, OrthPart.CHAIN);
        });
        for (double[] t : towers) {
            int[] p = w((int) t[0], (int) t[1]);
            roundTower(p[0] + 0.5, p[1] + 0.5, t[2], G, G + (int) t[3], 3, 2, true);
        }
        int[] door = feet(-25, 46, G + 1);
        place("guild", -42, 46, -8, 78, G - 1, G + 70, door);
        nameBoard("guild", -21, 45, IN);
        banner("guild", -28, G + 5, 46, IN);
        banner("guild", -22, G + 5, 46, IN);
        city.spots.add(new Spot("guild_master", feet(-25, 50, G + 1), feet(-37, 53, G + 1)));
    }

    /**
     * A round tower of light stone with arched windows and a conical roof of green copper (or another
     * palette), a finial on top. Its floors are reached by a ladder.
     */
    private void roundTower(double cx, double cz, double radius, int ground, int top, int roofGroup, int roofVariant, boolean door) {
        int r = (int) Math.ceil(radius + 2);
        int ix = (int) Math.floor(cx);
        int iz = (int) Math.floor(cz);
        city.piece(ix - r, iz - r, ix + r, iz + r, true, sink -> {
            for (int x = ix - r; x <= ix + r; x++) {
                for (int z = iz - r; z <= iz + r; z++) {
                    double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
                    if (d <= radius) {
                        boolean wall = d > radius - 1.2;
                        sink.put(x, ground, z, OrthPart.POLISHED.code());
                        for (int y = ground + 1; y <= top; y++) {
                            int code;
                            if (!wall) {
                                code = (y - ground) % 7 == 0 ? OrthPart.PLANKS.code(1, 0) : OrthPart.AIR.code();
                            } else if (y <= ground + 2) {
                                code = OrthPart.SOCLE.code(0, 0);
                            } else if (y == top) {
                                code = OrthPart.CUT_COPPER.code(3, 0);
                            } else {
                                int level = (y - ground) % 7;
                                double ang = Math.atan2(z + 0.5 - cz, x + 0.5 - cx);
                                boolean opening = level >= 2 && level <= 4 && Math.abs(Math.sin(ang * 3.0)) < 0.25 && y > ground + 6;
                                code = opening ? (level == 4 ? OrthPart.STAIR_TOP.code(0, 0) : OrthPart.GLASS.code()) : OrthPart.PLASTER.code(3, 0);
                            }
                            sink.put(x, y, z, code);
                        }
                    }
                    // The cone: one ring of stairs a block up for each block in, facing the axis.
                    double rr = radius + 1.0;
                    for (int layer = 0; rr - layer > 0.2; layer++) {
                        double outer = rr - layer;
                        if (d <= outer && d > outer - 1.15) {
                            int dx = (int) Math.round(cx - (x + 0.5));
                            int dz = (int) Math.round(cz - (z + 0.5));
                            int facing = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? 1 : 3) : (dz > 0 ? 2 : 0);
                            OrthPart stair = roofGroup == 3 ? OrthPart.ROOF_B_STAIR : OrthPart.ROOF_A_STAIR;
                            sink.put(x, top + 1 + layer, z, stair.code(roofVariant, facing));
                        }
                    }
                }
            }
            int peak = top + (int) Math.ceil(radius + 1.0);
            sink.put(ix, peak, iz, OrthPart.ROOF_B_FULL.code(3, 0));
            sink.put(ix, peak + 1, iz, OrthPart.LIGHTNING_ROD.code());
            // A ladder against the inner wall.
            int lx = ix + (int) Math.floor(radius - 2.0);
            for (int y = ground + 1; y < top; y++) {
                sink.put(lx, y, iz, OrthPart.LADDER.code(0, 3));
            }
        });
    }

    // ------------------------------------------------------------------ the relic market

    private void market() {
        int a0 = -62;
        int a1 = -36;
        int b0 = 3;
        int b1 = 23;
        civic(a0, b0, a1, b1, true, c -> {
            for (int a = a0; a <= a1; a++) {
                for (int b = b0; b <= b1; b++) {
                    boolean edgeA = a == a0 || a == a1;
                    boolean edgeB = b == b0 || b == b1;
                    boolean post = (edgeA || edgeB) && (a - a0) % 4 == 0 && (b - b0) % 4 == 0;
                    c.put(a, G, b, OrthPart.POLISHED);
                    if (post) {
                        for (int y = G + 1; y <= G + 6; y++) {
                            c.put(a, y, b, OrthPart.TRUNK.code(3, 0));
                        }
                    }
                    if (edgeA || edgeB) {
                        c.put(a, G + 7, b, OrthPart.TIMBER.code(1, edgeA ? axisB() : axisA()));
                    }
                    // A glass roof on timber ribs, pitched along the hall.
                    int layer = Math.min(Math.min(b - b0, b1 - b) / 3, 3);
                    int y = G + 8 + layer;
                    boolean rib = (a - a0) % 4 == 0;
                    c.put(a, y, b, rib ? OrthPart.TIMBER.code(1, axisB()) : OrthPart.GLASS.code());
                    int next = Math.min(Math.min(b + 1 - b0, b1 - b - 1) / 3, 3);
                    int prev = Math.min(Math.min(b - 1 - b0, b1 - b + 1) / 3, 3);
                    if (next > layer || prev > layer) {
                        c.put(a, y + 1, b, rib ? OrthPart.TIMBER.code(1, 0) : OrthPart.GLASS.code());
                    }
                }
            }
            // Coloured stalls in two rows, awnings of wool, goods.
            int n = 0;
            for (int sa = a0 + 3; sa <= a1 - 4; sa += 6) {
                for (int sb : new int[] {b0 + 4, b1 - 6}) {
                    int colour = n++ & 3;
                    for (int da = 0; da < 4; da++) {
                        c.put(sa + da, G + 1, sb, OrthPart.WOOD_SLAB_TOP, 1);
                        c.put(sa + da, G + 4, sb + 1, OrthPart.WOOL, colour);
                        c.put(sa + da, G + 4, sb, OrthPart.WOOL, colour);
                    }
                    for (int da : new int[] {0, 3}) {
                        for (int y = G + 1; y <= G + 3; y++) {
                            c.put(sa + da, y, sb + 2, OrthPart.FENCE.code(1, 0));
                        }
                    }
                    c.put(sa + 1, G + 2, sb, OrthPart.FLOWER_POT.code(colour, 0));
                    c.put(sa + 2, G + 2, sb, OrthPart.CANDLE.code(colour, 0));
                    c.put(sa, G + 1, sb + 2, OrthPart.BARREL);
                    c.put(sa + 3, G + 1, sb + 2, OrthPart.CHEST.code(0, dir(IN)));
                    c.put(sa + 1, G + 1, sb + 2, OrthPart.CARPET, colour);
                }
            }
            for (int a = a0 + 2; a <= a1 - 2; a += 8) {
                c.put(a, G + 6, (b0 + b1) / 2, OrthPart.HANGING_LANTERN);
            }
            c.put(a1 - 2, G + 1, b1 - 2, OrthPart.BED_HEAD, 3, OUT);
            c.put(a1 - 2, G + 1, b1 - 3, OrthPart.BED_FOOT, 3, OUT);
        });
        int[] entry = feet(-35, 13, G + 1);
        place("market", a0, b0, a1, b1, G - 1, G + 14, entry);
        nameBoard("market", -34, 9, PLUS_A);
        banner("market", -36, G + 5, 3, IN);
        city.spots.add(new Spot("appraiser", feet(-48, 13, G + 1), feet(-38, 20, G + 1)));
    }

    int axisA() {
        return (dir(PLUS_A) & 1) == 0 ? 2 : 1;
    }

    int axisB() {
        return (dir(OUT) & 1) == 0 ? 2 : 1;
    }

    // ------------------------------------------------------------------ the inn

    private void inn() {
        House inn = civicHouse(-62, 26, -36, 40, PLUS_A, 3, HouseBuilder.GABLE, 0x1A1);
        inn.plaster = 1;
        inn.roofColours = new int[] {0, 0};
        drawHouse(inn, true);
        civic(-35, 26, -31, 40, false, c -> {
            // The terrace: tables, chairs, a fence and lanterns.
            for (int b = 26; b <= 40; b++) {
                c.put(-31, G + 1, b, b == 33 ? OrthPart.AIR.code() : OrthPart.FENCE.code(1, 0));
            }
            for (int b = 28; b <= 38; b += 5) {
                c.put(-33, G + 1, b, OrthPart.FENCE.code(1, 0));
                c.put(-33, G + 2, b, OrthPart.WOOD_SLAB.code(1, 0));
                c.put(-34, G + 1, b, OrthPart.WOOD_STAIR, 1, MINUS_A);
                c.put(-32, G + 1, b, OrthPart.WOOD_STAIR, 1, PLUS_A);
                c.put(-33, G + 1, b + 1, OrthPart.BARREL);
            }
            for (int b : new int[] {26, 40}) {
                for (int y = G + 1; y <= G + 3; y++) {
                    c.put(-31, y, b, OrthPart.FENCE.code(1, 0));
                }
                c.put(-31, G + 4, b, OrthPart.LANTERN);
            }
            // Inside: the counter and the brewing.
            for (int b = 28; b <= 31; b++) {
                c.put(-40, G + 2, b, OrthPart.WOOD_SLAB_TOP, 1);
            }
            c.put(-40, G + 3, 29, OrthPart.BREWING);
            c.put(-41, G + 2, 28, OrthPart.BARREL);
            c.put(-41, G + 2, 30, OrthPart.BARREL);
        });
        int[] d = feet(-35, 33, G + 1);
        int[] sign = w(-35, 31);
        city.fix(sign[0], G + 4, sign[1], OrthPart.HANGING_SIGN.code(0, dir(PLUS_A)), new Sign(0, true,
                List.of(Line.literal("🍺"), Line.of("abysse.place.inn"), Line.literal(""), Line.literal(""))));
        place("inn", -62, 26, -31, 40, G - 1, G + 24, d);
        banner("inn", -35, G + 6, 29, PLUS_A);
        city.spots.add(new Spot("innkeeper", feet(-42, 30, G + 2), feet(-55, 36, G + 2 + inn.first)));
    }

    // ------------------------------------------------------------------ the forge

    private void forge() {
        int a0 = 36;
        int a1 = 52;
        int b0 = 3;
        int b1 = 19;
        civic(a0, b0, a1, b1, true, c -> {
            int top = G + 8;
            for (int a = a0; a <= a1; a++) {
                for (int b = b0; b <= b1; b++) {
                    boolean edge = a == a0 || a == a1 || b == b0 || b == b1;
                    boolean open = a == a0 && b > b0 && b < b1 && (b - b0) % 4 != 0;
                    c.put(a, G, b, OrthPart.SOCLE.code(1, 0));
                    for (int y = G + 1; y < top; y++) {
                        int code = !edge || open && y <= G + 5 ? OrthPart.AIR.code()
                                : open && y == G + 6 ? OrthPart.STAIR_TOP.code(0, dir(PLUS_A)) : y <= G + 2 ? OrthPart.SOCLE.code(1, 0) : OrthPart.BRICKS.code();
                        c.put(a, y, b, code);
                    }
                    // A low hipped roof of dark slate.
                    int layer = Math.min(Math.min(a - a0, a1 - a), Math.min(b - b0, b1 - b)) / 2;
                    c.put(a, top + layer, b, layer >= 3 ? OrthPart.ROOF_B_FULL.code(2, 0) : OrthPart.ROOF_B_SLAB.code(2, 0));
                    for (int y = top; y < top + layer; y++) {
                        c.put(a, y, b, OrthPart.BRICKS);
                    }
                }
            }
            // Two massive chimneys smoking for good, the hearth with its lava glow.
            for (int[] ch : new int[][] {{a1 - 3, b0 + 3}, {a1 - 3, b1 - 3}}) {
                for (int da = -1; da <= 1; da++) {
                    for (int db = -1; db <= 1; db++) {
                        for (int y = G + 1; y <= G + 22; y++) {
                            boolean core = da == 0 && db == 0;
                            int code;
                            if (core && y <= G + 1) {
                                code = OrthPart.LAVA.code();
                            } else if (core && y <= G + 3) {
                                code = OrthPart.AIR.code();
                            } else if (core && y == G + 21) {
                                code = OrthPart.HAY.code();
                            } else if (core && y == G + 22) {
                                code = OrthPart.CAMPFIRE.code(1, 0);
                            } else if (!core && y == G + 22) {
                                code = OrthPart.AIR.code();
                            } else if (y <= G + 3 && da == -1 && db == 0) {
                                code = OrthPart.IRON_BARS.code();
                            } else {
                                code = OrthPart.BRICKS.code();
                            }
                            c.put(ch[0] + da, y, ch[1] + db, code);
                        }
                        c.put(ch[0] + da, G, ch[1] + db, OrthPart.MAGMA);
                    }
                }
            }
            c.put(a1 - 6, G + 1, (b0 + b1) / 2, OrthPart.BLAST_FURNACE, 0, MINUS_A);
            c.put(a1 - 6, G + 1, (b0 + b1) / 2 + 1, OrthPart.LAVA_CAULDRON);
            c.put(a1 - 6, G + 1, (b0 + b1) / 2 - 1, OrthPart.SMITHING);
            c.put(a0 + 3, G + 1, b0 + 4, OrthPart.GRINDSTONE, 0, MINUS_A);
            c.put(a0 + 3, G + 1, b1 - 4, OrthPart.STONECUTTER, 0, MINUS_A);
            c.put(a1 - 1, G + 1, (b0 + b1) / 2 + 3, OrthPart.BED_HEAD, 1, IN);
            c.put(a1 - 1, G + 1, (b0 + b1) / 2 + 4, OrthPart.BED_FOOT, 1, IN);
            c.put(a1 - 2, G + 1, (b0 + b1) / 2 + 5, OrthPart.CHEST.code(0, dir(MINUS_A)));
            for (int b = b0 + 4; b <= b1 - 4; b += 4) {
                c.put((a0 + a1) / 2, top - 2, b, OrthPart.HANGING_LANTERN);
            }
            // Anvils outside, under the eyes of the square.
            for (int b = b0 + 3; b <= b1 - 3; b += 5) {
                c.put(a0 - 2, G + 1, b, OrthPart.ANVIL, 0, OUT);
            }
            c.put(a0 - 2, G + 1, b0 + 5, OrthPart.CAULDRON);
        });
        place("forge", a0 - 3, b0, a1, b1, G - 1, G + 24, feet(a0 - 1, 11, G + 1));
        nameBoard("forge", a0 - 4, 8, MINUS_A);
        banner("forge", a0 - 1, G + 6, 4, MINUS_A);
        city.spots.add(new Spot("smith", feet(a0 + 2, 11, G + 1), feet(a1 - 2, 15, G + 1)));
    }

    // ------------------------------------------------------------------ the orphanage

    private void orphanage() {
        int a0 = 36;
        int a1 = 64;
        int b0 = 24;
        int b1 = 52;
        List<House> wings = new ArrayList<>();
        wings.add(civicHouse(a0, b0, a0 + 6, 36, MINUS_A, 3, HouseBuilder.GABLE, 0x0F1));
        wings.add(civicHouse(a0, 40, a0 + 6, b1, MINUS_A, 3, HouseBuilder.GABLE, 0x0F2));
        wings.add(civicHouse(a1 - 6, b0, a1, b1, PLUS_A, 3, HouseBuilder.GABLE, 0x0F3));
        wings.add(civicHouse(a0 + 7, b0, a1 - 7, b0 + 6, IN, 3, HouseBuilder.GABLE, 0x0F4));
        wings.add(civicHouse(a0 + 7, b1 - 6, a1 - 7, b1, OUT, 3, HouseBuilder.GABLE, 0x0F5));
        for (House wing : wings) {
            wing.plaster = 1;
            wing.socle = 0;
            wing.roofColours = new int[] {0, 0};
            drawHouse(wing, true);
        }
        // The passage under an arch into the courtyard, the courtyard with its bell, laundry and a tree.
        civic(a0, 37, a1 - 7, b1 - 7, false, c -> {
            for (int b = 37; b <= 39; b++) {
                for (int a = a0; a <= a0 + 6; a++) {
                    for (int y = G + 1; y <= G + 4; y++) {
                        c.put(a, y, b, OrthPart.AIR);
                    }
                    c.put(a, G, b, OrthPart.PAVING.code(2, 0));
                    for (int y = G + 5; y <= G + 9; y++) {
                        c.put(a, y, b, y == G + 5 ? OrthPart.STAIR_TOP.code(0, 0) : OrthPart.PLASTER.code(1, 0));
                    }
                }
            }
            for (int a = a0 + 7; a <= a1 - 7; a++) {
                for (int b = b0 + 7; b <= b1 - 7; b++) {
                    c.put(a, G, b, (a + b) % 5 == 0 ? OrthPart.PAVING.code(2, 0) : OrthPart.GRASS.code());
                }
            }
            int ca = (a0 + a1) / 2;
            int cb = (b0 + b1) / 2;
            c.put(ca, G + 1, cb, OrthPart.WALL);
            c.put(ca, G + 2, cb, OrthPart.BELL, 0, IN);
            for (int a = ca + 3; a <= ca + 6; a++) {
                c.put(a, G + 4, cb - 3, OrthPart.STRING);
                c.put(a, G + 3, cb - 3, OrthPart.CLOTH.code(a & 3, (a >> 2) & 3));
            }
            c.put(ca + 2, G + 1, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 2, G + 2, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 2, G + 3, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 2, G + 4, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 7, G + 1, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 7, G + 2, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 7, G + 3, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca + 7, G + 4, cb - 3, OrthPart.FENCE.code(1, 0));
            c.put(ca - 4, G + 1, cb + 3, OrthPart.CAKE);
            c.put(ca - 3, G + 1, cb + 3, OrthPart.WOOD_STAIR, 1, IN);
            tree(c, ca - 4, cb - 3, 4, 1);
        });
        place("orphanage", a0, b0, a1, b1, G - 1, G + 26, feet(a0 - 1, 38, G + 1));
        nameBoard("orphanage", a0 - 2, 35, MINUS_A);
        banner("orphanage", a0 - 1, G + 6, 41, MINUS_A);
        city.spots.add(new Spot("matron", feet((a0 + a1) / 2, (b0 + b1) / 2 + 2, G + 1), feet(a0 + 3, 30, G + 1)));
    }

    // ------------------------------------------------------------------ the museum

    private void museum() {
        int a0 = 10;
        int a1 = 36;
        int b0 = 50;
        int b1 = 72;
        int top = G + 12;
        civic(a0, b0 - 4, a1, b1, true, c -> {
            for (int a = a0; a <= a1; a++) {
                for (int b = b0; b <= b1; b++) {
                    boolean edge = a == a0 || a == a1 || b == b0 || b == b1;
                    c.put(a, G, b, edge ? OrthPart.SOCLE.code(0, 0) : ((a + b) & 1) == 0 ? OrthPart.SMOOTH_QUARTZ.code() : OrthPart.POLISHED.code());
                    for (int y = G + 1; y <= top; y++) {
                        int code;
                        if (!edge) {
                            code = OrthPart.AIR.code();
                        } else if (y == top) {
                            code = OrthPart.SMOOTH_QUARTZ.code();
                        } else if (y == G + 1) {
                            code = OrthPart.SOCLE.code(0, 0);
                        } else {
                            int along = b == b0 || b == b1 ? a - a0 : b - b0;
                            boolean window = along % 5 == 2 && y >= G + 6 && y <= G + 9 && b != b0;
                            code = window ? OrthPart.GLASS.code() : y == G + 10 ? OrthPart.STAIR_TOP.code(0, 0) : OrthPart.PLASTER.code(0, 0);
                        }
                        c.put(a, y, b, code);
                    }
                    if (!edge) {
                        c.put(a, top, b, OrthPart.SMOOTH_QUARTZ);
                    }
                    if (edge) {
                        c.put(a, top + 1, b, OrthPart.SLAB);
                    }
                }
            }
            // The portico: columns of quartz under a pediment, steps up.
            for (int a = a0 + 3; a <= a1 - 3; a++) {
                for (int b = b0 - 3; b < b0; b++) {
                    c.put(a, G, b, OrthPart.SMOOTH_QUARTZ);
                    boolean column = (a - a0 - 3) % 4 == 0 && b == b0 - 3;
                    for (int y = G + 1; y <= G + 9; y++) {
                        c.put(a, y, b, column ? OrthPart.QUARTZ_PILLAR.code() : OrthPart.AIR.code());
                    }
                    c.put(a, G + 10, b, OrthPart.SMOOTH_QUARTZ);
                }
                c.put(a, G, b0 - 4, OrthPart.STAIR.code(0, dir(OUT)));
            }
            int ma = (a0 + a1) / 2;
            for (int a = ma - 1; a <= ma + 1; a++) {
                for (int y = G + 1; y <= G + 5; y++) {
                    c.put(a, y, b0, y <= G + 4 ? OrthPart.AIR.code() : OrthPart.CHISELED.code());
                }
            }
            c.put(ma, G + 1, b0, OrthPart.DOOR_LOWER, 3, IN);
            c.put(ma, G + 2, b0, OrthPart.DOOR_UPPER, 3, IN);
            // The copper dome on a drum.
            int cb = (b0 + b1) / 2;
            int[] centre = w(ma, cb);
            double cx = centre[0] + 0.5;
            double cz = centre[1] + 0.5;
            for (int a = ma - 9; a <= ma + 9; a++) {
                for (int b = cb - 9; b <= cb + 9; b++) {
                    int[] p = w(a, b);
                    double d = Math.hypot(p[0] + 0.5 - cx, p[1] + 0.5 - cz);
                    if (d <= 8.5 && d > 7.3) {
                        for (int y = top + 1; y <= top + 3; y++) {
                            c.put(a, y, b, y == top + 2 && (a + b) % 3 == 0 ? OrthPart.GLASS.code() : OrthPart.PLASTER.code(0, 0));
                        }
                    }
                    if (d < 7.3) {
                        c.put(a, top, b, OrthPart.AIR);
                    }
                    for (int dy = 0; dy <= 9; dy++) {
                        double r = Math.sqrt(Math.max(0.0, 8.6 * 8.6 - dy * dy));
                        if (d <= r && d > r - 1.4) {
                            c.put(a, top + 4 + dy, b, OrthPart.COPPER.code(2, 0));
                        }
                    }
                }
            }
            c.put(ma, top + 14, cb, OrthPart.LIGHTNING_ROD);
            // Display cases and the curator's bed in a corner.
            for (int a = a0 + 4; a <= a1 - 4; a += 4) {
                for (int b : new int[] {b0 + 5, b1 - 5}) {
                    c.put(a, G + 1, b, OrthPart.SMOOTH_QUARTZ);
                    c.put(a, G + 2, b, OrthPart.GLASS);
                }
            }
            c.put(a1 - 2, G + 1, b1 - 2, OrthPart.BED_HEAD, 2, OUT);
            c.put(a1 - 2, G + 1, b1 - 3, OrthPart.BED_FOOT, 2, OUT);
            c.put(a0 + 2, G + 1, b1 - 2, OrthPart.LECTERN, 0, IN);
            for (int a = a0 + 4; a <= a1 - 4; a += 6) {
                c.put(a, top - 1, cb, OrthPart.HANGING_LANTERN);
            }
        });
        // Sixteen frames on the side walls, facing into the room.
        for (int b = b0 + 3; b <= b1 - 3 && city.frames.size() < 16; b += 2) {
            int[] left = feet(a0 + 1, b, G + 3);
            int[] right = feet(a1 - 1, b, G + 3);
            city.frames.add(new int[] {left[0], left[1], left[2], dir(PLUS_A)});
            if (city.frames.size() < 16) {
                city.frames.add(new int[] {right[0], right[1], right[2], dir(MINUS_A)});
            }
        }
        int ma = (a0 + a1) / 2;
        place("museum", a0, b0 - 4, a1, b1, G - 1, top + 16, feet(ma, b0 - 5, G + 1));
        nameBoard("museum", ma + 3, b0 - 5, IN);
        banner("museum", ma - 2, G + 6, b0 - 3, IN);
        city.spots.add(new Spot("curator", feet(ma, b0 + 8, G + 1), feet(a1 - 3, b1 - 3, G + 1)));
    }

    // ------------------------------------------------------------------ the avenue

    private void avenue() {
        civic(-5, 41, 5, 79, false, c -> {
            for (int b = 41; b <= 79; b++) {
                for (int a = -5; a <= 5; a++) {
                    c.put(a, G, b, Math.abs(a) <= 1 ? OrthPart.PAVING.code(2, 0) : Math.abs(a) == 5 ? OrthPart.POLISHED.code() : OrthPart.PAVING.code(0, 0));
                }
                if (b % 10 == 4) {
                    lamp(c, -5, b);
                    lamp(c, 5, b);
                }
            }
        });
    }

    // ------------------------------------------------------------------ the tunnel and the road

    private void tunnel() {
        int footB = ring.footB();
        int portalB = ring.portalB();
        int headB = ring.headB();
        civic(-4, footB - 1, 4, portalB + 1, true, c -> {
            for (int b = footB - 1; b <= portalB + 1; b++) {
                int g = (int) Math.floor(ring.axisHeight(b));
                boolean inside = ring.tunnel(b);
                for (int a = -4; a <= 4; a++) {
                    if (!inside) {
                        continue;
                    }
                    int abs = Math.abs(a);
                    if (abs <= 2) {
                        c.put(a, g, b, OrthPart.PAVING.code(abs == 0 ? 2 : 0, 0));
                        for (int y = g + 1; y <= g + 5; y++) {
                            c.put(a, y, b, abs == 2 && y == g + 5 ? OrthPart.STAIR_TOP.code(0, dir(a > 0 ? MINUS_A : PLUS_A)) : OrthPart.AIR.code());
                        }
                        c.put(a, g + 6, b, OrthPart.WALL);
                    } else if (abs == 3) {
                        for (int y = g; y <= g + 5; y++) {
                            c.put(a, y, b, OrthPart.WALL);
                        }
                    }
                }
                if (inside && Math.floorMod(b, 8) == 0) {
                    c.put(0, g + 5, b, OrthPart.HANGING_LANTERN);
                }
                // The mouths: a frame of chiselled stone.
                if (b == footB || b == portalB - 1) {
                    for (int a = -3; a <= 3; a++) {
                        c.put(a, g + 6, b, OrthPart.CHISELED);
                        c.put(a, g + 7, b, OrthPart.WALL);
                    }
                    for (int y = g + 1; y <= g + 5; y++) {
                        c.put(-3, y, b, OrthPart.CHISELED);
                        c.put(3, y, b, OrthPart.CHISELED);
                    }
                }
            }
        });
        // The paved road from the tunnel down to the quay, with lamps.
        civic(-3, portalB, 3, headB + 2, false, c -> {
            for (int b = portalB; b <= headB + 2; b++) {
                for (int a = -2; a <= 2; a++) {
                    int[] p = w(a, b);
                    int g = ring.top(p[0], p[1], (x, z) -> 40);
                    c.put(a, g, b, Math.abs(a) == 2 ? OrthPart.COBBLE.code() : OrthPart.PAVING.code(1, 0));
                }
                if (Math.floorMod(b, 16) == 0) {
                    int[] p = w(3, b);
                    int g = ring.top(p[0], p[1], (x, z) -> 40);
                    for (int y = g + 1; y <= g + 3; y++) {
                        c.put(3, y, b, OrthPart.FENCE.code(1, 0));
                    }
                    c.put(3, g + 4, b, OrthPart.LANTERN);
                }
            }
        });
        city.tunnelInner = feet(0, footB - 2, (int) Math.floor(ring.axisHeight(footB - 2)) + 1);
        int[] q = w(0, headB);
        city.tunnelOuter = new int[] {q[0], RingTerrain.QUAY + 1, q[1]};
        place("tunnel", -6, footB - 4, 6, portalB + 2, RingTerrain.QUAY - 2, RingTerrain.FOOT_TOP + 12, city.tunnelInner);
        int[] s = w(-4, footB - 3);
        city.signPost(s[0], (int) Math.floor(ring.axisHeight(footB - 3)), s[1], new Sign(RingCity.rotation(-RingTerrain.dx(dir(OUT)), -RingTerrain.dz(dir(OUT))), false,
                List.of(Line.literal(""), Line.of("abysse.place.tunnel"), Line.of("abysse.sign.port_by_tunnel"), Line.literal(""))));
    }

    // ------------------------------------------------------------------ the port

    private void port() {
        double[] cove = ring.cove();
        double radius = ring.coveRadius();
        int headB = ring.headB();
        // The quay edge round the inner half of the cove: stone face, bollards, lamps.
        int span = (int) Math.ceil(radius + RingTerrain.QUAY_BAND + 2);
        int cx = (int) Math.floor(cove[0]);
        int cz = (int) Math.floor(cove[1]);
        city.piece(cx - span, cz - span, cx + span, cz + span, false, sink -> {
            for (int x = cx - span; x <= cx + span; x++) {
                for (int z = cz - span; z <= cz + span; z++) {
                    int top = ring.top(x, z, (p, q) -> 40);
                    if (top != RingTerrain.QUAY) {
                        continue;
                    }
                    double d = Math.hypot(x + 0.5 - cove[0], z + 0.5 - cove[1]);
                    boolean edge = ring.inCove(x + 1, z) || ring.inCove(x - 1, z) || ring.inCove(x, z + 1) || ring.inCove(x, z - 1);
                    sink.put(x, top, z, edge ? OrthPart.CHISELED.code() : OrthPart.PAVING.code(1, 0));
                    for (int y = 52; y < top && edge; y++) {
                        sink.put(x, y, z, OrthPart.WALL.code());
                    }
                    long h = city.hash(x, z, 61);
                    if (edge && (h & 7) == 0) {
                        sink.put(x, top + 1, z, OrthPart.FENCE.code(1, 0));
                    } else if (!edge && d < radius + 4 && (h & 31) == 1) {
                        sink.put(x, top + 1, z, (h & 32) == 0 ? OrthPart.BARREL.code() : OrthPart.HAY.code());
                    }
                }
            }
        });
        // Three jetties into the cove, and boats moored along them.
        int[] head = w(0, headB);
        double toward = Math.atan2(cove[1] - (head[1] + 0.5), cove[0] - (head[0] + 0.5));
        for (int j = -1; j <= 1; j++) {
            double a = toward + j * 0.55;
            double sx = cove[0] - Math.cos(a) * (radius - 1.0);
            double sz = cove[1] - Math.sin(a) * (radius - 1.0);
            jetty(sx, sz, a, 22, j);
        }
        // Fisher houses and warehouses on the quay, facing the water.
        int placed = 0;
        for (int i = 0; i < 24 && placed < 9; i++) {
            // From the middle of the quay outwards, one side then the other, so both arms get houses.
            int step = i / 2 + 1;
            double a = toward + Math.PI + (i % 2 == 0 ? step : -step) * 0.12;
            double r = radius + 9.0;
            int hx = (int) Math.floor(cove[0] + Math.cos(a) * r);
            int hz = (int) Math.floor(cove[1] + Math.sin(a) * r);
            int front = RingTerrain.cardinal(a + Math.PI);
            int width = placed % 3 == 2 ? 9 : 6;
            int depth = placed % 3 == 2 ? 8 : 6;
            int[] box = box(hx, hz, front, width, depth);
            if (!flat(box, RingTerrain.QUAY) || ring.onRoad(hx, hz, RingTerrain.ROAD_HALF + 4) || overlaps(box)) {
                continue;
            }
            House house = new House(box[0], box[1], box[2], box[3], front, RingTerrain.QUAY, HouseBuilder.FISHER, District.EAST,
                    HouseBuilder.mix(city.seed + 0x9017L + i));
            int[] door = RingCity.wallColumn(house, 0, house.width() / 2);
            house.doorX = door[0];
            house.doorZ = door[1];
            house.doorDir = front;
            if (placed == 0) {
                house.storeys = 3;
                house.roofColours = new int[] {1, 0};
                int[] e = {door[0] + RingTerrain.dx(front), RingTerrain.QUAY + 1, door[1] + RingTerrain.dz(front)};
                city.places.add(new Place("harbour", new int[] {box[0], RingTerrain.QUAY - 1, box[1]}, new int[] {box[2], RingTerrain.QUAY + 20, box[3]}, e));
                int[] inside = RingCity.wallColumn(house, 0, house.width() / 2);
                int ix = inside[0] - RingTerrain.dx(front) * 2;
                int iz = inside[1] - RingTerrain.dz(front) * 2;
                city.spots.add(new Spot("harbour_master", e, new int[] {ix, RingTerrain.QUAY + 2 + house.first, iz}));
                city.fix(e[0] + RingTerrain.dx((front + 1) & 3), RingTerrain.QUAY + 4, e[2] + RingTerrain.dz((front + 1) & 3),
                        OrthPart.BANNER.code(0, front), new RingCity.Banner("harbour"));
            }
            drawHouse(house, true);
            claimed.add(box);
            placed++;
        }
    }

    private final List<int[]> claimed = new ArrayList<>();

    private boolean overlaps(int[] box) {
        for (int[] o : claimed) {
            if (box[0] <= o[2] + 1 && box[2] >= o[0] - 1 && box[1] <= o[3] + 1 && box[3] >= o[1] - 1) {
                return true;
            }
        }
        return false;
    }

    /** Axis-aligned box {x0, z0, x1, z1} of a house whose front middle is near (x, z), facing a direction. */
    private static int[] box(int x, int z, int front, int width, int depth) {
        int ux = RingTerrain.dx((front + 1) & 3);
        int uz = RingTerrain.dz((front + 1) & 3);
        int vx = -RingTerrain.dx(front);
        int vz = -RingTerrain.dz(front);
        int ax = x - ux * (width / 2);
        int az = z - uz * (width / 2);
        int bx = ax + ux * (width - 1) + vx * (depth - 1);
        int bz = az + uz * (width - 1) + vz * (depth - 1);
        return new int[] {Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz)};
    }

    private boolean flat(int[] box, int ground) {
        for (int x = box[0]; x <= box[2]; x++) {
            for (int z = box[1]; z <= box[3]; z++) {
                if (ring.top(x, z, (p, q) -> 40) != ground) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A plank jetty on posts going out over the water, a boat beside it. */
    private void jetty(double sx, double sz, double angle, int length, int salt) {
        double ux = Math.cos(angle);
        double uz = Math.sin(angle);
        int minX = (int) Math.floor(Math.min(sx, sx + ux * length)) - 6;
        int maxX = (int) Math.ceil(Math.max(sx, sx + ux * length)) + 6;
        int minZ = (int) Math.floor(Math.min(sz, sz + uz * length)) - 6;
        int maxZ = (int) Math.ceil(Math.max(sz, sz + uz * length)) + 6;
        city.piece(minX, minZ, maxX, maxZ, false, sink -> {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    double px = x + 0.5 - sx;
                    double pz = z + 0.5 - sz;
                    double along = px * ux + pz * uz;
                    double lateral = -px * uz + pz * ux;
                    if (along >= 0 && along <= length && Math.abs(lateral) <= 1.5) {
                        sink.put(x, RingTerrain.QUAY, z, OrthPart.DECK.code());
                        if (Math.abs(lateral) > 0.8 && ((int) along) % 4 == 0) {
                            for (int y = 50; y < RingTerrain.QUAY; y++) {
                                sink.put(x, y, z, OrthPart.TRUNK.code(2, 0));
                            }
                            sink.put(x, RingTerrain.QUAY + 1, z, OrthPart.FENCE.code(1, 0));
                            if (((int) along) % 8 == 0) {
                                sink.put(x, RingTerrain.QUAY + 2, z, OrthPart.LANTERN.code());
                            }
                        }
                    }
                    // A boat moored on one side: a hull of planks, a mast with a furled sail.
                    double bl = along - length * 0.55;
                    double bt = lateral - 3.5 * (salt == 0 ? 1 : -salt);
                    if (Math.abs(bl) <= 4.0 && Math.abs(bt) <= 1.2 - Math.max(0.0, Math.abs(bl) - 2.5) * 0.6) {
                        boolean rim = Math.abs(bt) > 0.5 || Math.abs(bl) > 3.0;
                        sink.put(x, RingTerrain.SEA - 1, z, OrthPart.PLANKS.code(0, 0));
                        sink.put(x, RingTerrain.SEA, z, rim ? OrthPart.PLANKS.code(1, 0) : OrthPart.AIR.code());
                        if (rim) {
                            sink.put(x, RingTerrain.SEA + 1, z, OrthPart.WOOD_SLAB.code(1, 0));
                        }
                        if (Math.abs(bl) < 0.5 && Math.abs(bt) < 0.5) {
                            for (int y = RingTerrain.SEA; y <= RingTerrain.SEA + 6; y++) {
                                sink.put(x, y, z, OrthPart.FENCE.code(0, 0));
                            }
                            sink.put(x, RingTerrain.SEA + 5, z, OrthPart.WOOL.code(0, 0));
                        }
                    }
                }
            }
        });
    }

    private void lighthouse() {
        double[] p = ring.lighthousePoint();
        int x0 = (int) Math.floor(p[0]);
        int z0 = (int) Math.floor(p[1]);
        int ground = ring.top(x0, z0, (a, b) -> 40);
        int top = ground + 22;
        city.piece(x0 - 5, z0 - 5, x0 + 5, z0 + 5, true, sink -> {
            for (int x = x0 - 5; x <= x0 + 5; x++) {
                for (int z = z0 - 5; z <= z0 + 5; z++) {
                    double d = Math.hypot(x - x0, z - z0);
                    int g = ring.top(x, z, (a, b) -> 40);
                    if (d <= 3.6) {
                        for (int y = Math.min(g, ground) - 3; y <= ground; y++) {
                            sink.put(x, y, z, OrthPart.WALL.code());
                        }
                        for (int y = ground + 1; y <= top; y++) {
                            boolean wall = d > 2.4;
                            int band = ((y - ground) / 4) & 1;
                            sink.put(x, y, z, !wall ? OrthPart.AIR.code() : OrthPart.MOSAIC.code(band == 0 ? 0 : 3, band == 0 ? 0 : 2));
                        }
                    }
                    if (d <= 4.6) {
                        sink.put(x, top + 1, z, OrthPart.SMOOTH_STONE.code());
                        if (d > 3.6) {
                            sink.put(x, top + 2, z, OrthPart.IRON_BARS.code());
                        }
                    }
                    if (d <= 2.6) {
                        for (int y = top + 2; y <= top + 4; y++) {
                            sink.put(x, y, z, d > 1.6 ? OrthPart.GLASS.code() : OrthPart.AIR.code());
                        }
                        sink.put(x, top + 5, z, OrthPart.COPPER.code(1, 0));
                    }
                    if (d <= 1.6) {
                        sink.put(x, top + 6, z, OrthPart.COPPER.code(1, 0));
                    }
                }
            }
            sink.put(x0, top + 2, z0, OrthPart.SEA_LANTERN.code());
            sink.put(x0, top + 3, z0, OrthPart.GLOWSTONE.code());
            sink.put(x0, top + 7, z0, OrthPart.LIGHTNING_ROD.code());
            for (int y = ground + 1; y <= top; y++) {
                sink.put(x0 + 1, y, z0, OrthPart.LADDER.code(0, 3));
            }
            sink.put(x0 - 3, ground + 1, z0, OrthPart.DOOR_LOWER.code(0, 3));
            sink.put(x0 - 3, ground + 2, z0, OrthPart.DOOR_UPPER.code(0, 3));
        });
    }

    // ------------------------------------------------------------------ windmills

    private void mills() {
        Summit nearest = null;
        double best = Double.MAX_VALUE;
        for (Summit summit : ring.summits()) {
            double off = Math.abs(RingTerrain.wrap(summit.angle() - ring.eastAngle()));
            if (off < best) {
                best = off;
                nearest = summit;
            }
            mill(summit, false);
        }
        if (nearest != null) {
            mill(nearest, true);
        }
    }

    /**
     * A tall tapering stone tower, a conical roof of wood, a door towards the town, four cloth sails on a hub
     * facing the sea (the sails are an entity placed at generation).
     */
    private void mill(Summit summit, boolean named) {
        double[] c = ring.summitCentre(summit);
        int x0 = (int) Math.floor(c[0]);
        int z0 = (int) Math.floor(c[1]);
        int g = summit.floor();
        int out = RingTerrain.cardinal(summit.angle());
        int in = (out + 2) & 3;
        int height = 13;
        if (named) {
            int[] door = {x0 + RingTerrain.dx(in) * 4, g + 1, z0 + RingTerrain.dz(in) * 4};
            city.places.add(new Place("mill", new int[] {x0 - 5, g - 1, z0 - 5}, new int[] {x0 + 5, g + 24, z0 + 5}, door));
            city.spots.add(new Spot("miller", door, new int[] {x0, g + 1, z0}));
            // Along the crest beside the mill (tangent to the ring), far enough to see it whole with its sails.
            double tx = -Math.sin(summit.angle());
            double tz = Math.cos(summit.angle());
            city.viewpoints.put("mill", new int[] {(int) Math.floor(c[0] + tx * 18), g + 3, (int) Math.floor(c[1] + tz * 18), yawTo(-tx, -tz)});
            return;
        }
        city.sails.add(new int[] {x0 + RingTerrain.dx(out) * 3, g + height - 3, z0 + RingTerrain.dz(out) * 3, out});
        city.piece(x0 - 5, z0 - 5, x0 + 5, z0 + 5, true, sink -> {
            for (int x = x0 - 5; x <= x0 + 5; x++) {
                for (int z = z0 - 5; z <= z0 + 5; z++) {
                    double d = Math.hypot(x - x0, z - z0);
                    for (int y = g - 3; y <= g + height; y++) {
                        double r = y <= g ? 3.4 : 3.4 - (y - g) * 0.08;
                        if (d > r) {
                            continue;
                        }
                        boolean wall = d > r - 1.1;
                        long h = city.hash(x, z, y);
                        int code;
                        if (y <= g) {
                            code = OrthPart.SOCLE.code((int) (h & 1), 0);
                        } else if (!wall) {
                            code = (y - g) % 5 == 0 ? OrthPart.PLANKS.code(0, 0) : OrthPart.AIR.code();
                        } else {
                            code = (h & 7) == 0 ? OrthPart.MOSSY_COBBLE.code() : OrthPart.SOCLE.code((h & 8) == 0 ? 0 : 1, 0);
                        }
                        sink.put(x, y, z, code);
                    }
                    // Wooden cone.
                    for (int layer = 0; layer < 4; layer++) {
                        double outer = 3.6 - layer * 0.95;
                        if (d <= outer && d > outer - 1.15) {
                            int dx = Integer.signum(x0 - x);
                            int dz = Integer.signum(z0 - z);
                            int facing = Math.abs(x0 - x) >= Math.abs(z0 - z) ? (dx > 0 ? 1 : 3) : (dz > 0 ? 2 : 0);
                            sink.put(x, g + height + 1 + layer, z, OrthPart.ROOF_B_STAIR.code(0, facing));
                        }
                    }
                }
            }
            sink.put(x0, g + height + 5, z0, OrthPart.ROOF_B_FULL.code(0, 0));
            // Door towards the town, a window, the hub beam, flour sacks inside.
            int dx = RingTerrain.dx(in);
            int dz = RingTerrain.dz(in);
            sink.put(x0 + dx * 3, g + 1, z0 + dz * 3, OrthPart.DOOR_LOWER.code(0, in));
            sink.put(x0 + dx * 3, g + 2, z0 + dz * 3, OrthPart.DOOR_UPPER.code(0, in));
            sink.put(x0 + dx * 4, g, z0 + dz * 4, OrthPart.PATH.code());
            sink.put(x0 + RingTerrain.dx(out) * 3, g + 6, z0 + RingTerrain.dz(out) * 3, OrthPart.WINDOW.code());
            sink.put(x0 + RingTerrain.dx(out) * 2, g + height - 3, z0 + RingTerrain.dz(out) * 2, OrthPart.TIMBER.code(0, (out & 1) == 0 ? 2 : 1));
            sink.put(x0 - dx, g + 1, z0 - dz, OrthPart.HAY.code());
            sink.put(x0 + RingTerrain.dx((in + 1) & 3), g + 1, z0 + RingTerrain.dz((in + 1) & 3), OrthPart.BARREL.code());
            sink.put(x0, g + 4, z0, OrthPart.HANGING_LANTERN.code());
            for (int y = g + 1; y < g + height - 1; y++) {
                sink.put(x0 + RingTerrain.dx((in + 3) & 3) * 1, y, z0 + RingTerrain.dz((in + 3) & 3) * 1, OrthPart.LADDER.code(0, (in + 1) & 3));
            }
        });
    }

    // ------------------------------------------------------------------ the walls of the South

    /**
     * The two walls of the South, from the rim to the foot of the mountain: dark stone 16 high (towers 22) with a
     * crenellated wall-walk, round towers about every 50 blocks, a gate on the ring road with its
     * portcullis between two towers. Their guards stand on both sides of the gates.
     */
    private void walls() {
        OrthStreets streets = city.streets;
        int ringK = streets.ringTerrace();
        int guard = 0;
        for (double angle : streets.walls()) {
            // The wall: a piece per stretch of 32 blocks of radius, each drawing its own columns.
            double from = city.rim + RingTerrain.RIM_EDGE - 1.0;
            double to = ring.foot(angle);
            for (double r0 = from; r0 < to; r0 += 32.0) {
                double r1 = Math.min(to, r0 + 32.0);
                int[] p = polar(angle, r0);
                int[] q = polar(angle, r1);
                int minX = Math.min(p[0], q[0]) - 6;
                int maxX = Math.max(p[0], q[0]) + 6;
                int minZ = Math.min(p[1], q[1]) - 6;
                int maxZ = Math.max(p[1], q[1]) + 6;
                final double ra = r0;
                final double rb = r1;
                city.piece(minX, minZ, maxX, maxZ, false, sink -> wallStretch(sink, minX, minZ, maxX, maxZ, ra, rb));
            }
            // Guards on both sides of the gate.
            double gr = ring.terraceStart(ringK, angle) + 2.5;
            for (int side = -1; side <= 1; side += 2) {
                double a = angle + side * 6.0 / gr;
                int[] at = polar(a, gr);
                city.residents.add(new Resident(District.SOUTH, new int[] {at[0], ring.terraceFloor(ringK) + 1, at[1]}, guard++ & 1));
            }
            if (!city.viewpoints.containsKey("wall") && !streets.towers().isEmpty()) {
                double[] t = streets.towers().get(0);
                int tx = (int) Math.floor(t[0]);
                int tz = (int) Math.floor(t[1]);
                // On the first tower, looking into the walled South along the wall.
                int[] mid = polar(ring.sectorMiddle(District.SOUTH), Math.hypot(t[0] - location.centerX(), t[1] - location.centerZ()));
                city.viewpoints.put("wall", new int[] {tx, wallTopAt(tx, tz) + 7, tz, yawTo(mid[0] - tx, mid[1] - tz)});
            }
        }
    }

    int[] polar(double angle, double r) {
        return new int[] {(int) Math.floor(location.centerX() + Math.cos(angle) * r), (int) Math.floor(location.centerZ() + Math.sin(angle) * r)};
    }

    /** Height of the walls of the South above their ground, and of their towers. */
    static final int WALL_HEIGHT = 16;
    static final int TOWER_HEIGHT = 22;

    private int wallTopAt(int x, int z) {
        OrthStreets.Column c = city.classify(x, z);
        return (c.ground == Integer.MIN_VALUE ? RingTerrain.RIM_TOP : c.ground) + WALL_HEIGHT;
    }

    private void wallStretch(Sink sink, int minX, int minZ, int maxX, int maxZ, double r0, double r1) {
        OrthStreets.Column c = new OrthStreets.Column();
        OrthStreets.Column o = new OrthStreets.Column();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                city.streets.classify(x, z, c);
                if (c.cls != OrthStreets.WALL && c.cls != OrthStreets.GATE) {
                    continue;
                }
                if (c.r < r0 || c.r >= r1) {
                    continue;
                }
                int g = c.ground;
                long h = city.hash(x, z, 77);
                boolean tower = false;
                for (double[] t : city.streets.towers()) {
                    if (Math.hypot(x + 0.5 - t[0], z + 0.5 - t[1]) <= OrthStreets.TOWER_RADIUS) {
                        tower = true;
                        break;
                    }
                }
                // The face of the step under a higher stretch.
                if (c.k > 0 && c.depth < 1.5) {
                    for (int y = ring.terraceFloor(c.k - 1) + 1; y <= g; y++) {
                        sink.put(x, y, z, OrthPart.DARK_WALL.code((int) (h & 3), 0));
                    }
                }
                boolean edge = false;
                for (int d = 0; d < 4; d++) {
                    city.streets.classify(x + RingTerrain.dx(d), z + RingTerrain.dz(d), o);
                    if (o.cls != OrthStreets.WALL && o.cls != OrthStreets.GATE) {
                        edge = true;
                    }
                }
                int top = g + (tower ? TOWER_HEIGHT : WALL_HEIGHT);
                if (c.cls == OrthStreets.GATE) {
                    sink.put(x, g, z, OrthPart.PAVING.code(1, 0));
                    // A passage 7 high, the portcullis raised in its top row, the lintel above.
                    for (int y = g + 1; y <= g + 7; y++) {
                        sink.put(x, y, z, OrthPart.AIR.code());
                    }
                    sink.put(x, g + 7, z, edge ? OrthPart.AIR.code() : OrthPart.IRON_BARS.code());
                    sink.put(x, g + 8, z, OrthPart.STAIR_TOP.code(0, 0));
                    for (int y = g + 9; y <= top; y++) {
                        sink.put(x, y, z, OrthPart.DARK_WALL.code((int) (h >>> 3 & 3), 0));
                    }
                } else {
                    for (int y = g; y <= top; y++) {
                        long b = city.hash(x, z, y + 100);
                        sink.put(x, y, z, (b & 15) == 0 ? OrthPart.MOSSY_COBBLE.code() : OrthPart.DARK_WALL.code((int) (b >>> 4 & 3), 0));
                    }
                    if (tower && edge && (h & 7) == 1) {
                        // Arrow slits on two floors of the towers.
                        sink.put(x, g + 9, z, OrthPart.IRON_BARS.code());
                        sink.put(x, g + 16, z, OrthPart.IRON_BARS.code());
                    }
                }
                if (edge) {
                    boolean crenel = edge && ((x + z) & 1) == 0;
                    if (crenel) {
                        sink.put(x, top + 1, z, OrthPart.DARK_WALL.code(1, 0));
                    } else if (edge) {
                        sink.put(x, top + 1, z, OrthPart.DARK_PARAPET.code());
                    }
                }
                if (!edge && (h & 31) == 3) {
                    sink.put(x, top + 1, z, OrthPart.SOUL_LANTERN.code());
                }
            }
        }
    }

    // ------------------------------------------------------------------ houses on stilts over the hole

    /**
     * Where the rail along the rim opens, small houses stand out over the void on beams braced into the
     * wall, joined by walkways; never near a trailhead, the platform or a route.
     */
    private void stilts() {
        double rim = city.rim;
        int pitch = OrthGround.RAIL_PITCH;
        int count = (int) Math.floor(Math.PI * 2.0 * rim / pitch);
        for (int i = 0; i < count; i++) {
            double s = i * pitch + 1.0;
            double angle = s / rim - Math.PI;
            if ((city.hash(i, 0, 91) & 3) == 0) {
                continue;
            }
            int[] here = polar(angle, rim + 2);
            int[] l = ring.local(here[0], here[1]);
            if (Math.abs(l[0]) < RingTerrain.CIVIC_HALF + 20 && l[1] < RingTerrain.CIVIC_DEPTH) {
                continue;
            }
            boolean nearRamp = false;
            for (int[] ramp : ring.ramps()) {
                if (Math.hypot(ramp[0] - here[0], ramp[2] - here[1]) < 40.0) {
                    nearRamp = true;
                }
            }
            if (nearRamp) {
                continue;
            }
            stiltCluster(angle, i);
        }
    }

    private void stiltCluster(double angle, int id) {
        double rim = city.rim;
        int out = RingTerrain.cardinal(angle);
        int in = (out + 2) & 3;
        District district = ring.district(angle);
        int n = 1 + (int) (city.hash(id, 1, 92) % 3);
        List<int[]> boxes = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            double a = angle + (k * 9.0) / rim;
            double wall = wallRadius(a);
            int[] front = polar(a, wall - 1.0);
            int[] box = box(front[0], front[1], out, 6, 7);
            int[] l = ring.local(front[0], front[1]);
            if (Math.abs(l[0]) < RingTerrain.CIVIC_HALF + 20 && l[1] < RingTerrain.CIVIC_DEPTH) {
                break;
            }
            if (city.shape.routes().mayTouch(box[0] - 3, box[1] - 3, box[2] + 3, box[3] + 3, 64 - 120, 64 - 80)) {
                break;
            }
            boolean clear = true;
            for (int x = box[0]; x <= box[2] && clear; x++) {
                for (int z = box[1]; z <= box[3]; z++) {
                    if (location.distance(x + 0.5, z + 0.5) > wall - 0.5) {
                        clear = false;
                        break;
                    }
                }
            }
            if (!clear) {
                break;
            }
            boxes.add(box);
        }
        for (int k = 0; k < boxes.size(); k++) {
            int[] box = boxes.get(k);
            House house = new House(box[0], box[1], box[2], box[3], out, RingTerrain.RIM_TOP - 1,
                    district == District.SOUTH ? HouseBuilder.POOR : HouseBuilder.NORMAL, district, HouseBuilder.mix(city.seed + id * 131L + k));
            house.storeys = Math.min(house.storeys, 3);
            house.turret = false;
            int[] door = RingCity.wallColumn(house, 0, house.width() / 2);
            house.doorX = door[0];
            house.doorZ = door[1];
            house.doorDir = out;
            drawHouse(house, true);
            braces(house, in);
            if (city.viewpoints.get("rim") == null) {
                // On the rim street in front of the stilt houses, looking along the row.
                city.viewpoints.put("rim", new int[] {door[0] + RingTerrain.dx(out) * 4, RingTerrain.RIM_TOP + 1, door[1] + RingTerrain.dz(out) * 4,
                        (int) yaw((in + 1) & 3)});
            }
        }
        // Walkways along the wall between the houses of a cluster, a deck in front of each.
        if (!boxes.isEmpty()) {
            double a0 = angle;
            double a1 = angle + ((boxes.size() - 1) * 9.0 + 3.0) / rim;
            int[] p = polar(a0, rim - 12);
            int[] q = polar(a1, rim + 8);
            int minX = Math.min(p[0], q[0]) - 8;
            int maxX = Math.max(p[0], q[0]) + 8;
            int minZ = Math.min(p[1], q[1]) - 8;
            int maxZ = Math.max(p[1], q[1]) + 8;
            city.piece(minX, minZ, maxX, maxZ, false, sink -> {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        double r = location.distance(x + 0.5, z + 0.5);
                        double a = ring.angle(x, z);
                        double off = RingTerrain.wrap(a - a0) * rim;
                        if (off < -3.0 || off > (a1 - a0) * rim + 3.0 || city.built(x, z)) {
                            continue;
                        }
                        double wall = wallRadius(a);
                        if (r >= wall - 0.5 || r < wall - 2.5) {
                            continue;
                        }
                        sink.put(x, RingTerrain.RIM_TOP, z, OrthPart.DECK.code());
                        sink.put(x, RingTerrain.RIM_TOP - 1, z, OrthPart.STAIR_TOP.code(0, out));
                        if (r < wall - 1.5) {
                            sink.put(x, RingTerrain.RIM_TOP + 1, z, OrthPart.FENCE.code(1, 0));
                        }
                    }
                }
            });
        }
    }

    /** Beams under a house over the void: posts under its corners and braces down into the wall. */
    private void braces(House house, int in) {
        int ox = RingTerrain.dx((in + 2) & 3);
        int oz = RingTerrain.dz((in + 2) & 3);
        city.piece(house.x0 - 2, house.z0 - 2, house.x1 + 2, house.z1 + 2, false, sink -> {
            int under = house.ground;
            for (int x = house.x0; x <= house.x1; x++) {
                for (int z = house.z0; z <= house.z1; z++) {
                    boolean corner = (x == house.x0 || x == house.x1) && (z == house.z0 || z == house.z1);
                    sink.put(x, under, z, OrthPart.DECK.code());
                    if (!corner) {
                        continue;
                    }
                    // A post down, then a brace out towards the wall until it reaches rock.
                    int px = x;
                    int pz = z;
                    int y = under - 1;
                    for (int k = 0; k < 4; k++, y--) {
                        sink.put(px, y, pz, OrthPart.TIMBER.code(1, 0));
                    }
                    for (int k = 0; k < 14; k++, y--) {
                        px += ox;
                        pz += oz;
                        if (city.shape.sample(px, 64 - y, pz) != AbyssShape.Material.VOID) {
                            break;
                        }
                        sink.put(px, y, pz, OrthPart.TIMBER.code(1, 0));
                        sink.put(px, y + 1, pz, OrthPart.TIMBER.code(1, 0));
                    }
                }
            }
        });
    }

    /** Radius where the rock of the rim begins at this angle (the wall at Y 95). */
    private double wallRadius(double a) {
        int d = 64 - 95;
        double best = city.rim - 6.0;
        for (double r = city.rim - 6.0; r < city.rim + 6.0; r += 0.5) {
            int[] p = polar(a, r);
            if (city.shape.sample(p[0], d, p[1]) == AbyssShape.Material.VOID) {
                best = r;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ viewpoints

    private void viewpoints() {
        // From the sea on the axis, well beyond the coast: the island and its mountain, the town hidden.
        int seaB = ring.coveB() + (int) (150 * ring.scale());
        int[] sea = w(0, seaB);
        city.viewpoints.put("sea", new int[] {sea[0], RingTerrain.SEA + 8, sea[1], (int) yaw(dir(IN))});
        int[] south = city.districtFeet(District.SOUTH);
        city.viewpoints.put("south", new int[] {south[0], south[1], south[2], (int) yaw(RingTerrain.cardinal(ring.sectorMiddle(District.SOUTH)))});
        city.viewpoints.putIfAbsent("rim", new int[] {city.squareFeet[0], city.squareFeet[1], city.squareFeet[2], (int) city.squareYaw});
        city.viewpoints.putIfAbsent("wall", city.viewpoints.get("south"));
    }
}
