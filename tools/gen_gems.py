from PIL import Image
import math
OUT='/home/claude/godforged/src/main/resources/assets/godforged/textures/item/'
def C(h,a=255): return ((h>>16)&255,(h>>8)&255,h&255,a)
def new(): return Image.new('RGBA',(16,16),(0,0,0,0))
def put(im,x,y,c):
    if 0<=x<16 and 0<=y<16: im.putpixel((x,y),c)

# ---------------------------------------------------------------- MIRAGE: a cracked silver-framed mirror with ghosted copies of itself
def mirage():
    im=new()
    OUTL=C(0x24104a); D=C(0x6a34c4); P=C(0x9b4dff); L=C(0xc9a2ff); W=C(0xffffff); SIL=C(0xe6e6f6); SILD=C(0x9a9ac2); GH=C(0xc8a0ff,120); GH2=C(0xb28cff,70)
    def ell(cx,cy,rx,ry,x,y): return math.hypot((x-cx)/rx,(y-cy)/ry)
    cx,cy,rx,ry=8,8,4.7,6.9
    # two ghost copies of the mirror (the illusions), one to each side, only their rims show
    for (ox,col) in ((-3.2,GH2),(3.2,GH)):
        for y in range(16):
            for x in range(16):
                r=ell(8+ox,8,rx*0.92,ry*0.92,x,y)
                if r<=1.0 and ell(cx,cy,rx,ry,x,y)>1.04: put(im,x,y,col)
    for y in range(16):
        for x in range(16):
            r=ell(cx,cy,rx,ry,x,y)
            if r>1.0: continue
            if r>0.9: put(im,x,y,OUTL)
            elif r>0.74: put(im,x,y,SIL if (x-cx)+(y-cy)<1.5 else SILD)      # silver frame, lit from the top left
            else:
                v=((x-cx)/rx+(y-cy)/ry)
                put(im,x,y,L if v<-0.45 else P if v<0.35 else D)               # violet glass
    for i in range(4): put(im,5+i,4+i,W)                                       # clean reflection streak
    for i in range(2): put(im,5+i,9+i,W)
    for (x,y) in [(10,3),(10,4),(9,5),(9,6),(10,7),(9,8)]: put(im,x,y,OUTL)    # one fracture running through it
    put(im,8,9,OUTL);put(im,11,5,OUTL)
    put(im,8,0,C(0xff9bff));put(im,7,1,SIL);put(im,8,1,SIL);put(im,9,1,SIL)    # jewelled crown
    put(im,8,15,OUTL)
    for (x,y,c) in [(1,3,C(0xf0e0ff)),(14,2,C(0xf0e0ff)),(1,13,C(0xd9c0ff)),(14,13,C(0xf0e0ff))]:
        put(im,x,y,c)
        for dx,dy in ((-1,0),(1,0),(0,-1),(0,1)): put(im,x+dx,y+dy,c[:3]+(110,))
    return im

# ---------------------------------------------------------------- KRAGON: a dragon's eye in a scaled, horned frame, fangs below, embers above
def kragon():
    im=new()
    OUTL=C(0x1a0406); DK=C(0x4a0a10); RD=C(0x9a1620); R2=C(0xe02b2b); OR=C(0xff8a2a); YL=C(0xffd24a); WH=C(0xffffff); BONE=C(0xf4ead0); BONED=C(0xb9a98a); BLK=C(0x0a0204)
    # horns, sweeping up and out
    for (x,y) in [(3,5),(3,4),(2,3),(2,2),(1,1)]: put(im,x,y,DK)
    for (x,y) in [(12,5),(12,4),(13,3),(13,2),(14,1)]: put(im,x,y,DK)
    for (x,y) in [(4,5),(4,4),(3,3),(3,2),(2,1)]: put(im,x,y,RD)
    for (x,y) in [(11,5),(11,4),(12,3),(12,2),(13,1)]: put(im,x,y,RD)
    put(im,1,0,OUTL);put(im,14,0,OUTL)
    # scale plate frame around an almond-shaped eye
    cx=7.5; cy=8.0
    def half(x):                                # half height of the eye opening at column x
        k=1-((x-cx)/6.4)**2
        return 4.6*max(0,k)**0.75
    for y in range(16):
        for x in range(16):
            h=half(x)
            d=abs(y-cy+0.0)
            if h>0 and d<=h+1.6:
                if d<=h-0.2: continue            # eye interior drawn below
                put(im,x,y,OUTL if d>h+0.9 else (RD if (x+y)%3 else DK))
    # eye interior: sclera glow, iris gradient, slit pupil
    for y in range(16):
        for x in range(16):
            h=half(x); d=abs(y-cy)
            if h>0 and d<=h-0.2:
                r=math.hypot(x-cx,(y-cy)*1.1)
                col=YL if r<2.2 else OR if r<3.6 else R2 if r<5 else RD
                put(im,x,y,col)
    for y in range(4,13):                          # the vertical slit pupil
        for x in (7,8):
            if half(x)>0 and abs(y-cy)<=half(x)-0.4: put(im,x,y,BLK)
    put(im,6,6,WH);put(im,5,7,YL)                  # glint
    # fangs under the eye
    for x0 in (3,7,11):
        put(im,x0,12,BONE);put(im,x0+1,12,BONED);put(im,x0,13,BONE);put(im,x0+1,13,BONED);put(im,x0,14,BONE)
    for x in range(2,14): put(im,x,11,OUTL) if im.getpixel((x,11))[3]==0 else None
    # flame licking up from the brow and embers
    for (x,y,c) in [(7,3,OR),(8,3,YL),(7,2,YL),(8,2,OR),(8,1,YL),(7,4,R2),(8,4,R2)]: put(im,x,y,c)
    for (x,y,c) in [(5,1,OR),(10,0,YL),(1,8,OR),(14,9,YL),(14,12,OR),(1,13,YL)]: put(im,x,y,c)
    return im

for name,fn in (('mirage',mirage),('kragon',kragon)):
    img=fn(); img.save(OUT+name+'.png')
sheet=Image.new('RGBA',(2*16*14+3*8,16*14+16),(40,40,48,255))
for i,n in enumerate(('mirage','kragon')):
    im=Image.open(OUT+n+'.png').resize((224,224),Image.NEAREST); sheet.alpha_composite(im,(8+i*(224+8),8))
sheet.save('/tmp/new_gems.png')
