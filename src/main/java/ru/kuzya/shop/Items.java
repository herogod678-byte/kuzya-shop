package ru.kuzya.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

/** Сборка предметов из конфига (магазин и призы кейсов). */
final class Items {
    private Items() {}

    static Enchantment ench(String name) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
    }

    static ItemStack build(KuzyaShop pl, ConfigurationSection s) {
        Material m = Material.matchMaterial(s.getString("material", "STONE"));
        if (m == null || !m.isItem()) {
            pl.getLogger().warning("Неизвестный предмет: " + s.getString("material") + " (в " + s.getCurrentPath() + ")");
            m = Material.BARRIER;
        }
        ItemStack it = new ItemStack(m, Math.max(1, s.getInt("amount", 1)));
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;

        if (m == Material.SPAWNER && s.isString("spawner-type")
                && meta instanceof BlockStateMeta bsm && bsm.getBlockState() instanceof CreatureSpawner cs) {
            try {
                EntityType et = EntityType.valueOf(s.getString("spawner-type").toUpperCase(Locale.ROOT));
                cs.setSpawnedType(et);
                bsm.setBlockState(cs);
                if (!s.isString("name")) {
                    meta.displayName(T.c("&aСпавнер: ").append(Component.translatable(et.translationKey())
                            .color(net.kyori.adventure.text.format.NamedTextColor.WHITE)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
                }
            } catch (IllegalArgumentException ex) {
                pl.getLogger().warning("Неизвестный тип моба: " + s.getString("spawner-type"));
            }
        }
        if (s.isString("name")) meta.displayName(T.c(s.getString("name")));
        if (s.isList("lore")) {
            List<Component> lore = new ArrayList<>();
            for (String l : s.getStringList("lore")) lore.add(T.c(l));
            meta.lore(lore);
        }
        ConfigurationSection en = s.getConfigurationSection("enchants");
        if (en != null) {
            for (String k : en.getKeys(false)) {
                Enchantment e = ench(k);
                if (e == null) pl.getLogger().warning("Неизвестное зачарование: " + k);
                else meta.addEnchant(e, en.getInt(k, 1), true);
            }
        }
        ConfigurationSection st = s.getConfigurationSection("stored-enchants");
        if (st != null && meta instanceof EnchantmentStorageMeta esm) {
            for (String k : st.getKeys(false)) {
                Enchantment e = ench(k);
                if (e == null) pl.getLogger().warning("Неизвестное зачарование: " + k);
                else esm.addStoredEnchant(e, st.getInt(k, 1), true);
            }
        }
        if (s.getBoolean("glow", false)) meta.setEnchantmentGlintOverride(true);
        if (s.getBoolean("unbreakable", false)) meta.setUnbreakable(true);
        if (s.isString("spawner-egg")) {
            meta.getPersistentDataContainer().set(pl.eggKey(), org.bukkit.persistence.PersistentDataType.STRING,
                    s.getString("spawner-egg").toUpperCase(Locale.ROOT));
        }
        if (s.getBoolean("spawner-tool", false)) {
            meta.getPersistentDataContainer().set(pl.toolKey(), org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        }
        if (s.getBoolean("empty-spawner", false)) {
            meta.getPersistentDataContainer().set(pl.emptyKey(), org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        }
        it.setItemMeta(meta);
        return it;
    }

    /** Копия предмета с дополнительными строками описания. */
    static ItemStack withLore(ItemStack base, List<String> extra) {
        ItemStack it = base.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        for (String l : extra) lore.add(T.c(l));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack simple(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(T.c(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(T.c(s));
            mt.lore(l);
        }
        i.setItemMeta(mt);
        return i;
    }

    static ItemStack filler() {
        return simple(Material.GRAY_STAINED_GLASS_PANE, " ");
    }

    static ItemStack back() {
        return simple(Material.ARROW, "&7« Назад");
    }

    static String label(ConfigurationSection s) {
        if (s.isString("name")) return s.getString("name");
        String mat = s.getString("material", "STONE").toLowerCase(Locale.ROOT).replace('_', ' ');
        return "&f" + mat;
    }
}
