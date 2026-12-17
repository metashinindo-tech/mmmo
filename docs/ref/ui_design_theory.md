# MMMO メニューUI デザイン理論（ファンタジーRPG × Minecraft MOD）

対象: NeoForge 1.21.1 / MOD ID MMMO / Wynncraft風の広大マップRPG
用途: 見た目担当AI・ゲーム担当AIへのUI実装指針の根拠資料
表記: 【根拠】=出典番号（末尾一覧） / 【推論】=出典からの筆者推論

---

## 0. 結論（要約）

1. 優先順位は **認知の限界 ＞ Minecraftの技術制約 ＞ 世界観表現**。美観は小さな使いにくさしか帳消しにしない【根拠S9】。
2. メニューは「非ダイジェティック（画面上の2D UI）」が基本。ただし素材・文言をファンタジー化した「メタ表現」として包み、没入感を確保【根拠S1,S2】。
3. トップレベルの選択肢は **4±1**、詳細は段階的に開示【根拠S5,S6,S7】。
4. Minecraft の慣習（E・Esc・ホバーでツールチップ・Shiftクリック・バニラのレア度色）を壊さない【根拠S4,S8,S20】。
5. ピクセルは **整数倍スケールのみ**。GUIスプライト＋`nine_slice`で可変枠【根拠S13,S14,S15,S16】。
6. 文字は縮小描画禁止、コントラスト 4.5:1 以上【根拠S10,S11,S12】。
7. 操作への反応は 0.1秒以内。待ちが1秒超なら進行表示【根拠S17】。

---

## 0.5 決定事項（2026-11-24）

| 項目 | 決定 |
|---|---|
| ハブのタブ | ステータス／スキル／地図／クエスト／仲間（5つ） |
| ハブを開くキー | Eとは別のキー（操作設定から変更可） |
| 見た目 | 羊皮紙＋ゴシック（外枠は石・鉄、中は羊皮紙） |
| レア度の段階・色 | 実装済みのものに合わせる。所持品アイコンの背景をレアリティ色で塗る（Wynncraft風、半透明） |
| 色覚への配慮 | 対象外 |
| ポイント振り | 振った時点で確定。振り直し手段は実装済みの見込み（要確認） |
| 日本語の文字 | バニラ標準フォント |
| 便利機能（初期） | クエストの検索・絞り込み・並べ替え／追跡クエスト1件をHUDと方角で表示／装備比較ツールチップ（▲▼表示）／地図のピン／ボタンのキーヒント |
| 便利機能（後回し） | HUDの配置・サイズ編集 |
| UI文字倍率 | 1.0／1.25／1.5 |

---

## 1. 理論の骨格：3層モデル

| 層 | 中身 | 性質 | 主な根拠 |
|---|---|---|---|
| A. 人間層 | 知覚・注意・記憶・判断時間 | 変えられない制約 | S5,S6,S7,S8,S17,S18 |
| B. 基盤層 | Minecraft の描画仕様・操作慣習・GUIスケール | 変えると不具合/違和感 | S13〜S16,S20 |
| C. 表現層 | ファンタジーの素材感・装飾・文言 | 自由度が高い | S1,S2,S9,S19,S21 |

- 衝突時は A → B → C の順で勝つ。
- 美しいUIは「使いやすい」と感じられやすい（美的ユーザビリティ効果）が、許されるのは軽微な問題まで【S9】。→ 表現層で基盤層・人間層の欠陥は隠せない。
- Hodent はゲームUXを「ユーザビリティ（知覚・注意・記憶の限界への配慮）」と「エンゲージアビリティ（楽しさ）」の2本柱で整理【S18】。本書の A・B がユーザビリティ、C がエンゲージアビリティ側。

---

## 2. 原則（根拠 → 理論 → MMMOでの規則）

### P1. UI要素の「置き場所」を4分類で決める

**根拠**: Fagerholt & Lorentzon（Chalmers大, 2009）は UI を「ゲーム世界の物語に属するか（虚構性）」「3D空間内にあるか（空間性）」の2軸で、ダイジェティック／非ダイジェティック／空間的／メタの4種に分類【S1】。この分類は業界標準として広く参照される【S2】。York大の実験では、体力は従来HUDの方が成績が良く、弾数はダイジェティック/空間表示が良い、という結果【S3】。

**理論**: 没入感だけで置き場所を決めると、頻繁に確認する数値の読み取り性能が落ちる。重要数値は確実に読める2D表示、雰囲気要素は虚構側へ。

**規則**
- メニュー画面本体＝非ダイジェティック（2D Screen）。
- その外装（枠・見出し・効果音・文言）＝メタ表現としてファンタジー化（例: 「ステータス」画面を“冒険者の記録帳”の体裁に）。
- HP・MP・レベル等の頻出数値は、装飾で読みづらくしない（装飾は枠のみ、数値面はフラット）。
- 開閉演出（本を開く等）はダイジェティック的演出として許容。ただし P8 の時間制約内。

### P2. 選択肢の数と階層

**根拠**: 選択肢が多く複雑なほど判断時間が増える（Hick-Hyman の法則）【S5】。作業記憶は Miller の「7±2」が有名だが、Cowan（2001）は純粋な容量を 3〜5 チャンクと再評価【S6】。段階的開示では、最初の画面に出ていること自体が「重要」の合図になる【S7】。

**規則**
- メインメニュー（キャラクターハブ）のタブは 4〜6 個まで。例: 【キャラクター】【装備・所持品】【スキル】【クエスト】【地図】（＋設定は別キー/歯車）。
- 1画面の“同時に比較させる”項目群も 4 前後で塊（チャンク）化。7個超は分類見出しで区切る。
- 詳細値（計算内訳、隠し補正）はホバー／展開で開示。初期表示は「今の判断に要る数値」だけ。
- 階層は原則 2 段（タブ → 詳細）。3段目はポップアップ/ツールチップで代替。

### P3. 想起より再認・慣習の踏襲

**根拠**: Nielsen の10ヒューリスティクス「一貫性と標準」「想起より再認」「ユーザーの制御と自由（明確な出口）」【S8】。人は他の製品で慣れたやり方を期待する（Jakob の法則）【S4】。

**理論**【推論】: MMMO のプレイヤーが最も長く触れている“他の製品”はバニラ Minecraft と既存の RPG サーバー/MMO。ここの慣習が標準。

**規則**
- 開閉: Esc で必ず閉じる／1つ戻る。Eは所持品（バニラ慣習）。独自画面のキーはすべて「操作設定」から変更可能にする（Wynncraft 向け GUI MOD もこの方式を明示）【S20】。
- アイテム: ホバーでツールチップ、Shift+クリックで移動、ドラッグ分配はバニラ挙動を維持。
- 現在地表示: 今どのタブ/画面かを常に強調表示（「システム状態の可視化」）【S8】。
- 説明は画面内に出す（キー操作をプレイヤーに暗記させない）。ボタンにキーヒント併記。

### P4. グルーピングは「距離」で作る

**根拠**: 近くにあるものは同じグループと知覚され、近接は色や形の類似より強く効く【S19】。

**規則**
- 関連要素の間隔 ＜ グループ間の間隔（目安 1:2 以上）。
- 区切りは装飾線より余白を優先。装飾線は世界観表現（C層）として補助的に。
- 装備スロットは体の部位配置（頭が上・足が下）で並べる（現実との対応＝Nielsen「実世界との一致」【S8】）。

### P5. ピクセル整合（Minecraft固有の最重要制約）

**根拠**
- GUIスケールは整数倍。非整数スケールでは文字がわずかにぼやける（フォントは整数倍前提）【S14】。スケール不一致時は最近傍補間で拡縮され、欠けやギザギザが出る【S15】。
- 1.20.2 以降、GUI画像は `textures/gui/sprites` に個別スプライト化【S13】。`.mcmeta` の `gui.scaling` で `stretch`（既定）/`tile`/`nine_slice` を指定可能【S16】。
- `nine_slice` の border を幅の半分以上にするとゲームが固まる不具合報告あり【S21b】。小さいテクスチャで nine_slice のタイル描画が重くなる問題は修正済み、`stretch_inner` の指定例あり【S21c】。
- 進捗バー類に mcmeta スケーリングを適用すると想定外の描画になる報告が複数【S21d】。
- NeoForge 1.21.1 では `GuiGraphics#blitSprite` が GUI アトラス上のスプライトを描く。座標は画面サイズ相対で、GUIスケールを変えて確認すべき【S22】。

**規則**
- 設計単位は「GUIスケール1倍時の1px」。素材はすべてこの格子で描き、回転・小数倍拡縮をしない。
- 枠・パネル・ボタン・ツールチップ背景は `textures/gui/sprites/` ＋ `nine_slice` で可変化（border は幅/高さの 1/2 未満）。
- ゲージ（HP/MP/経験値/スキル進行）は mcmeta スケーリングに頼らず、コード側で切り抜き描画。
- 配置はすべて `width/height` 基準の相対座標。GUIスケール 1〜4・Auto、ウィンドウ幅 854px 程度まで縮めて崩れないこと。
- 画面の基準サイズ【推論】: バニラのコンテナ画面（176×166前後）級を「標準」、大型画面でも GUIスケール3・1080p（=640×360 GUI単位）に収まる大きさを上限とする。

### P6. 文字の可読性

**根拠**
- 文字サイズはゲームのUI不満で最も多い項目、次いでコントラスト【S10】。
- IGDA GA-SIG はTV視聴前提で、本文 1080p 時 32px 以上、表示時間の短い字幕は 46px を推奨【S11】。
- XAG は文字サイズを「最も低いディセンダから最も高いアセンダまでの高さ」で測る。大きい文字の基準は PC 1080p で 36px【S12】。
- Minecraft のバニラ文字は「8×GUIスケール」相当で描画される設計（フォント拡張MODの設定記述より）【S14b】。

**理論**【推論】: PC 着席距離は TV より近いので 32px は厳しめの上限側の目安。GUIスケール 3（1080pで多い設定【S15】）ならバニラ文字は約 24px 前後。→ 縮小描画すると即座に基準を大きく割る。

**規則**
- 本文・数値は **等倍以上** で描画。`pose().scale(0.5f)` 等の縮小表示は禁止。
- 補足テキストを小さく見せたい場合は、縮小ではなく色（明度差）と位置で階層化。
- 長文（クエスト本文・説明）は 1行の文字数を抑え、スクロール領域に。行間はバニラ行高を維持。
- 設定に「MMMO UI 文字倍率（1.0/1.25/1.5…整数倍に近い段階）」を用意【S10,S12】。

### P7. コントラストと色

**根拠**
- 通常文字 4.5:1、大きい文字 3:1 以上。高コントラストモードは 7:1 以上が目安【S10b】【S12】。
- レア度の色分けは物語外（非ダイジェティック）の記号【S24】。バニラは コモン=白／アンコモン=黄／レア=水色／エピック=マゼンタ【S25】。WoW 系の慣習は 灰<白<緑<青<紫<橙【S26】。Wynncraft の最上位 Mythic は濃い紫【S27】。

**理論**【推論】: Minecraft 内では、プレイヤーは同じゲーム内で毎日見るバニラ色を基準に読む（P3）。WoW 系の「緑=アンコモン」を持ち込むとバニラの「黄=アンコモン」と衝突する。

**規則**
- レア度色はバニラ4段を土台に上位を追加: 白(コモン) → 黄(アンコモン) → 水色(レア) → マゼンタ(エピック) → 金/橙(レジェンダリー) → 赤 or 濃紫(神話級)。
- 所持品・装備スロットのアイコン背景をレアリティ色（半透明）で塗る。
- 能力値の増減は ▲▼ 記号併記（色より速く読めるため）。
- 羊皮紙・石など明るい/中間調の背景では、文字色を測定して 4.5:1 を確認（目視で決めない）。

### P8. 反応速度とフィードバック

**根拠**: 0.1秒以内の反応は「自分が動かした」感覚、1秒以内は思考の流れを保つ、10秒が注意の限界【S17】。Hodent は「サインとフィードバック」をユーザビリティの柱に置く【S18b】。

**規則**
- ホバー強調・クリック音・押下状態は即時（同フレーム〜数フレーム）。
- 開閉アニメーションは入力をブロックしない（アニメ中もクリック/Esc有効）。
- サーバー確定が要る操作（スキルポイント振り、売買）は、押下即「保留表示」→確定で反映。1秒超なら進行インジケーター。
- 効果音はバニラの UI クリック系と音量感を揃え、成功/失敗/レベルアップで差をつける。

### P9. 誤操作の予防

**根拠**: エラーメッセージより、エラーが起きない設計・確定前の確認が良い【S8】。目標までの時間は距離と大きさで決まる（Fitts の法則）【S5】。破壊的操作を押しにくい位置に置く応用もある【S5b】。

**規則**
- 取り消し不能（ステータス振り直し、売却、破棄、スキル確定）は確認ダイアログ、または「仮配置 → 確定ボタン」方式。
- 確定/破棄ボタンは隣接させない。破棄系は小さめ・端に配置。
- 頻用ボタン（タブ、閉じる、確定）は大きく、画面の縁・定位置に。

### P10. 世界観表現（素材の一貫性）

**根拠**
- Diablo シリーズは石・金属の枠に情報を刻む体裁で統一し、D4 では活性時に光るステンドグラス調アイコン等が評価された（設計者の意見投稿）【S28】。D4 開発陣は「重厚でリアルなUI」と「使いやすさ」の両立を明言【S29】。
- Wynncraft のフォーラムでは、スキルツリーが「石に刻んだルーン」ではなく「紙の落書き・色の塊」に見えると不評【S30】。→ 素材表現のズレはプレイヤーに明確に知覚される。
- 美的ユーザビリティ効果【S9】。

**規則**
- 素材は役割で固定し、画面間で使い回す（例【推論】）:
  - 外枠＝石・鉄（構造）
  - 内容面＝羊皮紙 or 暗い布（読む場所、無地・低ノイズ）
  - 状態・選択＝宝石・発光・封蝋（アクティブ/選択中/解放済）
  - 等級＝枠金具の段階
- 装飾は外周に集中。読む面・数値面にテクスチャノイズを置かない（P6/P7と衝突させない）。
- 文言もファンタジー化してよいが、機能名は一目で分かる語を併記（例:「冒険の記録（クエスト）」）。Nielsen「ユーザーの言葉で」【S8】。
- スキルツリーはノード状態（未解放/解放可能/取得済/ロック）を形＋発光＋色で区別。

### P11. アクセシビリティ設定（最小構成）

**根拠**: 優先度の高い4領域は操作の割り当て変更・文字サイズ・色覚・字幕【S10】。Xbox のアクセシビリティ表記の必須項目には文字サイズ調整・高コントラストのオン/オフが含まれる【S12b】。NeoForge の Screen はナレーション（読み上げ）用の仕組みを持つ【S22】。

**規則**
- MMMO 設定に: UI文字倍率／高コントラスト枠（7:1目標）／UI効果音音量／アニメーション短縮。
- キー割り当ては全て操作設定から変更可能。
- ウィジェットはバニラ部品（Button 等）を継承し、ナレーション文を設定。

### P12. 既存MMO-in-Minecraftからの教訓

**根拠**: Wynncraft の人気クライアントMODは、公式の「コンテンツブック」を検索・並べ替え可能な画面に置き換え、HUD要素を自由に移動・拡縮でき、追跡中クエストへのビーコン表示を追加している【S31】。Wynntils もマップ画面・ミニマップ・独自コンテンツブックを提供【S32】。

**理論**【推論】: これらはプレイヤーが公式UIに不足を感じた機能の集合 ＝ 初期から内蔵すべき要求リスト。

**規則**
- クエスト/図鑑/所持品に **検索・並べ替え・絞り込み**。
- HUD は位置・サイズを編集可能（HUDエディタ）。
- 「追跡中クエスト」1件をHUDと世界内（ビーコン/方角）に表示。

---

## 3. 画面別の適用

| 画面 | 主目的 | レイアウト規則 |
|---|---|---|
| キャラクターハブ | 入口 | 上部 or 左にタブ4〜6。現在タブ強調。Escで閉じる |
| ステータス | 能力の把握・振り分け | 主要能力値は4〜6個を1塊。内訳はホバー。仮振り→確定 |
| 装備・所持品 | 比較と整理 | 左=人体配置の装備枠、右=所持品。ホバーで比較ツールチップ（▲▼併記）。検索/並べ替え |
| スキルツリー | 計画と取得 | ノード状態を形+発光+色。パン・ズームは整数倍段階。必要条件を再認できる表示 |
| クエストログ | 次の行動を決める | 左リスト（検索/絞り込み）、右詳細。追跡ボタン1つ。進行中を先頭 |
| 地図 | 位置把握 | 現在地を常時中央 or 強調。凡例は画面内 |
| 設定 | 調整 | P11 の項目。即時プレビュー |

---

## 4. 実装規約（NeoForge 1.21.1）

- インベントリ連動 = `AbstractContainerScreen` + Menu、非連動 = `Screen`。
- 描画は `GuiGraphics`。テクスチャは `blitSprite`（GUIアトラス）を基本、色は ARGB【S22】。
- スプライト: `assets/mmmo/textures/gui/sprites/...png` ＋ 同名 `.png.mcmeta` に `gui.scaling`。
- 座標は `(width - imageWidth)/2` 等の相対計算のみ。固定座標禁止【S22】。
- 小数スケール（`pose().scale` の非整数）禁止。例外は演出の一時的拡大のみで、静止状態は整数倍に戻す。
- キーは `KeyMapping` 登録（カテゴリ「MMMO」）。

---

## 5. 検証チェックリスト

- [ ] GUIスケール 1/2/3/4/Auto、1080p・1440p、小ウィンドウで崩れ・ぼやけなし
- [ ] 全文字が等倍以上、縮小描画なし
- [ ] 文字/背景のコントラスト比を計測し 4.5:1（大文字 3:1）以上
- [ ] トップレベル選択肢 6 以下、階層 2 段以内
- [ ] Esc で常に閉じる/戻る、キーは全て変更可能
- [ ] 押下反応 0.1秒以内、1秒超の待ちに進行表示
- [ ] 取り消し不能操作に確認 or 仮確定
- [ ] 素材の役割（枠/内容面/状態）が全画面で一貫
- [ ] 検索・並べ替え・追跡（P12）実装

---

## 6. 限界・未確認事項

- XAG 101 の PC 向け最小本文サイズの数値は今回未取得（大文字基準 36px@1080p のみ確認）。
- Minecraft の文字の「本文高さ」の正確なピクセル値は実機スクリーンショット計測を推奨。
- 素材の役割割り当て（P10）は出典からの推論。プレイテストで検証すること。

---

## 7. 出典

- S1 Fagerholt & Lorentzon (2009) *Beyond the HUD*, Chalmers — https://publications.lib.chalmers.se/records/fulltext/111921.pdf ／ 概要 https://gazdalman.github.io/synthesis_product-project/Sources/Source-15
- S2 Gravity Rush の UI 分析（4分類の業界標準化に言及） — https://sbanderas.folio.uoc.edu/?p=340
- S3 Peacocke et al. (2018) Entertainment Computing 26, York Univ. — https://www.yorku.ca/mack/ec2018.html
- S4 Laws of UX（Jakob/Fitts/Miller） — https://lawsofux.com/index.md
- S5 UK DfE Laws of UX（Hick/Fitts） — https://accessibility.education.gov.uk/profession-guidance/interaction-design/laws-of-ux ／ S5b https://uxplanet.org/the-tried-and-true-laws-of-ux-with-infographic-314817e1dbd8
- S6 Cowan (2001) The magical number 4, BBS — https://www.cambridge.org/core/journals/behavioral-and-brain-sciences/article/magical-number-4-in-shortterm-memory-a-reconsideration-of-mental-storage-capacity/44023F1147D4A1D44BDC0AD226838496
- S7 NN/g Progressive Disclosure — https://nngroup.com/articles/progressive-disclosure/
- S8 NN/g 10 Usability Heuristics — https://www.nngroup.com/articles/ten-usability-heuristics/
- S9 NN/g Aesthetic-Usability Effect — https://www.nngroup.com/articles/aesthetic-usability-effect/
- S10 Game Accessibility Guidelines（コントラスト） — https://gameaccessibilityguidelines.com/?p=3292 ／ S10b Unity Accessibility basics — https://unity.com/blog/video-game-accessibility-basics ／ S10c Tencent Guide to Accessible Game Design — https://static.www.tencent.com/img/game-jam-4-all/A%20Guide%20to%20Accessible%20Game%20Design_GJ_v19.pdf
- S11 IGDA GA-SIG Text size — https://igda-gasig.org/?p=1387
- S12 Xbox Accessibility Guidelines 101/102 — https://devdocs.xbox.com/build/game-principles/accessibility/xag-deep-dives/xag-101-text-display.md ／ https://devdocs.xbox.com/build/game-principles/accessibility/xag-deep-dives/xag-102-contrast.md ／ S12b Feature Tags — https://learn.microsoft.com/en-us/gaming/accessibility/accessibility-feature-tags
- S13 Mojang/slicer（1.20.2 GUIスプライト分割） — https://github.com/Mojang/slicer/releases/tag/v1.1.1
- S14 Custom GUI Size（整数倍と文字のにじみ） — https://modrinth.com/mod/custom-gui-size ／ S14b フォント設定記述 — https://gist.github.com/sepsol/eb59f5e170ae4cfcfeceb18d1beb2171
- S15 3x Font（GUIスケール3・最近傍補間） — https://modrinth.com/project/p4v4wVHi ／ https://vpesports.com/minecraft/mods/3x-font/
- S16 NeoForge Docs: Textures（gui.scaling） — https://docs.neoforged.net/docs/1.20.6/resources/client/textures
- S17 NN/g Response Times: 3 limits — https://www.nngroup.com/articles/website-response-times/
- S18 Hodent, usability / engage-ability — https://uxdesign.cc/the-psychology-behind-the-success-of-fortnite-15ad5d4bb6a4 ／ S18b Creative Bloq — https://www.creativebloq.com/features/how-neuroscience-and-ux-impacts-video-game-design
- S19 NN/g Gestalt Proximity — https://www.nngroup.com/articles/gestalt-proximity/
- S20 Wynncraft GUI Mod（キー設定を操作設定で変更） — https://www.curseforge.com/minecraft/mc-mods/wynncraft-gui-mod
- S21b MC-264610 — https://bugs-legacy.mojang.com/browse/MC-264610 ／ S21c MC-269152 — https://bugs.mojang.com/browse/MC-269152 ／ MC-276571 — https://bugs-legacy.mojang.com/browse/MC-276571 ／ S21d MC-270259 — https://bugs-legacy.mojang.com/browse/MC-270259
- S22 NeoForge Docs 1.21.1 Screens — https://docs.neoforged.net/docs/1.21.1/gui/screens ／ 相対座標注意 https://hkmod.github.io/Neoforge-Korean-Documentation/docs/gui/screens
- S24 TV Tropes Color Coded Item Tiers — https://tvtropes.org/pmwiki/pmwiki.php/Main/ColorCodedItemTiers
- S25 Minecraft Rarity（KubeJS 解説） — https://docs.variedmc.cc/en/modpack/kubejs/1.20.1/KubeJSCourse/Digression/Rarity
- S26 Giant Bomb Color Coded Loot — https://giantbomb.com/wiki/Concepts/Color_Coded_Loot ／ Warcraft Wiki Item Quality — https://warcraft.wiki.gg/wiki/Item_Quality
- S27 Wynncraft Wiki Mythic Items — https://wynncraft.wiki.gg/wiki/Mythic_Items
- S28 Blizzard Forums: Diablo IV UI/UX feedback — https://us.forums.blizzard.com/en/d3/t/diablo-iv-ui-ux-feedback-from-a-graphic-designer/9549
- S29 PC Gamer: Diablo 4 UI changes — https://pcgamer.com/diablo-4-developer-update-showcases-ui-changes-and-darker-more-gritty-monsters
- S30 Wynncraft Forums（スキルツリー外観への意見） — https://forums.wynncraft.com/goto/post?id=3664781
- S31 Wynn Overhaul — https://modrinth.com/mod/wynnoverhaul
- S32 Wynntils — https://www.curseforge.com/minecraft/mc-mods/wynntils
