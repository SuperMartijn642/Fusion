package com.supermartijn642.fusion.mixin.fabric;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractBlockRenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainRenderContext;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Created 10/07/2026 by SuperMartijn642
 */
@Mixin(TerrainRenderContext.class)
public abstract class TerrainRenderContextMixin extends AbstractBlockRenderContext {

    @Unique
    private final Vector3f randomOffset = new Vector3f();

    private TerrainRenderContextMixin(){
    }

    @Shadow
    private void tessellateBlock(BlockState state, BlockPos pos, BakedModel model, PoseStack poseStack){
        throw new AssertionError();
    }

    @Inject(
        method = "tessellateBlock",
        at = @At("HEAD"),
        cancellable = true
    )
    private void tessellateSubModels(BlockState state, BlockPos pos, BakedModel model, PoseStack poseStack, CallbackInfo ci){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, this.blockInfo.blockView, pos, state);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.isEmpty())
                    continue;
                poseStack.pushPose();
                this.tessellateBlock(state, pos, subModel, poseStack);
                poseStack.popPose();
            }
        }finally{
            context.clear();
        }
        ci.cancel();
    }

    @ModifyExpressionValue(
        method = "tessellateBlock",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 modifyRandomOffset(Vec3 original, @Local BakedModel model, @Local(ordinal = 0, argsOnly = true) BlockPos pos){
        if(model instanceof BlockModelModifierSubModel subModel && !subModel.usesBlockOffset()){
            subModel.getOffset(original, pos, this.randomOffset);
            return new Vec3(this.randomOffset.x(), this.randomOffset.y(), this.randomOffset.z());
        }
        return original;
    }
}
