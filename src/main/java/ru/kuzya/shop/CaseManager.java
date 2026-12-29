package ru.kuzya.shop;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** Кейсы: призы, ключи игроков, привязка к блокам. */
public final class CaseManager {
    public static final class Prize {
        public ItemStack item;
        public boolean giveItem;
        public double weight;
        public boolean broadcast;
        public List<String> commands = new ArrayList<>();
        public String label;
    }

    public static final class Case {
        public String id;
        public String name;
        public final List<Prize> prizes = new ArrayList<>();
        public double total;
        public boolean broadcastOpen;
        public String broadcastResult = "rare";

        public Prize roll(Random r) {
            double x = r.nextDouble() * total;
            for (Prize p : prizes) {
                x -= p.weight;
                if (x < 0) return p;
            }
            return prizes.get(prizes.size() - 1);
        }
    }

    private final KuzyaShop pl;
    private final Map<String, Case> cases = new LinkedHashMap<>();
    private final Map<String, String> blocks = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> keys = new HashMap<>();
    private final File keysFile;
    private final File blocksFile;
    private final Random random = new Random();

    public CaseManager(KuzyaShop pl) {
        this.pl = pl;
        this.keysFile = new File(pl.getDataFolder(), "case-keys.yml");
        this.blocksFile = new File(pl.getDataFolder(), "case-blocks.yml");
        load();
    }

    public Map<String, Case> cases() { return cases; }
    public Random random() { return random; }

    public void load() {
        cases.clear();
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File(pl.getDataFolder(), "cases.yml"));
        ConfigurationSection cs = cfg.getConfigurationSection("cases");
        if (cs != null) {
            for (String id : cs.getKeys(false)) {
                ConfigurationSection c = cs.getConfigurationSection(id);
                if (c == null) continue;
                Case k = new Case();
                k.id = id;
                k.name = c.getString("name", id);
                k.broadcastOpen = c.getBoolean("broadcast-open", false);
                k.broadcastResult = c.getString("broadcast-result", "rare").toLowerCase();
                ConfigurationSection ps = c.getConfigurationSection("prizes");
                if (ps != null) {
                    for (String pid : ps.getKeys(false)) {
                        ConfigurationSection s = ps.getConfigurationSection(pid);
                        if (s == null) continue;
                        Prize p = new Prize();
                        p.item = Items.build(pl, s);
                        p.commands = s.getStringList("commands");
                        p.giveItem = s.getBoolean("give-item", true);
                        p.weight = Math.max(0.0001, s.getDouble("chance", 1));
                        p.broadcast = s.getBoolean("broadcast", false);
                        p.label = Items.label(s);
                        k.prizes.add(p);
                        k.total += p.weight;
                    }
                }
                if (k.prizes.isEmpty()) {
                    pl.getLogger().warning("В кейсе " + id + " нет призов, он пропущен.");
                    continue;
                }
                cases.put(id, k);
            }
        }
        blocks.clear();
        YamlConfiguration b = YamlConfiguration.loadConfiguration(blocksFile);
        ConfigurationSection bs = b.getConfigurationSection("blocks");
        if (bs != null) {
            for (String k : bs.getKeys(false)) {
                String v = bs.getString(k);
                if (v != null) blocks.put(k.replace('|', ';'), v);
            }
        }
        keys.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(keysFile);
        ConfigurationSection ks = y.getConfigurationSection("players");
        if (ks != null) {
            for (String u : ks.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(u);
                    Map<String, Integer> m = new HashMap<>();
                    ConfigurationSection pc = ks.getConfigurationSection(u);
                    if (pc != null) for (String cid : pc.getKeys(false)) m.put(cid, pc.getInt(cid));
                    keys.put(id, m);
                } catch (IllegalArgumentException ignored) {
                    // пропускаем
                }
            }
        }
        pl.getLogger().info("Кейсов: " + cases.size() + ", привязанных блоков: " + blocks.size());
    }

    // ---------- Блоки ----------

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    public String caseAt(Block b) {
        return blocks.get(key(b));
    }

    public void bind(Block b, String caseId) {
        blocks.put(key(b), caseId);
        saveBlocks();
    }

    public boolean unbind(Block b) {
        boolean r = blocks.remove(key(b)) != null;
        if (r) saveBlocks();
        return r;
    }

    private void saveBlocks() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, String> e : blocks.entrySet()) {
            y.set("blocks." + e.getKey().replace(';', '|'), e.getValue());
        }
        try {
            pl.getDataFolder().mkdirs();
            y.save(blocksFile);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить case-blocks.yml: " + ex.getMessage());
        }
    }

    // ---------- Ключи ----------

    public int keys(UUID id, String caseId) {
        return keys.getOrDefault(id, Map.of()).getOrDefault(caseId, 0);
    }

    public void addKey(UUID id, String caseId, int n) {
        keys.computeIfAbsent(id, k -> new HashMap<>()).merge(caseId, n, Integer::sum);
        saveKeys();
    }

    public boolean takeKey(UUID id, String caseId) {
        if (keys(id, caseId) < 1) return false;
        keys.get(id).merge(caseId, -1, Integer::sum);
        saveKeys();
        return true;
    }

    private void saveKeys() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Integer>> e : keys.entrySet()) {
            for (Map.Entry<String, Integer> c : e.getValue().entrySet()) {
                y.set("players." + e.getKey() + "." + c.getKey(), c.getValue());
            }
        }
        try {
            pl.getDataFolder().mkdirs();
            y.save(keysFile);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить case-keys.yml: " + ex.getMessage());
        }
    }
}
