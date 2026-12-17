"""効果音(打撃・風切り・UI)と sounds.json を作る。python3 tools/gen_sounds.py

打撃は「当たった瞬間の硬い音 + 体に響く低い音 + 刃の短い響き」を重ね、段階(通常・強攻撃・奥義)ごとに重さと長さを変える。
音の名前を足したら、core/registry/ModSounds と lang の subtitles も足す(check_data.py が漏れを見つける)。
"""
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from synth import SR, bp, env, hp, lp, mixl, noise, reverb, sweep, t_, tone, write

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo')
# 依頼者が用意した音(2026-11-17。ここに書いた名前は作らない = 上書きしない。sounds.json には書く)
USER = ['hit/blade', 'hit/spear', 'hit/staff', 'hit/fist', 'swing/light', 'swing/heavy']
# BGM の名前(sounds.json へ書くだけ。足す時は core/registry/ModSounds と ui/BgmRules にも)
MUSIC = ['riefe_plains', 'city', 'town', 'village', 'dungeon', 'boss',
         'elda_forest', 'calm_wastes', 'glacie_mountains', 'nocte_marsh']   # 2026-11-26 追加(tools/cut_bgm.py で切った物)
# 通常攻撃の当たり(2026-11-26。手本の動画に似せて作る。ここでは作らない。sounds.json には 1 つの音に k 種を書く)
# hit/normal = 槍(tools/gen_hit_normal.py)、hit/blade_normal・swing/blade_normal = 剣と短剣(tools/gen_hit_blade.py)
VARIANTS = {'hit/blade_normal': 8, 'swing/blade_normal': 1}   # hit/normal1〜8 のファイルは槍の振り(VARIANT_ALIAS)だけで使う(音の名前 hit.normal は 2026-11-26 に消した)
# 同じファイルを別の音の名前で鳴らす(音の名前 → (ファイル, 種の数, 音量))。槍の振り = 1 本目の当たりの音(2026-11-26。音量は「ちいさい」で 0.55 → 1)
VARIANT_ALIAS = {'swing/spear_normal': ('hit/normal', 8, 1.0)}

S = {}   # 名前(sounds/ からの相対) → (波形, 最大の振幅)
SUB = {}  # イベント名 → 字幕のキー


def hit(weight, length, ring):
    """weight: 低い音の強さ、length: 余韻(秒)、ring: 刃の響きの強さ。"""
    click = hp(noise(0.03), 2500) * env(0.03, 0.0005, curve=5)
    crack = bp(noise(0.09), 900, 5200) * env(0.09, 0.001, curve=4) * 0.8
    thump = sweep(length, 150, 46) * env(length, 0.002, curve=3) * weight
    body = lp(noise(length), 420) * env(length, 0.002, curve=3) * weight * 0.7
    blade = tone(length, 1870, (1, 2.76, 5.4)) * env(length, 0.001, curve=6) * ring
    return mixl(click, crack, thump, body, blade)


# 段階の打撃音(芯の衝撃)。刃の響きは武器の音(hit/blade)へ分けたので、ここでは弱くする(P1 の作り直し 2026-11-11)
S['hit/light'] = (hit(0.7, 0.16, 0.05), 0.62)
S['hit/heavy'] = (reverb(hit(1.25, 0.26, 0.07), 0.35, 0.18), 0.78)
S['hit/ultimate'] = (reverb(mixl(hit(1.7, 0.42, 0.09), sweep(0.5, 70, 30) * env(0.5, 0.004, curve=2.5) * 1.1), 0.6, 0.3), 0.89)

# 武器の音(打撃音に重ねる): 刃 = 金属の短い響きと擦れ、魔力 = 高い音のはじけと泡のような雑音
S['hit/blade'] = (mixl(tone(0.30, 1870, (1, 2.76, 5.4)) * env(0.30, 0.001, curve=6) * 0.55,
                       hp(noise(0.08), 3800) * env(0.08, 0.0008, curve=4) * 0.5), 0.5)
S['hit/arcane'] = (mixl(sweep(0.22, 1600, 620) * env(0.22, 0.002, curve=4) * 0.5,
                        bp(noise(0.25), 2400, 9000) * env(0.25, 0.003, curve=3) * 0.45,
                        tone(0.25, 1320, (1, 2.01)) * env(0.25, 0.002, curve=5) * 0.3), 0.48)

# 材質の音(打撃音に重ねる): 肉 = 鈍く湿った音、スライム = 弾む水っぽい音、硬い物 = 石を打つ乾いた音
S['mat/flesh'] = (mixl(lp(noise(0.14), 700) * env(0.14, 0.001, curve=3.5) * 0.9, sweep(0.12, 180, 80) * env(0.12, 0.002, curve=3) * 0.6), 0.5)
S['mat/slime'] = (mixl(sweep(0.20, 260, 520) * env(0.20, 0.004, curve=2.5) * 0.6, lp(noise(0.2), 1100) * env(0.2, 0.003, curve=3) * 0.6), 0.48)
S['mat/hard'] = (mixl(bp(noise(0.10), 1400, 6000) * env(0.10, 0.0006, curve=5) * 0.9, tone(0.16, 620, (1, 2.3, 3.9)) * env(0.16, 0.001, curve=6) * 0.45), 0.55)


def swing(d, f0, f1, f2, gain):
    """風切り: 帯域を通した雑音の中心を f0 → f1 → f2 と動かす(振りの速い所で高くなる)。"""
    n = int(SR * d)
    k = np.linspace(0, 1, n)
    fc = np.where(k < 0.45, f0 + (f1 - f0) * (k / 0.45) ** 2, f1 + (f2 - f1) * ((k - 0.45) / 0.55))
    x = hp(lp(noise(d), fc), fc * 0.45)
    e = np.sin(np.pi * np.clip(k, 0, 1) ** 0.7) ** 2
    return x * e * gain


S['swing/light'] = (swing(0.18, 500, 3600, 900, 1.0), 0.42)
S['swing/heavy'] = (mixl(swing(0.30, 260, 2400, 500, 1.0), swing(0.30, 120, 700, 200, 0.6)), 0.55)



def cast(d, f0, f1, gain, shimmer):
    """詠唱: 上がっていく澄んだ音 + 放つ瞬間の息のような雑音。"""
    rise = sweep(d, f0, f1) * env(d, 0.01, curve=2.5) * 0.5
    air = bp(noise(d), 1800, 7000) * env(d, d * 0.35, curve=3) * 0.5
    bell = tone(d, f1, (1, 2.01, 3.02)) * env(d, 0.002, curve=5) * shimmer
    return mixl(rise, air, bell) * gain


S['cast/light'] = (cast(0.20, 520, 1250, 1.0, 0.25), 0.40)
S['cast/heavy'] = (reverb(mixl(cast(0.34, 300, 980, 1.0, 0.3), sweep(0.3, 140, 60) * env(0.3, 0.004, curve=3) * 0.7), 0.4, 0.2), 0.55)

# UI: 紙と留め金の小さな音
S['ui/open'] = (mixl(bp(noise(0.12), 1200, 5200) * env(0.12, 0.02, curve=2) * 0.6, tone(0.16, 660, (1, 2.0)) * env(0.16, 0.004, curve=4) * 0.35), 0.4)
S['ui/close'] = (mixl(bp(noise(0.10), 900, 4200) * env(0.10, 0.004, curve=2.5) * 0.6, tone(0.14, 495, (1, 2.0)) * env(0.14, 0.004, curve=4) * 0.35), 0.4)
S['ui/click'] = (mixl(hp(noise(0.02), 3000) * env(0.02, 0.0005, curve=4) * 0.7, tone(0.06, 1320, (1, 2.4)) * env(0.06, 0.001, curve=5) * 0.4), 0.36)

# 敵: 大技の予兆(低いうなりが上がっていく)と、ボスの咆哮
S['mob/telegraph'] = (mixl(sweep(0.6, 70, 160) * env(0.6, 0.25, curve=1.5) * 0.8, bp(noise(0.6), 200, 900) * env(0.6, 0.3, curve=1.5) * 0.35), 0.5)
S['mob/roar'] = (reverb(mixl(sweep(1.2, 110, 55) * env(1.2, 0.08, curve=1.8), bp(noise(1.2), 150, 1400) * env(1.2, 0.1, curve=1.6) * 0.7), 0.6, 0.3), 0.8)

# ---- 爽快な打撃と振り(依頼者の指示 2026-11-24「戦っていて爽快感がある物に置き換えたい。試しの例」)
# 手本の動画の打撃音は、明るい芯(重心 2〜4kHz)の歯切れのよい音に低い音の芯が付いて、0.1〜0.25 秒で切れる。
# ここでは「ごく短いクリック + 歪ませて粗くしたザクッという中域 + 下がっていく低い打ち込み + 短い高いはじけ」を重ね、最後に軽く歪ませて前へ出す。
# ドット調の見た目に合わせ、中域は標本を間引いて少し 8bit 風に粗くする。前の音は消さない(sounds.json の向き先だけ変える: ALIAS)。


def drive(x, k):
    return np.tanh(x * k) / np.tanh(k)


def crush(x, hold, bits):
    """標本を hold 個ずつ同じ値にし、bits 段に丸める(粗い 8bit 風の質感)。"""
    y = np.repeat(x[::hold], hold)[:len(x)]
    q = 2 ** (bits - 1)
    return np.round(y * q) / q


def crunch_hit(weight, length, grit):
    click = hp(noise(0.006), 3000) * env(0.006, 0.0002, curve=3) * 1.4
    crunch = crush(drive(bp(noise(0.07 + 0.03 * weight), 1100, 6500), 3.5), 3, 6) * env(0.07 + 0.03 * weight, 0.0008, curve=3.2) * grit
    punch = drive(sweep(length, 190, 48) * env(length, 0.0015, curve=2.6), 2.2) * weight
    snap = tone(0.05, 2350, (1, 1.5, 2.25)) * env(0.05, 0.0005, curve=5) * 0.35
    return drive(mixl(click, crunch, punch, snap), 1.6)


def crunch_swing(d, f0, f1, f2, gain, low):
    x = swing(d, f0, f1, f2, gain)
    x = mixl(x, crush(x, 2, 7) * 0.4)
    if low:
        x = mixl(x, sweep(d, 160, 70) * np.sin(np.pi * np.clip(t_(d) / d, 0, 1)) ** 2 * low)
    return x


S['hit/crunch_light'] = (crunch_hit(0.8, 0.13, 0.9), 0.7)
S['hit/crunch_heavy'] = (mixl(crunch_hit(1.25, 0.22, 1.0), crush(lp(noise(0.3), 900), 4, 6) * env(0.3, 0.002, curve=3) * 0.5), 0.8)
S['hit/crunch_ultimate'] = (reverb(mixl(crunch_hit(1.6, 0.34, 1.1), crush(lp(noise(0.7), 700), 4, 6) * env(0.7, 0.003, curve=2.4) * 0.9,
                                        sweep(0.6, 90, 32) * env(0.6, 0.004, curve=2.2) * 0.9), 0.5, 0.25), 0.9)
S['mat/crunch_flesh'] = (crush(mixl(lp(noise(0.1), 1400) * env(0.1, 0.0008, curve=3.5), sweep(0.09, 240, 90) * env(0.09, 0.001, curve=3) * 0.7), 3, 6), 0.55)
S['swing/crunch_light'] = (crunch_swing(0.13, 700, 4200, 1300, 1.0, 0.0), 0.5)
S['swing/crunch_heavy'] = (crunch_swing(0.22, 300, 3000, 700, 1.0, 0.55), 0.6)

# 音の名前 → 鳴らすファイル(向き先だけ変える。前の音のファイルは 2026-11-26 の総点検で消した。戻す時はここを消して gen_sounds を流す)
ALIAS = {'hit/light': 'hit/crunch_light', 'hit/heavy': 'hit/crunch_heavy', 'hit/ultimate': 'hit/crunch_ultimate', 'mat/flesh': 'mat/crunch_flesh',
         'swing/light': 'swing/crunch_light', 'swing/heavy': 'swing/crunch_heavy'}
EVENTLESS = set(ALIAS.values())   # ファイルだけ(音の名前は作らない)

SUBTITLE = {'hit': 'subtitles.mmmo.hit', 'mat': 'subtitles.mmmo.hit', 'swing': 'subtitles.mmmo.swing', 'cast': 'subtitles.mmmo.cast', 'mob': 'subtitles.mmmo.mob'}


def main():
    sounds = {}
    for name in list(S) + [n for n in USER if n not in S]:
        if name not in USER and name not in ALIAS:   # 向き先を変えた前の音のファイルは書かない(2026-11-26 総点検で消した)
            x, peak = S[name]
            write(os.path.join(RES, 'sounds', name + '.ogg'), x, peak)
        if name in EVENTLESS:
            continue
        group = name.split('/')[0]
        ev = name.replace('/', '.')
        entry = {'sounds': [{'name': 'mmmo:' + ALIAS.get(name, name)}]}
        if group in SUBTITLE:
            entry['subtitle'] = SUBTITLE[group]
        sounds[ev] = entry
    for name, k in VARIANTS.items():
        sounds[name.replace('/', '.')] = {'sounds': [{'name': 'mmmo:%s%d' % (name, i)} for i in range(1, k + 1)],
                                          'subtitle': SUBTITLE[name.split('/')[0]]}
    for name, (src, k, vol) in VARIANT_ALIAS.items():
        sounds[name.replace('/', '.')] = {'sounds': [{'name': 'mmmo:%s%d' % (src, i), 'volume': vol} for i in range(1, k + 1)],
                                          'subtitle': SUBTITLE[name.split('/')[0]]}
    # BGM(依頼者が用意した曲。sounds/music/<名前>.ogg。曲のファイルは作らない。流しながら読む = stream)
    for name in MUSIC:
        sounds['music.' + name] = {'sounds': [{'name': 'mmmo:music/' + name, 'stream': True}]}
    with open(os.path.join(RES, 'sounds.json'), 'w', encoding='utf-8') as f:
        json.dump(sounds, f, indent=2)
        f.write('\n')
    print(len(S), 'sounds:', ' '.join(sorted(sounds)))


if __name__ == '__main__':
    main()
