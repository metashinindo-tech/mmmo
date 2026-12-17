"""ファンタジーの敵 22 体のモデル(2026-12-10。依頼者が絵を承認)。tools/gen_fantasy_mobs.py が使う。

model_dsl の箱で組み、vanilla_geo で書き出す。座標は model_dsl と同じ(1/16 ブロック、y 下向き、足元 y=24、前が z 負)。
方向(st): base = 今の敵に合わせる、dark = 暗め。依頼者の決定で 1 体に 1 つ(STYLE)。pilot の 4 体だけは 3 方向(vivid も)の色を持つ。
"""
import math

from model_dsl import Model


def rad(d):
    return math.radians(d)


class B:
    """組み立て係。pal: 名前 → (kind, (r,g,b))。"""

    def __init__(self, pal):
        self.m = Model()
        self.pal = pal
        self.ids, self.mats, self.dec = {}, {}, []

    def M(self, key):
        if key not in self.ids:
            i = len(self.ids)
            self.ids[key] = i
            self.mats[i] = self.pal[key]
        return self.ids[key]

    def part(self, parent, off=(0, 0, 0), rot=(0, 0, 0), name=None):
        return self.m.part(parent, off, tuple(rad(v) for v in rot), name)

    def box(self, parent, key, x, y, z, w, h, d, off=(0, 0, 0), rot=(0, 0, 0)):
        return self.m.box(parent, self.M(key), x, y, z, w, h, d, off, tuple(rad(v) for v in rot))

    def fan(self, parent, key, off, yaw, tilt, bx, roll=0):
        """向き yaw(度)へ tilt(度)だけ倒した箱。bx は上へ伸びる箱 (x,y,z,w,h,d)。"""
        q = self.m.part(parent, off, (0, rad(yaw), 0))
        return self.m.box(q, self.M(key), *bx, rot=(rad(tilt), 0, rad(roll)))

    def frame(self, parent, off, yaw, tilt, roll=0):
        """向き yaw へ tilt だけ倒した枠(名前なし = 親の骨にまとまる)。この枠の -y が伸びる向き。"""
        q = self.m.part(parent, off, (0, rad(yaw), 0))
        return self.m.part(q, (0, 0, 0), (rad(tilt), 0, rad(roll)))

    def horse(self, body_y, bw, bh, bl, leg_t, keys=('hide', 'hide2', 'hoof')):
        """馬の胴と脚 4 本。骨: body leg_fl/fr/hl/hr(+ shin_*)。返り値: body。"""
        k1, k2, k3 = keys
        body = self.part(self.m.root, (0, body_y, 0), name='body')
        self.box(body, k1, -bw / 2, -bh / 2, -bl / 2, bw, bh, bl)
        top = body_y + bh / 2 - 1
        L = 24 - top
        for name, x, z in (('fl', 1, -1), ('fr', -1, -1), ('hl', 1, 1), ('hr', -1, 1)):
            g = self.part(body, (x * (bw / 2 - leg_t / 2 - 0.3), bh / 2 - 1, z * (bl / 2 - leg_t / 2 - 0.5)), name='leg_' + name)
            u = L * 0.52
            self.box(g, k1, -leg_t / 2 - 0.3, -2, -leg_t / 2 - 0.3, leg_t + 0.6, u + 2, leg_t + 0.6)
            sh = self.part(g, (0, u, 0), name='shin_' + name)
            t2 = leg_t * 0.7
            self.box(sh, k2, -t2 / 2, 0, -t2 / 2, t2, L - u - 1.5, t2)
            self.box(sh, k3, -t2 / 2 - 0.4, L - u - 1.5, -t2 / 2 - 0.4, t2 + 0.8, 1.5, t2 + 0.8)
        return body

    def decal(self, key, part, x, y, z, w, h, d):
        self.dec.append((self.M(key), part, x, y, z, w, h, d))

    def mirror(self, fn):
        for s, sx in (('l', 1), ('r', -1)):
            fn(s, sx)


# ------------------------------------------------------------------ マンドラゴラ(平原。根の人型、大きな葉の冠)
def mandragora(st):
    P = {
        'base': dict(root=('skin', (196, 168, 118)), root2=('wood', (150, 118, 80)), leaf=('moss', (86, 150, 58)), leaf2=('moss', (62, 120, 46)),
                     mouth=('flat', (44, 26, 22)), eye=('eye', (250, 226, 110)), tooth=('bone', (232, 222, 190)), acc=('moss', (210, 90, 110))),
        'vivid': dict(root=('skin', (222, 190, 138)), root2=('wood', (172, 132, 88)), leaf=('moss', (92, 196, 84)), leaf2=('moss', (60, 160, 96)),
                      mouth=('glow', (255, 150, 60)), eye=('eye', (120, 255, 220)), tooth=('bone', (240, 232, 200)), acc=('glow', (255, 110, 200))),
        'dark': dict(root=('wood', (112, 92, 74)), root2=('wood', (78, 62, 52)), leaf=('moss', (70, 56, 76)), leaf2=('moss', (52, 44, 58)),
                     mouth=('flat', (24, 12, 14)), eye=('eye', (255, 60, 40)), tooth=('bone', (196, 184, 160)), acc=('bone', (66, 56, 56))),
    }[st]
    b = B(P)
    body = b.part(b.m.root, (0, 17, 0), name='body')
    for s, sx in (('l', 1), ('r', -1)):
        th = b.part(body, (sx * 2.2, 0, 0), (0, 0, -sx * 6), name='thigh_' + s)
        b.box(th, 'root', -1.5, 0, -1.5, 3, 4, 3)
        sh = b.part(th, (0, 4, 0), name='shin_' + s)
        b.box(sh, 'root2', -1, 0, -1, 2, 3, 2)
        ft = b.part(sh, (0, 3, 0), name='foot_' + s)
        b.box(ft, 'root2', -1.5, -1, -2.5, 3, 1, 4)
        for k in (-1, 1):   # 根の指
            b.box(ft, 'root2', -0.5, -1, -4.5, 1, 1, 2, off=(k * 1.2, 0, 0), rot=(0, k * 25, 0))
    torso = b.part(body, (0, 0, 0), name='torso')
    b.box(torso, 'root', -4.5, -11, -4, 9, 11, 8)
    b.box(torso, 'root', -5.5, -8, -4.5, 11, 6, 9)          # 太い胴(塊根)
    b.box(torso, 'root2', -3.5, -13, -3, 7, 2, 6)
    b.box(torso, 'root2', -3.5, 0, -3, 7, 1, 6)
    for (x, y, z, ry, rz) in ((5.5, -6, 0, 0, -60), (-5.5, -4, 1, 0, 60), (2, -2, 4.5, 30, 0), (-3, -9, 4, -20, 0)):   # 髭根
        b.box(torso, 'root2', -0.5, 0, -0.5, 1, 4, 1, off=(x, y, z), rot=(40 if z > 0 else 0, ry, rz))
    b.box(torso, 'root2', -4, -10.5, -4.6, 8, 1, 1, rot=(0, 0, 0))   # 眉の皺
    jaw = b.part(torso, (0, -3.5, -4.2), (18, 0, 0), name='jaw')
    b.box(jaw, 'root', -3, 0, -1, 6, 1.5, 1.5)
    b.decal('mouth', torso, -3, -7, -5, 6, 3.5, 1)       # 叫ぶ口
    b.decal('tooth', torso, -2.5, -7, -5, 1, 1, 1); b.decal('tooth', torso, 1.5, -7, -5, 1, 1, 1)
    b.decal('eye', torso, -3, -9.5, -4.6, 2, 1, 1); b.decal('eye', torso, 1, -9.5, -4.6, 2, 1, 1)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 5.5, -8, 0), (-10, 0, -sx * 25), name='arm_' + s)
        b.box(a, 'root', -1, 0, -1, 2, 5, 2)
        fa = b.part(a, (0, 5, 0), (-20, 0, 0), name='forearm_' + s)
        b.box(fa, 'root2', -0.75, 0, -0.75, 1.5, 4, 1.5)
        for k in (-1, 0, 1):
            b.box(fa, 'root2', -0.3, 3.5, -0.3, 0.6, 3 if st == 'dark' else 2, 0.6, rot=(0, 0, k * 22))
    head = b.part(torso, (0, -13, 0), name='head')
    n = 7
    droop = 105 if st == 'dark' else 38
    for i in range(n):
        yaw = i * 360 / n + 10
        L = 14 if i % 2 == 0 else 11
        b.fan(head, 'leaf' if i % 2 == 0 else 'leaf2', (0, 0, 0), yaw, droop, (-2, -L, -0.5, 4, L, 1))
        b.fan(head, 'leaf2', (0, 0, 0), yaw, droop, (-0.5, -L + 1, -0.9, 1, L - 2, 1))   # 葉脈
    for yaw in (0, 180):
        b.fan(head, 'leaf', (0, 0, 0), yaw, 10 if st != 'dark' else 60, (-1.5, -10, -0.5, 3, 10, 1))
    if st == 'vivid':   # 頭頂の光る花と、胴の光る紋
        fl = b.part(head, (0, -11, 0), name='flower')
        for i in range(5):
            b.fan(fl, 'acc', (0, 0, 0), i * 72, 70, (-1.5, -5, -0.5, 3, 5, 1))
        b.box(fl, 'eye', -1, -1.5, -1, 2, 2, 2)
        for (x, y) in ((-4, -3), (3, -3), (-5, -6), (4, -6)):
            b.decal('acc', torso, x, y, -5, 1, 2, 1)
    elif st == 'dark':  # 棘と、胴の割れ目
        for (x, y, z, rx, rz) in ((4.5, -9, -2, 0, -50), (-4.5, -9, -2, 0, 50), (0, -12, 3, 50, 0), (3, -4, 4, 45, -20), (-3, -6, 4, 45, 20), (0, -11, -3, -40, 0)):
            b.box(torso, 'acc', -0.5, -3, -0.5, 1, 3, 1, off=(x, y, z), rot=(rx, 0, rz))
        b.decal('mouth', torso, 3, -10, -4.6, 1, 6, 1)
    return b


# ------------------------------------------------------------------ マンティコア(荒野の精鋭。獅子の体・蝙蝠の翼・蠍の尾・人の顔)
def manticore(st):
    P = {
        'base': dict(fur=('fur', (192, 142, 80)), fur2=('fur', (160, 112, 62)), mane=('fur', (150, 66, 42)), face=('skin', (214, 168, 136)),
                     wing=('leather', (112, 62, 52)), wbone=('bone', (150, 110, 90)), tail=('hide', (126, 44, 38)), sting=('bone', (226, 214, 180)),
                     eye=('eye', (255, 210, 80)), mouth=('flat', (60, 22, 20)), tooth=('bone', (236, 228, 200)), acc=('metal', (200, 160, 70))),
        'vivid': dict(fur=('fur', (220, 162, 78)), fur2=('fur', (186, 128, 60)), mane=('fur', (210, 52, 50)), face=('skin', (230, 180, 146)),
                      wing=('leather', (120, 56, 150)), wbone=('metal', (222, 178, 70)), tail=('hide', (150, 40, 60)), sting=('glow', (150, 255, 90)),
                      eye=('eye', (255, 120, 255)), mouth=('flat', (70, 20, 30)), tooth=('bone', (240, 232, 205)), acc=('glow', (255, 200, 80))),
        'dark': dict(fur=('fur', (70, 58, 54)), fur2=('fur', (50, 42, 40)), mane=('fur', (104, 98, 96)), face=('bone', (200, 190, 168)),
                     wing=('leather', (56, 44, 46)), wbone=('bone', (170, 160, 140)), tail=('hide', (46, 40, 44)), sting=('bone', (190, 180, 160)),
                     eye=('eye', (255, 60, 30)), mouth=('flat', (20, 10, 10)), tooth=('bone', (210, 200, 180)), acc=('metal', (90, 88, 92))),
    }[st]
    b = B(P)
    body = b.part(b.m.root, (0, 11, 0), name='body')
    b.box(body, 'fur', -5, -5, -4, 10, 10, 14)
    b.box(body, 'fur', -5.5, -6, -11, 11, 11, 8)          # 胸
    b.box(body, 'fur2', -4.5, 4, -9, 9, 1, 16)            # 腹
    for name, x, z, fore in (('leg_fl', 1, -7, True), ('leg_fr', -1, -7, True), ('leg_hl', 1, 7, False), ('leg_hr', -1, 7, False)):
        g = b.part(body, (x * 3.6, 3 if fore else 2, z), name=name)
        if fore:
            b.box(g, 'fur', -2, -2, -2, 4, 7, 4)
            b.box(g, 'fur2', -1.5, 5, -1.5, 3, 4, 3)
            b.box(g, 'fur2', -2.5, 8, -3.5, 5, 2, 5)
        else:
            b.box(g, 'fur', -2.5, -4, -3, 5, 8, 6)
            b.box(g, 'fur2', -1.5, 4, -0.5, 3, 5, 3)
            b.box(g, 'fur2', -2.5, 9, -2.5, 5, 2, 5)
        for k in (-1.4, 0, 1.4):
            b.box(g, 'sting', -0.4, (8 if fore else 9) + 1, -0.5, 0.8, 1, 1, off=(k, 0, -3.5 if fore else -2.5))
    head = b.part(body, (0, -3, -11), name='head')
    b.box(head, 'mane', -7.5, -9, -1, 15, 17, 5)          # 鬣(顔の後ろの大きな輪)
    for i in range(9):
        b.fan(head, 'mane', (0, -1, 2), 180, 0, (-1.5, -11, -1, 3, 11, 3), roll=-80 + i * 20)
    b.box(head, 'face', -3.5, -4, -6, 7, 8, 6)
    b.box(head, 'face', -1, -1.5, -7, 2, 2.5, 1)           # 鼻
    b.box(head, 'face', -3.5, -4.6, -6.4, 7, 1, 1)          # 眉
    jaw = b.part(head, (0, 3, -0.5), (14, 0, 0), name='jaw')
    b.box(jaw, 'face', -3, 0, -5.5, 6, 2, 5.5)
    b.decal('mouth', head, -3, 2, -6.5, 6, 2, 1)
    for x in (-2.5, -1, 0.5, 2):
        b.decal('tooth', head, x - 0.25, 2.7, -6.5, 0.9, 1, 1)
    b.decal('eye', head, -3, -3, -6.5, 2, 1, 1); b.decal('eye', head, 1, -3, -6.5, 2, 1, 1)
    if st != 'base':   # 角
        for sx in (-1, 1):
            hn = b.part(head, (sx * 3, -4, -3), (-30, 0, sx * 35))
            b.box(hn, 'acc' if st == 'vivid' else 'sting', -1, -5, -1, 2, 5, 2)
            b.box(hn, 'acc' if st == 'vivid' else 'sting', -0.5, -8, -0.5, 1, 3, 1, rot=(-25, 0, 0))
    # 翼
    for s, sx in (('l', 1), ('r', -1)):
        w = b.part(body, (sx * 5, -5, -6), (0, sx * 20, -sx * 35), name='wing_' + s)
        x0 = 0 if sx > 0 else -13
        b.box(w, 'wbone', x0, -1, -1, 13, 2, 2)
        b.box(w, 'wing', x0, -0.5, 1, 13, 1, 10)
        if st == 'dark':
            b.box(w, 'wing', x0 + (4 if sx > 0 else 0), -0.5, 11, 9, 1, 3)
        wt = b.part(w, (sx * 13, 0, 0), (0, sx * 25, -sx * 18), name='wingtip_' + s)
        x1 = 0 if sx > 0 else -12
        b.box(wt, 'wbone', x1, -1, -0.8, 12, 1.6, 1.6)
        for k in range(4):   # 指の骨
            b.box(wt, 'wbone', -0.5, -0.8, 0, 1, 1.2, 14 - k * 2, off=(sx * (1 + k * 3.4), 0, 0), rot=(0, sx * (-10 + k * 8), 0))
        if st == 'dark':
            for k in range(3):
                b.box(wt, 'wing', (0 if sx > 0 else -2) + sx * (2 + k * 3.4), -0.3, 1, 2, 1, 6 + k * 2 - 2 * (k % 2))
        else:
            b.box(wt, 'wing', x1, -0.3, 0.8, 12, 1, 12)
    # 蠍の尾
    prev, sz = body, 3.4
    off = (0, -3, 10)
    for i in range(7):
        sg = b.part(prev, off, (20 if i else 62, 0, 0), name='tail' if i == 0 else 'tail%d' % i)
        b.box(sg, 'tail', -sz / 2, -sz / 2, 0, sz, sz, 4.2)
        b.box(sg, 'fur2' if st == 'base' else 'tail', -sz / 2 - 0.3, -sz / 2 - 0.3, 3, sz + 0.6, 1, 1.2)   # 節の縁
        if st == 'dark':
            b.box(sg, 'sting', -0.5, -sz / 2 - 2, 1.5, 1, 2, 1)
        prev, off, sz = sg, (0, 0, 4), max(2.2, sz - 0.2)
    st_ = b.part(prev, (0, 0, 4), (20, 0, 0), name='stinger')
    b.box(st_, 'tail', -2.5, -2.5, 0, 5, 5, 4)
    b.box(st_, 'sting', -0.75, -0.75, 4, 1.5, 1.5, 4, rot=(30, 0, 0))
    if st == 'vivid':
        for i in range(5):   # 背の光る棘
            b.box(body, 'acc', -0.5, -8, -0.5, 1, 3, 1, off=(0, 0, -8 + i * 4), rot=(-20, 0, 0))
        b.decal('acc', body, -5.6, -2, -2, 0.6, 1, 10); b.decal('acc', body, 5, -2, -2, 0.6, 1, 10)
    elif st == 'dark':
        for i in range(6):   # 背骨の棘
            b.box(body, 'sting', -0.75, -9, -0.75, 1.5, 4, 1.5, off=(0, 0, -9 + i * 3.6), rot=(-25, 0, 0))
        b.box(head, 'acc', -5, 6, -4, 10, 2, 6)                # 鉄の首輪
        for k in range(3):
            b.box(head, 'acc', -0.5, 8 + k * 2, -2, 1, 2, 1, rot=(0, 0, 0))
    return b


# ------------------------------------------------------------------ ランプの魔人(荒野。煙の下半身、金の腕輪、地面のランプ)
def lamp_djinn(st):
    P = {
        'base': dict(skin=('skin', (84, 124, 200)), skin2=('skin', (64, 100, 170)), smoke=('gel', (120, 160, 220)), smoke2=('gel', (150, 190, 236)),
                     gold=('metal', (214, 170, 70)), cloth=('cloth', (200, 60, 60)), eye=('eye', (255, 240, 150)), hair=('fur', (30, 30, 50)), gem=('eye', (90, 230, 120))),
        'vivid': dict(skin=('skin', (70, 150, 236)), skin2=('skin', (50, 118, 214)), smoke=('glow', (110, 220, 255)), smoke2=('glow', (190, 245, 255)),
                      gold=('metal', (240, 196, 70)), cloth=('cloth', (220, 60, 170)), eye=('eye', (255, 255, 200)), hair=('glow', (255, 160, 240)), gem=('glow', (255, 90, 120))),
        'dark': dict(skin=('skin', (74, 56, 92)), skin2=('skin', (54, 40, 70)), smoke=('gel', (70, 66, 80)), smoke2=('gel', (96, 92, 104)),
                     gold=('metal', (96, 92, 96)), cloth=('cloth', (70, 34, 40)), eye=('eye', (255, 100, 40)), hair=('fur', (24, 20, 26)), gem=('eye', (255, 70, 30))),
    }[st]
    b = B(P)
    # 地面のランプ
    lamp = b.part(b.m.root, (0, 24, 2), name='lamp')
    b.box(lamp, 'gold', -3.5, -3, -3, 7, 3, 6)
    b.box(lamp, 'gold', -2, -4, -2, 4, 1, 4)
    b.box(lamp, 'gold', -1, -3.5, -8, 2, 1.5, 5, rot=(-15, 0, 0))       # 注ぎ口
    b.box(lamp, 'gold', -0.5, -6, 3, 1, 4, 1)                           # 取っ手
    b.box(lamp, 'gold', -0.5, -6, 3, 1, 1, 3)
    body = b.part(b.m.root, (0, 7, 0), name='body')
    # 煙の尾(下へ細り、ランプの注ぎ口へ)
    prev, off = body, (0, 0, 0)
    for i, (w, h) in enumerate(((8, 4), (6.5, 4), (5, 4), (3.5, 3), (2, 3))):
        sg = b.part(prev, off, (-10 if i else 0, 0, 0), name='tail' if i == 0 else 'tail%d' % i)
        b.box(sg, 'smoke' if i % 2 == 0 else 'smoke2', -w / 2, 0, -w / 2, w, h, w)
        if st != 'dark':
            b.box(sg, 'smoke2', -w / 2 - 1, 1, -w / 2 + 1, 1, 2, w - 2)
        prev, off = sg, (0, h, -0.3)
    torso = b.part(body, (0, 0, 0), name='torso')
    b.box(torso, 'skin', -4, -3, -3, 8, 3, 6)
    b.box(torso, 'cloth', -4.5, -1, -3.5, 9, 2, 7)                      # 帯
    b.box(torso, 'skin', -6.5, -11, -4, 13, 8, 8)                       # 厚い胸
    b.box(torso, 'skin2', -5.5, -10, -4.4, 5, 3, 1); b.box(torso, 'skin2', 0.5, -10, -4.4, 5, 3, 1)
    b.box(torso, 'gold', -7, -12, -4.5, 14, 2, 9) if st == 'vivid' else None
    head = b.part(torso, (0, -11, -0.5), name='head')
    b.box(head, 'skin', -3.5, -7, -3.5, 7, 7, 7)
    for sx in (-1, 1):   # 尖った耳
        b.box(head, 'skin', -0.5, -1, -0.5, 1, 1, 4, off=(sx * 3.8, -4, 0), rot=(0, sx * 50, 0))
    b.box(head, 'hair', -2, -0.5, -4.2, 4, 2, 1.5)                       # 髭
    b.box(head, 'hair', -1, 1.5, -4.1, 2, 2, 1.2)
    b.decal('eye', head, -3, -5, -4, 2, 1, 1); b.decal('eye', head, 1, -5, -4, 2, 1, 1)
    b.box(head, 'skin2', -3.5, -5.8, -3.9, 7, 1, 1)
    if st == 'dark':   # 角と乱れ髪
        for sx in (-1, 1):
            hn = b.part(head, (sx * 3, -6, -1), (-20, 0, sx * 30))
            b.box(hn, 'gold', -1, -5, -1, 2, 5, 2); b.box(hn, 'gold', -0.5, -9, 0, 1, 4, 1, rot=(-30, 0, 0))
        b.box(head, 'hair', -3.8, -7.5, 0, 7.6, 6, 4)
    else:   # 頭布と宝石、長い一本の髷
        b.box(head, 'cloth', -4, -9, -4, 8, 3.5, 8)
        b.box(head, 'cloth', -3, -11, -3, 6, 2, 6)
        b.box(head, 'gem', -1, -9, -4.5, 2, 2, 1)
        tail = b.part(head, (0, -11, 2), (60, 0, 0), name='topknot')
        b.box(tail, 'hair', -1, -12, -1, 2, 12, 2)
        b.box(tail, 'gold', -1.5, -2, -1.5, 3, 1, 3)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 7, -9.5, 0), (-10, 0, -sx * 18), name='arm_' + s)
        b.box(a, 'skin', -2.2, -2, -2.2, 4.4, 4.4, 4.4)                  # 肩
        b.box(a, 'skin', -2, 0, -2, 4, 7, 4)
        fa = b.part(a, (0, 7, 0), (-40, 0, 0), name='forearm_' + s)
        b.box(fa, 'skin', -2, 0, -2, 4, 7, 4)
        b.box(fa, 'gold', -2.5, 2, -2.5, 5, 3.5, 5)                      # 腕輪
        b.box(fa, 'skin2', -2.2, 7, -2.2, 4.4, 3.5, 4.4)                 # 拳
        if st == 'dark':   # 千切れた鎖
            for k in range(3):
                b.box(fa, 'gold', -0.5, 5 + k * 1.6, 2.4, 1, 1.6, 1, rot=(-20 * k, 0, 0))
        if st == 'vivid':   # 手の上の光の玉
            b.box(fa, 'smoke2', -1.5, 11, -1.5, 3, 3, 3)
    if st == 'vivid':
        b.decal('gem', torso, -0.5, -8, -4.6, 1, 4, 1)
        b.decal('smoke2', torso, -5, -6, -4.6, 1, 2, 1); b.decal('smoke2', torso, 4, -6, -4.6, 1, 2, 1)
    return b


# ------------------------------------------------------------------ 沼のリッチ(沼の精鋭。骨の魔術師、高い襟、冠、杖の魂の灯)
def mire_lich(st):
    P = {
        'base': dict(robe=('cloth', (62, 84, 58)), robe2=('cloth', (44, 60, 42)), bone=('bone', (222, 212, 182)), crown=('metal', (206, 166, 70)),
                     eye=('eye', (120, 255, 140)), soul=('glow', (140, 255, 170)), staff=('wood', (90, 70, 52)), trim=('metal', (206, 166, 70)), dark=('flat', (24, 26, 22))),
        'vivid': dict(robe=('cloth', (86, 54, 140)), robe2=('cloth', (60, 36, 104)), bone=('bone', (236, 228, 204)), crown=('metal', (240, 196, 80)),
                      eye=('eye', (110, 240, 255)), soul=('glow', (120, 230, 255)), staff=('bone', (200, 190, 170)), trim=('glow', (190, 120, 255)), dark=('flat', (20, 14, 30))),
        'dark': dict(robe=('cloth', (38, 36, 40)), robe2=('cloth', (26, 24, 28)), bone=('bone', (170, 160, 140)), crown=('metal', (84, 82, 88)),
                     eye=('eye', (255, 110, 40)), soul=('glow', (255, 140, 60)), staff=('wood', (52, 42, 38)), trim=('metal', (84, 82, 88)), dark=('flat', (14, 12, 12))),
    }[st]
    b = B(P)
    body = b.part(b.m.root, (0, 12, 0), name='body')
    # 裾(床まで広がるローブ)
    robe = b.part(body, (0, 0, 0), name='robe')
    for (w, y, h, d) in ((9, 0, 4, 7), (11, 4, 4, 9), (13, 8, 4, 11)):
        b.box(robe, 'robe', -w / 2, y, -d / 2, w, h, d)
    for i in range(7):   # 裾のぼろ
        x = -6 + i * 2
        L = 1 + (i * 37 % 3) if st != 'base' else 1
        b.box(robe, 'robe2', x, 12, -5.5 + (i % 2), 1.6, L, 1)
    b.box(robe, 'trim', -6.6, 11, -5.6, 13.2, 1, 11.2) if st != 'dark' else None
    torso = b.part(body, (0, 0, 0), (8, 0, 0), name='torso')
    b.box(torso, 'robe', -5, -10, -3.5, 10, 10, 7)
    b.box(torso, 'dark', -2.5, -9, -3.6, 5, 7, 1)                       # 開いた胸元
    for k in range(4):   # あばら
        b.box(torso, 'bone', -2.5, -8.5 + k * 1.7, -3.9, 5, 0.8, 1)
    b.box(torso, 'bone', -0.5, -9, -3.9, 1, 7, 1)
    # 高い襟(頭の後ろの大きな扇)
    for i in range(7):
        b.fan(torso, 'robe2' if i % 2 else 'robe', (0, -10, 2.5), 180, 15, (-1.5, -12 + abs(i - 3) * 1.5, -0.5, 3, 12 - abs(i - 3) * 1.5, 1), roll=-54 + i * 18)
    b.box(torso, 'trim', -6, -11, -3.5, 12, 1.5, 7)                      # 肩の金具
    head = b.part(torso, (0, -10, -0.5), (-8, 0, 0), name='head')
    b.box(head, 'bone', -3, -6, -3, 6, 6, 6)
    b.box(head, 'bone', -2.5, -2, -3.4, 5, 2, 1)
    jaw = b.part(head, (0, -0.5, -0.5), (10, 0, 0), name='jaw')
    b.box(jaw, 'bone', -2.5, 0, -3, 5, 2, 3)
    b.decal('dark', head, -2.5, -4, -3.5, 2, 2, 1); b.decal('dark', head, 0.5, -4, -3.5, 2, 2, 1)
    b.decal('eye', head, -2, -3.5, -3.6, 1, 1, 1); b.decal('eye', head, 1, -3.5, -3.6, 1, 1, 1)
    b.decal('dark', head, -0.5, -2, -3.6, 1, 1, 1)
    # 冠
    b.box(head, 'crown', -3.5, -7, -3.5, 7, 1.5, 7)
    for i, (x, z) in enumerate(((-3, -3), (0, -3.6), (3, -3), (-3.4, 0), (3.4, 0), (0, 3.2))):
        hgt = (5 if i == 1 else 3) + (2 if st == 'dark' else 0)
        b.box(head, 'crown', -0.6, -hgt, -0.6, 1.2, hgt, 1.2, off=(x, -7, z), rot=(0, 0, 0 if st != 'dark' else (x * 6)))
    if st == 'vivid':
        b.box(head, 'soul', -0.6, -12.5, -4.2, 1.2, 1.2, 1.2)
    # 腕と杖
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 5.5, -9, 0), (-15 if s == 'r' else -25, 0, -sx * 12), name='arm_' + s)
        b.box(a, 'robe', -2, -1, -2, 4, 6, 4)
        fa = b.part(a, (0, 5, 0), (-50 if s == 'r' else -30, 0, 0), name='forearm_' + s)
        b.box(fa, 'robe2', -2.5, 0, -2.5, 5, 4, 5)                        # 広い袖
        b.box(fa, 'bone', -0.6, 3, -0.6, 1.2, 4, 1.2)
        for k in (-1, 0, 1):
            b.box(fa, 'bone', -0.3, 6.5, -0.3, 0.6, 3, 0.6, off=(k * 0.7, 0, 0), rot=(0, 0, k * 15))
        if s == 'r':
            stf = b.part(fa, (0, 7.5, 0), (90, 0, 0), name='staff')
            b.box(stf, 'staff', -0.75, -22, -0.75, 1.5, 32, 1.5)
            b.box(stf, 'trim', -1.5, -22, -1.5, 3, 1.5, 3)
            for i in range(4):   # 灯籠を抱える枝
                b.fan(stf, 'staff', (0, -22, 0), i * 90, 35, (-0.5, -5, -0.5, 1, 5, 1))
            b.box(stf, 'soul', -2, -27, -2, 4, 4, 4)                       # 魂の灯
            if st == 'vivid':
                b.box(stf, 'soul', -0.5, -32, -0.5, 1, 4, 1)
                b.box(stf, 'trim', -3, -26, -0.5, 6, 1, 1)
            if st == 'dark':
                for k in range(4):
                    b.box(stf, 'trim', -0.5, -21 + k * 1.4, 0.8, 1, 1.4, 1, rot=(10 * k, 0, 0))
        else:
            if st == 'vivid':   # 浮く魔導書
                bk = b.part(fa, (0, 10, -2), (-60, 0, 0), name='tome')
                b.box(bk, 'robe2', -3, -0.5, -2, 6, 1, 4)
                b.box(bk, 'soul', -2.5, -1, -1.5, 5, 0.6, 3)
    if st == 'vivid':   # 周りを回る魂の玉
        for (x, y, z) in ((-9, -4, -2), (9, -8, 1), (-7, -14, 3), (8, 2, -3)):
            b.box(body, 'soul', -1, -1, -1, 2, 2, 2, off=(x, y, z))
        b.decal('trim', torso, -5.1, -10, -3.6, 1, 10, 1); b.decal('trim', torso, 4.1, -10, -3.6, 1, 10, 1)
    if st == 'dark':   # 体に巻く鎖と、肩の棘
        for i in range(8):
            b.box(torso, 'trim', -0.5, -0.5, -0.5, 1.4, 1, 1, off=(-5 + i * 1.4, -4 - i * 0.6, -3.8))
        for sx in (-1, 1):
            for k in range(3):
                b.box(torso, 'bone', -0.5, -4, -0.5, 1, 4, 1, off=(sx * (4 + k), -11, -1 + k * 1.5), rot=(0, 0, -sx * (20 + k * 15)))
    return b


# ------------------------------------------------------------------ 転がり岩精(平原 3-6、雑魚。base)
def rolling_stone():
    b = B(dict(stone=('stone', (128, 126, 118)), stone2=('stone', (102, 100, 94)), moss=('moss', (92, 140, 60)), moss2=('moss', (70, 112, 48)),
               eye=('eye', (255, 214, 90)), pupil=('flat', (30, 24, 20)), white=('bone', (226, 220, 204)), quartz=('stone', (214, 222, 228)), flower=('moss', (230, 220, 90))))
    body = b.part(b.m.root, (0, 13, 0), name='body')
    b.box(body, 'stone', -6, -5, -6, 12, 10, 12)
    b.box(body, 'stone', -5, -7, -5, 10, 14, 10)
    b.box(body, 'stone2', -7, -3, -5, 14, 6, 10)
    b.box(body, 'stone2', -5, -3, -7, 10, 6, 14)
    b.box(body, 'moss', -5.5, -7.5, -5.5, 11, 1.5, 11)            # 苔の帽子
    b.box(body, 'moss2', -6.5, -5.5, -6.5, 13, 1.5, 13)
    for (x, z, h) in ((-6.5, -2, 4), (6.5, 1, 3), (-2, 6.5, 5), (3, -6.5, 2), (6.5, -4, 4)):   # 垂れた苔
        b.box(body, 'moss2', x - 0.5, -4.5, z - 0.5, 1, h, 1)
    for (x, z) in ((-3, -2), (2, 3), (3, -3)):                        # 苔の花
        b.box(body, 'flower', x - 0.5, -9, z - 0.5, 1, 1.5, 1)
    for (x, y, z, rx, rz) in ((-3, -6, 4, 30, 20), (4, -5, 2, 20, -30), (-1, -7, 0, 0, 10)):   # 背の水晶
        b.box(body, 'quartz', -1, -4, -1, 2, 4, 2, off=(x, y, z), rot=(rx, 0, rz))
    # 一つ目(大きな白目 + 光る瞳)と岩の眉
    b.decal('white', body, -3, -3, -7.5, 6, 5, 1)
    b.decal('eye', body, -2, -2, -7.5, 4, 3, 1)
    b.decal('pupil', body, -1, -1.5, -7.6, 2, 2, 1)
    lid = b.part(body, (0, -3.5, -7), name='lid')
    b.box(lid, 'stone2', -4, -1.5, -1, 8, 2, 2, rot=(0, 0, 0))
    jaw = b.part(body, (0, 4, -6), name='jaw')
    b.box(jaw, 'stone2', -3.5, 0, -1, 7, 1.5, 2)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(body, (sx * 7, -1, 0), (-10, 0, -sx * 20), name='arm_' + s)
        b.box(a, 'stone2', -1.5, 0, -1.5, 3, 4, 3)
        fa = b.part(a, (0, 4, 0), name='forearm_' + s)
        b.box(fa, 'stone', -3, 0, -3, 6, 6, 6)                          # 大きな岩の拳
        b.box(fa, 'moss', -3.2, -0.2, -1, 6.4, 1, 4)
        ft = b.part(body, (sx * 3, 7, 0), name='foot_' + s)
        b.box(ft, 'stone2', -2, 0, -3, 4, 4, 5)
    return b


# ------------------------------------------------------------------ 花冠の妖精(平原 2-5、雑魚・術。base)
def flower_pixie():
    b = B(dict(skin=('skin', (236, 206, 176)), petal=('cloth', (236, 120, 160)), petal2=('cloth', (250, 186, 206)), wing=('gel', (190, 236, 220)),
               wing2=('gel', (150, 210, 196)), leaf=('moss', (100, 170, 70)), hair=('fur', (250, 216, 100)), eye=('eye', (90, 200, 255)), pollen=('glow', (255, 236, 120))))
    body = b.part(b.m.root, (0, 11, 0), name='body')
    for i in range(8):   # 花びらの裾
        b.fan(body, 'petal' if i % 2 else 'petal2', (0, 0, 0), i * 45, 140, (-2, -7, -0.5, 4, 7, 1))
    b.box(body, 'leaf', -2.5, -1, -2, 5, 2, 4)
    for s, sx in (('l', 1), ('r', -1)):
        th = b.part(body, (sx * 1, 1, 0), (10, 0, 0), name='thigh_' + s)
        b.box(th, 'skin', -0.75, 0, -0.75, 1.5, 5, 1.5)
        b.box(th, 'leaf', -1, 4.5, -1.5, 2, 1, 2.5)
    torso = b.part(body, (0, -1, 0), name='torso')
    b.box(torso, 'leaf', -2, -5, -1.5, 4, 5, 3)
    head = b.part(torso, (0, -5, 0), name='head')
    b.box(head, 'skin', -2.5, -5, -2.5, 5, 5, 5)
    b.box(head, 'hair', -3, -5.5, -1, 6, 3, 4)
    b.box(head, 'hair', -2.8, -2.5, 1.5, 5.6, 4, 1.5)
    b.decal('eye', head, -2, -3, -3, 1, 1.5, 1); b.decal('eye', head, 1, -3, -3, 1, 1.5, 1)
    for i in range(6):   # 頭の花冠
        b.fan(head, 'petal' if i % 2 else 'petal2', (0, -5, 0), i * 60 + 30, 55, (-1.5, -5, -0.5, 3, 5, 1))
    b.box(head, 'pollen', -1, -7, -1, 2, 2, 2)
    for s, sx in (('l', 1), ('r', -1)):   # 大きな翅(上下 2 対)
        w = b.part(torso, (sx * 1, -4, 1.5), (0, -sx * 30, 0), name='wing_' + s)
        x0 = 0 if sx > 0 else -11
        f = b.frame(w, (0, 0, 0), 0, 0, -sx * 18)
        for k, (ww, hh) in enumerate(((6, 5), (9, 5), (11, 4), (8, 3))):
            b.box(f, 'wing', 0 if sx > 0 else -ww, -5 * k - hh + 2 - k * 0.0 - 1 * (k > 0) * 0, 0, ww, hh, 1)
        w2 = b.part(torso, (sx * 1, -2, 1.5), (0, -sx * 30, 0), name='wing2_' + s)
        b.box(w2, 'wing2', 0 if sx > 0 else -8, -1, 0, 8, 7, 1, rot=(0, 0, sx * 30))
        a = b.part(torso, (sx * 2.5, -4.5, 0), (-30 if s == 'r' else 0, 0, -sx * 20), name='arm_' + s)
        b.box(a, 'skin', -0.75, 0, -0.75, 1.5, 5, 1.5)
        if s == 'r':   # 花の杖
            wd = b.part(a, (0, 5, 0), (80, 0, 0), name='wand')
            b.box(wd, 'leaf', -0.5, -9, -0.5, 1, 11, 1)
            for i in range(5):
                b.fan(wd, 'petal', (0, -9, 0), i * 72, 60, (-1, -3, -0.5, 2, 3, 1))
            b.box(wd, 'pollen', -1.5, -11.5, -1.5, 3, 3, 3)
    return b


# ------------------------------------------------------------------ 宝箱擬き(平原 8-10、精鋭。dark)
def chest_mimic():
    b = B(dict(wood=('wood', (92, 64, 44)), wood2=('wood', (70, 48, 34)), iron=('metal', (88, 84, 86)), gold=('metal', (196, 156, 64)),
               flesh=('skin', (130, 40, 48)), inner=('flat', (34, 12, 16)), tooth=('bone', (222, 212, 186)), eye=('eye', (255, 150, 40)), leg=('hide', (96, 40, 44))))
    body = b.part(b.m.root, (0, 18, 0), name='body')
    b.box(body, 'wood', -8, -9, -6, 16, 9, 12)
    b.box(body, 'inner', -7, -9.2, -5, 14, 1, 10)
    for x in (-3, 2):
        b.box(body, 'iron', x, -9.2, -6.4, 1, 9.4, 12.8)
    for x in (-8.4, 7.4):
        for z in (-6.4, 5.4):
            b.box(body, 'iron', x, -9.2, z, 1, 9.4, 1)
    b.box(body, 'iron', -8.4, -1, -6.4, 16.8, 1.2, 12.8)
    for i in range(7):   # 下の歯
        b.box(body, 'tooth', -6.5 + i * 2, -11, -5.8, 1, 2 + (i % 2), 1)
    b.decal('eye', body, -5, -8.6, -4, 2, 1, 1); b.decal('eye', body, 3, -8.6, -4, 2, 1, 1)
    lid = b.part(body, (0, -9, 6), (-48, 0, 0), name='lid')
    b.box(lid, 'wood2', -8, -5, -12, 16, 5, 12)
    b.box(lid, 'inner', -7, -0.2, -11, 14, 1, 10)
    for x in (-3, 2):
        b.box(lid, 'iron', x, -5.4, -12.4, 1, 5.6, 12.8)
    b.box(lid, 'gold', -1.5, -3.5, -12.8, 3, 4, 1)                     # 錠前
    for i in range(7):   # 上の歯(蓋の裏)
        b.box(lid, 'tooth', -6.5 + i * 2, 0, -11.5, 1, 2.5 + ((i + 1) % 2), 1)
    for i in range(3):   # 蓋の裏の目
        b.decal('eye', lid, -5 + i * 4, 0, -9 + (i % 2) * 3, 2, 1, 2)
    # 長い舌
    tg = b.part(body, (0, -9, -2), (-60, 0, 0), name='tongue')
    b.box(tg, 'flesh', -2, -1, -6, 4, 1.5, 6)
    tg2 = b.part(tg, (0, 0, -6), (70, 0, 0), name='tongue2')
    b.box(tg2, 'flesh', -1.75, -1, -6, 3.5, 1.5, 6)
    tg3 = b.part(tg2, (0, 0, -6), (40, 0, 0), name='tongue3')
    b.box(tg3, 'flesh', -1.5, -1, -5, 3, 1.5, 5)
    b.box(tg3, 'flesh', -2.5, -1, -6, 2, 1.5, 2, rot=(0, -25, 0)); b.box(tg3, 'flesh', 0.5, -1, -6, 2, 1.5, 2, rot=(0, 25, 0))
    # 箱の下から出る虫のような脚 6 本
    for i, (x, z) in enumerate(((1, -4), (1, 0), (1, 4), (-1, -4), (-1, 0), (-1, 4))):
        s = ('l' if x > 0 else 'r') + str(i % 3)
        g = b.part(body, (x * 7, -1, z), (0, 0, -x * 70), name='leg_' + s)
        b.box(g, 'leg', -1, 0, -1, 2, 6, 2)
        g2 = b.part(g, (0, 6, 0), (0, 0, x * 110), name='shin_' + s)
        b.box(g2, 'leg', -0.75, 0, -0.75, 1.5, 6, 1.5)
        b.box(g2, 'tooth', -0.5, 6, -0.5, 1, 1.5, 1)
    for (x, z) in ((-3, -7), (2, -8), (5, -6.8)):   # こぼれた金貨
        b.box(body, 'gold', x, 5, z, 1.5, 0.6, 1.5)
    return b


# ------------------------------------------------------------------ 樹の乙女(森 12-17、雑魚・術。base)
def dryad():
    b = B(dict(bark=('wood', (120, 92, 64)), bark2=('wood', (92, 70, 48)), face=('wood', (206, 186, 148)), leaf=('moss', (90, 160, 66)), leaf2=('moss', (66, 128, 52)),
               bloom=('moss', (240, 170, 200)), eye=('eye', (140, 255, 140)), dark=('flat', (40, 30, 24))))
    body = b.part(b.m.root, (0, 11, 0), name='body')
    for i in range(10):   # 葉の裾
        b.fan(body, 'leaf' if i % 2 else 'leaf2', (0, 0, 0), i * 36, 165, (-1.5, -9, -0.5, 3, 9, 1))
    for s, sx in (('l', 1), ('r', -1)):
        th = b.part(body, (sx * 1.5, 0, 0), name='thigh_' + s)
        b.box(th, 'bark', -1.25, 0, -1.25, 2.5, 7, 2.5)
        sh = b.part(th, (0, 7, 0), name='shin_' + s)
        b.box(sh, 'bark2', -1, 0, -1, 2, 6, 2)
        for k in range(3):   # 根の足
            b.fan(sh, 'bark2', (0, 6, 0), 180 + (k - 1) * 50 + (0 if sx > 0 else 0), -110, (-0.5, -4, -0.5, 1, 4, 1))
    torso = b.part(body, (0, 0, 0), name='torso')
    b.box(torso, 'bark', -2.5, -4, -1.75, 5, 4, 3.5)
    b.box(torso, 'bark', -3.5, -10, -2.25, 7, 6, 4.5)
    b.box(torso, 'leaf', -3.6, -9, -2.4, 7.2, 2, 4.8)
    for (x, y) in ((-2, -9.5), (2, -9.5), (0, -8)):
        b.box(torso, 'bloom', x - 0.75, y - 0.75, -2.8, 1.5, 1.5, 1)
    head = b.part(torso, (0, -10, 0), name='head')
    b.box(head, 'bark2', -0.75, -1, -0.75, 1.5, 1.5, 1.5)
    b.box(head, 'face', -2.5, -6.5, -2.5, 5, 6, 5)
    b.decal('eye', head, -2, -4, -3, 1.5, 1, 1); b.decal('eye', head, 0.5, -4, -3, 1.5, 1, 1)
    b.decal('dark', head, -0.5, -2, -3, 1, 1, 1)
    b.box(head, 'bark2', -2.8, -7, -2.8, 5.6, 2, 5.6)
    # 枝の髪: 後ろと上へ大きく広がる
    for i, (yaw, tilt, roll, L) in enumerate(((180, 40, -40, 14), (180, 30, 0, 17), (180, 40, 40, 14), (180, 75, -60, 12), (180, 75, 60, 12), (0, 20, -25, 9), (0, 20, 25, 9))):
        f = b.frame(head, (0, -6.5, 1), yaw, tilt, roll)
        b.box(f, 'bark2', -0.75, -L, -0.75, 1.5, L, 1.5)
        b.box(f, 'bark2', -0.5, -L * 0.6, -0.5, 4, 1, 1, rot=(0, 0, 30))
        b.box(f, 'leaf' if i % 2 else 'leaf2', -2.5, -L - 3, -2.5, 5, 4, 5)
        b.box(f, 'leaf2', 1.5, -L * 0.7, -2, 4, 3, 4)
        if i % 3 == 0:
            b.box(f, 'bloom', -1, -L - 3.6, -1, 2, 1, 2)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 4, -9, 0), (-20, 0, -sx * 18), name='arm_' + s)
        b.box(a, 'bark', -1, -0.5, -1, 2, 6, 2)
        fa = b.part(a, (0, 5.5, 0), (-30, 0, 0), name='forearm_' + s)
        b.box(fa, 'bark2', -0.75, 0, -0.75, 1.5, 5, 1.5)
        b.box(fa, 'leaf', -1.2, 1, -1.2, 2.4, 1.5, 2.4)
        for k in (-1, 0, 1):   # 小枝の指
            b.box(fa, 'bark2', -0.3, 4.5, -0.3, 0.6, 4, 0.6, rot=(0, 0, k * 25))
    return b


# ------------------------------------------------------------------ 森の弓騎(森 14-19、雑魚・遠。base)
def centaur_archer():
    b = B(dict(hide=('hide', (150, 110, 70)), hide2=('hide', (120, 86, 56)), hoof=('wood', (60, 46, 36)), skin=('skin', (214, 170, 130)),
               cloak=('cloth', (60, 104, 62)), cloak2=('cloth', (44, 80, 46)), leather=('leather', (110, 76, 50)), wood=('wood', (130, 96, 60)),
               hair=('fur', (100, 70, 40)), eye=('eye', (180, 255, 140)), string=('bone', (230, 226, 210)), feather=('cloth', (230, 230, 220))))
    body = b.horse(11, 8, 8, 16, 2.6)
    b.box(body, 'cloak', -4.4, -4.4, -2, 8.8, 5, 10)                     # 背の布
    b.box(body, 'cloak2', -4.5, 0.4, 1, 9, 2, 6)
    q = b.part(body, (3.5, -5, 4), (25, 0, 0), name='quiver')            # 矢筒
    b.box(q, 'leather', -1.5, -6, -1.5, 3, 8, 3)
    for k in range(3):
        b.box(q, 'feather', -1 + k, -8.5, -0.5, 0.6, 3, 1)
    tail = b.part(body, (0, -3, 8), (40, 0, 0), name='tail')
    b.box(tail, 'hair', -1.25, 0, -1, 2.5, 10, 2.5)
    torso = b.part(body, (0, -3.5, -6.5), (-6, 0, 0), name='torso')
    b.box(torso, 'skin', -3.5, -8, -2.25, 7, 8, 4.5)
    b.box(torso, 'leather', -3.8, -3, -2.5, 7.6, 3, 5)
    b.box(torso, 'cloak', -4, -8.5, -2.5, 8, 2.5, 5)
    b.box(torso, 'leather', -0.75, -8, -2.6, 1.5, 8, 1, rot=(0, 0, 35))    # 斜めの革帯
    head = b.part(torso, (0, -8, -0.3), name='head')
    b.box(head, 'skin', -2.5, -5, -2.5, 5, 5, 5)
    b.box(head, 'cloak', -3, -6, -2.5, 6, 3, 6)                          # 頭巾
    b.box(head, 'cloak', -3, -3, 0.5, 6, 4, 3)
    b.box(head, 'cloak2', -1, -5, 3, 2, 2, 5, rot=(-30, 0, 0))            # 頭巾の垂れ
    for sx in (-1, 1):   # 尖った耳
        b.box(head, 'skin', -0.5, -0.5, -0.5, 1, 1, 3, off=(sx * 2.7, -3, 0), rot=(-20, sx * 60, 0))
    b.decal('eye', head, -2, -3, -3, 1, 1, 1); b.decal('eye', head, 1, -3, -3, 1, 1, 1)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 4.5, -7, 0), (-70 if s == 'l' else -40, sx * 10, -sx * 10), name='arm_' + s)
        b.box(a, 'skin', -1.25, -1, -1.25, 2.5, 6, 2.5)
        b.box(a, 'leather', -1.5, -1.5, -1.5, 3, 2, 3)
        fa = b.part(a, (0, 5, 0), (-10 if s == 'l' else -70, 0, 0), name='forearm_' + s)
        b.box(fa, 'skin', -1, 0, -1, 2, 5, 2)
        b.box(fa, 'leather', -1.3, 1, -1.3, 2.6, 2.5, 2.6)
    bow = b.part(torso, (5, -2, -8), (0, 0, 0), name='bow')   # 左手の前に立てた長弓
    b.box(bow, 'wood', -0.75, -4, -0.75, 1.5, 8, 1.5)
    up = b.part(bow, (0, -4, 0), (20, 0, 0))
    b.box(up, 'wood', -0.6, -9, -0.6, 1.2, 9, 1.2)
    b.box(up, 'wood', -0.5, -12, -0.5, 1, 3, 1, rot=(-35, 0, 0))
    dn = b.part(bow, (0, 4, 0), (-20, 0, 0))
    b.box(dn, 'wood', -0.6, 0, -0.6, 1.2, 9, 1.2)
    b.box(dn, 'wood', -0.5, 9, -0.5, 1, 3, 1, rot=(35, 0, 0))
    b.box(bow, 'string', -0.2, -14, 3.6, 0.4, 28, 0.4)
    return b


# ------------------------------------------------------------------ 黒角の一角獣(森 18-20、精鋭。dark)
def black_unicorn():
    b = B(dict(hide=('hide', (40, 36, 44)), hide2=('hide', (30, 26, 34)), hoof=('bone', (150, 140, 130)), bone=('bone', (196, 188, 170)),
               mist=('gel', (84, 70, 104)), mist2=('gel', (60, 50, 80)), horn=('bone', (60, 50, 70)), glow=('glow', (220, 70, 255)), eye=('eye', (255, 60, 90))))
    body = b.horse(10, 10, 10, 20, 3.2)
    for i in range(4):   # 浮き出たあばら(脇腹の弧)
        for sx in (-1, 1):
            b.box(body, 'bone', -0.4, -4, -0.5, 0.8, 7, 1, off=(sx * 5.1, 1, -4 + i * 2.6), rot=(0, 0, sx * 8))
    for i in range(6):   # 背の靄の棘
        b.box(body, 'mist2', -1, -9, -1, 2, 5, 2, off=(0, -2, -8 + i * 3.2), rot=(-35, 0, 0))
    for nm in ('fl', 'fr', 'hl', 'hr'):   # 蹄の靄
        leg = [p for p in body.children if p.name == 'leg_' + nm][0]
        sh = [p for p in leg.children if p.name == 'shin_' + nm][0]
        b.box(sh, 'mist', -2.2, 6, -2.2, 4.4, 2, 4.4)
    neck = b.part(body, (0, -4, -9), (30, 0, 0), name='neck')
    b.box(neck, 'hide', -2.75, -11, -3, 5.5, 12, 6)
    for i in range(7):   # 靄の鬣
        b.box(neck, 'mist' if i % 2 else 'mist2', -1, -1, 0, 2, 2.5, 5 + (i % 3) * 2, off=(0, -11 + i * 1.7, 2.5), rot=(-25, 0, 0))
    head = b.part(neck, (0, -11, 0), (25, 0, 0), name='head')
    b.box(head, 'hide', -3, -4, -3, 6, 6, 7)
    b.box(head, 'hide', -2.25, -3, -10, 4.5, 5, 7)
    b.box(head, 'bone', -3.2, -4.3, -6, 6.4, 3, 5)                       # 骨の面
    b.box(head, 'bone', -2.4, -3.3, -10.3, 4.8, 2, 4)
    b.decal('eye', head, -3.3, -3, -5, 1, 1, 2); b.decal('eye', head, 2.3, -3, -5, 1, 1, 2)
    jaw = b.part(head, (0, 2, -1), (12, 0, 0), name='jaw')
    b.box(jaw, 'hide2', -2, 0, -9, 4, 1.5, 8)
    for sx in (-1, 1):
        b.box(head, 'hide', -0.75, -3, -0.75, 1.5, 3, 1.5, off=(sx * 2, -4, 2), rot=(-20, 0, sx * 15))
    # 捻れた一本角
    hn = b.part(head, (0, -4.5, -5), (-15, 0, 0), name='horn')
    sz, y = 2.6, 0
    for i in range(6):
        b.box(hn, 'horn' if i % 2 == 0 else 'glow', -sz / 2, y - 3, -sz / 2, sz, 3, sz, rot=(0, 45 * (i % 2), 0))
        y -= 3; sz = max(0.8, sz - 0.35)
    b.box(hn, 'glow', -0.4, y - 2.5, -0.4, 0.8, 2.5, 0.8)
    tail = b.part(body, (0, -3, 10), (35, 0, 0), name='tail')
    b.box(tail, 'mist2', -1.5, 0, -1, 3, 6, 3)
    t2 = b.part(tail, (0, 6, 0), (15, 0, 0), name='tail2')
    b.box(t2, 'mist', -2, 0, -1.5, 4, 7, 4)
    b.box(t2, 'mist2', -1, 7, -1, 2, 4, 2)
    return b


def biped_legs(b, body, keys, hip_w, thick, L, foot=('foot', 4)):
    """人型の脚。骨: thigh_* shin_* foot_*。L は腰から地面までの長さ。"""
    k1, k2 = keys
    for s, sx in (('l', 1), ('r', -1)):
        th = b.part(body, (sx * hip_w, 0, 0), name='thigh_' + s)
        b.box(th, k1, -thick / 2, -1, -thick / 2, thick, L * 0.5 + 1, thick)
        sh = b.part(th, (0, L * 0.5, 0), name='shin_' + s)
        t2 = thick * 0.85
        b.box(sh, k2, -t2 / 2, 0, -t2 / 2, t2, L * 0.5 - 1, t2)
        ft = b.part(sh, (0, L * 0.5, 0), name='foot_' + s)
        b.box(ft, k2, -t2 / 2 - 0.3, -1.5, -t2 / 2 - foot[1] / 2, t2 + 0.6, 1.5, t2 + foot[1] / 2 + 0.5)


# ------------------------------------------------------------------ 硝子の魔像(荒野 24-29、雑魚・盾。base)
def glass_golem():
    b = B(dict(glass=('gel', (226, 206, 150)), glass2=('gel', (196, 174, 120)), sand=('stone', (190, 160, 110)), core=('glow', (255, 150, 50)),
               shard=('gel', (240, 232, 200)), eye=('eye', (255, 190, 80)), dark=('flat', (70, 50, 30))))
    body = b.part(b.m.root, (0, 12, 0), name='body')
    b.box(body, 'sand', -4.5, -2, -3, 9, 4, 6)
    biped_legs(b, body, ('glass2', 'glass'), 3, 4.5, 12)
    torso = b.part(body, (0, -2, 0), (8, 0, 0), name='torso')
    b.box(torso, 'glass', -7, -13, -4.5, 14, 11, 9)
    b.box(torso, 'sand', -5, -3, -3.5, 10, 3, 7)
    b.box(torso, 'dark', -2.5, -10, -4.7, 5, 5, 1)
    b.box(torso, 'core', -1.5, -9, -5, 3, 3, 1.4)                          # 胸の核
    for (x, y, z, rx, rz, h) in ((-5, -13, 1, -15, 20, 7), (5, -13, 1, -15, -25, 8), (-2, -13, 3, -40, 5, 6), (2.5, -13, 3, -35, -10, 5), (0, -12, 4, -60, 0, 6)):
        b.box(torso, 'shard', -1, -h, -1, 2, h, 2, off=(x, y, z), rot=(rx, 0, rz))   # 背と肩の硝子の棘
    head = b.part(torso, (0, -13, -2), (-8, 0, 0), name='head')
    b.box(head, 'glass2', -3, -5, -3, 6, 5, 6)
    b.decal('eye', head, -2.5, -3, -3.5, 5, 1, 1)
    for i in range(5):
        b.fan(head, 'shard', (0, -5, 0), i * 72, 25, (-0.75, -4 - (i % 2) * 2, -0.75, 1.5, 4 + (i % 2) * 2, 1.5))
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 8, -11, 0), (-10, 0, -sx * 10), name='arm_' + s)
        b.box(a, 'glass2', -2.5, -2, -2.5, 5, 5, 5)
        b.box(a, 'glass', -2, 2, -2, 4, 6, 4)
        fa = b.part(a, (0, 8, 0), (-20, 0, 0), name='forearm_' + s)
        b.box(fa, 'glass', -3.5, 0, -3.5, 7, 9, 7)                          # 大きな硝子の腕
        b.box(fa, 'sand', -3.7, 0, -3.7, 7.4, 1.5, 7.4)
        for (x, z, rz, rx) in ((2.5, 0, -30, 0), (-2.5, 1, 30, 0), (0, -3, 0, 30)):
            b.box(fa, 'shard', -1, -5, -1, 2, 5, 2, off=(x, 6, z), rot=(rx, 0, rz))
    return b


# ------------------------------------------------------------------ ラミア(荒野 23-28、雑魚。base)
def lamia():
    b = B(dict(skin=('skin', (206, 160, 118)), scale=('hide', (74, 134, 96)), scale2=('hide', (52, 104, 74)), belly=('hide', (222, 206, 150)),
               gold=('metal', (214, 172, 70)), hair=('fur', (34, 28, 34)), cloth=('cloth', (150, 40, 60)), eye=('eye', (255, 220, 60)), spear=('wood', (110, 80, 50))))
    body = b.part(b.m.root, (0, 9, 0), name='body')
    b.box(body, 'scale', -3.5, -1, -3, 7, 5, 6)
    b.box(body, 'cloth', -3.8, -1.5, -3.3, 7.6, 2, 6.6)
    # 蛇の下半身: 地面へ下りて、後ろで大きく巻く
    segs = [((-50, 0, 0), 7, 6), ((-35, 0, 0), 6.5, 6), ((85, 0, 0), 6.5, 6), ((0, 40, 0), 6, 8), ((0, 50, 0), 5.5, 8), ((0, 55, 0), 5, 8),
            ((0, 55, 0), 4.5, 7), ((0, 50, 0), 4, 6), ((15, 40, 0), 3.2, 5), ((30, 30, 0), 2.5, 4), ((25, 20, 0), 1.8, 4)]
    prev, off = body, (0, 3, 0)
    for i, (rot, w, L) in enumerate(segs):
        sg = b.part(prev, off, rot, name='tail' if i == 0 else 'tail%d' % i)
        b.box(sg, 'scale' if i % 2 == 0 else 'scale2', -w / 2, -w / 2, 0, w, w, L)
        b.box(sg, 'belly', -w / 2 + 0.6, w / 2 - 0.2, 0, w - 1.2, 0.6, L)
        b.box(sg, 'scale2', -0.5, -w / 2 - 0.6, 1, 1, 0.8, L - 2)          # 背の筋
        prev, off = sg, (0, 0, L)
    torso = b.part(body, (0, -1, 0), name='torso')
    b.box(torso, 'skin', -3, -9, -2, 6, 9, 4)
    b.box(torso, 'gold', -3.3, -7, -2.3, 6.6, 2.5, 4.6)
    b.box(torso, 'gold', -2, -9.2, -2.4, 4, 1, 1)
    head = b.part(torso, (0, -9, 0), name='head')
    b.box(head, 'skin', -2.5, -5.5, -2.5, 5, 5.5, 5)
    b.box(head, 'hair', -2.8, -6, -1, 5.6, 4, 4)
    b.box(head, 'hair', -2.6, -2, 1.5, 5.2, 9, 1.5, rot=(10, 0, 0))     # 長い髪
    b.decal('eye', head, -2, -3.5, -3, 1.5, 1, 1); b.decal('eye', head, 0.5, -3.5, -3, 1.5, 1, 1)
    for i in range(7):   # コブラの頭巾のような金の冠
        b.fan(head, 'gold' if i % 2 == 0 else 'scale', (0, -4, 1.5), 180, 10, (-1, -7 + abs(i - 3), -0.5, 2, 7 - abs(i - 3), 1), roll=-60 + i * 20)
    b.box(head, 'gold', -0.6, -8, -2.8, 1.2, 3, 1)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 3.8, -8.5, 0), (-40 if s == 'r' else -10, 0, -sx * 15), name='arm_' + s)
        b.box(a, 'skin', -1, -0.5, -1, 2, 5, 2)
        b.box(a, 'gold', -1.3, 0, -1.3, 2.6, 1, 2.6)
        fa = b.part(a, (0, 4.5, 0), (-40, 0, 0), name='forearm_' + s)
        b.box(fa, 'skin', -0.9, 0, -0.9, 1.8, 5, 1.8)
        b.box(fa, 'gold', -1.2, 2.5, -1.2, 2.4, 1.2, 2.4)
        if s == 'r':   # 三叉の槍
            sp = b.part(fa, (0, 5, 0), (90, 0, 0), name='spear')
            b.box(sp, 'spear', -0.5, -16, -0.5, 1, 26, 1)
            b.box(sp, 'gold', -2.5, -17, -0.5, 5, 1, 1)
            for x in (-2.5, -0.5, 1.5):
                b.box(sp, 'gold', x, -21 + (1 if x != -0.5 else 0), -0.5, 1, 4 - (1 if x != -0.5 else 0), 1)
    return b


# ------------------------------------------------------------------ 氷晶の精霊(山脈 31-36、雑魚・術。base)
def rime_elemental():
    b = B(dict(ice=('gel', (170, 214, 240)), ice2=('gel', (130, 180, 220)), deep=('gel', (90, 140, 200)), core=('glow', (150, 240, 255)),
               eye=('eye', (230, 255, 255)), snow=('stone', (236, 242, 248))))
    body = b.part(b.m.root, (0, 10, 0), name='body')
    # 下へ尖る氷柱の束(浮いている)
    for (x, z, h, w) in ((0, 0, 10, 4), (-2.5, -1, 7, 2.5), (2.5, 0.5, 8, 2.5), (0, 2.5, 6, 2.5), (-1, -2.5, 5, 2), (1.5, -2, 6, 2)):
        b.box(body, 'ice2' if h > 7 else 'deep', x - w / 2, 0, z - w / 2, w, h, w)
    torso = b.part(body, (0, 0, 0), name='torso')
    b.box(torso, 'ice', -5, -9, -4, 10, 9, 8)
    b.box(torso, 'deep', -2.5, -7, -4.3, 5, 5, 1)
    b.box(torso, 'core', -1.5, -6, -4.7, 3, 3, 1)
    for (x, y, z, rx, rz, h) in ((-5, -9, 0, 0, 35, 9), (5, -9, 0, 0, -35, 10), (-3, -9, 3, -35, 15, 7), (3, -9, 3, -35, -15, 8), (0, -9, 4, -50, 0, 9)):
        b.box(torso, 'ice2', -1.25, -h, -1.25, 2.5, h, 2.5, off=(x, y, z), rot=(rx, 0, rz))   # 背の氷柱
    head = b.part(torso, (0, -9, -1), name='head')
    b.box(head, 'snow', -3, -5, -3, 6, 5, 6)                               # 氷の面
    b.decal('eye', head, -2.5, -3.5, -3.5, 2, 1, 1); b.decal('eye', head, 0.5, -3.5, -3.5, 2, 1, 1)
    for i in range(6):   # 氷の冠
        b.fan(head, 'ice' if i % 2 else 'ice2', (0, -5, 0), i * 60, 20, (-0.75, -5 - (i % 2) * 3, -0.75, 1.5, 5 + (i % 2) * 3, 1.5))
    # 浮く輪
    ring = b.part(body, (0, -4, 0), (12, 0, 0), name='ring')
    for i in range(10):
        f = b.frame(ring, (0, 0, 0), i * 36, 90)
        b.box(f, 'ice2' if i % 2 else 'core', -0.75, -11, -0.75, 1.5, 2.5, 1.5)
    # 肩から離れて浮く腕(氷塊の束)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 8, -7, 0), (0, 0, -sx * 10), name='arm_' + s)
        b.box(a, 'ice', -2, -2, -2, 4, 4, 4)
        fa = b.part(a, (0, 3, 0), (-15, 0, 0), name='forearm_' + s)
        b.box(fa, 'ice2', -1.5, 0.5, -1.5, 3, 3, 3)
        b.box(fa, 'ice', -2.5, 4.5, -2.5, 5, 4, 5)
        for k in (-1, 0, 1):
            b.box(fa, 'ice2', -0.6, 8, -0.6, 1.2, 4, 1.2, off=(k * 1.5, 0, 0), rot=(0, 0, k * 15))
    return b


# ------------------------------------------------------------------ 吹雪のハーピー(山脈 32-38、雑魚・飛。base)
def blizzard_harpy():
    b = B(dict(skin=('skin', (226, 204, 190)), feather=('fur', (230, 236, 244)), feather2=('fur', (170, 190, 214)), tip=('fur', (90, 110, 150)),
               talon=('bone', (60, 60, 70)), leg=('hide', (210, 170, 70)), hair=('fur', (196, 214, 236)), eye=('eye', (120, 220, 255))))
    body = b.part(b.m.root, (0, 11, 0), name='body')
    b.box(body, 'feather', -3, -2, -2.5, 6, 4, 5)
    for s, sx in (('l', 1), ('r', -1)):   # 鳥の脚
        th = b.part(body, (sx * 1.8, 1, 0), (-30, 0, 0), name='thigh_' + s)
        b.box(th, 'feather', -1.5, -1, -1.5, 3, 6, 3)
        sh = b.part(th, (0, 5, 0), (60, 0, 0), name='shin_' + s)
        b.box(sh, 'leg', -0.75, 0, -0.75, 1.5, 6, 1.5)
        ft = b.part(sh, (0, 6, 0), (-30, 0, 0), name='foot_' + s)
        for k in (-1, 0, 1):
            b.box(ft, 'leg', -0.4, -0.5, -3.5, 0.8, 1, 3.5, rot=(0, k * 25, 0))
            b.box(ft, 'talon', -0.4, -0.5, -4.8, 0.8, 1.5, 1.4, rot=(0, k * 25, 0))
        b.box(ft, 'talon', -0.4, -0.5, 0, 0.8, 1, 2)
    tail = b.part(body, (0, 0, 2.5), (-60, 0, 0), name='tail')
    for i in range(5):
        b.fan(tail, 'feather2' if i % 2 else 'feather', (0, 0, 0), 0, 0, (-1, 0, -0.5, 2, 9, 1), roll=-30 + i * 15)
    torso = b.part(body, (0, -2, 0), name='torso')
    b.box(torso, 'skin', -3, -8, -2, 6, 8, 4)
    b.box(torso, 'feather', -3.3, -4, -2.3, 6.6, 4, 4.6)
    b.box(torso, 'feather2', -3.5, -9, -2.5, 7, 2, 5)
    head = b.part(torso, (0, -8, 0), name='head')
    b.box(head, 'skin', -2.5, -5, -2.5, 5, 5, 5)
    b.decal('eye', head, -2, -3, -3, 1.5, 1, 1); b.decal('eye', head, 0.5, -3, -3, 1.5, 1, 1)
    for i in range(7):   # 逆立つ羽の髪
        b.fan(head, 'hair' if i % 2 else 'feather2', (0, -4.5, 1), 180, 35, (-1, -7, -0.5, 2, 7, 1), roll=-45 + i * 15)
    b.box(head, 'hair', -2.8, -5.5, -2.8, 5.6, 2, 5.6)
    # 腕が大きな翼
    for s, sx in (('l', 1), ('r', -1)):
        w = b.part(torso, (sx * 3, -7, 0), (-60, sx * 15, -sx * 25), name='wing_' + s)
        x0 = 0 if sx > 0 else -9
        b.box(w, 'skin', x0, -1, -1, 9, 2, 2)
        b.box(w, 'feather', x0, -0.5, 0.5, 9, 1, 7)
        wt = b.part(w, (sx * 9, 0, 0), (0, sx * 10, -sx * 10), name='wingtip_' + s)
        x1 = 0 if sx > 0 else -12
        b.box(wt, 'feather2', x1, -0.5, -0.8, 12, 1.2, 1.6)
        for k in range(6):   # 風切羽
            b.box(wt, 'tip' if k % 2 else 'feather2', (0 if sx > 0 else -2) + sx * k * 2, -0.3, 0, 2, 1, 9 + k * 0.8)
        b.box(wt, 'talon', (0 if sx > 0 else -1.2) + sx * 12, -0.8, -1.2, 1.2, 1.2, 2.2)   # 翼の先の鉤爪
    return b


# ------------------------------------------------------------------ グリフォン(山脈 36-40、精鋭・飛。base)
def griffon():
    b = B(dict(fur=('fur', (196, 150, 90)), fur2=('fur', (164, 120, 70)), white=('fur', (236, 232, 220)), feather=('fur', (110, 80, 54)),
               feather2=('fur', (150, 110, 70)), beak=('bone', (240, 196, 70)), talon=('bone', (60, 54, 50)), leg=('hide', (220, 176, 80)), eye=('eye', (255, 200, 40)), dark=('flat', (30, 24, 20))))
    body = b.part(b.m.root, (0, 10, 0), name='body')
    b.box(body, 'fur', -5, -5, -1, 10, 10, 12)                             # 獅子の後ろ半分
    b.box(body, 'feather2', -5.5, -6, -11, 11, 11, 11)                    # 鷲の胸
    b.box(body, 'white', -4.5, -3, -11.8, 9, 8, 2)
    for name, x, z, fore in (('leg_fl', 1, -7, True), ('leg_fr', -1, -7, True), ('leg_hl', 1, 7, False), ('leg_hr', -1, 7, False)):
        g = b.part(body, (x * 3.5, 3, z), name=name)
        if fore:   # 鷲の脚と鉤爪
            b.box(g, 'feather2', -2, -2, -2, 4, 6, 4)
            b.box(g, 'leg', -1, 4, -1, 2, 6, 2)
            for k in (-1, 0, 1):
                b.box(g, 'leg', -0.5, 9.5, -3.5, 1, 1.5, 3.5, rot=(0, k * 25, 0))
                b.box(g, 'talon', -0.5, 9, -4.8, 1, 2, 1.5, rot=(0, k * 25, 0))
        else:      # 獅子の後ろ脚
            b.box(g, 'fur', -2.5, -4, -3, 5, 8, 6)
            b.box(g, 'fur2', -1.5, 4, -0.5, 3, 5, 3)
            b.box(g, 'fur2', -2.5, 9, -2.5, 5, 2, 5)
    neck = b.part(body, (0, -4, -10), (25, 0, 0), name='neck')
    b.box(neck, 'white', -3, -7, -3, 6, 8, 6)
    head = b.part(neck, (0, -7, 0), (-25, 0, 0), name='head')
    b.box(head, 'white', -3.5, -6, -4, 7, 6, 7)
    b.box(head, 'beak', -1.5, -4.5, -8, 3, 3, 4)                           # 鉤の嘴
    b.box(head, 'beak', -1, -2, -8.5, 2, 2.5, 1.5)
    jaw = b.part(head, (0, -1.5, -4), name='jaw')
    b.box(jaw, 'beak', -1.2, 0, -3.5, 2.4, 1, 3.5)
    b.decal('eye', head, -3.6, -4.5, -3, 1, 1, 1.5); b.decal('eye', head, 2.6, -4.5, -3, 1, 1, 1.5)
    b.decal('dark', head, -3.6, -5.5, -3.5, 1, 1, 2.5); b.decal('dark', head, 2.6, -5.5, -3.5, 1, 1, 2.5)
    for sx in (-1, 1):   # 耳の房
        b.box(head, 'feather2', -0.75, -4, -0.75, 1.5, 4, 1.5, off=(sx * 2.5, -5.5, 1.5), rot=(-40, 0, sx * 20))
    # 大きな翼
    for s, sx in (('l', 1), ('r', -1)):
        w = b.part(body, (sx * 5, -5, -6), (-10, sx * 15, -sx * 40), name='wing_' + s)
        x0 = 0 if sx > 0 else -12
        b.box(w, 'feather2', x0, -1.5, -1.5, 12, 3, 3)
        b.box(w, 'feather', x0, -0.5, 1, 12, 1.5, 9)
        wt = b.part(w, (sx * 12, 0, 0), (0, sx * 10, -sx * 15), name='wingtip_' + s)
        b.box(wt, 'feather2', 0 if sx > 0 else -10, -1, -1, 10, 2, 2)
        for k in range(7):
            b.box(wt, 'feather' if k % 2 else 'white', (0 if sx > 0 else -2) + sx * k * 1.8, -0.5, 0, 2, 1, 10 + k * 1.2)
    tail = b.part(body, (0, -3, 11), (40, 0, 0), name='tail')
    b.box(tail, 'fur', -0.75, 0, -0.75, 1.5, 10, 1.5)
    b.box(tail, 'feather', -1.5, 9, -1.5, 3, 4, 3)
    return b


# ------------------------------------------------------------------ 霜の巨人(山脈 38-40、精鋭。dark)
def frost_giant():
    b = B(dict(skin=('skin', (124, 150, 170)), skin2=('skin', (96, 120, 144)), beard=('gel', (200, 226, 240)), fur=('fur', (70, 62, 58)),
               iron=('metal', (84, 86, 94)), ice=('gel', (150, 200, 230)), leather=('leather', (64, 50, 42)), eye=('eye', (120, 230, 255)), bone=('bone', (200, 192, 176))))
    body = b.part(b.m.root, (0, 2, 0), name='body')
    b.box(body, 'leather', -7, -2, -5, 14, 6, 10)
    b.box(body, 'fur', -7.5, 2, -5.5, 15, 5, 11)                          # 毛皮の腰巻
    biped_legs(b, body, ('skin2', 'skin'), 4, 6, 22)
    for s in ('l', 'r'):   # 脛の毛皮
        pass
    torso = b.part(body, (0, -2, 0), (10, 0, 0), name='torso')
    b.box(torso, 'skin', -8, -16, -5, 16, 16, 10)
    b.box(torso, 'skin2', -6, -14, -5.4, 5.5, 5, 1); b.box(torso, 'skin2', 0.5, -14, -5.4, 5.5, 5, 1)
    b.box(torso, 'leather', -1, -16, -5.5, 2, 16, 1, rot=(0, 0, 35))      # 斜めの帯
    b.box(torso, 'fur', -10, -18, -6, 20, 5, 12)                          # 毛皮の肩掛け
    b.box(torso, 'fur', -9, -14, 4, 18, 14, 3)                            # 背の毛皮
    for i in range(4):   # 肩掛けの骨飾り
        b.box(torso, 'bone', -1, -1, -1, 2, 3, 2, off=(-6 + i * 4, -13, -6.2))
    head = b.part(torso, (0, -17, -2), (-10, 0, 0), name='head')
    b.box(head, 'skin', -4, -8, -4, 8, 8, 8)
    b.decal('eye', head, -3, -5, -4.5, 2, 1, 1); b.decal('eye', head, 1, -5, -4.5, 2, 1, 1)
    b.box(head, 'skin2', -4, -6, -4.4, 8, 1, 1)
    b.box(head, 'beard', -4.5, -3, -4.6, 9, 5, 3)                          # 氷の髭
    b.box(head, 'beard', -3.5, 2, -4.4, 7, 5, 2)
    b.box(head, 'beard', -2, 7, -4, 4, 3, 1.5)
    b.box(head, 'iron', -4.5, -9.5, -4.5, 9, 3.5, 9)                       # 鉄の兜
    b.box(head, 'iron', -1, -9, -5, 2, 5, 1)
    for sx in (-1, 1):   # 兜の大角
        hn = b.part(head, (sx * 4.5, -8, 0), (0, 0, -sx * 60))
        b.box(hn, 'bone', -2, -8, -2, 4, 8, 4)
        hn2 = b.part(hn, (0, -8, 0), (0, 0, sx * 55))
        b.box(hn2, 'bone', -1.5, -7, -1.5, 3, 7, 3)
        b.box(hn2, 'bone', -0.75, -11, -0.75, 1.5, 4, 1.5, rot=(0, 0, sx * 30))
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 10, -15, 0), (-15 if s == 'l' else -20, 0, -sx * 12), name='arm_' + s)
        b.box(a, 'skin', -3, -1, -3, 6, 11, 6)
        b.box(a, 'iron', -3.5, -2, -3.5, 7, 4, 7)
        fa = b.part(a, (0, 10, 0), (-30, 0, 0), name='forearm_' + s)
        b.box(fa, 'skin2', -2.75, 0, -2.75, 5.5, 10, 5.5)
        b.box(fa, 'leather', -3.2, 3, -3.2, 6.4, 4, 6.4)
        b.box(fa, 'skin', -3, 10, -3, 6, 4, 6)
        if s == 'r':   # 氷塊の棍棒
            cl = b.part(fa, (0, 12, 0), (150, 0, -15), name='club')
            b.box(cl, 'leather', -1.25, -6, -1.25, 2.5, 10, 2.5)
            b.box(cl, 'ice', -4, -20, -4, 8, 14, 8)
            for (x, y, z, rx, rz) in ((3.5, -16, 0, 0, -50), (-3.5, -12, 1, 0, 50), (0, -20, 0, 0, 0), (1, -14, -3.5, -50, 0), (-1, -18, 3.5, 50, 0)):
                b.box(cl, 'ice', -1.25, -4, -1.25, 2.5, 4, 2.5, off=(x, y, z), rot=(rx, 0, rz))
    return b


# ------------------------------------------------------------------ 沼のトロール(沼 42-47、雑魚・重)
def mire_troll():
    b = B(dict(skin=('hide', (88, 102, 80)), skin2=('hide', (66, 78, 62)), moss=('moss', (70, 92, 50)), mud=('stone', (66, 54, 42)),
               tusk=('bone', (210, 200, 170)), eye=('eye', (255, 200, 60)), cloth=('cloth', (70, 56, 44)), shroom=('moss', (150, 120, 90)), bone=('bone', (190, 180, 160))))
    body = b.part(b.m.root, (0, 12, 0), name='body')
    b.box(body, 'cloth', -6, -2, -4, 12, 6, 8)
    for i in range(5):   # ぼろの腰布
        b.box(body, 'cloth', -5 + i * 2.2, 4, -4.3, 1.8, 2 + (i % 3), 1)
    biped_legs(b, body, ('skin', 'skin2'), 3.5, 5, 12, foot=('foot', 5))
    torso = b.part(body, (0, -2, 0), (35, 0, 0), name='torso')
    b.box(torso, 'skin', -7, -13, -5, 14, 13, 10)
    b.box(torso, 'skin2', -5, -5, -5.5, 10, 5, 1)                         # 腹
    b.box(torso, 'moss', -8, -15, -1, 16, 6, 8)                          # 苔むした背の瘤
    b.box(torso, 'mud', -6, -16, 1, 12, 3, 6)
    for (x, z) in ((-4, 3), (3, 2), (0, 5)):
        b.box(torso, 'shroom', x - 1, -18, z - 1, 2, 2, 2)
        b.box(torso, 'shroom', x - 2, -19, z - 2, 4, 1, 4)
    for i in range(5):   # 骨の首飾り
        b.box(torso, 'bone', -0.5, 0, -0.5, 1, 2, 1, off=(-4 + i * 2, -12, -5.6))
    head = b.part(torso, (0, -12, -5), (-40, 0, 0), name='head')
    b.box(head, 'skin', -4, -6, -6, 8, 7, 7)
    b.box(head, 'skin2', -1.5, -4, -8.5, 3, 4, 3)                          # 大きな鼻
    b.box(head, 'skin2', -4.2, -5, -6.3, 8.4, 1.5, 1)                     # 眉
    b.decal('eye', head, -3, -3.5, -6.5, 1.5, 1, 1); b.decal('eye', head, 1.5, -3.5, -6.5, 1.5, 1, 1)
    jaw = b.part(head, (0, 0, -1), (10, 0, 0), name='jaw')
    b.box(jaw, 'skin', -4.5, 0, -6, 9, 3, 6)
    for sx in (-1, 1):
        b.box(jaw, 'tusk', -0.75, -4, -0.75, 1.5, 4, 1.5, off=(sx * 3, 0.5, -5.2), rot=(-10, 0, sx * 10))
        b.box(head, 'skin2', -0.5, -1, -0.5, 1, 2, 4, off=(sx * 4.2, -4, -3), rot=(0, sx * 60, 0))   # 耳
    for s, sx in (('l', 1), ('r', -1)):   # 地面に届く長い腕
        a = b.part(torso, (sx * 8.5, -11, -1), (-55, 0, -sx * 12), name='arm_' + s)
        b.box(a, 'skin', -2.75, -2, -2.75, 5.5, 11, 5.5)
        b.box(a, 'moss', -3, -2.5, -3, 6, 3, 6)
        fa = b.part(a, (0, 10, 0), (-10, 0, 0), name='forearm_' + s)
        b.box(fa, 'skin2', -2.5, 0, -2.5, 5, 9, 5)
        b.box(fa, 'skin', -3.5, 9, -3.5, 7, 5, 7)                          # 大きな拳
        b.box(fa, 'mud', -3.7, 12.5, -3.7, 7.4, 1.5, 7.4)
    return b


# ------------------------------------------------------------------ 泣き女の霊(沼 41-46、雑魚・術)
def banshee():
    b = B(dict(robe=('gel', (150, 168, 160)), robe2=('gel', (110, 128, 124)), wisp=('gel', (90, 104, 104)), skin=('skin', (200, 208, 204)),
               hair=('fur', (34, 36, 40)), eye=('eye', (190, 255, 230)), mouth=('flat', (16, 16, 18)), glow=('glow', (160, 255, 220))))
    body = b.part(b.m.root, (0, 9, 0), name='body')
    # 裂けた衣の裾: 下へ細り、千切れた筋になって消える
    for (w, y, h, d) in ((8, 0, 4, 6), (9.5, 4, 3, 7.5)):
        b.box(body, 'robe', -w / 2, y, -d / 2, w, h, d)
    for i in range(12):   # 裂けて垂れる裾(外へ開きながら細る)
        f = b.frame(body, (0, 6, 0), i * 30 + 15, 162)
        L = 7 + (i * 7) % 6
        b.box(f, 'robe2' if i % 2 else 'wisp', -1.5, -L, 2.5, 3, L, 1)
    torso = b.part(body, (0, 0, 0), (12, 0, 0), name='torso')
    b.box(torso, 'robe', -3.5, -9, -2.5, 7, 9, 5)
    b.box(torso, 'skin', -3, -9.2, -2.7, 6, 2, 1)
    head = b.part(torso, (0, -9, -0.5), (10, 0, 0), name='head')
    b.box(head, 'skin', -2.5, -5.5, -2.5, 5, 5.5, 5)
    b.decal('eye', head, -2, -4, -3, 1.5, 1, 1); b.decal('eye', head, 0.5, -4, -3, 1.5, 1, 1)
    jaw = b.part(head, (0, -1, -1), (25, 0, 0), name='jaw')
    b.box(jaw, 'skin', -2, 0, -1.6, 4, 3.5, 1.5)                         # 叫んで外れた顎
    b.decal('mouth', head, -1.5, -2, -3, 3, 2, 1)
    b.decal('mouth', jaw, -1.5, 0, -2, 3, 3, 1)
    # 顔の前へ垂れる長い髪と、後ろへ流れる髪
    b.box(head, 'hair', -3, -6, -3, 6, 2, 6)
    for x in (-3, -2, 1.5, 2.5):
        b.box(head, 'hair', x, -4.5, -3.1, 0.6 if abs(x) > 2.5 else 1, 9 + abs(x), 1)
    hair = b.part(head, (0, -5, 2.5), (-25, 0, 0), name='hair')
    for i in range(5):
        b.box(hair, 'hair', -3 + i * 1.3, 0, -0.5, 1.2, 12 + (i % 2) * 4, 1.5)
    for s, sx in (('l', 1), ('r', -1)):   # 前へ伸ばす細く長い腕
        a = b.part(torso, (sx * 4, -8, 0), (-75 if s == 'l' else -55, 0, -sx * 15), name='arm_' + s)
        b.box(a, 'robe2', -1.75, -1, -1.75, 3.5, 6, 3.5)
        fa = b.part(a, (0, 5, 0), (-15, 0, 0), name='forearm_' + s)
        b.box(fa, 'robe', -2, 0, -2, 4, 3, 4)
        for k in range(3):   # 垂れる袖
            b.box(fa, 'wisp', -1.8 + k * 1.3, 2, 1.5, 1, 3 + k * 2, 1)
        b.box(fa, 'skin', -0.6, 2, -0.6, 1.2, 5, 1.2)
        for k in (-1, 0, 1):
            b.box(fa, 'skin', -0.3, 6.5, -0.3, 0.6, 3.5, 0.6, off=(k * 0.6, 0, 0), rot=(0, 0, k * 12))
    for (x, y, z) in ((-7, -6, 2), (6, -12, 3), (-5, 2, -3)):   # 漂う魂の灯
        b.box(body, 'glow', -0.75, -0.75, -0.75, 1.5, 1.5, 1.5, off=(x, y, z))
    return b


# ------------------------------------------------------------------ 三つ首の沼蛇(沼 47-50、精鋭)
def mire_hydra():
    b = B(dict(scale=('hide', (52, 70, 54)), scale2=('hide', (38, 52, 42)), belly=('hide', (140, 140, 100)), fin=('bone', (150, 130, 110)),
               mouth=('flat', (40, 14, 18)), tooth=('bone', (220, 212, 190)), eye=('eye', (230, 255, 60)), venom=('glow', (150, 255, 80)), moss=('moss', (60, 80, 44))))
    body = b.part(b.m.root, (0, 14, 0), name='body')
    b.box(body, 'scale', -7, -5, -9, 14, 10, 18)
    b.box(body, 'belly', -6, 4.5, -8, 12, 1, 16)
    b.box(body, 'moss', -6, -5.5, -4, 12, 1, 10)
    for i in range(5):   # 背の骨の鰭
        b.box(body, 'fin', -0.5, -4 - (i % 2), -1, 1, 4 + (i % 2), 3, off=(0, -5, -6 + i * 3.5), rot=(-20, 0, 0))
    for name, x, z in (('leg_fl', 1, -6), ('leg_fr', -1, -6), ('leg_hl', 1, 6), ('leg_hr', -1, 6)):   # 太く短い蜥蜴の脚
        g = b.part(body, (x * 7, 2, z), (0, 0, -x * 25), name=name)
        b.box(g, 'scale2', -2, -1, -2, 4, 6, 4)
        g2 = b.part(g, (0, 5, 0), (0, 0, x * 25), name='shin' + name[3:])
        b.box(g2, 'scale2', -1.5, 0, -1.5, 3, 4, 3)
        b.box(g2, 'scale', -2.5, 3, -3.5, 5, 1.5, 5)
        for k in (-1, 0, 1):
            b.box(g2, 'fin', -0.4, 3.5, -4.8, 0.8, 1, 1.5, off=(k * 1.5, 0, 0))
    # 三つの首
    for nm, x, yaw, tilt in (('l', 4.5, -30, 25), ('c', 0, 0, 15), ('r', -4.5, 30, 25)):
        f = b.part(body, (x, -2, -8), (0, yaw, 0))
        n1 = b.part(f, (0, 0, 0), (tilt + 20, 0, 0), name='neck_' + nm)
        b.box(n1, 'scale', -2.5, -9, -2.5, 5, 10, 5)
        b.box(n1, 'belly', -2, -9, -2.8, 4, 10, 0.6)
        n2 = b.part(n1, (0, -9, 0), (-25, 0, 0), name='neck2_' + nm)
        b.box(n2, 'scale', -2, -9, -2, 4, 9, 4)
        b.box(n2, 'fin', -0.5, -9, 1.5, 1, 8, 2)
        hd = b.part(n2, (0, -9, 0), (-55 + (10 if nm == 'c' else 0), 0, 0), name='head_' + nm)
        b.box(hd, 'scale', -2.75, -4, -3, 5.5, 4.5, 6)
        b.box(hd, 'scale2', -2.25, -3, -8, 4.5, 3, 5)
        for sx in (-1, 1):   # 頭の鰭の冠
            b.box(hd, 'fin', -0.5, -4, -0.5, 1, 4, 3, off=(sx * 2.2, -3.5, 1), rot=(-40, 0, sx * 30))
        b.decal('eye', hd, -2.9, -3, -3.5, 1, 1, 1.5); b.decal('eye', hd, 1.9, -3, -3.5, 1, 1, 1.5)
        jw = b.part(hd, (0, 0.5, -2), (30, 0, 0), name='jaw_' + nm)
        b.box(jw, 'scale2', -2, 0, -6, 4, 1.5, 6)
        b.box(jw, 'mouth', -1.6, -0.2, -5.6, 3.2, 0.5, 5.2)
        for sx in (-1, 1):
            b.box(jw, 'tooth', -0.3, -1.2, -0.3, 0.6, 1.2, 0.6, off=(sx * 1.4, 0, -5.4))
            b.box(hd, 'tooth', -0.3, 0, -0.3, 0.6, 1.4, 0.6, off=(sx * 1.4, 0, -7.4))
        b.box(jw, 'venom', -0.4, 1.5, -5, 0.8, 2.5, 0.8)
    tail = b.part(body, (0, -1, 9), (10, 0, 0), name='tail')
    b.box(tail, 'scale', -3.5, -3, 0, 7, 6, 8)
    t2 = b.part(tail, (0, 0, 8), (5, 20, 0), name='tail2')
    b.box(t2, 'scale2', -2.5, -2, 0, 5, 4, 8)
    t3 = b.part(t2, (0, 0, 8), (0, 25, 0), name='tail3')
    b.box(t3, 'scale', -1.5, -1, 0, 3, 3, 7)
    b.box(t3, 'fin', -0.5, -3, 2, 1, 2, 4)
    return b


# ------------------------------------------------------------------ 灰の魔人(アシュヴェル 50-56、雑魚・術)
def ash_ifrit():
    b = B(dict(rock=('stone', (54, 48, 50)), rock2=('stone', (38, 34, 36)), lava=('glow', (255, 120, 30)), lava2=('glow', (255, 200, 60)),
               horn=('bone', (70, 60, 58)), eye=('eye', (255, 230, 120)), hoof=('stone', (28, 24, 26)), ash=('stone', (110, 104, 100))))
    body = b.part(b.m.root, (0, 10, 0), name='body')
    b.box(body, 'rock2', -5, -2, -3.5, 10, 4, 7)
    for s, sx in (('l', 1), ('r', -1)):   # 獣の脚(逆膝と蹄)
        th = b.part(body, (sx * 3, 0, 0), (-25, 0, 0), name='thigh_' + s)
        b.box(th, 'rock', -2.25, -1, -2.25, 4.5, 7, 4.5)
        sh = b.part(th, (0, 6, 0), (55, 0, 0), name='shin_' + s)
        b.box(sh, 'rock2', -1.5, 0, -1.5, 3, 6, 3)
        b.decal('lava', sh, -1.6, 1, -1.6, 0.6, 4, 0.6)
        ft = b.part(sh, (0, 6, 0), (-30, 0, 0), name='foot_' + s)
        b.box(ft, 'rock', -1, 0, -1, 2, 3, 2)
        b.box(ft, 'hoof', -1.75, 2.5, -2.25, 3.5, 1.5, 3.5)
    torso = b.part(body, (0, -2, 0), (12, 0, 0), name='torso')
    b.box(torso, 'rock', -4.5, -4, -3, 9, 4, 6)
    b.box(torso, 'rock', -7.5, -13, -4.5, 15, 9, 9)
    for (x, y, h) in ((-3, -12, 6), (2, -11, 5), (-6, -9, 3), (5, -8, 3), (0, -6, 3)):   # 溶岩のひび
        b.decal('lava', torso, x, y, -5, 1, h, 1)
    b.decal('lava2', torso, -1.5, -11, -5, 3, 3, 1)
    b.box(torso, 'ash', -8, -14, -5, 16, 2, 10)
    head = b.part(torso, (0, -13, -1), (-12, 0, 0), name='head')
    b.box(head, 'rock', -3.5, -7, -3.5, 7, 7, 7)
    b.box(head, 'rock2', -3.5, -5.2, -4, 7, 1, 1)
    b.decal('eye', head, -3, -4.5, -4, 2, 1, 1); b.decal('eye', head, 1, -4.5, -4, 2, 1, 1)
    b.decal('lava', head, -2, -2, -4, 4, 1, 1)
    for sx in (-1, 1):   # 大きく反った角
        hn = b.part(head, (sx * 3.5, -6, 0), (-10, 0, -sx * 70))
        b.box(hn, 'horn', -1.5, -6, -1.5, 3, 6, 3)
        hn2 = b.part(hn, (0, -6, 0), (-30, 0, sx * 60))
        b.box(hn2, 'horn', -1, -6, -1, 2, 6, 2)
        b.box(hn2, 'lava2', -0.5, -9, -0.5, 1, 3, 1, rot=(-30, 0, 0))
    for i in range(7):   # 燃える髪
        b.fan(head, 'lava' if i % 2 else 'lava2', (0, -6.5, 1.5), 180, 30, (-1, -6 - (i % 3) * 2, -1, 2, 6 + (i % 3) * 2, 2), roll=-45 + i * 15)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 9, -11, 0), (-20, 0, -sx * 20), name='arm_' + s)
        b.box(a, 'rock', -3, -2, -3, 6, 5, 6)
        b.box(a, 'rock2', -2.5, 2, -2.5, 5, 6, 5)
        fa = b.part(a, (0, 8, 0), (-40, 0, 0), name='forearm_' + s)
        b.box(fa, 'rock', -2.5, 0, -2.5, 5, 7, 5)
        b.box(fa, 'rock2', -3.2, 7, -3.2, 6.4, 4.5, 6.4)                    # 溶岩の拳
        b.decal('lava', fa, -3.3, 8, -3.3, 6.6, 1, 6.6)
        b.decal('lava2', fa, -3.3, 10, -3.3, 6.6, 1.5, 6.6)
        for k in range(3):
            b.box(fa, 'lava2', -0.5, -3, -0.5, 1, 3, 1, off=(-2 + k * 2, 0, 3), rot=(-40, 0, 0))
    return b


# ------------------------------------------------------------------ 黒曜の石像鬼(アシュヴェル 51-57、雑魚・飛)
def obsidian_gargoyle():
    b = B(dict(obs=('stone', (44, 38, 56)), obs2=('stone', (30, 26, 40)), vein=('glow', (190, 90, 255)), horn=('stone', (70, 62, 84)),
               eye=('eye', (255, 120, 255)), claw=('bone', (150, 140, 160)), wing=('leather', (36, 32, 48))))
    body = b.part(b.m.root, (0, 15, 0), name='body')
    b.box(body, 'obs', -4, -2, -3, 8, 4, 6)
    for s, sx in (('l', 1), ('r', -1)):   # しゃがんだ脚
        th = b.part(body, (sx * 3.5, 0, 0), (-70, 0, -sx * 15), name='thigh_' + s)
        b.box(th, 'obs', -2, -1, -2, 4, 7, 4)
        sh = b.part(th, (0, 6, 0), (120, 0, 0), name='shin_' + s)
        b.box(sh, 'obs2', -1.5, 0, -1.5, 3, 6, 3)
        ft = b.part(sh, (0, 6, 0), (-50, 0, 0), name='foot_' + s)
        b.box(ft, 'obs', -1.75, 0, -4, 3.5, 1.5, 5)
        for k in (-1, 0, 1):
            b.box(ft, 'claw', -0.4, 0, -5.5, 0.8, 1.5, 1.5, off=(k * 1.2, 0, 0))
    torso = b.part(body, (0, -2, 0), (40, 0, 0), name='torso')
    b.box(torso, 'obs', -5.5, -10, -3.5, 11, 10, 7)
    b.decal('vein', torso, -4, -9, -4, 1, 4, 1); b.decal('vein', torso, 3, -7, -4, 1, 3, 1); b.decal('vein', torso, 0, -8, -4, 1, 2, 1)
    for i in range(4):   # 背の棘
        b.box(torso, 'horn', -0.75, -3, -0.75, 1.5, 3, 1.5, off=(0, -9 + i * 2.5, 3.5), rot=(-60, 0, 0))
    head = b.part(torso, (0, -10, -1.5), (-45, 0, 0), name='head')
    b.box(head, 'obs', -3, -5, -4, 6, 5, 6)
    b.box(head, 'obs2', -2, -3, -7, 4, 3, 3)                              # 突き出た口
    jaw = b.part(head, (0, 0, -2), (15, 0, 0), name='jaw')
    b.box(jaw, 'obs2', -2, 0, -5, 4, 1.5, 5)
    for sx in (-1, 1):
        b.box(jaw, 'claw', -0.3, -1.5, -0.3, 0.6, 1.5, 0.6, off=(sx * 1.5, 0, -4.6))
    b.decal('eye', head, -2.5, -3.5, -4.5, 1.5, 1, 1); b.decal('eye', head, 1, -3.5, -4.5, 1.5, 1, 1)
    for sx in (-1, 1):   # 後ろへ長く伸びる角
        hn = b.part(head, (sx * 2.5, -5, -1), (-60, 0, -sx * 15))
        b.box(hn, 'horn', -1.25, -6, -1.25, 2.5, 6, 2.5)
        hn2 = b.part(hn, (0, -6, 0), (-30, 0, 0))
        b.box(hn2, 'horn', -0.75, -6, -0.75, 1.5, 6, 1.5)
        b.box(hn2, 'vein', -0.4, -8, -0.4, 0.8, 2, 0.8)
    for s, sx in (('l', 1), ('r', -1)):
        a = b.part(torso, (sx * 6.5, -8.5, 0), (-60, 0, -sx * 10), name='arm_' + s)
        b.box(a, 'obs', -2, -1.5, -2, 4, 7, 4)
        fa = b.part(a, (0, 6, 0), (-40, 0, 0), name='forearm_' + s)
        b.box(fa, 'obs2', -1.5, 0, -1.5, 3, 6, 3)
        for k in (-1, 0, 1):
            b.box(fa, 'claw', -0.4, 6, -0.4, 0.8, 3, 0.8, off=(k * 1.1, 0, 0), rot=(0, 0, k * 15))
        # 大きな蝙蝠の翼(半ば広げる)
        w = b.part(torso, (sx * 3.5, -9, 3), (-20, -sx * 30, -sx * 50), name='wing_' + s)
        x0 = 0 if sx > 0 else -12
        b.box(w, 'obs2', x0, -1, -1, 12, 2, 2)
        b.box(w, 'wing', x0, -0.5, 1, 12, 1, 8)
        wt = b.part(w, (sx * 12, 0, 0), (0, sx * 30, sx * 30), name='wingtip_' + s)
        b.box(wt, 'obs2', 0 if sx > 0 else -11, -0.8, -0.8, 11, 1.6, 1.6)
        for k in range(4):
            b.box(wt, 'obs2', -0.5, -0.6, 0, 1, 1.2, 13 - k * 2, off=(sx * (1 + k * 3.3), 0, 0), rot=(0, sx * (-10 + k * 10), 0))
        b.box(wt, 'wing', 0 if sx > 0 else -11, -0.3, 0.8, 11, 1, 11)
        b.box(wt, 'vein', (0 if sx > 0 else -1.2) + sx * 11, -1, -1, 1.2, 1.2, 1.2)
    tail = b.part(body, (0, 0, 3), (-20, 0, 0), name='tail')
    b.box(tail, 'obs', -1, -1, 0, 2, 2, 9)
    t2 = b.part(tail, (0, 0, 9), (30, 30, 0), name='tail2')
    b.box(t2, 'obs2', -0.75, -0.75, 0, 1.5, 1.5, 8)
    b.box(t2, 'vein', -2, -0.5, 7, 4, 1, 3, rot=(0, 45, 0))              # 鏃の尾先
    return b


# ------------------------------------------------------------------ キマイラ(アシュヴェル 52-58、精鋭)
def chimera():
    b = B(dict(fur=('fur', (110, 60, 44)), fur2=('fur', (84, 44, 34)), mane=('fur', (34, 28, 28)), goat=('fur', (130, 124, 116)), horn=('bone', (60, 54, 50)),
               snake=('hide', (54, 74, 48)), belly=('hide', (150, 140, 100)), wing=('leather', (70, 36, 32)), wbone=('bone', (160, 150, 130)),
               eye=('eye', (255, 140, 40)), mouth=('flat', (40, 10, 10)), tooth=('bone', (226, 216, 190)), fire=('glow', (255, 130, 40))))
    body = b.part(b.m.root, (0, 10, 0), name='body')
    b.box(body, 'fur', -5.5, -5, -4, 11, 10, 15)
    b.box(body, 'fur', -6, -6, -12, 12, 12, 9)
    for name, x, z, fore in (('leg_fl', 1, -8, True), ('leg_fr', -1, -8, True), ('leg_hl', 1, 8, False), ('leg_hr', -1, 8, False)):
        g = b.part(body, (x * 4, 3, z), name=name)
        if fore:
            b.box(g, 'fur', -2.5, -2, -2.5, 5, 8, 5)
            b.box(g, 'fur2', -2, 6, -2, 4, 3, 4)
            b.box(g, 'fur2', -3, 9, -4, 6, 2, 6)
        else:
            b.box(g, 'fur', -3, -4, -3.5, 6, 8, 7)
            b.box(g, 'fur2', -2, 4, -1, 4, 5, 4)
            b.box(g, 'fur2', -3, 9, -3, 6, 2, 6)
        for k in (-1.5, 0, 1.5):
            b.box(g, 'tooth', -0.4, 10, -0.5, 0.8, 1, 1, off=(k, 0, -4 if fore else -3))
    # 獅子の頭
    head = b.part(body, (0, -3, -12), name='head')
    b.box(head, 'mane', -8, -10, -1, 16, 18, 6)
    for i in range(9):
        b.fan(head, 'mane', (0, -1, 2), 180, 10, (-1.5, -12, -1, 3, 12, 3), roll=-80 + i * 20)
    b.box(head, 'fur', -4, -5, -6, 8, 8, 6)
    b.box(head, 'fur2', -2.5, -2, -9, 5, 4, 3)
    b.box(head, 'mouth', -1, -2, -9.2, 2, 1, 1)
    jaw = b.part(head, (0, 2, -3), (25, 0, 0), name='jaw')
    b.box(jaw, 'fur2', -2.5, 0, -6, 5, 2, 6)
    b.box(jaw, 'fire', -1.5, -0.4, -5.5, 3, 0.6, 5)                       # 口の中の火
    for sx in (-1, 1):
        b.box(head, 'tooth', -0.4, 0, -0.4, 0.8, 2.5, 0.8, off=(sx * 1.8, 2, -8.5))
    b.decal('eye', head, -3.5, -3.5, -6.5, 2, 1, 1); b.decal('eye', head, 1.5, -3.5, -6.5, 2, 1, 1)
    # 背から生える山羊の頭
    gn = b.part(body, (0, -6, -1), (-20, 0, 0), name='goat_neck')
    b.box(gn, 'goat', -2, -7, -2, 4, 8, 4)
    gh = b.part(gn, (0, -7, 0), (40, 0, 0), name='goat_head')
    b.box(gh, 'goat', -2.5, -4, -3, 5, 5, 5)
    b.box(gh, 'goat', -1.75, -3, -7, 3.5, 3, 4)
    b.box(gh, 'goat', -1, 0, -6, 2, 3, 2)                                 # 顎髭
    b.decal('eye', gh, -2.6, -3, -2, 1, 1, 1); b.decal('eye', gh, 1.6, -3, -2, 1, 1, 1)
    for sx in (-1, 1):   # 渦巻く角
        hn = b.part(gh, (sx * 2, -4, 0), (-50, 0, -sx * 30))
        b.box(hn, 'horn', -1.25, -5, -1.25, 2.5, 5, 2.5)
        h2 = b.part(hn, (0, -5, 0), (-70, 0, 0))
        b.box(h2, 'horn', -1, -5, -1, 2, 5, 2)
        h3 = b.part(h2, (0, -5, 0), (-70, 0, 0))
        b.box(h3, 'horn', -0.75, -4, -0.75, 1.5, 4, 1.5)
    # 翼
    for s, sx in (('l', 1), ('r', -1)):
        w = b.part(body, (sx * 5.5, -5, -4), (0, sx * 20, -sx * 35), name='wing_' + s)
        x0 = 0 if sx > 0 else -12
        b.box(w, 'wbone', x0, -1, -1, 12, 2, 2)
        b.box(w, 'wing', x0, -0.5, 1, 12, 1, 9)
        wt = b.part(w, (sx * 12, 0, 0), (0, sx * 25, -sx * 15), name='wingtip_' + s)
        b.box(wt, 'wbone', 0 if sx > 0 else -11, -0.8, -0.8, 11, 1.6, 1.6)
        for k in range(4):
            b.box(wt, 'wbone', -0.5, -0.6, 0, 1, 1.2, 13 - k * 2, off=(sx * (1 + k * 3.3), 0, 0), rot=(0, sx * (-10 + k * 8), 0))
        b.box(wt, 'wing', 0 if sx > 0 else -11, -0.3, 0.8, 11, 1, 11)
    # 蛇の尾(先が蛇の頭)
    prev, off, sz = body, (0, -3, 11), 3
    for i, r in enumerate((30, 25, 20, -10, -30)):
        sg = b.part(prev, off, (r, 0, 0), name='tail' if i == 0 else 'tail%d' % i)
        b.box(sg, 'snake', -sz / 2, -sz / 2, 0, sz, sz, 5)
        b.box(sg, 'belly', -sz / 2 + 0.4, sz / 2 - 0.2, 0, sz - 0.8, 0.5, 5)
        prev, off, sz = sg, (0, 0, 5), max(2.2, sz - 0.2)
    sh = b.part(prev, (0, 0, 5), (-40, 180, 0), name='snake_head')
    b.box(sh, 'snake', -2, -2, -5, 4, 3, 5)
    b.decal('eye', sh, -2.1, -1.5, -4, 1, 1, 1); b.decal('eye', sh, 1.1, -1.5, -4, 1, 1, 1)
    sj = b.part(sh, (0, 1, -1), (35, 0, 0), name='snake_jaw')
    b.box(sj, 'snake', -1.75, 0, -4, 3.5, 1, 4)
    for sx in (-1, 1):
        b.box(sh, 'tooth', -0.3, 0, -0.3, 0.6, 2, 0.6, off=(sx * 1.2, 1, -4.5))
    return b


