package com.covalent.ifn.registry;

import appeng.api.stacks.AEKeyType;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.storage.StorageDataKeyType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnKeyTypes {

    public static final DeferredRegister<AEKeyType> KEY_TYPES =
            DeferredRegister.create(AEKeyType.REGISTRY_KEY, IfnMod.MODID);

    public static final Supplier<StorageDataKeyType> STORAGE_DATA =
            KEY_TYPES.register("storage_data", StorageDataKeyType::new);

    private IfnKeyTypes() {
    }
}
