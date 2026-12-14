package com.covalent.ifn.net;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import net.minecraft.network.chat.Component;

public final class RoutedStorage implements IStorageProvider, MEStorage {
    private final NetworkRouterBlockEntity router;
    private boolean busy;

    public RoutedStorage(NetworkRouterBlockEntity router) { this.router = router; }

    @Override public void mountInventories(IStorageMounts mounts) { mounts.mount(this, 0); }
    @Override public Component getDescription() { return router.getBlockState().getBlock().getName(); }

    private MEStorage inventory() {
        var lan = router.lan();
        if (busy || lan == null || !router.uplinkReady() || NetworkTopology.parent(lan) != router) return null;
        return lan.getStorageService().getInventory();
    }

    @Override public void getAvailableStacks(KeyCounter out) {
        var target = inventory();
        if (target == null) return;
        busy = true;
        try { target.getAvailableStacks(out); }
        finally { busy = false; }
    }

    @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
        return transfer(key, amount, mode, source, true);
    }

    @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        return transfer(key, amount, mode, source, false);
    }

    private long transfer(AEKey key, long amount, Actionable mode, IActionSource source, boolean insert) {
        var target = inventory();
        if (target == null) return 0;
        var node = source.machine().map(machine -> machine.getActionableNode()).orElse(null);
        var address = node == null ? null : ChannelGate.addressOfOwner(node.getOwner());
        long sender = address != null && address.present() ? address.mac()
                : source.player().map(player -> player.getUUID().getLeastSignificantBits()).orElse(0L);
        if (!router.forward(sender, address == null ? 0 : address.address(), mode == Actionable.SIMULATE)) return 0;
        busy = true;
        try {
            return insert ? target.insert(key, amount, mode, source) : target.extract(key, amount, mode, source);
        } finally {
            busy = false;
        }
    }
}
