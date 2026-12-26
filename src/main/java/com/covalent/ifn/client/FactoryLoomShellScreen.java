package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.BackgroundGenerator;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.loom.EditorDeviceInfo;
import com.covalent.ifn.loom.LoomBuiltins;
import com.covalent.ifn.loom.LoomFileCommands;
import com.covalent.ifn.loom.LoomTextCommands;
import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.covalent.ifn.builder.BuilderCommand;
import com.covalent.ifn.terminal.FactoryTerminalMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class FactoryLoomShellScreen extends AEBaseScreen<FactoryLoomShellMenu> {
    private static final int INSET = 7, BODY = 36, ROW = 10, GUTTER = 28;
    private static final int GRAPHITE = 0xff24212a, HEADER = 0xff36303e, LIGHT = 0xfff1eaf5;
    private static final int MUTED = 0xffc6b8cc, ORANGE = 0xffff913b, PURPLE = 0xffb39cc6;
    private static final List<String> COMMAND_KEYS = List.of("devices", "compute", "orders", "dmesg", "ls /");
    private static final List<String> SYSTEM_PATHS = systemPaths();

    private static List<String> systemPaths() {
        var paths = new ArrayList<>(List.of("/home","/bin","/os","/os/bin","/os/lib/std","/os/lib/mpm","/os/etc/environment.json",
                "/os/kernel","/os/etc/compute.json","/os/lib/hello.ls","/os/lib/tools.sh","/os/lib/stock-service.ls","/os/src/loomutils",
                "/os/lib/stock-client.ls","/os/lib/glass.loom","/os/lib/sequence.loom","/os/rc.loom","/data","/jobs"));
        for (String name : LoomTextCommands.UTILITIES) {
            paths.add("/os/bin/" + name);
            paths.add("/os/src/loomutils/" + name.replace(".exl", ".ls"));
        }
        return List.copyOf(paths);
    }

    private static final List<String> KEYWORDS=List.of("import","step","timeout","let","if","else","for",
            "return","print","io","supply","craft","wait","fn","class","constructor","function","new","this","const","while","break","continue","try","catch","finally","of","true","false","null","as","with","to","x");
    private static final Pattern TOKEN=Pattern.compile("//[^\n]*|\"(?:\\\\.|[^\"\\\\])*+(?:\"|$)|'(?:\\\\.|[^'\\\\])*+(?:'|$)|[a-zA-Z_][a-zA-Z_0-9.]*|[0-9]+|.",Pattern.DOTALL);
    private record Token(int begin, int end, int color) { }

    private static class LineBox extends EditBox {
        LineBox(Font font, int x, int y, int width, int height, Component label) {
            super(font, x, y, width, height, label);
            setMaxLength(512);
            setFilter(EditorText::valid);
        }

        @Override
        public void setValue(String text) { super.setValue(EditorText.prefix(text, 512)); }

        @Override
        public void setCursorPosition(int offset) {
            super.setCursorPosition(EditorText.boundary(getValue(), offset, false));
        }

        @Override
        public void insertText(String text) {
            String value = net.minecraft.util.StringUtil.filterText(text);
            if ((!value.isEmpty() || text.isEmpty()) && EditorText.fits(getValue().length(), getHighlighted().length(), value, 512))
                super.insertText(value);
        }
    }

    private static final class TextBuffer extends MultilineTextField implements VimEditor.Buffer {
        private int[] lineStarts = {0};
        private final List<List<Token>> highlights = new ArrayList<>();

        TextBuffer(Font font, int width, TextBuffer previous) {
            super(font, width);
            setCharacterLimit(12000);
            setValueListener(this::indexLines);
            if (previous != null) {
                setValue(previous.value());
                int cursor = previous.cursor();
                int anchor = cursor == previous.selectionStart() ? previous.selectionEnd() : previous.selectionStart();
                seekCursor(Whence.ABSOLUTE, anchor);
                setSelecting(true);
                seekCursor(Whence.ABSOLUTE, cursor);
                setSelecting(false);
            } else {
                indexLines("");
            }
        }

        @Override
        public void setValue(String text) {
            if (text.length() <= characterLimit() && EditorText.valid(text)) super.setValue(text);
        }

        @Override
        public void seekCursor(Whence whence, int offset) {
            int position = switch (whence) {
                case ABSOLUTE -> offset;
                case RELATIVE -> cursor() + offset;
                case END -> value().length() + offset;
            };
            super.seekCursor(Whence.ABSOLUTE, EditorText.boundary(value(), position, whence == Whence.RELATIVE && offset > 0));
        }

        @Override
        public void deleteText(int length) {
            if (!hasSelection()) selectRange(cursor(), EditorText.boundary(value(), cursor() + length, length > 0));
            insertText("");
        }

        private boolean replacing;

        @Override
        public void insertText(String text) {
            String value = displayText(text);
            int from = selectionStart(), to = selectionEnd();
            if (from == to && value.isEmpty() || !EditorText.fits(value().length(), to - from, value, characterLimit())) return;
            if (value.chars().anyMatch(c -> c != '\n' && c != '\t' && Character.isISOControl(c))) return;
            replacing = true;
            try {
                super.setValue(value().substring(0, from) + value + value().substring(to));
            } finally {
                replacing = false;
            }
            moveTo(from + value.length());
        }

        private void indexLines(String source) {
            var starts = new ArrayList<Integer>();
            highlights.clear();
            int begin = 0;
            while (true) {
                starts.add(begin);
                int end = source.indexOf('\n', begin);
                var matches = TOKEN.matcher(source).region(begin, end < 0 ? source.length() : end);
                var spans = new ArrayList<Token>();
                while (matches.find()) {
                    String word = matches.group();
                    int color = word.startsWith("//") ? 0xffa5b49e : (word.startsWith("\"") || word.startsWith("'")) ? 0xffffc785 :
                            KEYWORDS.contains(word) ? 0xffcfaee9 : Character.isDigit(word.charAt(0)) ? 0xffefaa95 :
                            LoomBuiltins.NAMES.contains(word) ? 0xff9edcd2 : LIGHT;
                    spans.add(new Token(matches.start(), matches.end(), color));
                }
                highlights.add(spans);
                if (end < 0) break;
                begin = end + 1;
            }
            lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
        }

        int sourceLine(int offset) {
            int found = java.util.Arrays.binarySearch(lineStarts, offset);
            return found >= 0 ? found : -found - 2;
        }

        @Override
        public void moveTo(int offset) {
            setSelecting(false);
            seekCursor(Whence.ABSOLUTE, offset);
        }

        void selectRange(int from, int to) {
            setSelecting(false);
            seekCursor(Whence.ABSOLUTE, from);
            setSelecting(true);
            seekCursor(Whence.ABSOLUTE, to);
            setSelecting(false);
        }

        int begin(int line) { return getLineView(line).beginIndex(); }
        int end(int line) { return getLineView(line).endIndex(); }
        int selectionStart() { return getSelected().beginIndex(); }
        int selectionEnd() { return getSelected().endIndex(); }
    }

    private static String displayText(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private String textToSave() {
        String value = editor.value();
        if (value.equals(diskDisplayText)) return menu.fileText;
        String original = menu.fileText;
        String newline = original.contains("\r\n") ? "\r\n" : original.contains("\r") ? "\r" : "\n";
        return value.replace("\n", newline);
    }

    private String diskText = "", diskDisplayText = "";
    private final EditorText.Typed typed = new EditorText.Typed();
    private EditBox input;
    private TextBuffer editor;
    private VimEditor vim;
    private boolean writing, closing;
    private int lastSaveRevision;
    private String vimFeedback = "";
    private EditBox findBox, replaceBox;
    private enum Search { CLOSED, FIND, REPLACE }
    private Search search = Search.CLOSED;
    private String searchMessage = "";
    private int consoleMatch = -1, matchRow = -1;
    private record Candidate(String value, Component hint) {}
    private record CompletionContext(String text, int cursor, String file, String paths, String directory,
                                     String hosts, String packages, String hardware, boolean remote, boolean explicit) {}
    private CompletionContext lastContext;
    private List<Candidate> candidates = List.of();
    private int tokenStart, tokenEnd, selected;
    private boolean explicit;
    private NanoCompletion nano;
    private String cachedMpmHelp = "";
    private final Map<String,Map<String,String>> mpmHelp = new TreeMap<>();

    private void syncMpmHelp() {
        if (cachedMpmHelp.equals(menu.mpmHelp)) return;
        cachedMpmHelp = menu.mpmHelp;
        mpmHelp.clear();
        var metadata = com.google.gson.JsonParser.parseString(cachedMpmHelp).getAsJsonObject();
        metadata.entrySet().forEach(pkg -> {
            var functions = new java.util.TreeMap<String,String>();
            pkg.getValue().getAsJsonObject().entrySet().forEach(f -> functions.put(f.getKey(), f.getValue().getAsString()));
            mpmHelp.put(pkg.getKey(), functions);
        });
    }
    private final NanoDevicePreview preview = new NanoDevicePreview();
    private String deviceQuery = "", lastSnapshot = "";
    private EditorDeviceInfo snapshot = EditorDeviceInfo.EMPTY;
    private int slotPage;
    private int rowHeight() { return opened.isEmpty() ? 23 : 15; }
    private int detailTop() { return BODY + candidateLimit() * rowHeight() + 3; }
    private int rightEdge() { return imageWidth - INSET - 4; }
    private static MutableComponent help(String key) { return Component.translatable("gui.ifn.nano." + key); }
    private int candidateLimit() { return Math.clamp(opened.isEmpty() ? (imageHeight - BODY - 32) / 23 : (imageHeight - BODY - 20) / 32, 1, 9); }
    private int firstCandidate() { return selected / candidateLimit() * candidateLimit(); }

    private final TerminalSwitchButton modeButton;
    private final List<Button> shortcutButtons = new ArrayList<>();
    private String activePage = "";
    private com.covalent.ifn.net.ShellViewPayload lastView;
    private String authOutput;
    private String opened = "", history = "";
    private int topLine, outputScroll, wrappedWidth;
    private String wrappedOutput;
    private final List<FormattedCharSequence> outputLines = new ArrayList<>();

    public FactoryLoomShellScreen(FactoryLoomShellMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
        modeButton = new TerminalSwitchButton(menu, FactoryTerminalMode.LOOM_SHELL);
        addToLeftToolbar(modeButton);
    }

    private static MutableComponent label(String key, Object... args) {
        return Component.translatable("gui.ifn.loomshell." + key, args);
    }

    private boolean wide() { return imageWidth >= 265 && imageHeight >= 135; }
    private int panelRight() { return imageWidth - INSET - (wide() ? Math.clamp(imageWidth / 3, 97, 190) : 0); }
    private int textX() { return INSET + 5; }
    private int textWidth() { return Math.max(1, panelRight() - textX() - 7); }
    private int rows() { return Math.max(1, (promptTop() - 6 - BODY) / ROW); }
    private int promptY() { return imageHeight - 27; }
    private int promptTop() { return promptY() - (opened.isEmpty() ? ROW : 0); }

    @Override
    protected void init() {
        imageWidth = Math.clamp(width - 48, 80, 700);
        imageHeight = Math.clamp(height - 18, 84, 396);
        super.init();
        EditBox previousInput = input;
        input = addRenderableWidget(new LineBox(font, leftPos + textX() + 10, topPos + promptY() + 6,
                textWidth() - 10, 12, label("input")) {
            @Override
            protected MutableComponent createNarrationMessage() {
                return menu.passwordPrompt || BuilderCommand.sensitive(getValue()) ? label("password") : super.createNarrationMessage();
            }
        });
        input.setBordered(false);
        input.setTextColor(LIGHT);
        input.setTextShadow(false);
        input.setFormatter((text, start) -> FormattedCharSequence.forward(
                menu.passwordPrompt ? "*".repeat(text.length()) : maskInline(input.getValue(), text, start), Style.EMPTY));
        if (previousInput != null) {
            input.setValue(previousInput.getValue());
            int cursor = previousInput.getCursorPosition();
            input.moveCursorTo(cursor, false);
        }

        editor = new TextBuffer(font, Math.max(1, textWidth() - GUTTER), editor);
        editor.setCursorListener(this::showCaret);
        if (vim != null) vim.attach(editor);
        showCaret();
        input.visible = opened.isEmpty() && search != Search.FIND;
        setFocused(input.visible ? input : null);

        String query = findBox == null ? "" : findBox.getValue();
        String replacement = replaceBox == null ? "" : replaceBox.getValue();
        findBox = searchBox("find", textX(), textWidth());
        replaceBox = searchBox("replace", textX() + textWidth() / 2, textWidth() - textWidth() / 2);
        findBox.setResponder(value -> { consoleMatch = matchRow = -1; searchMessage = ""; });
        findBox.setValue(query);
        replaceBox.setValue(replacement);
        layoutSearch();

        shortcutButtons.clear();
        if (wide()) {
            for (int i = 0; i < 9; i++) {
                final int row = i;
                int x = leftPos + panelRight() + 9;
                int y = topPos + BODY + i * 23;
                var button = new Button(x, y, 100, 22, Component.empty(), b -> accept(firstCandidate() + row),
                        java.util.function.Supplier::get) {
                    @Override
                    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
                        int index = firstCandidate() + row;
                        if (index >= candidates.size()) return;
                        var candidate = candidates.get(index);
                        int x = getX(), y = getY();
                        boolean active = index == selected || isHoveredOrFocused();
                        g.fill(x, y, x + width, y + height - 1, active ? 0xff594953 : HEADER);
                        g.fill(x, y, x + 2, y + height - 1, active ? ORANGE : PURPLE);
                        g.drawString(font, Integer.toString(row + 1), x + 5, y + 2, PURPLE, false);
                        g.drawString(font, font.plainSubstrByWidth(candidate.value(), width - 18), x + 15, y + 2, LIGHT, false);
                        if (opened.isEmpty()) g.drawString(font, font.plainSubstrByWidth(candidate.hint().getString(), width - 9), x + 5, y + 12, MUTED, false);
                    }
                };
                shortcutButtons.add(addRenderableWidget(button));
            }
        }
        lastContext = null;
    }

    private EditBox searchBox(String key, int x, int width) {
        var box = addRenderableWidget(new LineBox(font, leftPos + x, topPos + 21, width, 13, label(key)));
        box.setHint(label(key));
        return box;
    }

    private void layoutSearch() {
        findBox.visible = search != Search.CLOSED;
        replaceBox.visible = search == Search.REPLACE;
        findBox.setWidth(replaceBox.visible ? textWidth() / 2 - 2 : textWidth());
        if (findBox.visible) setFocused(findBox);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        modeButton.visible = menu.domainTerminal() || (!menu.wireless() || menu.remoteConnected);
        if (!diskText.equals(menu.fileText)) {
            diskText = menu.fileText;
            diskDisplayText = displayText(diskText);
        }
        boolean newEditor = !opened.equals(menu.fileName) || (vim != null) != menu.vimEditor
                || !opened.isEmpty() && !activePage.equals(menu.pageId);
        if (newEditor) {
            resetPreview();
            opened = menu.fileName;
            search = Search.CLOSED;
            layoutSearch();
            explicit = false;
            if (!opened.isEmpty()) {
                editor.setValue(diskDisplayText);
                editor.seekCursor(Whence.ABSOLUTE, 0);
                topLine = 0;
            }
            input.visible = opened.isEmpty();
            setFocused(input.visible ? input : null);
        }
        if (!activePage.equals(menu.pageId)) {
            resetPreview();
            activePage = menu.pageId;
            lastView = null;
            authOutput = null;
            history = menu.lastCommand;
            input.setValue(menu.passwordPrompt ? "" : menu.restoredInput);
            if (!opened.isEmpty()) {
                if (menu.hasRestoredDraft) editor.setValue(menu.restoredDraft);
                editor.selectRange(0, 0);
                editor.seekCursor(Whence.ABSOLUTE, Math.clamp(menu.restoredCaret, 0, editor.value().length()));
                topLine = Math.clamp(menu.restoredTop, 0, editor.getLineCount() - 1);
            } else input.moveCursorTo(Math.clamp(menu.restoredCaret, 0, input.getValue().length()), false);
            outputScroll = Math.max(0, menu.restoredScroll);
        }
        if (newEditor) {
            vim = menu.vimEditor && !opened.isEmpty() ? new VimEditor(editor) : null;
            vimFeedback = "";
            lastSaveRevision = menu.saveRevision;
            writing = closing = false;
        } else if (vim != null && lastSaveRevision != menu.saveRevision) {
            lastSaveRevision = menu.saveRevision;
            writing = closing = false;
            vimFeedback = lastOutputLine();
        }
        if (menu.passwordPrompt || !java.util.Objects.equals(authOutput, menu.output)) authOutput = null;
        if (menu.passwordPrompt && search != Search.CLOSED) closeSearch();
        refreshCandidates();
        for (int i = 0; i < shortcutButtons.size(); i++) {
            var button = shortcutButtons.get(i);
            int index = firstCandidate() + i;
            button.visible = i < candidateLimit() && index < candidates.size();
            button.setY(topPos + BODY + i * rowHeight());
            button.setHeight(rowHeight());
            button.setWidth(rightEdge() - panelRight() - 9);
            if (button.visible) {
                var c = candidates.get(index);
                var description = Component.literal(c.value()).append("  ").append(c.hint());
                if (!description.equals(button.getMessage())) {
                    button.setMessage(description);
                    button.setTooltip(opened.isEmpty() ? net.minecraft.client.gui.components.Tooltip.create(description) : null);
                }
            }
        }
    }

    private static final Pattern PASSWORD_FLAG = Pattern.compile("(?iU)\\s-p\\s+");
    private static final Pattern ADDRESS_TAIL = Pattern.compile("(?iU)(?:^|\\s)(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?:\\s+(?:true|ture|false|t|f)?)?\\s*$");

    private static String maskInline(String full, String visible, int start) {
        if (!BuilderCommand.sensitive(full)) return visible;
        var flag = PASSWORD_FLAG.matcher(full);
        if (!flag.find()) return visible;
        int begin = flag.end();
        var address = ADDRESS_TAIL.matcher(full).region(begin, full.length());
        int end = address.find() && (address.start() > begin || full.substring(begin).strip().contains(" "))
                ? address.start() : full.length();
        int a = Math.max(0, begin - start), b = Math.min(visible.length(), end - start);
        return a >= b ? visible : visible.substring(0, a) + "*".repeat(b-a) + visible.substring(b);
    }

    private void sendView() {
        if (activePage.isEmpty() || !activePage.equals(menu.pageId) || menu.passwordPrompt || authOutput != null
                || input != null && BuilderCommand.sensitive(input.getValue())
                || !opened.equals(menu.fileName) || input == null || minecraft == null || minecraft.getConnection() == null) return;
        var view = new com.covalent.ifn.net.ShellViewPayload(menu.containerId, activePage, opened,
                input.getValue(), opened.isEmpty() ? "" : editor.value(),
                opened.isEmpty() ? input.getCursorPosition() : editor.cursor(), topLine, outputScroll);
        if (!view.equals(lastView)) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(view);
            lastView = view;
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (minecraft.player != null && minecraft.player.tickCount % 10 == 0) sendView();
    }

    @Override
    public void onClose() {
        sendView();
        super.onClose();
    }

    @Override
    public void removed() {
        sendView();
        super.removed();
    }

    private void showCaret() {
        if (editor.replacing) return;
        int line = editor.getLineAtCursor();
        topLine = Math.clamp(topLine, Math.max(0, line - rows() + 1), line);
    }

    private static void inset(GuiGraphics g, int x, int y, int right, int bottom) {
        g.fill(x, y, right, bottom, 0xff4e4555);
        g.fill(x + 1, y + 1, right, bottom, 0xfff4eaf9);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, GRAPHITE);
    }

    @Override
    public void drawBG(GuiGraphics g, int x, int y, int mx, int my, float partial) {
        BackgroundGenerator.draw(imageWidth, imageHeight, g, x, y);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        inset(g, INSET, 21, panelRight(), promptTop() - 3);
        g.fill(INSET + 1, 22, panelRight() - 1, BODY - 3, HEADER);
        g.fill(INSET + 1, BODY - 3, panelRight() - 1, BODY - 2, 0xff765773);
        inset(g, INSET, promptTop(), panelRight(), imageHeight - INSET);
        if (wide()) {
            inset(g, panelRight() + 4, 21, imageWidth - INSET, imageHeight - INSET);
            g.fill(panelRight() + 5, 22, imageWidth - INSET - 1, BODY - 3, HEADER);
        }
        g.pose().popPose();
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mx, int my) {
        boolean editing = !opened.isEmpty();
        String state = label(menu.passwordPrompt ? "password" : menu.wireless() ?
                (menu.remoteConnected ? "remote" : "wireless") : "local").getString();
        if (menu.restricted() && !menu.passwordPrompt) state = label(menu.offline() ? "off" : "maintenance").getString();
        int statusWidth = Math.min(imageWidth / 2, font.width(state));
        state = font.plainSubstrByWidth(state, statusWidth);
        g.fill(INSET + 1, 7, INSET + 4, 17, 0xff73482b);
        g.fill(INSET + 1, 7, INSET + 3, 16, ORANGE);
        g.drawString(font, "LoomShell", INSET + 8, 8, 0xff34303e, false);
        g.drawString(font, state, imageWidth - INSET - font.width(state), 8, menu.restricted() ? 0xff902e18 : 0xff504659, false);

        String caption = menu.restricted() ? menu.hardwareCode + "   err " + menu.hardwareCode : editing ? opened : label("output").getString();
        if (vim != null) caption = (modified() ? "Vim [+]  " : "Vim  ") + caption;
        if (search == Search.CLOSED) g.drawString(font, font.plainSubstrByWidth(caption, textWidth()), textX(), 24, menu.restricted() ? ORANGE : LIGHT, false);
        if (editing) drawEditor(g);
        else {
            drawConsole(g);
            String prompt=menu.prompt();
            String visible=prompt;
            if (font.width(prompt)>textWidth()) {
                int budget=Math.max(0,textWidth()-font.width("…"));
                String head=font.plainSubstrByWidth(menu.identity,budget/2);
                visible=head+"…"+font.plainSubstrByWidth(prompt,budget-font.width(head),true);
                if (mx>=offsetX+textX() && mx<offsetX+panelRight() && my>=offsetY+promptTop() && my<offsetY+promptY()+4)
                    setTooltipForNextRenderPass(Component.literal(prompt));
            }
            g.drawString(font, visible, textX(), promptTop() + 4, PURPLE, false);
            g.drawString(font, ">", textX(), promptY() + 6, ORANGE, false);
        }
        if (search != Search.CLOSED) {
            g.fill(textX(), promptTop() + 1, panelRight() - 3, imageHeight - INSET - 1, GRAPHITE);
            String hint = label(search == Search.REPLACE ? "replace_keys" : "find_keys").getString();
            g.drawString(font, font.plainSubstrByWidth(searchMessage + "  " + hint, textWidth()), textX(), opened.isEmpty() ? promptTop() + 3 : promptY() + 5, ORANGE, false);
        } else if (!wide() && explicit && !candidates.isEmpty()) {
            String choice = candidates.get(selected).value();
            g.fill(textX(), 22, panelRight() - 2, BODY - 3, HEADER);
            g.drawString(font, font.plainSubstrByWidth(choice + "  " + candidates.get(selected).hint().getString(), textWidth()), textX(), 24, ORANGE, false);
        }
        if (wide()) drawSidebar(g);
    }

    private void drawConsole(GuiGraphics g) {
        int width = textWidth();
        if (wrappedWidth != width || !menu.output.equals(wrappedOutput)) {
            wrappedOutput = menu.output;
            wrappedWidth = width;
            outputLines.clear();
            for (String line : displayText(wrappedOutput).split("\n", -1)) {
                if (line.isEmpty()) {
                    outputLines.add(FormattedCharSequence.EMPTY);
                } else {
                    boolean warning = line.startsWith("IFN-") || line.startsWith("E_") || line.startsWith("WAIT_") || line.startsWith("NO VOLUME");
                    var text = Component.literal(line);
                    if (warning) text.withColor(ORANGE & 0xffffff);
                    outputLines.addAll(font.split(text, width));
                }
            }
        }
        outputScroll = Math.clamp(outputScroll, 0, Math.max(0, outputLines.size() - rows()));
        int end = outputLines.size() - outputScroll;
        int first = Math.max(0, end - rows());
        for (int i = first; i < end; i++) {
            if (search == Search.FIND && i == matchRow) g.fill(textX(), BODY + (i - first) * ROW - 1,
                    panelRight() - 5, BODY + (i - first + 1) * ROW - 1, 0xff5b4766);
            g.drawString(font, outputLines.get(i), textX(), BODY + (i - first) * ROW, LIGHT, false);
        }
        drawScroll(g, first, outputLines.size());
    }

    private void drawScroll(GuiGraphics g, int first, int total) {
        if (total <= rows()) return;
        int right = panelRight() - 3;
        int height = rows() * ROW;
        int thumb = Math.max(4, height * rows() / total);
        int y = BODY + (height - thumb) * first / (total - rows());
        g.fill(right - 1, BODY, right, BODY + height, HEADER);
        g.fill(right - 2, y, right, y + thumb, PURPLE);
    }

    private void drawEditor(GuiGraphics g) {
        String source = editor.value();
        int cursorLine = editor.getLineAtCursor();
        boolean visual = vim != null && vim.visual();
        int selectionStart = visual ? vim.selectionStart() : editor.selectionStart();
        int selectionEnd = visual ? vim.selectionEnd() : editor.selectionEnd();
        int x = textX() + GUTTER;
        topLine = Math.clamp(topLine, 0, Math.max(0, editor.getLineCount() - rows()));
        for (int line = topLine; line < Math.min(editor.getLineCount(), topLine + rows()); line++) {
            int begin = editor.begin(line), end = editor.end(line);
            int sourceLine = editor.sourceLine(begin);
            int y = BODY + (line - topLine) * ROW;
            if (line == cursorLine) g.fill(INSET + 1, y - 1, panelRight() - 5, y + 9, HEADER);
            if (begin == editor.lineStarts[sourceLine]) {
                String number = Integer.toString(sourceLine + 1);
                g.drawString(font, number, x - 4 - font.width(number), y, line == cursorLine ? ORANGE : MUTED, false);
            }
            int selA = Math.max(begin, selectionStart), selB = Math.min(end, selectionEnd);
            if (visual && vim.visualLines() && selectionStart <= begin && selectionEnd >= end)
                g.fill(x, y, panelRight() - 5, y + 9, 0xff5b4766);
            else if (selA < selB) g.fill(x + font.width(source.substring(begin, selA)), y,
                    x + font.width(source.substring(begin, selB)), y + 9, 0xff5b4766);
            int dx = x;
            for (Token token : editor.highlights.get(sourceLine)) {
                if (token.end() <= begin) continue;
                if (token.begin() >= end) break;
                String text = source.substring(Math.max(begin, token.begin()), Math.min(end, token.end()));
                g.drawString(font, text, dx, y, token.color(), false);
                dx += font.width(text);
            }
            if (line == cursorLine) {
                int caret = x + font.width(source.substring(begin, Math.min(editor.cursor(), end)));
                if (vim != null && !vim.inserting()) {
                    int pos = editor.cursor();
                    int width = pos < end ? font.width(source.substring(pos, source.offsetByCodePoints(pos, 1))) : 5;
                    g.fill(caret, y + 7, caret + Math.max(width, 3), y + 9, ORANGE);
                } else g.vLine(caret, y - 1, y + 8, ORANGE);
            }
        }
        drawScroll(g, topLine, editor.getLineCount());
        if (vim != null) {
            String status = vimStatus();
            g.drawString(font, font.plainSubstrByWidth(status, textWidth(), vim.prompting()), textX(), promptY() + 6, ORANGE, false);
            return;
        }
        String message = lastOutputLine();
        String shortcuts = font.plainSubstrByWidth(label("edit_keys").getString(), textWidth());
        int available = textWidth() - font.width(shortcuts) - 8;
        g.drawString(font, shortcuts, textX(), promptY() + 6, ORANGE, false);
        if (available > 8) {
            g.drawString(font, font.plainSubstrByWidth(message, available),
                    textX() + font.width(shortcuts) + 8, promptY() + 6, LIGHT, false);
        }
    }

    private boolean modified() { return !editor.value().equals(diskDisplayText); }
    private String lastOutputLine() { return menu.output.substring(menu.output.lastIndexOf('\n') + 1); }

    private String vimStatus() {
        if (writing) return label("vim.writing").getString();
        if (vim.prompting()) return vim.prompt() + "_";
        if (!vim.message().isEmpty()) return label(vim.message()).getString();
        if (!vimFeedback.isEmpty()) return vimFeedback;
        if (vim.visual()) return (vim.visualLines() ? "V-LINE  " : "VISUAL  ") + vim.pending() + label("vim.visual").getString();
        if (!vim.pending().isEmpty()) return "NORMAL  " + vim.pending();
        return label(vim.inserting() ? "vim.insert" : "vim.normal").getString();
    }

    private void drawSidebar(GuiGraphics g) {
        int x = panelRight() + 9;
        boolean editing = !opened.isEmpty();
        if (vim != null && !vim.inserting()) {
            g.drawString(font, label("vim.keys"), x, 24, LIGHT, false);
            int row = BODY;
            for (var line : font.split(label("vim.help"), rightEdge() - x)) {
                if (row + ROW > imageHeight - INSET) break;
                g.drawString(font, line, x, row, MUTED, false);
                row += ROW;
            }
            return;
        }
        boolean quick = opened.isEmpty() && input.getValue().isBlank();
        String heading = menu.passwordPrompt ? "session" : search != Search.CLOSED ? "find" : quick ? "shortcuts" : "completions";
        g.drawString(font, label(heading), x, 24, LIGHT, false);
        int y = BODY + Math.min(candidateLimit(), candidates.size() - firstCandidate()) * 23 + 4;
        if (editing) {
            y = detailTop();
            g.hLine(x, rightEdge(), y - 2, 0xff765773);
            if (nano == null || search != Search.CLOSED) return;
            var choice = candidates.isEmpty() ? null : candidates.get(selected);
            var ctx = nano.preview;
            if (ctx.mode() == NanoCompletion.Mode.DEVICE || ctx.mode() == NanoCompletion.Mode.FACE || ctx.mode() == NanoCompletion.Mode.SLOT) {
                String value = choice == null || ctx != nano.context ? ctx.prefix() : choice.value();
                String selector = ctx.mode() == NanoCompletion.Mode.DEVICE ? value : ctx.selector();
                var device = snapshot.devices().stream().filter(d -> NanoDevicePreview.matches(d, selector)).findFirst().orElse(null);
                if (device != null && (ctx.mode() == NanoCompletion.Mode.DEVICE || snapshot.devices().size()==1)) {
                    preview.draw(g, font, x, y, rightEdge(), imageHeight - INSET - 3, leftPos, topPos, device, snapshot, ctx, value);
                    return;
                }
            }
            Component description = choice == null ? help("idle") : choice.hint();
            for (var line : font.split(description, rightEdge() - x)) {
                if (y + ROW > imageHeight - INSET) break;
                g.drawString(font, line, x, y + 2, LIGHT, false);
                y += ROW;
            }
        } else if (menu.passwordPrompt) {
            for (var line : font.split(label("hidden_input"), 94)) {
                g.drawString(font, line, x, y, MUTED, false);
                y += ROW;
            }
        } else if (quick && !menu.paths.isBlank() && y + 2 * ROW < imageHeight - INSET) {
            g.drawString(font, label("paths"), x, y, PURPLE, false);
            for (String path : menu.paths.split("\\n")) {
                y += ROW;
                if (y + ROW > imageHeight - INSET) break;
                g.drawString(font, font.plainSubstrByWidth(path, 98), x, y, LIGHT, false);
            }
        }
    }

    private void refreshCandidates() {
        if (menu.passwordPrompt || search != Search.CLOSED || vim != null && !vim.inserting()
                || opened.isEmpty() && BuilderCommand.sensitive(input.getValue()) && PASSWORD_FLAG.matcher(input.getValue()).find()) {
            query("");
            candidates = List.of();
            selected = 0;
            lastContext = null;
            explicit = false;
            return;
        }
        syncMpmHelp();
        boolean editing = !opened.isEmpty();
        String text = editing ? editor.value() : input.getValue();
        int cursor = editing ? editor.cursor() : input.getCursorPosition();
        var context = new CompletionContext(text, cursor, opened, menu.paths, menu.directory, menu.knownHosts,
                menu.mpmHelp, menu.hardwareCode, menu.remoteConnected, explicit);
        if (editing) {
            refreshNano(context);
            return;
        }
        if (context.equals(lastContext)) return;
        lastContext = context;
        selected = 0;
        var word = EditorText.word(text, cursor);
        tokenStart = word.start();
        tokenEnd = word.end();
        String prefix = word.prefix();
        String before = text.substring(0, tokenStart).strip();
        boolean local = !menu.wireless() || menu.remoteConnected;
        if (text.isBlank()) {
            candidates = (local ? menu.restricted() ? menu.commands() : COMMAND_KEYS : List.of("ssh", "ping", "resolve", "err")).stream()
                    .map(v -> new Candidate(v, label("cmd." + v.split(" ")[0]))).toList();
            return;
        }
        var choices = new ArrayList<String>();
        String verb = before.split("\\s+", 2)[0].toLowerCase(java.util.Locale.ROOT);
        char operator = 0;
        if (local && !menu.restricted() && (LoomTextCommands.supports(verb) || LoomTextCommands.program(verb))) {
            var completion = LoomTextCommands.completion(before);
            operator = completion.operator();
            before = completion.stage();
            verb = before.split("\\s+", 2)[0].toLowerCase(java.util.Locale.ROOT);
        }
        boolean command = before.isEmpty() || operator == '|' || before.equalsIgnoreCase("which");
        String category = "symbol";
        if (operator == '|') {
            choices.addAll(LoomTextCommands.FILTERS);
            choices.addAll(LoomTextCommands.UTILITIES);
            choices.add("run");
        } else if (command) {
            if (local) {
                choices.addAll(menu.commands());
                if (!menu.restricted()) choices.addAll(LoomTextCommands.UTILITIES);
                if (menu.domainTerminal() && menu.restricted()) choices.add("cd");
                choices.addAll(menu.mpmTools.lines().toList());
                if (prefix.startsWith("@")) {
                    var packages = new ArrayList<>(mpmHelp.keySet());
                    menu.mpmTools.lines().forEach(tool -> {
                        int dot = tool.indexOf('.');
                        int index = packages.indexOf(tool.substring(0, dot)) + 1;
                        if (index > 0) choices.add("@" + index + tool.substring(dot));
                    });
                }
            }
            if (menu.wireless() && !menu.remoteConnected) choices.addAll(List.of("ssh", "ping", "resolve", "err"));
            if (menu.remoteConnected) choices.add("exit");
        } else {
            if (verb.equals("err")) {
                category = "fault";
                for (var fault : com.covalent.ifn.loom.LoomFault.values()) choices.add(fault.code);
            } else if (verb.equals("service") && local && menu.commands().contains(verb)
                    && before.split("\\s+").length < 3) {
                if (before.equalsIgnoreCase(verb)) choices.addAll(List.of("list","start","stop","restart","enable","disable","remove"));
                else if (!before.equalsIgnoreCase("service list") && !before.equalsIgnoreCase("service remove")) choices.addAll(List.of("network","storage","sshd","httpd","gitd","dfsd"));
            } else if (verb.equals("lsc") && local && menu.commands().contains(verb) && before.split("\\s+").length == 2) {
                choices.add("-o");
            } else if ((operator == '>' || LoomTextCommands.FILTERS.contains(verb) || LoomTextCommands.UTILITIES.contains(verb)
                    || LoomFileCommands.READ.contains(verb) || LoomFileCommands.WRITE.contains(verb)
                    || List.of("cd","cat","nano","vim","run","deps","unpublish","lsc","legacy","check","js","sfm","sh").contains(verb)
                    || before.startsWith("service enable ") || before.startsWith("display load ")) && local && (menu.commands().contains(verb) || !menu.restricted() && LoomTextCommands.program(verb))) {
                category = "path";
                choices.addAll(SYSTEM_PATHS);
                String base = menu.directory.equals("/") ? "/" : menu.directory + "/";
                for (String path : menu.paths.split("\\n")) if (!path.isBlank()) {
                    choices.add(path);
                    if (path.startsWith(base)) choices.add(path.substring(base.length()));
                }
                if (operator == 0 && before.equalsIgnoreCase("sh")) choices.removeIf(path -> !path.endsWith(".sh"));
                if (operator == 0 && before.equalsIgnoreCase("run")) {
                    category = "program";
                    for (String name : LoomTextCommands.UTILITIES) {
                        choices.add(name);
                        choices.add(name.substring(0, name.length() - 4));
                    }
                } else if (operator == 0 && verb.equals("run") && LoomTextCommands.suggestPublish(text.substring(0, tokenStart))) {
                    choices.add("publish");
                    category = "runarg";
                }
            } else if (before.equalsIgnoreCase(verb) && List.of("firewall", "route", "tunnel").contains(verb)) {
                choices.addAll(verb.equals("firewall") ? List.of("list","allow","deny") : List.of("list","add","del"));
            } else if (verb.equals("display") && local && !menu.restricted() && before.equalsIgnoreCase(verb)) {
                choices.addAll(List.of("list","info","select","write","load","clear","help"));
            } else if (verb.equals("io/auto") && local && !menu.restricted() && before.equalsIgnoreCase(verb)) {
                choices.add("-u root -p");
            } else if (verb.equals("mpm") && local && !menu.restricted()) {
                if (before.equalsIgnoreCase(verb)) choices.addAll(List.of("index","list","info","import","tools"));
                else if (before.equalsIgnoreCase("mpm info") || before.equalsIgnoreCase("mpm import")) {
                    choices.addAll(mpmHelp.keySet());
                    for (int i=1; i<=mpmHelp.size(); i++) choices.add("@" + i);
                    category = "mpm_package";
                }
            }
            else if (verb.equals("env")) choices.addAll(List.of("get","set","unset","list"));
            else if (verb.equals("print")) choices.addAll(LoomBuiltins.NAMES);
            else if (verb.equals("ssh") || verb.equals("ping")) {
                category = "host";
                for (String host : menu.knownHosts.split("\\n")) if (!host.isBlank())
                    choices.add(prefix.startsWith("root@") && verb.equals("ssh") ? "root@" + host : host);
            }
        }
        final String hint = category;
        candidates = choices.stream().filter(v -> !v.isBlank() && (command
                        ? v.regionMatches(true, 0, prefix, 0, prefix.length()) : v.startsWith(prefix)))
                .distinct().sorted().limit(128).map(v -> {
                    Component detail;
                    if ((command || hint.equals("program")) && LoomTextCommands.UTILITIES.contains(v)) detail = label("cmd." + v);
                    else if (hint.equals("program") && LoomTextCommands.UTILITIES.contains(v + ".exl")) detail = label("cmd." + v + ".exl");
                    else if (hint.equals("runarg") && v.equals("publish")) detail = help("shell.publish");
                    else if (hint.equals("runarg") || hint.equals("program")) detail = label("path");
                    else if (command && v.contains(".")) {
                        int dot = v.indexOf('.');
                        String pkg = v.substring(0, dot);
                        if (pkg.startsWith("@")) pkg = new ArrayList<>(mpmHelp.keySet()).get(Integer.parseInt(pkg.substring(1))-1);
                        detail = Component.literal(mpmHelp.getOrDefault(pkg, Map.of()).getOrDefault(v.substring(dot+1), v));
                    } else if (LoomBuiltins.NAMES.contains(v)) detail = help(v);
                    else if (hint.equals("fault")) detail = Component.translatable("shell.ifn.fault." + v.substring(4));
                    else if (!command && hint.equals("symbol")) detail = help("shell." + v);
                    else detail = label(command ? "cmd." + v : hint);
                    return new Candidate(v, detail);
                }).toList();
    }

    private void resetPreview() {
        nano = null;
        preview.clear();
        lastContext = null;
        slotPage = 0;
        query("");
        snapshot = EditorDeviceInfo.EMPTY;
        lastSnapshot = "";
    }

    private void query(String request) {
        if (!deviceQuery.equals(request)) {
            deviceQuery = request;
            menu.previewDevices(request);
        }
    }

    private void refreshNano(CompletionContext context) {
        boolean changed = !context.equals(lastContext);
        boolean received = !lastSnapshot.equals(menu.editorDevices);
        if (!changed && !received) return;
        String previous = !changed && selected < candidates.size() ? candidates.get(selected).value() : "";
        if (changed) {
            var old = nano == null ? null : nano.context;
            nano = new NanoCompletion(context.text(), context.cursor());
            var ctx = nano.context;
            if (!ctx.equals(old)) {
                slotPage = 0;
                if (ctx.mode() == NanoCompletion.Mode.SLOT && !ctx.prefix().isEmpty()) {
                    try { slotPage = Math.clamp(Integer.parseInt(ctx.prefix()), 0, 65535) / EditorDeviceInfo.PAGE; }
                    catch (NumberFormatException ignored) {}
                }
            }
            tokenStart = ctx.start();
            tokenEnd = ctx.end();
            ctx = nano.preview;
            String request = switch (ctx.mode()) {
                case DEVICE -> ctx.prefix() + "\t\t0";
                case FACE -> ctx.selector().isEmpty() ? "" : ctx.selector() + "\tmodel\t0";
                case SLOT -> ctx.selector().isEmpty() ? "" : ctx.selector() + "\t" + ctx.face() + "\t" + slotPage * EditorDeviceInfo.PAGE;
                default -> "";
            };
            query(request);
        }
        lastSnapshot = menu.editorDevices;
        snapshot = lastSnapshot.isEmpty() ? EditorDeviceInfo.EMPTY : EditorDeviceInfo.JSON.fromJson(lastSnapshot, EditorDeviceInfo.class);
        if (!snapshot.request().equals(deviceQuery)) snapshot = EditorDeviceInfo.EMPTY;
        var paths = new ArrayList<>(SYSTEM_PATHS);
        paths.addAll(menu.paths.lines().toList());
        paths.addAll(menu.mpmLibraries.lines().toList());
        candidates = nano.choices(KEYWORDS, paths, snapshot, explicit, mpmHelp).stream()
                .map(c -> new Candidate(c.value(), c.detail().isBlank() ? help(c.help()) : help(c.help()).append("\n").append(c.detail()))).toList();
        selected = 0;
        for (int i = 0; i < candidates.size(); i++) if (candidates.get(i).value().equals(previous)) selected = i;
        lastContext = context;
    }

    private void accept(int index) {
        refreshCandidates();
        if (index < 0 || index >= candidates.size()) return;
        insertCompletion(candidates.get(index).value());
    }

    private void insertCompletion(String value) {
        if (vim != null && !vim.inserting()) return;
        if (opened.isEmpty()) {
            if (!input.getValue().substring(0, tokenStart).isBlank()) value = EditorText.shellPath(value);
            if (!EditorText.fits(input.getValue().length(), tokenEnd - tokenStart, value, 512)
                    || !net.minecraft.util.StringUtil.filterText(value).equals(value)) return;
            input.moveCursorTo(tokenStart, false);
            input.moveCursorTo(tokenEnd, true);
            input.insertText(value);
            setFocused(input);
        } else {
            boolean quotedArgument = nano != null && (nano.context.mode() == NanoCompletion.Mode.DEVICE
                    || nano.context.mode() == NanoCompletion.Mode.FACE);
            char preceding = tokenStart == 0 ? 0 : editor.value().charAt(tokenStart - 1);
            boolean quoted = preceding == '"' || preceding == '\'';
            boolean enclose = quotedArgument && !quoted;
            if (enclose) value = "\"" + EditorText.literal(value, '"') + "\"";
            else if (quoted && (quotedArgument || nano != null && nano.context.mode() == NanoCompletion.Mode.PATH))
                value = EditorText.literal(value, preceding);
            if (!EditorText.fits(editor.value().length(), tokenEnd - tokenStart, value, editor.characterLimit())) return;
            editor.selectRange(tokenStart, tokenEnd);
            editor.insertText(value);
            if (enclose) editor.seekCursor(Whence.RELATIVE, -1);
            setFocused(null);
        }
        explicit = false;
        lastContext = null;
    }

    private void openSearch(Search mode) {
        search = mode;
        searchMessage = "";
        consoleMatch = matchRow = -1;
        var selection = opened.isEmpty() ? input.getHighlighted()
                : editor.value().substring(editor.selectionStart(), editor.selectionEnd());
        if (!selection.isEmpty() && !selection.contains("\n")) findBox.setValue(selection);
        layoutSearch();
        findBox.moveCursorToStart(false);
        findBox.moveCursorToEnd(true);
        input.visible = opened.isEmpty() && mode == Search.REPLACE;
    }

    private void closeSearch() {
        search = Search.CLOSED;
        layoutSearch();
        input.visible = opened.isEmpty();
        setFocused(input.visible ? input : null);
    }

    private boolean findMatch(boolean reverse) {
        String query = findBox.getValue();
        if (query.isEmpty()) { searchMessage = label("find").getString(); return false; }
        boolean console = opened.isEmpty() && search == Search.FIND;
        String text = console ? displayText(menu.output) : opened.isEmpty() ? input.getValue() : editor.value();
        int start;
        if (console) start = consoleMatch < 0 ? (reverse ? text.length() : 0) : consoleMatch + (reverse ? -1 : 1);
        else if (opened.isEmpty()) start = reverse ? input.getCursorPosition() - input.getHighlighted().length() - 1
                : input.getCursorPosition();
        else start = reverse ? editor.selectionStart() - 1 : editor.selectionEnd();
        int pos = reverse ? text.lastIndexOf(query, start) : text.indexOf(query, start);
        if (pos < 0) pos = reverse ? text.lastIndexOf(query) : text.indexOf(query);
        if (pos < 0) {
            searchMessage = label("no_match").getString();
            consoleMatch = matchRow = -1;
            return false;
        }
        searchMessage = label("found").getString();
        if (console) {
            consoleMatch = pos;
            String[] lines = text.substring(0, pos).split("\n", -1);
            matchRow = 0;
            for (int i = 0; i < lines.length - 1; i++)
                matchRow += Math.max(1, font.split(Component.literal(lines[i]), textWidth()).size());
            int lineStart = pos - lines[lines.length - 1].length(), end = text.indexOf('\n', pos);
            String line = text.substring(lineStart, end < 0 ? text.length() : end);
            for (var wrapped : font.getSplitter().splitLines(line, textWidth(), Style.EMPTY)) {
                int width = wrapped.getString().length();
                if (lineStart + width > pos) break;
                lineStart += width;
                while (lineStart < pos && text.charAt(lineStart) == ' ') lineStart++;
                matchRow++;
            }
            outputScroll = Math.max(0, outputLines.size() - rows() / 2 - matchRow - 1);
        } else if (opened.isEmpty()) {
            input.moveCursorTo(pos, false);
            input.moveCursorTo(pos + query.length(), true);
        } else editor.selectRange(pos, pos + query.length());
        return true;
    }

    private void replaceMatch() {
        String query = findBox.getValue(), replacement = replaceBox.getValue();
        String text = opened.isEmpty() ? input.getValue() : editor.value();
        String selection = opened.isEmpty() ? input.getHighlighted() : text.substring(editor.selectionStart(), editor.selectionEnd());
        if (query.isEmpty() || !query.equals(selection) && !findMatch(false)) return;
        if ((long) text.length() - query.length() + replacement.length() > (opened.isEmpty() ? 512 : editor.characterLimit())) {
            searchMessage = label("too_long").getString();
            return;
        }
        if (opened.isEmpty()) input.insertText(replacement);
        else editor.insertText(replacement);
        if (findMatch(false)) searchMessage = label("replaced").getString();
        else searchMessage = label("replaced_last").getString();
    }

    private void perform(VimEditor.Action action) {
        if (action == VimEditor.Action.NONE || writing || closing) return;
        if (action == VimEditor.Action.QUIT) {
            closing = true;
            menu.leaveEditor();
            return;
        }
        sendView();
        boolean quit = action == VimEditor.Action.WRITE_QUIT;
        writing = menu.saveText(textToSave(), quit);
        closing = writing && quit;
        if (!writing) vimFeedback = lastOutputLine();
    }

    private boolean vimKey(int key, boolean ctrl, boolean enter) {
        if (closing) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE || ctrl && key == GLFW.GLFW_KEY_LEFT_BRACKET) {
            explicit = false;
            vimFeedback = "";
            vim.escape();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_S && !vim.prompting()) {
            perform(VimEditor.Action.WRITE);
            return true;
        }
        if (vim.inserting()) return false;
        vimFeedback = "";
        if (enter) perform(vim.enter(modified()));
        else if (key == GLFW.GLFW_KEY_BACKSPACE) vim.backspace();
        else if (ctrl && key == GLFW.GLFW_KEY_R) vim.redo();
        else if (!vim.prompting()) {
            switch (key) {
                case GLFW.GLFW_KEY_LEFT -> vim.type('h');
                case GLFW.GLFW_KEY_RIGHT -> vim.type('l');
                case GLFW.GLFW_KEY_DOWN -> vim.type('j');
                case GLFW.GLFW_KEY_UP -> vim.type('k');
                case GLFW.GLFW_KEY_HOME -> vim.type('0');
                case GLFW.GLFW_KEY_END -> vim.type('$');
                case GLFW.GLFW_KEY_DELETE -> vim.type('x');
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        typed.clear();
        boolean ctrl = hasControlDown() || (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        if (menu.passwordPrompt && ctrl && key == GLFW.GLFW_KEY_C) {
            input.setValue("");
            menu.cancelPassword();
            return true;
        }
        if (vim != null && search == Search.CLOSED && vimKey(key, ctrl, enter)) return true;
        if (!menu.passwordPrompt && ctrl && (key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_H)) {
            openSearch(key == GLFW.GLFW_KEY_F ? Search.FIND : Search.REPLACE);
            return true;
        }
        if (menu.passwordPrompt && search != Search.CLOSED) closeSearch();
        if (search != Search.CLOSED) {
            if (key == GLFW.GLFW_KEY_ESCAPE) closeSearch();
            else if (key == GLFW.GLFW_KEY_TAB && replaceBox.visible) setFocused(findBox.isFocused() ? replaceBox : findBox);
            else if (enter || key == GLFW.GLFW_KEY_F3) {
                if (enter && replaceBox.isFocused()) replaceMatch();
                else findMatch(hasShiftDown());
            } else if (getFocused() instanceof EditBox box && box != input) box.keyPressed(key, scan, modifiers);
            return true;
        }
        if (!menu.passwordPrompt && ctrl && key == GLFW.GLFW_KEY_SPACE) {
            explicit = true;
            refreshCandidates();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (explicit) { explicit = false; return true; }
            return super.keyPressed(key, scan, modifiers);
        }
        if (!menu.passwordPrompt && (hasAltDown() || (modifiers & GLFW.GLFW_MOD_ALT) != 0)
                && key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            refreshCandidates();
            int row = key - GLFW.GLFW_KEY_1;
            if (row < candidateLimit()) accept(firstCandidate() + row);
            return true;
        }
        if ((explicit || !opened.isEmpty() && !enter && !hasShiftDown() && !ctrl) && (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP || enter)) {
            refreshCandidates();
            if (!candidates.isEmpty()) {
                if (enter) accept(selected);
                else selected = Math.floorMod(selected + (key == GLFW.GLFW_KEY_UP ? -1 : 1), candidates.size());
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            if (!menu.passwordPrompt) { refreshCandidates(); accept(selected); }
            return true;
        }
        if (!opened.isEmpty()) {
            if (ctrl && key == GLFW.GLFW_KEY_S) { menu.saveText(textToSave()); return true; }
            if (ctrl && key == GLFW.GLFW_KEY_X && editor.selectionStart() == editor.selectionEnd()) {
                if (vim == null) menu.leaveEditor();
                return true;
            }
            boolean handled = editor.keyPressed(key);
            if (handled) showCaret();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            String line = input.getValue();
            if (!line.isBlank()) {
                history = menu.passwordPrompt || BuilderCommand.sensitive(line) ? "" : line;
                if (!menu.passwordPrompt) {
                    var verb = line.strip().split("\\s+", 2)[0];
                    authOutput = verb.equalsIgnoreCase("passwd") || verb.equalsIgnoreCase("ssh") || BuilderCommand.sensitive(line) ? menu.output : null;
                }
                menu.submit(line);
                input.setValue("");
                outputScroll = 0;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP) {
            if (!menu.passwordPrompt) input.setValue(history);
            return true;
        }
        if ((menu.passwordPrompt || BuilderCommand.sensitive(input.getValue())) && (isCopy(key) || isCut(key))) return true;
        if (!menu.passwordPrompt && ctrl && key == GLFW.GLFW_KEY_C && input.getHighlighted().isEmpty()) {
            menu.submit("cancel");
            return true;
        }
        return input.keyPressed(key, scan, modifiers) || input.isFocused() || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if ((modifiers & GLFW.GLFW_MOD_ALT) != 0 && c >= '1' && c <= '9') return true;
        String text = typed.accept(c);
        if (text.isEmpty()) return true;
        if (search == Search.CLOSED && !opened.isEmpty()) {
            if (closing || !net.minecraft.util.StringUtil.isAllowedChatCharacter(c)) return true;
            vimFeedback = "";
            if (vim != null && !vim.inserting()) text.chars().forEach(unit -> vim.type((char) unit));
            else editor.insertText(text);
            return true;
        }
        if (text.length() == 2 && getFocused() instanceof EditBox box && box.canConsumeInput()) {
            box.insertText(text);
            return true;
        }
        if (search != Search.CLOSED) return getFocused() instanceof EditBox box && box != input && box.charTyped(c, modifiers);
        return super.charTyped(c, modifiers);
    }

    private boolean overText(double mx, double my) {
        return mx >= leftPos + INSET && mx < leftPos + panelRight()
                && my >= topPos + BODY && my < topPos + promptTop() - 3;
    }

    private void pointCaret(double mx, double my, boolean extend) {
        editor.setSelecting(extend);
        int row = Math.clamp((int) Math.floor((my - topPos - BODY) / ROW), 0, rows() - 1);
        editor.seekCursorToPoint(Math.max(0, mx - leftPos - textX() - GUTTER), (topLine + row) * 9);
        editor.setSelecting(false);
    }

    private boolean overPreview(double mx, double my) {
        return search == Search.CLOSED && wide() && !opened.isEmpty() && nano != null && (vim == null || vim.inserting())
                && mx >= leftPos + panelRight() + 9 && mx < leftPos + rightEdge()
                && my >= topPos + detailTop() && my < topPos + imageHeight - INSET;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        super.mouseMoved(mx, my);
        if (opened.isEmpty() || search != Search.CLOSED) return;
        for (int i = 0; i < shortcutButtons.size(); i++) {
            var b = shortcutButtons.get(i);
            if (b.visible && b.isMouseOver(mx, my)) { selected = firstCandidate() + i; break; }
        }
        preview.hover(overPreview(mx, my) ? mx - leftPos : -1, my - topPos);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && overPreview(mx, my)) {
            if (nano.context.mode() == NanoCompletion.Mode.SLOT) {
                int index = preview.hit(mx - leftPos, my - topPos);
                if (snapshot.request().equals(deviceQuery) && snapshot.cells().stream().anyMatch(c -> c.index() == index))
                    insertCompletion(Integer.toString(index));
            }
            return true;
        }
        if (search == Search.CLOSED && button == 0 && !opened.isEmpty() && overText(mx, my)) {
            pointCaret(mx, my, hasShiftDown());
            if (vim != null && !vim.inserting()) vim.escape();
            return true;
        }
        boolean handled = super.mouseClicked(mx, my, button);
        if (handled && getFocused() instanceof Button clicked && shortcutButtons.contains(clicked))
            setFocused(opened.isEmpty() ? input : null);
        return handled;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && overPreview(mx, my)) { preview.rotate(dx, dy); return true; }
        if (search == Search.CLOSED && button == 0 && !opened.isEmpty() && overText(mx, my)) {
            pointCaret(mx, my, true);
            if (vim != null && !vim.inserting()) vim.escape();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (overPreview(x, y) && vertical != 0) {
            if (nano.context.mode() == NanoCompletion.Mode.SLOT) {
                slotPage = Math.clamp(slotPage - (int)Math.signum(vertical), 0, Math.max(0, (snapshot.slots() - 1) / EditorDeviceInfo.PAGE));
                lastContext = null;
            } else preview.zoom(vertical);
            return true;
        }
        if (wide() && !opened.isEmpty() && !candidates.isEmpty() && x > leftPos + panelRight()
                && x < leftPos + rightEdge() && y >= topPos + BODY && y < topPos + detailTop()) {
            selected = Math.clamp(selected - (int)Math.signum(vertical), 0, candidates.size()-1);
            return true;
        }
        if (overText(x, y) && vertical != 0) {
            int delta = (int) Math.signum(vertical) * 3;
            if (opened.isEmpty()) outputScroll = Math.clamp(outputScroll + delta, 0, Math.max(0, outputLines.size() - rows()));
            else topLine = Math.clamp(topLine - delta, 0, Math.max(0, editor.getLineCount() - rows()));
            return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
}
