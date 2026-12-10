package com.gokturk.tabscoreboard;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class GokturkTabScoreboardPlugin extends JavaPlugin implements Listener {

    private static final DecimalFormat MONEY_FORMAT = new DecimalFormat("#,##0.##");

    private final Map<UUID, Scoreboard> playerBoards = new HashMap<>();

    private Object luckPermsApi;
    private Object vaultEconomy;
    private boolean placeholderApiEnabled;

    private String footerText;
    private String shardPlaceholder;
    private String takimPlaceholder;
    private String tabHeader;
    private String tabFooter;

    @Override
    public void onEnable() {
        setupDefaultConfig();
        loadConfigData();
        hookApisSafely();

        Bukkit.getPluginManager().registerEvents(this, this);

        for (Player online : Bukkit.getOnlinePlayers()) {
            updatePlayerDisplay(online);
        }

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                updatePlayerDisplay(online);
            }
        }, 20L, 20L);
    }

    @Override
    public void onDisable() {
        playerBoards.clear();
        saveConfig();
    }

    private void setupDefaultConfig() {
        FileConfiguration cfg = getConfig();
        cfg.addDefault("ayarlar.alt-yazi", "&egokturk.gamesrv.top");
        cfg.addDefault("ayarlar.shard-placeholder", "%player_points%");
        cfg.addDefault("ayarlar.takim-placeholder", "");
        cfg.addDefault("ayarlar.tab-ust", "&6&lGöktürk");
        cfg.addDefault("ayarlar.tab-alt", "&7gokturk.gamesrv.top");
        cfg.options().copyDefaults(true);
        saveConfig();
    }

    private void loadConfigData() {
        FileConfiguration cfg = getConfig();
        footerText = color(cfg.getString("ayarlar.alt-yazi", "&egokturk.gamesrv.top"));
        shardPlaceholder = cfg.getString("ayarlar.shard-placeholder", "%player_points%");
        takimPlaceholder = cfg.getString("ayarlar.takim-placeholder", "");
        tabHeader = color(cfg.getString("ayarlar.tab-ust", "&6&lGöktürk"));
        tabFooter = color(cfg.getString("ayarlar.tab-alt", "&7gokturk.gamesrv.top"));
    }

    private void hookApisSafely() {
        try {
            Plugin lp = Bukkit.getPluginManager().getPlugin("LuckPerms");
            if (lp != null) {
                Class<?> lpProviderClass = Class.forName("net.luckperms.api.LuckPermsProvider");
                Method getMethod = lpProviderClass.getMethod("get");
                luckPermsApi = getMethod.invoke(null);
            }
        } catch (Throwable ignored) {
            luckPermsApi = null;
        }

        try {
            Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
            if (vault != null) {
                Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
                RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ecoClass);
                if (rsp != null) {
                    vaultEconomy = rsp.getProvider();
                }
            }
        } catch (Throwable ignored) {
            vaultEconomy = null;
        }

        placeholderApiEnabled = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
    }

    private String parsePlaceholder(Player player, String text) {
        if (!placeholderApiEnabled || text == null || text.isEmpty()) return text;
        try {
            Class<?> papiClass = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Method setPlaceholders = papiClass.getMethod("setPlaceholders", Player.class, String.class);
            Object res = setPlaceholders.invoke(null, player, text);
            return res != null ? res.toString() : text;
        } catch (Throwable ignored) {
            return text;
        }
    }

    private String color(String text) {
        return text == null ? "" : text.replace("&", "§");
    }

    // Baslangicta RGB renk gecisli "Göktürk"
    private String buildRgbGokturkTitle() {
        String word = "Göktürk";
        int[][] stops = {
                {255, 55, 95},
                {255, 165, 50},
                {80, 240, 120},
                {50, 220, 255},
                {130, 110, 255}
        };
        StringBuilder sb = new StringBuilder();
        int len = word.length();
        for (int i = 0; i < len; i++) {
            float t = (len <= 1) ? 0f : (float) i / (float) (len - 1);
            float scaled = t * (stops.length - 1);
            int idx = Math.min((int) Math.floor(scaled), stops.length - 2);
            float localT = scaled - idx;

            int r = Math.round(stops[idx][0] + (stops[idx + 1][0] - stops[idx][0]) * localT);
            int g = Math.round(stops[idx][1] + (stops[idx + 1][1] - stops[idx][1]) * localT);
            int b = Math.round(stops[idx][2] + (stops[idx + 1][2] - stops[idx][2]) * localT);

            sb.append(String.format("§x§%x§%x§%x§%x§%x§%x§l%c",
                    (r >> 4) & 0xF, r & 0xF,
                    (g >> 4) & 0xF, g & 0xF,
                    (b >> 4) & 0xF, b & 0xF,
                    word.charAt(i)));
        }
        return sb.toString();
    }

    // Ay-yildiz eklemeden saf LuckPerms prefix/suffix tagi
    private String getLpTag(Player player) {
        if (luckPermsApi != null) {
            try {
                Method getUserManager = luckPermsApi.getClass().getMethod("getUserManager");
                Object userManager = getUserManager.invoke(luckPermsApi);
                Method getUser = userManager.getClass().getMethod("getUser", UUID.class);
                Object user = getUser.invoke(userManager, player.getUniqueId());
                if (user != null) {
                    Object cachedData = user.getClass().getMethod("getCachedData").invoke(user);
                    Object metaData = cachedData.getClass().getMethod("getMetaData").invoke(cachedData);
                    String prefix = (String) metaData.getClass().getMethod("getPrefix").invoke(metaData);
                    String suffix = (String) metaData.getClass().getMethod("getSuffix").invoke(metaData);

                    StringBuilder out = new StringBuilder();
                    if (prefix != null && !prefix.isEmpty()) {
                        out.append(color(prefix));
                    }
                    if (suffix != null && !suffix.isEmpty()) {
                        out.append(color(suffix));
                    }
                    String result = out.toString().trim();
                    if (!result.isEmpty()) {
                        return result;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return "§7Oyuncu";
    }

    private String getMoneyText(Player player) {
        if (vaultEconomy != null) {
            try {
                Method getBalance = vaultEconomy.getClass().getMethod("getBalance", OfflinePlayer.class);
                double bal = (double) getBalance.invoke(vaultEconomy, player);
                return MONEY_FORMAT.format(bal);
            } catch (Throwable ignored) {
            }
        }
        if (placeholderApiEnabled) {
            String parsed = parsePlaceholder(player, "%vault_eco_balance_formatted%");
            if (parsed != null && !parsed.isEmpty() && !parsed.startsWith("%")) {
                return color(parsed);
            }
        }
        return getConfig().getString("oyuncular." + player.getUniqueId() + ".para", "0");
    }

    private int getKills(Player player) {
        return player.getStatistic(Statistic.PLAYER_KILLS);
    }

    private int getDeaths(Player player) {
        return player.getStatistic(Statistic.DEATHS);
    }

    private String getPlayTimeText(Player player) {
        int ticks = player.getStatistic(Statistic.PLAY_ONE_MINUTE);
        long totalSeconds = ticks / 20L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        if (hours > 0) {
            return hours + "sa " + minutes + "dk";
        }
        return minutes + "dk";
    }

    private String getShardText(Player player) {
        if (placeholderApiEnabled && shardPlaceholder != null && !shardPlaceholder.isEmpty()) {
            String parsed = parsePlaceholder(player, shardPlaceholder);
            if (parsed != null && !parsed.isEmpty() && !parsed.equals(shardPlaceholder)) {
                return color(parsed);
            }
        }
        return getConfig().getString("oyuncular." + player.getUniqueId() + ".shard", "0");
    }

    private String getTeamText(Player player) {
        if (placeholderApiEnabled && takimPlaceholder != null && !takimPlaceholder.isEmpty()) {
            String parsed = parsePlaceholder(player, takimPlaceholder);
            if (parsed != null && !parsed.isEmpty() && !parsed.equals(takimPlaceholder)) {
                return color(parsed);
            }
        }
        Scoreboard mainBoard = Bukkit.getScoreboardManager() != null
                ? Bukkit.getScoreboardManager().getMainScoreboard()
                : null;
        if (mainBoard != null) {
            Team team = mainBoard.getEntryTeam(player.getName());
            if (team != null) {
                if (!team.getPrefix().isEmpty()) {
                    return color(team.getPrefix().trim());
                }
                return team.getName();
            }
        }
        return getConfig().getString("oyuncular." + player.getUniqueId() + ".takim", "Yok");
    }

    private void updatePlayerDisplay(Player player) {
        if (!player.isOnline()) return;

        Scoreboard board = playerBoards.computeIfAbsent(player.getUniqueId(), id -> {
            if (Bukkit.getScoreboardManager() != null) {
                return Bukkit.getScoreboardManager().getNewScoreboard();
            }
            return player.getScoreboard();
        });

        String title = buildRgbGokturkTitle();
        Objective obj = board.getObjective("gokturksb");
        if (obj == null) {
            obj = board.registerNewObjective("gokturksb", Criteria.DUMMY, title);
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        } else if (!title.equals(obj.getDisplayName())) {
            obj.setDisplayName(title);
        }

        List<String> lines = Arrays.asList(
                "§8§m--------------------",
                "§fKill: §c" + getKills(player) + " §8| §fÖlüm: §7" + getDeaths(player),
                "§fOynama: §d" + getPlayTimeText(player),
                "§fPara: §a" + getMoneyText(player),
                "§fShard: §b" + getShardText(player),
                "§fTag: " + getLpTag(player),
                "§fTakım: §e" + getTeamText(player),
                "§7 ",
                footerText
        );

        for (String oldEntry : new HashSet<>(board.getEntries())) {
            board.resetScores(oldEntry);
        }

        int total = lines.size();
        for (int i = 0; i < total; i++) {
            String content = lines.get(i);
            String uniqueEntry = "§" + Integer.toHexString(i) + "§r";
            Team lineTeam = board.getTeam("sb_" + i);
            if (lineTeam == null) {
                lineTeam = board.registerNewTeam("sb_" + i);
            }
            if (!lineTeam.hasEntry(uniqueEntry)) {
                lineTeam.addEntry(uniqueEntry);
            }
            String prefixPart = content.length() > 64 ? content.substring(0, 64) : content;
            String suffixPart = content.length() > 64 ? content.substring(64, Math.min(content.length(), 128)) : "";
            if (!prefixPart.equals(lineTeam.getPrefix())) {
                lineTeam.setPrefix(prefixPart);
            }
            if (!suffixPart.equals(lineTeam.getSuffix())) {
                lineTeam.setSuffix(suffixPart);
            }
            obj.getScore(uniqueEntry).setScore(total - i);
        }

        if (player.getScoreboard() != board) {
            player.setScoreboard(board);
        }

        // TAB listesi: saf LP tag + oyuncu adi (ay-yildiz yok)
        String lpTag = getLpTag(player);
        String tabName = (lpTag.equals("§7Oyuncu") ? "" : lpTag + " ") + "§f" + player.getName();
        if (!tabName.equals(player.getPlayerListName())) {
            player.setPlayerListName(tabName);
        }
        player.setPlayerListHeaderFooter(tabHeader, tabFooter);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (event.getPlayer().isOnline()) {
                updatePlayerDisplay(event.getPlayer());
            }
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        playerBoards.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().toLowerCase(Locale.ROOT).equals("sb")) {
            return false;
        }
        if (!sender.isOp() && !sender.hasPermission("gokturk.sb.admin")) {
            sender.sendMessage("§cBu komutu sadece OP yetkisine sahip kisiler kullanabilir.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            loadConfigData();
            hookApisSafely();
            for (Player online : Bukkit.getOnlinePlayers()) {
                updatePlayerDisplay(online);
            }
            sender.sendMessage("§aTAB ve Scoreboard ayarlari yenilendi!");
            return true;
        }
        sender.sendMessage("§eKullanim: §f/sb reload");
        return true;
    }
                       }
          
