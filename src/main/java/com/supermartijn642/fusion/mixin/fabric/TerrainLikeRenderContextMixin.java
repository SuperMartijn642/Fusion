package com.supermartijn642.fusion.mixin.fabric;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.fabricmc.fabric.api.renderer.v1.render.BlockVertexConsumerProvider;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainLikeRenderContext;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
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
@Mixin(TerrainLikeRenderContext.class)
public class TerrainLikeRenderContextMixin {

    @Unique
    private final Vector3f randomOffset = new Vector3f();

    private TerrainLikeRenderContextMixin() {
    }

    @Shadow
    private void bufferModel(BlockAndTintGetter level, BlockStateModel model, BlockState state, BlockPos pos, PoseStack poseStack, BlockVertexConsumerProvider buffers, boolean cull, long seed, int overlay){
        throw new AssertionError();
    }

    @Inject(
        method = "bufferModel",
        at = @At("HEAD"),
        cancellable = true
    )
    private void tessellateSubModels(BlockAndTintGetter level, BlockStateModel model, BlockState state, BlockPos pos, PoseStack poseStack, BlockVertexConsumerProvider buffers, boolean cull, long seed, int overlay, CallbackInfo ci){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        // If all models use the block's own offset, the modifier model can be rendered as is
        BlockModelModifierSubModel[] subModels = modifierModel.getSubModels();
        if(subModels.length == 1 && subModels[0].usesBlockOffset())
            return;
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, level, pos, state);
            for(BlockModelModifierSubModel subModel : subModels){
                poseStack.pushPose();
                this.bufferModel(level, subModel, state, pos, poseStack, buffers, cull, seed, overlay);
                poseStack.popPose();
            }
        }finally{
            context.clear();
        }
        ci.cancel();
    }

    @ModifyExpressionValue(
        method = "bufferModel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 modifyRandomOffset(Vec3 original, @Local BlockStateModel model, @Local(argsOnly = true) BlockPos pos){
        if(model instanceof BlockModelModifierSubModel subModel && !subModel.usesBlockOffset()){
            subModel.getOffset(original, pos, this.randomOffset);
            return new Vec3(this.randomOffset.x(), this.randomOffset.y(), this.randomOffset.z());
        }
        return original;
    }
}
