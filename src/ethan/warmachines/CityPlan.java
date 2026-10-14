package ethan.warmachines;

import java.util.ArrayList;
import java.util.List;

/**
 * Where Stonehaven's houses, shops, inns and side lanes go: plain numbers, no Minecraft, so the plan can be counted on its
 * own. The city's land between the streets is cut into blocks; each block gets a side lane down its middle and four rows
 * of buildings: two facing the streets round the block, two facing the lane. Every building is a lot {x1, z1, x2, z2,
 * face, kind} in the city's frame (face: 0 front to -z, 1 to +x, 2 to +z, 3 to -x, as Plot.lot takes it).
 */
final class CityPlan {
    private CityPlan() {}

    static final int H = 100, R = 16;
    static final int SMALL = 0, MEDIUM = 1, LARGE = 2, TOWN = 3, SHOP = 4, INN = 5;
    static final String[] KIND = {"small house", "house", "large house", "townhouse", "shop", "inn"};
    /** {width along the street, depth}. Shops use the house's footprint, inns the large house's. */
    static final int[][] SIZE = {{6, 6}, {10, 8}, {12, 10}, {7, 7}, {10, 8}, {12, 10}};
    /** The order the kinds come in along a row (a terrace of townhouses, then a house, and so on). */
    static final int[] PATTERN = {TOWN, TOWN, MEDIUM, SMALL, TOWN, TOWN, TOWN, LARGE, SMALL, TOWN, TOWN, MEDIUM};

    /** Signed distance to the wall's inner face (negative inside the city). */
    static double sd(double x, double z) {
        double qx = Math.abs(x) - (H - R), qz = Math.abs(z) - (H - R);
        double ox = Math.max(qx, 0), oz = Math.max(qz, 0);
        return Math.sqrt(ox * ox + oz * oz) + Math.min(Math.max(qx, qz), 0) - R;
    }

    static boolean free(List<int[]> res, int x1, int z1, int x2, int z2, int gap) {
        for (int[] r : res) if (x1 - gap <= r[2] && x2 + gap >= r[0] && z1 - gap <= r[3] && z2 + gap >= r[1]) return false;
        return sd(x1, z1) < -10 && sd(x2, z1) < -10 && sd(x1, z2) < -10 && sd(x2, z2) < -10;
    }

    /** The side lanes: {x1, z1, x2, z2}, 3 wide, reaching the streets at both ends of their block. */
    static final List<int[]> LANES = new ArrayList<>();
    /** The wells: {x, z} (centre of a 3 x 3 well) in small squares {x1, z1, x2, z2} half way along the lanes. */
    static final List<int[]> WELLS = new ArrayList<>(), SQUARES = new ArrayList<>();

    static boolean inLane(int x, int z) {
        for (int[] l : LANES) if (x >= l[0] && x <= l[2] && z >= l[1] && z <= l[3]) return true;
        for (int[] l : SQUARES) if (x >= l[0] && x <= l[2] && z >= l[1] && z <= l[3]) return true;
        return false;
    }

    /** The lots. `res` holds the reserved places (keep, church, market...); the lots and lanes are added to it. */
    static List<int[]> plan(List<int[]> res) {
        LANES.clear(); WELLS.clear(); SQUARES.clear();
        int[][] bandsX = {{-89, -55}, {-49, -5}, {5, 49}, {55, 89}}, bandsZ = {{-49, -5}, {5, 49}, {55, 89}};
        List<int[]> lots = new ArrayList<>();
        int seq = 0;
        for (int[] bz : bandsZ) for (int[] bx : bandsX) {
            int sx = bx[1] - bx[0] + 1, sz = bz[1] - bz[0] + 1;
            boolean alongX = sz >= sx;   // the rows run along x (houses face +-z) unless the block is wider than deep
            int u1 = alongX ? bx[0] : bz[0], u2 = alongX ? bx[1] : bz[1];
            int lo = alongX ? bz[0] : bx[0], hi = alongX ? bz[1] : bx[1];
            int c = lo + (hi - lo + 1) / 2;
            // the lane: the part of it that is clear of reserved places and joined to a street at one end at least
            int[] lane = alongX ? new int[]{u1 - 3, c - 1, u2 + 3, c + 1} : new int[]{c - 1, u1 - 3, c + 1, u2 + 3};
            int from = u1 - 3, to = u2 + 3;
            int a2 = from;
            while (a2 <= to && laneCellFree(res, alongX, a2, c)) a2++;
            int b2 = to;
            while (b2 >= from && laneCellFree(res, alongX, b2, c)) b2--;
            List<int[]> segs = new ArrayList<>();
            if (a2 > to) segs.add(new int[]{from, to});
            else {
                if (a2 - 1 >= from + 12) segs.add(new int[]{from, a2 - 1});
                if (b2 + 1 <= to - 12) segs.add(new int[]{b2 + 1, to});
            }
            for (int[] s : segs) {
                int[] l = alongX ? new int[]{s[0], c - 1, s[1], c + 1} : new int[]{c - 1, s[0], c + 1, s[1]};
                LANES.add(l);
            }
            res.addAll(LANES.subList(LANES.size() - segs.size(), LANES.size()));
            // a small square with a well half way along a whole lane
            if (segs.size() == 1 && segs.get(0)[0] == from && segs.get(0)[1] == to) {
                int mid = (u1 + u2) / 2;
                int[] sq = alongX ? new int[]{mid - 3, c - 3, mid + 3, c + 3} : new int[]{c - 3, mid - 3, c + 3, mid + 3};
                { WELLS.add(new int[]{alongX ? mid : c, alongX ? c : mid}); SQUARES.add(sq); res.add(sq); }
            }
            int span = hi - lo + 1;
            int dOuter = span >= 40 ? 10 : 7, dInner = span >= 40 ? 8 : 6;
            // rows: {front line, direction the house runs from its front (+1 / -1), deepest house, lane row}
            int[][] rows = {{lo + 1, 1, dOuter, 0}, {c - 3, -1, dInner, 1}, {c + 3, 1, dInner, 1}, {hi - 1, -1, dOuter, 0}};
            for (int[] row : rows) {
                int u = u1;
                int[] prev = null;
                while (u <= u2) {
                    boolean placed = false;
                    // townhouses join the townhouse before them wall to wall (a terrace) when the pattern says townhouse again
                    boolean terrace = prev != null && prev[5] == TOWN && PATTERN[seq % PATTERN.length] == TOWN && u == (alongX ? prev[2] : prev[3]) + 2;
                    if (terrace) { res.remove(res.size() - 1); u--; }
                    for (int k = 0; k < PATTERN.length && !placed; k++) {
                        int kind = PATTERN[(seq + k) % PATTERN.length];
                        if (terrace && k == 0) kind = TOWN;
                        if (terrace && k > 0) { res.add(new int[]{prev[0], prev[1], prev[2], prev[3]}); terrace = false; u++; }
                        int w = SIZE[kind][0], d = SIZE[kind][1];
                        if (d > row[2] || u + w - 1 > u2) continue;
                        if (row[3] == 1 && !laneAlong(alongX, u, u + w - 1, c)) continue;   // a lane row needs its lane in front
                        int v1 = row[1] > 0 ? row[0] : row[0] - d + 1, v2 = v1 + d - 1;
                        int x1 = alongX ? u : v1, x2 = alongX ? u + w - 1 : v2, z1 = alongX ? v1 : u, z2 = alongX ? v2 : u + w - 1;
                        if (!free(res, x1, z1, x2, z2, 1)) continue;
                        int face = alongX ? (row[1] > 0 ? 0 : 2) : (row[1] > 0 ? 3 : 1);
                        int[] lot = {x1, z1, x2, z2, face, kind};
                        if (terrace) res.add(new int[]{prev[0], prev[1], prev[2], prev[3]});
                        lots.add(lot);
                        res.add(new int[]{x1, z1, x2, z2});
                        seq++;
                        u += w + 1;
                        placed = true;
                        prev = lot;
                    }
                    if (terrace) { res.add(new int[]{prev[0], prev[1], prev[2], prev[3]}); u++; }
                    if (!placed) { u++; prev = null; }
                }
            }
        }
        // shops: the houses (10 x 8) facing the cross street and the main street; inns: three large houses near the gates
        int shops = 0, inns = 0;
        for (int[] l : lots) {
            boolean main = (l[4] == 0 && l[1] == 6) || (l[4] == 2 && l[3] == -6) || (l[4] == 3 && l[0] == 6) || (l[4] == 1 && l[2] == -6);
            if ((l[5] == MEDIUM || l[5] == TOWN) && main && shops < 10 && (shops == 0 || l[0] % 3 != 0)) { l[5] = SHOP; shops++; }
        }
        for (int[] l : lots) if (l[5] == LARGE && inns < 2) { l[5] = INN; inns++; }
        return lots;
    }

    private static boolean laneCellFree(List<int[]> res, boolean alongX, int u, int c) {
        for (int k = -1; k <= 1; k++) {
            int x = alongX ? u : c + k, z = alongX ? c + k : u;
            for (int[] r : res) if (x >= r[0] - 1 && x <= r[2] + 1 && z >= r[1] - 1 && z <= r[3] + 1) return false;
            if (sd(x, z) >= -3) return true;   // the ring street: fine
        }
        return true;
    }

    private static boolean laneAlong(boolean alongX, int u1, int u2, int c) {
        for (int u = u1; u <= u2; u++) if (!inLane(alongX ? u : c, alongX ? c : u)) return false;
        return true;
    }

    static int count(List<int[]> lots, int... kinds) {
        int n = 0;
        for (int[] l : lots) for (int k : kinds) if (l[5] == k) n++;
        return n;
    }
}
