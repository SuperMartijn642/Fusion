package com.supermartijn642.fusion.mixin.embeddium;

import com.supermartijn642.fusion.api.texture.SpriteHelper;
import com.supermartijn642.fusion.api.texture.custom.TextureInstance;
import com.supermartijn642.fusion.api.texture.types.base.BaseTextureData;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierBakedModel;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierContext;
import com.supermartijn642.fusion.model.modifiers.block.BlockModelModifierSubModel;
import com.supermartijn642.fusion.texture.QuadTintingHelper;
import me.jellysquid.mods.sodium.client.model.color.ColorProvider;
import me.jellysquid.mods.sodium.client.model.quad.BakedQuadView;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderContext;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import me.jellysquid.mods.sodium.client.world.WorldSlice;
import net.caffeinemc.mods.sodium.api.util.ColorARGB;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

/**
 * Created 02/01/2025 by SuperMartijn642
 */
@Mixin(BlockRenderer.class)
public class BlockRendererMixinEmbeddium {

    @Final
    @Shadow(remap = false)
    private int[] quadColors;

    @Unique
    private final Vector3f randomOffset = new Vector3f();
    @Unique
    private BlockRenderContext dummyRenderContext;
    @Unique
    private final BlockPos.MutableBlockPos dummyOrigin = new BlockPos.MutableBlockPos();

    private BlockRendererMixinEmbeddium(){
    }

    @Shadow
    private void renderModel(BlockRenderContext context, ChunkBuildBuffers buffers){
        throw new AssertionError();
    }

    @Inject(
        method = "renderModel",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void renderModel(BlockRenderContext context, ChunkBuildBuffers buffers, CallbackInfo ci){
        BakedModel model = context.model();
        if(!(model instanceof BlockModelModifierBakedModel modifierModel))
            return;
        WorldSlice level = context.world();
        if(this.dummyRenderContext == null || this.dummyRenderContext.world() != level)
            this.dummyRenderContext = new BlockRenderContext(level);
        Vector3fc origin = context.origin();
        this.dummyOrigin.set(origin.x(), origin.y(), origin.z());
        BlockPos pos = context.pos();
        BlockState state = context.state();
        long seed = context.seed();
        ModelData modelData = context.modelData();
        RenderType renderType = context.renderLayer();
        BlockModelModifierContext modifierContext = BlockModelModifierContext.get();
        try{
            ModelData renderData = modifierModel.hasRenderData(modelData) ? modelData : modifierModel.getModelData(level, pos, state, ModelData.EMPTY);
            modifierContext.set(modifierModel, renderData);
            for(BlockModelModifierSubModel subModel : modifierModel.getSubModels()){
                if(subModel.isEmpty())
                    continue;
                this.dummyRenderContext.update(pos, this.dummyOrigin, state, subModel, seed, renderData, renderType);
                this.renderModel(this.dummyRenderContext, buffers);
            }
        }finally{
            modifierContext.clear();
        }
        ci.cancel();
    }

    @ModifyVariable(
        method = "renderModel",
        at = @At(
            value = "INVOKE",
            target = "Lorg/embeddedt/embeddium/api/BlockRendererRegistry;fillCustomRenderers(Ljava/util/List;Lme/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderContext;)V",
            shift = At.Shift.BEFORE
        ),
        remap = false
    )
    private Vec3 modifyRandomOffset(Vec3 original, BlockRenderContext context, ChunkBuildBuffers buffers){
        if(!(context.model() instanceof BlockModelModifierSubModel subModel) || subModel.usesBlockOffset())
            return original;
        subModel.getOffset(original, context.pos(), this.randomOffset);
        return new Vec3(this.randomOffset);
    }

    @Inject(
        method = "getVertexColors",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void getBlockTint(BlockRenderContext ctx, ColorProvider<BlockState> colorProvider, BakedQuadView quad, CallbackInfoReturnable<int[]> ci){
        // In case texture has a custom tinting set, replace the original tinting
        if(((BakedQuad)quad).tintIndex == 39216){
            TextureAtlasSprite sprite = quad.getSprite();
            TextureInstance<?> textureInstance = SpriteHelper.getTextureInstance(sprite);
            if(textureInstance != null && textureInstance.getCustomData() instanceof BaseTextureData data){
                BaseTextureData.QuadTinting tinting = data.getTinting();
                if(tinting != null){
                    int color = ColorARGB.toABGR(QuadTintingHelper.getColor(tinting, ctx.state(), ctx.world(), ctx.pos()));
                    Arrays.fill(this.quadColors, color | -16777216);
                    ci.setReturnValue(this.quadColors);
                }
            }
        }
    }
}
