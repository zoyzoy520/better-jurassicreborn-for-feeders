package net.example.jrtameall.client;

import net.example.jrtameall.MountedAttackAccess;
import net.example.jrtameall.RidingStaminaAccess;
import net.example.jrtameall.network.MountedAttackPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;

/**
 * ver-1.4.0: middle-mouse mounted attack input + cooldown HUD bar + riding
 * sprint stamina bar.
 *
 * Input (ClientTickEvent.Post): while riding a DinosaurEntity, each middle
 * click sends MountedAttackPayload carrying the rider's view vector (the
 * crosshair direction) and starts the cooldown predictively on the
 * client-side mount (same guards as the server). The server is
 * authoritative for the cone damage/animation. The client dino's aiStep
 * decrements the same @Unique cooldown fields, so the HUD reads them
 * directly; no server->client sync packet is needed.
 *
 * Same tick: the ride stamina (RidingStaminaAccess @Unique fields on the
 * dino) is simulated client-side - sprint drains 1/tick (160 = 8 s to
 * empty), walking refills at the same rate; the last point of a sprint is
 * FORCED OFF (LocalPlayer.setSprinting(false), the "exhausted = forced
 * walk" rule) and the dino's canSprint() only allows sprinting again once
 * the bar is full again.
 *
 * HUD (RenderGuiEvent.Post): two 80x5 bars, left-aligned with the vanilla
 * jump-bar left edge (guiWidth/2 - 91) so they sit above it, "left side":
 *  - stamina bar at guiHeight()-50, ALWAYS visible while mounted, yellow
 *    gradient with the lightning icon (community/approved artwork)
 *  - cooldown bar 16px above it, only while cooling, one of three colour
 *    tiers by remaining fraction (green > 50%, yellow > 25%, red below),
 *    skull icon at its left
 * Both bars shade light -> dark towards the draining edge, dark translucent
 * backing, opaque border - same style as the user-approved mockup.
 */
@EventBusSubscriber(modid = "jr_tame_all", value = Dist.CLIENT)
public class MountAttackHud {

    private static final ResourceLocation ATTACK_ICON =
            ResourceLocation.fromNamespaceAndPath("jr_tame_all", "textures/hud/attack_icon.png");
    private static final ResourceLocation STAMINA_ICON =
            ResourceLocation.fromNamespaceAndPath("jr_tame_all", "textures/hud/stamina_icon.png");

    // bars are 80 wide (shortened from the old 110), left-aligned to the
    // vanilla jump-bar left edge (guiWidth/2 - 91), stacked 16px apart
    private static final int BAR_WIDTH = 80;
    private static final int BAR_HEIGHT = 5;
    private static final int BAR_X0_CENTER_OFFSET = 91;
    private static final int STAMINA_Y_OFFSET = 50;
    private static final int BAR_STACK_GAP = 16;
    private static final int ICON_WIDTH = 18;
    private static final int ICON_HEIGHT = 16;
    private static final int ICON_GAP = 6;

    // tier colours (light -> dark); stamina bar always uses the yellow pair
    private static final int[] GREEN_LIGHT = {170, 255, 170}, GREEN_DARK = {0, 180, 0};
    private static final int[] YELLOW_LIGHT = {255, 255, 170}, YELLOW_DARK = {200, 200, 0};
    private static final int[] RED_LIGHT = {255, 170, 170}, RED_DARK = {200, 0, 0};

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player instanceof LocalPlayer lp && lp.getVehicle() instanceof DinosaurEntity dino) {
            // --- mounted attack input (middle mouse) ---
            while (JRKeys.ATTACK.consumeClick()) {
                MountedAttackAccess acc = (MountedAttackAccess) dino;
                // predictive cooldown start, same guards as the server side
                if (acc.jr_tame_all$getMountedAttackCooldown() <= 0
                        && !dino.isSleeping()
                        && dino.getOrder() != DinosaurEntity.Order.SIT
                        && !dino.isCarcass()) {
                    acc.jr_tame_all$startMountedAttackCooldown();
                }
                // the crosshair is client-only state, so the look direction is shipped
                PacketDistributor.sendToServer(new MountedAttackPayload(lp.getViewVector(1.0F)));
            }
            // --- riding sprint stamina (client-side simulation) ---
            RidingStaminaAccess rst = (RidingStaminaAccess) dino;
            int stamina = rst.jr_tame_all$getRidingStamina();
            if (lp.isSprinting()) {
                if (stamina > 0) {
                    rst.jr_tame_all$setRidingStamina(stamina - 1);
                    if (stamina - 1 <= 0) {
                        // exhausted: force the walk state (canSprint now blocks
                        // re-starting until the bar is full again)
                        lp.setSprinting(false);
                    }
                }
            } else if (stamina < rst.jr_tame_all$getRidingStaminaMax()) {
                rst.jr_tame_all$setRidingStamina(stamina + 1);
            }
        }
    }

    /** Shared bar look: dark backing, light->dark graded fill, opaque border. */
    private static void jr_tame_all$drawBar(GuiGraphics g, int x0, int y, int width,
                                            float fraction, int[] light, int[] dark) {
        g.fill(x0, y, x0 + width, y + BAR_HEIGHT, 0x800C0C0E);
        int inner = width - 2;
        int w = Math.round(inner * fraction);
        for (int i = 0; i < w; i++) {
            float t = w > 1 ? (float) i / (w - 1) : 0.0F;
            int r = Math.round(light[0] + (dark[0] - light[0]) * t);
            int gg = Math.round(light[1] + (dark[1] - light[1]) * t);
            int b = Math.round(light[2] + (dark[2] - light[2]) * t);
            g.fill(x0 + 1 + i, y + 1, x0 + 2 + i, y + BAR_HEIGHT - 1, 0xFF000000 | (r << 16) | (gg << 8) | b);
        }
        g.fill(x0, y, x0 + width, y + 1, 0xFF000000);
        g.fill(x0, y + BAR_HEIGHT - 1, x0 + width, y + BAR_HEIGHT, 0xFF000000);
        g.fill(x0, y, x0 + 1, y + BAR_HEIGHT, 0xFF000000);
        g.fill(x0 + width - 1, y, x0 + width, y + BAR_HEIGHT, 0xFF000000);
    }

    /**
     * 9-arg blit with the REAL texture size - the 7-arg variant assumes a
     * 256x256 texture and slices only the top-left 1/14th (which rendered
     * the icon's corner as a black blob / nothing after transparency).
     */
    private static void jr_tame_all$drawIcon(GuiGraphics g, ResourceLocation icon,
                                             int x0, int y) {
        g.blit(icon, x0, y, 0.0F, 0.0F, ICON_WIDTH, ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.player instanceof LocalPlayer lp) || !(lp.getVehicle() instanceof DinosaurEntity dino)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int barX0 = g.guiWidth() / 2 - BAR_X0_CENTER_OFFSET;
        int staminaY = g.guiHeight() - STAMINA_Y_OFFSET;

        // --- stamina bar: always visible while mounted (yellow gradient) ---
        RidingStaminaAccess rst = (RidingStaminaAccess) dino;
        int stamina = rst.jr_tame_all$getRidingStamina();
        int staminaMax = rst.jr_tame_all$getRidingStaminaMax();
        jr_tame_all$drawBar(g, barX0, staminaY, BAR_WIDTH,
                staminaMax > 0 ? (float) stamina / staminaMax : 0.0F, YELLOW_LIGHT, YELLOW_DARK);
        jr_tame_all$drawIcon(g, STAMINA_ICON, barX0 - ICON_GAP - ICON_WIDTH,
                staminaY - (ICON_HEIGHT - BAR_HEIGHT) / 2);

        // --- cooldown bar: 16px above the stamina bar, only while cooling ---
        MountedAttackAccess acc = (MountedAttackAccess) dino;
        int remaining = acc.jr_tame_all$getMountedAttackCooldown();
        if (remaining > 0) {
            int total = acc.jr_tame_all$getMountedAttackCooldownTotal();
            float fraction = total > 0 ? (float) remaining / total : 0.0F;
            int cdY = staminaY - BAR_STACK_GAP;

            int[] light, dark;
            if (fraction > 0.5F) {
                light = GREEN_LIGHT; dark = GREEN_DARK;
            } else if (fraction > 0.25F) {
                light = YELLOW_LIGHT; dark = YELLOW_DARK;
            } else {
                light = RED_LIGHT; dark = RED_DARK;
            }
            jr_tame_all$drawBar(g, barX0, cdY, BAR_WIDTH, fraction, light, dark);
            jr_tame_all$drawIcon(g, ATTACK_ICON, barX0 - ICON_GAP - ICON_WIDTH,
                    cdY - (ICON_HEIGHT - BAR_HEIGHT) / 2);
        }
    }
}
