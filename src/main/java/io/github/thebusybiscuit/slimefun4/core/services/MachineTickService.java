package io.github.thebusybiscuit.slimefun4.core.services;

import io.github.bakedlibs.dough.config.Config;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.AContainer;

/**
 * This service reads {@code machine-ticks.yml} and allows server owners to override
 * how many Slimefun ticks a single operation of an {@link AContainer} machine takes.
 * <p>
 * One Slimefun tick equals {@code URID.custom-ticker-delay} Minecraft ticks
 * (10 by default, which is 0.5 seconds).
 * A value of {@code -1} (or a missing entry) means the machine keeps the duration of its recipes.
 */
public class MachineTickService {

    /**
     * The value which means "do not override, use the recipe's own duration".
     */
    public static final int DEFAULT = -1;

    private final Config config;
    private final Map<String, Integer> overrides = new ConcurrentHashMap<>();

    public MachineTickService(@Nonnull Config config) {
        this.config = config;
        config.getConfiguration()
                .options()
                .header("This file allows you to change how long a machine needs to process one item.\n"
                        + "The key is the id of the machine, the value is the amount of Slimefun ticks one\n"
                        + "operation takes. 1 Slimefun tick = 'URID.custom-ticker-delay' Minecraft ticks\n"
                        + "(10 by default, which is 0.5 seconds).\n"
                        + "Example: ELECTRIC_ORE_GRINDER: 4 means every operation takes 4 ticks (2 seconds).\n"
                        + "The total energy needed per item stays the same:\n"
                        + "a faster machine consumes more energy per tick.\n"
                        + "-1 means the machine keeps the duration of its recipes.\n"
                        + "The minimum is 1. Changes require a server restart.");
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
        overrides.clear();

        for (SlimefunItem item : items) {
            if (item instanceof AContainer) {
                config.setDefaultValue(item.getId(), DEFAULT);
                load(item.getId(), config.getInt(item.getId()));
            }
        }

        if (save) {
            config.save();
        }
    }

    private void load(@Nonnull String id, int ticks) {
        if (ticks == DEFAULT) {
            return;
        }

        if (ticks < 1) {
            Slimefun.logger()
                    .log(
                            Level.WARNING,
                            "Invalid value ''{0}'' for ''{1}'' in machine-ticks.yml, it must be at least 1 (or -1)."
                                    + " Using the default duration.",
                            new Object[] {ticks, id});
            return;
        }

        overrides.put(id, ticks);
    }

    /**
     * Resolves the amount of ticks an operation of the given machine takes.
     *
     * @param id
     *            The id of the machine
     * @param recipeTicks
     *            The duration of the recipe
     *
     * @return The configured amount of ticks, or {@code recipeTicks} if none was configured
     */
    public int getTicks(@Nonnull String id, int recipeTicks) {
        return overrides.getOrDefault(id, recipeTicks);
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

    /**
     * This overrides the value of a machine at runtime without touching the file.
     */
    void setOverride(@Nonnull String id, int ticks) {
        load(id, ticks);
    }
}
