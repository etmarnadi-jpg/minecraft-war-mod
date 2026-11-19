package ethan.bctest;

import ethan.warmachines.Artillery;
import ethan.warmachines.Smoke;
import ethan.warmachines.WarBuild;
import ethan.warmachines.WarManager;
import ethan.warmachines.WarPlan;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Ethan, 16 Oct 2026 ("the gameplay with my military and theirs should be much more strategy, like how it is in war"):
 * {@link WarPlan} in every war the self-test fights (the big war of BCTEST_ONLY=war and the full run, the fairness wars).
 * Judged at the war's end, for each part of the plan the war got to:
 * <ul>
 * <li>T-P1 the plan went in order: the line, the barrage, the assault (or the tanks broke the gate first), the breach;</li>
 * <li>T-P2 the barrage: the HQ's fire missions on the walls ({@link WarPlan#STRIKES}), their shells landed, before the
 *     infantry went for the gate; meanwhile the infantry held the line (at most 3 of them near the gate);</li>
 * <li>T-P3 the assault: the smoke screen laid before the gate, and the infantry went for the gate (more of them near it);</li>
 * <li>T-P4 the city's plan: swordsmen massed inside the gate when the army's line formed;</li>
 * <li>T-P5 he was told: the plan, the barrage, the assault and the breach, as each came;</li>
 * <li>pictures plan-barrage.png (the shells on the wall), plan-smoke.png (the smoke screen and the men going in).</li>
 * </ul>
 */
public final class PlanTests {
    private PlanTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }

    private static final double R = 14;
    private static int wt, nearBarrageMax, nearAssault0 = -1, nearAssaultMax, hqStrikes0, shells;
    private static boolean barragePic, smokePic, gateTried;
    private static String gateResult;
    private static String tag = "";

    public static void newWar(String name) {
        tag = name; gateTried = false; gateResult = null; wt = 0; nearBarrageMax = 0; nearAssault0 = -1; nearAssaultMax = 0; hqStrikes0 = Artillery.hqCalled; shells = 0; barragePic = false; smokePic = false;
    }

    /** Soldiers of the army on foot within R of the gate's outside (engineers and paratroopers left out). Plan run 4: within 22
     *  took in the middle of the line itself (its places are 22 to 27 from the gate), so 14. */
    private static int nearGate(ServerLevel l) {
        Vec3 g = WarBuild.world(false, 0.5, 1, 118.5);
        int n = 0;
        for (Soldier s : l.getEntitiesOfClass(Soldier.class, new AABB(g, g).inflate(R, 20, R), s -> s.isAlive() && s.position().subtract(g).horizontalDistance() < R && s.getVehicle() == null && s.entityTags().contains("war_unit")))
            if (s.kind() != Soldier.Kind.ENGINEER && s.kind() != Soldier.Kind.PARATROOPER && s.kind() != Soldier.Kind.PILOT) n++;
        return n;
    }

    public static void warTick(Minecraft mc) {
        wt++;
        if (wt % 20 != 0 || WarBuild.cityCentre == null) return;
        ServerLevel l = mc.getSingleplayerServer().overworld();
        WarPlan.Phase ph = WarPlan.phase;
        int near = nearGate(l);
        // the first barrage (after a regroup the men are still coming back from the gate)
        if (ph == WarPlan.Phase.BARRAGE && WarPlan.regroups == 0) nearBarrageMax = Math.max(nearBarrageMax, near);
        if (ph == WarPlan.Phase.ASSAULT) {
            if (nearAssault0 < 0) nearAssault0 = near;
            nearAssaultMax = Math.max(nearAssaultMax, near);
        }
        for (Artillery.Strike s : Artillery.STRIKES) shells = Math.max(shells, s.landings.size());
        // T-P6: while the army holds the gate, an AI blast spares the gatehouse, his own breaks it (not in the fairness wars:
        // they are the AI alone, and his blast there could turn the city's defenders on him)
        if (!gateTried && !tag.equals("-fair") && ph == WarPlan.Phase.BARRAGE && !WarManager.breached) {
            gateTried = true;
            mc.getSingleplayerServer().execute(() -> gateResult = gateCheck(l, JetViewTests.gp(mc)));
        }
        if (!barragePic && WarPlan.lastStrikeAt != null && ph == WarPlan.Phase.BARRAGE) {
            barragePic = true;
            Vec3 at = WarPlan.lastStrikeAt;
            // from behind the line, the wall in front; 8 s after the call the shells land: the picture waits for them
            WarTests.pic("plan-barrage", WarBuild.world(false, 18.5, 14, 150.5), at, 175, false);
        }
        if (!smokePic && ph == WarPlan.Phase.ASSAULT && WarPlan.lastSmokeAt != null) {
            smokePic = true;
            WarTests.pic("plan-smoke", WarBuild.world(false, -26.5, 9, 146.5), WarBuild.world(false, 0.5, 3, 118.5), 50, false);
        }
    }

    /** A tower block of the gatehouse (city frame x 11 and -11, 6 up, z 97 to 105): an AI blast on one, his on the other. */
    private static String gateCheck(ServerLevel l, net.minecraft.server.level.ServerPlayer p) {
        net.minecraft.core.BlockPos ai = solid(l, 11), his = solid(l, -11);
        if (ai == null || his == null) return "no gatehouse block found";
        ethan.warmachines.Shooting.blast(l, null, Vec3.atCenterOf(ai), 2f, true);
        ethan.warmachines.Shooting.blast(l, p, Vec3.atCenterOf(his), 2f, true);
        boolean aiKept = !l.getBlockState(ai).isAir(), hisBroke = l.getBlockState(his).isAir();
        return (aiKept && hisBroke ? "ok " : "bad ") + "an AI blast on " + ai.toShortString() + " kept it " + aiKept + ", his own on " + his.toShortString() + " broke it " + hisBroke;
    }

    /** A solid block of the gatehouse's wall on one side (city frame x 6 to 14 on that side, z 96 to 106, 3 to 10 up; fair
     *  run 7: x 11 alone, 6 up, was inside a hollow tower). */
    private static net.minecraft.core.BlockPos solid(ServerLevel l, double side) {
        for (int ax = 14; ax >= 6; ax--)
            for (int z = 96; z <= 106; z++)
                for (int y = 3; y <= 10; y++) {
                    net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(WarBuild.world(false, Math.signum(side) * ax + 0.5, y + 0.5, z + 0.5));
                    var st = l.getBlockState(b);
                    if (!st.isAir() && st.getFluidState().isEmpty() && st.getDestroySpeed(l, b) >= 0) return b;
                }
        return null;
    }

    public static void warEnd(String name) {
        if (gateTried) pass(gateResult != null && gateResult.startsWith("ok"), "T-P6 " + name + ": while the army holds the gate for the assault, the AI's blasts spare the gatehouse and his own break it: " + gateResult);
        String order = String.join(" > ", WarPlan.ORDER);
        int hq = Artillery.hqCalled - hqStrikes0;
        boolean barrage = WarPlan.ORDER.contains("BARRAGE"), assault = WarPlan.ORDER.contains("ASSAULT"), breach = WarPlan.ORDER.contains("BREACH");
        int ib = WarPlan.ORDER.indexOf("BARRAGE"), ia = WarPlan.ORDER.indexOf("ASSAULT"), ibr = WarPlan.ORDER.indexOf("BREACH");
        boolean inOrder = !WarPlan.ORDER.isEmpty() && "MARCH".equals(WarPlan.ORDER.get(0)) && (!assault || ib >= 0 && ib < ia) && (!breach || ia < 0 || ia < ibr);
        // the gate may not fall before the barrage (the tanks leave it for the assault)
        pass(inOrder && barrage && (!breach || ib < ibr), "T-P1 " + name + ": the plan went in order (the line, the barrage, then the gate): " + order);
        if (barrage)
            pass(assault ? WarPlan.strikesBeforeAssault >= WarPlan.STRIKES && hq >= WarPlan.STRIKES && shells > 0 && nearBarrageMax <= 3 : hq >= 1,
                    "T-P2 " + name + ": the barrage: " + hq + " fire missions by the HQ on the walls (" + WarPlan.strikesBeforeAssault + " before the assault, want " + WarPlan.STRIKES
                            + "), shells landed " + shells + "; the infantry held the line meanwhile (at most " + nearBarrageMax + " near the gate, want 3 or fewer); picture plan-barrage.png");
        else log("dbg T-P2 " + name + ": no barrage in this war (" + order + ")");
        if (assault)
            pass(WarPlan.smokes >= 1 && (nearAssaultMax > nearAssault0 || breach), "T-P3 " + name + ": the assault: " + WarPlan.smokes + " smoke screens (" + Smoke.made + " clouds ever), the infantry went for the gate ("
                    + nearAssault0 + " -> " + nearAssaultMax + " near it)" + (breach ? ", the gate fell " + (WarManager.breachAt - WarPlan.assaultAt) / 20 + " s into the assault" : "") + "; picture plan-smoke.png");
        else log("dbg T-P3 " + name + ": no assault in this war (" + order + ")");
        if (barrage) pass(WarPlan.reserveSent >= 3, "T-P4 " + name + ": the city massed " + WarPlan.reserveSent + " swordsmen inside the gate when the army's line formed (want 3+); fell back to the keep "
                + WarPlan.fallBacks + " time(s)");
        boolean told = WarPlan.SAID.stream().anyMatch(s -> s.contains("The plan:")) && (!barrage || WarPlan.SAID.stream().anyMatch(s -> s.contains("shell the walls")))
                && (!assault || WarPlan.SAID.stream().anyMatch(s -> s.contains("Smoke out"))) && (!breach || WarPlan.SAID.stream().anyMatch(s -> s.contains("The gate is down")));
        pass(told, "T-P5 " + name + ": he was told the plan as it went (" + WarPlan.SAID.size() + " messages): " + String.join(" | ", WarPlan.SAID.subList(0, Math.min(6, WarPlan.SAID.size())))
                .replace("§", ""));
        log(String.format(Locale.ROOT, "dbg plan %s: regroups %d, city fall-backs %d, smoke screens %d, HQ fire missions %d, the line formed %b, gatehouse blocks kept from blasts before the assault %d, the men stormed the keep together %d time(s) (%d men in all, %d of them pushes with the upper hand)", name, WarPlan.regroups, WarPlan.fallBacks, WarPlan.smokes, hq, WarPlan.lineFormed, WarManager.gateKept, WarPlan.keepStorms, WarPlan.keepStormMen, WarPlan.pushes));
    }
}
