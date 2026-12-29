package ru.kuzya.shop;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Две валюты: коины (целые) и донат в долларах (хранится в центах). */
public final class Economy {
    private final KuzyaShop pl;
    private final File file;
    private final Map<UUID, long[]> data = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private boolean dirty;

    public Economy(KuzyaShop pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "balances.yml");
        load();
    }

    private long[] arr(UUID id) {
        return data.computeIfAbsent(id, k -> new long[2]);
    }

    public void touch(Player p) {
        arr(p.getUniqueId());
        if (!p.getName().equals(names.get(p.getUniqueId()))) {
            names.put(p.getUniqueId(), p.getName());
            dirty = true;
        }
    }

    public UUID resolve(String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return on.getUniqueId();
        for (Map.Entry<UUID, String> e : names.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }

    /** Топ игроков по коинам (для /baltop). */
    public java.util.List<Map.Entry<UUID, Long>> topCoins(int n) {
        java.util.List<Map.Entry<UUID, Long>> l = new java.util.ArrayList<>();
        for (Map.Entry<UUID, long[]> e : data.entrySet()) {
            if (e.getValue()[0] > 0) l.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), e.getValue()[0]));
        }
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.size() > n ? new java.util.ArrayList<>(l.subList(0, n)) : l;
    }

    public String name(UUID id) {
        String n = names.get(id);
        return n != null ? n : id.toString().substring(0, 8);
    }

    public long coins(UUID id) { return arr(id)[0]; }
    public long donate(UUID id) { return arr(id)[1]; }

    public void addCoins(UUID id, long n) {
        long[] a = arr(id);
        a[0] = Math.max(0, a[0] + n);
        dirty = true;
    }

    public void setCoins(UUID id, long n) {
        arr(id)[0] = Math.max(0, n);
        dirty = true;
    }

    public boolean takeCoins(UUID id, long n) {
        long[] a = arr(id);
        if (a[0] < n) return false;
        a[0] -= n;
        dirty = true;
        return true;
    }

    public void addDonate(UUID id, long cents) {
        long[] a = arr(id);
        a[1] = Math.max(0, a[1] + cents);
        dirty = true;
    }

    public void setDonate(UUID id, long cents) {
        arr(id)[1] = Math.max(0, cents);
        dirty = true;
    }

    public boolean takeDonate(UUID id, long cents) {
        long[] a = arr(id);
        if (a[1] < cents) return false;
        a[1] -= cents;
        dirty = true;
        return true;
    }

    // ---------- Текст ----------

    public String coinsText(long v) {
        String sym = pl.getConfig().getString("currency.coins.symbol", "&6⛁");
        return sym + " &f" + String.format(Locale.US, "%,d", v).replace(',', ' ');
    }

    public String donateText(long cents) {
        String sym = pl.getConfig().getString("currency.donate.symbol", "&a$");
        return sym + "&f" + String.format(Locale.US, "%.2f", cents / 100.0);
    }

    // ---------- Файл ----------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("players");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                data.put(id, new long[] {s.getLong(k + ".coins"), s.getLong(k + ".donate")});
                String n = s.getString(k + ".name");
                if (n != null) names.put(id, n);
            } catch (IllegalArgumentException ignored) {
                // пропускаем битую запись
            }
        }
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, long[]> e : data.entrySet()) {
            String p = "players." + e.getKey();
            y.set(p + ".coins", e.getValue()[0]);
            y.set(p + ".donate", e.getValue()[1]);
            if (names.containsKey(e.getKey())) y.set(p + ".name", names.get(e.getKey()));
        }
        try {
            pl.getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить balances.yml: " + ex.getMessage());
        }
    }
}
