package com.supermartijn642.fusion.integration.sodium;

import net.caffeinemc.mods.sodium.client.render.frapi.wrapper.ExtendedMutableQuadViewImpl;
import net.caffeinemc.mods.sodium.client.render.frapi.wrapper.MutableQuadViewWrapper;
import net.caffeinemc.mods.sodium.client.render.model.QuadViewImpl;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Sodium 0.9.3-beta.2 prefixed its quad accessors with 'sodium$', so these are looked up by either name.
 */
public final class SodiumCompat {

    private static final MethodHandle GET_TINT_INDEX = find(QuadViewImpl.class, int.class, "sodium$getTintIndex", "getTintIndex");
    private static final MethodHandle GET_WRAPPER = find(ExtendedMutableQuadViewImpl.class, MutableQuadViewWrapper.class, "sodium$getWrapper", "getWrapper");

    public static int getTintIndex(QuadViewImpl quad){
        try{
            return (int)GET_TINT_INDEX.invokeExact(quad);
        }catch(Throwable e){
            throw new RuntimeException(e);
        }
    }

    public static MutableQuadViewWrapper getWrapper(ExtendedMutableQuadViewImpl quad){
        try{
            return (MutableQuadViewWrapper)GET_WRAPPER.invokeExact(quad);
        }catch(Throwable e){
            throw new RuntimeException(e);
        }
    }

    private static MethodHandle find(Class<?> owner, Class<?> returnType, String... names){
        MethodType type = MethodType.methodType(returnType);
        for(String name : names){
            try{
                return MethodHandles.publicLookup().findVirtual(owner, name, type);
            }catch(NoSuchMethodException ignored){
            }catch(IllegalAccessException e){
                throw new RuntimeException(e);
            }
        }
        throw new IllegalStateException("Could not find any of " + String.join(", ", names) + " in " + owner.getName());
    }
}