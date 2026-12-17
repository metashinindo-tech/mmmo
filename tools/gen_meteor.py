"""大隕石(mob/prop/Meteor。火口の竜のレイドの技)の絵: ひび割れた溶岩の岩肌と、炎の尾。python3 tools/gen_meteor.py

依頼者の MOD「Modular Staves」の tools/gen_meteor.py をそのまま移した物(依頼者の指示 2026-11-26「レーヴァテインのメテオをそのまま使用」)。
変えたのは出力先だけ。出力: assets/mmmo/textures/entity/meteor.png・meteor_flame.png、tools/preview/meteor_tex.png
"""
import os
import numpy as np, random, math
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)
TOOLS=os.path.dirname(os.path.abspath(__file__))
OUT=os.path.join(TOOLS,'..','src','main','resources','assets','mmmo','textures')+os.sep
rng=np.random.default_rng(11)

def periodic_worley(n, pts, seed):
    r=np.random.default_rng(seed)
    P=r.random((pts,2))*n
    ys,xs=np.mgrid[0:n,0:n]
    d=[]
    for px,py in P:
        dx=np.abs(xs-px); dx=np.minimum(dx,n-dx)
        dy=np.abs(ys-py); dy=np.minimum(dy,n-dy)
        d.append(np.hypot(dx,dy))
    d=np.sort(np.stack(d),axis=0)
    return d[0],d[1]

def fbm(n, seed, octs=4):
    r=np.random.default_rng(seed); out=np.zeros((n,n)); amp=1; tot=0
    for o in range(octs):
        g=2**(o+2)
        base=r.random((g,g))
        # periodic bilinear upsample
        xs=np.arange(n)/n*g
        x0=np.floor(xs).astype(int)%g; x1=(x0+1)%g; fx=xs-np.floor(xs)
        row=base[:,x0]*(1-fx)+base[:,x1]*fx
        ys=np.arange(n)/n*g
        y0=np.floor(ys).astype(int)%g; y1=(y0+1)%g; fy=(ys-np.floor(ys))[:,None]
        layer=row[y0,:]*(1-fy)+row[y1,:]*fy
        out+=layer*amp; tot+=amp; amp*=0.5
    return out/tot

N=128
f1,f2=periodic_worley(N,34,5)
edge=f2-f1                       # 小さい = セルの境界(ひび割れ)
n1=fbm(N,1); n2=fbm(N,2)
rock=0.07+0.20*n1+0.08*n2       # 玄武岩の明暗
img=np.zeros((N,N,4),dtype=float)
base=np.stack([rock*1.05,rock*0.85,rock*0.78],axis=-1)*255
# 溶岩のひび(境界)と、深い所の赤熱斑
crack=np.clip(1-edge/2.4,0,1)**2.2
crack=np.clip(crack*(0.65+0.7*n2),0,1)
glow=np.clip(1-edge/7.5,0,1)**2.5*0.35
heat=np.clip(crack*0.85+glow*0.6,0,1)
def lava(t):
    # t 0..1 -> 暗赤 → 橙 → 黄白
    r=np.clip(120+t*180,0,255); g=np.clip(10+np.clip(t-0.25,0,1)*330,0,255); b=np.clip(np.clip(t-0.75,0,1)*600,0,255)
    return np.stack([r,g,b],axis=-1)
col=base*(1-heat[...,None])+lava(heat)*heat[...,None]
# 赤熱した岩の縁を少し明るく
col=np.clip(col,0,255)
# ドット絵風に量子化
q=np.floor(col/24)*24+12
img[...,:3]=np.clip(q,0,255); img[...,3]=255
Image.fromarray(img.astype(np.uint8),'RGBA').save(OUT+'entity/meteor.png')

# 炎テクスチャ: v=0 が先端(暗い) / v=1 が根元(白熱)
M=64
r2=np.random.default_rng(3)
nz=fbm(M,9,3)
fl=np.zeros((M,M,4))
for y in range(M):
    t=y/(M-1)                    # 0 先端 → 1 根元
    for x in range(M):
        streak=nz[(y*2+x*0)%M,x]  # 縦に流れる筋
        h=np.clip(t*(0.55+0.9*streak)+0.12*(streak-0.5),0,1)
        if h<0.25: c=(h/0.25*140,h/0.25*20,0)
        elif h<0.55: u=(h-0.25)/0.3; c=(140+115*u,20+110*u,5+10*u)
        elif h<0.85: u=(h-0.55)/0.3; c=(255,130+100*u,15+70*u)
        else: u=(h-0.85)/0.15; c=(255,230+25*u,85+150*u)
        a=np.clip(h*1.5,0,1)
        fl[y,x]=[c[0],c[1],c[2],a*255]
fl=np.floor(fl/16)*16+8; fl[...,3]=np.clip(fl[...,3],0,255)
Image.fromarray(np.clip(fl,0,255).astype(np.uint8),'RGBA').save(OUT+'entity/meteor_flame.png')
Image.open(OUT+'entity/meteor.png').resize((256,256),Image.NEAREST).save(os.path.join(TOOLS,'preview','meteor_tex.png'))
print('ok')
