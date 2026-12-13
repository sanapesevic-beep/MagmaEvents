package ru.magmaworld.magmaevents;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.BroadcastMessageEvent;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EventsExpansion extends PlaceholderExpansion implements Listener {

    private final MagmaEvents plugin;
    private final EventCycleManager manager;
    private String mysticCoords = "<gray>Неизвестно</gray>";
    private final Pattern coordsPattern = Pattern.compile("(-?\\d+)[,\\s]+(\\d+)[,\\s]+(-?\\d+)");

    public EventsExpansion(MagmaEvents plugin, EventCycleManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public @NotNull String getIdentifier() {
        return "magmaevents";
    }

    @Override
    public @NotNull String getAuthor() {
        return "MagmaWorld";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBroadcast(BroadcastMessageEvent event) {
        String plain = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (plain.toLowerCase().contains("тайник")) {
            Matcher m = coordsPattern.matcher(plain);
            if (m.find()) {
                mysticCoords = m.group(1) + ", " + m.group(2) + ", " + m.group(3);
            }
        }
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        boolean isMysticActive = manager.getState() == EventCycleManager.CycleState.ACTIVE
                && "mystic".equalsIgnoreCase(manager.getActiveEventId());

        if (!isMysticActive) {
            mysticCoords = "<gray>Неизвестно</gray>";
        }

        return switch (params.toLowerCase()) {
            case "time" -> manager.formatTime(manager.getTimeLeft());
            case "status" -> switch (manager.getState()) {
                case WAITING -> plugin.getConfig().getString("placeholders.status-waiting", "Ожидание");
                case VOTING -> plugin.getConfig().getString("placeholders.status-voting", "Голосование");
                case ACTIVE -> plugin.getConfig().getString("placeholders.status-active", "Идёт ивент");
            };
            case "active" -> manager.getEventDisplayName(manager.getActiveEventId());
            case "mystic_status" -> isMysticActive
                    ? "<red>Активен (" + manager.formatTime(manager.getTimeLeft()) + ")</red>"
                    : "<gray>Ожидается</gray>";
            case "mystic_coords" -> mysticCoords;
            default -> null;
        };
    }
}
