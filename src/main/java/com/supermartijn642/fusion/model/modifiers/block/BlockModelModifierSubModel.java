package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.util.ChunkRenderTypeHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class BlockModelModifierSubModel implements BakedModel {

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

    public void getOffset(Vec3 original, BlockPos pos, Vector3f output){
        this.randomOffset.getOffset(original, pos, output);
    }

    public boolean hasModels(){
        return this.getFirstList(this.getRenderData(ModelData.EMPTY)) != -1;
    }

    private BlockModelModifierBakedModel.RenderData getRenderData(ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = modelData.get(BlockModelModifierBakedModel.RENDER_DATA);
        if(renderData != null)
            return renderData;
        ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
        return contextData == null ?
            this.parent.getRenderData(null, null, null, modelData) :
            contextData.get(BlockModelModifierBakedModel.RENDER_DATA);
    }

    private @Nullable BakedModel getModel(int list, BlockModelModifierBakedModel.RenderData renderData, boolean isBreakingOverlay){
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getSelectedModel(list, renderData);
        // The selected model may belong to another sub-model
        if(model == null || !model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
            return null;
        return model.model();
    }

    private int getFirstList(BlockModelModifierBakedModel.RenderData renderData){
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            if(this.getModel(i, renderData, isBreakingOverlay) != null)
                return i;
        }
        return -1;
    }

    private BakedModel getFirstModel(){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
        int list = this.getFirstList(renderData);
        return list == -1 ? this.parent.original : this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay());
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData){
        ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent, level, pos, state);
        return contextData == null ? this.parent.getModelData(level, pos, state, modelData) : contextData;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData modelData, @Nullable RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        boolean doRenderTypeCheck = renderType != null && state != null;

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model == null)
                continue;
            ModelData subData = this.parent.getSelectedModelData(i, renderData);
            if(!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(model.getRenderTypes(state, random, subData), renderType))
                quads.addAll(model.getQuads(state, side, random, subData, renderType));
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                quads.addAll(model.getQuads(state, side, random));
        }
        return quads;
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
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
        int list = this.getFirstList(renderData);
        return list == -1 ? this.parent.getParticleIcon() : this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms(){
        return this.getFirstModel().getTransforms();
    }

    @Override
    public ItemOverrides getOverrides(){
        return this.getFirstModel().getOverrides();
    }

    @Override
    public boolean isCustomRenderer(){
        return this.getFirstModel().isCustomRenderer();
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData modelData, RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        int list = this.getFirstList(renderData);
        return list == -1 ?
            this.parent.original.useAmbientOcclusion(state, modelData, renderType) :
            this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).useAmbientOcclusion(state, this.parent.getSelectedModelData(list, renderData), renderType);
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext transformType, PoseStack poseStack, boolean applyLeftHandTransform){
        return this.getFirstModel().applyTransform(transformType, poseStack, applyLeftHandTransform);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        int list = this.getFirstList(renderData);
        return list == -1 ?
            this.parent.getParticleIcon(modelData) :
            this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleIcon(this.parent.getSelectedModelData(list, renderData));
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                renderTypes = ChunkRenderTypeSet.union(renderTypes, model.getRenderTypes(state, random, this.parent.getSelectedModelData(i, renderData)));
        }
        return renderTypes;
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        List<RenderType> renderTypes = new ArrayList<>(2);
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                ChunkRenderTypeHelper.collectItemRenderTypes(model, stack, fabulous, renderTypes);
        }
        return renderTypes;
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous){
        return this.getFirstModel().getRenderPasses(stack, fabulous);
    }
}
