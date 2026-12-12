package com.covalent.ifn.client.guide;

import guideme.color.SymbolicColor;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.document.block.LytParagraph;
import guideme.document.block.LytVBox;
import guideme.document.flow.LytFlowLink;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.libs.mdast.model.MdAstCode;
import guideme.style.WhiteSpaceMode;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

public final class FactoryGuideTags extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("ifn:CodeBlock", "ifn:WithMod");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields element) {
        if (element.name().equals("ifn:WithMod")) {
            if (ModList.get().isLoaded(element.getAttributeString("id", ""))) {
                compiler.compileBlockContext(element.children(), parent);
            }
            return;
        }
        if (element.children().size() != 1 || !(element.children().getFirst() instanceof MdAstCode code)) {
            parent.appendError(compiler, "CodeBlock requires one fenced code block", element);
            return;
        }
        var box = new LytVBox();
        box.setFullWidth(true);
        box.setPadding(5);
        box.setGap(3);
        box.setBackgroundColor(SymbolicColor.BLOCKQUOTE_BACKGROUND);
        var header = new LytParagraph();
        header.appendText(element.getAttributeString("label", "LoomScript") + "   ");
        var copy = new LytFlowLink();
        copy.appendComponent(Component.translatable("chat.copy"));
        copy.setClickCallback(host -> Minecraft.getInstance().keyboardHandler.setClipboard(code.value));
        header.append(copy);
        box.append(header);
        var source = LytParagraph.of(code.value);
        source.modifyStyle(style -> style.whiteSpace(WhiteSpaceMode.PRE_WRAP));
        box.append(source);
        parent.append(box);
    }
}
