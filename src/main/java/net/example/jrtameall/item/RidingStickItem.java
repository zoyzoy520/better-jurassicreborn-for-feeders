package net.example.jrtameall.item;

import java.util.Arrays;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.Dinosaurs.Dinosaur;
import net.vit.jurassicreborn.common.entities.EntityUtils.Diet;
import net.vit.jurassicreborn.common.entities.EntityUtils.FoodType;

/**
 * Diet-specific riding stick: mounts/steers a dinosaur only when the dinosaur's
 * diet accepts one of this stick's food types. Crafted from a vanilla fishing
 * rod plus the matching food (shapeless).
 *
 * The vanilla carrot on a stick is handled by {@link #isRidingStickFor} as a
 * diet check for PLANT food (it no longer works on carnivores).
 */
public class RidingStickItem extends Item {

    private final FoodType[] foodTypes;

    public RidingStickItem(Properties properties, FoodType... foodTypes) {
        super(properties.stacksTo(1));
        this.foodTypes = foodTypes;
    }

    /**
     * Returns true when {@code stack} is a riding tool accepted by {@code dino}'s
     * diet: the vanilla carrot on a stick counts as PLANT food, custom sticks
     * match their registered food types. Mixed diets (PCARNIVORE etc.) accept
     * every matching stick via {@link Diet#canEat(DinosaurEntity, FoodType)}.
     */
    public static boolean isRidingStickFor(ItemStack stack, DinosaurEntity dino) {
        Diet diet = dietOf(dino);
        if (diet == null) {
            return false;
        }
        if (stack.is(Items.CARROT_ON_A_STICK)) {
            return diet.canEat(dino, FoodType.PLANT);
        }
        if (stack.getItem() instanceof RidingStickItem stick) {
            return Arrays.stream(stick.foodTypes).anyMatch(t -> diet.canEat(dino, t));
        }
        return false;
    }

    /** Defensive: some species resolve to the {@code EmptyDinosaur} config object. */
    private static Diet dietOf(DinosaurEntity dino) {
        Dinosaur config = dino.getDinosaur();
        return config == null ? null : config.getDiet();
    }
}
