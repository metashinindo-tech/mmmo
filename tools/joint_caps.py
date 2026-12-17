"""関節の継ぎ目隠し: 肘・膝・かかとの骨の要の点に、手足の太さほどの小さな箱を置く(箱の手足は曲げると角が開いて隙間が見えるため)。
骨は増やさない(動きの重さは変わらない)。箱の面の絵は、同じ骨の本体の箱の面の端(関節側)を借りる。
gen_geo.py / gen_hound.py が .geo.json を書いた後に apply(path) を呼ぶ。何度呼んでも同じ結果になる(印の付いた箱は作り直す)。
"""
import json, sys

JOINTS = ('right_forearm', 'left_forearm', 'right_shin', 'left_shin', 'shin_fl', 'shin_fr', 'shin_hl', 'shin_hr', 'hock_hl', 'hock_hr',
          'forearm_fl', 'forearm_fr', 'pastern_fl', 'pastern_fr', 'arm_fl', 'arm_fr', 'forearm_l', 'forearm_r', 'shin_l', 'shin_r', 'foot_l', 'foot_r')
CAP_INFLATE = 0.013  # 継ぎ目隠しの箱の印(この値の膨らみを持つ箱は作り直す)


def _main_cube(bone):
    """手足の本体の箱(回転の無い箱のうち、一番体積の大きいもの)。"""
    best = None
    for c in bone.get('cubes', []):
        if c.get('inflate') == CAP_INFLATE or c.get('rotation'): continue
        v = c['size'][0] * c['size'][1] * c['size'][2]
        if best is None or v > best[0]: best = (v, c)
    return best[1] if best else None


def apply(path):
    data = json.load(open(path))
    g = data['minecraft:geometry'][0]
    added = 0
    for b in g['bones']:  # 前に足した継ぎ目隠しは全部外してから足し直す
        if 'cubes' in b: b['cubes'] = [c for c in b['cubes'] if c.get('inflate') != CAP_INFLATE]
    for b in g['bones']:
        if b['name'] not in JOINTS: continue
        ref = _main_cube(b)
        if ref is None: continue
        px, py, pz = b['pivot']
        # 既に関節をまたぐ太い箱(膝当て・肘当て)があれば足さない
        if any(c['origin'][1] < py - 0.3 and c['origin'][1] + c['size'][1] > py + 0.3 and c['size'][0] >= ref['size'][0] * 0.9
               and c['size'][2] >= ref['size'][2] * 0.9 and not c.get('rotation') for c in b['cubes']):
            continue
        w, d = ref['size'][0] * 0.94, ref['size'][2] * 0.94
        h = min(w, d) * 0.9
        cx = ref['origin'][0] + ref['size'][0] / 2
        cz = ref['origin'][2] + ref['size'][2] / 2
        cube = {'origin': [round(cx - w / 2, 3), round(py - h / 2, 3), round(cz - d / 2, 3)], 'size': [round(w, 3), round(h, 3), round(d, 3)], 'inflate': CAP_INFLATE, 'uv': {}}
        dims = {'north': (w, h, 0, 1), 'south': (w, h, 0, 1), 'west': (d, h, 2, 1), 'east': (d, h, 2, 1), 'up': (w, d, 0, 2), 'down': (w, d, 0, 2)}
        for face, (fw, fh, ia, ib) in dims.items():
            u = ref['uv'].get(face)
            if not u: continue
            (ux, uy), (uw, uh) = u['uv'], u['uv_size']
            sw = uw * fw / max(1e-3, ref['size'][ia])
            sh = uh * fh / max(1e-3, ref['size'][ib])
            cube['uv'][face] = {'uv': [ux, uy], 'uv_size': [round(sw, 3), round(sh, 3)]}
        b['cubes'].append(cube)
        added += 1
    json.dump(data, open(path, 'w'), separators=(',', ':'))
    return added


if __name__ == '__main__':
    for p in sys.argv[1:]:
        print(p, apply(p), 'caps')
