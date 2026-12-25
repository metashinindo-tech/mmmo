"""人の素材に無い品の絵(tools/human_item_missing.txt)を 16x16 に組む。縁は面の暗い色で自動。鍵は持ち手だけ打ち、軸と歯(5 種)は共通。書き出しは gen_human_items.py。"""
import os,re
from PIL import Image
h=lambda s:tuple(int(s[i:i+2],16) for i in(0,2,4))
def load(p=os.path.join(os.path.dirname(os.path.abspath(__file__)),'human_item_missing.txt')):
    X={};R={};O={};cur=None
    for l in open(p):
        l=l.rstrip('\n')
        if l[:1]=='#': continue
        if l[:1]=='@': X={m[0]:h(m[1]) for m in re.findall(r'(\w)\s?([0-9a-f]{6})',l[1:])}; continue
        if l[:1]=='%': t=l.replace('|','').split(); R[t[1]]=[h(c) for c in t[2:]]; continue
        if l[:1] in '=K' and l[:2] in('= ','K '): cur=l.split(); O[cur[1]]=(cur,[]); continue
        O[cur[1]][1].append(l.rstrip())
    out={}
    for n,(c,rows) in O.items():
        A,B=R[c[2]],R[c[3]]; g={}; own={}
        dx=dy=1 if c[0]=='K' else 0
        for y,r in enumerate(rows):
            for x,ch in enumerate(r):
                if ch in '. ': continue
                p=(x+dx,y+dy); assert 0<=p[0]<16 and 0<=p[1]<16,(n,p)
                if ch in '1234': g[p]=A[int(ch)-1];own[p]=A[4]
                elif ch in 'abcd': g[p]=B['abcd'.index(ch)];own[p]=B[4]
                else: g[p]=X[ch]; own[p]=tuple(v//3 for v in X[ch]) if ch!='k' else X['k']
        if c[0]=='K':
            s,t=int(c[4]),int(c[5]); S=B
            P={(i,i):S[1 if i%3 else 0] for i in range(s,13)}; P.update({(i,i+1):S[2] for i in range(s,13)}); P[(12,13)]=S[3]
            T={1:[(8,10),(7,11),(8,11),(11,13),(10,14),(11,14)],2:[(8,10),(8,11),(7,11),(10,12),(9,13)],3:[(9,11),(8,12),(11,13),(10,14)],4:[(10,12),(9,12),(9,13),(8,13),(11,13)],5:[(9,11),(8,11),(8,12),(7,12),(11,13),(10,13),(10,14),(9,14)]}[t]
            P.update({q:S[1 if j%2==0 else 2] for j,q in enumerate(T)})
            for q,v in P.items():
                if q not in g: g[q]=v; own[q]=S[4]
        im=Image.new('RGBA',(16,16))
        for y in range(16):
            for x in range(16):
                if (x,y) in g: im.putpixel((x,y),g[(x,y)]+(255,)); continue
                dn=[(x-1,y),(x,y-1)]; up=[(x+1,y),(x,y+1)]; a=[q for q in dn if q in g]; b=[q for q in up if q in g]
                if a: im.putpixel((x,y),own[a[0]]+(255,))
                elif b: o=own[b[0]]; f=g[b[0]]; im.putpixel((x,y),tuple(int(o[k]*.72+f[k]*.28) for k in range(3))+(255,))
        out[n]=im
    return out
