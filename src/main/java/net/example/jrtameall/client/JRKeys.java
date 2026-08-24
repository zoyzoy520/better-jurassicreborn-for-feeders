package net.example.jrtameall.client;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Client key bindings for riding controls (ver-1.3.2-beta).
 *
 * DESCEND: left ctrl = descend/dive for aquatic and flight riding, replacing
 * the old pitch-based dive/climb. NOTE: vanilla's sprint key ALSO defaults to
 * left ctrl (GLFW 341), so with default controls holding ctrl+W while riding
 * sprints and dives at the same time (reads as a dive boost); rebinding either
 * key separates them.
 *
 * Plain class, NOT registered in jr_tame_all.mixins.json. Mixins must only
 * reference DESCEND behind an isClientSide short-circuit (the established
 * LocalPlayer guard pattern) so a dedicated server never loads this class.
 * (bus = Bus.MOD is required - RegisterKeyMappingsEvent is an IModBusEvent,
 * and the default bus is GAME. The attribute is deprecation-warned in
 * 21.1.2xx but still the correct functional usage here.)
 */
@EventBusSubscriber(modid = "jr_tame_all", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class JRKeys {

    public static final KeyMapping DESCEND = new KeyMapping(
            "key.jr_tame_all.descend",
            GLFW.GLFW_KEY_LEFT_CONTROL,
            "key.categories.jr_tame_all");

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(DESCEND);
    }
}
