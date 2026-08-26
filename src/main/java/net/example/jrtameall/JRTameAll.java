package net.example.jrtameall;

import net.example.jrtameall.item.RidingStickItem;
import net.example.jrtameall.item.TamingStickItem;
import net.example.jrtameall.network.MountedAttackPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.item.CreativeModeTabs;
import net.vit.jurassicreborn.common.entities.EntityUtils.FoodType;

/**
 * JR Tame All - unlocks the imprinting (taming) system for ALL Jurassic Reborn
 * dinosaur species, adds peace rules between dinosaurs, a creative-mode
 * Taming Stick, and machine speed/luck boosts.
 */
@Mod("jr_tame_all")
public class JRTameAll {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.Items.createItems("jr_tame_all");

    /** Creative-only tool: right-click a wild dinosaur to force-tame it. */
    public static final DeferredItem<TamingStickItem> TAMING_STICK =
            ITEMS.registerItem("taming_stick", TamingStickItem::new);

    // --- Diet-specific riding sticks (1.3.1-beta): crafted from a vanilla
    // fishing rod plus the matching food; each works only on dinosaurs whose
    // diet accepts its food type (mixed diets accept every matching stick).

    public static final DeferredItem<RidingStickItem> POTATO_STICK =
            ITEMS.registerItem("potato_stick", p -> new RidingStickItem(p, FoodType.PLANT));
    public static final DeferredItem<RidingStickItem> WHEAT_STICK =
            ITEMS.registerItem("wheat_stick", p -> new RidingStickItem(p, FoodType.PLANT));
    public static final DeferredItem<RidingStickItem> APPLE_STICK =
            ITEMS.registerItem("apple_stick", p -> new RidingStickItem(p, FoodType.PLANT));
    public static final DeferredItem<RidingStickItem> SPIDER_EYE_STICK =
            ITEMS.registerItem("spider_eye_stick", p -> new RidingStickItem(p, FoodType.INSECT));
    public static final DeferredItem<RidingStickItem> BEEF_STICK =
            ITEMS.registerItem("beef_stick", p -> new RidingStickItem(p, FoodType.MEAT));
    public static final DeferredItem<RidingStickItem> MUTTON_STICK =
            ITEMS.registerItem("mutton_stick", p -> new RidingStickItem(p, FoodType.MEAT));
    public static final DeferredItem<RidingStickItem> PORK_STICK =
            ITEMS.registerItem("pork_stick", p -> new RidingStickItem(p, FoodType.MEAT));
    public static final DeferredItem<RidingStickItem> FISH_STICK =
            ITEMS.registerItem("fish_stick", p -> new RidingStickItem(p, FoodType.FISH, FoodType.FILTER));

    public JRTameAll(IEventBus modBus, ModContainer modContainer) {
        ITEMS.register(modBus);
        modBus.addListener(this::addCreative);
        modBus.addListener(JRTameAll::registerPayloadHandlers);
        // ver-1.4.0: config/jr_tame_all-common.toml (COMMON, so the file lives in
        // config/ and the integrated server shares the loaded value).
        modContainer.registerConfig(ModConfig.Type.COMMON, JRTameAllConfig.SPEC);
    }

    /** ver-1.4.0: client -> server mounted-attack request. */
    private static void registerPayloadHandlers(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(
                MountedAttackPayload.TYPE,
                MountedAttackPayload.STREAM_CODEC,
                MountedAttackPayload::handle);
    }

    /** Puts the taming stick and riding sticks in the vanilla Tools & Utilities creative tab. */
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(TAMING_STICK.get());
            event.accept(POTATO_STICK.get());
            event.accept(WHEAT_STICK.get());
            event.accept(APPLE_STICK.get());
            event.accept(SPIDER_EYE_STICK.get());
            event.accept(BEEF_STICK.get());
            event.accept(MUTTON_STICK.get());
            event.accept(PORK_STICK.get());
            event.accept(FISH_STICK.get());
        }
    }
}
