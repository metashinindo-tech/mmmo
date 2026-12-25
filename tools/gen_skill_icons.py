"""スキルの印(16×16。textures/gui/skill/<スキル>.png)を描く。python3 tools/gen_skill_icons.py(gen_items.py からも呼ぶ)
(依頼者の指示 2026-11-26「それぞれのスキルアイコンを内容にあったシンプルで AI ぽくないものに変えて、詳しく調べてからして」。
 1 回目(陰影と縁取りのある物の絵)は「AI すぎる」→ 単色の記号にした。2 回目「色とかは元々のやつがかなり良かったので戻して図だけ変えて」)

地と色は元の札のまま(gen_items.py の skill_icon と同じ: 角の丸い札・クラスの色の縦の濃淡・明るい図。火・氷・雷・回復の図だけ色付き)。
図柄だけを tools/skill_glyphs.txt(1 枚ずつ手で点を打った 13×13 までの格子)から描く。線や円を計算で引かない。

調べた事(2026-11-26):
- 小さな印は、形(輪郭)だけで見分けられる太い形にし、細かな模様は入れない。色で種類が分かるようにする
  (Tamblyn「Talking about icons」、Guild Wars 2 の Skill icon の色分け)。
- 「AI っぽい」と見られる物は、意味の無い飾り・同じ図柄の使い回し・中身の分からない派手な光(Venngage「AI slop in design」)。
"""
import os

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo', 'textures', 'gui', 'skill')
PREVIEW = os.path.join(HERE, 'preview')
GLYPHS = os.path.join(HERE, 'skill_glyphs.txt')

# 図の色の種類(skill_glyphs.txt の 2 つ目)。元の札の図と同じく、火・氷・雷・回復だけ色付き、ほかは明るい生成り
GLYPH = {'fire': (255, 170, 70), 'ice': (190, 235, 255), 'bolt': (255, 230, 90), 'heal': (140, 240, 140)}
LIGHT = (250, 240, 220)
KINDS = ('phys', 'blood', 'fire', 'ice', 'bolt', 'poison', 'wind', 'earth', 'holy', 'heal', 'shadow', 'arcane', 'summon', 'necro', 'song', 'time', 'gold')
# 札の縁(gen_items.py の O)と、gen_items.py の SKILLS に無い物の札の色
EDGE = (38, 34, 48)
EXTRA_BASE = {'lancer_ultimate': (176, 132, 40), 'sage_light': (90, 140, 160), 'beast_form': (150, 92, 44)}


def load(path=GLYPHS):
    """skill_glyphs.txt → {名前: (図の色の種類, 行の並び)}。"""
    out, name, col, rows = {}, None, None, []
    with open(path, encoding='utf-8') as f:
        for ln in f:
            ln = ln.rstrip('\n')
            if not ln or ln.startswith(';'):
                continue
            if ln[0] in '.#':
                rows.append(ln)
                continue
            if name:
                out[name] = (col, rows)
            name, col = ln.split()[:2]
            rows = []
    if name:
        out[name] = (col, rows)
    for n, (c, r) in out.items():
        assert c in KINDS, n + ': 色の種類が無い ' + c
        assert 0 < len(r) <= 13 and all(len(x) == len(r[0]) <= 13 for x in r), n + ': 13×13 までの四角にする'
    return out


def plate(base):
    """元の札(gen_items.py の skill_icon の地と同じ)。"""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, 15, 15), radius=3, fill=EDGE + (255,))
    for y in range(1, 15):
        k = 1.25 - y / 20
        d.line((1, y, 14, y), fill=tuple(min(255, int(c * k)) for c in base) + (255,))
    d.rounded_rectangle((0, 0, 15, 15), radius=3, outline=EDGE + (255,))
    return im


def render(kind, rows, base):
    im = plate(base)
    c = GLYPH.get(kind, LIGHT) + (255,)
    h, w = len(rows), len(rows[0])
    oy, ox = (16 - h) // 2, (16 - w) // 2
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch == '#':
                im.putpixel((ox + x, oy + y), c)
    return im


def bases():
    """札の色(gen_items.py の SKILLS)。"""
    import gen_items
    out = {n: b for n, (_, b) in gen_items.SKILLS.items()}
    out.update(EXTRA_BASE)
    return out


def main():
    glyphs = load()
    base = bases()
    os.makedirs(PREVIEW, exist_ok=True)
    k, cols = 8, 12
    names = list(glyphs)
    rows = (len(names) + cols - 1) // cols
    sheet = Image.new('RGB', (cols * (16 * k + 8), rows * (16 * k + 20)), (40, 40, 46))
    d = ImageDraw.Draw(sheet)
    for i, n in enumerate(names):
        im = render(*glyphs[n], base[n])
        im.save(os.path.join(OUT, n + '.png'))
        x, y = (i % cols) * (16 * k + 8), (i // cols) * (16 * k + 20)
        big = im.resize((16 * k, 16 * k), Image.NEAREST)
        sheet.paste(big, (x, y), big)
        d.text((x + 2, y + 16 * k + 3), n[:18], fill=(230, 230, 230))
    sheet.save(os.path.join(PREVIEW, 'skill_icons.png'))
    print('skill icons', len(names))

    import gen_human_skills
    gen_human_skills.main()   # 人が描いた絵(CC0)を元にした 168 個で上書きする(依頼者の承認 2026-12-24)


if __name__ == '__main__':
    main()
