package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.datafixers.util.Pair;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.model.CustomRenderTypeBakedModel;
import com.supermartijn642.fusion.model.ModelRenderTypeHelper;
import net.minecraft.block.BlockState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.model.BakedQuad;
import net.minecraft.client.renderer.model.IBakedModel;
import net.minecraft.client.renderer.model.ItemCameraTransforms;
import net.minecraft.client.renderer.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.math.vector.Vector3f;
import net.minecraft.world.IBlockDisplayReader;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.client.model.data.IModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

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

    public void getOffset(Vector3d original, BlockPos pos, Vector3f output){
        this.randomOffset.getOffset(original, pos, output);
    }

    public boolean hasModel(){
        return this.getFirstList(this.getRenderData(EmptyModelData.INSTANCE)) != -1;
    }

    private BlockModelModifierBakedModel.RenderData getRenderData(IModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = modelData.getData(BlockModelModifierBakedModel.RENDER_DATA);
        if(renderData != null)
            return renderData;
        IModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
        return contextData == null ?
            this.parent.getRenderData(null, null, null, modelData) :
            contextData.getData(BlockModelModifierBakedModel.RENDER_DATA);
    }

    private @Nullable IBakedModel getModel(int list, BlockModelModifierBakedModel.RenderData renderData, boolean isBreakingOverlay){
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getSelectedModel(list, renderData);
        // The selected model may belong to another sub-model
        if(model == null || !model.randomOffset.equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay))
            return null;
        return model.model;
    }

    private int getFirstList(BlockModelModifierBakedModel.RenderData renderData){
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            if(this.getModel(i, renderData, isBreakingOverlay) != null)
                return i;
        }
        return -1;
    }

    private IBakedModel getFirstModel(){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        int list = this.getFirstList(renderData);
        return list == -1 ? this.parent.original : this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay());
    }

    @Override
    public IModelData getModelData(IBlockDisplayReader level, BlockPos pos, BlockState state, IModelData modelData){
        IModelData contextData = BlockModelModifierContext.get().getModelData(this.parent, level, pos, state);
        return contextData == null ? this.parent.getModelData(level, pos, state, modelData) : contextData;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, Random random, IModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        RenderType renderType = MinecraftForgeClient.getRenderLayer();
        boolean doRenderTypeCheck = renderType != null && state != null;
        boolean isDefaultRenderType = !doRenderTypeCheck || ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null && (!doRenderTypeCheck || ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType)))
                quads.addAll(model.getQuads(state, side, random, this.parent.getSelectedModelData(i, renderData)));
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, Random random){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                quads.addAll(model.getQuads(state, side, random));
        }
        return quads;
    }

    @Override
    public boolean canRenderInLayer(BlockState state, RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether the render type is a default one for the state
        boolean isDefaultRenderType = ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);
        // Check models
        for(int i = this.startList; i < this.endList; i++){
            IBakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null && ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType))
                return true;
        }
        return false;
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.getFirstModel().useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d(){
        return this.getFirstModel().isGui3d();
    }

    @Override
    public boolean usesBlockLight(){
        return this.getFirstModel().usesBlockLight();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        int list = this.getFirstList(renderData);
        return list == -1 ? this.parent.getParticleIcon() : this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleIcon();
    }

    @Override
    public ItemCameraTransforms getTransforms(){
        return this.getFirstModel().getTransforms();
    }

    @Override
    public ItemOverrideList getOverrides(){
        return this.getFirstModel().getOverrides();
    }

    @Override
    public boolean isCustomRenderer(){
        return this.getFirstModel().isCustomRenderer();
    }

    @Override
    public boolean isAmbientOcclusion(BlockState state){
        return this.getFirstModel().isAmbientOcclusion(state);
    }

    @Override
    public boolean doesHandlePerspectives(){
        return this.getFirstModel().doesHandlePerspectives();
    }

    @Override
    public IBakedModel handlePerspective(ItemCameraTransforms.TransformType displayContext, MatrixStack poseStack){
        return this.getFirstModel().handlePerspective(displayContext, poseStack);
    }

    @Override
    public TextureAtlasSprite getParticleTexture(IModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        int list = this.getFirstList(renderData);
        return list == -1 ?
            this.parent.getParticleTexture(modelData) :
            this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleTexture(this.parent.getSelectedModelData(list, renderData));
    }

    @Override
    public boolean isLayered(){
        return this.getFirstModel().isLayered();
    }

    @Override
    public List<Pair<IBakedModel,RenderType>> getLayerModels(ItemStack stack, boolean fabulous){
        return this.getFirstModel().getLayerModels(stack, fabulous);
    }
}
