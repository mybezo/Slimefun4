package io.github.thebusybiscuit.slimefun4.core.services;

import io.github.bakedlibs.dough.config.Config;
import java.io.File;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;

class MachineSpeedServiceTest {

    @BeforeAll
    static void load() {
        MockBukkit.mock();
    }

    @AfterAll
    static void unload() {
        MockBukkit.unmock();
    }

    private MachineSpeedService create(Path dir) {
        return new MachineSpeedService(new Config(new File(dir.toFile(), "machine-speed.yml")));
    }

    @Test
    void usesRecipeTicksWhenNothingIsConfigured(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
    }

    @Test
    void multiplierKeepsRatioBetweenRecipes(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.setMultiplier("ELECTRIC_ORE_GRINDER", 2.0);

        Assertions.assertEquals(4, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(12, service.getTicks("ELECTRIC_ORE_GRINDER", 24));
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_FURNACE", 8));
    }

    @Test
    void multiplierBelowOneSlowsDown(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.setMultiplier("ELECTRIC_PRESS", 0.5);

        Assertions.assertEquals(16, service.getTicks("ELECTRIC_PRESS", 8));
    }

    @Test
    void neverGoesBelowOneTick(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.setMultiplier("ELECTRIC_ORE_GRINDER", 100.0);

        Assertions.assertEquals(1, service.getTicks("ELECTRIC_ORE_GRINDER", 2));
    }

    @Test
    void defaultMultiplierKeepsRecipeTicks(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.setMultiplier("ELECTRIC_ORE_GRINDER", 1.0);

        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
    }

    @Test
    void invalidValuesAreIgnored(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        Assertions.assertFalse(service.setMultiplier("ELECTRIC_ORE_GRINDER", 0));
        Assertions.assertFalse(service.setMultiplier("ELECTRIC_FURNACE", -2));
        Assertions.assertFalse(service.setMultiplier("ELECTRIC_PRESS", Double.NaN));

        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_FURNACE", 8));
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_PRESS", 8));
    }

    @Test
    void commandValuesAreSavedToTheFile(@TempDir Path dir) {
        MachineSpeedService service = create(dir);

        Assertions.assertTrue(service.set("ELECTRIC_ORE_GRINDER", 2.0));
        Assertions.assertEquals(2.0, service.getMultiplier("ELECTRIC_ORE_GRINDER"));
        Assertions.assertEquals(4, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(
                2.0,
                new Config(new File(dir.toFile(), "machine-speed.yml"))
                        .getConfiguration()
                        .getDouble("ELECTRIC_ORE_GRINDER"));

        Assertions.assertFalse(service.set("ELECTRIC_ORE_GRINDER", -1));
        Assertions.assertEquals(2.0, service.getMultiplier("ELECTRIC_ORE_GRINDER"));
    }

    @Test
    void nextFactorIsSmoothedAndClamped() {
        Assertions.assertEquals(1.0, MachineSpeedService.nextFactor(1.0, 0.5, 8.0));
        Assertions.assertEquals(1.9, MachineSpeedService.nextFactor(1.0, 4.0, 8.0), 1e-9);
        Assertions.assertEquals(8.0, MachineSpeedService.nextFactor(8.0, 100.0, 8.0));
        Assertions.assertEquals(1.0, MachineSpeedService.nextFactor(1.0, Double.NaN, 8.0));
    }

    @Test
    void automaticFactorSpeedsUpMachinesAndGenerators(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.setAuto(true);

        // Cycles which take 2 seconds instead of 0.5 seconds (tick rate 10)
        long now = 1_000_000_000L;
        for (int i = 0; i < 40; i++) {
            service.recordCycle(now, 10);
            now += 2_000_000_000L;
        }

        Assertions.assertEquals(4.0, service.getFactor(), 0.01);
        Assertions.assertEquals(2, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(120, service.scaleGeneration(30));

        service.setAuto(false);
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(30, service.scaleGeneration(30));
    }

    @Test
    void addonMachinesCanBeRegisteredAndConfigured(@TempDir Path dir) {
        MachineSpeedService service = create(dir);
        service.registerMachine("ADDON_MACHINE");

        Assertions.assertTrue(service.isMachine("ADDON_MACHINE"));
        Assertions.assertTrue(service.getMachineIds().contains("ADDON_MACHINE"));
        Assertions.assertEquals(1.0, service.getSpeed("ADDON_MACHINE"));

        Assertions.assertTrue(service.set("ADDON_MACHINE", 2.0));
        Assertions.assertEquals(2.0, service.getSpeed("ADDON_MACHINE"));
        Assertions.assertEquals(4, service.getTicks("ADDON_MACHINE", 8));
    }

    @Test
    void totalEnergyStaysTheSame() {
        for (int perTick : new int[] {1, 7, 30, 512}) {
            for (int base : new int[] {1, 8, 20}) {
                for (int ticks : new int[] {1, 3, 4, 8, 40}) {
                    long sum = 0;

                    for (int progress = 0; progress <= ticks; progress++) {
                        long amount = MachineSpeedService.getEnergyForTick(perTick, base, ticks, progress);
                        Assertions.assertTrue(amount >= 0);
                        sum += amount;
                    }

                    Assertions.assertEquals((base + 1L) * perTick, sum);
                }
            }
        }
    }
}
