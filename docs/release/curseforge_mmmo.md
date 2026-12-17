# CurseForge: MMMO(MOD)の載せ方の下書き

依頼者が CurseForge に載せる時に写す物(2026-12-17)。【】は依頼者が埋める所。

## 入れる欄

| 欄 | 中身 |
| --- | --- |
| Project type | Mods |
| Name | MMMO |
| Summary(短い説明) | 剣と魔法の大陸アルディアを冒険する、MMORPG 風の RPG MOD / An MMORPG-style RPG adventure across the continent of Ardia |
| Main category | Adventure and RPG |
| Additional categories | Mobs、Magic、Armor, Tools, and Weapons、Map and Information |
| Game version | 1.21.1 |
| Mod loader | NeoForge |
| License | Custom License(下の「ライセンスの欄」をそのまま貼る) |
| Source | https://github.com/metashinindo-tech/mmmo (GPL-3.0 のため公開。2026-12-17) |
| Environment | Client and Server |

### 関係する MOD(Relations)

| 種類 | MOD |
| --- | --- |
| Required Dependency | GeckoLib、Epic Fight、Iron's Spells 'n Spellbooks、Curios API、Handcrafted |
| Optional Dependency | Tide、Hands-On Fishing、Diegesis、Iris Shaders、Sodium |

(Iron's Lib・Player Animator・Resourceful Lib・Cloth Config は、それぞれの MOD の前提として入る。)

### ファイルの欄

- Release type: Beta(または Alpha)
- Changelog: 【その版の変更】
- 「AI を使った」の届けの欄があれば: 使った(コード・絵・モデル・動き・効果音・一部の曲)

## 説明(Description)

---

**MMMO** は、剣と魔法の大陸アルディアを冒険する、MMORPG 風の RPG MOD です。序章のリーフェ平原から、エルダ大森林・カルム荒野・グラシエ山脈・ノクト湿地を経て、灰都アシュヴェルへ。職とスキル、装備の掘り出し、ダンジョンとボス、町と依頼、釣りと生産を、Minecraft 1.21.1(NeoForge)で遊べます。メイン 3 人、最大 6 人。

**MMMO** is an MMORPG-style RPG mod for Minecraft 1.21.1 (NeoForge): travel the continent of Ardia from the Riefe Plains to the ash city of Ashvel, with classes and skills, loot, dungeons and bosses, towns and requests, fishing and crafting. Best with 3 players, up to 6.

### 必要な MOD / Required

- NeoForge 21.1.265 以上
- GeckoLib 4.9.3 以上
- Epic Fight 21.17 系
- Iron's Spells 'n Spellbooks 1.21.1-3.16 以上(と Iron's Lib・Player Animator)
- Curios API 9.5.1
- Handcrafted 4.0 以上(と Resourceful Lib)

### あるとよい MOD / Recommended

- Tide 2・Hands-On Fishing(釣り)、Diegesis(料理などの台が 3D の場面になる)
- Sodium + Iris(シェーダー「MMMO Shader」は Iris 用。別に配布)
- まとめて入れるならモッドパック「MMMO」【モッドパックのページの URL】

### 操作 / Controls

左クリック = 通常攻撃、右クリック = 選んだ枠のスキル、X = 枠の切替、1〜4 = スキル、B = 奥義、R = ガード、左 Shift = 回避、G = ロックオン。

### AI の利用 / Use of AI

この MOD のコード・絵・モデル・動き・効果音・一部の曲は、作者の指示のもとで AI(Anthropic の Claude、Stable Audio、ほか)を使って作っています。

The code, textures, models, animations, sound effects and part of the music of this mod were made with AI tools (Anthropic's Claude, Stable Audio and others) under the author's direction.

### 権利表記 / Credits

- 一部の連撃(23 本)は、遊ぶ人の環境に入っている Epic Fight Mod(© Epic Fight Team)の動きを呼び出して再生します。Epic Fight の動きのデータはこの MOD の jar に含みません。
- BGM の一部: こんとどぅふぇ(HiLi) https://conte-de-fees.com/
- レイドのボスの登場の毛筆の字: Yuji Syuku(SIL Open Font License 1.1)

### ライセンス / License

プログラムは GNU GPL v3.0、絵・モデル・動き・音・曲・文・ゲームデータは All Rights Reserved です(詳しくは jar の中の `LICENSE` と `LICENSE-ASSETS`)。モッドパックへの組み込みは自由です。

The program code is licensed under GNU GPL v3.0. Assets and game data are All Rights Reserved (see `LICENSE` and `LICENSE-ASSETS` in the jar). You may include this mod in modpacks.

---

## ライセンスの欄(Custom License に貼る文)

```
MMMO
Copyright (c) 2026 metashinindo-tech

Program code (src/main/java, tools/): GNU General Public License v3.0.
Assets and game data (assets/, data/ in the jar): All Rights Reserved, except the
separately licensed items listed in LICENSE-ASSETS (Yuji Syuku font: SIL OFL 1.1;
music by こんとどぅふぇ / HiLi under that site's terms).
Including this mod in modpacks is permitted.
```

## 載せる前に

- 【ソースを公開する】GPL-3.0 のため。履歴なしの新しい公開 repo に `python tools/export_public.py <出力>` の書き出しを入れる(依頼者の決定 2026-12-17 案 1。patch_ray.py・作業の決まりと記録・自作シェーダーは除く)。
- 「モッドパックへの組み込みは自由」は作者の判断(この下書きでの提案)。
