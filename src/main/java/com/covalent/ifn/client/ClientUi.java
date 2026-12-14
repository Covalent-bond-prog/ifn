package com.covalent.ifn.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ClientUi {
    public static void openNetworkTool(BlockPos pos, String address) {
        Minecraft.getInstance().setScreen(new NetworkToolScreen(pos, address));
    }

    private ClientUi() {
    }
}
