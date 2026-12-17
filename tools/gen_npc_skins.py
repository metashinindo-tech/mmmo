"""NPC の見た目(依頼者の指示 2026-11-17: 前の絵は質感が気持ち悪いので、マインクラフトの人の形と 64×64 の皮に直す。顔と髪型は調べて個性を出し、人間らしく)。

調べた事(マインクラフトの皮の顔と髪の描き方。tutsplus・Planet Minecraft の「The Science of Skinning: Head and Face Design」ほか):
- 目は 1 行・2 画素(白と瞳)で、頭の上から 4 画素目。眉は目の 1 行上、髪と同じ系統の暗い色。鼻は肌を少し暗くするだけ、口は鼻の下に 2〜3 画素。
- 顔は真ん中の縦の線で左右対称(髪の分け目だけ崩す)。輪郭の端の列は少し暗くして丸みを出す。
- 髪は頭の上・後ろ・横を塗り、前髪は顔の上の 1〜3 行にぎざぎざに掛ける。立体の髪・襟・袖口は外側の層(帽子・上着の層)に描く。
- 色は少ない数の明暗(1 色につき 3〜4 段)で塗る。縁はなめらかにせず、画素のぎざぎざを残す。
形はマインクラフトのプレイヤーと同じ(頭 8・胴 8×12×4・腕 4(女性は 3)・脚 4、外側の層つき)。動きは前と同じ骨の名前(tools/gen_mobs.py の npc_anims)。
色(肌・髪・服・脚・飾り)は tools/gen_mobs.py の NPC_SKINS、性別・地域・役目の装いはここ。数値と割り振りは私の判断の初期値。
python3 tools/gen_npc_skins.py
"""
import hashlib
import json
import os
import sys

from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
PREVIEW = os.path.join(HERE, 'preview')

FEMALE = set('''rina mira selma sena nadia iris tsubaki mizuho lila willow nami suzu helga liv sigrid dolma eira astrid ingrid freya solveig sigrun
maren runa kari oddny hilde brynja saga yrsa pema gerd haldis vera tove berta lucia neri greta clara hanna hinoe kanae touko ichika shiori
nemu kazura hama yomogi mio uki tsuzumi nagi koma mino shion oriha elsie mabel ines greer nell petra wren umi maris kiku kaya melli lysa elsa
hazel chiyo fuki hotaru zaynab jamila huda ragna hedda tilda gudrun bodil akane tsuyu ume sawa kazue laila safiya liora kaede miko amina nour
yasmin salma fatima fenna ylva akiho fumi vivienne odette dalia nasra hala rania mina farah tamar brunhild yunis svanhild tora yura'''.split())
# 地域(装いの癖)。名前で分ける: 荒野 = 頭の布、東 = 着物、北 = 毛皮の襟と編み髪
DESERT = set('''laila tariq badr safiya farid khalid amina murad jamil nour yasmin salma omar hakim rashid fatima rahim dalia basim nasra kamal idris
zayd karim hala faris moussa rania yusuf mina aziz nadim farah sami orhan tamar zaynab jamila nabil huda zafir hamid'''.split())
EAST = set('''tsubaki mizuho tetsu nami yoshi kuro suzu hinoe kanae gai touko ichika genji shiori mitsuru ryo nemu kazura sada tamo gou ashio hama
yasu yomogi kusu tatara mio uki kaneyoshi tsuzumi gensai nagi yanagi koma houji mino kogure rokurou shion oriha umi kai sendo kiku kaya gen
chiyo fuki hotaru akane tsuyu ume sawa kazue kaede miko akiho fumi'''.split())
NORTH = set('''eirik helga gunnar liv sigrid dolma eira astrid bjorn ingrid ole freya solveig knut thorvald sigrun erland maren halvard runa aslak
kari nils oddny torsten hilde vidar brynja eskil saga ulf yrsa stig pema arne toke altan gerd haldis vera brand tove eyvind jorund ragna hedda
tilda gudrun bodil leif ylva'''.split())


def rnd(name, salt):
    return int(hashlib.md5(('%s:%s' % (name, salt)).encode()).hexdigest()[:8], 16)


def pick(name, salt, options):
    return options[rnd(name, salt) % len(options)]


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def lum(c):
    return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]


class Skin:
    def __init__(self):
        self.base = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
        self.px = self.base.load()

    def set(self, x, y, c, a=255):
        if c is None:
            return
        self.px[x, y] = (c[0], c[1], c[2], a)

    def box(self, u, v, w, h, d, fn):
        """マインクラフトの箱の展開(上・下・右・前・左・後ろ)。fn(face, x, y, W, H) が色(None = 塗らない)。"""
        faces = {
            'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d),
            'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h),
        }
        for face, (x0, y0, fw, fh) in faces.items():
            for y in range(fh):
                for x in range(fw):
                    c = fn(face, x, y, fw, fh)
                    if c is not None:
                        self.set(x0 + x, y0 + y, c[:3], c[3] if len(c) > 3 else 255)


def noise(name, x, y, c, amount=6):
    n = (rnd(name, '%d,%d' % (x, y)) % (amount * 2 + 1)) - amount
    return tuple(max(0, min(255, v + n)) for v in c)


def profile(name, title, role, colors):
    skin, hair, coat, leg, trim = colors
    female = name in FEMALE
    region = 'desert' if name in DESERT else 'east' if name in EAST else 'north' if name in NORTH else 'west'
    old = any(k in title for k in ('長老', '村長', '族長', '隠者', '僧院長', '墓守', '鐘守', 'ギルド長', '親方', '組合長')) or (lum(hair) > 170 and max(hair) - min(hair) < 30)
    if female:
        styles = ['long', 'bob', 'ponytail', 'bun', 'long', 'side_braid']
        if region == 'north':
            styles = ['braids', 'long', 'side_braid', 'bun']
        if region == 'east':
            styles = ['hime', 'bun', 'ponytail', 'bob']
        if old:
            styles = ['bun', 'bob']
    else:
        styles = ['short', 'side_part', 'spiky', 'messy', 'slick', 'short']
        if region == 'east':
            styles = ['short', 'topknot', 'messy', 'side_part']
        if old:
            styles = ['slick', 'balding', 'short']
    style = pick(name, 'hair', styles)
    beard = (not female) and (old or rnd(name, 'beard') % 3 == 0 or role == 'smith')
    beard_kind = pick(name, 'beardk', ['full', 'goatee', 'mustache', 'stubble']) if beard else None
    if old and beard:
        beard_kind = pick(name, 'beardo', ['full', 'mustache', 'full'])
    eye = pick(name, 'eye', [(60, 40, 24), (40, 70, 110), (50, 90, 50), (30, 30, 36), (90, 60, 30), (80, 110, 140)])
    if region in ('desert', 'east'):
        eye = pick(name, 'eye2', [(40, 26, 18), (30, 24, 20), (60, 40, 24)])
    outfit = outfit_of(title, role, region, female)
    head = 'none'
    if region == 'desert':
        head = 'scarf' if female else pick(name, 'wrap', ['turban', 'keffiyeh', 'none'])
    if role == 'inn' and female and region != 'desert':
        head = 'bandana'
    if outfit == 'hood':
        head = 'hood'
    glasses = outfit in ('scholar',) or role == 'identifier' or rnd(name, 'glass') % 9 == 0
    return dict(name=name, female=female, region=region, old=old, style=style, beard=beard_kind, eye=eye, outfit=outfit, head=head,
                glasses=glasses, skin=skin, hair=hair, coat=coat, leg=leg, trim=trim, blush=female and rnd(name, 'blush') % 2 == 0,
                freckles=rnd(name, 'freck') % 7 == 0 and region in ('west', 'north'))


def outfit_of(title, role, region, female):
    keys = [
        (('衛兵', '団長', '斥候', '見張り', '伝令'), 'armor'),
        (('司祭', '巫女', 'シスター', '祠守', '宮守', '僧院', '葬送', '清め師'), 'priest'),
        (('学者', '調査', '記録係', '書庫守', '刻印', '菌読み'), 'scholar'),
        (('番人', '番屋', '隠者'), 'hood'),
        (('網元', '漁師', '渡し守', '船頭', '舟', '葦'), 'fisher'),
        (('狩人', '牧童', '牧場', '羊飼い', '馬番', '養蜂'), 'ranger'),
        (('長老', '村長', '族長', 'ギルド長', '組合長', '隊商頭', '親方'), 'elder'),
    ]
    for ks, o in keys:
        if any(k in title for k in ks):
            return o
    if role == 'smith' or '鍛冶' in title or '蹄鉄' in title or '炉番' in title or '大工' in title or '木工' in title:
        return 'smith'
    if role == 'guild':
        return 'guild'
    if role == 'bank':
        return 'suit'
    if role == 'identifier':
        return 'scholar'
    if role == 'inn':
        return 'apron'
    if role in ('merchant', '') or '商' in title or '屋' in title:
        return 'apron' if not region == 'east' else 'kimono'
    return 'kimono' if region == 'east' else 'tunic'


# ---- 頭

def head_layer(s, p):
    name = p['name']
    skin = p['skin']
    sk_d = shade(skin, 0.86)
    sk_dd = shade(skin, 0.74)
    hair = p['hair']
    hair_d = shade(hair, 0.78)
    hair_l = mix(hair, (255, 255, 255), 0.18)
    style = p['style']
    long_hair = style in ('long', 'braids', 'hime', 'side_braid')

    def hair_px(x, y):
        c = hair if (x + y * 3 + rnd(name, 'h%d%d' % (x, y)) % 3) % 5 else hair_d
        if y == 0 and x % 3 == 1:
            c = hair_l
        return c

    def fringe(x, y):
        """前髪: 顔の前の上の行に掛ける髪(True = 髪)。"""
        if style == 'balding':
            return False
        if style in ('slick',):
            return y == 0
        if style == 'hime':
            return y <= 2 or (x in (0, 7) and y <= 6)
        if style == 'bob':
            return y <= 1 or (y == 2 and x not in (3, 4)) or (x in (0, 7) and y <= 5)
        if style == 'spiky':
            return y == 0 or (y == 1 and x % 2 == 0)
        if style == 'side_part':
            return y == 0 or (y == 1 and x <= 4) or (y == 2 and x <= 1)
        if style == 'messy':
            return y == 0 or (y == 1 and x not in (2, 5)) or (y == 2 and x in (0, 6))
        if style == 'topknot':
            return y == 0 or (x in (0, 7) and y <= 2)
        if style in ('long', 'ponytail', 'bun', 'braids', 'side_braid'):
            part = 3 if rnd(name, 'part') % 2 else 4
            return y == 0 or (y == 1 and x != part) or (y == 2 and x in (0, 1, 6, 7)) or (x in (0, 7) and y <= (5 if long_hair else 3))
        return y == 0 or (y == 1 and x in (0, 1, 6, 7))

    def face(x, y):
        c = skin
        if x in (0, 7):
            c = sk_d
        if y == 7:
            c = sk_d
        if fringe(x, y):
            return hair_px(x, y)
        # 眉
        brow = mix(hair_d, (40, 30, 24), 0.4) if lum(hair) > 150 else hair_d
        if y == 3 and x in (1, 2, 5, 6):
            if p['female'] and x in (1, 6):
                return c
            return brow
        # 目(白と瞳。瞳は内側)
        if y == 4:
            if x in (1, 6):
                return (236, 236, 236)
            if x in (2, 5):
                return p['eye']
            if p['glasses'] and x in (0, 3, 4, 7):
                return (60, 50, 40) if x in (3, 4) else c
        if p['glasses'] and y == 3 and x in (1, 2, 5, 6) and not fringe(x, y):
            return (70, 60, 48)
        if p['old'] and y == 5 and x in (1, 6):
            return sk_d
        # 鼻
        if y == 5 and x in (3, 4):
            return sk_d if x == 3 else sk_dd
        if p['blush'] and y == 5 and x in (1, 6):
            return mix(skin, (230, 120, 120), 0.35)
        if p['freckles'] and y == 5 and x in (2, 5):
            return sk_dd
        # 口
        if y == 6 and x in (3, 4):
            lip = mix(skin, (170, 70, 70), 0.45) if p['female'] else shade(skin, 0.62)
            return lip
        # ひげ
        b = p['beard']
        if b:
            if b == 'full' and (y >= 6 or (y == 5 and x in (0, 1, 2, 5, 6, 7))) and not (y == 6 and x in (3, 4)):
                return hair_px(x, y)
            if b == 'full' and y == 6 and x in (3, 4):
                return shade(hair, 0.6)
            if b == 'mustache' and y == 6 and x in (2, 3, 4, 5):
                return hair_d
            if b == 'goatee' and ((y == 7 and x in (3, 4)) or (y == 6 and x in (2, 5))):
                return hair_d
            if b == 'stubble' and y >= 6 and (x + y) % 2 == 0:
                return mix(skin, hair_d, 0.35)
        return noise(name, x, y, c, 3)

    def head(face_name, x, y, W, H):
        if face_name == 'front':
            return face(x, y)
        if face_name == 'top':
            if style == 'balding':
                return sk_d if 2 <= x <= 5 and 2 <= y <= 6 else hair_px(x, y)
            return hair_px(x, y)
        if face_name == 'bottom':
            return sk_dd
        if face_name == 'back':
            if style == 'balding':
                return hair_px(x, y) if y >= 2 else sk_d
            short_back = 6 if not long_hair else 8
            return hair_px(x, y) if y < short_back else sk_d
        # 横: 耳(短い髪の時だけ見える)
        long_side = long_hair or style in ('bob', 'hime')
        ear_x = 5 if face_name == 'right' else 2
        if not long_side and y in (4, 5) and x == ear_x:
            return sk_d
        if not long_side and y >= 5:
            return skin if y < 7 else sk_d
        if style == 'balding' and y < 3:
            return sk_d
        return hair_px(x, y)

    s.box(0, 0, 8, 8, 8, head)

    # 外側の層(帽子の層): 頭の布・頭巾・髪の膨らみ・束ねた髪
    trim = p['trim']
    cloth = p['coat'] if p['head'] in ('hood', 'scarf') else trim

    def hat(face_name, x, y, W, H):
        hd = p['head']
        if hd == 'turban':
            if face_name == 'front':
                return noise(name, x, y, cloth if (y + x) % 4 else shade(cloth, 0.85), 4) if y <= 2 else None
            if face_name == 'top':
                return noise(name, x, y, cloth, 4)
            if face_name in ('left', 'right', 'back'):
                return noise(name, x, y, cloth if (y + x) % 4 else shade(cloth, 0.85), 4) if y <= 3 else None
            return None
        if hd == 'keffiyeh':
            check = (236, 232, 222) if (x + y) % 3 else shade(trim, 0.9)
            band = (30, 30, 34)
            if face_name == 'front':
                return band if y == 0 else (check if y == 1 or x in (0, 7) else None)
            if face_name == 'top':
                return check
            if face_name in ('left', 'right', 'back'):
                return band if y == 0 else check
            return None
        if hd in ('scarf', 'hood'):
            c = noise(name, x, y, cloth if y % 3 else shade(cloth, 0.88), 4)
            if face_name == 'front':
                return c if (y <= 1 or x in (0, 7)) else None
            if face_name == 'bottom':
                return None
            return c
        if hd == 'bandana':
            if face_name in ('front', 'left', 'right', 'back') and y <= 1:
                return noise(name, x, y, trim if (x + y) % 3 else (240, 236, 226), 3)
            if face_name == 'top':
                return noise(name, x, y, trim, 3)
            return None
        # 髪の膨らみ(前髪の外側に少しだけ、後ろの束ね髪)
        if face_name == 'front' and style in ('spiky', 'messy') and y == 0 and x % 2 == 0:
            return hair_l
        if face_name == 'back' and style in ('ponytail', 'topknot') and x in (3, 4) and y <= 7:
            return hair_d if y % 2 else hair
        if face_name == 'top' and style in ('bun', 'topknot') and 2 <= x <= 5 and 4 <= y <= 7:
            return hair_d if (x + y) % 2 else hair
        if face_name == 'back' and style == 'bun' and 2 <= x <= 5 and 1 <= y <= 4:
            return hair_d if (x + y) % 2 else hair
        if face_name == 'back' and style in ('braids',) and x in (1, 6) and y >= 4:
            return hair_d if y % 2 else hair_l
        if face_name in ('left', 'right') and style == 'side_braid' and face_name == 'left' and x in (5, 6) and y >= 4:
            return hair_d if y % 2 else hair
        return None

    s.box(32, 0, 8, 8, 8, hat)


# ---- 胴・腕・脚

def body_layers(s, p):
    name = p['name']
    coat, leg, trim, skin = p['coat'], p['leg'], p['trim'], p['skin']
    coat_d, coat_l = shade(coat, 0.8), mix(coat, (255, 255, 255), 0.12)
    o = p['outfit']
    female = p['female']
    shirt = (236, 230, 214)

    def torso(face, x, y, W, H):
        c = coat
        if face == 'top':
            return skin if 2 <= x <= 5 and y in (1, 2) else coat_d
        if face == 'bottom':
            return coat_d
        if face in ('left', 'right'):
            return noise(name, x, y, coat_d if x in (0, W - 1) else coat, 3)
        if face == 'back':
            if y == 9 and o not in ('priest', 'kimono', 'elder', 'scholar'):
                return shade(trim, 0.7)
            return noise(name, x, y, coat if y % 4 else coat_d, 3)
        # 前
        if o == 'suit':
            if y <= 9 and x in (3, 4):
                return trim if (x == 3 and y >= 1) or (x == 4 and 1 <= y <= 8) else shirt
            if y <= 4 and x in (2, 5):
                return shirt if y <= 2 else coat_l
            if y in (5, 8) and x == 2:
                return (210, 200, 160)
        if o == 'guild':
            if y <= 2 and x in (3, 4):
                return shirt
            if x in (2, 5) and y <= 6:
                return trim
            if y == 3 and x == 6:
                return (250, 220, 120)
        if o == 'kimono':
            # 左前に重ねた襟(右の身頃が上)、帯
            if y + 1 == x and x <= 6:
                return trim
            if y + 2 == x and x <= 7:
                return (240, 236, 226)
            if y in (7, 8):
                return trim if y == 7 else shade(trim, 0.8)
        if o in ('priest', 'elder', 'scholar'):
            if x in (3, 4):
                return trim if o != 'scholar' else coat_l
            if y == 0 and x in (2, 5):
                return trim
        if o == 'armor':
            steel, steel_d = (176, 180, 190), (120, 124, 136)
            if y <= 7:
                c = steel if (x + y) % 5 else steel_d
                if x in (0, 7) or y in (0, 7):
                    c = steel_d
                if x in (3, 4) and y in (2, 3):
                    c = trim
                return c
        if o == 'smith':
            if y <= 1 and x in (3, 4):
                return skin
        if o in ('tunic', 'ranger', 'fisher', 'apron', 'smith', 'guild', 'hood'):
            if y == 0 and x in (2, 3, 4, 5):
                return skin if x in (3, 4) else coat_d
        if y == 9 and o not in ('priest', 'kimono', 'elder', 'scholar', 'armor'):
            return shade(trim, 0.7) if x not in (3, 4) else (200, 170, 90)
        return noise(name, x, y, c if (x * 7 + y * 3) % 11 else coat_d, 3)

    s.box(16, 16, 8, 12, 4, torso)

    # 上着の層: 前掛け・毛皮の襟・外套の縁・吊り紐
    def jacket(face, x, y, W, H):
        if o == 'apron' and face == 'front':
            apron = (238, 232, 218) if rnd(name, 'apron') % 2 else mix(trim, (240, 230, 210), 0.55)
            if y >= 3 and 1 <= x <= 6:
                return noise(name, x, y, apron if y % 4 else shade(apron, 0.9), 3)
            if y < 3 and x in (1, 6):
                return shade(apron, 0.85)
            return None
        if o == 'smith' and face == 'front':
            leather, leather_d = (110, 72, 40), (80, 50, 28)
            if y >= 2 and 1 <= x <= 6:
                c = leather if (x + y) % 4 else leather_d
                if y in (5, 6) and x in (2, 5):
                    c = (60, 40, 24)
                return noise(name, x, y, c, 4)
            if y < 2 and x in (1, 6):
                return leather_d
            return None
        if o == 'ranger' and face == 'front' and x in (1, 6) and y <= 8:
            return (110, 80, 50)
        if o == 'fisher' and face == 'front':
            if (x in (1, 6) and y <= 9) or (y == 0 and x in (0, 7)):
                return (90, 120, 140)
            return None
        if p['region'] == 'north' and face in ('front', 'back', 'left', 'right') and y <= 1:
            fur = (226, 216, 196) if (x + y) % 2 else (196, 182, 160)
            return fur
        if o == 'hood' and face in ('left', 'right', 'back'):
            return noise(name, x, y, shade(coat, 0.9), 4)
        if o in ('priest', 'elder') and face == 'front' and y >= 9 and x in (0, 1, 6, 7):
            return trim
        return None

    s.box(16, 32, 8, 12, 4, jacket)

    slim = female
    aw = 3 if slim else 4
    rolled = o == 'smith'
    sleeve_c = coat if o != 'armor' else (150, 154, 164)

    def arm(face, x, y, W, H):
        hand = skin if face != 'bottom' else shade(skin, 0.85)
        if face == 'top':
            return shade(sleeve_c, 0.85)
        if face == 'bottom':
            return hand
        if y >= 10:
            return noise(name, x, y, skin if y == 10 else shade(skin, 0.9), 2)
        if rolled and y >= 4:
            return noise(name, x, y, skin, 3)
        if rolled and y == 3:
            return shade(sleeve_c, 0.75)
        if y == 9 and o in ('guild', 'suit', 'priest', 'elder', 'kimono'):
            return trim
        return noise(name, x, y, sleeve_c if (x + y) % 6 else shade(sleeve_c, 0.88), 3)

    s.box(40, 16, aw, 12, 4, arm)
    s.box(32, 48, aw, 12, 4, arm)

    long_robe = o in ('priest', 'elder', 'scholar') or (o == 'kimono' and female) or (female and o in ('apron',) and rnd(name, 'skirt') % 2 == 0)
    skirt_c = coat if o != 'apron' else leg
    boot = (64, 44, 30) if p['region'] != 'east' else (110, 96, 80)

    def legf(face, x, y, W, H):
        if face == 'top':
            return shade(leg, 0.8)
        if face == 'bottom':
            return shade(boot, 0.8)
        if long_robe:
            if y >= 11:
                return boot
            c = skirt_c
            if o in ('priest', 'elder') and y == 10:
                return trim
            return noise(name, x, y, c if (x + y) % 5 else shade(c, 0.88), 3)
        if y >= 10:
            return noise(name, x, y, boot if y == 11 or face != 'front' else shade(boot, 1.2), 3)
        if o == 'kimono' and not female and y <= 7:
            return noise(name, x, y, shade(leg, 0.95) if x % 2 else leg, 4)
        return noise(name, x, y, leg if (x + y) % 6 else shade(leg, 0.88), 3)

    s.box(0, 16, 4, 12, 4, legf)
    s.box(16, 48, 4, 12, 4, legf)


def make(name, title, role, colors):
    p = profile(name, title, role, colors)
    s = Skin()
    head_layer(s, p)
    body_layers(s, p)
    return s.base, p


# ---- 形(GeckoLib。マインクラフトのプレイヤーと同じ寸法・同じ展開。骨の名前は前と同じ)

def geo(slim):
    aw = 3 if slim else 4

    def cubes(origin, size, uv, over_uv, inflate):
        return [{'origin': origin, 'size': size, 'uv': uv}, {'origin': origin, 'size': size, 'uv': over_uv, 'inflate': inflate}]

    bones = [
        {'name': 'root', 'pivot': [0, 0, 0]},
        {'name': 'hurt', 'parent': 'root', 'pivot': [0, 10, 0]},
        {'name': 'body', 'parent': 'hurt', 'pivot': [0, 12, 0], 'cubes': cubes([-4, 12, -2], [8, 12, 4], [16, 16], [16, 32], 0.25)},
        {'name': 'head', 'parent': 'body', 'pivot': [0, 24, 0], 'cubes': cubes([-4, 24, -4], [8, 8, 8], [0, 0], [32, 0], 0.5)},
        {'name': 'arm_r', 'parent': 'body', 'pivot': [-5, 22, 0], 'cubes': cubes([-4 - aw, 12, -2], [aw, 12, 4], [40, 16], [40, 32], 0.25)},
        {'name': 'arm_l', 'parent': 'body', 'pivot': [5, 22, 0], 'cubes': cubes([4, 12, -2], [aw, 12, 4], [32, 48], [48, 48], 0.25)},
        {'name': 'leg_r', 'parent': 'hurt', 'pivot': [-1.9, 12, 0], 'cubes': cubes([-3.9, 0, -2], [4, 12, 4], [0, 16], [0, 32], 0.25)},
        {'name': 'leg_l', 'parent': 'hurt', 'pivot': [1.9, 12, 0], 'cubes': cubes([-0.1, 0, -2], [4, 12, 4], [16, 48], [0, 48], 0.25)},
    ]
    return {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.unknown', 'texture_width': 64, 'texture_height': 64,
                        'visible_bounds_width': 2, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': bones}]}


def front_preview(img, slim):
    """前から見た平らな絵(確かめ用): 頭・胴・腕・脚の前の面と外側の層。"""
    out = Image.new('RGBA', (16, 32), (0, 0, 0, 0))
    aw = 3 if slim else 4

    def put(src_box, dst):
        out.alpha_composite(img.crop(src_box), dst)
    put((8, 8, 16, 16), (4, 0)); put((40, 8, 48, 16), (4, 0))
    put((20, 20, 28, 32), (4, 8)); put((20, 36, 28, 48), (4, 8))
    put((44, 20, 44 + aw, 32), (4 - aw, 8)); put((44, 36, 44 + aw, 48), (4 - aw, 8))
    put((36, 52, 36 + aw, 64), (12, 8)); put((52, 52, 52 + aw, 64), (12, 8))
    put((4, 20, 8, 32), (4, 20)); put((4, 36, 8, 48), (4, 20))
    put((20, 52, 24, 64), (8, 20)); put((4, 52, 8, 64), (8, 20))
    return out


def main():
    import gen_mobs
    lang = json.load(open(os.path.join(ASSETS, 'lang/ja_jp.json'), encoding='utf-8'))
    tex_dir = os.path.join(ASSETS, 'textures/entity/npc')
    os.makedirs(tex_dir, exist_ok=True)
    slim_list = []
    previews = []
    force = '--force' in sys.argv
    for name, colors in gen_mobs.NPC_SKINS.items():
        path = os.path.join(RPG, 'npcs', name + '.json')
        role = json.load(open(path, encoding='utf-8')).get('role', '') if os.path.exists(path) else ''
        title = lang.get('npc.mmmo.' + name, '')
        img, p = make(name, title, role, colors)
        # 今の絵が有る NPC は書き直さない(--force で作り直す)。服は役目と肩書きから決めるので、後から役目や名前を変えた 12 人は、
        # 走らせると入っている絵と服が変わる(前掛けが消えるなど)。入っている絵が正(2026-12-09: 生成元のずれ)
        out = os.path.join(tex_dir, name + '.png')
        if force or not os.path.exists(out):
            img.save(out)
        else:
            img = Image.open(out).convert('RGBA')   # 確かめの絵は入っている物で
        if p['female']:
            slim_list.append(name)
        previews.append((name, front_preview(img, p['female'])))
    for slim, fname in ((False, 'npc.geo.json'), (True, 'npc_slim.geo.json')):
        with open(os.path.join(ASSETS, 'geo/entity', fname), 'w', encoding='utf-8') as f:
            json.dump(geo(slim), f, indent=1)
            f.write('\n')
    with open(os.path.join(ASSETS, 'npc_slim.json'), 'w', encoding='utf-8') as f:
        json.dump(sorted(slim_list), f, indent=1)
        f.write('\n')
    # 確かめ用: 前から見た絵を並べる(×6)
    cols = 24
    rows = (len(previews) + cols - 1) // cols
    sheet = Image.new('RGBA', (cols * 18 * 6, rows * 34 * 6), (70, 72, 78, 255))
    for i, (name, im) in enumerate(previews):
        sheet.alpha_composite(im.resize((16 * 6, 32 * 6), Image.NEAREST), ((i % cols) * 18 * 6 + 6, (i // cols) * 34 * 6 + 6))
    os.makedirs(PREVIEW, exist_ok=True)
    sheet.convert('RGB').save(os.path.join(PREVIEW, 'npc_skins.png'))
    print('npc skins', len(previews), 'slim', len(slim_list), 'tools/preview/npc_skins.png')


if __name__ == '__main__':
    main()
