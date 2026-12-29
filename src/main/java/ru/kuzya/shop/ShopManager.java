package ru.kuzya.shop;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Лоты магазина, склад, пополнение и покупка. */
public final class ShopManager {
    public static final class Lot {
        public String id;
        public int slot;
        public ConfigurationSection sec;
        public ItemStack base;
        public boolean giveItem;
        public boolean donate;
        public long price;
        public int stock = -1;
        public int cur;
        public int restockMin;
        public int restockAmt;
        public int playerLimit;
        public List<String> commands = new ArrayList<>();
        public long next;
        public final Map<UUID, Integer> bought = new HashMap<>();
        public String label;
        public Component labelComp;
    }

    private final KuzyaShop pl;
    private final Map<String, Lot> lots = new LinkedHashMap<>();
    private final File stateFile;
    private YamlConfiguration cfg;
    private int rows = 6;
    private String title = "&8Скупщик";

    public ShopManager(KuzyaShop pl) {
        this.pl = pl;
        this.stateFile = new File(pl.getDataFolder(), "shop-state.yml");
        load();
    }

    public Map<String, Lot> lots() { return lots; }
    public int rows() { return rows; }
    public String title() { return title; }

    public Lot bySlot(int slot) {
        for (Lot l : lots.values()) if (l.slot == slot) return l;
        return null;
    }

    public void load() {
        File f = new File(pl.getDataFolder(), "shop.yml");
        cfg = YamlConfiguration.loadConfiguration(f);
        rows = Math.max(1, Math.min(6, cfg.getInt("shop.rows", 6)));
        title = cfg.getString("shop.title", "&8Скупщик");
        lots.clear();
        YamlConfiguration st = YamlConfiguration.loadConfiguration(stateFile);
        long now = System.currentTimeMillis();
        ConfigurationSection s = cfg.getConfigurationSection("lots");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(id);
            if (c == null) continue;
            Lot l = new Lot();
            l.id = id;
            l.sec = c;
            l.slot = c.getInt("slot", 0);
            l.base = Items.build(pl, c);
            l.giveItem = c.getBoolean("give-item", true);
            l.donate = c.getString("currency", "coins").equalsIgnoreCase("donate");
            l.price = l.donate ? Math.round(c.getDouble("price", 1) * 100.0) : Math.round(c.getDouble("price", 1));
            l.stock = c.getInt("stock", -1);
            l.restockMin = c.getInt("restock-minutes", 0);
            l.restockAmt = c.getInt("restock-amount", 0);
            l.playerLimit = 0;
            l.commands = c.getStringList("commands");
            l.label = Items.label(c);
            l.labelComp = c.isString("name") ? T.m(c.getString("name"))
                    : Component.translatable(l.base.getType().translationKey());
            if (l.stock > 0) {
                l.cur = Math.min(l.stock, st.getInt("lots." + id + ".cur", l.stock));
                l.next = st.getLong("lots." + id + ".next", 0);
                if (l.restockMin > 0 && l.next <= 0) l.next = now + l.restockMin * 60_000L;
            }
            ConfigurationSection b = st.getConfigurationSection("lots." + id + ".bought");
            if (b != null) {
                for (String u : b.getKeys(false)) {
                    try {
                        l.bought.put(UUID.fromString(u), b.getInt(u));
                    } catch (IllegalArgumentException ignored) {
                        // пропускаем
                    }
                }
            }
            lots.put(id, l);
        }
        pl.getLogger().info("Лотов в магазине: " + lots.size());
    }

    public void saveState() {
        YamlConfiguration y = new YamlConfiguration();
        for (Lot l : lots.values()) {
            String p = "lots." + l.id;
            y.set(p + ".cur", l.cur);
            y.set(p + ".next", l.next);
            for (Map.Entry<UUID, Integer> e : l.bought.entrySet()) {
                y.set(p + ".bought." + e.getKey(), e.getValue());
            }
        }
        try {
            pl.getDataFolder().mkdirs();
            y.save(stateFile);
        } catch (IOException ex) {
            pl.getLogger().severe("Не удалось сохранить shop-state.yml: " + ex.getMessage());
        }
    }

    /** Пополнение склада по таймеру: товар возвращается до максимума (stock), больше максимума не бывает. */
    public void tick() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        List<Lot> done = new ArrayList<>();
        for (Lot l : lots.values()) {
            if (l.stock > 0 && l.restockMin > 0 && now >= l.next) {
                boolean was = l.cur < l.stock;
                refill(l);
                changed = true;
                if (was) done.add(l);
            }
        }
        if (changed) saveState();
        if (!done.isEmpty()) announce(done);
    }

    private void announce(List<Lot> done) {
        Component msg = T.m("&6[Продавец] &fТовары пополнены: ");
        int shown = 0;
        for (Lot l : done) {
            if (shown >= 6) break;
            if (shown > 0) msg = msg.append(T.m("&7, "));
            msg = msg.append(l.labelComp);
            shown++;
        }
        if (done.size() > shown) msg = msg.append(T.m(" &7и ещё " + (done.size() - shown)));
        Bukkit.getServer().broadcast(msg);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendActionBar(T.m("&6Продавец пополнил товары!"));
        }
    }

    private void refill(Lot l) {
        l.cur = l.stock;
        l.bought.clear();
        l.next = System.currentTimeMillis() + l.restockMin * 60_000L;
    }

    public void restockAll() {
        for (Lot l : lots.values()) {
            if (l.stock > 0) {
                l.cur = l.stock;
                l.bought.clear();
                if (l.restockMin > 0) l.next = System.currentTimeMillis() + l.restockMin * 60_000L;
            }
        }
        saveState();
    }

    public String priceText(Lot l) {
        return l.donate ? pl.eco().donateText(l.price) : pl.eco().coinsText(l.price);
    }

    public static String timeLeft(long ms) {
        long min = Math.max(1, ms / 60_000L + 1);
        if (min >= 60) return (min / 60) + " ч " + (min % 60) + " мин";
        return min + " мин";
    }

    /** Покупка. Возвращает текст ошибки или null при успехе. */
    public String purchase(Player p, Lot l) {
        UUID id = p.getUniqueId();
        if (l.stock > 0 && l.cur <= 0) return "Этот лот распродан. Загляни позже: товар пополняется.";
        if (l.playerLimit > 0 && l.bought.getOrDefault(id, 0) >= l.playerLimit) {
            return "Ты уже купил максимум этого лота. Лимит обновится при пополнении.";
        }
        if (l.giveItem && p.getInventory().firstEmpty() == -1) return "Освободи слот в инвентаре.";
        boolean paid = l.donate ? pl.eco().takeDonate(id, l.price) : pl.eco().takeCoins(id, l.price);
        if (!paid) return "Недостаточно средств. Нужно: " + priceText(l);
        if (l.stock > 0) l.cur--;
        l.bought.merge(id, 1, Integer::sum);
        if (l.giveItem) p.getInventory().addItem(l.base.clone());
        for (String cmd : l.commands) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
        }
        saveState();
        pl.eco().saveIfDirty();
        return null;
    }
}
