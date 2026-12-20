from itertools import combinations
import json
from pathlib import Path
import re


RESOURCES = Path(__file__).resolve().parents[1] / "src/main/resources"
RECIPES = RESOURCES / "data/ifn/recipe"
OPTIONAL = {
    "ifn:lightning_channel_card": "ae2lt",
    "ifn:overload_root": "ae2lt",
    "ifn:overload_terminal": "ae2lt",
    "ifn:wireless_router_overload": "ae2lt",
    "ifn:sequence_overload": "ae2lt",
    "ifn:sequence_frame": "ae2lt",
    "ifn:sequence_supply": "ae2lt",
    "ifn:sequence_pigmee": "ae2lt",
    "ifn:sequence_universal": "mekanism",
}
LABELS = dict(zip(("alpha", "beta", "gamma", "delta", "epsilon", "omega"), range(1, 7)))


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
            steps = recipe["steps"]
            inputs = [f"ifn:sequence_{tier}"] + [s["item"] for s in steps]
            output = recipe["output"]["item"]
            board = {"ifn:memory_slot": "ifn:memory_card_1k",
                     "ifn:factory_controller_panel": "ae2:1k_crafting_storage"}.get(output)
            if board:
                assert sum(s.get("count", 1) for s in steps if s["item"] == board) == 1, path
            if output == "ifn:rubber_duck":
                assert tier == "fluix" and len(steps) == 128, path
                assert {LABELS.get(s["face"], s["face"]) for s in steps} == set(range(1, 7)), path
            sequences.setdefault(tier, []).append((path.name, steps))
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
    for installed in (set(), {"mekanism"}, {"ae2lt"}, {"mekanism", "ae2lt"}):
        check(installed)
