package io.github.thebusybiscuit.slimefun4.core.services;

import io.github.bakedlibs.dough.config.Config;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.AContainer;

/**
 * This service reads {@code machine-speed.yml} and allows server owners to configure a speed multiplier
 * for every {@link AContainer} machine. Compressed machines follow the multiplier of their original machine.
 * <p>
 * A multiplier of {@code 2.0} makes every recipe of the machine twice as fast, {@code 0.5} twice as slow
 * and {@code 1.0} keeps the duration of the recipes. The ratio between recipes is preserved.
 * One Slimefun tick equals {@code URID.custom-ticker-delay} Minecraft ticks
 * (10 by default, which is 0.5 seconds), so an operation can never take less than one tick.
 */
public class MachineSpeedService {

    /**
     * The multiplier which keeps the duration of the recipes.
     */
    public static final double DEFAULT = 1.0;

    private final Config config;
    private final Map<String, Double> multipliers = new ConcurrentHashMap<>();
    private final Set<String> machineIds = ConcurrentHashMap.newKeySet();
    private final Set<String> externalIds = ConcurrentHashMap.newKeySet();

    private static final double SMOOTHING = 0.3;

    private volatile boolean auto = false;
    private volatile boolean generators = true;
    private volatile double maxFactor = 8.0;
    private volatile double factor = 1.0;
    private volatile long lastCycle = 0;

    public MachineSpeedService(@Nonnull Config config) {
        this.config = config;
        config.getConfiguration()
                .options()
                .header("This file allows you to change how fast a machine processes items.\n"
                        + "The key is the id of the machine, the value is a speed multiplier.\n"
                        + "2.0 = twice as fast, 0.5 = twice as slow, 1.0 = default speed.\n"
                        + "Example: ELECTRIC_ORE_GRINDER: 2.0 makes a 4 second recipe take 2 seconds.\n"
                        + "The ratio between the recipes of a machine is preserved.\n"
                        + "Compressed machines use the multiplier of their original machine.\n"
                        + "One operation takes at least 1 Slimefun tick\n"
                        + "(1 tick = 'URID.custom-ticker-delay' Minecraft ticks, 10 by default = 0.5 seconds).\n"
                        + "The total energy needed per item stays the same:\n"
                        + "a faster machine consumes more energy per tick.\n"
                        + "\n"
                        + "settings.auto: measures how much longer a Slimefun tick cycle takes than it should\n"
                        + "(because many machines are ticking) and speeds up the machines by that factor, so\n"
                        + "a recipe takes the same real time as on a light server.\n"
                        + "settings.max-factor: the highest factor the automatic mode may use.\n"
                        + "settings.generators: whether generators produce the same factor more energy per tick.\n"
                        + "Use '/sf tick speed reload' to apply changes made to this file.");
        config.getConfiguration().options().copyHeader(true);
    }

    /**
     * This registers all {@link AContainer} machines, adds missing entries to the file and loads the values.
     *
     * @param items
     *            The {@link SlimefunItem SlimefunItems} to register
     * @param save
     *            Whether the file should be saved
     */
    public void register(@Nonnull Collection<SlimefunItem> items, boolean save) {
        multipliers.clear();
        machineIds.clear();

        config.setDefaultValue("settings.auto", false);
        config.setDefaultValue("settings.max-factor", 8.0);
        config.setDefaultValue("settings.generators", true);
        loadSettings();

        for (SlimefunItem item : items) {
            // Compressed machines use the speed of their original machine
            if (item instanceof AContainer machine
                    && machine.getCompressedBase() == null
                    && machine.hasSpeedMultiplier()) {
                registerMachine(item.getId(), false);
            }
        }

        // Machines of addons which registered themselves with registerMachine(String)
        for (String id : externalIds) {
            registerMachine(id, false);
        }

        if (save) {
            config.save();
        }
    }

    private void loadSettings() {
        auto = config.getConfiguration().getBoolean("settings.auto", false);
        generators = config.getConfiguration().getBoolean("settings.generators", true);
        double max = config.getConfiguration().getDouble("settings.max-factor", 8.0);
        maxFactor = max >= 1 && !Double.isInfinite(max) ? max : 8.0;
        factor = 1.0;
        lastCycle = 0;
    }

    /**
     * This reloads the machine-speed.yml file.
     *
     * @return The amount of machines which have a multiplier now
     */
    public int reload() {
        config.reload();
        multipliers.clear();
        loadSettings();

        for (String id : machineIds) {
            loadMultiplier(id);
        }

        return multipliers.size();
    }

    /**
     * Calculates the next smoothed factor.
     *
     * @param current
     *            The current factor
     * @param ratio
     *            How many times longer the last cycle took than expected
     * @param max
     *            The highest allowed factor
     *
     * @return The new factor, between 1 and {@code max}
     */
    static double nextFactor(double current, double ratio, double max) {
        double target = ratio >= 1.0 ? Math.min(max, ratio) : 1.0;
        return Math.max(1.0, Math.min(max, current + SMOOTHING * (target - current)));
    }

    /**
     * This is called by the {@link io.github.thebusybiscuit.slimefun4.implementation.tasks.TickerTask}
     * every time a tick cycle starts. It measures the time since the last cycle.
     *
     * @param now
     *            The current {@link System#nanoTime()}
     * @param tickRate
     *            The amount of Minecraft ticks a cycle should take
     */
    public void recordCycle(long now, int tickRate) {
        long last = lastCycle;
        lastCycle = now;

        if (!auto || last == 0 || tickRate < 1) {
            return;
        }

        double expected = tickRate * 50_000_000.0;
        factor = nextFactor(factor, (now - last) / expected, maxFactor);
    }

    public boolean isAuto() {
        return auto;
    }

    public boolean isGenerators() {
        return generators;
    }

    public double getMaxFactor() {
        return maxFactor;
    }

    /**
     * @return The current automatic factor, 1 if the automatic mode is off
     */
    public double getFactor() {
        return auto ? factor : 1.0;
    }

    /**
     * Turns the automatic mode on or off and saves it to the file.
     */
    public void setAuto(boolean enabled) {
        auto = enabled;
        factor = 1.0;
        lastCycle = 0;
        config.setValue("settings.auto", enabled);
        config.save();
    }

    /**
     * Scales the energy generated by a provider in one tick by the automatic factor.
     */
    public long scaleGeneration(long energy) {
        double f = getFactor();

        if (!generators || f <= 1.0 || energy <= 0) {
            return energy;
        }

        return (long) Math.min(Long.MAX_VALUE / 4.0, Math.round(energy * f));
    }

    private void registerMachine(@Nonnull String id, boolean external) {
        if (external) {
            externalIds.add(id);
        }

        machineIds.add(id);
        config.setDefaultValue(id, DEFAULT);
        loadMultiplier(id);
    }

    private void loadMultiplier(@Nonnull String id) {
        double multiplier = config.getConfiguration().getDouble(id, DEFAULT);

        if (!setMultiplier(id, multiplier)) {
            Slimefun.logger()
                    .log(
                            Level.WARNING,
                            "Invalid value ''{0}'' for ''{1}'' in machine-speed.yml, it must be greater than 0."
                                    + " Using the default speed.",
                            new Object[] {multiplier, id});
        }
    }

    /**
     * This allows an addon to register one of its own machines, which does not extend {@link AContainer},
     * so that it appears in {@code machine-speed.yml} and can be configured with the commands.
     * The addon then uses {@link #getTicks(String, int)} to get the duration of an operation
     * and {@link #getSpeed(String)} to scale the energy it consumes per tick.
     * The file is saved when Slimefun finished loading.
     *
     * @param id
     *            The id of the machine
     */
    public void registerMachine(@Nonnull String id) {
        registerMachine(id, true);
    }

    /**
     * Returns the speed of a machine: its multiplier times the automatic factor.
     * It is 1 if the machine runs at its default speed.
     *
     * @param id
     *            The id of the machine
     *
     * @return The speed, greater than 0
     */
    public double getSpeed(@Nonnull String id) {
        return multipliers.getOrDefault(id, DEFAULT) * getFactor();
    }

    /**
     * @return Whether the given multiplier can be used
     */
    public static boolean isValid(double multiplier) {
        return multiplier > 0 && !Double.isInfinite(multiplier);
    }

    /**
     * @return Whether the given multiplier was valid and has been applied
     */
    boolean setMultiplier(@Nonnull String id, double multiplier) {
        if (!isValid(multiplier)) {
            return false;
        }

        if (multiplier == DEFAULT) {
            multipliers.remove(id);
        } else {
            multipliers.put(id, multiplier);
        }

        return true;
    }

    /**
     * Sets the multiplier of a machine, takes effect for operations started afterwards
     * and saves it to the file.
     *
     * @return Whether the multiplier was valid
     */
    public boolean set(@Nonnull String id, double multiplier) {
        if (!setMultiplier(id, multiplier)) {
            return false;
        }

        config.setValue(id, multiplier);
        config.save();
        return true;
    }

    /**
     * Sets the multiplier of every registered machine and saves the file once.
     *
     * @return The amount of machines changed, or -1 if the multiplier was invalid
     */
    public int setAll(double multiplier) {
        if (!isValid(multiplier)) {
            return -1;
        }

        for (String id : machineIds) {
            setMultiplier(id, multiplier);
            config.setValue(id, multiplier);
        }

        config.save();
        return machineIds.size();
    }

    public boolean isMachine(@Nonnull String id) {
        return machineIds.contains(id);
    }

    public double getMultiplier(@Nonnull String id) {
        return multipliers.getOrDefault(id, DEFAULT);
    }

    /**
     * @return The ids of all machines which can be configured, sorted
     */
    @Nonnull
    public List<String> getMachineIds() {
        List<String> list = new ArrayList<>(machineIds);
        Collections.sort(list);
        return list;
    }

    /**
     * Resolves the amount of ticks an operation of the given machine takes.
     *
     * @param id
     *            The id of the machine
     * @param recipeTicks
     *            The duration of the recipe
     *
     * @return The recipe duration divided by the configured multiplier and the automatic factor, rounded,
     *         but at least 1 (the recipe duration itself if the speed is 1)
     */
    public int getTicks(@Nonnull String id, int recipeTicks) {
        double speed = multipliers.getOrDefault(id, DEFAULT) * getFactor();

        if (speed == DEFAULT) {
            return recipeTicks;
        }

        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(recipeTicks / speed)));
    }

    /**
     * Calculates how much energy has to be taken at the given progress of an operation so that the
     * <b>total</b> energy of the operation stays the same as without an override.
     * A machine takes charge on every tick of an operation including the finishing one,
     * so an operation has {@code ticks + 1} charging ticks.
     * The total is spread over the new amount of ticks without rounding errors.
     *
     * @param perTick
     *            The energy the machine consumes per tick by default
     * @param baseTicks
     *            The default duration of the recipe
     * @param newTicks
     *            The configured duration
     * @param progress
     *            The current progress of the operation (starting at 0)
     *
     * @return The amount of energy to take on this tick
     */
    public static long getEnergyForTick(long perTick, int baseTicks, int newTicks, int progress) {
        long total = (baseTicks + 1L) * perTick;
        long steps = newTicks + 1L;
        return ((progress + 1L) * total) / steps - (progress * total) / steps;
    }
}
