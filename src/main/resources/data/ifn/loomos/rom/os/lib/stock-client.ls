import "std/net" as net;

const remote = net.connect("remote-stock");
try {
    const reply = remote.request("count", { item: "minecraft:iron_ingot" });
    print reply.count;
} finally {
    remote.close();
}
