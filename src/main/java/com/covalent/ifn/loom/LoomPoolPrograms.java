package com.covalent.ifn.loom;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.KeyCounter;
import com.covalent.ifn.pool.PoolControllerBlockEntity;
import java.util.*;

public final class LoomPoolPrograms implements ICraftingProvider {
    private final PoolControllerBlockEntity controller;
    private final Set<LoomProvider> sources=new LinkedHashSet<>();
    public LoomPoolPrograms(PoolControllerBlockEntity controller) { this.controller=controller; }
    void changed(LoomProvider provider) {
        if(provider.forPool(controller).isEmpty() && !provider.workshops().active()) sources.remove(provider); else sources.add(provider);
        ICraftingProvider.requestUpdate(controller.getMainNode());
    }
    void remove(LoomProvider provider) {
        if(sources.remove(provider)) ICraftingProvider.requestUpdate(controller.getMainNode());
    }
    public void collectWorkshops(Collection<com.covalent.ifn.workshop.WorkshopBridge> result) {
        for (var source : sources) if (source.workshops().active()) result.add(source.workshops());
    }
    public List<IPatternDetails> getAvailablePatterns() {
        return sources.stream().flatMap(source->source.forPool(controller).stream()).distinct().toList();
    }
    public boolean pushPattern(IPatternDetails pattern,KeyCounter[] inputs) {
        for(var provider:sources) if(provider.accept(pattern,inputs,controller)) return true;
        return false;
    }
    public boolean isBusy() { return sources.stream().allMatch(LoomProvider::isBusy); }
}
