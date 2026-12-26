package me.firestrike;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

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
        meta.displayName(Component.text("Fire Strike Cannon", NamedTextColor.RED));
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
        strike(hit.getHitPosition().toLocation(p.getWorld()));
    }
    @EventHandler
    public void onHit(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!e.getEntity().getScoreboardTags().contains("firestrike")) return;
        if (!(e.getHitEntity() instanceof org.bukkit.entity.LivingEntity target)) return;
        e.setCancelled(true);
        e.getEntity().remove();
        target.damage(35, org.bukkit.damage.DamageSource
                .builder(org.bukkit.damage.DamageType.ARROW).build());
    }

    private void strike(Location target) {
        int waves = getConfig().getInt("waves");
        int perWave = getConfig().getInt("per-wave");
        double radius = getConfig().getDouble("radius");
        double height = getConfig().getDouble("height");
        double speed = getConfig().getDouble("speed");
        World world = target.getWorld();

        new BukkitRunnable() {
            int wave;

            @Override
            public void run() {
                if (wave++ >= waves) { cancel(); return; }
                ThreadLocalRandom r = ThreadLocalRandom.current();
                for (int i = 0; i < perWave; i++) {
                    double angle = r.nextDouble(Math.PI * 2);
                    double dist = Math.sqrt(r.nextDouble()) * radius;
                    Location spawn = target.clone().add(Math.cos(angle) * dist, height, Math.sin(angle) * dist);
                    world.spawn(spawn, SmallFireball.class, f -> {
                        f.setDirection(new Vector(0, -1, 0));
                        f.setVelocity(new Vector(0, -speed, 0));
                        f.setIsIncendiary(true);
                        f.addScoreboardTag("firestrike");
                    });
                }
                world.playSound(target, Sound.ITEM_FIRECHARGE_USE, 3f, 1f);
            }
        }.runTaskTimer(this, 0L, 2L);
    }
}
