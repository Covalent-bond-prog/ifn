package com.covalent.ifn.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record DhcpPool(int start, int end) {

    public static final Codec<DhcpPool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("start").forGetter(DhcpPool::start),
            Codec.INT.fieldOf("end").forGetter(DhcpPool::end)
    ).apply(instance, DhcpPool::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, DhcpPool> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DhcpPool::start,
                    ByteBufCodecs.VAR_INT, DhcpPool::end,
                    DhcpPool::new);

    public static DhcpPool suggested(Ipv4Subnet subnet) {
        if (subnet.prefix() <= 24) return new DhcpPool(subnet.base() + 100, subnet.base() + 254);
        return new DhcpPool(subnet.base() + 2, subnet.broadcast() - 1);
    }

    public boolean empty() {
        return start == 0 && end == 0;
    }

    public boolean contains(int ip) {
        return start != 0 && Integer.compareUnsigned(ip,start) >= 0 && Integer.compareUnsigned(ip,end) <= 0;
    }

    public int size() {
        long count = Integer.toUnsignedLong(end) - Integer.toUnsignedLong(start) + 1L;
        return count <= 0 ? 0 : (int) Math.min(count, Integer.MAX_VALUE);
    }

    public String text() {
        return DeviceAddress.text(start) + " – " + DeviceAddress.text(end);
    }
}
