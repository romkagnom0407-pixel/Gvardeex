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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class GuardPlugin extends JavaPlugin implements Listener {

    private static final Pattern VALID_NAME =
            Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static final String CARD_MARKER = "RG_CARD_OWNER:";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);

        // Проверяет выброшенные удостоверения каждые 20 секунд.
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

            OfflinePlayer target = findKnownPlayer(args[0]);

            if (target == null) {
                sender.sendMessage(color(
                        "&cИгрок не найден. Пусть он хотя бы раз зайдёт на сервер."
                ));
                return true;
            }

            removeGuard(target.getUniqueId(), args[0]);
            sender.sendMessage(color("&aИгрок снят с должности гвардейца."));
            return true;
        }

        if (cmd.equals("end") || cmd.equals("dend")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color(
                        "&cЭта команда доступна только гвардии."
                ));
                return true;
            }

            if (args.length != 1 || !validName(args[0])) {
                sender.sendMessage(color("&cИспользование: /" + cmd + " <ник>"));
                return true;
            }

            String path = cmd.equals("end")
                    ? "end-add-command"
                    : "end-remove-command";

            runConsoleTemplate(path, args[0], "");
            sender.sendMessage(color(
                    "&aКоманда доступа в Энд выполнена для &f"
                            + args[0] + "&a."
            ));
            return true;
        }

        if (cmd.equals("gp")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color(
                        "&cЭта команда доступна только гвардии."
                ));
                return true;
            }

            if (args.length < 2 || !validName(args[0])) {
                sender.sendMessage(color(
                        "&cИспользование: /gp <ник> <префикс>"
                ));
                sender.sendMessage(color(
                        "&7Пример: /gp Steve &c[Гвардия]"
                ));
                return true;
            }

            String prefix = join(args, 1);
            boolean validPrefix = prefix.length() <= 32;

            for (char character : prefix.toCharArray()) {
                boolean allowed =
                        Character.isLetterOrDigit(character)
                                || character == '_'
                                || character == '['
                                || character == ']'
                                || character == '&'
                                || character == '§'
                                || character == '#'
                                || character == '-';

                if (!allowed) {
                    validPrefix = false;
                    break;
                }
            }

            if (!validPrefix) {
                sender.sendMessage(color(
                        "&cПрефикс: до 32 символов, без пробелов и команд."
                ));
                return true;
            }

            runConsoleTemplate("prefix-command", args[0], prefix);
            sender.sendMessage(color(
                    "&aПрефикс установлен игроку &f" + args[0] + "&a."
            ));
            return true;
        }

        return false;
    }

    private boolean handleGuard(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(color("&6&lНациональная гвардия"));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация о службе"));
            sender.sendMessage(color("&e/guard cmds &7— список команд"));
            sender.sendMessage(color(
                    "&e/guard <ник> &7— назначить гвардейца (админ)"
            ));
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("rules")) {
            sendRules(sender);
            return true;
        }

        if (sub.equals("info")) {
            sender.sendMessage(color("&6&lИнформация для гвардейца"));
            sender.sendMessage(color(
                    "&fТы гвардеец. Ты поклялся в верности Риму и серверу."
            ));
            sender.sendMessage(color(
                    "&fТебе доверены игровые полномочия, перечисленные в правилах."
            ));
            sender.sendMessage(color(
                    "&fСлужи серверу достойно и соблюдай правила."
            ));
            sender.sendMessage(color(
                    "&7Статус гвардейца сам по себе не делает тебя администратором."
            ));
            return true;
        }

        if (sub.equals("cmds") || sub.equals("commands")) {
            sender.sendMessage(color("&6&lКоманды гвардии"));
            sender.sendMessage(color(
                    "&e/mute <ник> ... &7— команда плагина мута"
            ));
            sender.sendMessage(color(
                    "&e/ban <ник> &7— бан с постоянной причиной"
            ));
            sender.sendMessage(color(
                    "&e/end <ник> &7— выдать доступ в Энд"
            ));
            sender.sendMessage(color(
                    "&e/dend <ник> &7— забрать доступ в Энд"
            ));
            sender.sendMessage(color(
                    "&e/gp <ник> <префикс> &7— выдать префикс"
            ));
            sender.sendMessage(color(
                    "&e/co i &7— осмотр действий, если установлен CoreProtect"
            ));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация о службе"));
            return true;
        }

        if (!sender.hasPermission("guard.admin")) {
            sender.sendMessage(color(
                    "&cНет прав назначать гвардейцев."
            ));
            return true;
        }

        if (args.length != 1 || !validName(args[0])) {
            sender.sendMessage(color("&cИспользование: /guard <ник>"));
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);

        if (target == null) {
            sender.sendMessage(color(
                    "&cДля назначения игрок должен быть онлайн."
            ));
            return true;
        }

        addGuard(target);

        sender.sendMessage(color(
                "&a" + target.getName() + " назначен гвардейцем."
        ));
        target.sendMessage(color("&6&lТы назначен гвардейцем Рима."));
        target.sendMessage(color(
                "&eУдостоверение выдано. Справка: &f/guard cmds"
        ));

        return true;
    }

    private void sendRules(CommandSender sender) {
        sender.sendMessage(color("&6&lПравила Национальной гвардии"));
        sender.sendMessage(color("&7Гвардия служит и подчиняется Риму."));

        sender.sendMessage(color("&eМут можно выдать, если игрок:"));
        sender.sendMessage(color("&f• разжигает национальную рознь;"));
        sender.sendMessage(color("&f• оскорбляет родителей;"));
        sender.sendMessage(color("&f• спамит."));

        sender.sendMessage(color("&eБан можно выдать, если игрок:"));
        sender.sendMessage(color("&f• использует читы;"));
        sender.sendMessage(color(
                "&f• убивает других игроков, кроме Тора или Бутчера;"
        ));
        sender.sendMessage(color("&f• багоюзит."));

        sender.sendMessage(color(
                "&7Применяй наказания только по правилам сервера."
        ));
    }

    private void addGuard(Player player) {
        List<String> guards = getConfig().getStringList("guards");
        String uuid = player.getUniqueId().toString();

        if (!guards.contains(uuid)) {
            guards.add(uuid);
            getConfig().set("guards", guards);
            saveConfig();
        }

        runConfiguredCommands("grant-commands", player.getName());
        giveCard(player);
    }

    private void removeGuard(UUID uuid, String name) {
        List<String> guards = getConfig().getStringList("guards");
        guards.remove(uuid.toString());

        getConfig().set("guards", guards);
        saveConfig();

        runConfiguredCommands("revoke-commands", name);
    }

    private boolean isGuard(CommandSender sender) {
        if (!(sender instanceof Player)) {
            return false;
        }

        Player player = (Player) sender;

        return getConfig().getStringList("guards")
                .contains(player.getUniqueId().toString());
    }

    private void runConfiguredCommands(String path, String playerName) {
        for (String line : getConfig().getStringList(path)) {
            String command = line.replace("{player}", playerName);
            dispatch(command);
        }
    }

    private void runConsoleTemplate(
            String path,
            String playerName,
            String prefix
    ) {
        String template = getConfig().getString(path, "");

        String result = template
                .replace("{player}", playerName)
                .replace("{prefix}", prefix)
                .replace(
                        "{reason}",
                        getConfig().getString("ban-reason", "Бан гвардии")
                );

        dispatch(result);
    }

    private void dispatch(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }

        String cleanCommand = command.trim();

        if (cleanCommand.startsWith("/")) {
            cleanCommand = cleanCommand.substring(1);
        }

        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cleanCommand);
    }

    private void giveCard(Player player) {
        if (hasCard(
                player.getInventory(),
                player.getUniqueId().toString()
        )) {
            return;
        }

        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();

        meta.setTitle("Удостоверение Национальной гвардии");
        meta.setAuthor(getConfig().getString("card-author", "228Chlik"));

        List<String> pages = new ArrayList<String>();

        pages.add(color(
                "&6&lУДОСТОВЕРЕНИЕ ГВАРДЕЙЦА\n\n"
                        + "&0Я, 228Chlik, подтверждаю:\n"
                        + "игрок " + player.getName()
                        + " официально состоит в Национальной гвардии.\n\n"
                        + "Ему доверены игровые полномочия гвардейца."
        ));

        pages.add(color(
                "&6&lПОЛНОМОЧИЯ\n\n"
                        + "&0• мутить и банить по правилам;\n"
                        + "• выдавать и отзывать доступ в Энд;\n"
                        + "• проверять дома игроков;\n"
                        + "• создавать города и регионы;\n"
                        + "• выдавать префиксы;\n"
                        + "• использовать /co i при наличии CoreProtect.\n\n"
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
        lore.add(ChatColor.DARK_GRAY
                + CARD_MARKER
                + player.getUniqueId().toString());

        meta.setLore(lore);
        book.setItemMeta(meta);

        giveOrDrop(player, book);
    }

    private void giveOrDrop(Player player, ItemStack item) {
        PlayerInventory inventory = player.getInventory();

        if (inventory.firstEmpty() >= 0) {
            inventory.addItem(item);
        } else {
            player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    item
            );
        }
    }

    private void recallDroppedCards() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Item)) {
                    continue;
                }

                Item droppedItem = (Item) entity;
                String ownerId = getCardOwner(droppedItem.getItemStack());

                if (ownerId == null) {
                    continue;
                }

                try {
                    Player owner = Bukkit.getPlayer(UUID.fromString(ownerId));

                    if (owner != null && owner.isOnline()) {
                        returnCard(owner, droppedItem);
                    }
                } catch (IllegalArgumentException ignored) {
                    // У предмета некорректный идентификатор владельца.
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCardDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Item)) {
            return;
        }

        Item droppedItem = (Item) event.getEntity();
        String ownerId = getCardOwner(droppedItem.getItemStack());

        if (ownerId == null) {
            return;
        }

        try {
            Player owner = Bukkit.getPlayer(UUID.fromString(ownerId));

            if (owner != null && owner.isOnline()) {
                event.setCancelled(true);
                returnCard(owner, droppedItem);
            }
        } catch (IllegalArgumentException ignored) {
            // У предмета некорректный идентификатор владельца.
        }
    }

    private void returnCard(Player owner, Item droppedItem) {
        ItemStack card = droppedItem.getItemStack().clone();
        droppedItem.remove();

        if (hasCard(
                owner.getInventory(),
                owner.getUniqueId().toString()
        )) {
            return;
        }

        giveOrDrop(owner, card);
    }

    private boolean hasCard(PlayerInventory inventory, String ownerId) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null && ownerId.equals(getCardOwner(item))) {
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
            String plainLine = ChatColor.stripColor(line);

            if (plainLine != null && plainLine.startsWith(CARD_MARKER)) {
                return plainLine.substring(CARD_MARKER.length());
            }
        }

        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGuardBan(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();

        if (!isGuard(player)) {
            return;
        }

        String message = event.getMessage().trim();
        String[] parts = message.split("\\s+");

        if (parts.length == 0 || !parts[0].equalsIgnoreCase("/ban")) {
            return;
        }

        event.setCancelled(true);

        if (parts.length < 2 || !validName(parts[1])) {
            player.sendMessage(color("&cИспользование: /ban <ник>"));
            return;
        }

        runConsoleTemplate("ban-command", parts[1], "");

        player.sendMessage(color(
                "&aИгрок &f" + parts[1]
                        + "&a забанен с установленной причиной."
        ));
    }

    private OfflinePlayer findKnownPlayer(String name) {
        Player onlinePlayer = Bukkit.getPlayerExact(name);

        if (onlinePlayer != null) {
            return onlinePlayer;
        }

        for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
            String offlineName = offlinePlayer.getName();

            if (offlineName != null
                    && offlineName.equalsIgnoreCase(name)) {
                return offlinePlayer;
            }
        }

        return null;
    }

    private boolean validName(String name) {
        return name != null && VALID_NAME.matcher(name).matches();
    }

    private String join(String[] parts, int start) {
        StringBuilder result = new StringBuilder();

        for (int i = start; i < parts.length; i++) {
            if (i > start) {
                result.append(' ');
            }

            result.append(parts[i]);
        }

        return result.toString();
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}ring())) {
            return;
        }

        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();

        meta.setTitle("Удостоверение Национальной гвардии");
        meta.setAuthor(getConfig().getString("card-author", "228Chlik"));

        List<String> pages = new ArrayList<>();
        pages.add(color(
                "&6&lУДОСТОВЕРЕНИЕ ГВАРДЕЙЦА\n\n" +
                "&0Я, 228Chlik, подтверждаю:\n" +
                "игрок " + player.getName() + " официально состоит в Национальной гвардии.\n\n" +
                "Ему доверены игровые полномочия гвардейца."
        ));
        pages.add(color(
                "&6&lПОЛНОМОЧИЯ\n\n" +
                "&0• мутить и банить по правилам;\n" +
                "• выдавать и отзывать доступ в Энд;\n" +
                "• проверять дома игроков;\n" +
                "• создавать города и регионы;\n" +
                "• выдавать префиксы;\n" +
                "• использовать /co i при наличии CoreProtect.\n\n" +
                "&cГвардия служит и подчиняется Риму."
        ));
        pages.add(color(
                "&6&lСЛУЖБА\n\n" +
                "&0Гвардеец обязан соблюдать правила сервера и не злоупотреблять полномочиями.\n\n" +
                "Удостоверение является игровым предметом сервера."
        ));

        meta.setPages(pages);
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.DARK_GRAY + CARD_MARKER + player.getUniqueId().toString());
        meta.setLore(lore);

        book.setItemMeta(meta);
        giveOrDrop(player, book);
    }

    private void giveOrDrop(Player player, ItemStack item) {
        PlayerInventory inventory = player.getInventory();
        if (inventory.firstEmpty() >= 0) {
            inventory.addItem(item);
        } else {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        }
    }

    private void recallDroppedCards() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Item)) {
                    continue;
                }

                Item dropped = (Item) entity;
                String ownerId = getCardOwner(dropped.getItemStack());
                if (ownerId == null) {
                    continue;
                }

                Player owner = Bukkit.getPlayer(UUID.fromString(ownerId));
                if (owner != null && owner.isOnline()) {
                    returnCard(owner, dropped);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCardDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Item)) {
            return;
        }

        Item dropped = (Item) event.getEntity();
        String ownerId = getCardOwner(dropped.getItemStack());
        if (ownerId == null) {
            return;
        }

        Player owner;
        try {
            owner = Bukkit.getPlayer(UUID.fromString(ownerId));
        } catch (IllegalArgumentException exception) {
            return;
        }

        if (owner != null && owner.isOnline()) {
            event.setCancelled(true);
            returnCard(owner, dropped);
        }
    }

    private void returnCard(Player owner, Item dropped) {
        ItemStack card = dropped.getItemStack().clone();
        dropped.remove();

        if (hasCard(owner.getInventory(), owner.getUniqueId().toString())) {
            return;
        }

        giveOrDrop(owner, card);
    }

    private boolean hasCard(PlayerInventory inventory, String ownerId) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null && ownerId.equals(getCardOwner(item))) {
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGuardBan(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!isGuard(player)) {
            return;
        }

        String message = event.getMessage().trim();
        String[] parts = message.split("\\s+");

        if (parts.length == 0 || !parts[0].equalsIgnoreCase("/ban")) {
            return;
        }

        event.setCancelled(true);

        if (parts.length < 2 || !validName(parts[1])) {
            player.sendMessage(color("&cИспользование: /ban <ник>"));
            return;
        }

        runConsoleTemplate("ban-command", parts[1], "");
        player.sendMessage(color("&aИгрок &f" + parts[1] + "&a забанен с установленной причиной."));
    }

    private OfflinePlayer findKnownPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }

        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (offline.getName() != null && offline.getName().equalsIgnoreCase(name)) {
                return offline;
            }
        }
        return null;
    }

    private boolean validName(String name) {
        return name != null && VALID_NAME.matcher(name).matches();
    }

    private String join(String[] parts, int start) {
        StringBuilder result = new StringBuilder();
        for (int i = start; i < parts.length; i++) {
            if (i > start) {
                result.append(' ');
            }
            result.append(parts[i]);
        }
        return result.toString();
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
