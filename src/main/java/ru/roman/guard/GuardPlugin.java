package ru.roman.guard;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class GuardPlugin extends JavaPlugin implements Listener {

    private static final Pattern NAME_PATTERN =
            Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static final String CARD_MARKER = "RG_CARD_OWNER:";
    private static final String GUARD_PREFIX = "&1[ГВАРДИЯ]";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskTimer(
                this,
                this::recallDroppedCards,
                400L,
                400L
        );

        getLogger().info("RomanGuard включён.");
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("guard")) {
            return handleGuard(sender, args);
        }

        if (cmd.equals("unguard")) {
            if (!sender.hasPermission("guard.admin")) {
                sender.sendMessage(color("&cНет прав."));
                return true;
            }

            if (args.length != 1 || !validName(args[0])) {
                sender.sendMessage(color("&cИспользование: /unguard <ник>"));
                return true;
            }

            OfflinePlayer target = findPlayer(args[0]);
            if (target == null) {
                sender.sendMessage(color("&cИгрок не найден."));
                return true;
            }

            removeGuard(target.getUniqueId(), args[0]);
            sender.sendMessage(color("&aЗвание снято, удостоверение удалено."));
            return true;
        }

        if (cmd.equals("end") || cmd.equals("dend")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color("&cКоманда доступна только гвардии."));
                return true;
            }

            if (args.length != 1 || !validName(args[0])) {
                sender.sendMessage(color("&cИспользование: /" + cmd + " <ник>"));
                return true;
            }

            String path = cmd.equals("end")
                    ? "end-add-command"
                    : "end-remove-command";

            runTemplate(path, args[0], "");
            sender.sendMessage(color("&aКоманда выполнена для &f" + args[0]));
            return true;
        }

        if (cmd.equals("gp")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color("&cКоманда доступна только гвардии."));
                return true;
            }

            if (args.length < 2 || !validName(args[0])) {
                sender.sendMessage(color("&cИспользование: /gp <ник> <префикс>"));
                return true;
            }

            String prefix = normalizePrefix(join(args, 1));
            if (!validPrefix(prefix)) {
                sender.sendMessage(color("&cПрефикс слишком длинный или содержит запрещённые символы."));
                return true;
            }

            runTemplate("prefix-command", args[0], prefix);
            sender.sendMessage(color("&aПрефикс установлен игроку &f" + args[0]));
            return true;
        }

        if (cmd.equals("gmute")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color("&cКоманда доступна только гвардии."));
                return true;
            }

            if (args.length < 2 || !validName(args[0])) {
                sender.sendMessage(color("&cИспользование: /gmute <ник> <причина или @макет>"));
                return true;
            }

            String reason = join(args, 1);
            if (!validMuteReason(reason)) {
                sender.sendMessage(color("&cПроверь текст причины."));
                return true;
            }

            dispatch("mute -s " + args[0] + " " + reason);
            sender.sendMessage(color("&aКоманда мута выполнена для &f" + args[0]));
            return true;
        }

        return false;
    }

    private boolean handleGuard(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(color("&6&lНациональная гвардия"));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация"));
            sender.sendMessage(color("&e/guard cmds &7— команды"));
            sender.sendMessage(color("&e/guard <ник> &7— назначить гвардейца"));
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("rules")) {
            sender.sendMessage(color("&6&lПравила Национальной гвардии"));
            sender.sendMessage(color("&7Гвардия служит и подчиняется Риму."));
            sender.sendMessage(color("&eМут: национальная рознь, оскорбление родителей, спам."));
            sender.sendMessage(color("&eБан: читы, багоюз, убийство игроков."));
            sender.sendMessage(color("&7Исключение по убийствам: Тор и Бутчер."));
            sender.sendMessage(color("&cСомневаешься в наказании — советуйся с администрацией."));
            return true;
        }

        if (sub.equals("info")) {
            sender.sendMessage(color("&6&lИнформация о службе"));
            sender.sendMessage(color("&fТы гвардеец, поклявшийся в верности Риму и серверу."));
            sender.sendMessage(color("&fИспользуй полномочия ответственно и служи серверу."));
            sender.sendMessage(color("&7Звание гвардейца не делает тебя администратором автоматически."));
            return true;
        }

        if (sub.equals("cmds") || sub.equals("commands")) {
            sender.sendMessage(color("&6&lКоманды гвардии"));
            sender.sendMessage(color("&e/gmute <ник> <причина> &7— выдать мут"));
            sender.sendMessage(color("&e/ban <ник> &7— бан с постоянной причиной"));
            sender.sendMessage(color("&e/end <ник> &7— выдать доступ в Энд"));
            sender.sendMessage(color("&e/dend <ник> &7— забрать доступ в Энд"));
            sender.sendMessage(color("&e/gp <ник> <префикс> &7— выдать префикс в [скобках]"));
            sender.sendMessage(color("&e/co i &7— осмотр действий"));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация"));
            return true;
        }

        if (!sender.hasPermission("guard.admin")) {
            sender.sendMessage(color("&cНет прав назначать гвардейцев."));
            return true;
        }

        if (args.length != 1 || !validName(args[0])) {
            sender.sendMessage(color("&cИспользование: /guard <ник>"));
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(color("&cИгрок должен быть онлайн."));
            return true;
        }

        addGuard(target);
        sender.sendMessage(color("&a" + target.getName() + " назначен гвардейцем."));
        target.sendMessage(color("&6&lТы назначен гвардейцем Рима."));
        target.sendMessage(color("&eСписок команд: &f/guard cmds"));
        return true;
    }

    private void addGuard(Player player) {
        List<String> guards = getConfig().getStringList("guards");
        String uuid = player.getUniqueId().toString();

        if (!guards.contains(uuid)) {
            guards.add(uuid);
            getConfig().set("guards", guards);
            saveConfig();
        }

        runCommands("grant-commands", player.getName());
        dispatch("lp user " + player.getName()
                + " meta setprefix 100 " + GUARD_PREFIX);
        giveCard(player);
    }

    private void removeGuard(UUID uuid, String playerName) {
        List<String> guards = getConfig().getStringList("guards");
        guards.remove(uuid.toString());
        getConfig().set("guards", guards);
        saveConfig();

        runCommands("revoke-commands", playerName);
        dispatch("lp user " + playerName
                + " meta removeprefix 100 " + GUARD_PREFIX);
        removeCards(uuid);
    }

    private boolean isGuard(CommandSender sender) {
        if (!(sender instanceof Player)) {
            return false;
        }

        Player player = (Player) sender;
        return getConfig().getStringList("guards")
                .contains(player.getUniqueId().toString());
    }

    private void runCommands(String path, String playerName) {
        for (String line : getConfig().getStringList(path)) {
            dispatch(line.replace("{player}", playerName));
        }
    }

    private void runTemplate(String path, String playerName, String prefix) {
        String line = getConfig().getString(path, "");
        line = line.replace("{player}", playerName);
        line = line.replace("{prefix}", prefix);
        line = line.replace(
                "{reason}",
                getConfig().getString("ban-reason", "Бан гвардии")
        );
        dispatch(line);
    }

    private void dispatch(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }

        String clean = command.trim();
        if (clean.startsWith("/")) {
            clean = clean.substring(1);
        }

        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), clean);
    }

    private void giveCard(Player player) {
        String owner = player.getUniqueId().toString();
        if (hasCard(player, owner)) {
            return;
        }

        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.setTitle("Удостоверение гвардейца");
        meta.setAuthor(getConfig().getString("card-author", "228Chlik"));

        List<String> pages = new ArrayList<String>();
        pages.add(color(
                "&6&lУДОСТОВЕРЕНИЕ\n\n"
                        + "&0Я, 228Chlik, подтверждаю:\n"
                        + "игрок " + player.getName()
                        + " официально состоит в Национальной гвардии.\n\n"
                        + "Ему доверены полномочия гвардейца."
        ));
        pages.add(color(
                "&6&lПОЛНОМОЧИЯ\n\n"
                        + "&0Мутить и банить по правилам;\n"
                        + "выдавать и отзывать доступ в Энд;\n"
                        + "проверять дома игроков;\n"
                        + "создавать города и регионы;\n"
                        + "свободно выбирать любой город для жилья;\n"
                        + "мэр не должен отказывать гвардейцу в проживании;\n"
                        + "выдавать префиксы;\n"
                        + "использовать /co i.\n\n"
                        + "&cГвардия служит и подчиняется Риму."
        ));
        pages.add(color(
                "&6&lСЛУЖБА\n\n"
                        + "&0Гвардеец обязан соблюдать правила сервера "
                        + "и не злоупотреблять полномочиями.\n\n"
                        + "Это игровое удостоверение сервера."
        ));

        meta.setPages(pages);

        List<String> lore = new ArrayList<String>();
        lore.add(ChatColor.DARK_GRAY + CARD_MARKER + owner);
        meta.setLore(lore);
        book.setItemMeta(meta);

        if (player.getInventory().firstEmpty() >= 0) {
            player.getInventory().addItem(book);
        } else {
            player.getWorld().dropItemNaturally(player.getLocation(), book);
        }
    }

    private void removeCards(UUID ownerId) {
        String owner = ownerId.toString();
        Player player = Bukkit.getPlayer(ownerId);

        if (player != null) {
            ItemStack[] items = player.getInventory().getContents();

            for (int i = 0; i < items.length; i++) {
                if (owner.equals(getCardOwner(items[i]))) {
                    player.getInventory().setItem(i, null);
                }
            }

            player.updateInventory();
        }

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Item) {
                    Item dropped = (Item) entity;
                    if (owner.equals(getCardOwner(dropped.getItemStack()))) {
                        dropped.remove();
                    }
                }
            }
        }
    }

    private void recallDroppedCards() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Item)) {
                    continue;
                }

                Item dropped = (Item) entity;
                String owner = getCardOwner(dropped.getItemStack());

                if (owner == null) {
                    continue;
                }

                if (!getConfig().getStringList("guards").contains(owner)) {
                    dropped.remove();
                    continue;
                }

                try {
                    Player player = Bukkit.getPlayer(UUID.fromString(owner));
                    if (player != null && player.isOnline()) {
                        returnCard(player, dropped);
                    }
                } catch (IllegalArgumentException ignored) {
                    // Некорректный UUID удостоверения.
                }
            }
        }
    }

    private void returnCard(Player player, Item dropped) {
        ItemStack card = dropped.getItemStack().clone();
        dropped.remove();

        if (hasCard(player, player.getUniqueId().toString())) {
            return;
        }

        if (player.getInventory().firstEmpty() >= 0) {
            player.getInventory().addItem(card);
        } else {
            player.getWorld().dropItemNaturally(player.getLocation(), card);
        }
    }

    private boolean hasCard(Player player, String owner) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && owner.equals(getCardOwner(item))) {
                return true;
            }
        }
        return false;
    }

    private String getCardOwner(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return null;
        }

        for (String line : meta.getLore()) {
            String plain = ChatColor.stripColor(line);
            if (plain != null && plain.startsWith(CARD_MARKER)) {
                return plain.substring(CARD_MARKER.length());
            }
        }

        return null;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!getConfig().getStringList("guards")
                .contains(player.getUniqueId().toString())) {
            removeCards(player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCardDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Item)) {
            return;
        }

        Item dropped = (Item) event.getEntity();
        String owner = getCardOwner(dropped.getItemStack());

        if (owner == null) {
            return;
        }

        if (!getConfig().getStringList("guards").contains(owner)) {
            dropped.remove();
            return;
        }

        try {
            Player player = Bukkit.getPlayer(UUID.fromString(owner));
            if (player != null && player.isOnline()) {
                event.setCancelled(true);
                returnCard(player, dropped);
            }
        } catch (IllegalArgumentException ignored) {
            // Некорректный UUID удостоверения.
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGuardBan(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!isGuard(player)) {
            return;
        }

        String[] parts = event.getMessage().trim().split("\\s+");
        if (parts.length == 0 || !parts[0].equalsIgnoreCase("/ban")) {
            return;
        }

        event.setCancelled(true);

        if (parts.length < 2 || !validName(parts[1])) {
            player.sendMessage(color("&cИспользование: /ban <ник>"));
            return;
        }

        runTemplate("ban-command", parts[1], "");
        player.sendMessage(color("&aБан-команда выполнена для &f" + parts[1]));
    }

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }

        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (offline.getName() != null
                    && offline.getName().equalsIgnoreCase(name)) {
                return offline;
            }
        }

        return null;
    }

    private boolean validName(String name) {
        return name != null && NAME_PATTERN.matcher(name).matches();
    }

    private String normalizePrefix(String prefix) {
        return "[" + prefix.replace("[", "").replace("]", "") + "]";
    }

    private boolean validPrefix(String prefix) {
        if (prefix == null || prefix.length() > 32) {
            return false;
        }

        for (char c : prefix.toCharArray()) {
            if (!(Character.isLetterOrDigit(c) || c == ' '
                    || c == '_' || c == '[' || c == ']'
                    || c == '&' || c == '§' || c == '#'
                    || c == '-')) {
                return false;
            }
        }

        return true;
    }

    private boolean validMuteReason(String reason) {
        if (reason == null || reason.length() > 100) {
            return false;
        }

        for (char c : reason.toCharArray()) {
            if (!(Character.isLetterOrDigit(c) || c == ' '
                    || c == '_' || c == '-' || c == '.'
                    || c == ',' || c == '!' || c == '?'
                    || c == ':' || c == '(' || c == ')'
                    || c == '@' || c == '/')) {
                return false;
            }
        }

        return true;
    }

    private String join(String[] args, int start) {
        StringBuilder result = new StringBuilder();

        for (int i = start; i < args.length; i++) {
            if (i > start) {
                result.append(' ');
            }
            result.append(args[i]);
        }

        return result.toString();
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
