"""Translate generated recipes and item previews to Minecraft 26.1.2."""
import json
from pathlib import Path

from essence_layers import read_rgba, write_rgba

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
NAMESPACE = "appliedagristics"


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def ingredient(entry):
    if isinstance(entry, dict):
        fields = entry.keys()
        if fields == {"item"}:
            return entry["item"]
        if fields == {"tag"}:
            return "#" + entry["tag"]
    if isinstance(entry, list):
        return [ingredient(value) for value in entry]
    return entry


def model(name, *, biological=False):
    data = {"type": "minecraft:model", "model": f"{NAMESPACE}:item/{name}"}
    if biological:
        data["tints"] = [
            {"type": f"{NAMESPACE}:biological", "layer": layer} for layer in range(3)
        ]
    return data


def install():
    asset = ROOT / f"assets/{NAMESPACE}"
    for path in sorted((ROOT / f"data/{NAMESPACE}/recipe").rglob("*.json")):
        recipe = load(path)
        if "key" in recipe:
            recipe["key"] = {symbol: ingredient(value) for symbol, value in recipe["key"].items()}
        if "ingredients" in recipe:
            recipe["ingredients"] = [ingredient(value) for value in recipe["ingredients"]]
        for field in ("seed", "soil"):
            if field in recipe:
                recipe[field] = ingredient(recipe[field])
        write(path, recipe)

    aliases = {"bio_ender_dragon_essence", "bio_sampler_sampled", "bio_wither_essence"}
    for path in sorted((asset / "models/item").glob("*.json")):
        name = path.stem
        if name in aliases or name.startswith("me_bio_cultivator_"):
            continue
        definition = model(name, biological=name in {"bio_seed", "bio_essence"})
        if name == "bio_sampler":
            definition = {
                "type": "minecraft:condition", "property": "minecraft:has_component",
                "component": f"{NAMESPACE}:bio_identity",
                "on_true": model("bio_sampler_sampled"), "on_false": definition,
            }
        elif name == "bio_essence":
            definition = {
                "type": "minecraft:select", "property": "minecraft:component",
                "component": f"{NAMESPACE}:bio_identity", "fallback": definition,
                "cases": [
                    {"when": f"minecraft:{boss}", "model": model(f"bio_{boss}_essence")}
                    for boss in ("wither", "ender_dragon")
                ],
            }
        write(asset / "items" / path.name, {"model": definition})

    # NeoForge's OBJ loader resolves a named texture slot in each composite child.
    block_model = asset / "models/block/me_bio_cultivator.json"
    cultivator = load(block_model)
    texture = f"{NAMESPACE}:block/me_bio_cultivator"
    cell_texture = f"{NAMESPACE}:block/me_bio_cells"
    cultivator["children"]["cells"]["textures"] = {"0": cell_texture}
    cultivator["children"]["transparent"]["textures"]["0"] = {
        "sprite": texture, "force_translucent": True,
    }
    write(block_model, cultivator)
    material = asset / "models/block/me_bio_cells.mtl"
    material.write_text(material.read_text(encoding="utf-8").replace(f"map_Kd {texture}", "map_Kd #0"), encoding="utf-8")

    # OBJ render classification uses the entire sprite. Cells use the same RGB texels
    # from the shared atlas, with an opaque alpha channel so they render before glass.
    width, height, pixels = read_rgba(asset / "textures/block/me_bio_cultivator.png")
    for row in pixels:
        row[3::4] = bytes([255]) * width
    write_rgba(asset / "textures/block/me_bio_cells.png", width, height, pixels)

    # The legacy composite loader merges item geometry into one pass. Use the
    # current item model compositor to keep the glass in its own translucent pass.
    item = load(asset / "models/item/me_bio_cultivator.json")
    passes = []
    for part in ("opaque", "cells", "transparent"):
        name = f"me_bio_cultivator_{part}"
        geometry = dict(cultivator["children"][part])
        if part == "cells":
            geometry["textures"] = {"0": cell_texture, "particle": cell_texture}
        geometry["display"] = item["display"]
        geometry["gui_light"] = item["gui_light"]
        write(asset / f"models/item/{name}.json", geometry)
        passes.append(model(name))
    write(asset / "items/me_bio_cultivator.json", {"model": {"type": "minecraft:composite", "models": passes}})

    # The control panel binds its animation directly and never uses the block atlas.
    write(ROOT / "assets/minecraft/atlases/blocks.json", {"sources": [{
        "type": "minecraft:filter",
        "pattern": {"namespace": NAMESPACE, "path": "block/network_planter_screen"},
    }]})

    old_key = f"key.categories.{NAMESPACE}"
    for path in sorted((asset / "lang").glob("*.json")):
        translations = load(path)
        if old_key in translations:
            translations[f"key.category.{NAMESPACE}.main"] = translations.pop(old_key)
            write(path, translations)


if __name__ == "__main__":
    install()
