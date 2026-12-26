package com.covalent.ifn.loom;

import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import com.covalent.ifn.loom.mpm.Html;
import java.util.List;
import java.util.Map;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class HtmlMpm {
    private HtmlMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        var names = List.of("escape", "heading", "paragraph", "header", "cell", "row", "table", "page");
        event.register(new MpmPackage("html", "1.0.0", "mpm.ifn.html.description", Map.of(), names.stream()
                .map(name -> new MpmPackage.Function(name, "mpm.ifn.html." + name, name.equals("page") ? 2 : 1,
                        4, false, true, (ctx, args) -> Html.run(name, args))).toList()));
    }
}
