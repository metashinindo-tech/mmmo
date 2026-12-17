"""16×16 のドット絵(アイテム・ブロックの絵)を文字の図から作る道具。
各行の文字が1画素。'.' は透明、それ以外はパレットの色。
例: python3 tools/pixel_icon.py → 下の EXAMPLE を out.png に書き出す。MOD では import して save() を使う。
"""
from PIL import Image


def save(path, rows, palette):
    """rows: 16 行の文字列、palette: 文字 → (r, g, b)。"""
    im = Image.new('RGBA', (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != '.': im.putpixel((x, y), palette[c] + (255,))
    im.save(path)


EXAMPLE = ["................", "......oooo......", ".....oyyyyo.....", "....oyywwyyo....", "....oyywwyyo....", "....oyyyyyyo....",
           ".....oyyyyo.....", "......oyyo......", ".......oo.......", "................", "................", "................",
           "................", "................", "................", "................"]

if __name__ == '__main__':
    save('out.png', EXAMPLE, {'o': (90, 60, 10), 'y': (240, 200, 60), 'w': (255, 250, 220)})
    print('out.png')
