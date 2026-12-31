package ru.magmaworld.magmaevents;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.BroadcastMessageEvent;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EventsExpansion extends PlaceholderExpansion implements Listener {

    private final MagmaEvents plugin;
    private final EventCycleManager manager;
    private final Map<String, String> eventCoords = new HashMap<>();
    private final Pattern coordsPattern = Pattern.compile("(-?\\d+)[,\\s]+(-?\\d+)[,\\s]+(-?\\d+)");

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
        return "1.1.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBroadcast(BroadcastMessageEvent event) {
        String plain = PlainTextComponentSerializer.plainText().serialize(event.message()).toLowerCase(Locale.ROOT);
        Matcher m = coordsPattern.matcher(plain);
        if (!m.find()) return;

        String coords = m.group(1) + ", " + m.group(2) + ", " + m.group(3);
        for (String id : manager.getEventIds()) {
            if (matchesEventKeywords(id, plain)) {
                eventCoords.put(id.toLowerCase(Locale.ROOT), coords);
                if (id.equalsIgnoreCase(manager.getActiveEventId())) {
                    manager.setActiveCoords(coords);
                }
                return;
            }
        }
    }

    private boolean matchesEventKeywords(String id, String plainText) {
        List<String> keywords = plugin.getConfig().getStringList("events." + id + ".keywords");
        for (String kw : keywords) {
            if (kw != null && !kw.isBlank() && plainText.contains(kw.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        String lowerId = id.toLowerCase(Locale.ROOT);
        return switch (lowerId) {
            case "mystic" -> plainText.contains("тайник");
            case "shulker" -> plainText.contains("шалкер");
            case "cat" -> plainText.contains("кош") || plainText.contains("рейд");
            case "storm" -> plainText.contains("шторм") || plainText.contains("магмов");
            case "excavation" -> plainText.contains("раскопк") || plainText.contains("песочн");
            default -> plainText.contains(lowerId);
        };
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        String lower = params.toLowerCase(Locale.ROOT);

        if (lower.equals("time")) {
            return manager.formatTime(manager.getTimeLeft());
        }
        if (lower.equals("status")) {
            return switch (manager.getState()) {
                case WAITING -> plugin.getConfig().getString("placeholders.status-waiting", "Ожидание");
                case VOTING -> plugin.getConfig().getString("placeholders.status-voting", "Голосование");
                case ACTIVE -> plugin.getConfig().getString("placeholders.status-active", "Идёт ивент");
            };
        }
        if (lower.equals("active")) {
            return manager.getEventDisplayName(manager.getActiveEventId());
        }

        if (lower.endsWith("_status")) {
            String id = lower.substring(0, lower.length() - "_status".length());
            boolean isActive = manager.getState() == EventCycleManager.CycleState.ACTIVE
                    && id.equalsIgnoreCase(manager.getActiveEventId());
            return isActive
                    ? "<red>Активен (" + manager.formatTime(manager.getTimeLeft()) + ")</red>"
                    : "<gray>Ожидается</gray>";
        }

        if (lower.endsWith("_coords")) {
            String id = lower.substring(0, lower.length() - "_coords".length());
            boolean isActive = manager.getState() == EventCycleManager.CycleState.ACTIVE
                    && id.equalsIgnoreCase(manager.getActiveEventId());
            if (!isActive) {
                eventCoords.remove(id);
                return "<gray>Неизвестно</gray>";
            }
            String stored = eventCoords.get(id);
            if (stored != null && !stored.isBlank()) {
                return stored;
            }
            String active = manager.getActiveCoords();
            if (active != null && !active.isBlank() && !"неизвестно".equalsIgnoreCase(active)) {
                return active.replace(" ", ", ");
            }
            return "<gray>Неизвестно</gray>";
        }

        return null;
    }
}
