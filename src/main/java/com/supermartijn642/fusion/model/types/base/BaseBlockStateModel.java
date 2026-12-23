package com.supermartijn642.fusion.model.types.base;

import com.google.common.base.Suppliers;
import com.supermartijn642.fusion.api.model.custom.quad.EmittableQuad;
import com.supermartijn642.fusion.api.model.custom.quad.QuadAccess;
import com.supermartijn642.fusion.api.model.predicates.ModelPredicate;
import com.supermartijn642.fusion.api.texture.custom.BlockStateQuadProcessor;
import com.supermartijn642.fusion.api.texture.custom.SpriteInstance;
import com.supermartijn642.fusion.api.util.PropertyStore;
import com.supermartijn642.fusion.util.ChunkRenderTypeHelper;
import com.supermartijn642.fusion.util.ChunkRenderTypeMap;
import com.supermartijn642.fusion.util.CullingHelper;
import com.supermartijn642.fusion.util.FallbackPropertyStore;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Created 06/09/2024 by SuperMartijn642
 */
public class BaseBlockStateModel implements BlockStateModel {

    private static final ModelProperty<RenderData> RENDER_DATA = new ModelProperty<>();
    private static final ModelProperty<LazyQuadProcessor> QUAD_PROCESSORS = new ModelProperty<>();

    private final Quads quads;
    private final ModelPredicate conditions;
    private final TextureAtlasSprite particleSprite;
    private final PropertyStore propertyStore;
    private final ChunkRenderTypeSet renderTypes;

    public BaseBlockStateModel(Quads quads, ModelPredicate conditions, TextureAtlasSprite particleSprite, PropertyStore propertyStore){
        this.quads = quads;
        this.conditions = conditions;
        this.particleSprite = particleSprite;
        this.propertyStore = propertyStore;

        // Get all render types that quads may use
        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.none();
        for(Direction cullDirection : CullingHelper.cullDirections()){
            for(Quad quad : quads.get(cullDirection)){
                if(quad.quad.chunkRenderType() != null)
                    renderTypes = ChunkRenderTypeSet.union(renderTypes, ChunkRenderTypeSet.of(quad.quad.chunkRenderType()));
                SpriteInstance sprite = quad.sprite;
                if(sprite == null)
                    continue;
                for(RenderType renderType : sprite.getTexture().getBlockStateRenderTypes(sprite)){
                    if(!ChunkRenderTypeHelper.isChunkRenderType(renderType))
                        throw new IllegalStateException("Texture " + sprite.getTexture() + " returned non-chunk render type " + renderType + " from #getBlockStateRenderTypes!");
                    renderTypes = ChunkRenderTypeSet.union(renderTypes, ChunkRenderTypeSet.of(renderType));
                }
            }
        }
        this.renderTypes = renderTypes;
    }

    private RenderData getRenderData(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, @Nullable BlockState state){
        // Check conditions
        if(this.conditions != null && !this.conditions.testForBlockState(level, pos, state))
            return RenderData.FAILED_CONDITIONS;

        PropertyStore propertyStore = FallbackPropertyStore.create(this.propertyStore);

        // Create random supplier
        Supplier<RandomSource> randomSupplier = Suppliers.memoize(() -> {
            long seed = state == null ?
                pos == null ? 0 : pos.asLong() :
                pos == null ? state.getSeed(BlockPos.ZERO) : state.getSeed(pos);
            RandomSource random = RandomSource.createNewThreadLocalInstance();
            random.setSeed(seed);
            return random;
        });

        // Extract state for all the textures that need processing
        //noinspection unchecked
        List<Object>[] extractStates = new List[7];
        for(Direction cullDirection : CullingHelper.cullDirections()){
            int cullIndex = CullingHelper.cullIndex(cullDirection);
            for(Quad quad : this.quads.get(cullDirection)){
                // Ignore quads that don't need processing
                if(quad.processor() == null)
                    continue;
                if(extractStates[cullIndex] == null)
                    extractStates[cullIndex] = new ArrayList<>();
                extractStates[cullIndex].add(quad.processor().extractState(level, pos, state, randomSupplier, propertyStore));
            }
        }
        return new RenderData(state, true, extractStates, propertyStore);
    }

    @Override
    public @NotNull ModelData getModelData(@NotNull BlockAndTintGetter level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull ModelData modelData){
        return ModelData.builder()
            .with(RENDER_DATA, this.getRenderData(level, pos, state))
            .with(QUAD_PROCESSORS, new LazyQuadProcessor())
            .build();
    }

    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> parts, ModelData modelData, @Nullable RenderType renderType){
        // Read render data
        RenderData renderData = modelData.get(RENDER_DATA);
        if(renderData == null)
            renderData = this.getRenderData(null, null, null);

        // Check conditions
        if(!renderData.conditions)
            return;

        PropertyStore propertyStore = renderData.propertyStore;

        // Get the default render type
        RenderType defaultRenderType = getDefaultRenderType(renderData.state);

        // Get texture states
        List<Object>[] extractStates = renderData.combinedTextureStates;

        // Get quad processor cache
        LazyQuadProcessor lazyQuadProcessor = modelData.get(QUAD_PROCESSORS) == null ?
            new LazyQuadProcessor() :
            modelData.get(QUAD_PROCESSORS);
        assert lazyQuadProcessor != null;
        lazyQuadProcessor.setCalculator(cullDirection -> processQuads(
            this.quads.get(cullDirection),
            extractStates[CullingHelper.cullIndex(cullDirection)],
            propertyStore,
            defaultRenderType
        ));

        // Create model parts
        parts.add(new BlockModelPart() {
            @Override
            public List<BakedQuad> getQuads(@Nullable Direction cullDirection){
                return lazyQuadProcessor.get(cullDirection, renderType);
            }

            @Override
            public boolean useAmbientOcclusion(){
                return true;
            }

            @Override
            public TextureAtlasSprite particleIcon(){
                return BaseBlockStateModel.this.particleSprite;
            }
        });
    }

    private static RenderType getDefaultRenderType(@Nullable BlockState state){
        if(state == null)
            return RenderType.solid();
        //noinspection removal
        ChunkRenderTypeSet renderLayers = ItemBlockRenderTypes.getRenderLayers(state);
        if(renderLayers.contains(RenderType.translucent()))
            return RenderType.translucent();
        else if(renderLayers.contains(RenderType.cutout()))
            return RenderType.cutout();
        else if(renderLayers.contains(RenderType.cutoutMipped()))
            return RenderType.cutoutMipped();
        else if(!renderLayers.isEmpty())
            return renderLayers.iterator().next();
        else
            return RenderType.solid();
    }

    private static Map<RenderType,List<BakedQuad>> processQuads(List<Quad> quads, List<Object> states, PropertyStore propertyStore, RenderType defaultRenderType){
        // Group quads by render type
        Map<RenderType,List<BakedQuad>> quadsByRenderType = new ChunkRenderTypeMap<>();
        Consumer<QuadAccess> submitter = quad -> {
            RenderType quadRenderType = quad.chunkRenderType();
            if(quadRenderType == null)
                quadRenderType = defaultRenderType;
            quadsByRenderType.computeIfAbsent(quadRenderType, r -> new ArrayList<>(8))
                .add(quad.toBakedQuad());
        };

        // Convert all quads to baked quads
        int stateIndex = 0;
        EmittableQuad mutableQuad = null;
        for(Quad quad : quads){
            // Simply add quads that don't need further processing
            if(quad.processor() == null){
                submitter.accept(quad.quad());
                continue;
            }

            // Create mutable quad
            if(mutableQuad == null)
                mutableQuad = EmittableQuad.create(submitter::accept);
            mutableQuad.copyFrom(quad.quad());

            // Process special texture type quads
            Object state = states.get(stateIndex++);
            quad.processor().processQuad(mutableQuad, quad.sprite(), state, propertyStore);
        }
        return quadsByRenderType;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockModelPart> parts){
        this.collectParts(random, parts, ModelData.EMPTY, null);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(@NotNull BlockState state, @NotNull RandomSource rand, @NotNull ModelData data){
        RenderType defaultRenderType = getDefaultRenderType(state);
        return this.renderTypes.contains(defaultRenderType) ?
            this.renderTypes :
            ChunkRenderTypeSet.union(this.renderTypes, ChunkRenderTypeSet.of(defaultRenderType));
    }

    @Override
    public TextureAtlasSprite particleIcon(){
        return this.particleSprite;
    }

    public record Quads(List<Quad>[] quads) {
        List<Quad> get(Direction cullDirection){
            return this.quads[CullingHelper.cullIndex(cullDirection)];
        }
    }

    public record Quad(QuadAccess quad, @Nullable SpriteInstance sprite, @Nullable BlockStateQuadProcessor<Object> processor) {
    }

    private record RenderData(BlockState state, boolean conditions, List<Object>[] combinedTextureStates, PropertyStore propertyStore) {
        static final RenderData FAILED_CONDITIONS = new RenderData(null, false, null, null);
    }

    private static class LazyQuadProcessor {
        @SuppressWarnings("unchecked")
        private final Map<RenderType,List<BakedQuad>>[] byDirection = new Map[7];
        private Function<Direction,Map<RenderType,List<BakedQuad>>> calculator;

        List<BakedQuad> get(Direction cullDirection, RenderType renderType){
            Map<RenderType,List<BakedQuad>> byRenderType = this.byDirection[CullingHelper.cullIndex(cullDirection)];
            if(byRenderType == null)
                byRenderType = this.byDirection[CullingHelper.cullIndex(cullDirection)] = this.calculator.apply(cullDirection);
            if(renderType == null){
                List<BakedQuad> allQuads = new ArrayList<>();
                byRenderType.values().forEach(allQuads::addAll);
                return allQuads;
            }
            if(ChunkRenderTypeHelper.isChunkRenderType(renderType))
                return byRenderType.getOrDefault(renderType, Collections.emptyList());
            // Collect the quads which belong to the item or moving block render type
            List<BakedQuad> matchingQuads = new ArrayList<>();
            byRenderType.forEach((chunkRenderType, quads) -> {
                if(ChunkRenderTypeHelper.matches(chunkRenderType, renderType))
                    matchingQuads.addAll(quads);
            });
            return matchingQuads;
        }

        void setCalculator(Function<Direction,Map<RenderType,List<BakedQuad>>> calculator){
            this.calculator = calculator;
        }
    }
}
