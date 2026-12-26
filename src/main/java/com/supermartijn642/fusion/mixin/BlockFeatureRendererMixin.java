package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * Created 14/07/2026 by SuperMartijn642
 */
@Mixin(BlockFeatureRenderer.class)
public class BlockFeatureRendererMixin {

    private BlockFeatureRendererMixin(){
    }

    @ModifyExpressionValue(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;"
        )
    )
    private BlockStateModel renderSubModels(BlockStateModel model, @Local SubmitNodeStorage.MovingBlockSubmit submit, @Local BlockRenderDispatcher blockRenderer, @Local MultiBufferSource.BufferSource buffers){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return model;
        MovingBlockRenderState blockRenderState = submit.movingBlockRenderState();
        BlockState blockState = blockRenderState.blockState;
        BlockPos pos = blockRenderState.blockPos;
        BlockAndTintGetter level = blockRenderState.level;
        // Create matrix stack and random source
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(submit.pose());
        RandomSource randomSource = new SingleThreadedRandomSource(0);
        long seed = blockState.getSeed(pos);
        // Submit models
        List<BlockModelPart> parts = new ArrayList<>();
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, level, pos, blockState);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                randomSource.setSeed(seed);
                subModel.collectParts(level, pos, blockState, randomSource, parts);
                if(parts.isEmpty())
                    continue;
                if(subModel.usesBlockOffset())
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
                else{
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    subModel.getOffset(Vec3.ZERO, pos, context.getRandomOffset());
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.set(context.getRandomOffset());
                }
                poseStack.pushPose();
                blockRenderer.getModelRenderer().tesselateBlock(blockRenderState, parts, blockState, pos, poseStack, r -> buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(r)), false, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
                parts.clear();
            }
        }finally{
            context.clear();
            BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
        }
        return blockRenderer.getBlockModel(Blocks.AIR.defaultBlockState());
    }
}
