from collections import Counter
from itertools import combinations
import json
from pathlib import Path
import re
import struct


RESOURCES = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = RESOURCES / "assets/ifn"
RECIPES = RESOURCES / "data/ifn/recipe"
OPTIONAL = {
    "ifn:pandora_controller": "oritech",
    "ifn:petrochemical_controller": "immersiveengineering",
    "ifn:lightning_channel_card": "ae2lt",
    "ifn:lightning_processing_controller": "ae2lt",
    "ifn:overload_root": "ae2lt",
    "ifn:overload_terminal": "ae2lt",
    "ifn:wireless_router_overload": "ae2lt",
    "ifn:sequence_lightning": "ae2lt",
    "ifn:sequence_overload": "ae2lt",
    "ifn:sequence_frame": "ae2lt",
    "ifn:sequence_supply": "ae2lt",
    "ifn:sequence_pigmee": "ae2lt",
    "ifn:sequence_universal": "mekanism",
}
LABELS = dict(zip(("alpha", "beta", "gamma", "delta", "epsilon", "omega"), range(1, 7)))


def workshop_model(name, connected=False):
    model = f"ifn:block/{name}"
    state = json.loads((ASSETS / f"blockstates/{name}.json").read_text("utf8"))
    item = json.loads((ASSETS / f"models/item/{name}.json").read_text("utf8"))
    assert item["parent"] == model, name
    assert state["variants"][""]["model"] == (model + "_connected" if connected else model), name
    return json.loads((ASSETS / f"models/block/{name}.json").read_text("utf8"))


def png_size(path):
    with path.open("rb") as stream:
        header = stream.read(24)
    assert len(header) == 24 and header.startswith(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"), path
    width, height = struct.unpack(">II", header[16:])
    assert width and height, path
    return width, height


def workshop_faces(name):
    model = workshop_model(name)
    if model.get("parent") == "ifn:block/workshop/ceiling_light":
        base = json.loads((ASSETS / "models/block/workshop/ceiling_light.json").read_text("utf8"))
        model["elements"] = base["elements"]
        model["textures"] = {**base["textures"], **model["textures"]}
    assert model.get("elements"), f"{name} has no modeled faces"
    for element in model["elements"]:
        for side, face in element["faces"].items():
            texture = face["texture"]
            seen = set()
            while texture.startswith("#"):
                assert texture not in seen, (name, texture)
                seen.add(texture)
                texture = model["textures"][texture[1:]]
            assert texture.startswith("ifn:"), (name, texture)
            path = ASSETS / f"textures/{texture[4:]}.png"
            assert path.is_file(), path
            yield side, face, path


def check_workshop():
    walls = ("shielded", "soundproof", "reinforced", "cleanroom", "pressure", "sealed_pressure", "heatproof")
    textures = set()
    for kind in walls:
        name = f"{kind}_wall"
        assert workshop_model(name, connected=True)["textures"]["all"] == f"ifn:block/{name}", name
        path = ASSETS / f"textures/block/{name}.png"
        width, height = png_size(path)
        assert width == height, path
        textures.add(path.read_bytes())

        model = json.loads((ASSETS / f"models/block/{name}_connected.json").read_text("utf8"))
        assert model["parent"] == f"ifn:block/{name}" and model["loader"] == "ifn:workshop_wall", name
        assert model["textures"]["edges"] == f"ifn:block/workshop/{name}_edges", name
        atlas = ASSETS / f"textures/block/workshop/{name}_edges.png"
        width, height = png_size(atlas)
        assert width == height and width % 4 == 0, atlas
    assert len(textures) == len(walls), "Duplicate workshop wall textures"

    lamps = ("workshop_light", "workshop_strip_light", "workshop_grid_light",
             "workshop_ring_light", "workshop_ray_light")
    lenses = set()
    for lamp in lamps:
        faces = list(workshop_faces(lamp))
        lit = {path for side, face, path in faces
               if side == "down" and face.get("neoforge_data", {}).get("block_light") == 15}
        assert lit, f"{lamp} has no luminous underside"
        lenses.add(tuple(sorted(path.read_bytes() for path in lit)))
    assert len(lenses) == len(lamps), "Duplicate ceiling light designs"
    width, height = png_size(ASSETS / "textures/effect/workshop_ray.png")
    assert height == 2 * width, "The beam and spot each need a square texture"
    rotor = ASSETS / "textures/block/workshop/rotor.png"
    radiator = list(workshop_faces("radiator"))
    assert any(side == "down" and path == rotor for side, _, path in radiator), "Missing fan underside"
    width, height = png_size(rotor)
    animation = json.loads(rotor.with_suffix(".png.mcmeta").read_text("utf8"))["animation"]
    assert animation.get("frametime", 1) > 0, rotor
    assert animation.get("width", width) == animation.get("height", width) == width, rotor
    assert height % width == 0 and height > width, rotor
    count = height // width
    frames = animation.get("frames") or range(count)
    indices = {frame["index"] if isinstance(frame, dict) else frame for frame in frames}
    assert len(indices) > 1 and all(0 <= i < count for i in indices), rotor
    name = "lightning_processing_controller"
    panel = ASSETS / f"textures/block/{name}.png"
    lit = {side for side, face, path in workshop_faces(name)
           if path == panel and face.get("neoforge_data", {}).get("block_light", 0) > 0}
    assert lit == {"north", "south", "east", "west"}, "Lightning controller faces"
    width, height = png_size(panel)
    assert width > 0 and height > width and height % width == 0, panel
    assert json.loads(panel.with_suffix(".png.mcmeta").read_text("utf8"))["animation"]["frametime"] > 0, panel
    for folder in ("loot_table/blocks", "recipe", "advancement/recipes/production"):
        data = json.loads((RESOURCES / f"data/ifn/{folder}/{name}.json").read_text("utf8"))
        assert data["neoforge:conditions"] == [{"type": "neoforge:mod_loaded", "modid": "ae2lt"}], folder
    print(f"Workshop: {len(walls)} distinct walls, {len(lamps)} emissive ceiling lights, {len(indices)} fan frames")


def check_overload_matrix():
    kinds = ("overload", "frame", "supply")
    rules = {k: json.loads((ASSETS / f"blockstates/sequence_{k}.json").read_text("utf8"))["multipart"]
             for k in kinds}
    faces = {side: Counter() for side in ("west", "east", "down", "up", "north", "south")}
    pieces, seen = Counter(), set()

    def select(kind, state):
        hits = [r["apply"] for r in rules[kind] if r.get("when", {}).items() <= state.items()]
        assert len(hits) == 1, (kind, state, hits)
        return hits[0]

    def exterior(model):
        path = ASSETS / f"models/{model['model'][4:]}.json"
        elements = json.loads(path.read_text("utf8"))["elements"]
        panels = {face["cullface"] for part in elements for face in part["faces"].values()
                  if face["texture"] == "#plate"}
        for axis, cycle in (("x", ("north", "down", "south", "up")), ("y", ("north", "east", "south", "west"))):
            degrees = model.get(axis, 0)
            assert degrees in (0, 90, 180, 270), model
            turn = degrees // 90
            rotation = dict(zip(cycle, cycle[turn:] + cycle[:turn]))
            panels = {rotation.get(side, side) for side in panels}
        return panels

    entry = r'pos:\s*\[([0-2]),\s*0,\s*([0-2])\],\s*state:\s*"ifn:sequence_(\w+)\{([^}]+)\}"'
    for y in range(3):
        path = ASSETS / f"ae2guide/assets/assemblies/overload_{y + 1}.snbt"
        text = path.read_text("utf8")
        rows = re.findall(entry, text)
        assert len(rows) == text.count("pos:") == 9, path
        for x, z, kind, flags in rows:
            x, z = int(x), int(z)
            pos = (x, y, z)
            assert pos not in seen, pos
            seen.add(pos)
            links = dict(west=x > 0, east=x < 2, down=y > 0, up=y < 2, north=z > 0, south=z < 2)
            state = {key: str(value).lower() for key, value in links.items()}
            state["formed"] = "true"
            guide = dict.fromkeys(faces, "false")
            guide.update(pair.split(":") for pair in flags.split(","))
            assert guide == state, (pos, guide, state)
            outside = [side for side, linked in links.items() if not linked]
            assert kind == ("overload", "frame", "supply", "frame")[len(outside)], (pos, kind)
            pieces[kind] += 1
            shell = ("core", "overload", "supply", "frame")[len(outside)]
            formed = select(kind, dict(state, facing="north"))
            if outside:
                assert formed["model"] == f"ifn:block/sequence_shell/{shell}", (pos, formed)
                panels = exterior(formed)
                assert panels == set(outside), (pos, formed, panels, outside)
                for side in panels:
                    faces[side][shell] += 1
            for i, facing in enumerate(("north", "east", "south", "west")):
                loose = select(kind, dict.fromkeys(faces, "false") | dict(formed="false", facing=facing))
                assert loose["model"] == f"ifn:block/sequence_{kind}", loose
                assert loose.get("x", 0) == 0 and loose.get("y", 0) == 90 * i, (facing, loose)
                assert select(kind, dict(state, facing=facing)) == (formed if outside else loose), (pos, facing)

    assert pieces == {"frame": 14, "supply": 12, "overload": 1}, pieces
    for side, tiles in faces.items():
        assert tiles == Counter(frame=4, overload=1, supply=4), (side, tiles)
    width, height = png_size(ASSETS / "textures/effect/sequence_discharge.png")
    assert width % 12 == 0 and height == 2 * width, "Expected 4 × 8 frames with 3 × 3 tiles each"
    print("Overload matrix: 27 parts, 6 complete faces, 4 placement directions")


def check_guides():
    locales = [json.loads((ASSETS / f"lang/{lang}.json").read_text("utf8")) for lang in ("en_us", "zh_cn")]
    assert locales[0].keys() == locales[1].keys(), locales[0].keys() ^ locales[1].keys()
    roots = [ASSETS / "ae2guide"]
    for mod in sorted(set(OPTIONAL.values())):
        pack = RESOURCES / "resourcepacks" / f"guide_{mod}"
        assert json.loads((pack / "pack.mcmeta").read_text("utf8"))["pack"]["pack_format"] > 0, pack
        roots.append(pack / "assets/ifn/ae2guide")
    for root in roots:
        pages = list(root.rglob("*.md"))
        assert pages, root
        for page in pages:
            text = page.read_text("utf8")
            opened = False
            for tag in re.findall(r"</?ifn:CodeBlock[^>]*>", text):
                assert opened == tag.startswith("</"), (page, tag)
                opened = not opened
            assert not opened, page
    print(f"Checked {len(roots)} guide roots and {len(locales[0])} bilingual keys")


def check(mods):
    expected = set()
    guide_roots = [RESOURCES / "assets/ifn/ae2guide"]
    guide_roots.extend(RESOURCES / "resourcepacks" / f"guide_{mod}" / "assets/ifn/ae2guide" for mod in mods)
    for root in guide_roots:
        for page in root.rglob("*.md"):
            header = page.read_text("utf8").split("---", 2)[1]
            expected.update(re.findall(r"^  - (ifn:\w+)$", header, re.MULTILINE))
    expected -= {item for item, mod in OPTIONAL.items() if mod not in mods}
    external = {"minecraft", "ae2"} | mods
    routes = []
    sequences = {}
    for path in RECIPES.rglob("*.json"):
        recipe = json.loads(path.read_text("utf8"))
        required = {c["modid"] for c in recipe.get("neoforge:conditions", [])}
        if not required <= mods:
            continue
        if recipe["type"] == "ifn:sequence":
            tier = recipe["tier"]
            assert tier not in ("universal", "overload") or (tier == "overload" and recipe["output"]["item"] == "ifn:overload_root" and "ae2lt" in required), f"Pack-owned machine recipe: {path}"
            if tier == "lightning":
                assert "ae2lt" in required and recipe["output"]["item"].startswith("ae2lt:"), path
                assert recipe["output"]["face"] in range(1, 37), path
                assert all(s["face"] in range(1,37) and s.get("count",1) in range(1,65) for s in recipe["steps"]), path
            steps = recipe["steps"]
            inputs = [f"ifn:sequence_{tier}"] + [s["item"] for s in steps]
            output = recipe["output"]["item"]
            if output.startswith("ifn:igk_"):
                assert tier == "fluix" and recipe["output"]["face"] == 128, path
                assert all(s["face"] in range(1, 129) for s in steps), path
                inputs[0] = "ifn:crafting_workshop_controller"
            board = {"ifn:memory_slot": "ifn:memory_card_1k",
                     "ifn:factory_controller_panel": "ae2:1k_crafting_storage"}.get(output)
            if board:
                assert sum(s.get("count", 1) for s in steps if s["item"] == board) == 1, path
            if output == "ifn:rubber_duck":
                assert tier == "fluix" and len(steps) == 128, path
                assert {LABELS.get(s["face"], s["face"]) for s in steps} == set(range(1, 7)), path
            sequences.setdefault(tier, []).append((path.name, steps))
            if tier == "lightning":
                sequences.setdefault("overload", []).append((path.name, steps))
                routes.append((["ifn:sequence_overload", *inputs[1:]], output))
        else:
            if recipe["type"] == "minecraft:stonecutting":
                ingredients = [recipe["ingredient"]]
            else:
                ingredients = recipe.get("ingredients") or recipe["key"].values()
            inputs = []
            for ingredient in ingredients:
                if "item" in ingredient:
                    inputs.append(ingredient["item"])
                else:
                    assert ingredient["tag"].split(":")[0] in {"ae2", "c"}, path
            output = recipe["result"]["id"]
            assert output != "ifn:rubber_duck", f"Duck figurine requires six-face assembly: {path}"
            assert not re.fullmatch(r"ifn:factory_disk_(component_)?(16k|64k|256k|1m)", output), path
        for item in [*inputs, output]:
            if item.startswith("ifn:"):
                assert item in expected, f"{path}: unavailable {item}"
            else:
                assert item.split(":")[0] in external, f"{path}: unavailable {item}"
        routes.append((inputs, output))

    for entries in sequences.values():
        for (name, a), (other, b) in combinations(entries, 2):
            for x, y in zip(a, b):
                if x["item"] != y["item"] or LABELS.get(x["face"], x["face"]) != LABELS.get(y["face"], y["face"]):
                    break
                assert x.get("count", 1) == y.get("count", 1), f"Ambiguous quantities: {name}, {other}"
            else:
                raise AssertionError(f"Overlapping recipes: {name}, {other}")

    reached = set()
    while True:
        new = {output for inputs, output in routes if all(
            item in reached or item.split(":")[0] in external for item in inputs)}
        if new <= reached:
            break
        reached.update(new)
    assert expected <= reached, f"Unreachable: {sorted(expected - reached)}"
    print(f"{' + '.join(sorted(mods)) or 'AE2 only'}: {len(expected)} items, {len(routes)} recipes")


if __name__ == "__main__":
    check_guides()
    check_workshop()
    check_overload_matrix()
    mods = sorted(set(OPTIONAL.values()))
    for n in range(len(mods) + 1):
        for installed in combinations(mods, n):
            check(set(installed))
