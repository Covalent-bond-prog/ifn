package com.covalent.ifn.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ClientUi {
    public static void openNetworkTool(BlockPos pos) {
        Minecraft.getInstance().setScreen(new NetworkToolScreen(pos));
    }

    private ClientUi() {
    }
}
