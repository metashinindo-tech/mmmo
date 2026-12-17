"""Epic Fight の人型(biped)の動きをコードから作る道具。プレイヤーの動きはこの形式(E2 案1)。

骨組みは Epic Fight の jar の animmodels/entity/biped.json(armature)を読む。jar は gradle のキャッシュから探す
(gradle.properties の epicfight_version)。EF の素材はリポジトリに写さない。

姿勢の決め方: 骨ごとに「世界の軸まわりの回転」を与え、子の骨へ順に伝える。書き出す時に親からの相対の行列へ直す。
世界の軸(EF の roll_forward / step_right の Root の動きで確かめた): X = 右(+)、Y = 前(+)、Z = 上(+)。
回転の向き(下げた腕で言うと):
  x +θ = 腕が前へ上がる(-θ で後ろへ)。体なら +θ で後ろへ反る。
  y -θ = 右腕が右横へ開く(+θ で左へ)。体なら +θ で右へ傾く。
  z +θ = 上から見て反時計回り(左へひねる)。-θ で右へひねる。
武器は Tool_R の骨の -Z の向きに伸びる(EF の剣の当たり判定 ColliderPreset.SWORD の中心が z=-0.35)。休めの姿勢では前(+Y)を向く。
向きの正負は preview() の絵で必ず確かめる(KNOWHOW §6.9「回転の符号」)。

書き出し: write_anim() が EF の animation json を書く。キーの間は EF が直線で補う。緩急はキーの時刻の置き方で作る。
"""
import glob
import json
import math
import os
import re
import zipfile

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..')


def find_ef_jar():
    """gradle のキャッシュから Epic Fight の jar を探す(./gradlew build を1回通した後にある)。"""
    props = open(os.path.join(ROOT, 'gradle.properties'), encoding='utf-8').read()
    ver = re.search(r'^epicfight_version=(\S+)', props, re.M).group(1)
    hits = glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/maven.modrinth/epic-fight/%s/*/epic-fight-%s.jar' % (ver, ver)))
    if not hits:
        raise SystemExit('Epic Fight の jar が見つからない。先に ./gradlew build を通すこと(版 %s)' % ver)
    return hits[0]


def read_ef_json(path):
    """EF の jar の中の json を読む(例: assets/epicfight/animmodels/entity/biped.json)。"""
    with zipfile.ZipFile(find_ef_jar()) as z:
        return json.loads(z.read(path))


def rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == 'x':
        m = [[1, 0, 0], [0, c, -s], [0, s, c]]
    elif axis == 'y':
        m = [[c, 0, s], [0, 1, 0], [-s, 0, c]]
    else:
        m = [[c, -s, 0], [s, c, 0], [0, 0, 1]]
    return np.array(m)


def rots(*pairs):
    """('x', 度), ('z', 度) ... の順に掛けた回転。"""
    m = np.eye(3)
    for ax, d in pairs:
        m = rot(ax, d) @ m
    return m


class Rig:
    """EF の人型の骨組み。rest = 親からの相対、world = 休めの姿勢での世界の行列。"""

    def __init__(self, armature=None):
        arm = (armature or read_ef_json('assets/epicfight/animmodels/entity/biped.json')['armature'])['hierarchy']
        self.rest, self.parent, self.order = {}, {}, []

        def walk(n, p=None):
            self.rest[n['name']] = np.array(n['transform'], float).reshape(4, 4)
            self.parent[n['name']] = p
            self.order.append(n['name'])
            for c in n.get('children', []):
                walk(c, n['name'])
        for h in arm:
            walk(h)
        self.world = {}
        for j in self.order:
            p = self.parent[j]
            self.world[j] = self.rest[j] if p is None else self.world[p] @ self.rest[j]

    def pose(self, spin=None, absolute=None, move=None):
        """spin: 骨 → 世界の軸まわりの回転(その骨の位置が中心。子にも伝わる)。
        absolute: 骨 → 世界での向き(休めの向きに掛ける。子には伝えない。Tool_R など)。
        move: 骨 → 世界での平行移動 (x, y, z)(Root を沈める・踏み込むなど。子にも伝わる)。
        戻り値: (骨 → 親からの相対の行列, 骨 → 世界の行列)。"""
        spin, absolute, move = spin or {}, absolute or {}, move or {}
        new = {}
        for j in self.order:
            p = self.parent[j]
            w = self.world[j].copy() if p is None else new[p] @ np.linalg.inv(self.world[p]) @ self.world[j]
            if j in spin:
                r = np.eye(4)
                r[:3, :3] = spin[j]
                pos = w[:3, 3].copy()
                w = r @ w
                w[:3, 3] = pos
            if j in absolute:
                w = w.copy()
                w[:3, :3] = absolute[j] @ self.world[j][:3, :3]
            if j in move:
                w = w.copy()
                w[:3, 3] += np.array(move[j], float)
            new[j] = w
        local = {}
        for j in self.order:
            p = self.parent[j]
            local[j] = new[j] if p is None else np.linalg.inv(new[p]) @ new[j]
        return local, new

    def world_of(self, local):
        """親からの相対の行列 → 世界の行列(EF の json を読んで絵にする時に使う)。"""
        w = {}
        for j in self.order:
            p = self.parent[j]
            m = local.get(j, self.rest[j])
            w[j] = m if p is None else w[p] @ m
        return w


def write_anim(rig, frames, path):
    """frames: [(時刻(秒), 骨 → 親からの相対の行列)]。EF の animation json を書く。"""
    anim = []
    for j in rig.order:
        anim.append({'name': j, 'time': [round(t, 4) for t, _ in frames],
                     'transform': [[round(float(v), 6) for v in m[j].reshape(-1)] for _, m in frames]})
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump({'animation': anim}, f, separators=(',', ':'))


def read_anim(rig, data):
    """EF の animation json(dict)→ [(時刻, 骨 → 相対の行列)]。骨ごとにキーの時刻が違う時は、その時刻以前の最後のキーを使う。"""
    tracks = {e['name']: (e['time'], [np.array(m, float).reshape(4, 4) for m in e['transform']]) for e in data['animation']}
    times = sorted({t for ts, _ in tracks.values() for t in ts})
    frames = []
    for t in times:
        local = {}
        for j, (ts, ms) in tracks.items():
            k = max([i for i, x in enumerate(ts) if x <= t + 1e-6] or [0])
            local[j] = ms[k]
        frames.append((t, local))
    return frames


# ------------------------------------------------------------------ プレビュー(棒人間のコマ並べ)
_BONE_COL = {'R': (235, 120, 90), 'L': (90, 160, 235)}


def weapon_tip(world, length=0.9):
    """武器の先の位置(世界)。Tool_R の骨の -Z へ length 伸ばす。"""
    tr = world['Tool_R']
    return tr[:3, 3] + tr[:3, :3] @ np.array([0, 0, -length])


def preview(rig, frames, out, marks=None, title='', weapon=0.9, cell=170):
    """frames をコマ並べにして png に書く。上段 = 後ろから(画面右 = 体の右)、下段 = 左横から(画面右 = 前)。
    赤 = 右半身、青 = 左半身、黄 = 武器。marks: {時刻: ラベル}(当たりの始まりなど)をコマの上に書く。"""
    marks = marks or {}
    n = len(frames)
    W, H = cell * n, cell * 2 + 46
    img = Image.new('RGB', (W, H), (38, 40, 48))
    dr = ImageDraw.Draw(img)
    scale = cell / 2.9
    for i, (t, local) in enumerate(frames):
        world = rig.world_of(local)
        for row, view in enumerate(('back', 'side')):
            ox, oy = cell * i + cell / 2, 28 + cell * (row + 1) - 14

            def P(v):
                return (ox + v[0] * scale, oy - v[2] * scale) if view == 'back' else (ox + v[1] * scale, oy - v[2] * scale)
            dr.line([(cell * i + 6, oy), (cell * (i + 1) - 6, oy)], fill=(70, 72, 80))
            for j in rig.order:
                p = rig.parent[j]
                if p is None:
                    continue
                col = _BONE_COL[j[-1]] if j.endswith(('_R', '_L')) else (220, 220, 220)
                dr.line([P(world[p][:3, 3]), P(world[j][:3, 3])], fill=col, width=3)
            h = world['Head']
            x, y = P(h[:3, 3] + h[:3, 1] * 0.28)
            dr.ellipse([x - 7, y - 7, x + 7, y + 7], outline=(220, 220, 220), width=2)
            dr.line([P(world['Tool_R'][:3, 3]), P(weapon_tip(world, weapon))], fill=(250, 220, 90), width=2)
            if 'Tool_L' in world:   # 左手の武器(二刀流。2026-11-17)。水色
                tl = world['Tool_L']
                dr.line([P(tl[:3, 3]), P(tl[:3, 3] + tl[:3, :3] @ np.array([0, 0, -weapon]))], fill=(120, 220, 250), width=2)
        key = next((m for m in marks if abs(m - t) < 1e-6), None)
        dr.text((cell * i + 6, 8), '%.2fs' % t + ('  ' + marks[key] if key is not None else ''), fill=(250, 220, 90) if key is not None else (200, 200, 200))
    dr.text((6, H - 30), 'upper: from behind (right = body right) / lower: from left side (right = forward)', fill=(150, 150, 160))
    if title:
        dr.text((6, H - 15), title, fill=(150, 150, 160))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    return out
