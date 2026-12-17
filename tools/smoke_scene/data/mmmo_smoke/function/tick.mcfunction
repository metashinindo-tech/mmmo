# 起動確認の場面(SMOKE_SCENE=1 の時だけ client_smoke.sh が世界へ入れる): プレイヤーの 3 ブロック前に動かない敵を立たせ、10 tick ごとに叩く
# ダメージ数値・被弾の動き・体力の帯などを画面で撮るため。倒れたら立て直す
scoreboard objectives add mmmo_smoke dummy
scoreboard players add #t mmmo_smoke 1
execute if score #t mmmo_smoke matches 200.. unless score #shown mmmo_smoke matches 1 at @p positioned ^ ^ ^3 run summon mmmo:plains_wolf ~ ~ ~ {NoAI:1b,Tags:["mmmo_smoke_target"],PersistenceRequired:1b,Rotation:[180f,0f]}
execute if score #t mmmo_smoke matches 200.. if score #t mmmo_smoke matches 0.. run scoreboard players operation #m mmmo_smoke = #t mmmo_smoke
scoreboard players set #ten mmmo_smoke 10
execute if score #t mmmo_smoke matches 200.. run scoreboard players operation #m mmmo_smoke %= #ten mmmo_smoke
execute if score #t mmmo_smoke matches 200.. if score #m mmmo_smoke matches 0 as @p run damage @e[tag=mmmo_smoke_target,limit=1] 3 minecraft:player_attack by @s
# 斬撃の筋・閃光・輪も同じ時に出す(粒子の作成と描画の確認。dx = 大きさ、dy = 傾き)
execute if score #t mmmo_smoke matches 200.. if score #m mmmo_smoke matches 0 at @e[tag=mmmo_smoke_target,limit=1] run particle mmmo:hit_slash ~ ~0.8 ~ 1.4 0.6 0 1 0 force
execute if score #t mmmo_smoke matches 200.. if score #m mmmo_smoke matches 0 at @e[tag=mmmo_smoke_target,limit=1] run particle mmmo:hit_flash ~ ~0.8 ~ 0.9 0 0 1 0 force
# 見本の敵(動かない)を1回だけ並べる: 左にゴブリン、右に猪、奥に番人、手前右にスライム
execute if score #t mmmo_smoke matches 200.. unless score #shown mmmo_smoke matches 1 at @p positioned ^2.5 ^ ^4 run summon mmmo:goblin ~ ~ ~ {NoAI:1b,Tags:["mmmo_smoke_show","mmmo_smoke_goblin"],PersistenceRequired:1b,Rotation:[180f,0f]}
execute if score #t mmmo_smoke matches 200.. unless score #shown mmmo_smoke matches 1 at @p positioned ^-3 ^ ^4.5 run summon mmmo:horned_boar ~ ~ ~ {NoAI:1b,Tags:["mmmo_smoke_show","mmmo_smoke_horned_boar"],PersistenceRequired:1b,Rotation:[150f,0f]}
execute if score #t mmmo_smoke matches 200.. unless score #shown mmmo_smoke matches 1 at @p positioned ^ ^ ^9 run summon mmmo:gale_warden ~ ~ ~ {NoAI:1b,Tags:["mmmo_smoke_show","mmmo_smoke_gale_warden"],PersistenceRequired:1b,Rotation:[180f,0f]}
execute if score #t mmmo_smoke matches 200.. unless score #shown mmmo_smoke matches 1 at @p positioned ^-1.8 ^ ^2.2 run summon mmmo:meadow_slime ~ ~ ~ {NoAI:1b,Tags:["mmmo_smoke_show","mmmo_smoke_meadow_slime"],PersistenceRequired:1b,Rotation:[200f,0f]}
execute if score #t mmmo_smoke matches 200.. run scoreboard players set #shown mmmo_smoke 1
