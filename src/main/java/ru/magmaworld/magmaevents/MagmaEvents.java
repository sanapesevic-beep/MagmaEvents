package ru.magmaworld.magmaevents;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.stream.Stream;

public class MagmaEvents extends JavaPlugin implements TabCompleter, Listener {

    private EventCycleManager cycleManager;
    private EventMenus eventMenus;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.cycleManager = new EventCycleManager(this);
        this.eventMenus = new EventMenus(this, cycleManager);

        Bukkit.getPluginManager().registerEvents(cycleManager, this);
        Bukkit.getPluginManager().registerEvents(eventMenus, this);
        Bukkit.getPluginManager().registerEvents(this, this);

        registerCmd("events");
        registerCmd("golos");
        registerCmd("mevents");

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new EventsExpansion(this, cycleManager).register();
        }

        cycleManager.startCycle();
        getLogger().info("MagmaEvents успешно запущен!");
    }

    private void registerCmd(String name) {
        var cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    @Override
    public void onDisable() {
        if (cycleManager != null) {
            cycleManager.shutdown();
        }
    }

    // Перехватываем /events у других плагинов (в т.ч. MagmaMystic), чтобы всегда открывалось единое меню
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().toLowerCase().trim();
        if (msg.equals("/events") || msg.equals("/event") || msg.equals("/ивенты")) {
            event.setCancelled(true);
            eventMenus.openEventsMenu(event.getPlayer());
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String cmdName = command.getName().toLowerCase();

        if (cmdName.equals("events")) {
            if (sender instanceof Player player) {
                eventMenus.openEventsMenu(player);
            }
            return true;
        }

        if (cmdName.equals("golos")) {
            if (!(sender instanceof Player player)) return true;
            if (args.length == 0) {
                eventMenus.openVoteMenu(player);
            } else {
                cycleManager.voteForEvent(player, args[0].toLowerCase());
            }
            return true;
        }

        if (cmdName.equals("mevents")) {
            if (!sender.hasPermission("magmaevents.admin")) {
                sender.sendMessage(cycleManager.mm("<red>У вас нет прав на эту команду."));
                return true;
            }
            if (args.length == 0) {
                sender.sendMessage(cycleManager.mm("<gold>Команды MagmaEvents: <yellow>/mevents <skip|forcestart|stop|reload>"));
                return true;
            }

            switch (args[0].toLowerCase()) {
                case "skip" -> {
                    cycleManager.skipToVote();
                    sender.sendMessage(cycleManager.mm("<green>Таймер перемотан! Началось голосование за ивент."));
                }
                case "forcestart" -> {
                    if (args.length < 2) {
                        sender.sendMessage(cycleManager.mm("<red>Укажите ID ивента (например: excavation или mystic)"));
                        return true;
                    }
                    if (cycleManager.forceStartEvent(args[1].toLowerCase())) {
                        sender.sendMessage(cycleManager.mm("<green>Ивент принудительно запущен!"));
                    } else {
                        sender.sendMessage(cycleManager.mm("<red>Ивент с таким ID не найден в config.yml!"));
                    }
                }
                case "stop" -> {
                    cycleManager.startCycle();
                    sender.sendMessage(cycleManager.mm("<yellow>Текущий ивент остановлен, цикл перезапущен."));
                }
                case "reload" -> {
                    reloadConfig();
                    cycleManager.reloadSettings();
                    sender.sendMessage(cycleManager.mm("<green>Конфигурация MagmaEvents перезагружена!"));
                }
                default -> sender.sendMessage(cycleManager.mm("<gold>Использование: <yellow>/mevents <skip|forcestart|stop|reload>"));
            }
            return true;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("mevents") && sender.hasPermission("magmaevents.admin")) {
            if (args.length == 1) {
                return Stream.of("skip", "forcestart", "stop", "reload")
                        .filter(s -> s.startsWith(args[0].toLowerCase()))
                        .toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("forcestart")) {
                return cycleManager.getEventIds().stream()
                        .filter(s -> s.startsWith(args[1].toLowerCase()))
                        .toList();
            }
        }
        if (cmd.equals("golos") && args.length == 1) {
            return cycleManager.getEventIds().stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
