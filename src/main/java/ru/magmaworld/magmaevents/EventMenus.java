package ru.magmaworld.magmaevents;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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

public class EventMenus implements Listener {

    private final MagmaEvents plugin;
    private final EventCycleManager manager;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final NamespacedKey eventIdKey;

    public EventMenus(MagmaEvents plugin, EventCycleManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        this.eventIdKey = new NamespacedKey(plugin, "menu_event_id");
    }

    private Component parseNoItalic(String text) {
        return mm.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    private String applyPapi(Player player, String text) {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
        return text;
    }

    public void openEventsMenu(Player player) {
        String rawTitle = plugin.getConfig().getString("menus.events.title", "Ивенты сервера");
        int size = plugin.getConfig().getInt("menus.events.size", 27);
        Inventory inv = Bukkit.createInventory(null, size, parseNoItalic(rawTitle));

        fillGlass(inv);

        // Центральный предмет с общим таймером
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
              // Карточки всех подключённых ивентов
        for (String id : manager.getEventIds()) {
            int slot = plugin.getConfig().getInt("events." + id + ".slot", 13);
            if (slot >= 0 && slot < size) {
                inv.setItem(slot, buildEventItem(player, id, false));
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
        int size = plugin.getConfig().getInt("menus.vote.size", 27);
        Inventory inv = Bukkit.createInventory(null, size, parseNoItalic(rawTitle));

        fillGlass(inv);

        for (String id : manager.getEventIds()) {
            int slot = plugin.getConfig().getInt("events." + id + ".slot", 13);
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
            lore.add(parseNoItalic(applyPapi(player, line)));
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

    private void fillGlass(Inventory inv) {
        ItemStack glass = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = glass.getItemMeta();
        meta.displayName(Component.empty());
        glass.setItemMeta(meta);

        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, glass);
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Component eventsTitle = parseNoItalic(plugin.getConfig().getString("menus.events.title", "Ивенты сервера"));
        Component voteTitle = parseNoItalic(plugin.getConfig().getString("menus.vote.title", "Голосование за ивент"));

        Component viewTitle = event.getView().title();
        if (!viewTitle.equals(eventsTitle) && !viewTitle.equals(voteTitle)) return;

        event.setCancelled(true);

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        String eventId = clicked.getItemMeta().getPersistentDataContainer().get(eventIdKey, PersistentDataType.STRING);
        if (eventId != null && manager.getState() == EventCycleManager.CycleState.VOTING) {
            manager.voteForEvent(player, eventId);
            player.closeInventory();
        }
    }
}
