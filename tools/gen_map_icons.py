"""全体地図のアイコン(32x32。256 で描いて縁取りと影を付けて縮める)。py tools/gen_map_icons.py"""
from PIL import Image, ImageDraw, ImageFilter
import sys
B=256  # 下書きの解像度
def canvas(): return Image.new('RGBA',(B,B),(0,0,0,0))
def finish(im):
    # 縁取り(濃い色)を足してから 32px へ縮める
    a=im.split()[3]
    o=a.filter(ImageFilter.MaxFilter(25))
    edge=Image.new('RGBA',(B,B),(28,22,30,255)); edge.putalpha(o)
    out=Image.alpha_composite(edge,im)
    # 下に影
    sh=Image.new('RGBA',(B,B),(0,0,0,0)); s=Image.new('RGBA',(B,B),(0,0,0,110)); s.putalpha(o.point(lambda v:v*110//255))
    sh.paste(s,(0,10)); out=Image.alpha_composite(sh,out)
    return out.resize((32,32),Image.LANCZOS)
def badge(d,fill,ring):
    d.ellipse((18,18,238,238),fill=ring); d.ellipse((34,34,222,222),fill=fill)
P=lambda d,pts,f:d.polygon(pts,fill=f)
icons={}
# 都市: 塔のある城壁
im=canvas(); d=ImageDraw.Draw(im)
d.rectangle((40,120,216,224),fill=(232,214,170)); d.rectangle((40,120,216,140),fill=(250,236,196))
for x in (40,84,128,172): d.rectangle((x,100,x+28,124),fill=(232,214,170))
d.rectangle((100,60,156,224),fill=(214,192,146)); P(d,[(92,64),(128,20),(164,64)],(196,70,60))
d.rectangle((126,6,130,30),fill=(80,60,50)); P(d,[(130,6),(158,14),(130,22)],(230,60,50))
d.rounded_rectangle((112,170,144,224),radius=16,fill=(90,62,44)); d.rectangle((118,84,138,108),fill=(70,90,140))
icons['city']=finish(im)
# ダンジョン: 石のアーチと紫の光
im=canvas(); d=ImageDraw.Draw(im)
d.rounded_rectangle((36,40,220,228),radius=90,fill=(132,128,140)); d.rounded_rectangle((36,40,220,228),radius=90,outline=(170,166,178),width=10)
d.rounded_rectangle((76,84,180,228),radius=52,fill=(34,20,52))
g=Image.new('RGBA',(B,B),(0,0,0,0)); gd=ImageDraw.Draw(g); gd.ellipse((92,130,164,202),fill=(170,90,255,200)); g=g.filter(ImageFilter.GaussianBlur(14)); im=Image.alpha_composite(im,g); d=ImageDraw.Draw(im)
d.ellipse((116,150,140,174),fill=(235,200,255))
for y in (70,120,170): d.line((36,y,62,y),fill=(100,96,108),width=6); d.line((194,y,220,y),fill=(100,96,108),width=6)
icons['dungeon']=finish(im)
# 依頼: 羊皮紙と赤い印
im=canvas(); d=ImageDraw.Draw(im)
d.rounded_rectangle((56,30,200,226),radius=14,fill=(244,228,186)); d.rounded_rectangle((44,22,212,52),radius=14,fill=(214,190,140)); d.rounded_rectangle((44,206,212,236),radius=14,fill=(214,190,140))
d.rounded_rectangle((114,70,142,160),radius=12,fill=(206,52,44)); d.ellipse((112,174,144,206),fill=(206,52,44))
icons['quest']=finish(im)
# 宿: ベッドと月
im=canvas(); d=ImageDraw.Draw(im)
d.rounded_rectangle((30,130,226,190),radius=12,fill=(150,96,60)); d.rectangle((30,90,58,226),fill=(120,74,46)); d.rectangle((206,150,226,226),fill=(120,74,46))
d.rounded_rectangle((60,104,120,136),radius=14,fill=(245,245,240)); d.rounded_rectangle((110,112,226,140),radius=10,fill=(196,60,64))
d.ellipse((150,20,226,96),fill=(250,222,120)); d.ellipse((132,12,200,80),fill=(0,0,0,0))
icons['inn']=finish(im)
# 闘技場: 円形の闘技場
im=canvas(); d=ImageDraw.Draw(im)
d.ellipse((24,70,232,226),fill=(196,150,96)); d.ellipse((24,50,232,200),fill=(226,186,126))
d.ellipse((70,84,186,166),fill=(214,190,130)); d.ellipse((84,92,172,158),fill=(236,214,160))
for x in range(36,224,24): d.line((x,70+abs(128-x)//5,x,110+abs(128-x)//6),fill=(170,124,76),width=6)
P(d,[(112,30),(126,4),(140,30)],(220,60,50)); d.line((126,4,126,64),fill=(90,60,40),width=6)
icons['arena']=finish(im)
# 鍛冶: 金床と槌
im=canvas(); d=ImageDraw.Draw(im)
P(d,[(30,110),(196,110),(226,90),(196,150),(60,150)],(150,156,170)); d.rectangle((30,104,196,122),fill=(190,196,208))
d.rectangle((96,150,150,196),fill=(120,124,138)); d.rounded_rectangle((70,192,176,228),radius=8,fill=(100,104,118))
d.line((120,80,200,10),fill=(120,80,50),width=16); d.rounded_rectangle((170,0,240,40),radius=8,fill=(110,114,128))
for (x,y) in ((70,80),(90,60),(56,56)): d.ellipse((x,y,x+12,y+12),fill=(255,190,60))
icons['smith']=finish(im)
import os
out=sys.argv[1] if len(sys.argv)>1 else 'src/main/resources/assets/mmmo/textures/gui/sprites'
for k,v in icons.items(): v.save(f'{out}/map_{k}.png')
def mk(): 
    im=canvas(); return im, ImageDraw.Draw(im)
more={}
# 銀行: 柱の建物と金貨
im,d=mk(); P(d,[(20,84),(128,20),(236,84)],(214,192,146)); d.rectangle((28,84,228,100),fill=(232,214,170))
for x in (44,92,140,188): d.rectangle((x,104,x+24,200),fill=(240,226,190)); d.rectangle((x+16,104,x+24,200),fill=(210,194,156))
d.rectangle((24,200,232,228),fill=(214,192,146)); d.ellipse((104,40,152,78),fill=(250,200,70)); d.ellipse((116,50,140,68),fill=(220,160,40))
more['bank']=finish(im)
# カジノ: 二つのさいころ
im,d=mk(); d.rounded_rectangle((20,70,140,190),radius=20,fill=(240,240,236)); d.rounded_rectangle((116,40,236,160),radius=20,fill=(214,56,60))
for (x,y) in ((44,94),(70,120),(96,146)): d.ellipse((x,y,x+20,y+20),fill=(30,30,40))
for (x,y) in ((140,64),(192,64),(140,116),(192,116)): d.ellipse((x,y,x+20,y+20),fill=(255,240,220))
more['casino']=finish(im)
# 洞窟: 岩山の穴
im,d=mk(); P(d,[(10,228),(60,90),(110,40),(160,60),(206,100),(246,228)],(130,116,100)); P(d,[(110,40),(160,60),(206,100),(150,90)],(160,146,128))
d.pieslice((70,120,186,300),180,360,fill=(30,24,26)); d.rectangle((70,210,186,228),fill=(30,24,26))
more['cave']=finish(im)
# 錬金: 丸いフラスコ
im,d=mk(); d.rectangle((104,20,152,96),fill=(210,230,240)); d.rectangle((96,14,160,30),fill=(150,110,80))
d.ellipse((40,76,216,240),fill=(210,230,240)); d.chord((52,120,204,228),0,180,fill=(90,210,110)); d.ellipse((80,100,110,130),fill=(255,255,255))
for (x,y,r) in ((120,150,14),(150,180,9),(96,184,8)): d.ellipse((x-r,y-r,x+r,y+r),fill=(170,250,180))
more['craft_alchemy']=finish(im)
# 料理: 湯気の立つ鍋
im,d=mk(); d.chord((24,96,232,248),0,180,fill=(70,70,84)); d.rectangle((24,150,232,172),fill=(70,70,84)); d.rectangle((16,140,240,160),fill=(110,110,126))
d.ellipse((36,132,220,168),fill=(220,140,60)); d.rectangle((0,148,24,162),fill=(70,70,84)); d.rectangle((232,148,256,162),fill=(70,70,84))
for x in (80,128,176): d.arc((x-20,30,x+20,80),90,270,fill=(236,236,240),width=10); d.arc((x-20,74,x+20,124),270,90,fill=(236,236,240),width=10)
more['craft_cooking']=finish(im)
# 宝石細工: カットした宝石
im,d=mk(); P(d,[(30,96),(76,40),(180,40),(226,96),(128,228)],(70,170,240)); P(d,[(30,96),(226,96),(128,228)],(40,120,210))
P(d,[(76,40),(128,96),(180,40)],(150,220,255)); P(d,[(76,96),(128,228),(180,96)],(60,150,230)); d.line((30,96,226,96),fill=(200,240,255),width=6)
more['craft_jewel']=finish(im)
# 鍛冶(作業): 交差した槌とやっとこ
im,d=mk(); d.line((40,220,200,60),fill=(130,86,52),width=22); d.rounded_rectangle((150,16,240,86),radius=10,fill=(150,156,170)); d.rectangle((150,16,240,36),fill=(196,200,212))
d.line((216,220,70,60),fill=(110,114,128),width=14); d.line((236,200,90,40),fill=(110,114,128),width=14)
more['craft_smith']=finish(im)
# 屋敷: 家
im,d=mk(); d.rectangle((48,120,208,228),fill=(240,226,196)); P(d,[(24,128),(128,34),(232,128)],(190,80,60)); P(d,[(128,34),(232,128),(200,128),(128,62)],(160,60,48))
d.rectangle((168,50,192,100),fill=(140,110,100)); d.rounded_rectangle((110,164,146,228),radius=12,fill=(120,80,50)); d.rectangle((66,144,98,176),fill=(120,170,220)); d.rectangle((158,144,190,176),fill=(120,170,220))
more['estate']=finish(im)
# 交換所: 天秤
im,d=mk(); d.rectangle((122,30,134,210),fill=(200,160,60)); d.rounded_rectangle((80,204,176,228),radius=8,fill=(200,160,60)); d.line((30,64,226,64),fill=(230,190,80),width=12)
for x in (54,202):
    d.line((x,64,x-28,140),fill=(170,140,80),width=4); d.line((x,64,x+28,140),fill=(170,140,80),width=4); d.chord((x-40,110,x+40,170),0,180,fill=(240,200,90))
d.ellipse((116,18,140,42),fill=(250,220,120))
more['exchange']=finish(im)
# 砦: 石の塔
im,d=mk(); d.rectangle((64,70,192,228),fill=(150,152,164)); d.rectangle((64,70,92,228),fill=(176,178,190))
for x in (52,100,148): d.rectangle((x,36,x+36,74),fill=(150,152,164))
d.rounded_rectangle((108,164,148,228),radius=18,fill=(60,50,48)); d.rectangle((118,100,138,130),fill=(40,36,40))
for y in (110,150,190): d.line((64,y,92,y),fill=(130,132,144),width=4)
more['fort']=finish(im)
# ギルド: 盾と交差した剣
im,d=mk(); d.line((30,30,226,226),fill=(210,214,224),width=16); d.line((226,30,30,226),fill=(210,214,224),width=16)
P(d,[(64,64),(192,64),(192,140),(128,230),(64,140)],(60,90,170)); P(d,[(128,64),(192,64),(192,140),(128,230)],(46,72,146)); d.line((128,80,128,200),fill=(240,200,80),width=10); d.line((86,118,170,118),fill=(240,200,80),width=10)
more['guild']=finish(im)
# 鑑定: 虫眼鏡
im,d=mk(); d.line((150,150,232,232),fill=(130,86,52),width=30); d.ellipse((20,20,170,170),fill=(190,160,90)); d.ellipse((40,40,150,150),fill=(170,210,240)); d.chord((56,56,120,120),90,270,fill=(230,246,255))
more['identifier']=finish(im)
# 市場: 縞の日よけの屋台
im,d=mk(); 
for i in range(6): d.rectangle((24+i*35,40,24+(i+1)*35,100),fill=(214,60,60) if i%2==0 else (245,240,230))
d.pieslice((24,70,234,130),0,180,fill=(214,60,60)); d.rectangle((40,100,56,228),fill=(130,86,52)); d.rectangle((200,100,216,228),fill=(130,86,52))
d.rectangle((30,160,226,196),fill=(160,110,70)); 
for x,c in ((66,(240,110,60)),(110,(110,200,80)),(154,(250,210,70)),(194,(220,70,90))): d.ellipse((x-16,134,x+16,166),fill=c)
more['market']=finish(im)
# 行商人: 袋
im,d=mk(); d.ellipse((40,70,216,236),fill=(170,120,70)); P(d,[(96,80),(160,80),(184,30),(72,30)],(170,120,70)); d.rectangle((88,72,168,90),fill=(120,80,46))
d.ellipse((100,130,156,186),fill=(250,200,70)); d.text((118,138),'',fill=0); d.line((128,140,128,176),fill=(200,150,40),width=8)
more['merchant']=finish(im)
for k,v in more.items(): v.save(f'{out}/map_{k}.png')
import math
im,d=mk(); d.line((30,30,226,226),fill=(210,214,224),width=16); d.line((226,30,30,226),fill=(210,214,224),width=16)
P(d,[(64,64),(192,64),(192,140),(128,230),(64,140)],(60,90,170)); P(d,[(128,64),(192,64),(192,140),(128,230)],(46,72,146))
st=[(128+ (44 if i%2==0 else 18)*math.sin(i*math.pi/5), 130-(44 if i%2==0 else 18)*math.cos(i*math.pi/5)) for i in range(10)]; P(d,st,(240,200,80))
more2={'guild':finish(im)}
# 闘技場: 正面から見た円形闘技場(アーチ二段)
im,d=mk(); d.chord((14,40,242,120),180,360,fill=(214,176,118)); d.rectangle((14,80,242,224),fill=(226,190,132)); d.rectangle((14,80,242,96),fill=(240,212,160))
for row,(y0,y1) in enumerate(((104,150),(166,224))):
    for i in range(6):
        x=24+i*37; d.rounded_rectangle((x,y0,x+26,y1),radius=13,fill=(110,74,44))
d.rectangle((14,152,242,160),fill=(240,212,160))
d.line((128,4,128,50),fill=(90,60,40),width=6); P(d,[(128,4),(160,14),(128,24)],(220,60,50))
more2['arena']=finish(im)
for k,v in more2.items(): v.save(f'{out}/map_{k}.png')
