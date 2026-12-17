"""PNG を中身を変えずに圧縮し直す(oxipng。依頼者の指示 2026-11-27「ファイルの容量」)。

色の形(RGBA など)・色数・ビットの深さは変えない(パレットや白黒に直すと、PIL で読む道具や他の MOD が困る事がある)。
変えるのは行ごとの絞り方と圧縮だけ。画素は 1 つも変わらない。小さくならない時は元のまま。
引数なしで走らせると src/main/resources の PNG を全部。絵を作り直した後に走らせる。
pyoxipng が無い時は何もしない(`pip install --break-system-packages pyoxipng`)。
"""
import glob
import os
import sys


def slim_bytes(data):
    import oxipng
    out = oxipng.optimize_from_memory(data, level=4, strip=oxipng.StripChunks.safe(), color_type_reduction=False,
                                      palette_reduction=False, grayscale_reduction=False, bit_depth_reduction=False)
    return out if len(out) < len(data) else data


def slim_file(path):
    with open(path, 'rb') as f:
        data = f.read()
    out = slim_bytes(data)
    if out is not data:
        with open(path, 'wb') as f:
            f.write(out)
    return len(data), len(out)


if __name__ == '__main__':
    try:
        import oxipng  # noqa: F401
    except ImportError:
        print('slim_png: pyoxipng が無いので飛ばした')
        sys.exit(0)
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources')
    files = sys.argv[1:] or glob.glob(os.path.join(root, '**/*.png'), recursive=True)
    a = b = 0
    for p in files:
        x, y = slim_file(p)
        a += x
        b += y
    print('png %d files: %d -> %d bytes' % (len(files), a, b))
