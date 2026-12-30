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
import org.bukkit.inventory.PlayerInventory;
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

        // Возвращает выброшенное удостоверение через 20 секунд.
        Bukkit.getScheduler().runTaskTimer(
                this,
                this::recallCards,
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
        String commandName = command.getName().toLowerCase();

        if (commandName.equals("guard")) {
            return guardCommand(sender, args);
        }

        if (commandName.equals("unguard")) {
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

            List<String> guards = getConfig().getStringList("guards");
            guards.remove(target.getUniqueId().toString());
            getConfig().set("guards", guards);
            saveConfig();

            runCommands("revoke-commands", args[0]);
            removeGuardPrefix(args[0]);
            removeCards(target.getUniqueId());

            sender.sendMessage(color(
                    "&aЗвание снято, удостоверение удалено."
            ));
            return true;
        }

        if (commandName.equals("end") || commandName.equals("dend")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color(
                        "&cКоманда доступна только гвардии."
                ));
                return true;
            }

            if (args.length != 1 || !validName(args[0])) {
                sender.sendMessage(color(
                        "&cИспользование: /" + commandName + " <ник>"
                ));
                return true;
            }

            String path = commandName.equals("end")
                    ? "end-add-command"
                    : "end-remove-command";

            runTemplate(path, args[0], "");
            sender.sendMessage(color(
                    "&aКоманда выполнена для &f" + args[0] + "&a."
            ));
            return true;
        }

        if (commandName.equals("gp")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color(
                        "&cКоманда доступна только гвардии."
                ));
                return true;
            }

            if (args.length < 2 || !validName(args[0])) {
                sender.sendMessage(color(
                        "&cИспользование: /gp <ник> <префикс>"
                ));
                return true;
            }

            String prefix = normalizePrefix(join(args, 1));

            if (!validPrefix(prefix)) {
                sender.sendMessage(color(
                        "&cПрефикс: до 32 символов, без пробелов и команд."
                ));
                return true;
            }

            runTemplate("prefix-command", args[0], prefix);
            sender.sendMessage(color(
                    "&aПрефикс установлен игроку &f" + args[0] + "&a."
            ));
            return true;
        }

        if (commandName.equals("gmute")) {
            if (!isGuard(sender)) {
                sender.sendMessage(color(
                        "&cКоманда доступна только гвардии."
                ));
                return true;
            }

            if (args.length < 2 || !validName(args[0])) {
                sender.sendMessage(color(
                        "&cИспользование: /gmute <ник> <причина или @макет>"
                ));
                return true;
            }

            String reason = join(args, 1);

            if (!validMuteReason(reason)) {
                sender.sendMessage(color(
                        "&cПричина слишком длинная или содержит запрещённые символы."
                ));
                return true;
            }

            dispatch("mute -s " + args[0] + " " + reason);
            sender.sendMessage(color(
                    "&aМут-команда выполнена для &f" + args[0] + "&a."
            ));
            return true;
        }

        return false;
    }

    private boolean guardCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(color("&6&lНациональная гвардия"));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация"));
            sender.sendMessage(color("&e/guard cmds &7— список команд"));
            sender.sendMessage(color(
                    "&e/guard <ник> &7— назначить гвардейца"
            ));
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("rules")) {
            sender.sendMessage(color("&6&lПравила гвардии"));
            sender.sendMessage(color(
                    "&7Национальная гвардия служит и подчиняется Риму."
            ));
            sender.sendMessage(color("&eМут можно выдать за:"));
            sender.sendMessage(color(
                    "&f• разжигание национальной розни;"
            ));
            sender.sendMessage(color("&f• оскорбление родителей;"));
            sender.sendMessage(color("&f• спам."));
            sender.sendMessage(color("&eБан можно выдать за:"));
            sender.sendMessage(color("&f• читы;"));
            sender.sendMessage(color(
                    "&f• убийство игроков, кроме Тора и Бутчера;"
            ));
            sender.sendMessage(color("&f• багоюз."));
            sender.sendMessage(color(
                    "&cВажно: если сомневаешься в наказании — советуйся с администрацией."
            ));
            return true;
        }

        if (sub.equals("info")) {
            sender.sendMessage(color("&6&lИнформация"));
            sender.sendMessage(color(
                    "&fТы гвардеец и поклялся в верности Риму и серверу."
            ));
            sender.sendMessage(color(
                    "&fСлужи серверу и не злоупотребляй полномочиями."
            ));
            sender.sendMessage(color(
                    "&7Звание гвардейца не делает тебя администратором автоматически."
            ));
            return true;
        }

        if (sub.equals("cmds") || sub.equals("commands")) {
            sender.sendMessage(color("&6&lКоманды гвардии"));
            sender.sendMessage(color(
                    "&e/gmute <ник> <причина> &7— выдать мут"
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
                    "&e/gp <ник> <префикс> &7— установить префикс в [скобках]"
            ));
            sender.sendMessage(color("&e/co i &7— осмотр действий"));
            sender.sendMessage(color("&e/guard rules &7— правила"));
            sender.sendMessage(color("&e/guard info &7— информация"));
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
            sender.sendMessage(color("&cИгрок должен быть онлайн."));
            return true;
        }

        List<String> guards = getConfig().getStringList("guards");
        String uuid = target.getUniqueId().toString();

        if (!guards.contains(uuid)) {
            guards.add(uuid);
            getConfig().set("guards", guards);
            saveConfig();
        }

        runCommands("grant-commands", target.getName());

        // Автоматически выдаёт тёмно-синий префикс.
        dispatch(
                "lp user " + target.getName()
                        + " meta setprefix 100 " + GUARD_PREFIX
        );

        giveCard(target);

        sender.sendMessage(color(
                "&a" + target.getName() + " назначен гвардейцем."
        ));
        target.sendMessage(color("&6&lТы назначен гвардейцем Рима."));
        target.sendMessage(color("&eКоманды: &f/guard cmds"));

        return true;
    }

    private void runCommands(String path, String playerName) {
        for (String command : getConfig().getStringList(path)) {
            dispatch(command.replace("{player}", playerName));
        }
    }

    private void runTemplate(
            String path,
            String playerName,
            String prefix
    ) {
        String command = getConfig().getString(path, "");
        command = command.replace("{player}", playerName);
        command = command.replace("{prefix}", prefix);
        command = command.replace(
                "{reason}",
                getConfig().getString("ban-reason", "Бан гвардии")
        );

        dispatch(command);
    }

    private void removeGuardPrefix(String playerName) {
        dispatch(
                "lp user " + playerName
                        + " meta removeprefix 100 " + GUARD_PREFIX
        );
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

    private boolean isGuard(CommandSender sender) {
        if (!(sender instanceof Player)) {
            return false;
        }

        Player player = (Player) sender;
        return getConfig().getStringList("guards")
                .contains(player.getUniqueId().toString());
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
        lore.add(
                ChatColor.DARK_GRAY
                        + CARD_MARKER
                        + player.getUniqueId().toString()
        );

        meta.setLore(lore);
        book.setItemMeta(meta);

        if (player.getInventory().firstEmpty() >= 0) {
            player.getInventory().addItem(book);
        } else {
            player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    book
            );
        }
    }

    private void removeCards(UUID ownerId) {
        String owner = ownerId.toString();

        Player onlinePlayer = Bukkit.getPlayer(ownerId);
        if (onlinePlayer != null) {
            PlayerInventory inventory = onlinePlayer.getInventory();
            ItemStack[] contents = inventory.getContents();

            for (int i = 0; i < contents.length; i++) {
                if (owner.equals(getCardOwner(contents[i]))) {
                    inventory.setItem(i, null);
                }
            }

            onlinePlayer.updateInventory();
        }

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Item) {
                    Item item = (Item) entity;

                    if (owner.equals(getCardOwner(item.getItemStack()))) {
                        item.remove();
                    }
                }
            }
        }
    }

    private void recallCards() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!(entity instanceof Item)) {
                    continue;
                }

                Item item = (Item) entity;
                String ownerId = getCardOwner(item.getItemStack());

                if (ownerId == null) {
                    continue;
                }

                try {
                    UUID uuid = UUID.fromString(ownerId);

                    // Если игрок уже не гвардеец, удостоверение удаляется.
                    if (!getConfig().getStringList("guards").contains(ownerId)) {
                        item.remove();
                        continue;
                    }

                    Player owner = Bukkit.getPlayer(uuid);
                    if (owner != null && owner.isOnline()) {
                        returnCard(owner, item);
                    }
                } catch (IllegalArgumentException ignored) {
                    // У предмета некорректный идентификатор владельца.
                }
            }
        }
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

        Item item = (Item) event.getEntity();
        String ownerId = getCardOwner(item.getItemStack());

        if (ownerId == null) {
            return;
        }

        try {
            UUID uuid = UUID.fromString(ownerId);

            if (!getConfig().getStringList("guards").contains(ownerId)) {
                item.remove();
                return;
            }

            Player owner = Bukkit.getPlayer(uuid);
            if (owner != null && owner.isOnline()) {
                event.setCancelled(true);
                returnCard(owner, item);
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

        if (owner.getInventory().firstEmpty() >= 0) {
            owner.getInventory().addItem(card);
        } else {
            owner.getWorld().dropItemNaturally(owner.getLocation(), card);
        }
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
        player.sendMessage(color(
                "&aБан-команда выполнена для &f" + parts[1] + "&a."
        ));
    }

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }

        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            if (player.getName() != null
                    && player.getName().equalsIgnoreCase(name)) {
                return player;
            }
        }

        return null;
    }

    private boolean validName(String name) {
        return name != null && NAME_PATTERN.matcher(name).matches();
    }

    private boolea
