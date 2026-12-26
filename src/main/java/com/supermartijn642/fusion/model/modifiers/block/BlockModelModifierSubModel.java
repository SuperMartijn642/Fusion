package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.util.ChunkRenderTypeHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

public class BlockModelModifierSubModel implements BlockStateModel {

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

    private BlockModelModifierBakedModel.RenderData getRenderData(ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = modelData.get(BlockModelModifierBakedModel.RENDER_DATA);
        if(renderData == null){
            ModelData contextData = BlockModelModifierContext.get().getModelData(this.parent);
            if(contextData != null)
                renderData = contextData.get(BlockModelModifierBakedModel.RENDER_DATA);
        }
        if(renderData == null)
            renderData = this.parent.getRenderData(null, null, null, modelData);
        return renderData;
    }

    private @Nullable BlockStateModel getModel(int list, BlockModelModifierBakedModel.RenderData renderData, boolean isBreakingOverlay){
        BlockModelModifierBakedModel.ConditionalModel model = this.parent.getSelectedModel(list, renderData);
        // The selected model may belong to another sub-model
        if(model == null || !model.randomOffset().equals(this.randomOffset) || (isBreakingOverlay && !model.showBreakingOverlay()))
            return null;
        return model.model();
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData){
        return this.parent.getModelData(level, pos, state, modelData);
    }

    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> parts, ModelData modelData, RenderType renderType){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        boolean doRenderTypeCheck = renderType != null && renderData.state() != null;

        long seed = random.nextLong();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model == null)
                continue;
            ModelData data = this.parent.getSelectedModelData(i, renderData);
            random.setSeed(seed);
            if(!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(model.getRenderTypes(renderData.state(), random, data), renderType)){
                random.setSeed(seed);
                model.collectParts(random, parts, data, renderType);
            }
        }
    }

    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> parts){
        this.collectParts(random, parts, ModelData.EMPTY, null);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource random, @NotNull ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();
        long seed = random.nextLong();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null){
                random.setSeed(seed);
                renderTypes = ChunkRenderTypeSet.union(renderTypes, model.getRenderTypes(state, random, this.parent.getSelectedModelData(i, renderData)));
            }
        }
        return renderTypes;
    }

    @Override
    public TextureAtlasSprite particleIcon(){
        return this.particleIcon(ModelData.EMPTY);
    }

    @Override
    public TextureAtlasSprite particleIcon(@NotNull ModelData modelData){
        BlockModelModifierBakedModel.RenderData renderData = this.getRenderData(modelData);
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();
        for(int i = this.startList; i < this.endList; i++){
            BlockStateModel model = this.getModel(i, renderData, isBreakingOverlay);
            if(model != null)
                return model.particleIcon(this.parent.getSelectedModelData(i, renderData));
        }
        return this.parent.particleIcon(modelData);
    }
}
