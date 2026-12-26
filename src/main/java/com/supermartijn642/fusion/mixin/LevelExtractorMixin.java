package com.supermartijn642.fusion.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import com.supermartijn642.fusion.util.Triple;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * Created 09/07/2026 by SuperMartijn642
 */
@Mixin(LevelExtractor.class)
public class LevelExtractorMixin {

    @Shadow
    private @Nullable ClientLevel level;

    @Unique
    private final RandomSource randomSource = RandomSource.create();

    private LevelExtractorMixin(){
    }

    @ModifyExpressionValue(
        method = "extractBlockDestroyAnimation",
        at = @At(
            value = "NEW",
            target = "Lnet/minecraft/client/renderer/state/level/BlockBreakingRenderState;"
        )
    )
    private BlockBreakingRenderState extractBlockDestroyAnimation(BlockBreakingRenderState breakingState, @Share("mutableMesh") LocalRef<MutableMesh> mutableMesh){
        BlockState blockState = breakingState.blockState();
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(blockState);
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return breakingState;
        BlockPos pos = breakingState.blockPos();
        List<Triple<Vector3fc,Mesh,Boolean>> meshes = new ArrayList<>();
        FusionClient.IS_RENDERING_BREAKING_OVERLAY.set(true);
        MutableMesh mesh = mutableMesh.get();
        if(mesh == null)
            mutableMesh.set(mesh = Renderer.get().mutableMesh());
        long seed = blockState.getSeed(pos);
        Vec3 blockOffset = blockState.getOffset(pos);
        BlockModelModifierContext context = BlockModelModifierContext.get();
        try{
            context.set(modifierModel, this.level, pos, blockState);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                this.randomSource.setSeed(seed);
                subModel.emitQuads(mesh.emitter(), this.level, pos, blockState, this.randomSource, _ -> false);
                if(mesh.size() == 0)
                    continue;
                this.randomSource.setSeed(seed);
                boolean translucent = subModel.hasMaterialFlag(this.level, pos, blockState, this.randomSource, BakedQuad.FLAG_TRANSLUCENT);
                Vector3f offset = new Vector3f();
                subModel.getOffset(blockOffset, pos, offset);
                meshes.add(Triple.of(offset, mesh.immutableCopy(), translucent));
                mesh.clear();
            }
        }finally{
            context.clear();
            FusionClient.IS_RENDERING_BREAKING_OVERLAY.remove();
        }
        breakingState.setData(BlockModelModifierBakedModel.BREAKING_STATE_MESHES, meshes);
        return breakingState;
    }
}
