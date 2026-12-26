package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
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
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Function;

/**
 * Created 14/07/2026 by SuperMartijn642
 */
@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {

    @Final
    @Shadow
    private BlockRenderDispatcher blockRenderer;

    @ModifyExpressionValue(
        method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/block/model/BlockStateModel;"
        )
    )
    private BlockStateModel renderSubModels(BlockStateModel model,
                                            @Local BlockState blockState, @Local(ordinal = 2) BlockPos pos, @Local RenderSectionRegion renderRegion, @Local PoseStack poseStack, @Local Function<ChunkSectionLayer,VertexConsumer> buffers, @Local(ordinal = 1) List<BlockModelPart> parts, @Local RandomSource randomSource){
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return model;
        // If all models use the block's own offset, the modifier model can be rendered as is
        BlockModelModifierSubModel[] subModels = modifierModel.getSubModels();
        if(subModels.length == 1 && subModels[0].usesBlockOffset())
            return model;
        poseStack.pushPose();
        poseStack.translate(SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()));
        long seed = blockState.getSeed(pos);
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, renderRegion, pos, blockState);
            for(BlockModelModifierSubModel subModel : subModels){
                if(subModel.usesBlockOffset())
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.remove();
                else{
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    subModel.getOffset(Vec3.ZERO, pos, context.getRandomOffset());
                    BlockModelModifierBakedModel.RANDOM_OFFSET_OVERWRITE.set(context.getRandomOffset());
                }
                poseStack.pushPose();
                randomSource.setSeed(seed);
                subModel.collectParts(renderRegion, pos, blockState, randomSource, parts);
                this.blockRenderer.renderBatched(blockState, pos, renderRegion, poseStack, buffers, true, parts);
                poseStack.popPose();
                parts.clear();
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
