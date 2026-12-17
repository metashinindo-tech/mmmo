#!/usr/bin/env bash
# クライアントの起動確認(画面なし)。bash tools/client_smoke.sh [ワールドに居る秒数(既定 40)]
#
# 画面を操作せずに、クライアントを仮想の画面で起動 → テスト用のワールドへ自動で入る → しばらく居る → 終了し、ログの要点だけ出す。
# 見つけられるもの: 起動時とワールド参加時のクラッシュ、素材の読み込み失敗、HUD・マナ統合など毎 tick 動く処理の例外。
# 見つけられないもの: 見た目と手触り(依頼者がゲーム内で確認する)。
# SMOKE_XMX でクライアントのヒープの上限を変えられる(既定 3g。JAVA_TOOL_OPTIONS に -Xmx がある時はそちら)。
# SMOKE_GRADLE_ARGS で gradle に引数を足せる(例: SMOKE_GRADLE_ARGS=-PwithDh で Distant Horizons も入れる)。
# SMOKE_MOBS="plains_wolf goblin" のように敵の名前を並べると、入った時に目の前へ出す(動きと描画の例外を拾う。プレイヤーは傷を受けない)。
#   SMOKE_SHOT=1 も付けると、出してから 3 秒・7 秒の画面も tools/preview/client_mobs_1.png・_2.png に撮る。
# SMOKE_FX="shockwave roots area:ring" のように並べると、敵の技のエフェクト(/mmmo fx)と予兆の赤いエリア(/mmmo area:<形>)を、
#   SMOKE_FX_EVERY で出す間隔(tick、既定 30)。空中に作った石の床の上で、1 つにつき 6 秒ずつ、向いている先に出して画面を撮る(tools/preview/client_fx_<番号>_<名前>_<a|b|c>.png。出てから 0.3・0.6・0.9 秒の頃)。
# SMOKE_STEPS=<手順のファイル> を付けると、入ってから地形の読み込みを待ち(SMOKE_STEPS_WAIT 秒、既定 30)、tools/smoke_input.py で
#   キー・コマンド・クリックを送って画面を撮る(tools/preview/client_ui_<名前>.png。手順の書き方は smoke_input.py の頭)。コマンドが使えるよう、世界のチートを入れる。
# Linux のクラウド環境用(Xvfb とソフトウェア描画を使う)。依頼者の Windows では使わない。
#
# 仕組みの要点(どれが欠けてもタイトル画面で止まる):
#   - 初回の案内画面を出さない: run/options.txt の onboardAccessibility:false
#   - ワールドは専用サーバー(runServer)で作って run/saves/ へ写す
#   - 「実験的な設定」の確認画面を出さない: level.dat の confirmedExperimentalSettings を 1 にする
#   - 起動してすぐ入る: ./gradlew runClient -PquickPlay=<ワールド名>(build.gradle の client の run)
set -u
cd "$(dirname "$0")/.."
STAY="${1:-40}"
WORLD=smoke

stop_game() {
    pkill -f "devlaunch.Main" 2>/dev/null
    sleep 6
    pkill -f "GradleWrapperMain run" 2>/dev/null
    pkill Xvfb 2>/dev/null
}

mkdir -p run/saves
grep -q "^eula=true" run/eula.txt 2>/dev/null || echo "eula=true" > run/eula.txt
if [ ! -f run/options.txt ] || ! grep -q "^onboardAccessibility:false" run/options.txt; then
    printf 'onboardAccessibility:false\nskipMultiplayerWarning:true\ntutorialStep:none\nlang:ja_jp\nrenderDistance:2\nsimulationDistance:5\nmaxFps:20\ngraphicsMode:0\n' > run/options.txt
fi

if [ ! -f "run/saves/$WORLD/level.dat" ]; then
    echo "テスト用のワールドを作成(専用サーバーを1回起動)"
    rm -rf run/world run/logs/latest.log
    (timeout 600 ./gradlew runServer -q --offline > server.log 2>&1 &)
    for _ in $(seq 1 100); do
        sleep 5
        grep -q 'Done (' run/logs/latest.log 2>/dev/null && break
    done
    sleep 10
    stop_game
    [ -f run/world/level.dat ] || { echo "NG: 専用サーバーが起動しない(server.log と run/logs/latest.log を見る)"; exit 1; }
    cp -r run/world "run/saves/$WORLD"
    rm -f "run/saves/$WORLD/session.lock"
    python3 -c "import nbtlib" 2>/dev/null || pip install -q nbtlib --break-system-packages 2>/dev/null
    python3 - "run/saves/$WORLD/level.dat" "$WORLD" <<'EOF'
import sys
import nbtlib
f = nbtlib.load(sys.argv[1])
f['Data']['confirmedExperimentalSettings'] = nbtlib.Byte(1)
f['Data']['LevelName'] = nbtlib.String(sys.argv[2])
f.save()
EOF
fi

# SMOKE_SCENE=1 の時は、確認用の場面のデータパック(tools/smoke_scene。敵を立たせて叩き続ける)を世界へ入れる。無い時は外す
rm -rf "run/saves/$WORLD/datapacks/mmmo_smoke_scene"
if [ -n "${SMOKE_SCENE:-}" ]; then
    mkdir -p "run/saves/$WORLD/datapacks"
    cp -r tools/smoke_scene "run/saves/$WORLD/datapacks/mmmo_smoke_scene"
fi

# 敵を出すデータパック(SMOKE_MOBS がある時だけ。無ければ消す)
PACK="run/saves/$WORLD/datapacks/smoke_mobs"
rm -rf "$PACK"
if [ -n "${SMOKE_MOBS:-}" ]; then
    rm -rf "run/saves/$WORLD/dimensions/mmmo/world/entities"   # 前の実行で出した敵を残さない
    mkdir -p "$PACK/data/smoke/function" "$PACK/data/minecraft/tags/function"
    printf '{"pack": {"pack_format": 48, "description": "smoke"}}\n' > "$PACK/pack.mcmeta"
    printf '{"values": ["smoke:tick"]}\n' > "$PACK/data/minecraft/tags/function/tick.json"
    TAG="smoke_$(date +%s)"   # 実行ごとに別の印(ワールドは使い回すので、前の印が残っている)
    printf 'execute as @a[tag=!%s] at @s rotated ~ 0 run function smoke:spawn\n' "$TAG" > "$PACK/data/smoke/function/tick.mcfunction"
    {
        echo "tag @s add $TAG"
        echo 'effect give @s minecraft:resistance infinite 255 true'
        x=-6
        for mob in $SMOKE_MOBS; do
            echo "summon mmmo:$mob ^$x ^ ^10"
            x=$((x + 3))
        done
    } > "$PACK/data/smoke/function/spawn.mcfunction"
fi

# エフェクトを順に出すデータパック(SMOKE_FX がある時だけ。無ければ消す)。
# 入ってから 600 tick 待ち(画面なしの環境は地形の読み込みが遅い)、空中に石の床と見下ろす台を作ってそこへ移し、合図(SMOKE_FX_START)をログに出してから、1 つ 120 tick ずつ、30 tick ごとに出す
FXPACK="run/saves/$WORLD/datapacks/smoke_fx"
rm -rf "$FXPACK"
if [ -n "${SMOKE_FX:-}" ]; then
    mkdir -p "$FXPACK/data/smokefx/function" "$FXPACK/data/minecraft/tags/function"
    printf '{"pack": {"pack_format": 48, "description": "smoke fx"}}\n' > "$FXPACK/pack.mcmeta"
    printf '{"values": ["smokefx:tick"]}\n' > "$FXPACK/data/minecraft/tags/function/tick.json"
    {
        echo 'scoreboard objectives add smokefx dummy'
        echo 'execute if entity @a run scoreboard players add #t smokefx 1'
        echo 'execute unless entity @a run scoreboard players set #t smokefx 0'
        echo 'scoreboard players operation #m smokefx = #t smokefx'
        echo "scoreboard players set #thirty smokefx ${SMOKE_FX_EVERY:-30}"
        echo 'scoreboard players operation #m smokefx %= #thirty smokefx'
        echo 'execute if score #t smokefx matches 560 as @a at @s run fill ~-14 199 ~-3 ~14 199 ~26 minecraft:polished_deepslate'
        echo 'execute if score #t smokefx matches 560 as @a at @s run setblock ~ 203 ~ minecraft:polished_deepslate'
        echo 'execute if score #t smokefx matches 562 as @a at @s run tp @s ~ 204 ~ 0 30'
        echo 'execute if score #t smokefx matches 562 run effect give @a minecraft:night_vision infinite 0 true'
        echo 'execute if score #t smokefx matches 562 run effect give @a minecraft:resistance infinite 255 true'
        echo 'execute if score #t smokefx matches 620 run say SMOKE_FX_START'
        i=0
        for fx in $SMOKE_FX; do
            from=$((620 + i * 120)); to=$((from + 119))
            case "$fx" in
                area:*) echo "execute if score #t smokefx matches $from..$to if score #m smokefx matches 0 as @a at @s positioned ~ 200 ~ rotated ~ 0 run mmmo area ${fx#area:}" ;;
                *) echo "execute if score #t smokefx matches $from..$to if score #m smokefx matches 0 as @a at @s positioned ~ 200 ~ rotated ~ 0 run mmmo fx $fx 4" ;;
            esac
            i=$((i + 1))
        done
    } > "$FXPACK/data/smokefx/function/tick.mcfunction"
fi

if [ -n "${SMOKE_STEPS:-}" ]; then
    python3 - "run/saves/$WORLD/level.dat" <<'EOF2'
import sys
import nbtlib
f = nbtlib.load(sys.argv[1])
f['Data']['allowCommands'] = nbtlib.Byte(1)
f.save()
EOF2
fi

# クライアントのヒープ(2026-12-09)。何も決めないとこの環境では機械のメモリの 1/4(1.5 GB ほど)になり、模型と動きを読んだ後の量(1.3〜1.5 GB)に
# 届いて OutOfMemoryError で落ちる事がある。-Xmx をもう付けている時はそのまま。SMOKE_XMX で変えられる(既定 3g)
case " ${JAVA_TOOL_OPTIONS:-} " in
    *" -Xmx"*) ;;
    *) export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Xmx${SMOKE_XMX:-3g}" ;;
esac

rm -f run/logs/latest.log
before=$(ls run/crash-reports 2>/dev/null | wc -l)
(LIBGL_ALWAYS_SOFTWARE=1 timeout 900 xvfb-run -a -s "-screen 0 854x480x24" ./gradlew runClient -q --offline "-PquickPlay=$WORLD" ${SMOKE_GRADLE_ARGS:-} > client.log 2>&1 &)
joined=0
for i in $(seq 1 120); do
    sleep 5
    if grep -q "logged in with entity" run/logs/latest.log 2>/dev/null; then
        joined=1
        if [ -n "${SMOKE_MOBS:-}" ] && [ -n "${SMOKE_SHOT:-}" ]; then
            xa=$(pgrep -a Xvfb | head -1)
            disp=$(echo "$xa" | grep -oE " :[0-9]+" | head -1 | tr -d ' ')
            auth=$(echo "$xa" | grep -oE "\-auth [^ ]+" | cut -d' ' -f2)
            mkdir -p tools/preview
            sleep 3; [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root tools/preview/client_mobs_1.png
            sleep 4; [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root tools/preview/client_mobs_2.png
        fi
        if [ -n "${SMOKE_FX:-}" ]; then
            xa=$(pgrep -a Xvfb | head -1)
            disp=$(echo "$xa" | grep -oE " :[0-9]+" | head -1 | tr -d ' ')
            auth=$(echo "$xa" | grep -oE "\-auth [^ ]+" | cut -d' ' -f2)
            mkdir -p tools/preview
            rm -f tools/preview/client_fx_*.png
            # 合図を待つ(最大 100 秒)。その後は 1 つ 6 秒: 出てから 0.3・0.6・0.9 秒の頃を撮る(30 tick ごとに出し直している)
            for _ in $(seq 1 500); do grep -q "SMOKE_FX_START" run/logs/latest.log 2>/dev/null && break; sleep 0.2; done
            n=0
            for fx in $SMOKE_FX; do
                name="tools/preview/client_fx_$(printf '%02d' $n)_$(echo "$fx" | tr ':' '_')"
                sleep 0.3; [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root "${name}_a.png"
                sleep 1.4; [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root "${name}_b.png"
                sleep 1.4; [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root "${name}_c.png"
                sleep 2.3
                n=$((n + 1))
            done
        fi
        if [ -n "${SMOKE_STEPS:-}" ]; then
            xa=$(pgrep -a Xvfb | head -1)
            disp=$(echo "$xa" | grep -oE " :[0-9]+" | head -1 | tr -d ' ')
            auth=$(echo "$xa" | grep -oE "\-auth [^ ]+" | cut -d' ' -f2)
            sleep "${SMOKE_STEPS_WAIT:-30}"
            python3 tools/smoke_input.py "$disp" "$auth" "$SMOKE_STEPS" || echo "手順の途中で止まった"
        fi
        sleep "$STAY"
        # SMOKE_SHOT=1 の時は画面を撮る(HUD の見た目の確認用。tools/preview/client_hud.png)
        if [ -n "${SMOKE_SHOT:-}" ]; then
            xa=$(pgrep -a Xvfb | head -1)
            disp=$(echo "$xa" | grep -oE " :[0-9]+" | head -1 | tr -d ' ')
            auth=$(echo "$xa" | grep -oE "\-auth [^ ]+" | cut -d' ' -f2)
            mkdir -p tools/preview
            [ -n "$disp" ] && XAUTHORITY="$auth" import -display "$disp" -window root tools/preview/client_hud.png && echo "画面: tools/preview/client_hud.png"
        fi
        break
    fi
    if [ "$i" -gt 12 ] && ! pgrep -f "devlaunch.Main" > /dev/null; then
        break
    fi
done
alive=0
pgrep -f "devlaunch.Main" > /dev/null && alive=1
stop_game
after=$(ls run/crash-reports 2>/dev/null | wc -l)

echo "--- mmmo のログと、既知の物を除いたエラー"
grep -hE "com\.mmmo|/ERROR\]|/FATAL\]" run/logs/latest.log 2>/dev/null \
    | grep -vE "Missing subtitle|waveycapes|web server|SoundSystem|OpenAL" \
    | sed -E 's/^\[[^]]*\] //' | cut -c1-220 | head -30
if [ "$joined" = 1 ] && [ "$alive" = 1 ] && [ "$after" = "$before" ]; then
    echo "client_smoke OK: ワールドに入り、${STAY} 秒の間クラッシュなし"
else
    echo "client_smoke NG: 参加=$joined 終了時に生存=$alive 新しいクラッシュ報告=$((after - before))(client.log、run/logs/latest.log、run/crash-reports を見る)"
    exit 1
fi
