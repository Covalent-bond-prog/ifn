import json
import math
from pathlib import Path

from PIL import Image, ImageDraw


TEXTURES = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ifn/textures/block/controller_cover"
TILE = 32
WIDTH = 2 * TILE
PANE = (4, 2, 59, 29)
PERIOD = 24
TCP_LEG = 24
SUPPER_FRAMES = 62


def glass():
    image = Image.new("RGB", (WIDTH, TILE), "#ebe9ee")
    g = ImageDraw.Draw(image)
    g.line((0, 0, 63, 0), fill="#f8f6f7")
    g.line((0, 31, 63, 31), fill="#bab6c4")
    for x in (0, 61):
        g.rectangle((x, 8, x + 2, 9), fill="#64517e")
        g.rectangle((x, 10, x + 2, 11), fill="#b8a7cf")
    g.rounded_rectangle((2, 1, 61, 30), radius=3, fill="#a8a2b4")
    g.rounded_rectangle((3, 1, 60, 30), radius=2, fill="#585164")
    g.rounded_rectangle(PANE, radius=2, fill="#272436")
    g.line((6, 2, 57, 2), fill="#302b40")
    g.line((5, 29, 57, 29), fill="#322c41")
    for y in (9, 16, 23):
        for x in range(8, 58, 4):
            g.point((x, y), fill="#383246")
    for x in (8, 20, 32, 44, 56):
        g.line((x, 3, x, 4), fill="#4d435d")
        g.point((x, 28), fill="#4d435d")
    return image


DUCK = (
    "     yyy  ",
    "    yhyey ",
    "    yyyybb",
    " y  yyyyb ",
    " yy-yyyy  ",
    "  yyywyy  ",
    "   oooo   ",
)
INK = {"y": "#ffc650", "h": "#ffebb2", "e": "#352536", "b": "#ff7630",
       "w": "#e99a3b", "o": "#b86a30", "-": "#ffc650"}


def wave(x, phase):
    return round(17 + 2.8 * math.sin(2 * math.pi * (x / 29 - phase / PERIOD))
                 + 1.3 * math.sin(2 * math.pi * (x / 14.5 - phase / PERIOD)))


def signal(phase):
    frame = Image.new("RGBA", (WIDTH, TILE))
    g = ImageDraw.Draw(frame)
    scan = phase * 56 // PERIOD
    for x in range(4, 60):
        y = wave(x, phase)
        distance = (scan - (x - 4)) % 56
        color = "#ffe2a2" if distance < 3 else "#ffad60" if distance < 8 else "#ff782e"
        g.point((x, y + 1), fill="#a54a31")
        g.point((x, y), fill=color)
    return frame


def sprite(g, x, y, rows, colors):
    for dy, row in enumerate(rows):
        for dx, pixel in enumerate(row):
            if pixel in colors:
                g.point((x + dx, y + dy), fill=colors[pixel])


def crossing(t, frames, width):
    return round(4 - width + (56 + width) * t / (frames - 1))


def duck(g, t, phase):
    x = crossing(t, 40, 10)
    sprite(g, x, wave(x + 5, phase) - len(DUCK), DUCK, INK)
    for trail in (x - 3, x - 5):
        g.point((trail, wave(trail, phase) - 1), fill="#ffa860")


WHALE = (
    "          hhhh   ",
    "        hhccccch ",
    " f  f  cccccccccc",
    " ffff ccccccccecc",
    "  ffcccccccfccccc",
    "   fcccccffccbbbc",
    "     ccffffbbbbb ",
    "       bbbbbbb   ",
)


def whale(g, t, phase):
    x = crossing(t, 48, 17)
    y = wave(x + 10, phase) - 6
    sprite(g, x, y, WHALE, {"h": "#9be8ff", "c": "#4596d9", "f": "#326ab0",
                            "b": "#c4f1f5", "e": "#17283d"})
    age = (t - 13) % 24
    if age < 9:
        height = round(5 * math.sin(math.pi * (age + 1) / 11))
        for side in (-1, 1):
            dx = side * (age // 3)
            g.point((x + 10 + dx, y - height), fill="#a8eeff")
            if age < 4:
                g.line((x + 10, y - 1, x + 10 + dx, y - height), fill="#68bada")


FONT = {
    "T": ("###", ".#.", ".#.", ".#.", ".#."),
    "C": (".##", "#..", "#..", "#..", ".##"),
    "P": ("##.", "#.#", "##.", "#..", "#.."),
    "A": (".#.", "#.#", "###", "#.#", "#.#"),
    "K": ("#.#", "#.#", "##.", "#.#", "#.#"),
    "U": ("#.#", "#.#", "#.#", "#.#", ".#."),
    "D": ("##.", "#.#", "#.#", "#.#", "##."),
}


def letters(g, x, y, word, color):
    for i, char in enumerate(word):
        sprite(g, x + i * 4, y, FONT[char], {"#": color})


def tcp(g, t, phase):
    leg, step = divmod(t, TCP_LEG)
    forward = leg % 2 == 0
    left, right = 5, 47
    progress = min(step, TCP_LEG - 4) / (TCP_LEG - 4)
    if not forward:
        progress = 1 - progress
    x = round(left + (right - left) * progress)
    y = 9 + round(math.sin(phase * math.tau / PERIOD))
    letters(g, x + 1, y, "TCP", "#9cefe2")
    if leg:
        tag = min(45, max(4, x - 1))
        g.rounded_rectangle((tag, y + 6, tag + 14, y + 14), 1, fill="#40364f", outline="#b395cc")
        letters(g, tag + 2, y + 7, "ACK", "#ffe3ac")
        for i in range(leg):
            g.point((tag + 3 + i * 3, y + 13), fill="#ffc256")


def udp(g, t, phase):
    x = crossing(t, 48, 11)
    y = 10 + round(math.sin(phase * math.tau / PERIOD))
    words = ("UDP", "DPU", "DUP", "PDU", "DUP")
    word = words[min(t // 5, len(words) - 1)]
    for i, char in enumerate(word):
        if i == 1 and t >= 24:
            age = t - 24
            if age <= 9:
                tile = Image.new("RGBA", (5, 5))
                letters(ImageDraw.Draw(tile), 1, 0, char, "#ddabff")
                tile = tile.rotate(-90 * ((age // 3) % 4))
                g.bitmap((crossing(24, 48, 11) + 4 + age // 3, 10 + age * 2),
                         tile.getchannel("A"), fill="#ddabff")
        else:
            letters(g, x + 4 * i, y, char, "#d4b1ff")


MUG = (" www ww  ", "wwwwwww  ", " agaaagww", " aggaag w", " aghaag w",
       " aghaagww", " aggaag  ", " aaaaag  ", " ssssss  ")
RICE = ("    rr     ", "  rryvrr   ", " ryrvrory  ", "wwwwwwwwwww",
        " bbbbbbbbw ", "  bbbbbbw  ", "   bbbbw   ", "    www    ")


def supper(g, t, phase):
    x = crossing(t, SUPPER_FRAMES, 25)
    bowl_y = wave(x + 5, phase) - 8
    mug_y = wave(x + 19, phase) - 9
    g.line((x + 9, bowl_y + 5, x + 16, mug_y + 6), fill="#bd956e")
    sprite(g, x, bowl_y, RICE, {"r": "#ffd282", "y": "#ffad43", "v": "#87c56c",
                                "o": "#f7783c", "w": "#dfebeb", "b": "#729ab6"})
    sprite(g, x + 15, mug_y, MUG, {"w": "#fff2cc", "a": "#ffb839", "g": "#d78728",
                                    "h": "#ffdb75", "s": "#edcf92"})
    for i in (0, 1):
        rise = (t + 4 * i) % 8
        g.point((x + 4 + 3 * i + int(rise > 4), bowl_y - 1 - rise // 2), fill="#ac948c")


SCENES = ((duck, 40), (whale, 48), (tcp, 5 * TCP_LEG), (udp, 48), (supper, SUPPER_FRAMES))


def sequence():
    frames = [signal(i) for i in range(PERIOD)]
    timeline = []
    for draw, duration in SCENES:
        for _ in range(3 * PERIOD):
            timeline.append(len(timeline) % PERIOD)
        for t in range(duration):
            phase = len(timeline) % PERIOD
            frame = signal(phase)
            cameo = Image.new("RGBA", frame.size)
            draw(ImageDraw.Draw(cameo), t, phase)
            frame.alpha_composite(cameo.crop((4, 3, 60, 29)), (4, 3))
            timeline.append(len(frames))
            frames.append(frame)
    while len(timeline) % PERIOD:
        timeline.append(len(timeline) % PERIOD)
    return frames, timeline


def main():
    chassis = glass()
    frames, timeline = sequence()
    columns = math.ceil(math.sqrt(len(frames)))
    metadata = {"animation": {"width": TILE, "height": TILE, "frametime": 4,
                              "interpolate": False, "frames": timeline}}
    for tile, number in enumerate((2, 3)):
        box = (tile * TILE, 0, (tile + 1) * TILE, TILE)
        chassis.crop(box).save(TEXTURES / f"front_{number}.png")
        strip = Image.new("RGBA", (columns * TILE, math.ceil(len(frames) / columns) * TILE))
        for i, frame in enumerate(frames):
            strip.paste(frame.crop(box), (i % columns * TILE, i // columns * TILE))
        path = TEXTURES / f"front_{number}_lit.png"
        strip.save(path, optimize=True)
        path.with_suffix(".png.mcmeta").write_text(json.dumps(metadata) + "\n", encoding="utf8")


if __name__ == "__main__":
    main()
