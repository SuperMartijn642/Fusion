package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Map;

/**
 * Created 14/07/2026 by SuperMartijn642
 */
@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {

    @Final
    @Shadow
    private BlockRenderDispatcher blockRenderer;

    @Shadow
    private BufferBuilder getOrBeginLayer(Map<ChunkSectionLayer,BufferBuilder> bufferStore, SectionBufferBuilderPack bufferCreator, ChunkSectionLayer renderType){
        throw new AssertionError();
    }

    @ModifyExpressionValue(
        method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;"
        )
    )
    private BlockStateModel tesselateSubModels(BlockStateModel model,
                                               @Local BlockState blockState, @Local(ordinal = 2) BlockPos pos, @Local RenderSectionRegion renderRegion, @Local PoseStack poseStack, @Local List<BlockModelPart> parts, @Local RandomSource randomSource, @Local(ordinal = 0) Map<BlockPos,ModelData> modelDataMap, @Local(ordinal = 1) Map<ChunkSectionLayer,BufferBuilder> bufferStore, @Local SectionBufferBuilderPack bufferCreator){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return model;
        // If all models use the block's own offset, the modifier model can be rendered as is
        BlockModelModifierSubModel[] subModels = modifierModel.getSubModels();
        if(subModels.length == 1 && subModels[0].usesBlockOffset())
            return model;
        poseStack.pushPose();
        poseStack.translate(SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()));
        ModelData entityData = modelDataMap.get(pos);
        long seed = blockState.getSeed(pos);
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, renderRegion, pos, blockState, entityData);
            ModelData modelData = context.getModelData(modifierModel);
            for(BlockModelModifierSubModel subModel : subModels){
                if(!subModel.usesBlockOffset()){
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    Vector3f offset = context.getRandomOffset();
                    subModel.getOffset(Vec3.ZERO, pos, offset);
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.set(offset);
                }
                poseStack.pushPose();
                randomSource.setSeed(seed);
                for(ChunkSectionLayer renderType : subModel.getRenderTypes(blockState, randomSource, modelData)){
                    BufferBuilder buffer = this.getOrBeginLayer(bufferStore, bufferCreator, renderType);
                    randomSource.setSeed(seed);
                    subModel.collectParts(randomSource, parts, modelData, renderType);
                    this.blockRenderer.renderBatched(blockState, pos, renderRegion, poseStack, buffer, true, parts);
                    parts.clear();
                }
                poseStack.popPose();
                BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
            }
        }finally{
            context.clear();
            BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
            parts.clear();
            poseStack.popPose();
        }
        return this.blockRenderer.getBlockModel(Blocks.AIR.defaultBlockState());
    }
}
