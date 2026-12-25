package me.bddumb.sellgui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SellGUI extends JavaPlugin implements Listener {
    private static final int SIZE = 54;
    private static final int ITEM_SLOTS = 45; // slots 0-44 hold items
    private static final int SELL_SLOT = 49;  // middle of the bottom row

    // Essentials commands that would sell without opening the menu
    private static final Set<String> DIRECT_SELL = Set.of("/esell", "/essentials:sell", "/essentials:esell");

    private static final class Menu implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("sell").setTabCompleter((sender, command, alias, args) -> List.of());
        getCommand("sellgui").setTabCompleter((sender, command, alias, args) ->
                args.length == 1 && "reload".startsWith(args[0].toLowerCase(Locale.ROOT))
                        ? List.of("reload") : List.of());
    }

    @Override
    public void onDisable() {
        // Give items back on shutdown or reload
        closeMenus();
    }

    private void closeMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof Menu) {
                returnItems(player, top);
                player.closeInventory();
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("sellgui")) {
            if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;
            closeMenus(); // open menus close and give their items back
            sender.sendMessage(Component.text("SellGUI reloaded.", NamedTextColor.GREEN));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (isBlockedMode(player) || lacksPermission(player)) return true;
        Menu menu = new Menu();
        Inventory inv = Bukkit.createInventory(menu, SIZE, Component.text("Sell Items"));
        menu.inventory = inv;

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int slot = ITEM_SLOTS; slot < SIZE; slot++) {
            inv.setItem(slot, filler);
        }
        ItemStack sellButton = button(Material.EMERALD_BLOCK, "SELL", NamedTextColor.GREEN);
        ItemMeta sellMeta = sellButton.getItemMeta();
        sellMeta.lore(List.of(
                Component.text("Click to sell your items", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Close the menu to take them back", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        sellButton.setItemMeta(sellMeta);
        inv.setItem(SELL_SLOT, sellButton);
        player.openInventory(inv);
        return true;
    }

    // Not triggered by performCommand, so the menu's own sale still works
    @EventHandler(ignoreCancelled = true)
    public void onCommandTyped(PlayerCommandPreprocessEvent event) {
        String command = event.getMessage().split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (!DIRECT_SELL.contains(command)) return;
        Player player = event.getPlayer();
        if (isBlockedMode(player)) {
            event.setCancelled(true);
        } else if (carriesFilledContainer(player)) {
            event.setCancelled(true);
            player.sendMessage(Component.text(
                    "You are carrying a filled shulker box or bundle. Use /sell instead.",
                    NamedTextColor.YELLOW));
        }
    }

    private boolean lacksPermission(Player player) {
        if (player.hasPermission("essentials.sell.bulk")) return false;
        player.sendMessage(Component.text("You do not have permission to sell.", NamedTextColor.RED));
        return true;
    }

    private boolean isBlockedMode(Player player) {
        GameMode mode = player.getGameMode();
        if (mode != GameMode.CREATIVE && mode != GameMode.SPECTATOR) return false;
        player.sendMessage(Component.text("You cannot sell in this game mode.", NamedTextColor.RED));
        return true;
    }

    private boolean carriesFilledContainer(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.isEmpty() && hasContents(item)) return true;
        }
        return false;
    }

    // Shulker boxes, other containers and bundles that still hold items
    private boolean hasContents(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BundleMeta bundle) return bundle.hasItems();
        return meta instanceof BlockStateMeta block && block.hasBlockState()
                && block.getBlockState() instanceof Container container
                && !container.getSnapshotInventory().isEmpty();
    }

    private ItemStack button(Material material, String name, NamedTextColor color) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu)) return;

        // Double-click collecting must not pull the bottom row items
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            Material cursor = event.getCursor().getType();
            if (cursor == Material.GRAY_STAINED_GLASS_PANE || cursor == Material.EMERALD_BLOCK) {
                event.setCancelled(true);
            }
        }

        int slot = event.getRawSlot();
        if (slot < ITEM_SLOTS || slot >= SIZE) return;

        event.setCancelled(true);
        ClickType click = event.getClick();
        if (slot == SELL_SLOT && (click.isLeftClick() || click.isRightClick())) {
            Player player = (Player) event.getWhoClicked();
            // Run on the next tick: inventories must not be closed inside a click event
            Bukkit.getScheduler().runTask(this, () -> sell(player, top));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
        for (int slot : event.getRawSlots()) {
            if (slot >= ITEM_SLOTS && slot < SIZE) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu) {
            Player player = (Player) event.getPlayer();
            returnItems(player, event.getInventory());
        }
    }

    private void returnItems(Player player, Inventory menu) {
        List<ItemStack> items = takeItems(menu);
        if (player.isDead()) {
            // Only the owner can pick up dropped items
            items.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item)
                    .setOwner(player.getUniqueId()));
        } else {
            give(player, items);
        }
    }

    // Removes and returns everything in the 45 item slots
    private List<ItemStack> takeItems(Inventory menu) {
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < ITEM_SLOTS; slot++) {
            ItemStack item = menu.getItem(slot);
            if (item == null || item.isEmpty()) continue;
            items.add(item.clone());
            menu.setItem(slot, null);
        }
        return items;
    }

    private void give(Player player, List<ItemStack> items) {
        for (ItemStack item : items) {
            for (ItemStack left : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItem(player.getLocation(), left).setOwner(player.getUniqueId());
            }
        }
    }

    private void collect(PlayerInventory inventory, List<ItemStack> into) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.isEmpty()) into.add(item.clone());
        }
    }

    // Essentials can only sell from the player's inventory. So for this one tick,
    // the inventory holds only the menu items while "/sell inventory" runs.
    private void sell(Player player, Inventory menu) {
        if (!player.isOnline() || player.isDead()
                || player.getOpenInventory().getTopInventory().getHolder() != menu.getHolder()) return;

        if (isBlockedMode(player) || lacksPermission(player)) {
            player.closeInventory(); // closing returns the items
            return;
        }

        List<ItemStack> items = takeItems(menu);
        player.closeInventory();
        if (items.isEmpty()) return;

        // Filled containers never reach Essentials
        List<ItemStack> filled = new ArrayList<>(items.stream().filter(this::hasContents).toList());
        items.removeIf(this::hasContents);
        if (!filled.isEmpty()) {
            player.sendMessage(Component.text("Empty your shulker boxes and bundles before selling them.",
                    NamedTextColor.YELLOW));
        }

        PlayerInventory inventory = player.getInventory();
        ItemStack[] own = inventory.getContents();
        for (int i = 0; i < own.length; i++) {
            if (own[i] != null) own[i] = own[i].clone();
        }

        List<ItemStack> unsold = new ArrayList<>();
        int next = 0;
        boolean swapped = false;
        try {
            while (next < items.size()) {
                inventory.clear();
                swapped = true;
                // A player holds 36 stacks, so 45 stacks need two rounds
                for (int slot = 0; slot < 36 && next < items.size(); slot++) {
                    inventory.setItem(slot, items.get(next++));
                }
                if (!player.performCommand("essentials:sell inventory")) {
                    getLogger().warning("Could not run essentials:sell. Is 'sell' disabled in Essentials?");
                    player.sendMessage(Component.text("Selling is not available right now.", NamedTextColor.RED));
                }
                collect(inventory, unsold);
                inventory.clear();
                swapped = false;
            }
        } finally {
            // Always give the real inventory back, even after an error
            if (swapped) collect(inventory, unsold);
            inventory.setContents(own);
            unsold.addAll(items.subList(next, items.size()));
            unsold.addAll(filled);
            give(player, unsold);
        }
    }
}
