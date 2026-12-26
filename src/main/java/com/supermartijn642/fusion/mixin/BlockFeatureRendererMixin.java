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
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.BlockFeatureRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelDataManager;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * Created 14/07/2026 by SuperMartijn642
 */
@Mixin(BlockFeatureRenderer.class)
public class BlockFeatureRendererMixin {

    @Unique
    private final Vector3f randomOffset = new Vector3f();

    private BlockFeatureRendererMixin(){
    }

    @ModifyExpressionValue(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;"
        )
    )
    private BlockStateModel tesselateSubModels(BlockStateModel model, @Local SubmitNodeStorage.MovingBlockSubmit submit, @Local BlockRenderDispatcher blockRenderer, @Local MultiBufferSource.BufferSource buffers){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return model;
        MovingBlockRenderState blockRenderState = submit.movingBlockRenderState();
        BlockState blockState = blockRenderState.blockState;
        BlockPos pos = blockRenderState.blockPos;
        BlockAndTintGetter level = blockRenderState.level;
        ModelDataManager modelDataManager = level.getModelDataManager();
        ModelData entityData = modelDataManager == null ? ModelData.EMPTY : modelDataManager.getAtOrEmpty(pos);
        // Create matrix stack and random source
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(submit.pose());
        RandomSource randomSource = new SingleThreadedRandomSource(0);
        long seed = blockState.getSeed(pos);
        // Submit models
        List<BlockModelPart> parts = new ArrayList<>();
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, level, pos, blockState, entityData);
            ModelData modelData = context.getModelData(modifierModel);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                parts.clear();
                randomSource.setSeed(seed);
                subModel.collectParts(randomSource, parts, modelData, null);
                if(parts.isEmpty())
                    continue;
                if(!subModel.usesBlockOffset()){
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    subModel.getOffset(Vec3.ZERO, pos, this.randomOffset);
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.set(this.randomOffset);
                }
                randomSource.setSeed(seed);
                ChunkSectionLayer renderType = subModel.getRenderTypes(blockState, randomSource, modelData).contains(ChunkSectionLayer.TRANSLUCENT) ?
                    ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.CUTOUT;
                poseStack.pushPose();
                blockRenderer.getModelRenderer().tesselateBlock(blockRenderState, parts, blockState, pos, poseStack, buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(renderType)), false, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
                BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
            }
        }finally{
            context.clear();
            BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
        }
        return blockRenderer.getBlockModel(Blocks.AIR.defaultBlockState());
    }
}
