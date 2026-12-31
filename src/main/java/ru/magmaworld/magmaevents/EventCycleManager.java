package ru.magmaworld.magmaevents;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class EventCycleManager implements Listener {

    public enum CycleState { WAITING, VOTING, ACTIVE }

    private final MagmaEvents plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    private CycleState state = CycleState.WAITING;
    private int timeLeft = 0;
    private int totalPhaseTime = 0;
    private String activeEventId = null;
    private String activeCoords = "неизвестно";

    private final Map<String, Integer> votes = new LinkedHashMap<>();
    private final Set<UUID> votedPlayers = new HashSet<>();
    private final Map<UUID, Long> pvpHideUntil = new HashMap<>();

    private BossBar bossBar;
    private BukkitTask cycleTask;

    public EventCycleManager(MagmaEvents plugin) {
        this.plugin = plugin;
    }

    public Component mm(String text) {
        return miniMessage.deserialize(text);
    }

    public CycleState getState() { return state; }
    public int getTimeLeft() { return timeLeft; }
    public String getActiveEventId() { return activeEventId; }
    public String getActiveCoords() { return activeCoords; }
    public int getVotes(String id) { return votes.getOrDefault(id, 0); }

    public void setActiveCoords(String coords) {
        if (coords != null && !coords.isBlank()) {
            this.activeCoords = coords;
            updateBossBar();
        }
    }

    public List<String> getEventIds() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("events");
        if (sec == null) return List.of();
        List<String> ids = new ArrayList<>();
        for (String key : sec.getKeys(false)) {
            if (sec.getBoolean(key + ".enabled", true)) {
                ids.add(key);
            }
        }
        ids.sort(Comparator.comparingInt(id -> sec.getInt(id + ".order", 100)));
        return ids;
    }

    public String getEventDisplayName(String id) {
        if (id == null) return "Нет";
        return plugin.getConfig().getString("events." + id + ".name", id);
    }

    public void reloadSettings() {
        if (state == CycleState.WAITING) {
            int interval = plugin.getConfig().getInt("settings.interval", 2700);
            if (timeLeft > interval) timeLeft = interval;
        }
        updateBossBar();
    }

    public void startCycle() {
        shutdown();
        enterWaitingPhase();
        cycleTask = new BukkitRunnable() {
            @Override
            public void run() { tick(); }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void stopCurrentEventIfAny() {
        if (activeEventId == null) return;
        String stopCmd = plugin.getConfig().getString("events." + activeEventId + ".stop-command", "");
        if (!stopCmd.isBlank()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), stopCmd);
        }
        activeEventId = null;
    }

    private void enterWaitingPhase() {
        stopCurrentEventIfAny();
        state = CycleState.WAITING;
        activeCoords = "неизвестно";
        votes.clear();
        votedPlayers.clear();

        int interval = plugin.getConfig().getInt("settings.interval", 2700);
        int voteTime = plugin.getConfig().getInt("settings.vote-time", 180);
        timeLeft = Math.max(10, interval - voteTime);
        totalPhaseTime = timeLeft;
        updateBossBar();
    }

    private void enterVotingPhase() {
        stopCurrentEventIfAny();
        state = CycleState.VOTING;
        activeCoords = "неизвестно";
        votes.clear();
        votedPlayers.clear();
        for (String id : getEventIds()) votes.put(id, 0);

        timeLeft = plugin.getConfig().getInt("settings.vote-time", 180);
        totalPhaseTime = timeLeft;

        for (String line : plugin.getConfig().getStringList("messages.vote-start")) {
            Bukkit.broadcast(mm(line));
        }

        String btnTemplate = plugin.getConfig().getString("messages.vote-button", "");
        if (!btnTemplate.isEmpty()) {
            for (String id : getEventIds()) {
                String btn = btnTemplate
                        .replace("%id%", id)
                        .replace("%name%", getEventDisplayName(id))
                        .replace("%votes%", "0");
                Bukkit.broadcast(mm(btn));
            }
        }

        for (String line : plugin.getConfig().getStringList("messages.vote-footer")) {
            Bukkit.broadcast(mm(line));
        }
        updateBossBar();
    }

    private void enterActivePhase(String chosenId) {
        stopCurrentEventIfAny();
        state = CycleState.ACTIVE;
        activeEventId = chosenId;
        activeCoords = "неизвестно";

        int duration = plugin.getConfig().getInt("events." + chosenId + ".duration", 240);
        timeLeft = duration;
        totalPhaseTime = duration;

        System.clearProperty("magmaevents.last_coords");

        String cmd = plugin.getConfig().getString("events." + chosenId + ".command", "");
        if (!cmd.isEmpty()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }

        String propCoords = System.getProperty("magmaevents.last_coords");
        if (propCoords != null && !propCoords.isBlank()) {
            activeCoords = propCoords;
        }

        String displayName = getEventDisplayName(chosenId);
        for (String line : plugin.getConfig().getStringList("messages.event-started")) {
            String formattedLine = line
                    .replace("%name%", displayName)
                    .replace("%coords%", activeCoords);
            Bukkit.broadcast(mm(formattedLine));
        }
        updateBossBar();
    }

    private void tick() {
        timeLeft--;
        updateBossBar();
        if (timeLeft <= 0) {
            switch (state) {
                case WAITING -> enterVotingPhase();
                case VOTING -> enterActivePhase(pickWinnerEvent());
                case ACTIVE -> enterWaitingPhase();
            }
        }
    }

    private String pickWinnerEvent() {
        List<String> ids = getEventIds();
        if (ids.isEmpty()) return "storm";
        int maxVotes = -1;
        List<String> leaders = new ArrayList<>();
        for (String id : ids) {
            int count = votes.getOrDefault(id, 0);
            if (count > maxVotes) { maxVotes = count; leaders.clear(); leaders.add(id); }
            else if (count == maxVotes) leaders.add(id);
        }
        return leaders.get(ThreadLocalRandom.current().nextInt(leaders.size()));
    }

    public void voteForEvent(Player player, String id) {
        if (state != CycleState.VOTING) {
            String msg = plugin.getConfig().getString("messages.vote-not-active", "");
            if (!msg.isEmpty()) player.sendMessage(mm(msg.replace("%time%", formatTime(timeLeft))));
            return;
        }
        if (!votes.containsKey(id)) return;
        if (votedPlayers.contains(player.getUniqueId())) {
            String msg = plugin.getConfig().getString("messages.already-voted", "");
            if (!msg.isEmpty()) player.sendMessage(mm(msg));
            return;
        }
        votedPlayers.add(player.getUniqueId());
        votes.merge(id, 1, Integer::sum);
        String msg = plugin.getConfig().getString("messages.voted", "");
        if (!msg.isEmpty()) player.sendMessage(mm(msg.replace("%name%", getEventDisplayName(id))));
    }

    public void skipToVote() { enterVotingPhase(); }

    public boolean forceStartEvent(String id) {
        if (!getEventIds().contains(id)) return false;
        enterActivePhase(id);
        return true;
    }

    private String buildEventsSummary() {
        List<String> ids = getEventIds();
        if (ids.isEmpty()) return "Нет";
        List<String> parts = new ArrayList<>(ids.size());
        for (String id : ids) {
            String name = getEventDisplayName(id);
            if (state == CycleState.VOTING) {
                parts.add(name + " (" + votes.getOrDefault(id, 0) + ")");
            } else if (id.equalsIgnoreCase(activeEventId)) {
                parts.add("<red>" + name + "</red>");
            } else {
                parts.add(name);
            }
        }
        return String.join(", ", parts);
    }

    private void updateBossBar() {
        String mode = plugin.getConfig().getString("bossbar.mode", "VOTE_AND_ACTIVE");
        boolean shouldShow = mode.equalsIgnoreCase("ALWAYS")
                || (mode.equalsIgnoreCase("VOTE_AND_ACTIVE") && (state == CycleState.VOTING || state == CycleState.ACTIVE));

        if (!shouldShow) {
            if (bossBar != null) {
                Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bossBar));
                bossBar = null;
            }
            return;
        }

        if (bossBar == null) {
            bossBar = BossBar.bossBar(Component.empty(), 1.0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        }

        String rawText = switch (state) {
            case VOTING -> plugin.getConfig().getString("bossbar.vote", "");
            case ACTIVE -> plugin.getConfig().getString("bossbar.active", "");
            case WAITING -> "<gray>До следующего ивента:</gray> <gold>%time%</gold>";
        };

        String formatted = rawText
                .replace("%time%", formatTime(timeLeft))
                .replace("%event%", getEventDisplayName(activeEventId))
                .replace("%events%", buildEventsSummary())
                .replace("%coords%", activeCoords);

        bossBar.name(mm(formatted));
        bossBar.color(state == CycleState.ACTIVE ? BossBar.Color.RED : BossBar.Color.YELLOW);
        float progress = totalPhaseTime > 0 ? Math.max(0.0f, Math.min(1.0f, (float) timeLeft / totalPhaseTime)) : 0f;
        bossBar.progress(progress);

        long now = System.currentTimeMillis();
        boolean hideInPvp = plugin.getConfig().getBoolean("settings.hide-bossbar-in-pvp", true);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (hideInPvp && pvpHideUntil.getOrDefault(player.getUniqueId(), 0L) > now) {
                player.hideBossBar(bossBar);
            } else {
                player.showBossBar(bossBar);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerPvp(EntityDamageByEntityEvent event) {
        if (!plugin.getConfig().getBoolean("settings.hide-bossbar-in-pvp", true)) return;
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            long until = System.currentTimeMillis() + (plugin.getConfig().getInt("settings.pvp-hide-seconds", 15) * 1000L);
            pvpHideUntil.put(victim.getUniqueId(), until);
            pvpHideUntil.put(attacker.getUniqueId(), until);
            if (bossBar != null) {
                victim.hideBossBar(bossBar);
                attacker.hideBossBar(bossBar);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pvpHideUntil.remove(event.getPlayer().getUniqueId());
    }

    public void shutdown() {
        stopCurrentEventIfAny();
        if (cycleTask != null) { cycleTask.cancel(); cycleTask = null; }
        if (bossBar != null) { Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bossBar)); bossBar = null; }
    }

    public String formatTime(int seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }
}
