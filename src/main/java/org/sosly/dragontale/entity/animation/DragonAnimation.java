package org.sosly.dragontale.entity.animation;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.animation.pose.FlightAnimation;

public final class DragonAnimation {
    private static final int HISTORY = 32;
    private final float[] rotation = new float[HISTORY];
    private final double[] elevation = new double[HISTORY];
    private final float[] slopes = new float[HISTORY];
    private FlightAnimation flight;
    private DragonFrame previousFrame;
    private int cursor = -1;
    private float previousBank;
    private float bank;
    private float previousFlap;
    private float flap;
    private float perch;
    private float headPitch;
    private float jawOpening;
    private DragonStance stance;
    private DragonFrame frame;
    private long stanceTicks;

    public void tick(float yaw, double height, Vec3 velocity, float perch, float headPitch, float jawOpening) {
        if (cursor < 0) {
            Arrays.fill(rotation, yaw);
            Arrays.fill(elevation, height);
        }
        cursor = (cursor + 1) % HISTORY;
        rotation[cursor] = yaw;
        elevation[cursor] = height;
        this.perch = perch;
        this.headPitch = headPitch;
        this.jawOpening = jawOpening;
        previousFlap = flap;
        float rate = (float) (0.2 * Math.pow(2, velocity.y) / (1 + 10 * velocity.horizontalDistance()));
        flap += Mth.lerp(perch, rate, 0.1F);
    }

    public void tickBank(float radians) {
        previousBank = bank;
        bank = radians;
    }

    public float bank(float partialTick) {
        return Mth.lerp(partialTick, previousBank, bank);
    }

    public void tickStance(DragonStance stance, long elapsed) {
        flight = null;
        previousFrame = null;
        this.stance = stance;
        stanceTicks = Math.max(1, elapsed);
        frame = stance == null ? null : stance.sample(stanceTicks);
    }

    public void tickFlight(DragonStance stance, long elapsed, long time, float angle) {
        if (flight == null) {
            flight = new FlightAnimation();
            Arrays.fill(slopes, 0);
        }
        slopes[cursor] = Mth.approach(slope(1), angle, 0.14F);
        previousFrame = frame;
        frame = flight.sample(this, previousFrame, stance, elapsed, time);
    }

    public float slope(int age) {
        return slopes[index(age)];
    }

    public float bodyYaw(float partialTick) {
        if (flight == null) {
            return yaw(0, partialTick);
        }
        return Mth.rotLerp(0.5F, yaw(2, partialTick), yaw(4, partialTick));
    }

    public void levelWings(long elapsed) {
        bank = 0;
        frame = DragonStance.GLIDE.sample(Math.max(1, elapsed));
    }

    public DragonFrame frame(float partialTick) {
        if (frame == null || partialTick == 1) {
            return frame;
        }
        if (flight != null) {
            return previousFrame == null ? frame : previousFrame.lerp(frame, partialTick);
        }
        return stance.sample(stanceTicks - 1 + partialTick);
    }

    public void holdPose(float yaw, double height, float perch, float headPitch, float jawOpening) {
        if (cursor < 0) {
            tick(yaw, height, Vec3.ZERO, perch, headPitch, jawOpening);
        }
        freeze();
        float turn = Mth.wrapDegrees(yaw - rotation[cursor]);
        double rise = height - elevation[cursor];
        if (turn == 0 && rise == 0) {
            return;
        }
        for (int i = 0; i < HISTORY; i++) {
            rotation[i] += turn;
            elevation[i] += rise;
        }
    }

    public void holdWings() {
        flap = 0.5F;
        previousFlap = flap;
    }

    public void freeze() {
        previousFrame = frame;
        previousBank = bank;
        previousFlap = flap;
    }

    public float previousFlap() {
        return previousFlap;
    }

    public float flap() {
        return flap;
    }

    public float headPitch() {
        return headPitch;
    }

    public float jawOpening() {
        return jawOpening;
    }

    public float yaw(int age, float partialTick) {
        return Mth.rotLerp(partialTick, rotation[index(age + 1)], rotation[index(age)]);
    }

    public double height(int age, float partialTick) {
        return Mth.lerp(partialTick, elevation[index(age + 1)], elevation[index(age)]);
    }

    private int index(int age) {
        return Math.floorMod(cursor - age, HISTORY);
    }

    public float pitch(float partialTick) {
        return (float) (height(5, partialTick) - height(10, partialTick)) * 10;
    }

    public float neckOffset(int segment, double[] origin, double[] sample) {
        float flight = segment == 6 ? 0 : (float) (sample[1] - origin[1]);
        return Mth.lerp(perch, flight, segment);
    }

    public double headHeight() {
        return Mth.lerp(perch, height(5, 1) - height(0, 1), -1);
    }
}
