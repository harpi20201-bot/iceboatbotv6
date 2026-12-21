package pl.iceboatbot;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Locale;

public class BotController {
    public enum State { IDLE, WALKING, WAITING, DRIVING, COOLDOWN }

    public static volatile State state = State.IDLE;
    private static volatile boolean startRequested = false;
    private static int walkTicks = 0;
    private static int cooldown = 0;
    private static float prevYaw = Float.NaN;
    private static double tauSmooth = Double.NaN;

    // ---------- sterowanie z zewnatrz ----------
    public static void toggle() {
        if (state == State.IDLE) start(); else stop();
    }

    public static void start() {
        BotConfig c = BotConfig.INSTANCE;
        if (c.hasWaypoint) {
            walkTicks = 0;
            state = State.WALKING;
            msg("Ide do waypointa (NPC).");
        } else {
            enterWaiting();
        }
    }

    public static void stop() {
        state = State.IDLE;
        resetDriveState();
        releaseKeys(MinecraftClient.getInstance());
        msg("Zatrzymany.");
    }

    /** Wymusza start jazdy (klawisz J), jesli siedzisz w lodce. */
    public static void forceStart() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof AbstractBoatEntity) {
            resetDriveState();
            state = State.DRIVING;
            msg("Jade!");
        } else {
            msg("Nie siedzisz w lodce.");
        }
    }

    /** Wywolywane dla kazdej wiadomosci z czatu / actionbara. */
    public static void onMessage(String text) {
        if (state != State.WAITING) return;
        String trig = BotConfig.INSTANCE.startTrigger;
        if (trig == null || trig.isBlank()) return;
        String low = text.toLowerCase();
        for (String part : trig.split(",")) {
            String p = part.trim().toLowerCase();
            if (!p.isEmpty() && low.contains(p)) {
                startRequested = true;
                return;
            }
        }
    }

    // ---------- glowna petla ----------
    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) {
            state = State.IDLE;
            return;
        }
        if (state == State.IDLE) return;
        if (mc.currentScreen != null) {
            // otwarte GUI/czat - nie zostawiaj wcisnietych klawiszy
            if (state == State.DRIVING || state == State.WALKING) releaseKeys(mc);
            return;
        }

        BotConfig cfg = BotConfig.INSTANCE;

        switch (state) {
            case WALKING -> {
                Vec3d t = new Vec3d(cfg.wpX, cfg.wpY, cfg.wpZ);
                double dx = t.x - p.getX(), dz = t.z - p.getZ();
                double dist = Math.hypot(dx, dz);
                if (dist < 2.0 || ++walkTicks > 20 * 120) {
                    releaseKeys(mc);
                    if (dist >= 2.0) msg("Nie doszedlem do waypointa w 2 min, probuje kliknac NPC.");
                    interactWithNpc(mc, p, t);
                    enterWaiting();
                    return;
                }
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                p.setYaw(MathHelper.lerpAngleDegrees(0.35f, p.getYaw(), yaw));
                mc.options.forwardKey.setPressed(true);
                mc.options.sprintKey.setPressed(true);
                mc.options.jumpKey.setPressed(p.horizontalCollision);
            }

            case WAITING -> {
                boolean inBoat = p.getVehicle() instanceof AbstractBoatEntity;
                boolean go = cfg.startTrigger == null || cfg.startTrigger.isBlank() ? inBoat : startRequested;
                if (go && inBoat) {
                    startRequested = false;
                    resetDriveState();
                    state = State.DRIVING;
                    msg("Start! Jade.");
                }
            }

            case DRIVING -> {
                if (!(p.getVehicle() instanceof AbstractBoatEntity boat)) {
                    releaseKeys(mc);
                    msg("Wysiadlem z lodki - koniec jazdy.");
                    if (cfg.autoRepeat) {
                        cooldown = 100;
                        state = State.COOLDOWN;
                    } else {
                        state = State.IDLE;
                    }
                    return;
                }
                drive(mc, boat);
            }

            case COOLDOWN -> {
                if (--cooldown <= 0) start();
            }

            default -> { }
        }
    }

    private static void enterWaiting() {
        startRequested = false;
        state = State.WAITING;
        msg("Czekam na start rundy...");
    }

    // ---------- NPC ----------
    private static void interactWithNpc(MinecraftClient mc, ClientPlayerEntity p, Vec3d t) {
        BotConfig cfg = BotConfig.INSTANCE;
        String filter = cfg.npcName == null ? "" : cfg.npcName.toLowerCase();
        Box box = new Box(t, t).expand(cfg.npcRadius);

        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity e : mc.world.getOtherEntities(p, box)) {
            if (!(e instanceof LivingEntity)) continue;
            if (!filter.isEmpty() && !e.getName().getString().toLowerCase().contains(filter)) continue;
            double score = e.squaredDistanceTo(t) + (e instanceof ArmorStandEntity ? 100 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        if (best == null) {
            msg("Nie znalazlem NPC przy waypoincie.");
            return;
        }
        lookAt(p, best.getEyePos());
        mc.interactionManager.interactEntity(p, best, Hand.MAIN_HAND);
        p.swingHand(Hand.MAIN_HAND);
        msg("Kliknalem NPC: " + best.getName().getString());
    }

    private static void lookAt(ClientPlayerEntity p, Vec3d target) {
        Vec3d d = target.subtract(p.getEyePos());
        double h = Math.hypot(d.x, d.z);
        p.setYaw((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setPitch((float) -Math.toDegrees(Math.atan2(d.y, h)));
    }

    // ---------- jazda po lodzie ----------
    //
    // Fizyka lodki na lodzie (dlatego bot jezdzi tak, a nie "kierownica na cel"):
    //  * lodka praktycznie nie ma tarcia bocznego - kierunek RUCHU zmienia sie bardzo wolno,
    //    a kierunek, w ktory patrzy lodka (yaw), tylko "popycha" ja (ciag 0.04/tick);
    //  * predkosc obrotu lodki (yaw) tez zanika wolno, wiec A/D dodaja +-1 st./tick do predkosci
    //    obrotu - trzeba to regulowac (regulator predkosci obrotu), a nie trzymac klawisz.
    // Dlatego: 1) skanujemy wachlarz promieni od kierunku RUCHU i wybieramy srodek najdluzszej
    // wolnej "szczeliny" (to centruje bot na torze), 2) ustawiamy lodke z wyprzedzeniem
    // (przekrecamy ja bardziej niz trzeba, zeby ciag skrecil wektor predkosci),
    // 3) yaw sterujemy regulatorem opartym o zmierzona predkosc obrotu.
    private static void resetDriveState() {
        prevYaw = Float.NaN;
        tauSmooth = Double.NaN;
    }

    private static void drive(MinecraftClient mc, AbstractBoatEntity boat) {
        BotConfig cfg = BotConfig.INSTANCE;
        World w = mc.world;
        double bx = boat.getX(), by = boat.getY(), bz = boat.getZ();
        float yaw = boat.getYaw();
        Vec3d vel = boat.getVelocity();
        double speed = Math.hypot(vel.x, vel.z);

        double velAng = speed > 0.25 ? Math.toDegrees(Math.atan2(-vel.x, vel.z)) : yaw;
        double yawRate = Float.isNaN(prevYaw) ? 0.0 : MathHelper.wrapDegrees(yaw - prevYaw);
        prevYaw = yaw;

        double look = Math.max(10.0, cfg.lookAhead);
        final int STEP = 4, RANGE = 80;
        int n = (2 * RANGE) / STEP + 1;
        double[] dist = new double[n];
        double maxD = scanFan(w, bx, by, bz, velAng, look, cfg.clearance, RANGE, STEP, dist);
        if (maxD < 4.0) { // waski tor / start przy scianie - zmniejsz zapas po bokach
            maxD = scanFan(w, bx, by, bz, velAng, look, cfg.clearance * 0.45, RANGE, STEP, dist);
        }

        // najlepsza "szczelina": ciagly zakres katow, w ktorych tor jest prawie tak dlugi jak maksimum
        double thr = maxD - Math.max(2.0, maxD * 0.12);
        double bestMid = 0, bestScore = Double.MAX_VALUE;
        int i = 0;
        while (i < n) {
            if (dist[i] < thr) { i++; continue; }
            int j = i;
            while (j + 1 < n && dist[j + 1] >= thr) j++;
            double a0 = -RANGE + i * STEP, a1 = -RANGE + j * STEP;
            double mid = (a0 + a1) / 2.0;
            double score = Math.abs(mid) - 0.25 * (a1 - a0);
            if (score < bestScore) { bestScore = score; bestMid = mid; }
            i = j + 1;
        }
        double tau = velAng + bestMid;
        if (Double.isNaN(tauSmooth)) tauSmooth = tau;
        else tauSmooth += MathHelper.wrapDegrees(tau - tauSmooth) * 0.5;

        // docelowy yaw lodki: z wyprzedzeniem, bo na lodzie ciag musi "obrocic" wektor predkosci
        double psi;
        if (speed > 0.3) {
            double dv = MathHelper.wrapDegrees(tauSmooth - velAng);
            psi = velAng + MathHelper.clamp(dv * cfg.leadGain, -95.0, 95.0);
        } else {
            psi = tauSmooth;
        }

        // regulator predkosci obrotu (A/D zmieniaja predkosc obrotu o +-1 st./tick, zanika ~2%/tick)
        double err = MathHelper.wrapDegrees(psi - yaw);
        double rateDes = MathHelper.clamp(err * cfg.turnGain, -cfg.maxYawRate, cfg.maxYawRate);
        double need = rateDes - yawRate * 0.98;
        boolean right = need > 0.5;
        boolean left = need < -0.5;

        boolean gas = cfg.maxSpeed <= 0 || speed < cfg.maxSpeed;
        mc.options.forwardKey.setPressed(gas);
        mc.options.backKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
        mc.options.leftKey.setPressed(left);
        mc.options.rightKey.setPressed(right);

        if (cfg.debug && mc.player != null) {
            mc.player.sendMessage(Text.literal(String.format(Locale.ROOT,
                    "v=%.2f dist=%.0f tau=%+.0f psi=%+.0f err=%+.0f rate=%+.1f %s%s",
                    speed, maxD, bestMid, MathHelper.wrapDegrees(psi - velAng), err, yawRate,
                    left ? "A" : "-", right ? "D" : "-")), true);
        }
    }

    /** Skanuje wachlarz promieni wokol kierunku ref. Zwraca najdluzszy wolny dystans. */
    private static double scanFan(World w, double x, double y, double z, double ref, double look,
                                  double clear, int range, int step, double[] out) {
        double max = 0;
        for (int k = 0; k < out.length; k++) {
            double a = -range + k * step;
            out[k] = ray(w, x, y, z, ref + a, look, clear);
            if (out[k] > max) max = out[k];
        }
        return max;
    }

    /** Dystans (w blokach), na ktorym tor jest wolny dla calej szerokosci lodki. */
    private static double ray(World w, double x, double y, double z, double angDeg, double max, double clear) {
        double rad = Math.toRadians(angDeg);
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        double rx = -fz, rz = fx; // wektor w prawo
        for (double d = 1.5; d <= max; d += 0.5) {
            double px = x + fx * d, pz = z + fz * d;
            if (!ok(w, px, y, pz)
                    || !ok(w, px + rx * clear, y, pz + rz * clear)
                    || !ok(w, px - rx * clear, y, pz - rz * clear)) {
                return d - 0.5;
            }
        }
        return max;
    }

    /** Punkt jest jezdny, gdy pod nim jest lod i na wysokosci lodki nie ma sciany. */
    private static boolean ok(World w, double x, double y, double z) {
        if (!iceAt(w, x, y, z)) return false;
        BlockPos hp = BlockPos.ofFloored(x, y + 0.25, z);
        BlockState st = w.getBlockState(hp);
        return st.getCollisionShape(w, hp).isEmpty();
    }

    private static boolean iceAt(World w, double x, double y, double z) {
        for (double dy : new double[]{-0.5, -1.5}) {
            Block b = w.getBlockState(BlockPos.ofFloored(x, y + dy, z)).getBlock();
            if (b == Blocks.ICE || b == Blocks.PACKED_ICE || b == Blocks.BLUE_ICE || b == Blocks.FROSTED_ICE) {
                return true;
            }
        }
        return false;
    }

    // ---------- pomocnicze ----------
    private static void releaseKeys(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
    }

    private static void msg(String s) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(Text.literal("§b[IceBoatBot] §f" + s), false);
    }
}
