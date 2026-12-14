package com.covalent.ifn;

import appeng.api.networking.IGridNode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public enum IfnAdvancement {
    ROOT_CONNECTED("root_connected"),
    IP_CONFLICT("ip_conflict"),
    COFFEE_LOGIC("coffee_logic"),
    BIG_HEAD("big_head"),
    WEIGHT_OF_KNOWLEDGE("weight_of_knowledge");

    private final ResourceLocation id;

    IfnAdvancement(String path) {
        id = ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "factory/" + path);
    }

    public void award(ServerPlayer player) {
        if (player == null) return;
        var advancement = player.server.getAdvancements().get(id);
        if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            player.getAdvancements().award(advancement, "triggered");
        }
    }

    public void awardOwner(IGridNode node) {
        if (node == null) return;
        var owner = node.getOwningPlayerProfileId();
        if (owner != null) award(node.getLevel().getServer().getPlayerList().getPlayer(owner));
    }
}
