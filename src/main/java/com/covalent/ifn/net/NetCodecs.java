package com.covalent.ifn.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

public final class NetCodecs {

    public static <T> StreamCodec<RegistryFriendlyByteBuf, List<T>> listOf(
            StreamCodec<? super RegistryFriendlyByteBuf, T> element) {
        return new StreamCodec<>() {
            @Override
            public List<T> decode(RegistryFriendlyByteBuf buffer) {
                int size = buffer.readVarInt();
                List<T> result = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    result.add(element.decode(buffer));
                }
                return result;
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buffer, List<T> value) {
                buffer.writeVarInt(value.size());
                for (T item : value) {
                    element.encode(buffer, item);
                }
            }
        };
    }

    private NetCodecs() {
    }
}
