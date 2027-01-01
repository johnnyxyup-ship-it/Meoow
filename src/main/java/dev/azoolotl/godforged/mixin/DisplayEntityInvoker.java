package dev.azoolotl.godforged.mixin;

import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.math.AffineTransformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the server drive display entities (transformation and interpolation) directly instead of through commands. */
@Mixin(DisplayEntity.class)
public interface DisplayEntityInvoker {
    @Invoker("setTransformation")
    void godforged$setTransformation(AffineTransformation transformation);

    @Invoker("setInterpolationDuration")
    void godforged$setInterpolationDuration(int ticks);

    @Invoker("setStartInterpolation")
    void godforged$setStartInterpolation(int ticks);
}
