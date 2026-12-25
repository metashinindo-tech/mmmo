"""人の素材に無い品(鍵以外の 20 個)。malcolmriley/unused-textures の絵の形と明暗を残し、明るさの順に色を移して作る。"""
import os
from PIL import Image
U=os.path.join(os.path.dirname(os.path.abspath(__file__)),'item_src','unused_textures','')
h=lambda s:tuple(int(s[i:i+2],16) for i in(0,2,4))
def path(n): return U+n+'.png'
def src(n): return Image.open(path(n)).convert('RGBA').crop((0,0,16,16))
lum=lambda c:.3*c[0]+.59*c[1]+.11*c[2]
def px(a): return {(x,y):a.getpixel((x,y)) for y in range(16) for x in range(16) if a.getpixel((x,y))[3]>40}
def tone(g,ramp,where=lambda x,y,c:True,lo=None,hi=None,gam=1):
    R=[h(c) for c in ramp.split()]; S={p:c for p,c in g.items() if where(*p,c)}
    if not S: return g
    L=[lum(c) for c in S.values()]; a=min(L) if lo is None else lo; b=max(L) if hi is None else hi; o=dict(g)
    for p,c in S.items():
        t=min(1,max(0,(lum(c)-a)/max(1,b-a)))**gam*(len(R)-1); i=min(int(t),len(R)-2); f=t-i; o[p]=tuple(int(R[i][k]*(1-f)+R[i+1][k]*f) for k in range(3))+(c[3],)
    return o
def mv(g,dx=0,dy=0): return {(x+dx,y+dy):c for (x,y),c in g.items() if 0<=x+dx<16 and 0<=y+dy<16}
rot=lambda g:{(15-x,15-y):c for (x,y),c in g.items()}
fx=lambda g:{(15-x,y):c for (x,y),c in g.items()}
fy=lambda g:{(x,15-y):c for (x,y),c in g.items()}
tr=lambda g:{(y,x):c for (x,y),c in g.items()}
def dot(g,col,*ps):
    o=dict(g)
    for p in ps: o[p]=h(col)+(255,)
    return o
cut=lambda g,f:{p:c for p,c in g.items() if f(*p)}
def im(g):
    a=Image.new('RGBA',(16,16)); [a.putpixel(p,c) for p,c in g.items()]; return a
green=lambda x,y,c:c[1]>c[0]
BONE='7a6f52 a89c78 cfc5a0 e6dfc2 f6f2e0'
def make():
    P=lambda n:px(src(n)); O={}
    g=tone(P('food_slice_eggplant'),BONE); O['wolf_fang']=tone(g,'6e4a38 96705a b8947a',lambda x,y,c:x+(15-y)<6)
    O['goblin_tooth']=tone(P('gem_ruby_nugget'),'5e4c26 8a7440 b09a5c d2c084 e8dcaa')
    O['frost_fang']=rot(tone(cut(P('food_pepper'),lambda x,y:not(x>=9 and y<=5 and x-y>5)),'2f5876 5688a8 86b6cc b8dbe4 ecfafa'))
    g=rot(tone(P('food_slice_eggplant'),'6c6448 a09670 c8be98 e4dcbc f4eed8')); g=tone(g,'3e2a48 624a6c 8a6c90',lambda x,y,c:x>11 and y<6); O['hydra_fang']=tone(g,'3c5a1e 6a9430 a4c850',lambda x,y,c:x+(15-y)<8)
    O['worm_fang']=tone(tone(P('material_chunks_bone'),'6e7470 a0a59a cccdbd e8e8da'),'3c4a56 5e7280 8498a4',lambda x,y,c:y<5)
    O['mimic_tooth']=mv(tone(P('nugget_aurichalcum_fancy'),'4e3410 8c6420 c4983a e8c868 fff0b4'),0,0)
    O['quartz_tusk']=tone(P('material_silicon_boule'),'5c4a50 8c7478 baa2a2 dcc8c4 f8ece6')
    g=P('food_pepper'); g=tone(g,'0c1018 1c2434 34425c 566a88 90a6c0',lambda x,y,c:not green(x,y,c)); O['beetle_horn']=rot(g)
    g=cut(P('tool_pick_bone'),lambda x,y:not(y-1>=0 and x<10 and y>2+(1 if x<8 else 0)) ); O['ibex_horn']=tone(g,'34607c 5e93ae 94c0d0 c8e6ea f0fcfa')
    O['unicorn_horn']=tone(P('tool_smudgestick_brown'),'0e0a14 241c30 40344e 64547a 9a8ab0')
    g=P('food_slice_cantaloupe'); g=tone(g,'2e1e14 543824 7a5638 a07a54 b89870'); O['bison_crystal']=tone(g,'2a5478 4c88b0 84bcd8 c0e6f0 f2fdff',lambda x,y,c:y<6)
    g=mv(fy(tone(P('material_blob_goldsap_2'),'4a2a0c 8a5414 c48424 e8b448 ffe08c')),0,-2); g=tone(g,'1e1610 3a2a18 5a4020',lambda x,y,c:y in(5,6)); b=max(y for x,y in g); xs=[x for x,y in g if y==b]; c=sum(xs)//len(xs); O['bee_stinger']=dot(g,'2a2420',(c,b+1),(c,b+2),(c,b+3),(c,b))
    g=tone(P('plant_betonyleaves'),'3e2a1c 6e4e34 a07a54 d0b48c f0e4c8'); O['griffon_feather']=tone(g,'2e1e16 4e3424 74503a 9c7656',lambda x,y,c:x-y>7 or (x-y) in(0,1))
    g=cut(P('plant_sage'),lambda x,y:True); g=tone(g,'7e94a6 a8bccc d0dee6 f6fbfd'); O['harpy_quill']=g
    g=cut(P('plant_glasstree_leaf'),lambda x,y:x>=6 and y<=11); g=tone(g,'4e3408 8a6212 be9024 e4c04c fbeaa0'); g=mv(g,-1,1); O['golden_feather']=dot(dot(g,'c8a04a',(5,12),(4,13)),'8a6212',(3,14),(5,13),(4,14))
    O['fire_plume']=tone(P('plant_flax_stalks'),'4a100a 942414 d24c1a f08c2c ffd870')
    a=P('alchemy_arrow_heavy'); l=tone(P('plant_betonyleaves'),'7c7468 a8a294 d0ccbe f0eee4'); l=tone(l,'5a1c18 8c342a b45444',lambda x,y,c:x-y in(3,4,5)); s=cut(a,lambda x,y:4<=x<=8 and y>6); s=mv(s,-3,3); g=dict(s); g.update(mv(cut(l,lambda x,y:x+(15-y)>10),0,0)); O['centaur_fletching']=g
    g=P('part_rod_bone'); O['bone_quill']=tone(g,'10141e 28324a 4a5a78',lambda x,y,c:x+(15-y)<8)
    g=P('food_leek'); g=tone(g,'3c0e10 741c1c a8322a cc5a44',lambda x,y,c:x-y>1 or x+(15-y)>17); O['knight_plume']=tone(g,'3a3e42 6c7276 9ca2a4 ccd0d0',lambda x,y,c:not(x-y>1 or x+(15-y)>17))
    O['pixie_wing']=tone(P('food_fish_fillet_raw'),'5e4070 8e6aa0 bc98c4 e0c4dc fbeef6')
    # ---- 組み直し
    def hand(rows,ramp,q):
        R=[h(c) for c in ramp.split()]; return {(x,y):((h(q) if c=='q' else R[int(c)-1])+(255,)) for y,r in enumerate(rows.strip('\n').split('\n')) for x,c in enumerate(r) if c not in '. '}
    arm=cut(P('tool_pick_bone'),lambda x,y:x>=8 and not(x<11 and y>4+0*(x)) and not(x<10 and y>3))
    ex={(x,y-0):c for (x,y),c in arm.items()}
    g=mv(arm,-3,2); O['wolf_fang']=tone(tone(g,BONE),'5c3a2a 8a5c44 b08468',lambda x,y,c:x<8)
    g=mv(fx(arm),0,1); g=tone(tone(g,'6a6246 9a9068 c4ba90 dfd7b4 f0ead0'),'3e2a48 624a6c 8a6c90',lambda x,y,c:x>6); b=max(y for x,y in g); g=tone(g,'3c5a1e 6a9430 a4c850',lambda x,y,c:y>b-3); t=[p for p in g if p[1]==b][0]; O['hydra_fang']=dot(g,'8ab83c',(t[0],b+2))
    O['frost_fang']=tone(cut(P('food_slice_eggplant'),lambda x,y:x+y>=13),'3c6884 6a9ab4 9cc6d4 cce8ec f4fdfc')
    O['ibex_horn']=tone(P('part_leather_strap'),'2e5872 5486a0 86b4c6 bcdde4 ecfafa')
    tw=P('part_rod_twig'); g=tone(tw,'0e131e 1e2838 34445c 566c8a 8ca2bc'); pr=mv(cut(g,lambda x,y:x<=6 and y>=9),6,-6); a=dict(fx(mv(fx(pr),0,0))); base=dict(pr); base.update(g); O['beetle_horn']=base
    O['bison_crystal']=tone(tone(P('food_slice_squash'),'3a2618 5e4028 80603e a48058 c4a480'),'2a5478 4c88b0 84bcd8 c0e6f0 f2fdff',lambda x,y,c:x-y>4)
    O['griffon_feather']=hand("""............45
..........4345
.........434q45
........434q545
.......312q43
.....3121q232
......21q123
....321q212
....21q32
...31q23
....q3
...q
.3q
.q""",'f0e4c8 d8c09a b08c62 80583a 543624','fbf3dc')
    O['golden_feather']=hand("""
......2212q3
....21213q234
...21312q3245
...2132q2345
..21312q345
..2132q324
.21312q45
..2.32q34
..213q35
....2q4
...3.q
.....q
......q""",'f6dc84 dcb03c b07e20 7c5414 4e340c','fff2bc')
    g=P('food_leek'); g=tone(g,'3c0e10 741c1c a8322a cc5a44 e08a68',lambda x,y,c:x+(15-y)>9); O['knight_plume']=tone(g,'3a3e42 6c7276 9ca2a4 ccd0d0',lambda x,y,c:not x+(15-y)>9)
    m=O['mimic_tooth']; b=max(y for x,y in m); xs=[x for x,y in m if y==b]; O['mimic_tooth']={p:c for p,c in m.items() if not(p[1]==b and p[0]==sum(xs)//len(xs))}
    g=dot(O['beetle_horn'],'566c8a',(8,5),(8,4),(7,3),(6,2),(6,1)); g=dot(g,'34445c',(9,5),(9,4),(8,3),(7,2),(7,1)); g=dot(g,'1e2838',(10,5),(10,4),(9,3),(8,2)); O['beetle_horn']=tone(g,'2c1c12 5a3c28 8a6444',lambda x,y,c:x+(15-y)<6)
    O['frost_fang']=tone(cut(P('food_slice_eggplant'),lambda x,y:x+y>=13),'3c6884 6a9ab4 86b8cc b4dae4 f0fbfd',gam=2.2)
    O['harpy_quill']=hand("""
......23
.....2123
....212q23
....121q123
...2121q2123
...1212q1213
..2121q21234
...212q1213
..3.21q2123
...2.2q123
....3.q2.3
.....2q3
......q
.....q""",'f8fbfd d6e2ea aabccb 7c92a6 566c82','8298ac')
    # ---- 弱かった 5 個
    def mask(rows): return {(x,y) for y,r in enumerate(rows.strip('\n').split('\n')) for x,c in enumerate(r) if c not in '. '}
    def rim(g,k=.72,d=((1,0),(0,1))):
        return {p:(tuple(int(v*k) for v in c[:3])+(c[3],) if any((p[0]+a,p[1]+b) not in g for a,b in d) else c) for p,c in g.items()}
    T=mask("""
............##
...........###
...........###
..........####
..........####
.........#####
.........#####
........######
.......######
......#######
..##########
.###########
.##########
.#########
..######""")
    b=P('material_silicon_boule'); v=list(b); t={}
    for (x,y) in T: q=min(v,key=lambda p:(p[0]-x)**2+(p[1]-y)**2); t[(x,y)]=b[q]
    t=tone(t,'8c7478 b09898 d0bab8 e8d8d2 fbf2ec'); t=rim(t,.74); t=rim(t,.93,((-1,0),(0,-1))); O['quartz_tusk']=tone(t,'5e4a44 806860 a48c82',lambda x,y,c:x<=2)
    O['mimic_tooth']=hand("""


.....33.334
....3223223
...321122234
...322213224
...323222334
...332232344
....3323344
....323.344
....33..344
....34...4
....4""",'fbe9a4 e8c45c c4963a 94691f 5e3e12','ffffff')
    O['goblin_tooth']=hand("""


.......455
......4355q
.....322345
.....213234
....3122334
....2132234
....2213324
....3221344
.....32.34
.....34.4
......4""",'f0e2b0 d8c488 b89c60 8e7340 5c3f2c','7a4a34')
    O['worm_fang']=hand("""

...5555
..544445555
.54343444455
.543434343445
.5443443434445
..q12.44343445
..q12.q12.4445
..122.q12.q125
..12..q22.q12
..12..12..122
...2..12..12
......2...12
...........2""",'f4f0dc d6cfb0 7f97a6 566c7c 34444f','aaa184')
    O['centaur_fletching']=hand("""
...........23
.........2123q
........21314q3
.......2131q423
......6613q4134
.....6276q71323
.....217q41767
......3q41376
.......84.24
......89..
.....89
....89
...89
..89
.89""",'f2efe4 cfcabb a09a8c 77705f 4a4438 a83a30 7c241f 9a6c3c 5c3c20','e8d8b0')
    return O
