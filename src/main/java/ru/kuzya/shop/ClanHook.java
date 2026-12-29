package ru.kuzya.shop;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Связь с KuzyaRegions: множитель денег с мобов от клана (1.0, если клана нет или плагина нет). */
final class ClanHook {
    private ClanHook() {}

    static double moneyMult(UUID id) {
        try {
            Plugin p = Bukkit.getPluginManager().getPlugin("KuzyaRegions");
            if (p == null || !p.isEnabled()) return 1.0;
            Method m = p.getClass().getMethod("clanMoneyMult", UUID.class);
            Object o = m.invoke(p, id);
            return o instanceof Number n ? Math.max(1.0, n.doubleValue()) : 1.0;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return 1.0;
        }
    }
}
