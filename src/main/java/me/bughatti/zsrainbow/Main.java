package me.bughatti.zsrainbow;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Main extends JavaPlugin {

    private final Set<UUID> activos = new HashSet<>();
    private float tono = 0f;
    private int indice = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        iniciarTarea();
    }

    private void iniciarTarea() {
        long velocidad = Math.max(1, getConfig().getLong("velocidad", 2));
        Bukkit.getScheduler().runTaskTimer(this, this::actualizar, 0L, velocidad);
    }

    private void actualizar() {
        Color color = siguienteColor();

        for (UUID uuid : activos) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;

            ItemStack[] armadura = player.getInventory().getArmorContents();
            boolean cambio = false;

            for (ItemStack item : armadura) {
                if (item == null) continue;
                if (item.getItemMeta() instanceof LeatherArmorMeta meta) {
                    meta.setColor(color);
                    item.setItemMeta(meta);
                    cambio = true;
                }
            }

            if (cambio) player.getInventory().setArmorContents(armadura);
        }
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

        if (activos.remove(player.getUniqueId())) {
            enviar(player, "desactivado");
        } else {
            activos.add(player.getUniqueId());
            enviar(player, "activado");
        }
        return true;
    }

    private void enviar(CommandSender sender, String clave) {
        String texto = getConfig().getString("mensajes." + clave, "");
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', texto));
    }
                  }
