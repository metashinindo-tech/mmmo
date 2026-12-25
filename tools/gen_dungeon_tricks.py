#!/usr/bin/env python3
"""ダンジョンの部屋の仕掛け(rpg/dungeons/<id>.json の stages の trick)。何度実行しても同じ結果。仕様は docs/notes/p4-dungeon-tricks.md。"""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
DIR = ROOT / "src/main/resources/data/mmmo/rpg/dungeons"


def t(kind, block, color, prize=None, fx=None):
    d = {"kind": kind, "block": "minecraft:" + block, "color": color}
    if prize:
        d["prize"] = "minecraft:" + prize
    if fx:
        d["fx"] = fx
    return d


TRICKS = {
    # リーフェ
    "goblin_fort": {"hall2": t("nest", "packed_mud", 0xC98A4B)},
    "gale_cave": {"hall2": t("vent", "chiseled_stone_bricks", 0xCFE8F2, fx="gust")},
    # エルダ
    "overgrown_temple": {"colonnade": t("echo", "mossy_stone_bricks", 0x9BE07A), "vault": t("beam", "chiseled_stone_bricks", 0xF6D876, "shroomlight")},
    "root_hollow": {"hall2": t("vent", "mangrove_roots", 0xA6D86A, fx="spores")},
    "elder_hollow": {"hall1": t("flame", "stripped_oak_log", 0xFFB347), "hall3": t("souls", "decorated_pot", 0x7FE8D8)},
    # カルム
    "bandit_fort": {"yard": t("vent", "smooth_sandstone", 0xFF9A3A, fx="flame")},
    "colossus": {"pelvis": t("beam", "waxed_cut_copper", 0xF2A65A, "ochre_froglight"), "head": t("echo", "waxed_exposed_cut_copper", 0xF2A65A)},
    "wish_shrine": {"hall": t("beam", "polished_diorite", 0xE9E3FF, "pearlescent_froglight")},
    # グラシエ
    "bergholm_mine": {"hall1": t("flood", "cut_copper", 0x3F6FA8)},
    "frozen_falls": {"hall1": t("flood", "packed_ice", 0x6FC3E8), "hall3": t("echo", "blue_ice", 0x9FE0FF)},
    "ice_fortress": {"cloister": t("flame", "polished_blackstone", 0x7FD8FF, fx="soul"), "great_hall": t("beam", "packed_ice", 0xBFEFFF, "sea_lantern")},
    # ノクト
    "puppet_manor": {"hall": t("echo", "note_block", 0xE58FB0), "gallery": t("souls", "decorated_pot", 0x9FD8FF)},
    "beast_bones": {"hall1": t("souls", "bone_block", 0x9FD8FF), "hall3": t("vent", "bone_block", 0xCFE8F2, fx="gust")},
    # 灰都
    "dead_city": {"forum": t("souls", "polished_blackstone", 0x7FD8FF), "atrium": t("flame", "polished_blackstone", 0x7FD8FF, fx="soul")},
    "sky_isles": {"hall1": t("vent", "gilded_blackstone", 0xCFE8F2, fx="gust"), "hall3": t("echo", "gilded_blackstone", 0xF6CB57)},
}


def main():
    for name, rooms in TRICKS.items():
        p = DIR / (name + ".json")
        d = json.loads(p.read_text(encoding="utf-8"))
        left = dict(rooms)
        for s in d["stages"]:
            s.pop("trick", None)
            if s["room"] in left:
                s["trick"] = left.pop(s["room"])
        assert not left, (name, left)
        p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
