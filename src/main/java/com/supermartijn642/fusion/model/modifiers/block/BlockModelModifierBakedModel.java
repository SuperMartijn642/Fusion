package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.api.model.predicates.blockstate.BlockStateModelPredicate;
import com.supermartijn642.fusion.integration.framedblocks.FusionFramedBlocksIntegration;
import com.supermartijn642.fusion.model.WrappedBakedModel;
import com.supermartijn642.fusion.util.ChunkRenderTypeHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Created 19/09/2024 by SuperMartijn642
 */
public class BlockModelModifierBakedModel extends WrappedBakedModel {

    static final ModelProperty<RenderData> RENDER_DATA = new ModelProperty<>();

    final BakedModel original;
    private final List<ConditionalModel> defaultModelOverrides;
    private final List<List<ConditionalModel>> appendModels;
    private final TextureAtlasSprite particleSprite;
    private final boolean ambientOcclusion;
    private final List<List<ConditionalModel>> modelLists;
    private final BlockModelModifierSubModel[] subModels;

    BlockModelModifierBakedModel(BakedModel original, List<ConditionalModel> defaultModelOverrides, List<List<ConditionalModel>> appendModels){
        super(original);
        this.original = original;
        this.defaultModelOverrides = defaultModelOverrides;
        this.appendModels = appendModels;

        // Resolve default context properties
        TextureAtlasSprite particleSprite = this.original.getParticleIcon();
        boolean ambientOcclusion = true;
        for(ConditionalModel override : this.defaultModelOverrides){
            if(override.conditions == null || override.conditions.test(null, null, null)){
                particleSprite = override.model.getParticleIcon();
                ambientOcclusion = override.model.useAmbientOcclusion();
                break;
            }
        }
        this.particleSprite = particleSprite;
        this.ambientOcclusion = ambientOcclusion;

        // Combine the default model and append models
        List<ConditionalModel> defaultModels = new ArrayList<>(defaultModelOverrides);
        ConditionalModel lastOverride = defaultModelOverrides.isEmpty() ? null : defaultModelOverrides.getLast();
        if(lastOverride == null || (lastOverride.conditions != null && !lastOverride.conditions.alwaysTrue())) // If the last override always matches, the original model will never be reached
            defaultModels.add(new ConditionalModel(original, null, true, RandomOffsetFunction.MATCH_BLOCK));
        this.modelLists = new ArrayList<>(appendModels.size() + 1);
        this.modelLists.add(defaultModels);
        this.modelLists.addAll(appendModels);
        this.subModels = this.createSubModels();
    }

    private BlockModelModifierSubModel[] createSubModels(){
        List<BlockModelModifierSubModel> subModels = new ArrayList<>();
        RandomOffsetFunction groupOffset = null;
        int groupStart = 0;
        for(int i = 0; i < this.modelLists.size(); i++){
            Set<RandomOffsetFunction> offsets = new LinkedHashSet<>();
            for(ConditionalModel model : this.modelLists.get(i))
                offsets.add(model.randomOffset);

            // Neighbouring lists with the same offset share a sub-model
            if(offsets.size() == 1 && offsets.contains(groupOffset))
                continue;
            if(groupOffset != null)
                subModels.add(new BlockModelModifierSubModel(this, groupOffset, groupStart, i));
            groupOffset = null;

            if(offsets.size() == 1){
                groupOffset = offsets.iterator().next();
                groupStart = i;
            }else{
                for(RandomOffsetFunction offset : offsets)
                    subModels.add(new BlockModelModifierSubModel(this, offset, i, i + 1));
            }
        }
        if(groupOffset != null)
            subModels.add(new BlockModelModifierSubModel(this, groupOffset, groupStart, this.modelLists.size()));
        return subModels.toArray(new BlockModelModifierSubModel[0]);
    }

    public BlockModelModifierSubModel[] getSubModels(){
        return this.subModels;
    }

    @Nullable
    ConditionalModel getSelectedModel(int list, RenderData renderData){
        if(list == 0){
            // The original model is the last entry of the first list
            List<ConditionalModel> models = this.modelLists.getFirst();
            return renderData.defaultModel == -1 ? models.getLast() : models.get(renderData.defaultModel);
        }
        int index = renderData.appendModels[list - 1];
        return index == -1 ? null : this.modelLists.get(list).get(index);
    }

    ModelData getSelectedModelData(int list, RenderData renderData){
        return list == 0 ? renderData.defaultModelData : renderData.appendModelsData[list - 1];
    }

    RenderData getRenderData(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state, ModelData modelData){
        boolean hasAllArguments = level != null && pos != null && state != null;

        // Default model
        int defaultModel = -1;
        ModelData defaultModelData = null;
        for(int i = 0; i < this.defaultModelOverrides.size(); i++){
            ConditionalModel override = this.defaultModelOverrides.get(i);
            if(override.conditions == null || override.conditions.test(level, pos, state)){
                defaultModel = i;
                defaultModelData = hasAllArguments ? override.model.getModelData(level, pos, state, modelData) : modelData;
                break;
            }
        }
        if(defaultModel == -1)
            defaultModelData = hasAllArguments ? this.original.getModelData(level, pos, state, modelData) : modelData;

        // Append models
        int[] appendModels = new int[this.appendModels.size()];
        ModelData[] appendModelsData = new ModelData[this.appendModels.size()];
        for(int i = 0; i < this.appendModels.size(); i++){
            List<ConditionalModel> appendEntry = this.appendModels.get(i);
            appendModels[i] = -1;
            // First model whose conditions are met is submitted
            for(int j = 0; j < appendEntry.size(); j++){
                ConditionalModel conditional = appendEntry.get(j);
                if(conditional.conditions == null || conditional.conditions.test(level, pos, state)){
                    appendModels[i] = j;
                    appendModelsData[i] = hasAllArguments ? conditional.model.getModelData(level, pos, state, modelData) : modelData;
                    break;
                }
            }
        }

        return new RenderData(defaultModel, defaultModelData, appendModels, appendModelsData);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData){
        RenderData renderData = this.getRenderData(level, pos, state, modelData);
        return ModelData.builder()
            .with(RENDER_DATA, renderData)
            .with(FusionFramedBlocksIntegration.getCacheKeyProperty(), FusionFramedBlocksIntegration.lazyCacheable(() -> createCacheKey(renderData)))
            .build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, RandomSource random, ModelData modelData, @Nullable RenderType renderType){
        // Get render data
        RenderData renderData = modelData.get(RENDER_DATA);
        if(renderData == null)
            renderData = this.getRenderData(null, null, null, modelData);

        // Get seed to reset random instance
        long seed = random.nextLong();
        random.setSeed(seed);

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        boolean doRenderTypeCheck = renderType != null && state != null;

        // Collect all quads
        List<BakedQuad> quads = new ArrayList<>();

        // Default model
        if(renderData.defaultModel != -1){
            ConditionalModel override = this.defaultModelOverrides.get(renderData.defaultModel);
            if((!isBreakingOverlay || override.showBreakingOverlay)
                && (!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(override.model.getRenderTypes(state, random, renderData.defaultModelData), renderType)))
                quads.addAll(override.model.getQuads(state, cullDirection, random, renderData.defaultModelData, renderType));
        }else if(!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(this.original.getRenderTypes(state, random, renderData.defaultModelData), renderType))
            quads.addAll(this.original.getQuads(state, cullDirection, random, renderData.defaultModelData, renderType));

        // Append models
        for(int i = 0; i < this.appendModels.size(); i++){
            if(renderData.appendModels[i] == -1)
                continue;
            ConditionalModel conditional = this.appendModels.get(i).get(renderData.appendModels[i]);
            if(!isBreakingOverlay || conditional.showBreakingOverlay){
                random.setSeed(seed);
                ModelData conditionalData = renderData.appendModelsData[i];
                if(!doRenderTypeCheck || ChunkRenderTypeHelper.matchesAny(conditional.model.getRenderTypes(state, random, conditionalData), renderType))
                    quads.addAll(conditional.model.getQuads(state, cullDirection, random, conditionalData, renderType));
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
        // Get render data
        RenderData renderData = modelData.get(RENDER_DATA);
        if(renderData == null)
            renderData = this.getRenderData(null, null, null, modelData);

        // Get seed to reset random instance
        long seed = random.nextLong();
        random.setSeed(seed);

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Collect all render types
        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();

        // Default model
        if(renderData.defaultModel != -1){
            ConditionalModel override = this.defaultModelOverrides.get(renderData.defaultModel);
            if(!isBreakingOverlay || override.showBreakingOverlay)
                renderTypes = ChunkRenderTypeSet.union(renderTypes, override.model.getRenderTypes(state, random, renderData.defaultModelData));
        }else
            renderTypes = ChunkRenderTypeSet.union(renderTypes, this.original.getRenderTypes(state, random, renderData.defaultModelData));

        // Append models
        for(int i = 0; i < this.appendModels.size(); i++){
            if(renderData.appendModels[i] == -1)
                continue;
            ConditionalModel conditional = this.appendModels.get(i).get(renderData.appendModels[i]);
            if(!isBreakingOverlay || conditional.showBreakingOverlay){
                random.setSeed(seed);
                renderTypes = ChunkRenderTypeSet.union(renderTypes, conditional.model.getRenderTypes(state, random, renderData.appendModelsData[i]));
            }
        }

        return renderTypes;
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous){
        // Use the same models as when collecting quads without model data
        RenderData renderData = this.getRenderData(null, null, null, ModelData.EMPTY);
        List<RenderType> renderTypes = new ArrayList<>(2);

        // Default model
        BakedModel defaultModel = renderData.defaultModel == -1 ? this.original : this.defaultModelOverrides.get(renderData.defaultModel).model;
        ChunkRenderTypeHelper.collectItemRenderTypes(defaultModel, stack, fabulous, renderTypes);

        // Append models
        for(int i = 0; i < this.appendModels.size(); i++){
            if(renderData.appendModels[i] != -1)
                ChunkRenderTypeHelper.collectItemRenderTypes(this.appendModels.get(i).get(renderData.appendModels[i]).model, stack, fabulous, renderTypes);
        }
        return renderTypes;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        return this.particleSprite;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull ModelData modelData){
        // Get render data
        RenderData renderData = modelData.get(RENDER_DATA);
        if(renderData == null)
            return this.getParticleIcon();

        if(renderData.defaultModel != -1){
            ConditionalModel override = this.defaultModelOverrides.get(renderData.defaultModel);
            return override.model.getParticleIcon(renderData.defaultModelData);
        }
        return this.original.getParticleIcon(renderData.defaultModelData);
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.ambientOcclusion;
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData modelData, RenderType renderType){
        // Get render data
        RenderData renderData = modelData.get(RENDER_DATA);
        if(renderData == null)
            return this.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;

        if(renderData.defaultModel != -1){
            ConditionalModel override = this.defaultModelOverrides.get(renderData.defaultModel);
            return override.model.useAmbientOcclusion(state, renderData.defaultModelData, renderType);
        }
        return this.original.useAmbientOcclusion(state, renderData.defaultModelData, renderType);
    }

    private static Object createCacheKey(RenderData renderData){
        List<Object> keys = new ArrayList<>(renderData.appendModelsData.length * 2 + 2);
        keys.add(renderData.defaultModel);
        keys.add(FusionFramedBlocksIntegration.getCacheProperty(renderData.defaultModelData));
        for(int i = 0; i < renderData.appendModels.length; i++){
            keys.add(renderData.appendModels[i]);
            keys.add(FusionFramedBlocksIntegration.getCacheProperty(renderData.appendModelsData[i]));
        }
        return keys;
    }

    record ConditionalModel(BakedModel model, @Nullable BlockStateModelPredicate conditions, boolean showBreakingOverlay, RandomOffsetFunction randomOffset) {
    }

    record RenderData(int defaultModel, ModelData defaultModelData, int[] appendModels, ModelData[] appendModelsData) {
    }
}
