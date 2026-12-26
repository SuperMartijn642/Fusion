package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Vector3f;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.model.CustomRenderTypeBakedModel;
import com.supermartijn642.fusion.model.ModelRenderTypeHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.client.model.data.IModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class BlockModelModifierSubModel implements BakedModel, CustomRenderTypeBakedModel {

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

    public boolean isEmpty(){
        return this.getFirstModel() == null;
    }

    private BlockModelModifierBakedModel.RenderData getRenderData(IModelData modelData){
        if(!this.parent.hasRenderData(modelData)){
            IModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
            if(contextData == null)
                return this.parent.getRenderData(null, null, null, modelData);
            modelData = contextData;
        }
        return modelData.getData(BlockModelModifierBakedModel.RENDER_DATA);
    }

    private @Nullable BakedModel getModel(int list, BlockModelModifierBakedModel.RenderData renderData, boolean isBreakingOverlay){
        int index = renderData.selection()[list];
        if(index < 0)
            return null;
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getModel(list, index);
        // The selected model may belong to another sub-model
        if(!model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
            return null;
        return model.model();
    }

    private @Nullable BakedModel getFirstModel(){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                return model;
        }
        return null;
    }

    private BakedModel getFirstModelOrOriginal(){
        BakedModel model = this.getFirstModel();
        return model == null ? this.parent.getOriginal() : model;
    }

    @Override
    public @NotNull IModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull IModelData modelData){
        return this.parent.hasRenderData(modelData) ? modelData : this.parent.getModelData(level, pos, state, modelData);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull Random random, @NotNull IModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        RenderType renderType = MinecraftForgeClient.getRenderType();
        boolean doRenderTypeCheck = renderType != null && state != null;
        boolean isDefaultRenderType = !doRenderTypeCheck || ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null && (!doRenderTypeCheck || ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType)))
                quads.addAll(model.getQuads(state, side, random, renderData.modelData()[i]));
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, Random random){
        return this.getQuads(state, side, random, EmptyModelData.INSTANCE);
    }

    @Override
    public boolean canRenderInLayer(BlockState state, RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(EmptyModelData.INSTANCE);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        // Check whether the render type is a default one for the state
        boolean isDefaultRenderType = ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);
        // Check models
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null && ModelRenderTypeHelper.canRenderInLayer(model, state, renderType, isDefaultRenderType))
                return true;
        }
        return false;
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.getFirstModelOrOriginal().useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d(){
        return this.getFirstModelOrOriginal().isGui3d();
    }

    @Override
    public boolean usesBlockLight(){
        return this.getFirstModelOrOriginal().usesBlockLight();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        BakedModel model = this.getFirstModel();
        return model == null ? this.parent.getParticleIcon() : model.getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms(){
        return this.getFirstModelOrOriginal().getTransforms();
    }

    @Override
    public ItemOverrides getOverrides(){
        return this.getFirstModelOrOriginal().getOverrides();
    }

    @Override
    public boolean isCustomRenderer(){
        return this.getFirstModelOrOriginal().isCustomRenderer();
    }

    @Override
    public boolean useAmbientOcclusion(BlockState state){
        return this.getFirstModelOrOriginal().useAmbientOcclusion(state);
    }

    @Override
    public boolean doesHandlePerspectives(){
        return this.getFirstModelOrOriginal().doesHandlePerspectives();
    }

    @Override
    public BakedModel handlePerspective(ItemTransforms.TransformType displayContext, PoseStack poseStack){
        return this.getFirstModelOrOriginal().handlePerspective(displayContext, poseStack);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull IModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                return model.getParticleIcon(renderData.modelData()[i]);
        }
        return this.parent.getParticleIcon();
    }

    @Override
    public boolean isLayered(){
        return this.getFirstModelOrOriginal().isLayered();
    }

    @Override
    public List<Pair<BakedModel,RenderType>> getLayerModels(ItemStack stack, boolean fabulous){
        return this.getFirstModelOrOriginal().getLayerModels(stack, fabulous);
    }
}
