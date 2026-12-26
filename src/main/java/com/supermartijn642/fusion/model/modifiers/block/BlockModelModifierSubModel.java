package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.model.BlockRenderContext;
import com.supermartijn642.fusion.model.CustomRenderTypeBakedModel;
import com.supermartijn642.fusion.model.ModelRenderTypeHelper;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.MinecraftForgeClient;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;

import javax.vecmath.Matrix4f;
import javax.vecmath.Vector3f;
import java.util.ArrayList;
import java.util.List;

public class BlockModelModifierSubModel implements IBakedModel, CustomRenderTypeBakedModel {

    // Other mods may hold onto this model and use it from other threads, so it must stay immutable
    private final BlockModelModifierBakedModel parent;
    private final RandomOffsetFunction randomOffset;
    private final int startList, endList;

    BlockModelModifierSubModel(BlockModelModifierBakedModel parent, RandomOffsetFunction randomOffset, int startList, int endList){
        this.parent = parent;
        this.randomOffset = randomOffset;
        this.startList = startList;
        this.endList = endList;
    }

    public boolean usesBlockOffset(){
        return this.randomOffset == RandomOffsetFunction.MATCH_BLOCK;
    }

    public void getOffset(Vec3d original, BlockPos pos, Vector3f output){
        this.randomOffset.getOffset(original, pos, output);
    }

    public boolean hasModel(){
        return this.getFirstModel() != null;
    }

    private @Nullable IBakedModel getModel(int list, @Nullable int[] selection, boolean isBreakingOverlay, @Nullable BlockRenderContext renderContext){
        int index = this.parent.selectModel(list, selection, renderContext);
        if(index < 0)
            return null;
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getModel(list, index);
        // The selected model may belong to another sub-model
        if(!model.randomOffset.equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay))
            return null;
        return model.model;
    }

    private @Nullable IBakedModel getFirstModel(){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, selection, isBreakingOverlay, null);
            if(model != null)
                return model;
        }
        return null;
    }

    private IBakedModel getFirstModelOrOriginal(){
        IBakedModel model = this.getFirstModel();
        return model == null ? this.parent.getOriginal() : model;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long seed){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        BlockRenderContext renderContext = FusionClient.BLOCK_RENDER_CONTEXT.get();
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        BlockRenderLayer renderType = MinecraftForgeClient.getRenderLayer();
        boolean doRenderTypeCheck = renderType != null && state != null;
        boolean isDefaultRenderType = !doRenderTypeCheck || ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, selection, isBreakingOverlay, renderContext);
            if(model != null && (!doRenderTypeCheck || ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType)))
                quads.addAll(model.getQuads(state, side, seed));
        }
        return quads;
    }

    @Override
    public boolean canRenderInLayer(IBlockState state, BlockRenderLayer renderType){
        int[] selection = BlockModelModifierContext.get().getSelection(this.parent);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        // Check whether the render type is a default one for the state
        boolean isDefaultRenderType = ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);
        // Check models
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, selection, isBreakingOverlay, null);
            if(model != null && ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType))
                return true;
        }
        return false;
    }

    @Override
    public boolean isAmbientOcclusion(){
        return this.getFirstModelOrOriginal().isAmbientOcclusion();
    }

    @Override
    public boolean isGui3d(){
        return this.getFirstModelOrOriginal().isGui3d();
    }

    @Override
    public TextureAtlasSprite getParticleTexture(){
        IBakedModel model = this.getFirstModel();
        return model == null ? this.parent.getParticleTexture() : model.getParticleTexture();
    }

    @Override
    public ItemCameraTransforms getItemCameraTransforms(){
        return this.getFirstModelOrOriginal().getItemCameraTransforms();
    }

    @Override
    public ItemOverrideList getOverrides(){
        return this.getFirstModelOrOriginal().getOverrides();
    }

    @Override
    public boolean isBuiltInRenderer(){
        return this.getFirstModelOrOriginal().isBuiltInRenderer();
    }

    @Override
    public boolean isAmbientOcclusion(IBlockState state){
        return this.getFirstModelOrOriginal().isAmbientOcclusion(state);
    }

    @Override
    public Pair<? extends IBakedModel,Matrix4f> handlePerspective(ItemCameraTransforms.TransformType displayContext){
        return this.getFirstModelOrOriginal().handlePerspective(displayContext);
    }
}
