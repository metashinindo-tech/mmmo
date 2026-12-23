# MMMO

剣と魔法の大陸アルディアを冒険する、MMORPG風のRPG MOD。Minecraft Java 1.21.1 / NeoForge 用。

## 必要なもの
| MOD | 版 |
| --- | --- |
| NeoForge | 21.1.265 以上(21.1 系) |
| GeckoLib | 4.9.3 以上(4.9.6) |
| Epic Fight | 21.17 系(21.17.3.1) |
| Iron's Spells 'n Spellbooks | 1.21.1-3.16 以上(3.16.5) |
| Iron's Lib | 1.21.1-2 系(2.5.0) |
| Player Animator | 2.0.4 |
| Curios API | 9.0 以上(9.6.1) |
| Handcrafted | 4.0 以上(4.0.3) |
| Resourceful Lib | 3.0.12(Handcrafted の前提) |
| Simply Tooltips | 0.1.5 以上(クライアントだけ。装備のツールチップの枠) |
| Architectury API | 13.0.8 以上(Simply Tooltips の前提) |
| Fzzy Config | 0.6.6 以上(Simply Tooltips の前提) |
| Kotlin for Forge | 5.x(Fzzy Config の前提) |
| Tide 2 | 2.1.1 以上(釣り: 地域の魚・図鑑・木箱) |
| Cloth Config API | 15.0.140(Tide 2 の前提) |
| Hands-On Fishing | 1.1.4 以上(釣りの手応え) |
| Diegesis | 1.0.0-beta.23 以上(Hands-On Fishing の前提。料理などの台が 3D の場面になる) |

## 任意
| MOD | 版 | 用途 |
| --- | --- | --- |
| Sodium + Iris | 0.6.13 + 1.8.12 | 描画の軽さ・シェーダー |
| ImmediatelyFast・Entity Culling | 1.6.15・1.12.3 | 描画の軽さ |
| Epic Fight x Iron's Spells community port(efiscompat) | 2.6.0-neoforge-1.21.1-port | Epic Fight の戦闘中に Iron's Spells の詠唱の動きを出す |

## 入れ方
1. 上の MOD と `mmmo-<版>.jar` を `mods` フォルダに入れる。
2. サーバーで遊ぶ時は、サーバーと全員のクライアントに同じ jar を入れる。更新時は両方で差し替える。

## 人数
メイン3人、最大6人。

## 開発
作業の決まりは `CLAUDE.md`、手法は `KNOWHOW.md`。

## ライセンス
- プログラム(`src/main/java`・`tools/`)= GNU General Public License v3.0(`LICENSE`)。Epic Fight Mod(コードが GPL-3.0)を直接使うため(2026-12-16 依頼者の決定)。
- 素材とデータ(`src/main/resources/assets`・`src/main/resources/data`: 絵・モデル・動き・音・曲・文・地形・ゲームデータ)= All Rights Reserved(`LICENSE-ASSETS`)。別のライセンスの物は下の権利表記と `LICENSE-ASSETS` に書く。
- Copyright (c) 2026 metashinindo-tech

## 権利表記
- レイドのボスの登場のバナーの毛筆の字 = Yuji Syuku(Copyright 2021 The Yuji Project Authors。SIL Open Font License 1.1)。使う字だけを抜き出して同梱(`assets/mmmo/font/raid_title.ttf`、ライセンスの文は `assets/mmmo/font/ofl_yuji_syuku.txt`。`tools/gen_raid_banner.py`)。
- BGM = 音楽: こんとどぅふぇ(HiLi)。リーフェ平原「ふしぎなもり」、大都市「見馴れた風景」、町「風の道」、村「不思議な村」、ダンジョン「annular solar eclipse」、ボス戦「古の戦い」。依頼者が用意した素材。こんとどぅふぇの規約で、作品(ゲーム・MOD)への組み込みは可、音源ファイルそのものの再配布は不可(2026-12-16 に規約を確認)。
- 剣・槍・杖などの連撃の一部(23 本)は、遊ぶ人の環境に入っている [Epic Fight Mod](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod)(© Epic Fight Team)の動きをそのまま再生します。Epic Fight Mod の動きのデータは本作の jar に含みません(2026-12-15 に、改変して同梱していた 25 本を自作に作り直した)。
