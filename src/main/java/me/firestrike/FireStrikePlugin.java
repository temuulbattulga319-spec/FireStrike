package me.firestrike;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.*;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.*;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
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

    private ItemStack makeRod() {
        ItemStack rod = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.displayName(Component.text("Flamethrower Cannon", NamedTextColor.WHITE));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        ((Damageable) meta).setDamage(Material.FISHING_ROD.getMaxDurability() - 1);
        rod.setItemMeta(meta);
        return rod;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (!cmd.getName().equals("firestrikeshulker")) {
            p.getInventory().addItem(makeRod());
            return true;
        }
        ItemStack shulker = new ItemStack(Material.SHULKER_BOX);
        BlockStateMeta meta = (BlockStateMeta) shulker.getItemMeta();
        ShulkerBox box = (ShulkerBox) meta.getBlockState();
        for (int i = 0; i < 27; i++) {
            box.getInventory().setItem(i, makeRod());
        }
        meta.setBlockState(box);
        shulker.setItemMeta(meta);
        p.getInventory().addItem(shulker);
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
        p.getInventory().setItem(hand, null);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);

        Location spot = hit.getHitPosition().toLocation(p.getWorld());
        for (int i = 0; i < getConfig().getInt("repeat", 1); i++) {
            getServer().getScheduler().runTaskLater(this, () -> strike(spot),
                    i * getConfig().getLong("repeat-delay", 20));
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!e.getEntity().getScoreboardTags().contains("firestrike")) return;
        e.setCancelled(true);
        Location at = e.getEntity().getLocation();
        e.getEntity().remove();
        if (e.getHitEntity() instanceof LivingEntity target) {
            target.damage(35, DamageSource.builder(DamageType.ARROW).build());
        } else if (e.getHitBlock() != null) {
            at.getWorld().createExplosion(at, 1f, true, true);
        }
    }

    private void strike(Location target) {
        double radius = getConfig().getDouble("radius");
        double height = getConfig().getDouble("height");
        double speed = getConfig().getDouble("speed");
        World world = target.getWorld();
        Location start = target.clone().add(0, height, 0);
        int rings = 10;
        int perRing = 20;

        for (int ring = 1; ring <= rings; ring++) {
            double dist = radius * ring / rings;
            for (int i = 0; i < perRing; i++) {
                double angle = Math.PI * 2 * i / perRing;
                Vector dir = new Vector(Math.cos(angle) * dist, -height, Math.sin(angle) * dist).normalize();
                world.spawn(start, SmallFireball.class, f -> {
                    f.setAcceleration(dir.clone().multiply(speed / 19));
                    f.setVelocity(dir.clone().multiply(speed));
                    f.setIsIncendiary(true);
                    f.addScoreboardTag("firestrike");
                });
            }
        }
        world.playSound(target, Sound.ITEM_FIRECHARGE_USE, 3f, 1f);
    }
}
