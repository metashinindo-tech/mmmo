package com.mmmo.mob.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 敵の技のエフェクト(自作。絵は tools/gen_mob_fx.py、組み立ては client/fx/MobFxClient)。サーバーは種類・場所・大きさ・色だけを送る。
 * 大きさ size はブロック(範囲の半径の目安)。色は 0xRRGGBB。
 */
public final class MobFx {

    public enum Kind {
        /** 溜めの合図(パリィできる技): 小さなきらめき。 */
        SIGN,
        /** 溜めの合図(パリィできない技): 赤いきらめきと立ちのぼる粒。 */
        DANGER,
        /** 溜め: 光の粒が体へ集まる。 */
        GATHER,
        /** 地面への衝撃: 走る輪・ひび・跳ねる破片・土煙。 */
        SHOCKWAVE,
        /** 土煙と破片(叩きつけ・着地)。 */
        DUST,
        /** 力の解放: 閃光・二重の輪・放射の光条。 */
        BURST,
        /** 胞子の雲: ふくらむ煙と、長く漂う胞子。 */
        SPORES,
        /** 降る雨(毒・胞子): しずくが降り、地面に飛沫が広がる。 */
        RAIN,
        /** 蜘蛛の網: 地面に張る網と、飛ぶ糸。 */
        WEB,
        /** 根の突き上げ: 地面を割って根の棘が伸び、沈む。 */
        ROOTS,
        /** 竜巻: 巻き上がる風の筋と土煙。 */
        GUST,
        /** 炎のはじけ: 外へ噴く炎の舌と火の粉。 */
        FLAME,
        /** 壁へのぶつかり: 星と破片。 */
        STARS,
        /** 粘液の飛び散り: 飛沫としずく。 */
        SLIME,
        /** 薙ぎ払い: 前へ走る三日月。向き yaw を使う。 */
        SWEEP,
        /** 咆哮: 重なって広がる輪と、外へ流れる風。 */
        ROAR,
        /** 現れる: 暗い煙と光の粒(ダンジョンの敵の出現)。 */
        APPEAR,
        // ---- 氷(2026-11-25。レイドのボスの技。組み立ては client/fx/MobFxClient の「氷」)
        /** 冷気の溜め: 細氷が渦を巻いて集まり、足元に霜が這い、画面の縁が暗く沈む。yaw = 続く長さ(tick)。 */
        ICE_GATHER,
        /** 氷柱の突き上げ: 霜が走り、長さの揃わない結晶の房が弾み出て、少し静止してから砕ける。 */
        ICE_ERUPT,
        /** 氷の物が砕ける: 閃光・輪・大小の破片・細氷の余韻。 */
        ICE_SHATTER,
        /** 氷の息: 向き yaw へ走る冷気の帯と破片、地面に残る霜。size = 長さ。 */
        FROST_BREATH,
        /** 冷気の波: 外へ走る輪と霜、縁に生える小さな結晶。近いと画面に霜。 */
        FROST_NOVA,
        /** 凍てつく星の誕生: 空からの光柱・地面の雪華・昇る細氷。場所 = 地面、size = 星の高さ、yaw = 長さ(tick)。 */
        STAR_FORM,
        /** 絶対零度(場の全部が凍る): 閃光・輪・外へ広がる結晶の波・降りしきる細氷。 */
        WHITEOUT,
        /** 霜の跡: 地面の霜と少しの破片(滑空・尾)。 */
        FROST_TRAIL,
        /** 吹雪の突風: 向き yaw へ流れる風の筋と雪。 */
        FROST_GUST,
        // ---- 炎と溶岩(2026-11-25。火口の竜の技。組み立ては client/fx/MobFxClient の「炎」)
        /** 炎の溜め: 火の粉が渦を巻いて集まり、足元の割れ目が光り、画面の縁が赤黒く沈む。yaw = 続く長さ(tick)。 */
        FIRE_GATHER,
        /** 噴き上げ: 割れ目が走り、火柱の房が立ち、溶岩弾が飛び、黒煙が残る。 */
        FIRE_ERUPT,
        /** 大きな爆発(隕石の着弾・業火): 閃光 → 爆炎 → 黒煙、輪・火柱・溶岩弾・降る火の粉。 */
        FIRE_BLAST,
        /** 炎の息: 向き yaw へ走る爆炎の帯と火花、焦げた地面。size = 長さ。 */
        FLAME_BREATH,
        /** 炎海(場の全部が燃える): 火柱の波が外へ広がり、地面が割れ、火の粉が降りしきる。 */
        FLAME_SEA,
        // ---- 澱(2026-11-25。恨みの鯨の技。組み立ては client/fx/MobFxClient の「澱」)
        /** 渦潮: 重なって回る渦・巻き込まれる泡・縁を流れる霧・昇る迷い火。yaw = 続く長さ(tick)、size = 半径。 */
        VORTEX,
        /** 澱の噴き上げ: 輪・水たまり・噴き上がる澱の房・飛ぶしずく。 */
        DREG_GEYSER,
        /** 澱の大きな弾け(墜落・渦の終わり): 閃光・輪・澱の柱の波・降るしずく・昇る迷い火。 */
        DREG_BLAST,
        // ---- 金と封印(2026-11-25。願いの大器の巨像の技。組み立ては client/fx/MobFxClient の「金」)
        /** 器の封印の円: 満ちていく封印の輪(残り時間の目盛り)・金の光柱・回る硬貨・昇る光。yaw = 続く長さ(tick)、size = 半径。 */
        SEAL_TOWER,
        /** 硬貨の噴き上げ(封印できた・硬貨の雨の着弾): 金の輪・跳ね上がって散る硬貨・きらめき。 */
        COIN_BURST,
        /** 井戸の渦: 真ん中へ下りる階段井戸・流れ込む砂と硬貨・底から噴く願いの火。yaw = 続く長さ(tick)、size = 半径。 */
        STEPWELL,
        // ---- 目と羽根(2026-11-25。仮面の大梟の技。組み立ては client/fx/MobFxClient の「目と羽根」)
        /** 百眼の監視: 場を囲んで浮かぶ目が、瞼を閉じたまま現れ、WATCH_OPEN の時刻で開いて閉じる。場所 = 場の真ん中、size = 場の半径、yaw = 開くまでの長さ(溜め tick)。 */
        EYES_WATCH,
        /** 百眼が途中で止んだ(仮面が割れた・倒れた): 目が一斉に閉じて薄れ、暗さが戻る。場所・size は EYES_WATCH と同じ。 */
        EYES_SHUT,
        /** 視線の一撃: 頭上で睨む目・落ちる光・足元の輪と焦げ。 */
        GAZE_SHOT,
        /** 羽根の嵐の帯: 向き yaw へ場を横切る羽根の壁(隙間あり)。場所 = 場の真ん中、size = 場の半径、color = 隙間の位置(packGaps)。 */
        FEATHER_WALL,
        /** 羽ばたきの突風: 向き yaw へ噴く羽根と風の筋。 */
        FEATHER_BURST,
        /** 降る羽根(嵐の余韻): 場の全体にゆっくり舞い落ちる。yaw = 続く長さ(tick)、size = 半径。 */
        FEATHER_FALL,
        /** 羽根の嵐が途中で止んだ: 走っていた壁が消え、羽根が力を失って舞い落ちる。yaw = 続く長さ(tick)、size = 半径。 */
        FEATHER_STILL,
        // ---- 流星(2026-11-25。星降りの大角羊の技。組み立ては client/fx/MobFxClient の「流星」)
        /** 流星群の空: 場が暗く沈み、頭上に星が瞬き出し、最後に星屑がゆっくり降る。場所 = 場の真ん中、size = 場の半径、yaw = 続く長さ(tick)。 */
        STAR_SKY,
        /** 流星群の空が途中で晴れた(技が止められた)。 */
        SKY_CLEAR,
        /** 流星 1 つ: 向き yaw(放射点の方角)から斜めに落ち、METEOR_TICKS 後に場所へ着く。光る筋が残り、着弾で星が弾ける。size = 当たる半径。 */
        METEOR_FALL,
        /** 金の火球(大きな流星): FIREBALL_TICKS 後に着く。砕けた欠片を連れ、長く残る橙の筋。 */
        FIREBALL_FALL,
        /** 星座の鎖が結ばれた・切れた: 場所から向き yaw へ長さ size の線の上に星が灯る。 */
        STAR_CHAIN,
        // ---- デザリアの武具型の一撃(2026-11-25。combat/hit/HitFeel から。組み立ては client/fx/MobFxClient の「願いの一撃」)
        /** 宿った武器の一撃: 願いごとに形の違う打撃。color = 願いの番号(desaria/Wish の並び)、yaw = 打った人の向き、size = 大きさ。 */
        WISH_HIT,
        // ---- 仮面の大梟の仮面の驚き(2026-11-26。組み立ては client/fx/MobFxClient の「飛ぶ目と眠り」)
        /** 目の仮面の飛ぶ目: 梟の仮面(場所 + 高さ MaskOwl.EYE_FROM)から向き yaw へ size 離れた所(高さ MaskOwl.EYE_UP)へ飛んで浮かぶ。color = 浮かぶ長さ(tick)。 */
        EYE_DRONE,
        /** 飛ぶ目が閉じて消える(仮面を替えた・割れた)。場所 = 目。 */
        EYE_DRONE_SHUT,
        /** 飛ぶ目の光線: 目(場所)から、向き yaw へ size 先の地面まで。color = 目の高さ(地面から。10 分の 1 ブロック)。 */
        EYE_RAY,
        /** 眠気: 頭の上で紫の粒がゆらりと昇る。yaw = 眠気の数(MAX で眠っている)。 */
        DROWSE,
        /** 眠った: 頭の上に紫の輪と粒。眠った本人の画面が暗くなる。yaw = 眠る長さ(tick)。 */
        SLEEP,
        /** 起きた: 輪が弾け、眠った本人の画面の暗さが戻る。 */
        WAKE,
        // ---- ボスの技の飾り(2026-11-29。依頼者の指示「レイドを除いた全てのボスの攻撃エフェクトを豪華に」。MmmoMob.grandFx のボスだけ、
        //      ai/MoveGoal と ai/Moves.fx から自動で重ねる。組み立ては client/fx/MobFxClient の「ボスの飾り」)
        /** 構えの 1 tick 目: 頭の上の「キラーン」と、足元へ集まる光。場所 = 足元、size = 体の高さ、yaw = 構えの長さ(tick。パリィできない技は負)、color = 技の色。 */
        BOSS_TELL,
        /** 技が出た瞬間: 体の真ん中の閃光と光条。size = 体の幅、yaw = 向き(大技は + BIG)。 */
        BOSS_RELEASE,
        /** 地面への一撃に重ねる: 閃光・光柱・重なる輪・黒煙・残り火。size = 範囲の半径。 */
        BOSS_IMPACT,
        /** 薙ぎ払いに重ねる: 光る三日月・残像・刃先の火花。yaw = 向き、size = 長さ。 */
        BOSS_SLASH,
        /** 咆哮に重ねる: 走る衝撃の輪・閃光・巻き上がる土煙。 */
        BOSS_ROAR,
        /** 突進の足跡に重ねる: 後ろへ流れる速さの筋と蹴り上げる土。yaw = 向き、size = 体の大きさ。 */
        BOSS_DASH,
        // ---- ボスの大技の専用(2026-11-29。地域ごとに作り込む。組み立ては client/fx/MobFxClient の「ボスの大技」)
        /** 大竜巻: 高くねじれて昇る風の柱・巻き込まれる葉と破片・足元の圧の輪の繰り返し・終わりに弾ける。size = 半径、yaw = 続く長さ(tick)。 */
        WIND_STORM,
        /** 風の刃: 立った三日月の風が向き yaw へ走り、草と土を巻き上げる。場所 = 出る所(足元)、size = 長さ。 */
        WIND_BLADE,
        /** 落石: 大岩が空から落ちる(足元に濃くなる影・土煙の尾)。着く所 = 場所、size = 円の半径、yaw = 着くまでの tick。 */
        ROCKFALL,
        /** 陽の閃光: 大きな白い閃光・光の筋が放射に走る・重なる光の輪・舞い散る花びら・漂う金の粒。size = 半径。 */
        RADIANT_BURST,
        /** 結晶の突き上げ(氷でない結晶。石英・魔晶): 地面が割れ、結晶の房が弾み出て、静止してから砕ける。size = 半径。 */
        CRYSTAL_ERUPT,
        /** 月の光: 頭上に浮かぶ青白い月・輪の帯に降る月光の柱・内側の安全な輪(暗い)と外の白い輪・昇る銀の粒。場所 = 足元、size = 外の半径、yaw = 内の半径。 */
        MOONLIGHT,
        /** 根の走り: 地面を割って根の棘が向き yaw へ順に突き出る。場所 = 出る所、size = 長さ。 */
        ROOT_LINE,
        /** 花嵐: 空から花びらと葉が円へ降り注ぎ、着くと渦を巻いて弾ける。size = 半径、yaw = 着くまでの tick(0 = すぐ弾ける)。 */
        PETAL_RAIN,
        /** 花の魔法陣: 地面に回る渦の陣・縁を回る花びらときらめき・脈打つ輪。size = 半径、yaw = 続く長さ(tick)。 */
        MAGIC_CIRCLE,
        /** 亡霊の兜割り: 上から振り下ろされる巨大な青白い剣筋・地面を走る割れ目・立ちのぼる鬼火。yaw = 向き、size = 半径。 */
        GHOST_CLEAVE,
        /** 剣の雨: 空から光の剣が円へ落ちて突き刺さり、少し残って消える。size = 半径、yaw = 着くまでの tick。 */
        SWORD_RAIN,
        /** 地割れの着地: 地面の板が外へめくれ上がり、土煙の壁が走り、割れ目が光る。size = 半径。 */
        GROUND_RUPTURE,
        /** 流砂: 地面に回って沈む砂の渦・内へ流れ込む砂と小石・縁の砂煙。size = 半径、yaw = 続く長さ(tick)。 */
        SAND_VORTEX,
        /** 光線: 場所から向き yaw へ長さ size の、地面すれすれを走る光の帯(閃光・きらめき・焦げ)。color = 光の色(虹は呼ぶ側で色を回す)。 */
        LIGHT_RAY,
        /** 鐘の響き: 宙と床に重なって広がる音の輪・幻の鐘の閃き・ふるえる粒・画面がわずかに脈打つ。size = 届く半径。 */
        BELL_TOLL,
        /** 魂の火柱: 地面から立つ青白い炎の柱・螺旋に昇る迷い火・細い光柱・残る鬼火。size = 半径、color = 炎の色。 */
        SOUL_PILLAR,
        // ---- 灰に沈む王(2026-11-30。最後のボス。組み立ては client/fx/MobFxClient の「灰の王」)
        /** 胸の炉の光: 炉(場所)から前の地面へ落ちる太い光、地面を焼いて走る帯、先の弾け。yaw = 向き、size = 長さ。2 tick ごとに出す。 */
        KING_BEAM,
        /** 王冠の閃光: yaw > 0 は溜め(yaw = 長さ tick。光が王冠へ集まる)、0 は放つ(巨大な星形・光条・広がる輪。王を見ている人の画面が白く飛ぶ)。場所 = 王冠、size = 届く半径。 */
        KING_CROWN,
        /** 灰都の終焉の溜め: 場が暗く沈み、願い(硬貨と光)が螺旋に天へ昇り、炉から天へ光の柱、場を走る熱の輪の脈、降る火の粉。yaw = 長さ(tick)、size = 場の半径。 */
        KING_DOOM,
        /** 灰都の終焉: 白い閃光 → 場の全部から立つ火柱の波 → 黒煙と降りしきる火の粉。size = 場の半径。 */
        KING_DOOM_BLAST,
        /** 願いの灯(安全な円): 空から灯籠が落ちて灯り、金の光の柱と輪が続き、中に光の粒が昇る。yaw = 続く長さ(tick)、size = 円の半径。 */
        WISH_LANTERN,
        /** 床崩しの予兆: 場の床にひびが広がり、割れ目が赤く光り、灰が噴き、小石が跳ねる。yaw = 崩れるまで(tick)、size = 場の半径。 */
        FLOOR_CRACK,
        /** 床崩し: 土煙の壁が噴き上がり、破片が落ち、穴の底から炎が昇る。size = 場の半径。 */
        FLOOR_FALL,
        /** 王の最期(2026-11-30): やわらかい白い光、炉から燃え残った願い(金の光・硬貨・白い頁の光)がゆっくり天へ昇り、細い光の柱が薄れ、灰が静かに降る。yaw = 長さ(tick)。 */
        KING_REQUIEM,
        // ---- 灰の湖を渡る舟(2026-11-30。world/AshFerry。依頼者の指示「演出を凝ってハラハラドキドキ」)
        /** 水の下の大きな影(だんだん濃く広がり、泡が増える)。yaw = 続く長さ(tick)、size = 半径。 */
        MAW_SHADOW,
        /** 灰呑みの突き上げ: 水の柱・灰の柱・白い飛沫の輪・降る水と灰・跳ねる焦げた木片。color 0 突き上げ・1 背が浮く・2 大口が閉じる。size = 半径。 */
        MAW_ERUPT,
        /** 追って来る灰呑みの航跡(水を割る白い筋と灰の煙)。size = 幅。 */
        MAW_WAKE,
        /** 舟の灯(掲げた灯の温かい光と火の粉)。color 0 灯す・1 退ける時の大きな閃き。 */
        FERRY_LANTERN,
        // ---- 灯蛾(2026-12-08。灯蛾の群れの技。依頼者の指示「蛾の群れのエフェクトと技を超絶強化して」。組み立ては client/fx/MobFxClient の「灯蛾」)
        /** 蛾の刃の弧: 光る蛾が弧を描いて薙ぎ抜け、鱗粉の筋ときらめきが残る。yaw = 向き、size = 半径、color = 振りの向き(0 = 右から左、1 = 左から右)。 */
        MOTH_ARC,
        /** 蛾の槍: 蛾が向き yaw へ一直線に走り、先で弾けて散る。size = 長さ。 */
        MOTH_LANCE,
        /** 蛾の竜巻: 蛾と鱗粉が周りを巻いて昇る。size = 半径、yaw = 続く長さ(tick)。 */
        MOTH_CYCLONE,
        /** 蛾の着弾: 閃光と輪、蛾が外へ弾け、鱗粉の煙が這う。size = 半径。 */
        MOTH_IMPACT,
        /** 蛾の奔流: 蛾の川が向き yaw へ流れ、鱗粉の帯が残る。size = 長さ。 */
        MOTH_STREAM,
        /** 蛾の急降下: 空から蛾が円へ降り注ぎ、着いて弾ける。size = 半径、yaw = 着くまでの tick。 */
        MOTH_DIVE,
        /** 群れが散る: 蛾が四方へ爆ぜ、白い閃光と鱗粉の雲が残る。size = 大きさ。 */
        MOTH_BURST,
        /** 群れが集まる: 周りの蛾が螺旋を描いて真ん中へ吸い込まれる。size = 半径、yaw = 長さ(tick)。 */
        MOTH_GATHER,
        /** 鱗粉の息: 向き yaw の扇へ鱗粉の煙と蛾が吹きつけ続ける。size = 長さ。続く長さは MothSwarm.BREATH_TICKS。 */
        MOTH_BREATH,
        /** 灯火の夜: 場の空に蛾の大きな輪が巡り、金の鱗粉が星のように降る。size = 場の半径、yaw = 続く長さ(tick)。 */
        MOTH_NIGHT,
        /** 天降る大剣の溜めと落下: 空から差す光が太くなり、yaw tick 後に蛾の大剣がとんでもない速さで落ちて刺さる。size = 円の半径。 */
        MOTH_SKYFALL,
        /** 天降る大剣の着弾の爆発: 閃光・幾重の輪・光の柱・噴く蛾と火の粉・岩と煙・地割れ・刺さった大剣の名残。size = 半径。 */
        MOTH_CRATER;

        public static Kind byOrdinal(int i) {
            return values()[Math.max(0, Math.min(values().length - 1, i))];
        }
    }

    /** 届く距離(ブロック)。 */
    public static final double RANGE = 64.0;

    /** 遠くまで届ける距離(場の全体に出す物)。 */
    public static final double FAR_RANGE = 128.0;

    // ---- 仮面の大梟の大技の決まり(サーバーの当たりと画面の絵が同じ値を引く)
    /** 百眼の監視: 目が開く時刻と長さ(発動からの tick)。長さを揃えない(最後が一番長い)。 */
    public static final int[][] WATCH_OPEN = {{0, 44}, {70, 30}, {114, 56}};
    /** 百眼の監視: 開き切るまで(この間は撃たれない)・閉じ切るまで・全部の長さ(最後の目が閉じ切るまで)。 */
    public static final int WATCH_GRACE = 12, WATCH_CLOSE = 6, WATCH_TOTAL = 176;
    /** 羽根の嵐: 帯の速さ(ブロック/tick)・厚み・隙間の数と半分の幅(絵の隙間は VIS だけ狭い = 当たりの方が甘い)。 */
    public static final double STORM_SPEED = 0.55, STORM_THICK = 2.2, STORM_GAP = 3.0, STORM_GAP_VIS = 0.5;
    public static final int STORM_GAPS = 3;

    /** 流星が落ち始めてから着くまで(tick)。予兆の円も同じ長さ。 */
    public static final int METEOR_TICKS = 20, FIREBALL_TICKS = 32;

    /** 百眼の監視: 発動から k tick 目に、目が開き切っている(動くと撃たれる)か。 */
    public static boolean watching(int k) {
        for (int[] w : WATCH_OPEN) if (k >= w[0] + WATCH_GRACE && k < w[0] + w[1]) return true;
        return false;
    }

    /** 羽根の嵐: 隙間の位置(帯に沿った横の位置。ブロック)を 1 つの数に詰める(0.25 ブロック刻み、±31.75 まで)。 */
    public static int packGaps(double[] gaps) {
        int out = 0;
        for (int i = 0; i < STORM_GAPS; i++) {
            double g = i < gaps.length ? gaps[i] : 0;
            out |= (Math.max(0, Math.min(255, (int) Math.round(g * 4) + 128)) & 0xFF) << (8 * i);
        }
        return out;
    }

    public static double[] unpackGaps(int packed) {
        double[] out = new double[STORM_GAPS];
        for (int i = 0; i < STORM_GAPS; i++) out[i] = ((packed >> (8 * i) & 0xFF) - 128) / 4.0;
        return out;
    }

    /** 羽根の嵐: 横の位置 lateral が隙間(半分の幅 half)の中か。 */
    public static boolean inGap(double lateral, double[] gaps, double half) {
        for (double g : gaps) if (Math.abs(lateral - g) <= half) return true;
        return false;
    }

    /** BOSS_RELEASE の yaw に足す「大技」の印。 */
    public static final float BIG = 1000F;

    /** 一撃の飾りを重ねる大きさの下限(技の大きさの引数。これより小さい土煙は突進の足跡として扱う)。 */
    public static final double ACCENT_MIN = 2.0;

    /** ボスの技の飾りに重ねる種類(重ねない種類は null)。size = 技の大きさの引数(倍率を掛ける前)、moving = 走っている途中。 */
    @org.jetbrains.annotations.Nullable
    public static Kind accent(Kind k, double size, boolean moving) {
        if (size < ACCENT_MIN && k != Kind.SWEEP && k != Kind.ROAR) return k == Kind.DUST && moving ? Kind.BOSS_DASH : null;
        return accent(k);
    }

    @org.jetbrains.annotations.Nullable
    public static Kind accent(Kind k) {
        return switch (k) {
            case SHOCKWAVE, DUST, BURST, ROOTS, FLAME, GUST, SLIME, SPORES, RAIN, WEB -> Kind.BOSS_IMPACT;
            case SWEEP, MOTH_ARC -> Kind.BOSS_SLASH;
            case MOTH_IMPACT, MOTH_DIVE, MOTH_CRATER -> Kind.BOSS_IMPACT;
            case ROAR -> Kind.BOSS_ROAR;
            default -> null;
        };
    }

    private MobFx() {}

    /** 場の全体に出す物(遠くの人にも届ける)。 */
    public static void playFar(ServerLevel level, Kind kind, Vec3 at, float yaw, double size, int color) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, FAR_RANGE, new MobFxPayload(kind, at.x, at.y, at.z, yaw, (float) size, color));
    }

    public static void play(ServerLevel level, Kind kind, Vec3 at, float yaw, double size, int color) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RANGE, new MobFxPayload(kind, at.x, at.y, at.z, yaw, (float) size, color));
    }

    public static void play(ServerLevel level, Kind kind, Vec3 at, double size, int color) {
        play(level, kind, at, 0F, size, color);
    }
}
