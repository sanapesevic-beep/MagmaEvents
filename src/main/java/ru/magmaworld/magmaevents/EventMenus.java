package ru.magmaworld.magmaevents;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class EventMenus implements Listener {

    private static final int[] DEFAULT_SIX_SLOTS = {20, 22, 24, 29, 31, 33};

    private final MagmaEvents plugin;
    private final EventCycleManager manager;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final NamespacedKey eventIdKey;
    private final NamespacedKey closeKey;
    private final NamespacedKey commandKey;

    public EventMenus(MagmaEvents plugin, EventCycleManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        this.eventIdKey = new NamespacedKey(plugin, "menu_event_id");
        this.closeKey = new NamespacedKey(plugin, "menu_close");
        this.commandKey = new NamespacedKey(plugin, "menu_command");
    }

    private Component parseNoItalic(String text) {
        return mm.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    private String applyEventPlaceholders(Player player, String eventId, String text) {
        String waiting = plugin.getConfig().getString("placeholders.status-waiting", "<gray>Ожидается</gray>");
        String active = plugin.getConfig().getString("placeholders.status-active", "<green>Идёт</green>");
        boolean isActive = eventId.equalsIgnoreCase(manager.getActiveEventId());
        String statusVal = isActive ? active : waiting;
        String coordsVal = isActive ? manager.getActiveCoords() : "Неизвестно";

        String statusToken = "%magmaevents_" + eventId + "_status%";
        String coordsToken = "%magmaevents_" + eventId + "_coords%";

        String out = text;
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            out = PlaceholderAPI.setPlaceholders(player, out);
        }

        out = out.replace(statusToken, statusVal).replace(coordsToken, coordsVal);
        return out;
    }

    private String applyPapi(Player player, String text) {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
        return text;
    }

    public void openEventsMenu(Player player) {
        String rawTitle = plugin.getConfig().getString("menus.events.title", "Ивенты сервера");
        int size = plugin.getConfig().getInt("menus.events.size", 54);
        Inventory inv = Bukkit.createInventory(null, size, parseNoItalic(rawTitle));

        fillChestStyleBorder(inv);

        int timerSlot = plugin.getConfig().getInt("menus.events.timer-slot", 4);
        Material timerMat = Material.matchMaterial(plugin.getConfig().getString("menus.events.timer-material", "CLOCK"));
        if (timerMat == null) timerMat = Material.CLOCK;

        ItemStack clock = new ItemStack(timerMat);
        ItemMeta clockMeta = clock.getItemMeta();
        clockMeta.displayName(parseNoItalic(plugin.getConfig().getString("menus.events.timer-name", "<gold>Расписание")));

        String statusStr = switch (manager.getState()) {
            case WAITING -> plugin.getConfig().getString("placeholders.status-waiting", "Ожидание");
            case VOTING -> plugin.getConfig().getString("placeholders.status-voting", "Голосование");
            case ACTIVE -> plugin.getConfig().getString("placeholders.status-active", "Идёт ивент");
        };

        List<Component> clockLore = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("menus.events.timer-lore")) {
            String replaced = line
                    .replace("%status%", statusStr)
                    .replace("%time%", manager.formatTime(manager.getTimeLeft()));
            clockLore.add(parseNoItalic(applyPapi(player, replaced)));
        }
        clockMeta.lore(clockLore);
        clock.setItemMeta(clockMeta);
        inv.setItem(timerSlot, clock);

        List<String> ids = manager.getEventIds();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int fallbackSlot = i < DEFAULT_SIX_SLOTS.length ? DEFAULT_SIX_SLOTS[i] : (19 + i);
            int slot = plugin.getConfig().getInt("events." + id + ".slot", fallbackSlot);
            if (slot >= 0 && slot < size) {
                inv.setItem(slot, buildEventItem(player, id, false));
            }
        }

        ConfigurationSection extraSec = plugin.getConfig().getConfigurationSection("menus.events.extra-items");
        if (extraSec != null) {
            for (String key : extraSec.getKeys(false)) {
                String path = "menus.events.extra-items." + key;
                int slot = plugin.getConfig().getInt(path + ".slot", 31);
                if (slot < 0 || slot >= size) continue;

                Material mat = Material.matchMaterial(plugin.getConfig().getString(path + ".material", "SHULKER_BOX"));
                if (mat == null) mat = Material.SHULKER_BOX;

                ItemStack item = new ItemStack(mat);
                ItemMeta meta = item.getItemMeta();
                meta.displayName(parseNoItalic(plugin.getConfig().getString(path + ".name", key)));

                List<Component> lore = new ArrayList<>();
                for (String line : plugin.getConfig().getStringList(path + ".lore")) {
                    lore.add(parseNoItalic(applyPapi(player, line)));
                }
                meta.lore(lore);

                String cmd = plugin.getConfig().getString(path + ".command", "");
                if (!cmd.isEmpty()) {
                    meta.getPersistentDataContainer().set(commandKey, PersistentDataType.STRING, cmd);
                }

                item.setItemMeta(meta);
                inv.setItem(slot, item);
            }
        }

        player.openInventory(inv);
    }

    public void openVoteMenu(Player player) {
        if (manager.getState() != EventCycleManager.CycleState.VOTING) {
            openEventsMenu(player);
            return;
        }

        String rawTitle = plugin.getConfig().getString("menus.vote.title", "Голосование за ивент");
        int size = plugin.getConfig().getInt("menus.vote.size", 54);
        Inventory inv = Bukkit.createInventory(null, size, parseNoItalic(rawTitle));

        fillChestStyleBorder(inv);

        List<String> ids = manager.getEventIds();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            int fallbackSlot = i < DEFAULT_SIX_SLOTS.length ? DEFAULT_SIX_SLOTS[i] : (19 + i);
            int slot = plugin.getConfig().getInt("events." + id + ".slot", fallbackSlot);
            if (slot >= 0 && slot < size) {
                inv.setItem(slot, buildEventItem(player, id, true));
            }
        }

        player.openInventory(inv);
    }

    private ItemStack buildEventItem(Player player, String id, boolean isVoteMenu) {
        String matName = plugin.getConfig().getString("events." + id + ".material", "NETHER_STAR");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.NETHER_STAR;

        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(parseNoItalic(manager.getEventDisplayName(id)));

        List<Component> lore = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("events." + id + ".lore")) {
            lore.add(parseNoItalic(applyEventPlaceholders(player, id, line)));
        }

        if (manager.getState() == EventCycleManager.CycleState.VOTING) {
            lore.add(parseNoItalic("<yellow>Голосов сейчас:</yellow> <gold>" + manager.getVotes(id) + "</gold>"));
            lore.add(parseNoItalic("<green>▶ Нажмите, чтобы проголосовать!</green>"));
            lore.add(Component.empty());
        } else if (isVoteMenu) {
            lore.add(parseNoItalic("<gray>Голосование сейчас не идёт</gray>"));
        }

        meta.lore(lore);
        meta.getPersistentDataContainer().set(eventIdKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private void fillChestStyleBorder(Inventory inv) {
        int size = inv.getSize();
        ItemStack lightBlue = makePane(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        ItemStack grayPane = makePane(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack purplePane = makePane(Material.PURPLE_STAINED_GLASS_PANE);

        if (size >= 54) {
            for (int i = 0; i < size; i++) {
                inv.setItem(i, grayPane);
            }
            Set<Integer> topBlue = Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
            for (int slot : topBlue) inv.setItem(slot, lightBlue);

            Set<Integer> purpleAccents = Set.of(36, 44, 45, 46, 47, 48, 50, 51, 52, 53);
            for (int slot : purpleAccents) inv.setItem(slot, purplePane);

            ItemStack compass = new ItemStack(Material.COMPASS);
            ItemMeta meta = compass.getItemMeta();
            meta.displayName(parseNoItalic("<#C800FF>Статус: " + manager.getState().name() + "</#C800FF>"));
            meta.getPersistentDataContainer().set(closeKey, PersistentDataType.BYTE, (byte) 1);
            compass.setItemMeta(meta);
            inv.setItem(49, compass);
        }
    }

    private ItemStack makePane(Material mat) {
        ItemStack pane = new ItemStack(mat);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Component.empty());
        pane.setItemMeta(meta);
        return pane;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Component eventsTitle = parseNoItalic(plugin.getConfig().getString("menus.events.title", "Ивенты сервера"));
        Component voteTitle = parseNoItalic(plugin.getConfig().getString("menus.vote.title", "Голосование за ивент"));

        Component viewTitle = event.getView().title();
        if (!viewTitle.equals(eventsTitle) && !viewTitle.equals(voteTitle)) return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        if (clicked.getItemMeta().getPersistentDataContainer().has(closeKey, PersistentDataType.BYTE)) {
            player.closeInventory();
            return;
        }

        String cmd = clicked.getItemMeta().getPersistentDataContainer().get(commandKey, PersistentDataType.STRING);
        if (cmd != null && !cmd.isEmpty()) {
            player.closeInventory();
            player.performCommand(cmd.startsWith("/") ? cmd.substring(1) : cmd);
            return;
        }

        String eventId = clicked.getItemMeta().getPersistentDataContainer().get(eventIdKey, PersistentDataType.STRING);
        if (eventId != null) {
            if (manager.getState() == EventCycleManager.CycleState.VOTING) {
                manager.voteForEvent(player, eventId);
                player.closeInventory();
            } else {
                player.sendMessage(parseNoItalic(plugin.getConfig().getString(
                        "messages.vote-not-active",
                        "<red>Голосование ещё не началось!</red>"
                )));
            }
        }
    }
}
