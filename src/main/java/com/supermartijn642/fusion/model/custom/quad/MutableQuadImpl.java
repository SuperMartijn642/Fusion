package com.supermartijn642.fusion.model.custom.quad;

import com.mojang.blaze3d.platform.Transparency;
import com.supermartijn642.fusion.api.model.custom.ModelMaterial;
import com.supermartijn642.fusion.api.model.custom.quad.MutableQuad;
import com.supermartijn642.fusion.api.model.custom.quad.QuadAccess;
import com.supermartijn642.fusion.util.BakedQuadHelper;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Created 11/09/2024 by SuperMartijn642
 */
public class MutableQuadImpl implements MutableQuad {

    public static MutableQuad create(){
        return new MutableQuadImpl();
    }

    static{
        if(ChunkSectionLayer.values().length > 31)
            throw new AssertionError("More than 31 chunk render types!");
    }

    // Flags
    private static final int SHADE_DIRECTION_OVERRIDE = 0; // 3 bits
    private static final int LIGHT_EMISSION = 3; // 4 bits
    private static final int AMBIENT_OCCLUSION = 7;
    private static final int EMISSIVE = 8;
    private static final int FACING = 9; // 3 bits
    private static final int CHUNK_RENDER_TYPE = 12; // 5 bits
    // Vertices
    private static final int VERTEX_SIZE = 3 + 2;
    private static final int VERTEX_POSITION = 0; // 3 floats
    private static final int VERTEX_UV = 3; // 2 floats

    private final float[] vertices = new float[4 * VERTEX_SIZE];
    private int flags;
    private int tintIndex = -1;
    private TextureAtlasSprite sprite;
    private RenderType itemRenderType, glintItemRenderType, specialGlintItemRenderType;

    private BakedQuad bakedQuadCache;
    private BakedQuad.MaterialInfo materialInfoCache;

    public MutableQuadImpl(){
    }

    @Override
    public MutableQuad copyFrom(QuadAccess quad){
        MutableQuadImpl impl = (MutableQuadImpl)quad;
        System.arraycopy(impl.vertices, 0, this.vertices, 0, this.vertices.length);
        this.flags = impl.flags;
        this.sprite = impl.sprite;
        this.tintIndex = impl.tintIndex;
        this.itemRenderType = impl.itemRenderType;
        this.glintItemRenderType = impl.glintItemRenderType;
        this.specialGlintItemRenderType = impl.specialGlintItemRenderType;
        this.bakedQuadCache = impl.bakedQuadCache;
        this.materialInfoCache = impl.materialInfoCache;
        return this;
    }

    @Override
    public MutableQuad copyBakedQuad(BakedQuad quad){
        this.bakedQuadCache = quad;
        for(int i = 0; i < 4; i++){
            int offset = i * VERTEX_SIZE + VERTEX_POSITION;
            Vector3fc position = quad.position(i);
            this.vertices[offset] = position.x();
            this.vertices[offset + 1] = position.y();
            this.vertices[offset + 2] = position.z();
            offset = i * VERTEX_SIZE + VERTEX_UV;
            long packedUV = quad.packedUV(i);
            this.vertices[offset] = UVPair.unpackU(packedUV);
            this.vertices[offset + 1] = UVPair.unpackV(packedUV);
        }
        BakedQuad.MaterialInfo materialInfo = quad.materialInfo();
        this.materialInfoCache = materialInfo;
        this.sprite = materialInfo.sprite();
        this.tintIndex = materialInfo.tintIndex();
        this.flags = 0;
        this.flags |= ((quad.direction().ordinal() + 1) << FACING);
        if(materialInfo.shadeDirectionOverride() != null)
            this.flags |= ((materialInfo.shadeDirectionOverride().ordinal() + 1) << SHADE_DIRECTION_OVERRIDE);
        this.flags |= (materialInfo.lightEmission() << LIGHT_EMISSION);
        this.flags |= (1 << AMBIENT_OCCLUSION);
        this.flags |= ((materialInfo.layer().ordinal() + 1) << CHUNK_RENDER_TYPE);
        this.itemRenderType = materialInfo.itemRenderType();
        this.glintItemRenderType = materialInfo.itemGlintRenderType();
        this.specialGlintItemRenderType = materialInfo.itemGlintSpecialRenderType();
        return this;
    }

    @Override
    public MutableQuad copyFrapiQuad(QuadView quad){
        // Quad data
        this.bakedQuadCache = null;
        for(int i = 0; i < 4; i++){
            int offset = i * VERTEX_SIZE + VERTEX_POSITION;
            this.vertices[offset] = quad.x(i);
            this.vertices[offset + 1] = quad.y(i);
            this.vertices[offset + 2] = quad.z(i);
            offset = i * VERTEX_SIZE + VERTEX_UV;
            this.vertices[offset] = quad.u(i);
            this.vertices[offset + 1] = quad.v(i);
        }
        this.materialInfoCache = null;
        this.sprite = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(quad.atlas().getId()).spriteFinder().find(quad);
        this.tintIndex = quad.tintIndex();
        this.flags = 0;
        if(quad.shadeDirectionOverride() != null)
            this.flags |= ((quad.shadeDirectionOverride().ordinal() + 1) << SHADE_DIRECTION_OVERRIDE);
        int lightEmission = 15;
        for(int i = 0; i < 4; i++){
            int lightmap = quad.lightmap(i);
            if(lightmap == 0){
                lightEmission = 0;
                break;
            }
            int blockLight = LightCoordsUtil.block(lightmap);
            int skyLight = LightCoordsUtil.sky(lightmap);
            lightEmission = Math.min(lightEmission, Math.min(blockLight, skyLight));
        }
        this.flags |= (lightEmission << LIGHT_EMISSION);
        if(quad.ambientOcclusion() != TriState.FALSE)
            this.flags |= (1 << AMBIENT_OCCLUSION);
        if(quad.emissive())
            this.flags |= (1 << EMISSIVE);
        this.flags |= ((quad.chunkLayer().ordinal() + 1) << CHUNK_RENDER_TYPE);
        this.itemRenderType = quad.itemRenderType();
        this.glintItemRenderType = quad.itemGlintRenderType();
        this.specialGlintItemRenderType = quad.itemGlintSpecialRenderType();
        return this;
    }

    @Override
    public MutableQuad createCopy(){
        return new MutableQuadImpl().copyFrom(this);
    }

    @Override
    public MutableQuad position(int vertexIndex, float x, float y, float z){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        this.vertices[offset] = x;
        this.vertices[offset + 1] = y;
        this.vertices[offset + 2] = z;
        this.flags &= ~(7 << FACING);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public MutableQuad position(int vertexIndex, Vector3fc position){
        return this.position(vertexIndex, position.x(), position.y(), position.z());
    }

    @Override
    public Vector3fc copyPosition(int vertexIndex, @Nullable Vector3f dest){
        if(dest == null)
            dest = new Vector3f();
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        dest.set(
            this.vertices[offset],
            this.vertices[offset + 1],
            this.vertices[offset + 2]
        );
        return dest;
    }

    @Override
    public Vector3fc position(int vertexIndex){
        return this.copyPosition(vertexIndex, null);
    }

    @Override
    public float x(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset];
    }

    @Override
    public float y(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset + 1];
    }

    @Override
    public float z(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_POSITION;
        return this.vertices[offset + 2];
    }

    @Override
    public MutableQuad uv(int vertexIndex, float u, float v){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        this.vertices[offset] = u;
        this.vertices[offset + 1] = v;
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public float u(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        return this.vertices[offset];
    }

    @Override
    public float v(int vertexIndex){
        int offset = vertexIndex * VERTEX_SIZE + VERTEX_UV;
        return this.vertices[offset + 1];
    }

    @Override
    public Direction facing(){
        int ordinal = (this.flags >> FACING) & 7;
        if(ordinal == 0){
            int offsetV0 = VERTEX_POSITION;
            int offsetV1 = VERTEX_SIZE + VERTEX_POSITION;
            int offsetV2 = 2 * VERTEX_SIZE + VERTEX_POSITION;
            Direction facing = BakedQuadHelper.calculateFacing(
                this.vertices[offsetV0], this.vertices[offsetV0 + 1], this.vertices[offsetV0 + 2],
                this.vertices[offsetV1], this.vertices[offsetV1 + 1], this.vertices[offsetV1 + 2],
                this.vertices[offsetV2], this.vertices[offsetV2 + 1], this.vertices[offsetV2 + 2]
            );
            if(facing == null)
                facing = Direction.UP;
            this.flags |= ((facing.ordinal() + 1) << FACING);
            return facing;
        }
        return Direction.values()[ordinal - 1];
    }

    @Override
    public MutableQuad copyMaterialInfo(BakedQuad.MaterialInfo materialInfo){
        this.sprite = materialInfo.sprite();
        this.chunkLayer(materialInfo.layer());
        this.itemRenderType = materialInfo.itemRenderType();
        this.glintItemRenderType = materialInfo.itemGlintRenderType();
        this.specialGlintItemRenderType = materialInfo.itemGlintSpecialRenderType();
        this.tintIndex = materialInfo.tintIndex();
        this.shadeDirectionOverride(materialInfo.shadeDirectionOverride());
        this.lightEmission(materialInfo.lightEmission());
        this.materialInfoCache = materialInfo;
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public MutableQuad material(ModelMaterial.Resolved material){
        this.sprite = material.sprite();
        this.renderLayers(material.forceTranslucent() ? Transparency.TRANSLUCENT : material.sprite().transparency());
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public MutableQuad material(Material.Baked material){
        this.sprite = material.sprite();
        this.renderLayers(material.forceTranslucent() ? Transparency.TRANSLUCENT : material.sprite().transparency());
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public MutableQuad sprite(TextureAtlasSprite sprite){
        this.sprite = sprite;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public TextureAtlasSprite sprite(){
        return this.sprite;
    }

    @Override
    public MutableQuad renderLayers(Transparency transparency){
        this.chunkLayer(ChunkSectionLayer.byTransparency(transparency));
        this.itemRenderType = null;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public MutableQuad renderLayers(ChunkSectionLayer chunkLayer, RenderType itemRenderType){
        this.chunkLayer(chunkLayer);
        this.itemRenderType = itemRenderType;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public MutableQuad chunkLayer(ChunkSectionLayer chunkLayer){
        this.flags = (this.flags & ~(31 << CHUNK_RENDER_TYPE)) | ((chunkLayer == null ? 0 : chunkLayer.ordinal() + 1) << CHUNK_RENDER_TYPE);
        this.glintItemRenderType = null;
        this.specialGlintItemRenderType = null;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public ChunkSectionLayer chunkLayer(){
        int ordinal = (this.flags >> CHUNK_RENDER_TYPE) & 31;
        return ordinal == 0 ?
            ChunkSectionLayer.byTransparency(this.sprite.transparency()) :
            ChunkSectionLayer.values()[ordinal - 1];
    }

    @Override
    public MutableQuad itemRenderType(RenderType itemRenderType){
        this.itemRenderType = itemRenderType;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public RenderType itemRenderType(){
        if(this.itemRenderType == null){
            ChunkSectionLayer chunkLayer = this.chunkLayer();
            return TextureAtlas.LOCATION_BLOCKS.equals(this.sprite.atlasLocation()) ?
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet() :
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentItemSheet() : Sheets.cutoutItemSheet();
        }
        return this.itemRenderType;
    }

    @Override
    public MutableQuad glintItemRenderType(RenderType itemRenderType){
        this.glintItemRenderType = itemRenderType;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public RenderType glintItemRenderType(){
        if(this.glintItemRenderType == null){
            ChunkSectionLayer chunkLayer = this.chunkLayer();
            return TextureAtlas.LOCATION_BLOCKS.equals(this.sprite.atlasLocation()) ?
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentBlockItemGlintSheet() : Sheets.cutoutBlockItemGlintSheet() :
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentItemGlintSheet() : Sheets.cutoutItemGlintSheet();
        }
        return this.glintItemRenderType;
    }

    @Override
    public MutableQuad specialGlintItemRenderType(RenderType itemRenderType){
        this.specialGlintItemRenderType = itemRenderType;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public RenderType specialGlintItemRenderType(){
        if(this.specialGlintItemRenderType == null){
            ChunkSectionLayer chunkLayer = this.chunkLayer();
            return TextureAtlas.LOCATION_BLOCKS.equals(this.sprite.atlasLocation()) ?
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentBlockItemGlintSpecialSheet() : Sheets.cutoutBlockItemGlintSpecialSheet() :
                chunkLayer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentItemGlintSpecialSheet() : Sheets.cutoutItemGlintSpecialSheet();
        }
        return this.specialGlintItemRenderType;
    }

    @Override
    public MutableQuad tintIndex(int tintIndex){
        this.tintIndex = tintIndex;
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public int tintIndex(){
        return this.tintIndex;
    }

    @Override
    public MutableQuad shadeDirectionOverride(Direction direction){
        if(direction == null)
            this.flags &= ~(7 << SHADE_DIRECTION_OVERRIDE);
        else
            this.flags = (this.flags & ~(7 << SHADE_DIRECTION_OVERRIDE)) | ((direction.ordinal() + 1) << SHADE_DIRECTION_OVERRIDE);
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public Direction shadeDirectionOverride(){
        int ordinal = (this.flags >> SHADE_DIRECTION_OVERRIDE) & 7;
        return ordinal == 0 ? null : Direction.values()[ordinal - 1];
    }

    @Override
    public MutableQuad lightEmission(int lightEmission){
        lightEmission = Math.clamp(lightEmission, 0, 15);
        this.flags = (this.flags & ~(15 << LIGHT_EMISSION)) | (lightEmission << LIGHT_EMISSION);
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public int lightEmission(){
        return (this.flags >> LIGHT_EMISSION) & 15;
    }

    @Override
    public MutableQuad ambientOcclusion(boolean ambientOcclusion){
        this.flags = ambientOcclusion ? this.flags | (1 << AMBIENT_OCCLUSION) : this.flags & ~(1 << AMBIENT_OCCLUSION);
        this.invalidateMaterialInfoCache();
        return this;
    }

    @Override
    public boolean ambientOcclusion(){
        return (this.flags & (1 << AMBIENT_OCCLUSION)) != 0;
    }

    @Override
    public MutableQuad emissive(boolean emissive){
        this.flags = emissive ? this.flags | (1 << EMISSIVE) : this.flags & ~(1 << EMISSIVE);
        this.invalidateBakedQuadCache();
        return this;
    }

    @Override
    public boolean emissive(){
        return (this.flags & (1 << EMISSIVE)) != 0;
    }

    private void invalidateBakedQuadCache(){
        this.bakedQuadCache = null;
    }

    private void invalidateMaterialInfoCache(){
        this.materialInfoCache = null;
        this.invalidateBakedQuadCache();
    }

    public BakedQuad toBakedQuad(){
        if(this.bakedQuadCache == null){
            if(this.materialInfoCache == null){
                if(this.sprite == null)
                    throw new IllegalStateException("No sprite was specified!");
                boolean emissive = this.emissive();
                Direction shadeDirectionOverride = this.shadeDirectionOverride();
                if(shadeDirectionOverride == null && emissive)
                    shadeDirectionOverride = Direction.UP;
                this.materialInfoCache = new BakedQuad.MaterialInfo(
                    this.sprite,
                    this.chunkLayer(), this.itemRenderType(), this.glintItemRenderType(), this.specialGlintItemRenderType(),
                    this.tintIndex,
                    shadeDirectionOverride,
                    emissive ? 15 : this.lightEmission()
                );
            }
            this.bakedQuadCache = new BakedQuad(
                this.position(0), this.position(1), this.position(2), this.position(3),
                UVPair.pack(this.u(0), this.v(0)), UVPair.pack(this.u(1), this.v(1)), UVPair.pack(this.u(2), this.v(2)), UVPair.pack(this.u(3), this.v(3)),
                this.facing(),
                this.materialInfoCache
            );
        }
        return this.bakedQuadCache;
    }

    @Override
    public void toFrapiQuad(MutableQuadView quad){
        if(this.sprite == null)
            throw new IllegalStateException("No sprite was specified!");
        // Quad data
        for(int i = 0; i < 4; i++){
            int offset = i * VERTEX_SIZE + VERTEX_POSITION;
            quad.pos(i, this.vertices[offset], this.vertices[offset + 1], this.vertices[offset + 2]);
            offset = i * VERTEX_SIZE + VERTEX_UV;
            quad.uv(i, this.vertices[offset], this.vertices[offset + 1]);
        }
        quad.color(0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF);

        int lightEmission = this.lightEmission();
        int lightmap = LightCoordsUtil.pack(lightEmission, lightEmission);
        quad.lightmap(lightmap, lightmap, lightmap, lightmap);

        Direction facing = this.facing();
        for(int i = 0; i < 4; i++)
            quad.normal(i, facing.getStepX(), facing.getStepY(), facing.getStepZ());
        quad.nominalFace(facing);

        QuadAtlas atlas = QuadAtlas.ofLocation(this.sprite.atlasLocation());
        if(atlas == null)
            atlas = QuadAtlas.BLOCK;
        quad.atlas(atlas);

        quad.chunkLayer(this.chunkLayer());
        quad.itemRenderType(this.itemRenderType());
        quad.itemGlintRenderType(this.glintItemRenderType());
        quad.itemGlintSpecialRenderType(this.specialGlintItemRenderType());
        quad.animated(this.sprite.contents().isAnimated());
        quad.tintIndex(this.tintIndex);
        boolean emissive = this.emissive();
        Direction shadeDirectionOverride = this.shadeDirectionOverride();
        if(shadeDirectionOverride == null && emissive)
            shadeDirectionOverride = Direction.UP;
        quad.shadeDirectionOverride(shadeDirectionOverride);
        quad.ambientOcclusion(!emissive && this.ambientOcclusion() ? TriState.TRUE : TriState.FALSE);
        quad.emissive(emissive);
    }
}
