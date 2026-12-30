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
        String commandName = command.getName().toLowerCase();

        if (commandName.equals("guard")) {
            return handleGuardCommand(sender, args);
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

            removeGuard(target.getUniqueId(), args[0]);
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

            String configPath = commandName.equals("end")
                    ? "end-add-command"
                    : "end-remove-command";

            runConfiguredTemplate(configPath, args[0], "");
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
                        "&cПрефикс содержит неподдерживаемые символы или слишком длинный."
                ));
                return true;
            }

            runConfiguredTemplate("prefix-command", args[0], prefix);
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
                    "&aКоманда мута выполнена для &f" + args[0] + "&a."
            ));
            return true;
        }

        return false;
    }

    private boolean handleGuardCommand(
            CommandSender sender,
            String[] args
    ) {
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

        String subcommand = args[0].toLowerCase();

        if (subcommand.equals("rules")) {
            sendRules(sender);
            return true;
        }

        if (subcommand.equals("info")) {
            sender.sendMessage(color("&6&lИнформация о службе"));
            sender.sendMessage(color(
                    "&fТы гвардеец. Ты поклялся в верности Риму и серверу."
            ));
            sender.sendMessage(color(
                    "&fУ тебя есть доверенные полномочия — используй их ответственно."
            ));
            sender.sendMessage(color(
                    "&fСлужи серверу достойно. Удачи тебе!"
            ));
            sender.sendMessage(color(
                    "&7Звание гвардейца не делает тебя администратором автоматически."
            ));
            return true;
        }

        if (subcommand.equals("cmds")
                || subcommand.equals("commands")) {
            sendCommands(sender);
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
        target.sendMessage(color("&eСписок команд: &f/guard cmds"));

        return true;
    }

    private void sendRules(CommandSender sender) {
        sender.sendMessage(color("&6&lПравила Национальной гвардии"));
        sender.sendMessage(color(
                "&7Национальная гвардия служит и подчиняется Риму."
        ));

        sender.sendMessage(color("&eМут можно выдать за:"));
        sender.sendMessage(color("&f• разжигание национальной розни;"));
        sender.sendMessage(color("&f• оскорбление родителей;"));
        sender.sendMessage(color("&f• спам."));

        sender.sendMessage(color("&eБан можно выдать за:"));
        sender.sendMessage(color("&f• использование читов;"));
        sender.sendMessage(color(
                "&f• убийство игроков, кроме Тора и Бутчера;"
        ));
        sender.sendMessage(color("&f• багоюз."));

        sender.sendMessage(color(
                "&cВажно: сомневаешься в наказании — советуйся с администрацией."
        ));
    }

    private void sendCommands(CommandSender sender) {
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
                "&e/gp <ник> <префикс> &7— выдать префикс в [скобках]"
        ));
        sender.sendMessage(color("&e/co i &7— осмотр действий"));
        sender.sendMessage(color("&e/guard rules &7— правила"));
        sender.sendMessage(color("&e/guard info &7— информация"));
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

        // Выдаёт гвардейский префикс через LuckPerms.
        dispatch(
                "lp user " + player.getName()
                        + " meta setprefix 100 " + GUARD_PREFIX
        );

        giveCard(player);
    }

    private void removeGuard(UUID uuid, String playerName) {
        List<String> guards = getConfig().getStringList("guards");
        guards.remove(uuid.toString());

        getConfig().set("guards", guards);
        saveConfig();

        runConfiguredCommands("revoke-commands", playerName);

        // Убирает стандартный префикс гвардии.
        dispatch(
                "lp user " + playerName
                        + " meta removeprefix 100 " + GUARD_PREFIX
        );

        // Удаляет удостоверение из инвентаря и из мира.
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

    private void runConfiguredCommands(
            String path,
            String playerName
    ) {
        for (String configuredCommand :
                getConfig().getStringList(path)) {
            dispatch(configuredCommand.replace("{player}", playerName));
        }
    }

    private void runConfiguredTemplate(
            String path,
            String playerName,
            String prefix
    ) {
        String configuredCommand = getConfig().getString(path, "");

        configuredCommand = configuredCommand
                .replace("{player}", playerName)
                .replace("{prefix}", prefix)
                .replace(
                        "{reason}",
                        getConfig().getString(
                                "ban-reason",
                                "Бан гвардии"
                        )
                );

        dispatch(configuredCommand);
    }

    private void dispatch(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }

        String cleanCommand = command.trim();

        if (cleanCommand.startsWith("/")) {
            cleanCommand = cleanCommand.substring(1);
        }

        Bukkit.dispatchCommand(
                Bukkit.getConsoleSender(),
                cleanCommand
        );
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
        meta.setAuthor(
                getConfig().getString("card-author", "228Chlik")
        );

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
        String ownerUuid = ownerId.toString();

        Player onlinePlayer = Bukkit.getPlayer(ownerId);

        if (onlinePlayer != null) {
            PlayerInventory inventory = onlinePlayer.getInventory();
            ItemStack[] contents = inventory.getContents();

            for (int slot = 0; slot < contents.length; slot++) {
                if (ownerUuid.equals(getCardOwner(contents[slot]))) {
                    inventory.setItem(slot, null);
                }
            }

            onlinePlayer.updateInventory();
        }

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Item) {
                    Item droppedItem = (Item) entity;

                    if (ownerUuid.equals(
                            getCardOwner(droppedItem.getItemStack())
                    )) {
                        droppedItem.remove();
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

                Item droppedItem = (Item) entity;
                String ownerUuid = getCardOwner(
                        droppedItem.getItemStack()
                );

                if (ownerUuid == null) {
                    continue;
                }

                if (!getConfig().getStringList("guards")
                        .contains(ownerUuid)) {
                    droppedItem.remove();
                    continue;
                }

                try {
                    Player owner = Bukkit.getPlayer(
                            UUID.fromString(ownerUuid)
                    );

                    if (owner != null && owner.isOnline()) {
                        returnCard(owner, droppedItem);
                    }
                } catch (IllegalArgumentException ignored) {
                    // У предмета некорректный UUID владельца.
                }
            }
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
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

        Item droppedItem = (Item) event.getEntity();
        String ownerUuid = getCardOwner(
                droppedItem.getItemStack()
        );

        if (ownerUuid == null) {
            return;
        }

        if (!getConfig().getStringList("guards")
                .contains(ownerUuid)) {
            droppedItem.remove();
            return;
        }

        try {
            Player owner = Bukkit.getPlayer(
                    UUID.fromString(ownerUuid)
            );

            if (owner != null && owner.isOnline()) {
                event.setCancelled(true);
                returnCard(owner, droppedItem);
            }
        } catch (IllegalArgumentException ignored) {
            // У предмета некорректный UUID владельца.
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
            owner.getWorld().dropItemNaturally(
                    owner.getLocation(),
                    card
            );
        }
    }

    private boolean hasCard(
            PlayerInventory inventory,
            String ownerUuid
    ) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null
                    && ownerUuid.equals(getCardOwner(item))) {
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

            if (plainLine != null
                    && plainLine.startsWith(CARD_MARKER)) {
                return plainLine.substring(CARD_MARKER.length());
            }
        }

        return null;
    }

    @EventHandler(priority 
