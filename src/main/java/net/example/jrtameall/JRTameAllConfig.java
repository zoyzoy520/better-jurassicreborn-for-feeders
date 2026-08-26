package net.example.jrtameall;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common settings, file: config/jr_tame_all-common.toml (loaded on both sides,
 * lives next to the other mod configs in config/).
 *
 * ver-1.4.0: the 1.2.0 frozen-metabolism feature (tamed dinosaurs never get
 * hungry or thirsty) gains a toggle. COMMON is chosen over SERVER on purpose
 * - a SERVER config would sit in the world's serverconfig/ folder in
 * singleplayer instead of config/, and in a dev/SSP process the integrated
 * server reads the same value this process loaded anyway.
 */
public final class JRTameAllConfig {

    public static final ModConfigSpec SPEC;

    /**
     * Frozen metabolism for tamed dinosaurs. Default true = the 1.2.0
     * behavior (energy/water pinned to max, drain skipped). False = original
     * Jurassic Reborn metabolism: tamed dinosaurs get hungry and thirsty
     * again. Read once per tick in TamedMetabolismMixin, so a manual edit
     * applies after the next /reload or world restart.
     */
    public static final ModConfigSpec.BooleanValue TAMED_METABOLISM_FROZEN;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        TAMED_METABOLISM_FROZEN = builder
                .comment("Frozen metabolism for tamed dinosaurs (ver-1.2.0 feature).",
                        "true  (default): tamed dinosaurs never get hungry or thirsty, energy/water are held at max.",
                        "false: tamed dinosaurs use the original Jurassic Reborn metabolism and can get hungry/thirsty again.")
                .define("frozenMetabolism", true);
        SPEC = builder.build();
    }

    private JRTameAllConfig() {
    }
}
