package com.supermartijn642.fusion.mixin.forge;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.extensions.BlockInfoExtension;
import com.supermartijn642.fusion.extensions.VertexLighterFlatExtension;
import com.supermartijn642.fusion.model.BlockRenderContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.model.pipeline.ForgeBlockModelRenderer;
import net.minecraftforge.client.model.pipeline.VertexLighterFlat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.vecmath.Vector3f;

/**
 * Created 26/05/2023 by SuperMartijn642
 */
@Mixin(value = ForgeBlockModelRenderer.class, priority = 900)
public class ForgeBlockModelRendererMixin {

    @Inject(
        method = "render",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private static void renderSubModels(VertexLighterFlat lighter, IBlockAccess level, IBakedModel model, IBlockState state, BlockPos pos, BufferBuilder buffer, boolean cull, long seed, CallbackInfoReturnable<Boolean> ci){
        if(!(model instanceof BlockModelModifierBakedModel))
            return;
        BlockModelModifierBakedModel modifierModel = (BlockModelModifierBakedModel)model;
        BlockInfoExtension blockInfo = (BlockInfoExtension)((VertexLighterFlatExtension)lighter).fusionGetBlockInfo();
        boolean rendered = false;
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, level, pos, state);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(!subModel.hasModel())
                    continue;
                Vector3f offset = null;
                if(!subModel.usesBlockOffset()){
                    // The block's own offset is only used when matching the block, so there's no need to calculate it
                    offset = context.getRandomOffset();
                    subModel.getOffset(Vec3d.ZERO, pos, offset);
                }
                blockInfo.setFusionOffsetOverwrite(offset);
                if(ForgeBlockModelRenderer.render(lighter, level, subModel, state, pos, buffer, cull, seed))
                    rendered = true;
            }
        }finally{
            context.clear();
            blockInfo.setFusionOffsetOverwrite(null);
        }
        ci.setReturnValue(rendered);
    }

    @Inject(
        method = "render(Lnet/minecraftforge/client/model/pipeline/VertexLighterFlat;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/block/model/IBakedModel;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/client/renderer/BufferBuilder;ZJ)Z",
        at = @At("HEAD"),
        remap = false
    )
    private static void renderHead(VertexLighterFlat lighter, IBlockAccess level, IBakedModel model, IBlockState state, BlockPos pos, BufferBuilder buffer, boolean checkSides, long random, CallbackInfoReturnable<Boolean> ci){
        FusionClient.BLOCK_RENDER_CONTEXT.set(new BlockRenderContext(level, pos, state));
    }

    @Inject(
        method = "render(Lnet/minecraftforge/client/model/pipeline/VertexLighterFlat;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/block/model/IBakedModel;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/client/renderer/BufferBuilder;ZJ)Z",
        at = @At("RETURN"),
        remap = false
    )
    private static void renderTail(VertexLighterFlat lighter, IBlockAccess level, IBakedModel model, IBlockState state, BlockPos pos, BufferBuilder buffer, boolean checkSides, long random, CallbackInfoReturnable<Boolean> ci){
        FusionClient.BLOCK_RENDER_CONTEXT.remove();
    }
}
