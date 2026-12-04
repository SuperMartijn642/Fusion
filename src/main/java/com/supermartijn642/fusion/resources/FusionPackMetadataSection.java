package com.supermartijn642.fusion.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;

/**
 * Created 19/10/2023 by SuperMartijn642
 */
public class FusionPackMetadataSection implements MetadataSectionSerializer<FusionPackMetadata> {

    public static final FusionPackMetadataSection INSTANCE = new FusionPackMetadataSection();

    @Override
    public String getMetadataSectionName(){
        return "fusion";
    }

    @Override
    public FusionPackMetadata fromJson(JsonObject json){
        // Minimum version
        String minimumVersion = "1.0.0";
        String minimumVersionKey = json.has("minimum_version") ? "minimum_version" : json.has("min_version") ? "min_version" : null;
        if(minimumVersionKey != null){
            if(!json.get(minimumVersionKey).isJsonPrimitive() || !json.getAsJsonPrimitive(minimumVersionKey).isString())
                throw new JsonParseException("Property '" + minimumVersionKey + "' must be a string!");
            minimumVersion = json.get(minimumVersionKey).getAsString();
            if(!minimumVersion.matches("\\d+\\.\\d+\\.\\d+([a-z].*|[+-].+)?"))
                throw new JsonParseException("Property '" + minimumVersionKey + "' must be a valid Fusion version, not '" + minimumVersion + "'!");
        }

        // Overrides folder
        String overridesFolder = null;
        if(json.has("overrides_folder")){
            JsonElement element = json.get("overrides_folder");
            if(!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
                throw new RuntimeException("Property 'overrides_folder' must be a string!");

            overridesFolder = element.getAsString().trim();
            if(!overridesFolder.matches("[a-z0-9/._-]+"))
                throw new RuntimeException("Property 'overrides_folder' must be a valid path!");

            if(!overridesFolder.endsWith("/"))
                overridesFolder += "/";

            if(overridesFolder.startsWith("assets/"))
                throw new RuntimeException("'overrides_folder' cannot be inside 'assets'!");
            if(overridesFolder.startsWith("data/"))
                throw new RuntimeException("'overrides_folder' cannot be inside 'data'!");
        }
        return new FusionPackMetadata(minimumVersion, overridesFolder);
    }
}
