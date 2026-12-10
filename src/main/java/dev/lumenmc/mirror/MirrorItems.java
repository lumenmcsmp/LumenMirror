package dev.lumenmc.mirror;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.enchantment.Repairable;

import java.util.List;
import java.util.Optional;

/**
 * The two items of the mod. Neither is registered: they are vanilla items (a compass and an echo shard) carrying data components, so a
 * client without the mod joins normally and just sees a renamed compass / echo shard. The mod's resource pack gives them their own look
 * for the players who do have it (through {@code minecraft:custom_model_data}).
 *
 * <p>An item is "ours" when its {@code minecraft:custom_data} holds {@code {lumenmirror:"magic_mirror"}} (or {@code "place_marker"}).
 * The recipe in the data pack builds the same stack; the server test checks both are identical.
 */
public final class MirrorItems {
    /** What the anvil accepts to repair a broken mirror. Edit with a datapack: data/lumenmirror/tags/item/repair_materials.json. */
    public static final TagKey<Item> REPAIR_MATERIALS = TagKey.create(Registries.ITEM, LumenMirror.id("repair_materials"));
    /** Same as an iron pickaxe. (0.5.x mirrors had 64: they are raised to this the first time they are seen.) */
    public static final int DURABILITY = 250;
    public static final int OLD_DURABILITY = 64;
    /** Enchantability of the mirror (an iron pickaxe has 14), so Unbreaking and Mending can go on it. */
    public static final int ENCHANTABILITY = 14;

    public static final String MIRROR_ID = "magic_mirror";
    public static final String MARKER_ID = "place_marker";
    /** custom_data key. */
    public static final String KEY = "lumenmirror";

    public static final Item MIRROR_BASE = Items.COMPASS;
    public static final Item MARKER_BASE = Items.ECHO_SHARD;

    /** English text used by clients that do not have the mod (and so no translation for our keys). Must match en_us.json. */
    public static final String MIRROR_NAME = "Magic Mirror";
    public static final String MARKER_NAME = "Place Marker";
    public static final String MIRROR_LORE = "Right-click to travel";
    public static final String MARKER_LORE = "Place it to save that spot as a place in the panel";

    /** Its own item cooldown group, so the cooldown bar never touches ordinary compasses. */
    public static final Identifier COOLDOWN_GROUP = LumenMirror.id(MIRROR_ID);
    /** The component only carries the group (its seconds are never used: the server starts the cooldown itself). */
    private static final UseCooldown USE_COOLDOWN = new UseCooldown(1.0F, Optional.of(COOLDOWN_GROUP));

    private MirrorItems() {}

    /** Mirrors made before 0.5.0 lack the cooldown group; before 0.6.0 they had 64 durability and no enchantability. Damage already taken is kept. */
    public static void addCooldownGroup(ItemStack stack) {
        if (!isMirror(stack)) return;
        if (!stack.has(DataComponents.USE_COOLDOWN)) stack.set(DataComponents.USE_COOLDOWN, USE_COOLDOWN);
        Integer max = stack.get(DataComponents.MAX_DAMAGE);
        if (max != null && max == OLD_DURABILITY) stack.set(DataComponents.MAX_DAMAGE, DURABILITY);
        if (!stack.has(DataComponents.ENCHANTABLE)) stack.set(DataComponents.ENCHANTABLE, new Enchantable(ENCHANTABILITY));
    }

    private static CompoundTag tag(String kind) {
        CompoundTag t = new CompoundTag();
        t.putString(KEY, kind);
        return t;
    }

    private static Component name(String key, String fallback) {
        return Component.translatableWithFallback(key, fallback);
    }

    private static ItemLore lore(String key, String fallback) {
        return new ItemLore(List.of(Component.translatableWithFallback(key, fallback)
                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))));
    }

    /** A new, undamaged Magic Mirror. */
    public static ItemStack createMirror() {
        ItemStack s = new ItemStack(MIRROR_BASE);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag(MIRROR_ID)));
        s.set(DataComponents.ITEM_NAME, name("item.lumenmirror.magic_mirror", MIRROR_NAME));
        s.set(DataComponents.LORE, lore("lumenmirror.tooltip.use", MIRROR_LORE));
        s.set(DataComponents.MAX_STACK_SIZE, 1);
        s.set(DataComponents.MAX_DAMAGE, DURABILITY);
        s.set(DataComponents.DAMAGE, 0);
        s.set(DataComponents.ENCHANTABLE, new Enchantable(ENCHANTABILITY));
        s.set(DataComponents.RARITY, Rarity.RARE);
        s.set(DataComponents.REPAIRABLE, new Repairable(BuiltInRegistries.ITEM.getOrThrow(REPAIR_MATERIALS)));
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of("lumenmirror:" + MIRROR_ID), List.of()));
        s.set(DataComponents.USE_COOLDOWN, USE_COOLDOWN);
        return s;
    }

    /** A Place Marker stack. */
    public static ItemStack createMarker(int count) {
        ItemStack s = new ItemStack(MARKER_BASE, count);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag(MARKER_ID)));
        s.set(DataComponents.ITEM_NAME, name("item.lumenmirror.place_marker", MARKER_NAME));
        s.set(DataComponents.LORE, lore("lumenmirror.tooltip.marker", MARKER_LORE));
        s.set(DataComponents.MAX_STACK_SIZE, 16);
        s.set(DataComponents.RARITY, Rarity.EPIC);
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of("lumenmirror:" + MARKER_ID), List.of()));
        return s;
    }

    private static boolean is(ItemStack stack, Item base, String kind) {
        if (stack.isEmpty() || !stack.is(base)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.matchedBy(tag(kind));
    }

    public static boolean isMirror(ItemStack stack) {
        return is(stack, MIRROR_BASE, MIRROR_ID);
    }

    public static boolean isMarker(ItemStack stack) {
        return is(stack, MARKER_BASE, MARKER_ID);
    }
}
