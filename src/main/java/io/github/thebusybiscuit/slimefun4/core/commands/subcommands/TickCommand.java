package io.github.thebusybiscuit.slimefun4.core.commands.subcommands;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.commands.SlimefunCommand;
import io.github.thebusybiscuit.slimefun4.core.commands.SubCommand;
import io.github.thebusybiscuit.slimefun4.core.services.MachineSpeedService;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import java.util.Locale;
import javax.annotation.Nonnull;
import javax.annotation.ParametersAreNonnullByDefault;
import org.bukkit.FluidCollisionMode;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

/**
 * @author balugaq
 */
public class TickCommand extends SubCommand {
    @ParametersAreNonnullByDefault
    public TickCommand(Slimefun plugin, SlimefunCommand cmd) {
        super(plugin, cmd, "tick", false);
    }

    @Override
    public void onExecute(@Nonnull CommandSender sender, @Nonnull String[] args) {
        if (sender.hasPermission("slimefun.command.tick") || sender instanceof ConsoleCommandSender) {
            if (args.length >= 2 && (args[1].equalsIgnoreCase("speed") || args[1].equalsIgnoreCase("machine"))) {
                onSpeed(sender, args);
                return;
            }

            if (args.length == 1) {
                Slimefun.getTickerTask().setTickFreeze(!Slimefun.getTickerTask().isTickFreeze());
                Slimefun.getLocalization()
                        .sendMessage(
                                sender,
                                "messages.tick-mode",
                                true,
                                msg -> msg.replace(
                                        "%mode%",
                                        Slimefun.getTickerTask().isTickFreeze()
                                                ? Slimefun.getLocalization().getMessage("messages.tick-freeze-on")
                                                : Slimefun.getLocalization().getMessage("messages.tick-freeze-off")));
                return;
            }

            if (args.length == 2) {
                if (sender instanceof Player player && args[1].equalsIgnoreCase("at")) {
                    Block b = player.getTargetBlockExact(8, FluidCollisionMode.NEVER);
                    if (b != null) {
                        SlimefunItem sf = StorageCacheUtils.getSlimefunItem(b.getLocation());
                        if (sf != null) {
                            Slimefun.getTickerTask().setTickFreezePredicate(entry -> {
                                var l = entry.getLocation();
                                return l.getWorld()
                                                .getName()
                                                .equals(b.getLocation()
                                                        .getWorld()
                                                        .getName())
                                        && l.getBlockX() == b.getLocation().getBlockX()
                                        && l.getBlockY() == b.getLocation().getBlockY()
                                        && l.getBlockZ() == b.getLocation().getBlockZ();
                            });
                            return;
                        }
                    }

                    SlimefunItem sf =
                            SlimefunItem.getByItem(player.getInventory().getItemInMainHand());
                    if (sf != null) {
                        Slimefun.getTickerTask()
                                .setTickFreezePredicate(
                                        entry -> entry.getItem().getId().equals(sf.getId()));
                        return;
                    }

                    Slimefun.getTickerTask().setTickFreezePredicate(entry -> false);

                    Slimefun.getLocalization().sendMessage(sender, "messages.tick-freeze-predicate-reset", true);
                    return;
                } else if (args[1].equalsIgnoreCase("show")) {
                    Slimefun.getTickerTask().showWaitingList();
                    return;
                } else if (args[1].equalsIgnoreCase("freeze")) {
                    Slimefun.getTickerTask().setTickFreeze(true);
                    Slimefun.getLocalization()
                            .sendMessage(
                                    sender,
                                    "messages.tick-mode",
                                    true,
                                    msg -> msg.replace(
                                            "%mode%",
                                            Slimefun.getLocalization().getMessage("messages.tick-freeze-on")));
                    return;
                } else if (args[1].equalsIgnoreCase("unfreeze")) {
                    Slimefun.getTickerTask().setTickFreezePredicate(entry -> false);
                    Slimefun.getTickerTask().setTickFreeze(false);
                    Slimefun.getLocalization()
                            .sendMessage(
                                    sender,
                                    "messages.tick-mode",
                                    true,
                                    msg -> msg.replace(
                                            "%mode%",
                                            Slimefun.getLocalization().getMessage("messages.tick-freeze-off")));
                    return;
                } else if (args[1].equalsIgnoreCase("query")) {
                    Slimefun.getLocalization()
                            .sendMessage(
                                    sender,
                                    "messages.tick-query",
                                    true,
                                    msg -> msg.replace(
                                                    "%mode%",
                                                    Slimefun.getTickerTask().isTickFreeze()
                                                            ? Slimefun.getLocalization()
                                                                    .getMessage("messages.tick-freeze-on")
                                                            : Slimefun.getLocalization()
                                                                    .getMessage("messages.tick-freeze-off"))
                                            .replace(
                                                    "%tick-rate%",
                                                    ""
                                                            + Slimefun.getTickerTask()
                                                                    .getTickRate()));
                    return;
                } else {
                    SlimefunItem item = SlimefunItem.getById(args[1].toUpperCase(Locale.ROOT));
                    if (item != null) {
                        Slimefun.getTickerTask()
                                .setTickFreezePredicate(entry -> entry.getItem().equals(item));
                    } else {
                        Slimefun.getLocalization().sendMessage(sender, "messages.not-found");
                    }
                    return;
                }
            }

            if (args[1].equalsIgnoreCase("rate") && args.length == 3) {
                try {
                    int rate = Integer.parseInt(args[2]);
                    Slimefun.getTickerTask().setTickRate(rate);
                    Slimefun.getLocalization()
                            .sendMessage(
                                    sender,
                                    "messages.tick-rate",
                                    true,
                                    msg -> msg.replace("%tick-rate%", String.valueOf(rate)));
                } catch (NumberFormatException e) {
                    Slimefun.getLocalization().sendMessage(sender, "messages.not-a-number", true);
                }
                return;
            }

            if (args.length >= 4) {
                int offset = 0;
                if (args.length == 5) {
                    offset = 1;
                }
                String worldname = args.length == 5
                        ? args[1]
                        : (sender instanceof Player p ? p.getWorld().getName() : "world");
                try {
                    int x = Integer.parseInt(args[1 + offset]);
                    int y = Integer.parseInt(args[2 + offset]);
                    int z = Integer.parseInt(args[3 + offset]);
                    Slimefun.getTickerTask().setTickFreezePredicate(entry -> {
                        var l = entry.getLocation();
                        return l.getWorld().getName().equals(worldname)
                                && l.getBlockX() == x
                                && l.getBlockY() == y
                                && l.getBlockZ() == z;
                    });
                    return;
                } catch (NumberFormatException e) {
                    Slimefun.getLocalization().sendMessage(sender, "messages.not-a-number", true);
                    return;
                }
            }

            Slimefun.getLocalization()
                    .sendMessage(
                            sender,
                            "messages.usage",
                            true,
                            msg -> msg.replace("%usage%", "/sf tick (<x> <y> <z> | <Slimefun Item>)"));
        } else {
            Slimefun.getLocalization().sendMessage(sender, "messages.no-permission", true);
        }
    }

    /**
     * Handles {@code /sf tick speed (<machine id> | all) [<multiplier>]}.
     */
    private void onSpeed(@Nonnull CommandSender sender, @Nonnull String[] args) {
        MachineSpeedService service = Slimefun.getMachineSpeedService();

        if (args.length < 3 || args.length > 4) {
            sendSpeedUsage(sender);
            return;
        }

        if (onSpeedSetting(sender, service, args)) {
            return;
        }

        boolean all = args[2].equalsIgnoreCase("all");
        String id = args[2].toUpperCase(Locale.ROOT);

        if (args.length == 3) {
            if (all) {
                sendSpeedUsage(sender);
            } else if (service.isMachine(id)) {
                Slimefun.getLocalization()
                        .sendMessage(
                                sender,
                                "messages.tick-speed-query",
                                true,
                                msg -> msg.replace("%id%", id)
                                        .replace("%speed%", String.valueOf(service.getMultiplier(id))));
            } else {
                Slimefun.getLocalization().sendMessage(sender, "messages.not-found", true);
            }
            return;
        }

        if (!all && !service.isMachine(id)) {
            Slimefun.getLocalization().sendMessage(sender, "messages.not-found", true);
            return;
        }

        double speed;
        try {
            speed = Double.parseDouble(args[3]);
        } catch (NumberFormatException e) {
            Slimefun.getLocalization().sendMessage(sender, "messages.not-a-number", true);
            return;
        }

        if (!MachineSpeedService.isValid(speed)) {
            Slimefun.getLocalization().sendMessage(sender, "messages.tick-speed-invalid", true);
            return;
        }

        String shown = String.valueOf(speed);

        if (all) {
            int count = service.setAll(speed);
            Slimefun.getLocalization()
                    .sendMessage(
                            sender,
                            "messages.tick-speed-set-all",
                            true,
                            msg -> msg.replace("%count%", String.valueOf(count)).replace("%speed%", shown));
        } else {
            service.set(id, speed);
            Slimefun.getLocalization()
                    .sendMessage(
                            sender,
                            "messages.tick-speed-set",
                            true,
                            msg -> msg.replace("%id%", id).replace("%speed%", shown));
        }
    }

    /**
     * Handles {@code reload}, {@code status} and {@code auto <on|off>}.
     *
     * @return Whether the arguments were one of these
     */
    private boolean onSpeedSetting(
            @Nonnull CommandSender sender, @Nonnull MachineSpeedService service, @Nonnull String[] args) {
        if (args.length == 3 && args[2].equalsIgnoreCase("reload")) {
            int count = service.reload();
            Slimefun.getLocalization()
                    .sendMessage(
                            sender,
                            "messages.tick-speed-reload",
                            true,
                            msg -> msg.replace("%count%", String.valueOf(count)));
            return true;
        }

        if (args.length == 3 && args[2].equalsIgnoreCase("status")) {
            Slimefun.getLocalization()
                    .sendMessage(
                            sender,
                            "messages.tick-speed-status",
                            true,
                            msg -> msg.replace("%auto%", service.isAuto() ? "ON" : "OFF")
                                    .replace("%factor%", String.format(Locale.ROOT, "%.2f", service.getFactor()))
                                    .replace("%max%", String.valueOf(service.getMaxFactor()))
                                    .replace("%generators%", service.isGenerators() ? "ON" : "OFF"));
            return true;
        }

        if (args[2].equalsIgnoreCase("auto")) {
            if (args.length == 4 && (args[3].equalsIgnoreCase("on") || args[3].equalsIgnoreCase("off"))) {
                boolean enabled = args[3].equalsIgnoreCase("on");
                service.setAuto(enabled);
                Slimefun.getLocalization()
                        .sendMessage(
                                sender,
                                "messages.tick-speed-auto",
                                true,
                                msg -> msg.replace("%mode%", enabled ? "ON" : "OFF"));
            } else {
                sendSpeedUsage(sender);
            }
            return true;
        }

        return false;
    }

    private void sendSpeedUsage(@Nonnull CommandSender sender) {
        Slimefun.getLocalization()
                .sendMessage(
                        sender,
                        "messages.usage",
                        true,
                        msg -> msg.replace(
                                "%usage%",
                                "/sf tick speed (<machine id> | all) <multiplier> | auto <on|off> | status | reload"));
    }

    @Nonnull
    @Override
    public String getDescription() {
        return "commands.tick.description";
    }
}
