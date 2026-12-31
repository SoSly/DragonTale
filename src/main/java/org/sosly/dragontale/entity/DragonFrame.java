package org.sosly.dragontale.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One sample of the dragon rig, in model pixels and radians. The torso pivot is (0, 16, 24). */
public final class DragonFrame {
    public static final int NECK_SEGMENTS = 5;
    public static final int TAIL_SEGMENTS = 12;
    private static final float[] SLEEP_NECK = {0.28F, 0.94F, 1.56F, 2.18F, 2.76F};
    private static final float[] CURLED_TAIL = {0.35F, 0.92F, 1.44F, 1.97F, 2.38F, 2.76F, 3.01F, 3.2F, 3.38F, 3.65F, 3.91F, 4.45F};
    private static final float[] SLEEP_DROP = {0.32F, 0.27F, 0.21F, 0.13F, 0.07F};
    private static final float[] SLEEP_LIFT = {1, 3, 4, 3};
    private final DragonStance stance;
    private final float time;
    private final float beat;
    private final Joint[] neck = new Joint[NECK_SEGMENTS];
    private final Joint[] tail = new Joint[TAIL_SEGMENTS];
    private final Joint head;

    public DragonFrame(DragonStance stance, float ticks) {
        this.stance = stance;
        time = ticks;
        beat = Mth.TWO_PI * ticks / switch (stance) {
            case FLY -> 13;
            case BACKWING -> 16;
            default -> 10;
        };
        head = bendNeck();
        bendTail();
    }

    public DragonStance stance() {
        return stance;
    }

    public boolean eyesClosed() {
        return stance == DragonStance.SLEEP || (stance == DragonStance.STAND || stance == DragonStance.SIT) && time % 107 >= 103;
    }

    public float chestRise() {
        return stance == DragonStance.SIT ? 0.65F * Mth.sin(time * 0.095F) : 0;
    }

    public float height() {
        return switch (stance) {
            case STAND -> 47 + 0.55F * Mth.sin(time * 0.095F);
            case SIT -> 47 + 4 * Mth.cos(pitch()) - 22 * Mth.sin(pitch());
            case SLEEP -> 17 + 1.45F * Mth.sin(time * 0.052F);
            case PERCH -> 48;
            case GLIDE -> 40;
            case FLY, HOVER, BACKWING -> 40 + 2.4F * Mth.cos(beat - 0.65F);
        };
    }

    public float pitch() {
        return switch (stance) {
            case SIT -> 0.83F;
            case HOVER -> 0.23F;
            case BACKWING -> 0.83F + 0.06F * Mth.cos(beat);
            case GLIDE -> -0.045F;
            default -> 0;
        };
    }

    public record Wing(float pitch, float sweep, float roll, float tip, float depth) {}

    public Wing wing() {
        float lift = Mth.sin(beat);
        float recovery = Mth.cos(beat);
        return switch (stance) {
            case STAND, SIT, SLEEP -> new Wing(-Mth.HALF_PI, -1.39F, -0.24F, 2.94F, 0.32F);
            case GLIDE -> new Wing(0.05F, -0.12F, -0.08F, 0.08F + 0.065F * Mth.sin(time * 0.12F), 1);
            case BACKWING -> new Wing(0.55F - 0.3F * recovery, 0.3F - 0.66F * recovery,
                -0.4F - 0.65F * lift, 0.45F + 0.55F * recovery, 1);
            case HOVER -> new Wing(0.25F - 0.35F * recovery, -0.12F - 0.22F * recovery,
                -0.22F - 0.94F * lift, 0.3F + 0.65F * recovery, 1);
            case PERCH -> new Wing(0.12F - 0.2F * recovery, -0.25F,
                -0.44F - 0.65F * lift, 0.36F + 0.49F * Mth.sin(beat + 2), 1);
            case FLY -> new Wing(0.12F - 0.2F * recovery, -0.25F,
                -0.13F - 0.82F * lift, 0.36F + 0.73F * Mth.sin(beat + 2), 1);
        };
    }

    public record Leg(float upper, float knee, float ankle) {
        private static Leg planted(boolean front, float height, float reach) {
            // Solve both links to a fixed ankle, including the model's off-axis knee and ankle pivots.
            float drop = height - (front ? 8 : 6);
            float thigh = front ? Mth.sqrt(20 * 20 + 1) : Mth.sqrt(32 * 32 + 4 * 4);
            float shin = front ? 23 : Mth.sqrt(31 * 31 + 4 * 4);
            float distance = Mth.sqrt(drop * drop + reach * reach);
            float direction = (float) Math.atan2(reach, drop);
            int bend = front ? 1 : -1;
            float upper = direction + bend * angle(thigh, distance, shin) - (float) Math.atan2(front ? -1 : -4, front ? 20 : 32);
            float lower = direction - bend * angle(shin, distance, thigh) - (float) Math.atan2(front ? 0 : 4, front ? 23 : 31);
            return new Leg(upper, lower - upper, -lower);
        }

        private static float angle(float a, float b, float c) {
            return (float) Math.acos(Mth.clamp((a * a + b * b - c * c) / (2 * a * b), -1, 1));
        }
    }

    public Leg leg(boolean front) {
        return switch (stance) {
            case STAND, PERCH -> Leg.planted(front, height(), front ? -4 : 5);
            case SLEEP -> Leg.planted(front, height(), front ? -6 : 4);
            case SIT -> {
                if (front) {
                    yield new Leg(pitch(), 0, 0);
                }
                var planted = Leg.planted(false, height() - 18 * Mth.sin(pitch()), 4);
                yield new Leg(planted.upper() + pitch(), planted.knee(), planted.ankle());
            }
            case HOVER -> front ? new Leg(0.48F, -0.51F, 0.65F) : new Leg(-0.17F, 0.83F, 0.37F);
            case BACKWING -> front ? new Leg(1.1F, -1.28F, 0.34F) : new Leg(-0.22F, 0.83F, -0.44F);
            case GLIDE, FLY -> front ? new Leg(1.48F, -2.77F, 1.49F) : new Leg(1.15F, 0.59F, 0.77F);
        };
    }

    public record Joint(float x, float y, float z, float pitch, float yaw) {
        private Joint next(float nextPitch, float nextYaw) {
            float reach = 10 * Mth.cos(pitch);
            return new Joint(x - reach * Mth.sin(yaw), y + 10 * Mth.sin(pitch), z - reach * Mth.cos(yaw), nextPitch, nextYaw);
        }
    }

    public Joint head() {
        return head;
    }

    public Joint neck(int index) {
        return neck[index];
    }

    public Joint tail(int index) {
        return tail[index];
    }

    private Joint bendNeck() {
        for (int i = 0; i < neck.length; i++) {
            float slope = switch (stance) {
                case STAND, PERCH -> -0.32F - 0.51F * Mth.sin(i * 0.74F);
                case SIT -> 0.06F + 0.14F * i - 0.02F * chestRise();
                case SLEEP -> (float) Math.asin((height() - 12) / 50);
                case HOVER -> 0.08F;
                case BACKWING -> 0.18F + 0.12F * i;
                case GLIDE, FLY -> -0.08F;
            };
            float turn = stance == DragonStance.SLEEP ? SLEEP_NECK[i] : 0;
            neck[i] = i == 0 ? new Joint(0, 20, -11, slope, turn) : neck[i - 1].next(slope, turn);
        }
        float nod = switch (stance) {
            case STAND, PERCH -> 0.12F;
            case SIT -> pitch() + 0.1F;
            case HOVER, BACKWING, GLIDE -> pitch();
            default -> 0;
        };
        return neck[neck.length - 1].next(nod, stance == DragonStance.SLEEP ? 3.48F : 0);
    }

    private void bendTail() {
        for (int i = 0; i < tail.length; i++) {
            float sway = switch (stance) {
                case SLEEP -> -CURLED_TAIL[i];
                case SIT -> -CURLED_TAIL[i] + 0.19F * Math.max(0, i - 8) * flick(i);
                case STAND -> 0.035F * i * flick(i);
                case HOVER, PERCH -> 0.024F * i * Mth.sin(time * 0.085F - i * 0.21F);
                case FLY, GLIDE -> 0.008F * i * Mth.sin(time * 0.12F - i * 0.31F);
                case BACKWING -> 0;
            };
            float slope = switch (stance) {
                case SLEEP -> sleepingTailPitch(i);
                case SIT -> seatedTailPitch(i, sway);
                case STAND, PERCH -> Math.min(0.55F, (11 - i) * 0.11F);
                case HOVER -> 0.26F + 0.22F * Mth.sin(i * 0.3F);
                case BACKWING -> 0.57F - 0.025F * i;
                case FLY -> 0.12F * Mth.sin(beat - i * 0.48F);
                case GLIDE -> 0.035F * Mth.sin(time * 0.09F - i * 0.3F);
            };
            float turn = Mth.PI + sway;
            tail[i] = i == 0 ? new Joint(0, 10, 59, slope, turn) : tail[i - 1].next(slope, turn);
        }
    }

    private float flick(int segment) {
        return Mth.sin(Mth.TWO_PI * Mth.clamp((time % 159 - 95 - segment) / 52, 0, 1));
    }

    private float sleepingTailPitch(int segment) {
        if (segment < SLEEP_DROP.length) {
            return (float) Math.asin((height() + 1) * SLEEP_DROP[segment] / 10);
        }
        if (segment >= 7 && segment < 11) {
            return (float) -Math.asin(SLEEP_LIFT[segment - 7] / 10);
        }
        return 0;
    }

    private float seatedTailPitch(int segment, float sway) {
        // Cancel the seated torso's tilt as the tail rounds the hip and lies along the ground.
        float drop = switch (segment) {
            case 0 -> 0.38F;
            case 1 -> 0.2F;
            default -> 0;
        };
        float vertical = Mth.cos(pitch());
        float forward = Mth.sin(pitch()) * Mth.cos(sway);
        return (float) (Math.asin(drop / Math.hypot(vertical, forward)) - Math.atan2(forward, vertical));
    }

    Vec3 worldOffset(float x, float y, float z) {
        return new Vec3(-x, 16 - y, z - 24).xRot(-pitch()).add(0, height(), -8).scale(1.0 / 16);
    }
}
