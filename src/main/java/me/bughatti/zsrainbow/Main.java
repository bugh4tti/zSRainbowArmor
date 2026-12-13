package me.bughatti.zsrainbow;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class Main extends JavaPlugin implements Listener {

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private NamespacedKey claveRainbow;
    private NamespacedKey claveColor;
    private float tono = 0f;
    private int indice = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        claveRainbow = new NamespacedKey(this, "rainbow");
        claveColor = new NamespacedKey(this, "color_original");
        getServer().getPluginManager().registerEvents(this, this);
        iniciarTarea();
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            mostrarReal(player);
        }
    }

    private void iniciarTarea() {
        long velocidad = Math.max(1, getConfig().getLong("velocidad", 2));
        Bukkit.getScheduler().runTaskTimer(this, this::actualizar, 0L, velocidad);
    }

    private void actualizar() {
        Color color = siguienteColor();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getGameMode() == GameMode.SPECTATOR) continue;

            for (EquipmentSlot slot : SLOTS) {
                ItemStack real = player.getInventory().getItem(slot);
                if (!tieneRainbow(real)) continue;

                // Copia visual: la armadura real no cambia de color
                ItemStack falso = real.clone();
                LeatherArmorMeta meta = (LeatherArmorMeta) falso.getItemMeta();
                meta.setColor(color);
                falso.setItemMeta(meta);

                enviarEquipo(player, slot, falso);
            }
        }
    }

    private void enviarEquipo(Player dueno, EquipmentSlot slot, ItemStack item) {
        for (Player viewer : dueno.getWorld().getPlayers()) {
            if (viewer.equals(dueno)
                    || (viewer.canSee(dueno)
                    && viewer.getLocation().distanceSquared(dueno.getLocation()) <= 64 * 64)) {
                viewer.sendEquipmentChange(dueno, slot, item);
            }
        }
    }

    // En creativo el cliente puede devolver la copia coloreada: se limpia acá
    @EventHandler
    public void alUsarCreativo(InventoryCreativeEvent event) {
        ItemStack item = event.getCursor();
        if (!tieneRainbow(item)) return;

        ItemStack limpio = item.clone();
        restaurarColor(limpio);
        event.setCursor(limpio);

        if (event.getWhoClicked() instanceof Player player) {
            Bukkit.getScheduler().runTask(this, player::updateInventory);
        }
    }

    private void restaurarColor(ItemStack item) {
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        Integer original = meta.getPersistentDataContainer().get(claveColor, PersistentDataType.INTEGER);
        if (original == null) return;

        Color color = Color.fromRGB(original);
        meta.setColor(color.equals(Bukkit.getItemFactory().getDefaultLeatherColor()) ? null : color);
        item.setItemMeta(meta);
    }

    private void mostrarReal(Player player) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack real = player.getInventory().getItem(slot);
            enviarEquipo(player, slot, real == null ? new ItemStack(Material.AIR) : real);
        }
        player.updateInventory();
    }

    private boolean esCuero(ItemStack item) {
        return item != null
                && item.getType().name().startsWith("LEATHER_")
                && item.getItemMeta() instanceof LeatherArmorMeta;
    }

    private boolean tieneRainbow(ItemStack item) {
        return esCuero(item)
                && item.getItemMeta().getPersistentDataContainer().has(claveRainbow, PersistentDataType.BYTE);
    }

    private Color siguienteColor() {
        List<String> colores = getConfig().getStringList("colores");

        if (!colores.isEmpty()) {
            indice = (indice + 1) % colores.size();
            try {
                return Color.fromRGB(Integer.parseInt(colores.get(indice).replace("#", ""), 16));
            } catch (IllegalArgumentException e) {
                return Color.WHITE;
            }
        }

        tono = (tono + (float) getConfig().getDouble("paso", 0.02)) % 1f;
        return Color.fromRGB(java.awt.Color.HSBtoRGB(tono, 1f, 1f) & 0xFFFFFF);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("zsrainbow.admin")) {
                enviar(sender, "sin-permiso");
                return true;
            }
            reloadConfig();
            Bukkit.getScheduler().cancelTasks(this);
            iniciarTarea();
            enviar(sender, "recargado");
            return true;
        }

        if (!(sender instanceof Player player)) return true;

        if (!player.hasPermission("zsrainbow.use")) {
            enviar(player, "sin-permiso");
            return true;
        }

        alternar(player);
        return true;
    }

    private void alternar(Player player) {
        boolean quitar = false;
        for (EquipmentSlot slot : SLOTS) {
            if (tieneRainbow(player.getInventory().getItem(slot))) quitar = true;
        }

        boolean cambio = false;

        for (EquipmentSlot slot : SLOTS) {
            ItemStack item = player.getInventory().getItem(slot);
            if (!esCuero(item)) continue;

            LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
            if (quitar) {
                meta.getPersistentDataContainer().remove(claveRainbow);
                meta.getPersistentDataContainer().remove(claveColor);
            } else {
                meta.getPersistentDataContainer().set(claveRainbow, PersistentDataType.BYTE, (byte) 1);
                meta.getPersistentDataContainer().set(claveColor, PersistentDataType.INTEGER, meta.getColor().asRGB());
            }
            item.setItemMeta(meta);
            player.getInventory().setItem(slot, item);
            cambio = true;
        }

        if (!cambio) {
            player.sendMessage(ChatColor.RED + "Ponete armadura de cuero primero.");
            return;
        }

        if (quitar) mostrarReal(player);
        enviar(player, quitar ? "desactivado" : "activado");
    }

    private void enviar(CommandSender sender, String clave) {
        String texto = getConfig().getString("mensajes." + clave, "");
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', texto));
    }
            }
