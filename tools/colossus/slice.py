import sys,re
from render import load
import os
src=open(os.path.join(os.path.dirname(os.path.abspath(__file__)), os.environ.get('SHAPE_JAVA', '../../src/main/java/com/mmmo/world/ColossusShape.java'))).read()
names=re.findall(r'"([a-z_]+)"', re.search(r'M_NAMES = \{(.*?)\};', src, re.S).group(1))
g=load(os.environ.get('GRID','/tmp/colossus_grid.bin'))&0xFF
B=int(os.environ.get('BELOW',8)); NZ=(g.shape[1]-1)//2; NX=(g.shape[2]-1)//2
ch={'air':'.','sandstone_stairs':'S','smooth_sandstone_stairs':'Z','cut_sandstone':'c','chiseled_sandstone':'h','oxidized_copper_grate':'G','lantern':'L','chain':'|'}
u0,u1,v0,v1=map(int,sys.argv[1:5]); ys=[int(x) for x in sys.argv[5].split(',')]
for y in ys:
    print('y',y,'u',u0,'..',u1)
    for v in range(v0,v1+1):
        print(''.join(ch.get(names[g[y+B,v+NZ,u+NX]],'#') for u in range(u0,u1+1)), v)
