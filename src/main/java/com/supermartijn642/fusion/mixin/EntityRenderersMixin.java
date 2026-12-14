package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.supermartijn642.fusion.entity.EntityModelModifierManager;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Created 23/09/2024 by SuperMartijn642
 */
@Mixin(EntityRenderers.class)
public class EntityRenderersMixin {

    @WrapOperation(
        method = "createEntityRenderers",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRendererProvider;create(Lnet/minecraft/client/renderer/entity/EntityRendererProvider$Context;)Lnet/minecraft/client/renderer/entity/EntityRenderer;"
        )
    )
    private static EntityRenderer<?,?> interceptRendererCreation(EntityRendererProvider<?> provider, EntityRendererProvider.Context context, Operation<EntityRenderer<?,?>> original, @Local Holder.Reference<EntityType<?>> type){
        return EntityModelModifierManager.handleRendererCreation(type.value(), provider, context);
    }
}
