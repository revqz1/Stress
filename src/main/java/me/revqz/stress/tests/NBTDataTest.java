package me.revqz.stress.tests;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.block.ShulkerBox;

import net.kyori.adventure.text.Component;
import me.revqz.stress.Stress;
import me.revqz.stress.test.Test;

public class NBTDataTest implements Test {

    private static final Random RNG = new Random();

    private int pages;
    private int charsPerPage;
    private int nestingDepth;
    private int itemsPerTick;

    // marks items handed out by this test, so cleanup leaves players' own items alone
    private final NamespacedKey testItemKey = new NamespacedKey(Stress.get(), "nbt-data-item");

    private BukkitTask task;
    private final List<UUID> trackedPlayers = new ArrayList<>();

    @Override
    public void setup() {
        pages = Stress.get().getConfig().getInt("tests.nbt-data.pages", 100);
        charsPerPage = Stress.get().getConfig().getInt("tests.nbt-data.chars-per-page", 256);
        nestingDepth = Stress.get().getConfig().getInt("tests.nbt-data.nesting-depth", 5);
        itemsPerTick = Stress.get().getConfig().getInt("tests.nbt-data.items-per-tick", 3);
    }

    @Override
    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(Stress.get(), () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!trackedPlayers.contains(player.getUniqueId()))
                    trackedPlayers.add(player.getUniqueId());

                for (int i = 0; i < itemsPerTick; i++) {
                    ItemStack item = RNG.nextBoolean()
                            ? buildMassiveBook()
                            : buildNestedShulker(nestingDepth);

                    markTestItem(item);

                    if (player.getInventory().firstEmpty() != -1)
                        player.getInventory().addItem(item);
                }
            }
        }, 0L, 20L);
    }

    @Override
    public void stop() {
        if (task != null)
            task.cancel();

        // stop() always runs on the main thread, and tasks can't be scheduled while the plugin is disabling
        for (UUID id : trackedPlayers) {
            Player player = Bukkit.getPlayer(id);
            if (player == null)
                continue;

            removeTrackedItems(player.getInventory());
            player.updateInventory();
        }
        trackedPlayers.clear();
    }

    @Override
    public String getName() {
        return "nbt-data";
    }

    private ItemStack buildMassiveBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();

        meta.setTitle("NBT Stress");
        meta.setAuthor("NBT Stress Author");

        for (int i = 0; i < pages; i++) {
            StringBuilder sb = new StringBuilder(charsPerPage);
            for (int c = 0; c < charsPerPage; c++) {
                sb.append((char) (0x4E00 + RNG.nextInt(0x9FFF - 0x4E00)));
            }
            meta.addPages(Component.text(sb.toString()));
        }

        book.setItemMeta(meta);
        return book;
    }

    private ItemStack buildNestedShulker(int depth) {
        if (depth <= 0) {
            return new ItemStack(Material.DIAMOND, 64);
        }

        ItemStack shulker = new ItemStack(Material.SHULKER_BOX);
        BlockStateMeta meta = (BlockStateMeta) shulker.getItemMeta();
        ShulkerBox box = (ShulkerBox) meta.getBlockState();

        box.getInventory().setItem(0, buildNestedShulker(depth - 1));
        box.getInventory().setItem(13, buildMassiveBook());

        meta.setBlockState(box);
        meta.displayName(Component.text("Depth-" + depth));
        shulker.setItemMeta(meta);

        return shulker;
    }

    private void removeTrackedItems(Inventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null)
                continue;

            if (isTrackedItem(item))
                inv.setItem(i, null);
        }
    }

    private void markTestItem(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(testItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }

    private boolean isTrackedItem(ItemStack item) {
        return item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(testItemKey, PersistentDataType.BYTE);
    }
}
