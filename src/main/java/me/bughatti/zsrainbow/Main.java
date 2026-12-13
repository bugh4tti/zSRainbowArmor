package me.bughatti.zsrainbow;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Main extends JavaPlugin implements Listener {

    private final Map<UUID, Long> ultimoMovimiento = new HashMap<>();
    private NamespacedKey claveColor;
    private NamespacedKey claveRainbow;
    private float tono = 0f;
    private int indice = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        claveColor = new NamespacedKey(this, "color_original");
        claveRainbow = new NamespacedKey(this, "rainbow");
        getServer().getPluginManager().registerEvents(this, this);
        iniciarTarea();
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            restaurarTodo(player);
        }
    }

    private void iniciarTarea() {
        long velocidad = Math.max(1, getConfig().getLong("velocidad", 2));
        Bukkit.getScheduler().runTaskTimer(this, this::actualizar, 0L, velocidad);
    }

    private void actualizar() {
        Color color = siguienteColor();

        for (Player player : Bukkit.getOnlinePlayers()) {
            GameMode modo = player.getGameMode();
            if (modo == GameMode.SPECTATOR) continue;

            // En creativo, quieto = posible inventario abierto
            if (modo == GameMode.CREATIVE && !seEstaMoviendo(player)) {
                restaurarTodo(player);
                continue;
            }

            PlayerInventory inv = player.getInventory();
            for (int slot = 36; slot <= 39; slot++) {
                colorear(inv.getItem(slot), color);
            }

            restaurarGuardados(player);
        }
    }

    private boolean seEstaMoviendo(Player player) {
        long ultimo = ultimoMovimiento.getOrDefault(player.getUniqueId(), 0L);
        return System.currentTimeMillis() - ultimo < 300;
    }

    private LeatherArmorMeta metaCuero(ItemStack item) {
        if (item == null || !item.getType().name().startsWith("LEATHER_")) return null;
        return item.getItemMeta() instanceof LeatherArmorMeta meta ? meta : null;
    }

    private boolean tieneRainbow(LeatherArmorMeta meta) {
        return meta.getPersistentDataContainer().has(claveRainbow, PersistentDataType.BYTE);
    }

    private void colorear(ItemStack item, Color color) {
        LeatherArmorMeta meta = metaCuero(item);
        if (meta == null || !tieneRainbow(meta)) return;

        if (!meta.getPersistentDataContainer().has(claveColor, PersistentDataType.INTEGER)) {
            meta.getPersistentDataContainer().set(claveColor, PersistentDataType.INTEGER, meta.getColor().asRGB());
        }

        meta.setColor(color);
        item.setItemMeta(meta);
    }

    private boolean restaurar(ItemStack item) {
        LeatherArmorMeta meta = metaCuero(item);
        if (meta == null) return false;

        Integer original = meta.getPersistentDataContainer().get(claveColor, PersistentDataType.INTEGER);
        if (original == null) return false;

        Color color = Color.fromRGB(original);
        meta.setColor(color.equals(Bukkit.getItemFactory().getDefaultLeatherColor()) ? null : color);
        meta.getPersistentDataContainer().remove(claveColor);
        item.setItemMeta(meta);
        return true;
    }

    private void restaurarInventario(Inventory inventario) {
        for (int i = 0; i < inventario.getSize(); i++) {
            restaurar(inventario.getItem(i));
        }
    }

    // Todo menos la armadura puesta
    private void restaurarGuardados(Player player) {
        PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            restaurar(inv.getItem(slot));
        }
        restaurar(inv.getItemInOffHand());
        restaurar(player.getItemOnCursor());
    }

    private void restaurarTodo(Player player) {
        PlayerInventory inv = player.getInventory();
        for (int slot = 36; slot <= 39; slot++) {
            restaurar(inv.getItem(slot));
        }
        restaurarGuardados(player);
    }

    private void restaurarDespues(HumanEntity entidad) {
        if (entidad instanceof Player player) {
            Bukkit.getScheduler().runTask(this, () -> restaurarGuardados(player));
        }
    }

    @EventHandler
    public void alMoverse(PlayerMoveEvent event) {
        ultimoMovimiento.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    // Limpia el color de lo que manda el cliente en creativo
    @EventHandler
    public void alUsarCreativo(InventoryCreativeEvent event) {
        ultimoMovimiento.remove(event.getWhoClicked().getUniqueId());

        ItemStack item = event.getCursor().clone();
        if (restaurar(item)) event.setCursor(item);
    }

    @EventHandler
    public void alCambiarModo(PlayerGameModeChangeEvent event) {
        restaurarTodo(event.getPlayer());
    }

    @EventHandler
    public void alClickear(InventoryClickEvent event) {
        restaurarDespues(event.getWhoClicked());
    }

    @EventHandler
    public void alArrastrar(InventoryDragEvent event) {
        restaurarDespues(event.getWhoClicked());
    }

    @EventHandler
    public void alSalir(PlayerQuitEvent event) {
        ultimoMovimiento.remove(event.getPlayer().getUniqueId());
        restaurarTodo(event.getPlayer());
    }

    @EventHandler
    public void alTirar(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (restaurar(item)) event.getItemDrop().setItemStack(item);
    }

    @EventHandler
    public void alMorir(PlayerDeathEvent event) {
        for (ItemStack item : event.getDrops()) {
            restaurar(item);
        }
    }

    @EventHandler
    public void alCerrar(InventoryCloseEvent event) {
        restaurarInventario(event.getInventory());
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
        PlayerInventory inv = player.getInventory();
        boolean quitar = false;

        for (int slot = 36; slot <= 39; slot++) {
            LeatherArmorMeta meta = metaCuero(inv.getItem(slot));
            if (meta != null && tieneRainbow(meta)) quitar = true;
        }

        boolean cambio = false;

        for (int slot = 36; slot <= 39; slot++) {
            ItemStack item = inv.getItem(slot);
            if (metaCuero(item) == null) continue;

            if (quitar) restaurar(item);
            LeatherArmorMeta meta = metaCuero(item);

            if (quitar) {
                meta.getPersistentDataContainer().remove(claveRainbow);
            } else {
                meta.getPersistentDataContainer().set(claveRainbow, PersistentDataType.BYTE, (byte) 1);
            }

            item.setItemMeta(meta);
            cambio = true;
        }

        if (!cambio) {
            player.sendMessage(ChatColor.RED + "Ponete armadura de cuero primero.");
            return;
        }

        enviar(player, quitar ? "desactivado" : "activado");
    }

    private void enviar(CommandSender sender, String clave) {
        String texto = getConfig().getString("mensajes." + clave, "");
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', texto));
    }
                         }
