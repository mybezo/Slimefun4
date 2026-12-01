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

    public MachineSpeedService(@Nonnull Config config) {
        this.config = config;
        config.getConfiguration()
                .options()
                .header("This file allows you to change how fast a machine processes items.\n"
                        + "The key is the id of the machine, the value is a speed multiplier.\n"
                        + "2.0 = twice as fast, 0.5 = twice as slow, 1.0 = default speed.\n"
                        + "Example: ELECTRIC_ORE_GRINDER: 2.0 makes a 4 second recipe take 2 seconds.\n"
                        + "The ratio between the recipes of a machine is preserved.\n"
                        + "One operation takes at least 1 Slimefun tick\n"
                        + "(1 tick = 'URID.custom-ticker-delay' Minecraft ticks, 10 by default = 0.5 seconds).\n"
                        + "The total energy needed per item stays the same:\n"
                        + "a faster machine consumes more energy per tick.\n"
                        + "Changes require a server restart.");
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

        for (SlimefunItem item : items) {
            // Compressed machines use the speed of their original machine
            if (item instanceof AContainer machine && machine.getCompressedBase() == null) {
                machineIds.add(item.getId());
                config.setDefaultValue(item.getId(), DEFAULT);
                double multiplier = config.getConfiguration().getDouble(item.getId(), DEFAULT);

                if (!setMultiplier(item.getId(), multiplier)) {
                    Slimefun.logger()
                            .log(
                                    Level.WARNING,
                                    "Invalid value ''{0}'' for ''{1}'' in machine-speed.yml, it must be greater than 0."
                                            + " Using the default speed.",
                                    new Object[] {multiplier, item.getId()});
                }
            }
        }

        if (save) {
            config.save();
        }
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
     * @return The recipe duration divided by the configured multiplier, rounded, but at least 1
     *         (the recipe duration itself if no multiplier was configured)
     */
    public int getTicks(@Nonnull String id, int recipeTicks) {
        Double multiplier = multipliers.get(id);

        if (multiplier == null) {
            return recipeTicks;
        }

        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(recipeTicks / multiplier)));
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
