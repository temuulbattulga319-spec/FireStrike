package me.firestrike;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

public class FireStrikePlugin extends JavaPlugin implements Listener {
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private NamespacedKey key;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        key = new NamespacedKey(this, "rod");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.displayName(Component.text("Flamethrower Cannon", NamedTextColor.WHITE));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        rod.setItemMeta(meta);
        p.getInventory().addItem(rod);
        return true;
    }

    @EventHandler
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.FISHING) return;
        Player p = e.getPlayer();
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        ItemStack item = p.getInventory().getItem(hand);
        if (!item.hasItemMeta() || !item.getItemMeta().getPersistentDataContainer().has(key)) return;

        e.setCancelled(true);
        if (!p.hasPermission("firestrike.use")) return;

        long now = System.currentTimeMillis();
        if (now < cooldowns.getOrDefault(p.getUniqueId(), 0L)) {
            p.sendActionBar(Component.text("Recharging...", NamedTextColor.GRAY));
            return;
        }
        RayTraceResult hit = p.rayTraceBlocks(getConfig().getDouble("range"));
        if (hit == null) {
            p.sendActionBar(Component.text("Aim at a block", NamedTextColor.GRAY));
            return;
        }
        cooldowns.put(p.getUniqueId(), now + getConfig().getLong("cooldown-seconds") * 1000);
        Location spot = hit.getHitPosition().toLocation(p.getWorld());
        for (int i = 0; i < getConfig().getInt("repeat", 1); i++) {
            getServer().getScheduler().runTaskLater(this, () -> strike(spot),
                    i * getConfig().getLong("repeat-delay", 20));
        }
    }

    private void strike(Location target) {
        double radius = getConfig().getDouble("radius");
        double height = getConfig().getDouble("height");
        double speed = getConfig().getDouble("speed");
        World world = target.getWorld();
        Location start = target.clone().add(0, height, 0);
        int rings = 10;
        int perRing = 100;

        for (int ring = 1; ring <= rings; ring++) {
            double dist = radius * ring / rings;
            for (int i = 0; i < perRing; i++) {
                double angle = Math.PI * 2 * i / perRing;
                Vector dir = new Vector(Math.cos(angle) * dist, -height, Math.sin(angle) * dist).normalize();
                world.spawn(start, Arrow.class, a -> {
                    a.setBasePotionType(PotionType.STRONG_HARMING);
                    a.setGravity(false);
                    a.setVelocity(dir.clone().multiply(speed));
                    a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    getServer().getScheduler().runTaskLater(this, a::remove, 400);
                });
            }
        }
        world.playSound(target, Sound.ENTITY_ARROW_SHOOT, 3f, 1f);
    }
}
