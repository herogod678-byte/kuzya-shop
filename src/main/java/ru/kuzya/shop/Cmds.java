package ru.kuzya.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;

public final class Cmds implements CommandExecutor, TabCompleter {
    private final KuzyaShop pl;

    public Cmds(KuzyaShop pl) {
        this.pl = pl;
    }

    private static void msg(CommandSender s, String text) {
        s.sendMessage(T.m(text));
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("shop.admin")) return true;
        msg(s, "&cУ тебя нет прав на это.");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "coins": coins(sender, a); break;
            case "baltop": baltop(sender); break;
            case "coinpay": coinpay(sender, a); break;
            case "kecon": kecon(sender, a); break;
            case "kshop": kshop(sender, a); break;
            case "kcase": kcase(sender, a); break;
            default: break;
        }
        return true;
    }

    // ---------- Баланс ----------

    private void coins(CommandSender s, String[] a) {
        UUID id;
        String name;
        if (a.length > 0 && s.hasPermission("shop.admin")) {
            id = pl.eco().resolve(a[0]);
            if (id == null) {
                msg(s, "&cИгрок &f" + a[0] + " &cне найден.");
                return;
            }
            name = pl.eco().name(id);
        } else if (s instanceof Player p) {
            id = p.getUniqueId();
            name = p.getName();
        } else {
            msg(s, "Укажи ник: /coins <ник>");
            return;
        }
        msg(s, "&6&l=== Баланс игрока " + name + " ===");
        msg(s, "&7Коины: " + pl.eco().coinsText(pl.eco().coins(id)));
        msg(s, "&7Донат: " + pl.eco().donateText(pl.eco().donate(id)));
    }

    private void baltop(CommandSender s) {
        msg(s, "&6&l=== Топ-10 богачей (коины) ===");
        int i = 1;
        for (java.util.Map.Entry<UUID, Long> e : pl.eco().topCoins(10)) {
            msg(s, "&e" + i + ". &f" + pl.eco().name(e.getKey()) + " &7— " + pl.eco().coinsText(e.getValue()));
            i++;
        }
        if (i == 1) msg(s, "&7Пока никто ничего не заработал.");
    }

    private void coinpay(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            msg(s, "Только для игроков.");
            return;
        }
        if (a.length < 2) {
            msg(s, "&eИспользуй: &f/coinpay <ник> <сумма>");
            return;
        }
        UUID to = pl.eco().resolve(a[0]);
        if (to == null) {
            msg(s, "&cИгрок &f" + a[0] + " &cне найден.");
            return;
        }
        if (to.equals(p.getUniqueId())) {
            msg(s, "&cСебе переводить нельзя.");
            return;
        }
        long n;
        try {
            n = Long.parseLong(a[1]);
        } catch (NumberFormatException ex) {
            msg(s, "&cСумма должна быть целым числом.");
            return;
        }
        if (n < 1) {
            msg(s, "&cМинимальная сумма — 1.");
            return;
        }
        if (!pl.eco().takeCoins(p.getUniqueId(), n)) {
            msg(s, "&cНедостаточно коинов.");
            return;
        }
        pl.eco().addCoins(to, n);
        msg(s, "&aТы перевёл &f" + pl.eco().name(to) + " &a" + pl.eco().coinsText(n));
        Player t = Bukkit.getPlayer(to);
        if (t != null) msg(t, "&aИгрок &f" + p.getName() + " &aперевёл тебе " + pl.eco().coinsText(n));
        pl.eco().saveIfDirty();
    }

    private void kecon(CommandSender s, String[] a) {
        if (!admin(s)) return;
        if (a.length < 4) {
            msg(s, "&eИспользуй: &f/kecon <give|take|set> <ник> <coins|donate> <сумма>");
            return;
        }
        UUID id = pl.eco().resolve(a[1]);
        if (id == null) {
            msg(s, "&cИгрок &f" + a[1] + " &cне найден (он должен хоть раз зайти на сервер).");
            return;
        }
        boolean donate = a[2].equalsIgnoreCase("donate");
        if (!donate && !a[2].equalsIgnoreCase("coins")) {
            msg(s, "&cВалюта: coins или donate.");
            return;
        }
        double v;
        try {
            v = Double.parseDouble(a[3].replace(',', '.'));
        } catch (NumberFormatException ex) {
            msg(s, "&cСумма — число.");
            return;
        }
        long amount = donate ? Math.round(v * 100.0) : Math.round(v);
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "give":
                if (donate) pl.eco().addDonate(id, amount); else pl.eco().addCoins(id, amount);
                break;
            case "take":
                if (donate) pl.eco().addDonate(id, -amount); else pl.eco().addCoins(id, -amount);
                break;
            case "set":
                if (donate) pl.eco().setDonate(id, amount); else pl.eco().setCoins(id, amount);
                break;
            default:
                msg(s, "&cДействие: give, take или set.");
                return;
        }
        pl.eco().saveIfDirty();
        msg(s, "&aГотово. Баланс " + pl.eco().name(id) + ": " + pl.eco().coinsText(pl.eco().coins(id))
                + " &7| " + pl.eco().donateText(pl.eco().donate(id)));
        Player t = Bukkit.getPlayer(id);
        if (t != null && !a[0].equalsIgnoreCase("take")) {
            msg(t, "&aТвой баланс пополнен: &f" + (donate ? pl.eco().donateText(amount) : pl.eco().coinsText(amount)));
        }
    }

    // ---------- Магазин ----------

    private void kshop(CommandSender s, String[] a) {
        if (!admin(s)) return;
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            msg(s, "&6&l=== Магазин: команды админа ===");
            msg(s, "&e/kshop npc create seller|buyer &7— создать NPC (продавец или скупщик) на своём месте");
            msg(s, "&e/kshop npc remove &7— удалить ближайшего NPC (до 5 блоков)");
            msg(s, "&e/kshop open [ник] &7— открыть магазин продавца (себе или игроку)");
            msg(s, "&e/kshop buyer [ник] &7— открыть меню скупщика");
            msg(s, "&e/kshop give tool|spawner <тип|empty> [ник] &7— выдать ножницы/спавнер");
            msg(s, "&e/kshop restock &7— пополнить склад всех лотов сразу");
            msg(s, "&e/kshop reload &7— перезагрузить config/shop/cases");
            msg(s, "&e/kecon give|take|set <ник> <coins|donate> <сумма> &7— экономика");
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                pl.reloadAll();
                msg(s, "&aКонфиги перезагружены.");
                break;
            case "restock":
                pl.shop().restockAll();
                msg(s, "&aСклад всех лотов пополнен.");
                break;
            case "open": {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
                if (t == null) {
                    msg(s, "&cИгрок не найден.");
                    return;
                }
                pl.shopGui().openShop(t);
                break;
            }
            case "npc":
                npc(s, a);
                break;
            case "buyer": {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
                if (t == null) {
                    msg(s, "&cИгрок не найден.");
                    return;
                }
                pl.buyerGui().open(t);
                break;
            }
            case "give":
                give(s, a);
                break;
            default:
                msg(s, "&cНеизвестная команда. /kshop help");
                break;
        }
    }

    private void give(CommandSender s, String[] a) {
        if (a.length < 2) {
            msg(s, "&eИспользуй: &f/kshop give tool [ник] &eили &f/kshop give spawner <тип|empty> [ник]");
            return;
        }
        boolean tool = a[1].equalsIgnoreCase("tool");
        int nickIdx = tool ? 2 : 3;
        org.bukkit.inventory.ItemStack item;
        if (tool) {
            item = pl.spawners().toolItem();
        } else if (a[1].equalsIgnoreCase("spawner") && a.length >= 3) {
            if (a[2].equalsIgnoreCase("empty")) {
                item = pl.spawners().emptySpawnerItem();
            } else {
                try {
                    item = pl.spawners().spawnerItem(EntityType.valueOf(a[2].toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ex) {
                    msg(s, "&cНеизвестный тип моба: &f" + a[2] + "&c. Пример: ZOMBIE, SKELETON, CREEPER.");
                    return;
                }
            }
        } else {
            msg(s, "&eИспользуй: &f/kshop give tool [ник] &eили &f/kshop give spawner <тип|empty> [ник]");
            return;
        }
        Player t = a.length > nickIdx ? Bukkit.getPlayerExact(a[nickIdx]) : (s instanceof Player p ? p : null);
        if (t == null) {
            msg(s, "&cИгрок не найден или не онлайн.");
            return;
        }
        t.getInventory().addItem(item).values().forEach(it -> t.getWorld().dropItemNaturally(t.getLocation(), it));
        msg(s, "&aВыдано игроку &f" + t.getName() + "&a.");
    }

    private void npc(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            msg(s, "Только для игроков.");
            return;
        }
        if (a.length < 2) {
            msg(s, "&eИспользуй: &f/kshop npc create seller|buyer &eили &f/kshop npc remove");
            return;
        }
        if (a[1].equalsIgnoreCase("create")) {
            boolean buyer = a.length > 2 && a[2].equalsIgnoreCase("buyer");
            if (a.length < 3 || (!buyer && !a[2].equalsIgnoreCase("seller"))) {
                msg(s, "&eУкажи тип: &f/kshop npc create seller &e(продавец) или &f/kshop npc create buyer &e(скупщик)");
                return;
            }
            String path = buyer ? "npc.buyer" : "npc.seller";
            Location loc = p.getLocation();
            loc.setYaw(loc.getYaw() + 180f);
            Villager v = (Villager) p.getWorld().spawnEntity(loc, EntityType.VILLAGER);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(true);
            v.setRemoveWhenFarAway(false);
            v.setCollidable(false);
            v.setCustomNameVisible(true);
            v.customName(T.m(pl.getConfig().getString(path + ".name", buyer ? "&e&lСкупщик" : "&6&lПродавец")));
            String prof = pl.getConfig().getString(path + ".profession", buyer ? "FARMER" : "LIBRARIAN").toLowerCase(Locale.ROOT);
            Villager.Profession pr = Registry.VILLAGER_PROFESSION.get(NamespacedKey.minecraft(prof));
            if (pr != null) v.setProfession(pr);
            v.getPersistentDataContainer().set(pl.npcKey(), PersistentDataType.BYTE, (byte) (buyer ? 2 : 1));
            msg(s, buyer ? "&aNPC-скупщик создан. Клик по нему откроет меню скупки."
                    : "&aNPC-продавец создан. Клик по нему откроет магазин.");
        } else if (a[1].equalsIgnoreCase("remove")) {
            for (Entity e : p.getNearbyEntities(5, 5, 5)) {
                if (e.getPersistentDataContainer().has(pl.npcKey(), PersistentDataType.BYTE)) {
                    e.remove();
                    msg(s, "&aNPC удалён.");
                    return;
                }
            }
            msg(s, "&cРядом (5 блоков) нет NPC-скупщика.");
        }
    }

    // ---------- Кейсы ----------

    private void kcase(CommandSender s, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("keys")) {
            UUID id;
            if (a.length > 1 && s.hasPermission("shop.admin")) id = pl.eco().resolve(a[1]);
            else if (s instanceof Player p) id = p.getUniqueId();
            else id = null;
            if (id == null) {
                msg(s, "&cИгрок не найден.");
                return;
            }
            msg(s, "&6&lКлючи игрока " + pl.eco().name(id) + ":");
            for (CaseManager.Case c : pl.cases().cases().values()) {
                msg(s, "&7 • " + c.name + "&7: &f" + pl.cases().keys(id, c.id));
            }
            return;
        }
        if (!admin(s)) return;
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            msg(s, "&6&l=== Кейсы: команды админа ===");
            msg(s, "&e/kcase givekey <ник> <кейс> [кол-во] &7— выдать ключи");
            msg(s, "&e/kcase set <кейс> &7— привязать кейс к блоку, на который смотришь");
            msg(s, "&e/kcase unset &7— снять привязку с блока, на который смотришь");
            msg(s, "&e/kcase list &7— список кейсов");
            msg(s, "&e/kcase keys [ник] &7— ключи игрока");
            msg(s, "&e/kcase reload &7— перезагрузить конфиги");
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "list":
                for (CaseManager.Case c : pl.cases().cases().values()) {
                    msg(s, "&7 • &f" + c.id + " &7— " + c.name + " &7(призов: " + c.prizes.size() + ")");
                }
                break;
            case "reload":
                pl.reloadAll();
                msg(s, "&aКонфиги перезагружены.");
                break;
            case "givekey": {
                if (a.length < 3) {
                    msg(s, "&eИспользуй: &f/kcase givekey <ник> <кейс> [кол-во]");
                    return;
                }
                UUID id = pl.eco().resolve(a[1]);
                if (id == null) {
                    msg(s, "&cИгрок &f" + a[1] + " &cне найден (он должен хоть раз зайти на сервер).");
                    return;
                }
                CaseManager.Case c = pl.cases().cases().get(a[2]);
                if (c == null) {
                    msg(s, "&cКейс &f" + a[2] + " &cне найден. /kcase list");
                    return;
                }
                int n = 1;
                if (a.length > 3) {
                    try {
                        n = Math.max(1, Integer.parseInt(a[3]));
                    } catch (NumberFormatException ex) {
                        msg(s, "&cКоличество — целое число.");
                        return;
                    }
                }
                pl.cases().addKey(id, c.id, n);
                msg(s, "&aВыдано ключей: &f" + n + " &a(" + c.name + "&a) игроку &f" + pl.eco().name(id));
                Player t = Bukkit.getPlayer(id);
                if (t != null) msg(t, "&aТы получил ключей: &f" + n + " &aот кейса " + c.name + "&a.");
                break;
            }
            case "set": {
                if (!(s instanceof Player p)) {
                    msg(s, "Только для игроков.");
                    return;
                }
                if (a.length < 2 || !pl.cases().cases().containsKey(a[1])) {
                    msg(s, "&cУкажи существующий кейс: /kcase list");
                    return;
                }
                Block b = p.getTargetBlockExact(6);
                if (b == null) {
                    msg(s, "&cПосмотри на блок (до 6 блоков).");
                    return;
                }
                pl.cases().bind(b, a[1]);
                msg(s, "&aБлок привязан к кейсу &f" + a[1] + "&a. Клик по нему откроет меню кейса.");
                break;
            }
            case "unset": {
                if (!(s instanceof Player p)) {
                    msg(s, "Только для игроков.");
                    return;
                }
                Block b = p.getTargetBlockExact(6);
                if (b != null && pl.cases().unbind(b)) msg(s, "&aПривязка снята.");
                else msg(s, "&cЭтот блок не привязан к кейсу.");
                break;
            }
            default:
                msg(s, "&cНеизвестная команда. /kcase help");
                break;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        List<String> pool = new ArrayList<>();
        if (name.equals("kshop") && s.hasPermission("shop.admin")) {
            if (a.length == 1) pool = List.of("help", "npc", "open", "buyer", "give", "restock", "reload");
            else if (a.length == 2 && a[0].equalsIgnoreCase("give")) pool = List.of("tool", "spawner");
            else if (a.length == 2 && a[0].equalsIgnoreCase("npc")) pool = List.of("create", "remove");
            else if (a.length == 3 && a[0].equalsIgnoreCase("npc")) pool = List.of("seller", "buyer");
        } else if (name.equals("kecon") && s.hasPermission("shop.admin")) {
            if (a.length == 1) pool = List.of("give", "take", "set");
            else if (a.length == 3) pool = List.of("coins", "donate");
            else if (a.length == 2) pool = online();
        } else if (name.equals("kcase") && s.hasPermission("shop.admin")) {
            if (a.length == 1) pool = List.of("help", "givekey", "set", "unset", "list", "keys", "reload");
            else if (a.length == 2 && a[0].equalsIgnoreCase("givekey")) pool = online();
            else if ((a.length == 3 && a[0].equalsIgnoreCase("givekey"))
                    || (a.length == 2 && a[0].equalsIgnoreCase("set"))) pool = new ArrayList<>(pl.cases().cases().keySet());
        } else if (name.equals("coinpay") && a.length == 1) {
            pool = online();
        }
        for (String x : pool) if (x.toLowerCase(Locale.ROOT).startsWith(last)) out.add(x);
        return out;
    }

    private List<String> online() {
        List<String> l = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) l.add(p.getName());
        return l;
    }
}
