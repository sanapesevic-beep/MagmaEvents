package ru.magmaworld.magmaevents;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public class EventsExpansion extends PlaceholderExpansion {

    private final MagmaEvents plugin;
    private final EventCycleManager manager;

    public EventsExpansion(MagmaEvents plugin, EventCycleManager manager) {
        this.plugin = plugin;
        this.manager = manager;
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

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        return switch (params.toLowerCase()) {
            case "time" -> manager.formatTime(manager.getTimeLeft());
            case "status" -> switch (manager.getState()) {
                case WAITING -> plugin.getConfig().getString("placeholders.status-waiting", "Ожидание");
                case VOTING -> plugin.getConfig().getString("placeholders.status-voting", "Голосование");
                case ACTIVE -> plugin.getConfig().getString("placeholders.status-active", "Идёт ивент");
            };
            case "active" -> manager.getEventDisplayName(manager.getActiveEventId());
            default -> null;
        };
    }
}
