package de.mxrlon;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Hitboxen, Kill- und Mace-Effekte, gezeichnet mit Minecrafts eigenen Linien und Flächen. */
public class WorldFx {
    public static final List<String> KILL_TYPES = List.of("Blitz", "Aufleuchten", "Funkenregen",
            "Seelenaufstieg", "Schwarzes Loch", "Galaxie", "Supernova", "Konfetti", "Herzen", "Doppelhelix");
    public static final List<String> MACE_TYPES = List.of("Schockwelle", "Krater", "Lichtsäule",
            "Erdstacheln", "Trümmer", "Kuppel", "Meteor", "Tornado", "Runenkreis");

    private record Running(String type, Vec3 pos, long start, long length, int color, float size,
                           int seed, ClientLevel level) {}

    private static final List<Running> ACTIVE = new ArrayList<>();
    private static final Map<LivingEntity, Hit> HIT = new HashMap<>();

    private static final class Hit {
        long time = Util.getMillis();
        Vec3 pos;
        Hit(Vec3 pos) { this.pos = pos; }
    }
    private static int maceTarget = -1;
    private static long maceTime;

    public static void spawn(Config.Fx fx, Vec3 pos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !Config.data.enabled || !fx.on) return;
        for (String type : fx == Config.data.killFx ? KILL_TYPES : MACE_TYPES) {
            if (!fx.types.contains(type)) continue;
            long base = switch (type) {
                case "Krater", "Runenkreis", "Schwarzes Loch" -> 2200;
                case "Blitz" -> 650;
                case "Seelenaufstieg", "Galaxie", "Tornado", "Doppelhelix", "Herzen" -> 1800;
                default -> 1200;
            };
            ACTIVE.add(new Running(type, pos, Util.getMillis(), Math.max(150, (long) (base * fx.time)),
                    fx.color, fx.size, new Random().nextInt(), level));
        }
    }

    public static void preview(Config.Fx fx) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize().scale(5);
        spawn(fx, player.position().add(look));
    }

    private static void track(Entity entity) {
        if (entity instanceof LivingEntity target && !target.isDeadOrDying()) {
            HIT.put(target, new Hit(target.position()));
        }
    }

    /** Wird beim Schlag aufgerufen, der Mace-Effekt folgt erst mit der Bestätigung des Servers. */
    public static void attack(Entity target) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        track(target);
        if (player.getMainHandItem().is(Items.MACE)) {
            maceTarget = target.getId();
            maceTime = Util.getMillis();
        }
    }

    public static void damaged(int targetId, int causeId) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || causeId != mc.player.getId() || targetId == causeId) return;
        Entity target = mc.level.getEntity(targetId);
        if (target == null) return;
        track(target);
        if (targetId == maceTarget && Util.getMillis() - maceTime < 1500) {
            spawn(Config.data.maceFx, target.position());
            maceTarget = -1;
        }
    }

    /** Viele PvP-Server zeigen keinen Tod, melden den Kill aber im Chat. */
    private static void message(String text) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        boolean me = text.contains(player.getName().getString());
        boolean word = lower.matches("(?s).*(kill|slain|getötet|eliminiert|eliminated|besiegt).*");
        HIT.entrySet().removeIf(entry -> {
            LivingEntity target = entry.getKey();
            if (!(target instanceof Player) || Util.getMillis() - entry.getValue().time > 6000
                    || !text.contains(target.getName().getString()) || !(me || word)) return false;
            spawn(Config.data.killFx, entry.getValue().pos);
            return true;
        });
    }

    static void register() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> message(message.getString()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            long now = Util.getMillis();
            HIT.entrySet().removeIf(entry -> {
                LivingEntity target = entry.getKey();
                Hit hit = entry.getValue();
                long age = now - hit.time;
                if (mc.player == null || target.level() != mc.level || age > 6000) return true;
                boolean dead = target.isDeadOrDying()
                        || target instanceof Player other && other.isSpectator()
                        || target.isRemoved() && (target.getRemovalReason() == Entity.RemovalReason.KILLED
                        || age < 2000 && mc.player.position().distanceTo(hit.pos) < 24);
                if (!dead) {
                    if (target.isRemoved()) return true;
                    hit.pos = target.position();
                    return false;
                }
                spawn(Config.data.killFx, hit.pos);
                return true;
            });
        });
    }

    public static boolean shown(EntityType<?> type) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        return Config.data.hitHideAll ? Config.data.hitShown.contains(id) : !Config.data.hitHidden.contains(id);
    }

    /** Läuft jedes Bild innerhalb von Minecrafts Gizmo-Sammler. */
    public static void render(float partial) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !Config.data.enabled) return;
        if (Config.data.hitbox) hitboxes(mc, partial);
        long now = Util.getMillis();
        ACTIVE.removeIf(fx -> fx.level() != mc.level || now - fx.start() > fx.length());
        for (Running fx : ACTIVE) effect(fx, (now - fx.start()) / (float) fx.length());
    }

    private static void hitboxes(Minecraft mc, float partial) {
        var d = Config.data;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.isInvisible() || entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()
                    || entity.distanceToSqr(mc.player) > 64 * 64 || !shown(entity.getType())) continue;
            AABB box = entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position()));
            // crosshairPickEntity ist nur gesetzt, wenn das Ziel in Reichweite unter dem Fadenkreuz ist
            int color = entity == mc.crosshairPickEntity ? d.hitTarget : d.hitColor;
            Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | color, d.hitWidth));
        }
    }

    private static int alpha(int color, float a) {
        return ((int) (Math.clamp(a, 0f, 1f) * 255) << 24) | (color & 0xFFFFFF);
    }

    private static int light(int color, float part) {
        return net.minecraft.util.ARGB.srgbLerp(part, 0xFF000000 | color, 0xFFFFFFFF) & 0xFFFFFF;
    }

    private static float easeOut(float t) {
        float r = 1f - Math.clamp(t, 0f, 1f);
        return 1f - r * r * r;
    }

    private static Vec3 around(Vec3 c, double radius, double angle, double y) {
        return c.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

    /** Leuchtende Linie: breiter Schein, farbiger Kern, heller Mittelstrich. */
    private static void glow(Vec3 a, Vec3 b, int color, float al) {
        if (al <= 0.02f) return;
        Gizmos.line(a, b, alpha(color, al * 0.16f), 16f);
        Gizmos.line(a, b, alpha(color, al * 0.5f), 7f);
        Gizmos.line(a, b, alpha(light(color, 0.7f), al), 2.5f);
    }

    private static void circle(Vec3 c, double radius, double y, int color, float al) {
        for (int i = 0; i < 48; i++) {
            glow(around(c, radius, Math.PI * 2 * i / 48, y), around(c, radius, Math.PI * 2 * (i + 1) / 48, y),
                    color, al);
        }
    }

    private static void disc(Vec3 c, double inner, double outer, int color) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48, b = Math.PI * 2 * (i + 1) / 48;
            Vec3 p1 = around(c, inner, a, 0.04), p2 = around(c, outer, a, 0.04);
            Vec3 p3 = around(c, outer, b, 0.04), p4 = around(c, inner, b, 0.04);
            Gizmos.rect(p1, p2, p3, p4, GizmoStyle.fill(color));
            Gizmos.rect(p4, p3, p2, p1, GizmoStyle.fill(color));
        }
    }

    private static void dot(Vec3 p, int color, float al, float size) {
        if (al <= 0.02f) return;
        Gizmos.point(p, alpha(color, al * 0.3f), size * 2.2f);
        Gizmos.point(p, alpha(light(color, 0.5f), al), size);
    }

    private static void box(Vec3 mid, double x, double y, double z, int color) {
        Gizmos.cuboid(new AABB(mid.add(-x, -y, -z), mid.add(x, y, z)), GizmoStyle.fill(color));
    }

    private static void effect(Running fx, float t) {
        Vec3 pos = fx.pos(), mid = pos.add(0, 1, 0);
        // weich ein- und ausblenden
        float al = Math.min(1f, t / 0.08f) * Math.min(1f, (1f - t) / 0.45f);
        float out = easeOut(t), s = fx.size();
        int color = fx.color();
        Random random = new Random(fx.seed());
        double tau = Math.PI * 2;
        switch (fx.type()) {
            case "Blitz" -> {
                random.setSeed(fx.seed() + (Util.getMillis() - fx.start()) / 80);
                Vec3 from = pos.add(0, 12 * s, 0);
                for (int i = 1; i <= 14; i++) {
                    double spread = i == 14 ? 0 : 0.8 * s;
                    Vec3 to = pos.add((random.nextDouble() - 0.5) * spread, 12 * s * (1 - i / 14.0),
                            (random.nextDouble() - 0.5) * spread);
                    glow(from, to, color, al);
                    if (i % 3 == 0) glow(to, to.add(random.nextDouble() * 1.6 - 0.8, -1, random.nextDouble() * 1.6 - 0.8),
                            color, al * 0.6f);
                    from = to;
                }
                circle(pos, out * 1.5 * s, 0.05, color, al);
            }
            case "Aufleuchten" -> {
                for (int i = 0; i < 40; i++) {
                    Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                    glow(mid.add(dir.scale(out * 1.2 * s)), mid.add(dir.scale(out * 2.6 * s)), color, al * 0.8f);
                }
                dot(mid, color, al, 50f * s * (1 - t));
            }
            case "Funkenregen" -> {
                for (int i = 0; i < 70; i++) {
                    double angle = random.nextDouble() * tau, far = 1 + random.nextDouble() * 3 * s;
                    double up = 2 + random.nextDouble() * 4;
                    Vec3 p = around(pos, far * t, angle, 1 + up * t - 5 * t * t);
                    dot(p, color, al, 6f);
                }
            }
            case "Seelenaufstieg" -> {
                for (int k = 0; k < 5; k++) {
                    double angle = k * tau / 5;
                    for (int i = 0; i < 14; i++) {
                        double h = out * 4 * s - i * 0.14;
                        if (h < 0) continue;
                        double wob = angle + h * 1.4;
                        dot(around(pos, (0.7 - h * 0.08) * s, wob, h), color, al * (1 - i / 14f), 9f - i * 0.45f);
                    }
                }
                circle(pos, 0.9 * s, 0.05, color, al * 0.7f);
            }
            case "Schwarzes Loch" -> {
                double r = 2.4 * s * (1 - out * 0.7);
                box(mid, 0.22 * s * al, 0.22 * s * al, 0.22 * s * al, alpha(0x000000, al));
                for (int i = 0; i < 90; i++) {
                    double phase = (random.nextDouble() + t * 2.2) % 1.0;
                    double angle = random.nextDouble() * tau + phase * 7;
                    double far = r * (1 - phase) + 0.25;
                    dot(around(mid, far, angle, Math.sin(angle) * far * 0.2), color, al * (float) phase, 6f);
                }
                circle(mid, 0.55 * s, 0, color, al);
            }
            case "Galaxie" -> {
                for (int arm = 0; arm < 4; arm++) {
                    for (int i = 0; i < 26; i++) {
                        double far = i * 0.11 * s * (0.4 + out * 0.6);
                        double angle = arm * tau / 4 + i * 0.22 - t * 5;
                        dot(around(mid, far, angle, Math.cos(angle) * far * 0.25),
                                light(color, 1 - i / 26f), al, 10f - i * 0.28f);
                    }
                }
            }
            case "Supernova" -> {
                double r = 0.2 + out * 4 * s;
                for (int i = 0; i < 160; i++) {
                    Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                    dot(mid.add(dir.scale(r)), color, al, 6f);
                }
                circle(mid, r * 1.15, 0, color, al);
                dot(mid, 0xFFFFFF, al * (1 - t), 60f * s);
            }
            case "Konfetti" -> {
                int[] colors = {color, 0xFF5C8A, 0x5CD6FF, 0xFFD24A, 0x7CF08A};
                for (int i = 0; i < 90; i++) {
                    double angle = random.nextDouble() * tau, far = random.nextDouble() * 2.8 * s;
                    double up = 3 + random.nextDouble() * 3;
                    Vec3 p = around(pos, far * out, angle, 1 + up * out - 4.5 * t * t);
                    double flip = t * 25 + i;
                    Gizmos.line(p, p.add(Math.cos(flip) * 0.1, Math.sin(flip) * 0.1, Math.sin(flip) * 0.06),
                            alpha(colors[i % colors.length], al), 5f);
                }
            }
            case "Herzen" -> {
                for (int h = 0; h < 6; h++) {
                    Vec3 c = around(pos, 0.9 * s, h * tau / 6 + t, out * (1.5 + h % 3 * 0.6) + 0.5);
                    Vec3 last = null;
                    for (int i = 0; i <= 24; i++) {
                        double a = tau * i / 24;
                        double x = 16 * Math.pow(Math.sin(a), 3);
                        double y = 13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a);
                        Vec3 p = c.add(x * 0.012 * s * Math.cos(t * 4 + h), y * 0.012 * s, x * 0.012 * s * Math.sin(t * 4 + h));
                        if (last != null) glow(last, p, color, al);
                        last = p;
                    }
                }
            }
            case "Doppelhelix" -> {
                for (int i = 0; i < 40; i++) {
                    double h = i * 0.09 * s;
                    if (h > out * 3.6 * s) break;
                    double a = i * 0.35 + t * 7;
                    Vec3 p = around(pos, 0.7 * s, a, h), q = around(pos, 0.7 * s, a + Math.PI, h);
                    dot(p, color, al, 9f);
                    dot(q, light(color, 0.6f), al, 9f);
                    if (i % 4 == 0) Gizmos.line(p, q, alpha(color, al * 0.5f), 2f);
                }
            }
            case "Schockwelle" -> {
                for (int i = 0; i < 3; i++) {
                    float local = t * 1.35f - i * 0.17f;
                    if (local <= 0 || local >= 1) continue;
                    double radius = 0.3 + easeOut(local) * (4.5 - i * 0.6) * s;
                    disc(pos, Math.max(0, radius - 0.7 * s * (1 - local)), radius, alpha(color, (1 - local) * 0.3f));
                    circle(pos, radius, 0.06, color, 1 - local);
                }
            }
            case "Krater" -> {
                float open = easeOut(t * 5);
                disc(pos, 0, 1.3 * s * open, alpha(0x0A0A0A, al * 0.55f));
                circle(pos, 1.35 * s * open, 0.06, color, al);
                for (int i = 0; i < 11; i++) {
                    double angle = i * tau / 11 + random.nextDouble() * 0.4;
                    Vec3 from = around(pos, 1.3 * s * open, angle, 0.06);
                    for (int step = 1; step <= 4; step++) {
                        Vec3 to = around(pos, (1.3 + step * 0.55) * s * open,
                                angle + (random.nextDouble() - 0.5) * 0.3, 0.06);
                        Gizmos.line(from, to, alpha(0x101010, al), 8f - step);
                        Gizmos.line(from, to, alpha(color, al * (1 - step * 0.2f)), 2f);
                        from = to;
                    }
                }
            }
            case "Lichtsäule" -> {
                double wide = s * (0.3 + 0.7 * easeOut(t * 4)) * Math.min(1, (1 - t) * 1.8);
                for (int i = 1; i <= 5; i++) {
                    double half = 0.11 * i * wide;
                    box(pos.add(0, 8, 0), half, 8, half, alpha(light(color, 1 - i / 5f), al * (0.34f - i * 0.05f)));
                }
                circle(pos, 1.1 * s * out, 0.06, color, al);
            }
            case "Erdstacheln" -> {
                float rise = (float) Math.sin(Math.min(1f, t * 1.4f) * Math.PI);
                for (int i = 0; i < 14; i++) {
                    double angle = i * tau / 14, radius = (1.6 + i % 2 * 0.7) * s;
                    Vec3 tip = around(pos, radius * 1.12, angle, rise * (1.1 + random.nextDouble()) * s);
                    for (int k = -1; k <= 1; k++) {
                        glow(around(pos, radius, angle + k * 0.09, 0), tip, color, al);
                    }
                }
            }
            case "Trümmer" -> {
                for (int i = 0; i < 30; i++) {
                    double angle = random.nextDouble() * tau, far = 0.6 + random.nextDouble() * 2.8 * s;
                    double up = 2.5 + random.nextDouble() * 3;
                    double half = (0.06 + random.nextDouble() * 0.1) * s;
                    Vec3 p = around(pos, far * out, angle, Math.max(half, up * t * 2 - 7 * t * t));
                    box(p, half, half, half, alpha(i % 3 == 0 ? color : 0x3A3A42, al));
                }
                disc(pos, 0, out * 2 * s, alpha(color, al * 0.15f));
            }
            case "Kuppel" -> {
                double r = 0.4 + out * 3 * s;
                for (int ring = 0; ring < 4; ring++) {
                    double lift = ring * Math.PI / 8;
                    circle(pos, r * Math.cos(lift), r * Math.sin(lift) + 0.05, color, al * (1 - ring * 0.18f));
                }
            }
            case "Meteor" -> {
                float fall = Math.min(1f, t / 0.35f);
                if (fall < 1) {
                    Vec3 head = pos.add(5 * (1 - fall), 10 * (1 - fall), 3 * (1 - fall));
                    glow(head, head.add(1.5, 3, 0.9), color, 1f);
                    dot(head, color, 1f, 26f * s);
                } else {
                    float after = (t - 0.35f) / 0.65f;
                    double r = easeOut(after) * 3.5 * s;
                    circle(pos, r, 0.06, color, 1 - after);
                    dot(pos.add(0, 0.5, 0), color, 1 - after, 70f * s * (1 - after));
                    for (int i = 0; i < 40; i++) {
                        double angle = random.nextDouble() * tau;
                        dot(around(pos, r * random.nextDouble(), angle, random.nextDouble() * after * 2),
                                color, 1 - after, 7f);
                    }
                }
            }
            case "Tornado" -> {
                for (int strand = 0; strand < 3; strand++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 40; i++) {
                        double h = i / 40.0;
                        Vec3 p = around(pos, (0.25 + h * 1.4) * s, strand * tau / 3 + h * 9 - t * 14, h * 4 * s * out);
                        if (last != null) glow(last, p, color, al * (float) (1 - h * 0.6));
                        last = p;
                    }
                }
            }
            case "Runenkreis" -> {
                float open = easeOut(t * 4);
                double r = 2.3 * s * open, turn = t * 3;
                circle(pos, r, 0.06, color, al);
                circle(pos, r * 0.62, 0.06, color, al * 0.7f);
                for (int i = 0; i < 6; i++) {
                    glow(around(pos, r, turn + i * tau / 6, 0.06), around(pos, r, turn + (i + 2) * tau / 6, 0.06),
                            color, al * 0.8f);
                    Vec3 rune = around(pos, r * 0.82, -turn + i * tau / 6, 0.06);
                    glow(rune, rune.add(0, 0.5 * s + Math.sin(t * 12 + i) * 0.15, 0), color, al);
                }
            }
            default -> { }
        }
    }
}
