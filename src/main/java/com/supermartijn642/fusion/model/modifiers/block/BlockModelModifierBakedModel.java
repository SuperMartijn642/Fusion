package com.supermartijn642.fusion.model.modifiers.block;

import com.supermartijn642.fusion.FusionClient;
import com.supermartijn642.fusion.api.model.predicates.blockstate.BlockStateModelPredicate;
import com.supermartijn642.fusion.model.ModelRenderTypeHelper;
import com.supermartijn642.fusion.model.WrappedBakedModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.model.data.EmptyModelData;
import net.minecraftforge.client.model.data.IModelData;
import net.minecraftforge.client.model.data.ModelDataMap;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Created 19/09/2024 by SuperMartijn642
 */
public class BlockModelModifierBakedModel extends WrappedBakedModel {

    static final ModelProperty<RenderData> RENDER_DATA = new ModelProperty<>();

    private final BakedModel original;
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
        ConditionalModel lastOverride = defaultModelOverrides.isEmpty() ? null : defaultModelOverrides.get(defaultModelOverrides.size() - 1);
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

    BakedModel getOriginal(){
        return this.original;
    }

    ConditionalModel getModel(int list, int index){
        return this.modelLists.get(list).get(index);
    }

    int selectModel(int list, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        // First model whose conditions are met is selected
        List<ConditionalModel> models = this.modelLists.get(list);
        for(int i = 0; i < models.size(); i++){
            BlockStateModelPredicate conditions = models.get(i).conditions;
            if(conditions == null || conditions.test(level, pos, state))
                return i;
        }
        return -1;
    }

    public boolean hasRenderData(@Nullable IModelData modelData){
        return modelData != null && modelData.getData(RENDER_DATA) != null;
    }

    RenderData getRenderData(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state, @Nullable IModelData modelData){
        boolean hasAllArguments = level != null && pos != null && state != null;
        if(modelData == null)
            modelData = EmptyModelData.INSTANCE;

        // Default model and append models
        int[] selection = new int[this.modelLists.size()];
        IModelData[] selectionData = new IModelData[this.modelLists.size()];
        for(int i = 0; i < this.modelLists.size(); i++){
            selection[i] = this.selectModel(i, level, pos, state);
            if(selection[i] != -1){
                BakedModel model = this.getModel(i, selection[i]).model;
                selectionData[i] = hasAllArguments ? model.getModelData(level, pos, state, modelData) : modelData;
            }
        }

        return new RenderData(selection, selectionData);
    }

    @Override
    public @NotNull IModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull IModelData modelData){
        return new ModelDataMap.Builder()
            .withInitial(RENDER_DATA, this.getRenderData(level, pos, state, modelData))
            .build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, Random random, IModelData modelData){
        // Get render data
        RenderData renderData = modelData.getData(RENDER_DATA);
        if(renderData == null)
            renderData = this.getRenderData(null, null, null, modelData);

        // Get seed to reset random instance
        long seed = random.nextLong();
        random.setSeed(seed);

        // Check whether the breaking overlay is being rendered
        boolean isBreakingOverlay = FusionClient.isRenderingBreakingOverlay();

        // Check whether we need to check the models' render types against the given one
        RenderType renderType = MinecraftForgeClient.getRenderType();
        boolean doRenderTypeCheck = renderType != null && state != null;
        boolean isDefaultRenderType = !doRenderTypeCheck || ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        // Collect all quads
        List<BakedQuad> quads = new ArrayList<>();

        // Default model and append models
        for(int i = 0; i < this.modelLists.size(); i++){
            if(renderData.selection[i] == -1)
                continue;
            ConditionalModel conditional = this.getModel(i, renderData.selection[i]);
            if((!isBreakingOverlay || conditional.showBreakingOverlay)
                && (!doRenderTypeCheck || ModelRenderTypeHelper.canRenderInLayer(conditional.model, state, renderType, isDefaultRenderType))){
                random.setSeed(seed);
                quads.addAll(conditional.model.getQuads(state, cullDirection, random, renderData.modelData[i]));
            }
        }
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cullDirection, Random random){
        return this.getQuads(state, cullDirection, random, EmptyModelData.INSTANCE);
    }

    @Override
    public boolean canRenderInLayer(BlockState state, RenderType renderType){
        // Check whether the render type is a default one for the state
        boolean isDefaultRenderType = ModelRenderTypeHelper.couldBlockRenderInLayerOriginally(state, renderType);

        // Default model
        for(ConditionalModel override : this.defaultModelOverrides){
            if(ModelRenderTypeHelper.canRenderInLayer(override.model, state, renderType, isDefaultRenderType))
                return true;
        }
        if(ModelRenderTypeHelper.canRenderInLayer(this.original, state, renderType, isDefaultRenderType))
            return true;

        // Append models
        for(List<ConditionalModel> appendEntry : this.appendModels){
            for(ConditionalModel conditional : appendEntry){
                if(ModelRenderTypeHelper.canRenderInLayer(conditional.model, state, renderType, isDefaultRenderType))
                    return true;
            }
        }
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(){
        return this.particleSprite;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(@NotNull IModelData modelData){
        // Get render data
        RenderData renderData = modelData.getData(RENDER_DATA);
        if(renderData == null)
            return this.getParticleIcon();

        // The default model list always has a match
        return this.getModel(0, renderData.selection[0]).model.getParticleIcon(renderData.modelData[0]);
    }

    @Override
    public boolean useAmbientOcclusion(){
        return this.ambientOcclusion;
    }

    record ConditionalModel(BakedModel model, @Nullable BlockStateModelPredicate conditions, boolean showBreakingOverlay, RandomOffsetFunction randomOffset) {
    }

    record RenderData(int[] selection, IModelData[] modelData) {
    }
}
