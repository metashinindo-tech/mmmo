"""歩いて行けるか(扉は開いている扱い)。python3 check.py grid.bin"""
import struct, sys, re
import numpy as np
from collections import deque
from render import load
import os
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), os.environ.get('SHAPE_JAVA', '../../src/main/java/com/mmmo/world/ColossusShape.java'))).read()
names = re.findall(r'"([a-z_]+)"', re.search(r'M_NAMES = \{(.*?)\};', src, re.S).group(1))
g = load(sys.argv[1]); mat = g & 0xFF
ny, sz, sx = mat.shape
NX, NZ, BELOW = (sx - 1) // 2, (sz - 1) // 2, int(os.environ.get('BELOW', 8))
soft = {names.index(n) for n in ('air', 'chain', 'lantern', 'soul_lantern', 'dead_bush', 'snow') if n in names}
passable = np.isin(mat, list(soft))
passable[:BELOW] = False          # 地面の下
solid = ~passable
solid[:BELOW] = True
def stand(i, j, k):
    return 0 <= i < sx and 0 <= k < sz and 1 <= j < ny - 2 and solid[j - 1, k, i] and passable[j, k, i] and passable[j + 1, k, i]
def W(u, y, v): return (u + NX, y + BELOW, v + NZ)
start = W(*map(int, os.environ.get('START', '0,1,0').split(',')))
goals = {g.split(':')[0]: W(*map(int, g.split(':')[1].split(','))) for g in os.environ['GOALS'].split(';')} if 'GOALS' in os.environ else {'arena': W(21, 118, 9), 'reward': W(21, 118, -1), 'pelvis': W(11, 61, 4), 'chest': W(15, 80, 5), 'head': W(19, 101, 8)}
seen = {start: None}
q = deque([start])
D4 = [(1, 0), (-1, 0), (0, 1), (0, -1)]
while q:
    i, j, k = q.popleft()
    nbr = []
    for di, dk in D4 + [(1, 1), (1, -1), (-1, 1), (-1, -1)]:
        ni, nk = i + di, k + dk
        if di and dk and not (passable[j, k, ni] if 0 <= ni < sx else False) and not (passable[j, nk, i] if 0 <= nk < sz else False):
            continue
        for nj in (j + 1, j, j - 1, j - 2, j - 3):
            if nj == j + 1 and not passable[j + 2, k, i]: continue
            if stand(ni, nj, nk):
                nbr.append((ni, nj, nk)); break
            if nj <= j and not (0 <= ni < sx and 0 <= nk < sz and passable[nj, nk, ni]): break
    for di, dk in D4:   # 跳ぶ(隙間 1〜2)
        for L in (2, 3):
            ok = all(0 <= i + di * t < sx and 0 <= k + dk * t < sz and passable[j, k + dk * t, i + di * t] and passable[j + 1, k + dk * t, i + di * t] and passable[j + 2, k + dk * t, i + di * t] for t in range(1, L))
            if not ok: break
            ni, nk = i + di * L, k + dk * L
            for nj in (j, j - 1):
                if stand(ni, nj, nk): nbr.append((ni, nj, nk)); break
    for n in nbr:
        if n not in seen:
            seen[n] = (i, j, k); q.append(n)
print('reachable', len(seen))
for name, gpos in goals.items():
    if gpos is None: continue
    best = min(seen, key=lambda p: (p[0] - gpos[0]) ** 2 + (p[2] - gpos[2]) ** 2 + 4 * (p[1] - gpos[1]) ** 2)
    print(name, 'reached' if gpos in seen else 'NOT', 'nearest', (best[0] - NX, best[1] - BELOW, best[2] - NZ))
maxy = max(seen, key=lambda p: p[1])
print('highest', (maxy[0] - NX, maxy[1] - BELOW, maxy[2] - NZ))
