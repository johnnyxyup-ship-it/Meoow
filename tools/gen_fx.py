import json, os, math, shutil
from PIL import Image
A='/home/claude/godforged/src/main/resources/assets/godforged/'
PAL={
 'godforged':[(255,200,40),(255,240,150),(170,110,10),(255,255,210),(255,255,255),(30,22,8)],
 'crimson':[(200,25,35),(255,110,80),(100,10,20),(255,200,120),(255,255,255),(20,4,6)],
 'azure_void':[(40,30,120),(90,80,220),(10,8,40),(150,220,255),(255,255,255),(4,3,14)],
 'vitalis':[(40,170,70),(130,235,120),(15,80,35),(230,255,200),(255,255,255),(6,26,12)],
 'chronos':[(200,170,80),(250,230,150),(90,70,30),(180,255,230),(255,255,255),(24,18,8)],
 'umbra':[(50,40,70),(110,90,150),(15,10,25),(190,120,255),(255,255,255),(5,3,8)],
 'tempest':[(60,200,230),(190,245,255),(20,90,120),(255,255,255),(255,255,255),(6,28,36)],
 'mirage':[(155,77,255),(223,190,255),(88,36,160),(255,230,255),(255,255,255),(20,8,40)],
 'kragon':[(224,43,43),(255,168,92),(122,16,22),(255,230,120),(255,255,255),(24,4,6)],
 'shogun_blade':[(200,30,45),(255,120,100),(90,10,20),(255,210,160),(255,255,255),(20,6,8)],
 'forge':[(255,120,30),(255,200,110),(70,60,62),(255,240,170),(255,255,255),(20,18,18)],
}
def cell(i): return (4*(i%4),4*(i//4))
def E(f,t,sw,rot=None):
    x,y=cell(sw); uv=[x+1,y+1,x+3,y+3]
    faces={k:{'uv':uv,'texture':'#0'} for k in ('north','east','south','west','up','down')}
    el={'from':[round(v,3) for v in f],'to':[round(v,3) for v in t],'faces':faces}
    if rot: el['rotation']={'angle':rot[0],'axis':rot[1],'origin':[round(v,3) for v in rot[2]]}
    return el
def B(cx,cy,cz,lx,ly,lz,sw):  # axis aligned box by centre and size
    return E((cx-lx/2,cy-ly/2,cz-lz/2),(cx+lx/2,cy+ly/2,cz+lz/2),sw)
def R(cx,cy,cz,lx,ly,lz,sw,axis,ang):
    """A box rotated about its own centre by ANY multiple of 22.5 deg, using the legal range (-45..45) and swapping sides for the rest."""
    a=((ang+90)%180)-90; sx,sy,sz=lx,ly,lz
    if abs(a)>45:
        a=a-90 if a>0 else a+90
        if axis=='z': sx,sy=sy,sx
        elif axis=='x': sy,sz=sz,sy
        else: sx,sz=sz,sx
    if abs(a)<1e-6: return B(cx,cy,cz,sx,sy,sz,sw)
    return E((cx-sx/2,cy-sy/2,cz-sz/2),(cx+sx/2,cy+sy/2,cz+sz/2),sw,(a,axis,(cx,cy,cz)))
def arcXY(cx,cy,r,a0,a1,steps,thick,depth,sw,z=8):
    L=[]
    for k in range(steps):
        ph=math.radians(a0+(a1-a0)*(k+0.5)/steps); chord=2*r*math.sin(math.radians(abs(a1-a0)/steps/2))*1.12
        L.append(R(cx+r*math.cos(ph),cy+r*math.sin(ph),z,chord,thick,depth,sw,'z',math.degrees(ph)+90))
    return L
def ringXZ(cx,cy,cz,r,segs,thick,height,sw):
    L=[]
    for k in range(segs):
        ph=2*math.pi*(k+0.5)/segs; chord=2*r*math.sin(math.pi/segs)*1.1
        L.append(R(cx+r*math.cos(ph),cy,cz+r*math.sin(ph),chord,height,thick,sw,'y',-(math.degrees(ph)+90)))
    return L
def ringXY(cx,cy,cz,r,segs,thick,depth,sw):
    L=[]
    for k in range(segs):
        ph=2*math.pi*(k+0.5)/segs; chord=2*r*math.sin(math.pi/segs)*1.1
        L.append(R(cx+r*math.cos(ph),cy+r*math.sin(ph),cz,chord,thick,depth,sw,'z',math.degrees(ph)+90))
    return L
def mirror(els):
    out=[]
    for e in els:
        f=e['from'];t=e['to']
        n={'from':[16-t[0],f[1],f[2]],'to':[16-f[0],t[1],t[2]],'faces':e['faces']}
        if 'rotation' in e:
            r=e['rotation']; ang=-r['angle'] if r['axis'] in('z','y') else r['angle']
            n['rotation']={'angle':ang,'axis':r['axis'],'origin':[16-r['origin'][0],r['origin'][1],r['origin'][2]]}
        out.append(n)
    return out
S={}
def blade():
    L=[B(8,-11,8,2.6,8,2.6,5),B(8,-15,8,4,2,4,3)]                                   # grip, pommel gem (hidden range clipped below)
    for i in range(5): L.append(B(8,-13.2+i*1.7,8,3.2,0.9,3.2,0 if i%2==0 else 2))        # wrap
    L+=[B(8,-6.5,8,15,2.2,3.6,0),R(1.2,-4.8,8,5,1.6,3,3,'z',22.5),R(14.8,-4.8,8,5,1.6,3,3,'z',-22.5)]  # guard with raised wings
    L+=[B(8,-6.5,8,3,3,4.4,3)]
    L+=[B(8,9,8,5.2,30,1.5,4),B(8,9,8,1.6,29,1.9,1),B(5.6,9,8,0.7,29,1.6,3),B(10.4,9,8,0.7,29,1.6,3)]   # blade, fuller, glowing edges
    L+=[R(8,26.8,8,4.8,3.4,1.4,4,'z',-22.5),B(8.2,28.6,8,2.4,2.4,1.2,4)]                  # curved tip
    return L
def crescent():
    L=arcXY(8,-4,15,15,165,8,2.6,1.4,0)+arcXY(8,-4,17.2,25,155,8,1.0,1.8,3)+arcXY(8,-4,12.8,25,155,8,0.9,1.0,1)
    return L
def rift():
    L=[B(8,8,8,7,7,7,5),B(8,8,8,5,5,5,3)]
    for ax in ('x','y','z'): L.append(R(8,8,8,7,7,7,2,ax,45))
    L+=ringXZ(8,8,8,13,16,2.4,1.0,1)+ringXZ(8,8,8,10,16,1.4,0.8,3)+ringXZ(8,8,8,15.5,16,1.0,0.6,2)
    L+=ringXY(8,8,8,12,16,1.0,0.8,2)
    return L
def shard():
    L=[B(8,5,8,4,16,3,0),B(8,5,8,1.6,16,3.6,3),R(8,15.5,8,3.4,5,2.6,1,'z',0),B(8,19.5,8,2.4,4,2,1),B(8,22.5,8,1.2,3,1.2,4)]
    L+=[R(5,2,8,2.4,11,2,2,'z',22.5),R(11,2,8,2.4,11,2,2,'z',-22.5),R(3.6,-4,8,1.8,8,1.6,0,'z',45),R(12.4,-4,8,1.8,8,1.6,0,'z',-45)]
    return L
def meteor():
    L=[B(8,5,8,12,11,12,2),R(8,5,8,11,10,11,2,'y',45),R(4,2,9,8,8,9,0,'z',22.5),R(12,3,7,8,9,8,0,'x',22.5),B(8,11,8,8,6,8,2)]
    L+=[B(8,5,2.4,4,3,1.2,3),B(3,5,8,1.2,3,4,3),B(12.6,6,8,1.2,4,3,3),B(8,10,13.6,3,3,1.2,3),B(8,9,8,6.4,6.4,6.4,3)]
    y=13
    for i,(w,h) in enumerate([(7,3),(6,3),(5,3),(4,3),(3,2),(2,2),(1.2,2)]):
        L.append(B(8,y+h/2,8,w,h,w,3 if i%2==0 else 1)); y+=h
    return L
def claw():   # a scythe: haft and a long curved blade built from chained bars
    L=[B(8,-3,8,2.4,24,2.4,5),B(8,-15,8,3.4,2,3.4,2)]
    for i in range(6): L.append(B(8,-12+i*3.8,8,2.9,0.9,2.9,0))
    L+=arcXY(18,22,10.5,200,330,7,2.4,1.2,0)
    L+=arcXY(18,22,12.2,205,325,7,0.9,1.5,3)
    L+=[R(8.5,24,8,3,5,1.2,3,'z',0)]
    return L
def tendril():
    L=[];x,y=8,-14;ang=90
    w=3.6
    for i in range(10):
        ang+= (22.5 if i%3 else -22.5)*(1 if i<5 else -1)
        a=math.radians(ang); ln=4.4-i*0.18
        nx,ny=x+ln*math.cos(a),y+ln*math.sin(a)
        L.append(R((x+nx)/2,(y+ny)/2,8,ln*1.15,w,w*0.9,0 if i%2==0 else 2,'z',ang))
        if i%2==1: L.append(R((x+nx)/2+1.8*math.cos(a+1.4),(y+ny)/2+1.8*math.sin(a+1.4),8,3.2,0.9,0.9,3,'z',ang+60))
        x,y=nx,ny; w=max(0.9,w-0.3)
    L.append(B(x,y,8,1.2,1.2,1.2,3))
    return L
def wisp():
    L=[B(8,12,8,6,6,6,0),R(8,12,8,6,6,6,1,'y',45),B(8,12,8,3.2,3.2,3.2,3),B(6.4,12.6,5.1,1.2,1.2,0.8,5),B(9.6,12.6,5.1,1.2,1.2,0.8,5)]
    y=9
    for w in (5,4,3,2,1.2): L.append(B(8,y-1.6,8,w,3.2,w,2)); y-=3.2
    return L
def bloom():
    L=[B(8,0,8,4,3,4,3),B(8,2.4,8,2,2.4,2,4)]
    for layer,(tilt,ln,sw) in enumerate([(22.5,12,0),(45,10,1),(67.5,8,0)]):
        for d,(ax,sgn) in enumerate([('z',1),('z',-1),('x',1),('x',-1)]):
            # a petal leans outward by `tilt` degrees from vertical
            if ax=='z': L.append(R(8+sgn*(2.4+ln*0.45*math.sin(math.radians(tilt))),1.5+ln*0.5*math.cos(math.radians(tilt)),8,3.4,ln,1.4,sw,'z',-sgn*tilt))
            else: L.append(R(8,1.5+ln*0.5*math.cos(math.radians(tilt)),8+sgn*(2.4+ln*0.45*math.sin(math.radians(tilt))),1.4,ln,3.4,sw,'x',sgn*tilt))
    for k in range(4): L.append(R(8+5*math.cos(k*math.pi/2+0.8),-1,8+5*math.sin(k*math.pi/2+0.8),9,0.8,3.6,2,'y',-(k*90+46)))
    return L
def leaf():
    L=[B(8,4,8,1.2,18,1.2,2)]
    for i in range(5):
        y=-2+i*3.6; w=5.2-abs(i-2)*1.1
        L.append(R(8-w/2-0.2,y+1.4,8,w,2.0,0.9,0,'z',-22.5)); L.append(R(8+w/2+0.2,y+1.4,8,w,2.0,0.9,0,'z',22.5))
    L.append(B(8,14,8,1.8,3.6,0.9,1)); L.append(B(8,-5,8,1,6,1,3))
    return L
def tree():
    L=[B(8,-4,8,3.2,16,3.2,2),B(8,-13,8,5.5,2,5.5,2)]
    for dx,dz,ang in [(-3.5,0,45),(3.5,0,-45),(0,3.5,45),(0,-3.5,-45)]:
        L.append(R(8+dx*1.0,6+(abs(dx)+abs(dz))*0.3,8+dz,1.4,8,1.4,2,'z' if dz==0 else 'x',ang))
    for (cx,cy,cz,s) in [(8,12,8,11),(4,10,6,7),(12,10,10,7),(8,17,8,8),(10.5,14,5,6),(5.5,14,11,6)]: L.append(B(cx,cy,cz,s,s*0.75,s,0 if (cx+cy)%2 else 1))
    for (fx,fy,fz) in [(3,9,4),(13,11,12),(7,18,12),(11,15,3),(4,13,12)]: L.append(B(fx,fy,fz,1.6,1.6,1.6,3))
    return L
def clock():
    L=ringXY(8,8,8,15.5,16,2.6,3.4,0)+ringXY(8,8,8,13,16,1.0,3.0,3)
    for k in range(8): L.append(R(8,8,8,26,1.6,1.0,1 if k%2 else 4,'z',k*22.5))     # face plate (star of bars)
    for k in range(16):
        ph=math.radians(k*22.5); big=k%2==0
        L.append(R(8+11.2*math.cos(ph),8+11.2*math.sin(ph),9.2,3.0 if big else 1.6,1.6 if big else 1.0,1.2,5 if big else 2,'z',k*22.5))
    for k in range(16):
        ph=math.radians(k*22.5+11.25)
        L.append(R(8+17.6*math.cos(ph),8+17.6*math.sin(ph),8,2.8,2.4,3.4,2,'z',k*22.5+11.25))   # gear teeth on the rim
    L+=[B(8,8,9.4,3.2,3.2,1.8,3),B(8,8,10.2,1.6,1.6,1.2,5)]
    L+=[B(8,26,8,5,3,3.4,2),B(8,28,8,2.4,2,2.4,3)]                                  # crown / bell
    return L
def hand():
    return [B(8,13,8,1.8,18,1.2,4),B(8,23.5,8,1.0,4,1.0,4),R(8,24,8,2.2,2.2,1.0,4,'z',45),B(8,-2.5,8,2.4,4,1.4,3),B(8,8,8,3.2,3.2,1.8,0)]
def hourglass():
    L=[B(8,-8,8,14,2.4,14,0),B(8,26,8,14,2.4,14,0),B(8,-8,8,15,0.9,15,3),B(8,26,8,15,0.9,15,3)]
    for x,z in [(1.2,1.2),(14.8,1.2),(1.2,14.8),(14.8,14.8)]: L.append(B(x,9,z,1.4,35,1.4,2))
    for i in range(6):
        w=10-i*1.5; L.append(B(8,-5.4+i*2.6,8,w,2.7,w,4))
        L.append(B(8,26-(-5.4+i*2.6+8)+(-5.4)+0,8,w,0.01,w,4)) if False else None
    L=[l for l in L if l]
    for i in range(6):
        w=1.6+i*1.5; L.append(B(8,10.6+i*2.6+0.2,8,w,2.7,w,4))
    L.append(B(8,5,8,1.2,12,1.2,3))
    for i in range(3): L.append(B(8,-4.5+i*1.4,8,5-i*1.4,1.4,5-i*1.4,1))
    return L
def gear():
    L=ringXY(8,8,8,10,16,2.4,2.6,0)+ringXY(8,8,8,5,16,1.6,2.0,2)
    for k in range(8): L.append(R(8,8,8,20,1.6,2.0,2,'z',k*22.5))
    for k in range(16):
        ph=math.radians(k*22.5+11.25); L.append(R(8+12.4*math.cos(ph),8+12.4*math.sin(ph),8,3,2.6,2.6,1,'z',k*22.5+11.25))
    L.append(B(8,8,8,3,3,3.4,3))
    return L
def stormcloud():
    L=[]
    for (x,y,z,w,h,d,sw) in [(8,8,8,16,5,14,0),(3,7,6,9,5,8,2),(13,7.5,10,9,5,8,2),(8,11,8,11,5,9,1),(5,10.5,11,7,4,6,1),(11.5,10.5,5,7,4,6,1),(8,5,8,10,2,9,2)]:
        L.append(B(x,y,z,w,h,d,sw))
        L.append(R(x,y,z,w*0.8,h*0.9,d*0.8,sw,'y',45))
    for (x,z) in [(4,5),(12,10),(8,8),(11,4),(5,11)]: L.append(B(x,4.2,z,1.0,1.4,1.0,3))
    return L
def bolt():
    L=[];x,y=8,-14
    for i in range(8):
        d=1 if i%2==0 else -1; ang=d*22.5
        L.append(R(x,y+3.2,8,3.2,7.4,2.2,3,'z',ang)); L.append(R(x,y+3.2,8,1.4,7.4,1.5,4,'z',ang))
        if i in (2,5): L.append(R(x+d*3.2,y+4.6,8,1.4,5.4,1.2,3,'z',-d*45))   # branches
        x+=d*1.5; y+=5.2
    L+=[B(x,y+1.5,8,3.4,3,3.4,3),B(x,y+1.5,8,1.6,3.2,1.6,4)]
    return L
def spear():
    L=[B(8,10,8,2.2,40,2.2,2),B(8,10,8,1.0,40,1.2,3)]
    for i in range(7): L.append(R(8,-8+i*5.2,8,3.6,0.9,3.6,1,'y',45))
    L+=[B(8,31,8,4.2,4,2.4,4),B(8,34.4,8,3,3,1.8,4),B(8,37,8,1.6,2.4,1.2,4)]
    L=[e for e in L if e['to'][1]<=32.01]
    L+=[R(8,-11,8,3,5,1.4,3,'z',22.5),R(10.2,-14.4,8,2.2,3,1.2,3,'z',-22.5)]
    return L
def teeth(down,count=7,lo=-14,hi=14,base=12.3):
    """A row of fangs along X. down=True hangs them below `base` (upper jaw), otherwise they point up from `base` (lower jaw)."""
    L=[]
    step=(hi-lo)/(count-1)
    for i in range(count):
        x=8+lo+i*step; h=7.4-abs(i-(count-1)/2)*0.9
        off=0
        for j,(w,frac) in enumerate([(3.0,0.42),(2.1,0.32),(1.1,0.26)]):
            hh=h*frac; c=base-(off+hh/2) if down else base+off+hh/2
            L.append(B(x,c,8,w,hh,w*0.9,4 if j==2 else 0)); off+=hh
    return L
def jaw_up():
    L=[B(8,14,8,32,3.4,7,2),B(8,16.2,8,28,1.4,5,0)]+teeth(True,7,-14,14,12.3)
    L+=[R(-6.6,14.6,8,6,2,6,2,'z',22.5),R(22.6,14.6,8,6,2,6,2,'z',-22.5),B(8,12.4,8,30,0.7,5.4,3)]
    return L
def jaw_low():
    L=[B(8,2,8,30,3.4,6.4,2),B(8,0.4,8,26,1.4,4.6,0)]+teeth(False,6,-12,12,3.7)
    L+=[B(8,3.7,8,28,0.7,4.8,3)]
    return L
def dhead():
    L=[B(8,8,8,9,7,12,0),B(8,7,0.5,6.4,5,9,0),B(8,4.6,-1,5.6,2.2,9,2)]                    # skull, snout, lower jaw
    L+=[B(8,9.6,-4.4,5,1.2,3,2),B(6,8,-3.6,1.2,1.2,0.8,3),B(10,8,-3.6,1.2,1.2,0.8,3)]
    for x in (5.6,7.2,8.8,10.4): L.append(B(x,5.7,-3,0.8,1.6,0.8,4))
    L+=[R(4.3,9.5,13.3,1.6,9,1.6,2,'x',-45),R(11.7,9.5,13.3,1.6,9,1.6,2,'x',-45)]          # swept-back horns (rotated)
    L+=[B(8,11.6,12,2.2,4,3.4,1),B(8,10.4,16,1.4,3.2,3.2,1)]                              # frill and neck spikes
    L+=[B(5.6,9.6,2.6,1.4,1.4,1.0,3),B(10.4,9.6,2.6,1.4,1.4,1.0,3)]
    return L
def dbody():
    L=[B(8,8,8,7,6.4,12,0),B(8,4.8,8,5,1.8,11,1),B(8,8,8,5,5,13,2)]
    for z in (3.2,8,12.8): L.append(R(8,12.4,z,1.2,3.2,2.2,2,'x',22.5))
    L+=[B(8,8,8,2,2,16,3)]
    return L
def dtail():
    L=[B(8,8,8,5,4.6,10,0),B(8,8,13,3.4,3,8,2),B(8,8,-5,2.2,2,8,0)]
    L+=[R(8,8,-11,1.6,1.4,5,3,'y',22.5),B(8,8.6,-8.8,1,3.2,2.4,2)]
    return L
def dwing():
    L=[B(14,8,8,26,1.8,1.8,2),R(24,5,8,10,1.4,1.4,2,'z',-22.5),R(2,8.4,8,6,2.4,2.4,0,'z',22.5)]
    for i in range(6):
        x=5+i*4.2; ln=14-i*1.7
        L.append(B(x,8-ln/2-0.4,8,3.6,ln,0.6,1 if i%2 else 0))
    for i in range(5): L.append(R(7+i*4.2,3.4-i*1.6,8,4.2,0.9,0.5,3,'z',-22.5))
    return L
def mirrorpane():
    L=ringXY(8,8,8,15,16,2.4,2.8,0)+ringXY(8,8,8,12.4,16,0.9,2.0,3)
    for k in range(8): L.append(R(8,8,8,24,1.6,0.8,1 if k%2 else 4,'z',k*22.5))
    L+=[R(8,8,8.6,22,0.6,0.5,5,'z',45),R(5,10,8.8,14,0.5,0.5,5,'z',-22.5),R(11,5,8.8,10,0.5,0.5,5,'z',22.5),R(8,13,8.8,9,0.4,0.5,5,'z',67.5)]
    L+=[B(8,24,8,4,3,3,2),B(8,26.4,8,2,2,2,3),B(8,-8,8,4,3,3,2)]
    return L
def decal_ring():
    return ringXZ(8,0.5,8,14,16,2.0,0.5,0)+ringXZ(8,0.5,8,11,16,0.8,0.4,3)+ringXZ(8,0.5,8,6,16,0.6,0.4,1)
def sigil():
    L=ringXZ(8,0.5,8,14,16,1.4,0.5,0)
    for k in range(8): L.append(R(8,0.5,8,28,0.5,1.0,1 if k%2 else 3,'y',k*22.5))
    return L
def strip():
    L=[B(8,0.5,8,3,0.4,30,0),B(8,0.6,8,1,0.4,30,3)]
    for i in range(5): L.append(R(8,0.6,-6+i*7,5,0.4,1.4,1,'y',45))
    return L
def hammer():
    L=[B(8,-2,8,2.6,28,2.6,2),B(8,-15,8,3.6,2,3.6,3)]
    L+=[B(8,24,8,20,10,10,2),B(8,24,8,22,5,12,0),B(2,24,8,3,12,11,1),B(14,24,8,3,12,11,1),B(8,29.6,8,8,2,8,3)]
    return [e for e in L if e['to'][1]<=32.01]
def anvil():
    L=[B(8,-1,8,10,3,12,2),B(8,3,8,6,5,8,2),B(8,8.6,8,16,4.6,10,0),B(8,11.6,8,20,2,10,2),R(1.5,9.4,8,6,2.6,6,2,'z',22.5),B(8,12.8,8,10,0.7,6,3)]
    return L
def orb():
    L=[B(8,8,8,8,8,8,5),B(8,8,8,5.6,5.6,5.6,3)]
    for ax in ('x','y','z'): L.append(R(8,8,8,8,8,8,2,ax,45))
    L+=ringXZ(8,8,8,12,16,1.2,0.8,1)+ringXY(8,8,8,10.5,16,0.9,0.8,0)
    return L
def spike():
    L=[B(8,0,8,10,4,10,2)]
    for y,w,h in [(2,8,6),(8,6.2,6),(14,4.4,6),(20,2.8,6),(26,1.4,5)]: L.append(B(8,y+h/2,8,w,h,w,0 if y<20 else 1))
    L.append(B(8,13,8,1.2,28,1.2,3))
    for ang,ox,h in [(22.5,2.2,14),(-22.5,13.8,14),(45,0,9),(-45,16,9)]: L.append(R(ox,h/2,8,3,h,3,1,'z',ang))
    return L
def mote():
    L=[B(8,8,8,3.4,3.4,3.4,3),B(8,8,8,2.0,2.0,2.0,4)]
    for ax in ('x','y','z'): L.append(R(8,8,8,3.4,3.4,3.4,1,ax,45))
    return L
SHAPES={'mote':mote,'blade':blade,'crescent':crescent,'rift':rift,'shard':shard,'meteor':meteor,'claw':claw,'tendril':tendril,'wisp':wisp,'bloom':bloom,'leaf':leaf,'tree':tree,
 'clock':clock,'hand':hand,'hourglass':hourglass,'gear':gear,'stormcloud':stormcloud,'bolt':bolt,'spear':spear,'jaw_up':jaw_up,'jaw_low':jaw_low,'dhead':dhead,'dbody':dbody,'dtail':dtail,'dwing':dwing,
 'mirror':mirrorpane,'ring':decal_ring,'sigil':sigil,'strip':strip,'hammer':hammer,'anvil':anvil,'orb':orb,'spike':spike}
USE={'godforged':['blade','crescent','ring','sigil','mote'],
 'azure_void':['rift','shard','meteor','ring','sigil','mote'],
 'umbra':['claw','tendril','wisp','crescent','ring','sigil','mote'],
 'vitalis':['bloom','leaf','ring','sigil','mote'],
 'chronos':['clock','hand','hourglass','gear','ring','sigil','mote'],
 'tempest':['stormcloud','bolt','spear','orb','ring','sigil','mote'],
 'mirage':['mirror','shard','orb','ring','sigil','mote'],
 'kragon':['jaw_up','jaw_low','dhead','dbody','dtail','dwing','dwing_l','spike','ring','sigil','mote'],
 'shogun_blade':['blade','crescent','ring','sigil','strip','mote'],
 'forge':['hammer','anvil','orb','spike','blade','crescent','ring','sigil','strip','mote']}
for d in ('models/item/fx','items/fx','textures/item/fx'): shutil.rmtree(A+d,ignore_errors=True); os.makedirs(A+d)
n=0
for gem,shapes in USE.items():
    im=Image.new('RGBA',(16,16),(0,0,0,255))
    for i,c in enumerate(PAL[gem]):
        x,y=cell(i)
        for yy in range(y,y+4):
            for xx in range(x,x+4): im.putpixel((xx,yy),c+(255,))
    im.save(A+f'textures/item/fx/{gem}.png')
    for sh in shapes:
        left=sh.endswith('_l'); base=sh[:-2] if left else sh
        els=SHAPES[base](); els=mirror(els) if left else els
        bad=[e for e in els if any(v<-16.001 or v>32.001 for v in e['from']+e['to'])]
        if bad: print('RANGE',gem,sh,len(bad),bad[0]['from'],bad[0]['to'])
        name=f'{sh}_{gem}'
        json.dump({'textures':{'0':f'godforged:item/fx/{gem}','particle':f'godforged:item/fx/{gem}'},'elements':els,'display':{}},open(A+f'models/item/fx/{name}.json','w'))
        json.dump({'model':{'type':'minecraft:model','model':f'godforged:item/fx/{name}'}},open(A+f'items/fx/{name}.json','w'))
        n+=1
print('fx models',n)
