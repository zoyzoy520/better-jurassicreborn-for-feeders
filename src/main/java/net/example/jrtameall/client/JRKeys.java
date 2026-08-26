package net.example.jrtameall.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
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
 * ATTACK (ver-1.4.0): middle mouse = mounted attack while riding a dinosaur.
 * NOTE: creative pick-block also fires on middle mouse (vanilla
 * keyPickItem.consumeClick() is an independent path); while riding the two
 * overlap - accepted, the attack still triggers.
 *
 * Plain class, NOT registered in jr_tame_all.mixins.json. Mixins must only
 * reference DESCEND/ATTACK behind an isClientSide short-circuit (the
 * established LocalPlayer guard pattern) so a dedicated server never loads
 * this class.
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

    public static final KeyMapping ATTACK = new KeyMapping(
            "key.jr_tame_all.attack",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE,
            "key.categories.jr_tame_all");

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(DESCEND);
        event.register(ATTACK);
    }
}
