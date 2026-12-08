package dev.lumenmc.mirror;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public final class ModItems {
    /** What the anvil accepts to repair a broken mirror. Edit with a datapack: data/lumenmirror/tags/item/repair_materials.json. */
    public static final TagKey<Item> REPAIR_MATERIALS = TagKey.create(Registries.ITEM, LumenMirror.id("repair_materials"));
    public static final int DURABILITY = 64;

    private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, LumenMirror.id("magic_mirror"));
    public static final Item MAGIC_MIRROR = Registry.register(BuiltInRegistries.ITEM, KEY,
            new MirrorItem(new Item.Properties().setId(KEY).durability(DURABILITY).rarity(Rarity.RARE).repairable(REPAIR_MATERIALS)));

    private static final ResourceKey<Item> MARKER_KEY = ResourceKey.create(Registries.ITEM, LumenMirror.id("place_marker"));
    /** Places a vanilla lodestone and saves a place (operators only). Not a block item: no custom block exists. */
    public static final Item PLACE_MARKER = Registry.register(BuiltInRegistries.ITEM, MARKER_KEY,
            new PlaceMarkerItem(new Item.Properties().setId(MARKER_KEY).rarity(Rarity.EPIC).stacksTo(16)));

    private ModItems() {}

    public static Identifier id() {
        return KEY.identifier();
    }

    public static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
            e.accept(MAGIC_MIRROR);
            e.accept(PLACE_MARKER);
        });
    }
}
