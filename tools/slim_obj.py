"""OBJ の点・UV・法線の重なりを 1 つにまとめる(形は変わらない。依頼者の指示 2026-11-27「ファイルの容量」)。

同じ文字列の `v` / `vt` / `vn` の行を 1 行にし、面の番号を付け替える。行は初めて使われた順。
gen_gear3d.write_obj が書く時に通す。引数なしで走らせると assets/mmmo/models の OBJ を全部書き直す。
"""
import glob
import os
import sys

KINDS = ('v', 'vt', 'vn')


def dedupe(text):
    """OBJ の文 → まとめた文。"""
    lines = text.split('\n')
    pools = {k: [l for l in lines if l.startswith(k + ' ')] for k in KINDS}
    index = {k: {} for k in KINDS}
    head, body = [], []
    seen_face = False
    for l in lines:
        tag = l.split(' ', 1)[0]
        if tag in KINDS:
            continue
        if tag == 'f':
            seen_face = True
            parts = []
            for c in l.split()[1:]:
                refs = c.split('/')
                out = []
                for k, r in zip(KINDS, refs):
                    if r == '':
                        out.append('')
                        continue
                    line = pools[k][int(r) - 1]
                    out.append(str(index[k].setdefault(line, len(index[k]) + 1)))
                parts.append('/'.join(out))
            body.append('f ' + ' '.join(parts))
        elif seen_face:
            body.append(l)
        else:
            head.append(l)
    verts = [l for k in KINDS for l in index[k]]
    return '\n'.join(head + verts + body)


def slim_file(path):
    with open(path) as f:
        s = f.read()
    n = dedupe(s)
    if n != s:
        with open(path, 'w') as f:
            f.write(n)
    return len(s), len(n)


if __name__ == '__main__':
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/models')
    files = sys.argv[1:] or glob.glob(os.path.join(root, '**/*.obj'), recursive=True)
    a = b = 0
    for p in files:
        x, y = slim_file(p)
        a += x
        b += y
    print('obj %d files: %d -> %d bytes' % (len(files), a, b))
