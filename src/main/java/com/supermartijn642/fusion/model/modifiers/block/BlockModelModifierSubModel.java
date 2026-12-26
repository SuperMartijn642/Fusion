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
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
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

    public boolean isEmpty(){
        return this.getFirstModel() == null;
    }

    private BlockModelModifierBakedModel.RenderData getRenderData(ModelData modelData){
        if(!this.parent.hasRenderData(modelData)){
            ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
            if(contextData == null)
                return this.parent.getRenderData(null, null, null, modelData);
            modelData = contextData;
        }
        return modelData.get(BlockModelModifierBakedModel.RENDER_DATA);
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
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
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
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData){
        return this.parent.hasRenderData(modelData) ? modelData : this.parent.getModelData(level, pos, state, modelData);
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource random, @NotNull ModelData modelData, @Nullable RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        boolean doRenderTypeCheck = renderType != null && state != null;

        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null && (!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(model.getRenderTypes(state, random, renderData.modelData()[i]), renderType)))
                quads.addAll(model.getQuads(state, side, random, renderData.modelData()[i], renderType));
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random){
        return this.getQuads(state, side, random, ModelData.EMPTY, null);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource random, @NotNull ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                renderTypes = ChunkRenderTypeSet.union(renderTypes, model.getRenderTypes(state, random, renderData.modelData()[i]));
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
    public boolean useAmbientOcclusion(BlockState state, RenderType renderType){
        return this.getFirstModelOrOriginal().useAmbientOcclusion(state, renderType);
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext transformType, PoseStack poseStack, boolean applyLeftHandTransform){
        return this.getFirstModelOrOriginal().applyTransform(transformType, poseStack, applyLeftHandTransform);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull ModelData modelData){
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
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous){
        return this.getFirstModelOrOriginal().getRenderPasses(stack, fabulous);
    }
}
