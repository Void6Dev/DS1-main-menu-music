package com.void2.simplemusicplayer;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Stand-ins for what newer versions of Java have: Minecraft 1.20.1 still runs on Java 17. */
public final class Java17 {
    private Java17() {}

    public static int clamp(long value, int min, int max) {
        return (int) Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Like {@code Math.clamp(long, long, long)}; an own name, because integers would match the other methods as well. */
    public static long clampLong(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Threads that do not keep the game running. The second and later ones get a number after the name. */
    public static ThreadFactory daemons(String name, int priority) {
        AtomicInteger count = new AtomicInteger();
        return task -> {
            int number = count.incrementAndGet();
            Thread thread = new Thread(task, number == 1 ? name : name + "-" + number);
            thread.setDaemon(true);
            thread.setPriority(priority);
            return thread;
        };
    }
}
