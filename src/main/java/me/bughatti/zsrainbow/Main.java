package me.bughatti.zsrainbow;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class Main extends JavaPlugin implements Listener {

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] PIECES = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};

    private final Set<UUID> enabled = new HashSet<>();
    private NamespacedKey tag;
    private float hue;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tag = new NamespacedKey(this, "rainbow");
        getServer().getPluginManager().registerEvents(this, this);
        long interval = Math.max(1, getConfig().getLong("interval-ticks", 4));
        getServer().getScheduler().runTaskTimer(this, this::tick, 1L, interval);
    }

    @Override
    public void onDisable() {
        enabled.clear();
        getServer().getOnlinePlayers().forEach(this::cleanAll);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Solo para jugadores.");
            return true;
        }
        boolean on = enabled.add(player.getUniqueId());
        if (!on) {
            enabled.remove(player.getUniqueId());
            cleanAll(player);
        }
        String msg = getConfig().getString(on ? "messages.on" : "messages.off", "");
        player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(msg));
        return true;
    }

    private void tick() {
        hue = (hue + (float) getConfig().getDouble("speed", 0.02)) % 1f;
        Color color = Color.fromRGB(java.awt.Color.HSBtoRGB(hue, 1f, 1f) & 0xFFFFFF);
        for (Player player : getServer().getOnlinePlayers()) {
            PlayerInventory inv = player.getInventory();
            boolean on = enabled.contains(player.getUniqueId());
            for (int i = 0; i < ARMOR.length; i++) {
                ItemStack item = inv.getItem(ARMOR[i]);
                if (item == null || item.isEmpty()) continue;
                if (on && item.getType().name().equals("NETHERITE_" + PIECES[i])) {
                    paint(item, ARMOR[i], color);
                    inv.setItem(ARMOR[i], item);
                } else if (restore(item)) {
                    inv.setItem(ARMOR[i], item);
                }
            }
            // Piezas que ya no estan puestas
            for (int slot = 0; slot <= 40; slot++) {
                if (slot >= 36 && slot <= 39) continue;
                ItemStack item = inv.getItem(slot);
                if (restore(item)) inv.setItem(slot, item);
            }
            ItemStack cursor = player.getItemOnCursor();
            if (restore(cursor)) player.setItemOnCursor(cursor);
            clean(player.getOpenInventory().getTopInventory());
        }
    }

    private void paint(ItemStack item, EquipmentSlot slot, Color color) {
        if (!isTagged(item)) {
            ItemMeta meta = item.getItemMeta();
            meta.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
            item.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(slot)
                    .assetId(Key.key("minecraft:leather"))
                    .equipSound(Key.key("minecraft:intentionally_empty"))
                    .build());
        }
        item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
    }

    private boolean isTagged(ItemStack item) {
        return item != null && !item.isEmpty() && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(tag, PersistentDataType.BYTE);
    }

    private boolean restore(ItemStack item) {
        if (!isTagged(item)) return false;
        item.resetData(DataComponentTypes.EQUIPPABLE);
        item.resetData(DataComponentTypes.DYED_COLOR);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().remove(tag);
        item.setItemMeta(meta);
        return true;
    }

    private void clean(Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (restore(item)) inv.setItem(i, item);
        }
    }

    private void cleanAll(Player player) {
        clean(player.getInventory());
        clean(player.getOpenInventory().getTopInventory());
        ItemStack cursor = player.getItemOnCursor();
        if (restore(cursor)) player.setItemOnCursor(cursor);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        cleanAll(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        enabled.remove(event.getPlayer().getUniqueId());
        cleanAll(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().forEach(this::restore);
        if (event.getKeepInventory()) cleanAll(event.getPlayer());
    }

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent event) {
        ItemStack item = event.getEntity().getItemStack();
        if (restore(item)) event.getEntity().setItemStack(item);
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        ArmorStand stand = event.getRightClicked();
        getServer().getScheduler().runTask(this, () -> {
            EntityEquipment equipment = stand.getEquipment();
            for (EquipmentSlot slot : ARMOR) {
                ItemStack item = equipment.getItem(slot);
                if (restore(item)) equipment.setItem(slot, item);
            }
        });
    }
}
