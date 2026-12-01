package io.github.thebusybiscuit.slimefun4.core.services;

import io.github.bakedlibs.dough.config.Config;
import java.io.File;
import java.nio.file.Path;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MachineTickServiceTest {

    private MachineTickService create(Path dir) {
        return new MachineTickService(new Config(new File(dir.toFile(), "machine-ticks.yml")));
    }

    @Test
    void usesRecipeTicksWhenNothingIsConfigured(@TempDir Path dir) {
        MachineTickService service = create(dir);
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
    }

    @Test
    void overridesRecipeTicks(@TempDir Path dir) {
        MachineTickService service = create(dir);
        service.setOverride("ELECTRIC_ORE_GRINDER", 4);

        Assertions.assertEquals(4, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_FURNACE", 8));
    }

    @Test
    void defaultValueKeepsRecipeTicks(@TempDir Path dir) {
        MachineTickService service = create(dir);
        service.setOverride("ELECTRIC_ORE_GRINDER", MachineTickService.DEFAULT);

        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
    }

    @Test
    void invalidValuesAreIgnored(@TempDir Path dir) {
        MachineTickService service = create(dir);
        service.setOverride("ELECTRIC_ORE_GRINDER", 0);
        service.setOverride("ELECTRIC_FURNACE", -5);

        Assertions.assertEquals(8, service.getTicks("ELECTRIC_ORE_GRINDER", 8));
        Assertions.assertEquals(8, service.getTicks("ELECTRIC_FURNACE", 8));
    }
}
