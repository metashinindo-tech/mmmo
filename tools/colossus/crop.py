"""格子の一部を切り出して大きく描く: crop.py grid out view a y0 y1 [u0 u1 v0 v1](地面からの高さと u, v)。"""
import sys, os, re
import numpy as np
from render import load, render
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), os.environ.get('SHAPE_JAVA', '../../src/main/java/com/mmmo/world/BonesShape.java'))).read()
names = re.findall(r'"([a-z_]+)"', re.search(r'M_NAMES = \{(.*?)\};', src, re.S).group(1))
BELOW = int(os.environ.get('BELOW', 8))
g = load(sys.argv[1])
ny, sz, sx = g.shape
NX, NZ = (sx - 1) // 2, (sz - 1) // 2
y0, y1 = int(sys.argv[5]), int(sys.argv[6])
u0, u1, v0, v1 = (map(int, sys.argv[7:11]) if len(sys.argv) > 10 else (-NX, NX, -NZ, NZ))
sub = g[y0 + BELOW - 1:y1 + BELOW, v0 + NZ:v1 + NZ + 1, u0 + NX:u1 + NX + 1].copy()
render(sub, names, sys.argv[2], sys.argv[3], int(sys.argv[4]), ground=1)
