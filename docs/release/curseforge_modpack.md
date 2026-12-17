# CurseForge: モッドパック「MMMO」の載せ方の下書き

依頼者が CurseForge に載せる時に写す物(2026-12-17)。zip は `python tools/gen_modpack.py --shader <MMMO-Shader.zip>`(MMMO を CurseForge に載せて `MMMO_PROJECT` に番号を書いてから。`--with-mmmo-jar` の試し用の zip は出せない)。【】は依頼者が埋める所。

## 入れる欄

| 欄 | 中身 |
| --- | --- |
| Project type | Modpacks |
| Name | MMMO(パックの名前。MOD と分けるなら「MMMO Pack」) |
| Summary | MMMO を遊ぶための一式(必須と推奨の MOD・軽量化・シェーダー・リソースパック) / Everything you need to play MMMO |
| Main category | Adventure and RPG |
| Game version | 1.21.1 |
| Mod loader | NeoForge 21.1.265 |
| License | 【パックの説明のライセンス。中の MOD はそれぞれのライセンス】 |

## 説明(Description)

---

**MMMO** をすぐ遊べる一式です。MOD「MMMO」と、その必須・推奨の MOD、軽量化の MOD、シェーダー「MMMO Shader」、リソースパック「Excalibur」が入っています。シェーダーは最初は切ってあります(ビデオ設定 → シェーダーパックで「MMMO-Shader.zip」を選ぶと有効になります。重いので、GPU に余裕がある時に)。

**MMMO Shader: Based on Ray by kuwacom (https://github.com/kuwacom/ray).** MMMO Shader は、シェーダーパック Ray を元に、MMMO の演出が映るように描き方を足した改変版です。Ray の公式の物ではなく、kuwacom さんが作った物・勧めている物でもありません。ライセンスは Ray Shader License 1.0(zip の中の `LICENSE`)。

Everything you need to play **MMMO**: the mod, its required and recommended mods, performance mods, the "MMMO Shader" shader pack and the "Excalibur" resource pack. Shaders are off by default (Video Settings → Shader Packs → "MMMO-Shader.zip").

### 入っている物 / Contents

- MMMO 【MMMO のページの URL】
- 必須: GeckoLib、Epic Fight、Iron's Spells 'n Spellbooks、Iron's Lib、Player Animator、Curios API、Handcrafted、Resourceful Lib
- 釣り: Tide 2、Cloth Config API、Hands-On Fishing、Diegesis
- 描画・軽量化: Sodium、Iris Shaders、ImmediatelyFast、Entity Culling、Lithium、FerriteCore、ModernFix
- リソースパック: Excalibur(作者 Maffhew)https://www.curseforge.com/minecraft/texture-packs/excalibur
- シェーダー: MMMO Shader(Based on Ray by kuwacom https://github.com/kuwacom/ray)

### AI の利用 / Use of AI

MOD「MMMO」と「MMMO Shader」の改変部分は、作者の指示のもとで AI を使って作っています(詳しくは MMMO のページ)。

### 注意 / Notes

- 更新すると `options.txt` が入れ替わり、ゲームの設定が初期値に戻ります(リソースパックを有効にする 1 行だけを入れているため)。
- サーバーで遊ぶ時は、サーバーと全員に同じ版の MMMO を入れてください。

---

## 載せる前に

- MMMO を CurseForge に載せ、`tools/gen_modpack.py` の `MMMO_PROJECT` に (projectID, fileID) を書いて zip を作り直す。
- Excalibur は All Rights Reserved。上の通り作者と元のページへのリンクを必ず書く。
- MMMO Shader の zip は中身を変えずに丸ごと入れる(Ray のライセンス 1.3・1.4)。説明の最初の段落の近くに「Based on Ray by kuwacom」とリンク。
