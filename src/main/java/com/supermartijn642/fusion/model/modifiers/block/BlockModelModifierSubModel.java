package com.supermartijn642.fusion.model.modifiers.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.util.ChunkRenderTypeHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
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

    public boolean hasModels(){
        return this.getFirstList(this.getRenderData(ModelData.EMPTY)) != -1;
    }

    private BlockModelModifierBakedModel.RenderData getRenderData(ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = modelData.get(BlockModelModifierBakedModel.RENDER_DATA);
        if(renderData == null){
            ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
            renderData = contextData == null ?
                this.parent.getRenderData(null, null, null, modelData) :
                contextData.get(BlockModelModifierBakedModel.RENDER_DATA);
        }
        return renderData;
    }

    private @Nullable BakedModel getModel(int list, BlockModelModifierBakedModel.RenderData renderData, boolean isBreakingOverlay){
        int index = this.parent.selectModel(list, renderData);
        if(index < 0)
            return null;
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getModel(list, index);
        // The selected model may belong to another sub-model
        if(!model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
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
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData){
        ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent, level, pos, state);
        return contextData == null ? this.parent.getModelData(level, pos, state, modelData) : contextData;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, RandomSource random, ModelData modelData, @Nullable RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        boolean doRenderTypeCheck = renderType != null && state != null;

        // Collect all quads
        List<BakedQuad> quads = new ArrayList<>();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null){
                ModelData subData = this.parent.selectModelData(i, renderData);
                if(!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(model.getRenderTypes(state, random, subData), renderType))
                    quads.addAll(model.getQuads(state, cullDirection, random, subData, renderType));
            }
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, RandomSource random){
        return this.getQuads(state, cullDirection, random, ModelData.EMPTY, null);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource random, @NotNull ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();
        for(int i = this.startList; i < this.endList; i++){
            BakedModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                renderTypes = ChunkRenderTypeSet.union(renderTypes, model.getRenderTypes(state, random, this.parent.selectModelData(i, renderData)));
        }
        return renderTypes;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(ModelData.EMPTY);
        int list = this.getFirstList(renderData);
        return list == -1 ? this.parent.getParticleIcon() : this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleIcon();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        int list = this.getFirstList(renderData);
        if(list == -1)
            return this.parent.getParticleIcon();
        return this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).getParticleIcon(this.parent.selectModelData(list, renderData));
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.getFirstModel().useAmbientOcclusion();
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData modelData, RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        int list = this.getFirstList(renderData);
        if(list == -1)
            return this.parent.original.useAmbientOcclusion(state, ModelData.EMPTY, renderType);
        return this.getModel(list, renderData, FusionClient.isRenderingBreakingOverlay()).useAmbientOcclusion(state, this.parent.selectModelData(list, renderData), renderType);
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
    public ItemTransforms getTransforms(){
        return this.getFirstModel().getTransforms();
    }

    @Override
    public void applyTransform(ItemDisplayContext type, PoseStack poseStack, boolean applyLeftHandTransform){
        this.getFirstModel().applyTransform(type, poseStack, applyLeftHandTransform);
    }

    @Override
    public RenderType getRenderType(ItemStack stack){
        return this.getFirstModel().getRenderType(stack);
    }

    @SuppressWarnings("removal")
    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack){
        return List.of(this);
    }
}
