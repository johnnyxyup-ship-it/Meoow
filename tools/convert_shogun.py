import json, base64, os, math, re
SRC='/mnt/user-data/uploads/crimson-shogun.bbmodel'
ROOT='/home/claude/godforged/src/main/resources/'
A=ROOT+'assets/godforged/'
d=json.load(open(SRC))
els={e['uuid']:e for e in d['elements']}
ALLOWED=[-45,-22.5,0,22.5,45]; SNAP=6.0
# texture
tex=d['textures'][0]
png=base64.b64decode(tex['source'].split(',',1)[1])
os.makedirs(A+'textures/entity',exist_ok=True)
open(A+'textures/entity/shogun_atlas.png','wb').write(png)
TW=d['resolution']['width']; TH=d['resolution']['height']
bones={}; order=[]
def walk(n,parent):
    nm=n['name']
    b={'name':nm,'parent':parent,'pivot':n['origin'],'rot':n.get('rotation',[0,0,0]),'cubes':[k for k in n.get('children',[]) if isinstance(k,str)]}
    bones[nm]=b; order.append(nm)
    for k in n.get('children',[]):
        if isinstance(k,dict): walk(k,nm)
for n in d['outliner']: walk(n,None)
def faces_json(e,center):
    out={}
    for fn,f in e['faces'].items():
        if f.get('uv') is None or f.get('texture') is None: continue
        u=f['uv']; j={'uv':[round(u[0]/TW*16,5),round(u[1]/TH*16,5),round(u[2]/TW*16,5),round(u[3]/TH*16,5)],'texture':'#0'}
        if f.get('rotation'): j['rotation']=int(f['rotation'])
        out[fn]=j
    return out
def box(e):
    inf=e.get('inflate',0)
    return [e['from'][i]-inf for i in range(3)],[e['to'][i]+inf for i in range(3)]
def snap(angle):
    best=min(ALLOWED,key=lambda a:abs(a-angle))
    return best if abs(best-angle)<=SNAP else None
rig={'scale_ref':{'root_pivot':[bones['pelvis']['pivot'][0],0,bones['pelvis']['pivot'][2]]},'bones':[],'animations':{}}
os.makedirs(A+'models/item/shogun',exist_ok=True); os.makedirs(A+'items/shogun',exist_ok=True)
def write_model(name,elements):
    json.dump({'textures':{'0':'godforged:entity/shogun_atlas','particle':'godforged:entity/shogun_atlas'},'elements':elements,'display':{}},open(A+f'models/item/shogun/{name}.json','w'))
    json.dump({'model':{'type':'minecraft:model','model':f'godforged:item/shogun/{name}'}},open(A+f'items/shogun/{name}.json','w'))
extras_total=0;snapped=0
for nm in order:
    b=bones[nm]; piv=b['pivot']
    static=[];extra=[]
    for u in b['cubes']:
        e=els[u]; r=e.get('rotation',[0,0,0])
        axes=[i for i,x in enumerate(r) if abs(x)>1e-6]
        if not axes: static.append((e,None))
        elif axes==[2] and snap(r[2]) is not None:
            static.append((e,(snap(r[2]),'z'))); snapped+=1
        elif axes==[0] and snap(r[0]) is not None: static.append((e,(snap(r[0]),'x'))); snapped+=1
        elif axes==[1] and snap(r[1]) is not None: static.append((e,(snap(r[1]),'y'))); snapped+=1
        else: extra.append(e)
    entry={'name':nm,'parent':b['parent'],'pivot':piv,'rot':b['rot'],'parts':[],'extras':[]}
    if static:
        lo=[1e9]*3;hi=[-1e9]*3
        for e,_ in static:
            f,t=box(e)
            for i in range(3): lo[i]=min(lo[i],f[i],t[i]);hi[i]=max(hi[i],f[i],t[i])
        c=[(lo[i]+hi[i])/2 for i in range(3)]
        elements=[]
        for e,rot in static:
            f,t=box(e)
            el={'name':e['name'],'from':[round(f[i]-c[i]+8,4) for i in range(3)],'to':[round(t[i]-c[i]+8,4) for i in range(3)],'faces':faces_json(e,c)}
            if rot:
                o=e['origin']; el['rotation']={'angle':rot[0],'axis':rot[1],'origin':[round(o[i]-c[i]+8,4) for i in range(3)]}
            elements.append(el)
        write_model(nm,elements); entry['parts'].append({'model':f'godforged:shogun/{nm}','center':[round(x,4) for x in c]})
    groups={}
    for e in extra:
        key=(tuple(round(x,2) for x in e['rotation']),tuple(round(x,2) for x in e['origin']))
        groups.setdefault(key,[]).append(e)
    for i,(key,items) in enumerate(groups.items()):
        lo=[1e9]*3;hi=[-1e9]*3
        for e in items:
            f,t=box(e)
            for k in range(3): lo[k]=min(lo[k],f[k]);hi[k]=max(hi[k],t[k])
        c=[(lo[k]+hi[k])/2 for k in range(3)]
        elements=[]
        for e in items:
            f,t=box(e)
            elements.append({'from':[round(f[k]-c[k]+8,4) for k in range(3)],'to':[round(t[k]-c[k]+8,4) for k in range(3)],'faces':faces_json(e,c)})
        write_model(f'{nm}_x{i}',elements)
        entry['extras'].append({'model':f'godforged:shogun/{nm}_x{i}','center':[round(x,4) for x in c],'origin':list(key[1]),'rot':list(key[0])})
        extras_total+=1
    rig['bones'].append(entry)
# animations
def val(dp):
    out=[]
    for k in ('x','y','z'):
        v=dp.get(k,0)
        try: out.append(float(v))
        except: out.append(0.0)
    return out
for a in d['animations']:
    nm=a['name'].split('.')[-1]
    anim={'length':a['length'],'loop':a['loop']=='loop','tracks':{}}
    for aid,an in a['animators'].items():
        if an.get('type')!='bone': continue
        tr={}
        for kf in an['keyframes']:
            ch=kf['channel']
            if ch not in ('rotation','position','scale'): continue
            tr.setdefault(ch,[]).append([kf['time'],val(kf['data_points'][0])])
        for ch in tr: tr[ch].sort(key=lambda x:x[0])
        anim['tracks'][an['name']]=tr
    rig['animations'][nm]=anim
# --- extra animations authored for the duel mechanics (rotation +X swings a hanging limb toward the model front)
def kf(*rows): return [[t,[x,y,z]] for t,x,y,z in rows]
rig['animations']['guard']={'length':1.0,'loop':True,'tracks':{
 'chest':{'rotation':kf((0,0,0,0),(0.3,-4,0,0),(1.0,-4,0,0))},
 'arm_right':{'rotation':kf((0,0,0,0),(0.3,-70,0,25),(1.0,-70,0,25))},
 'forearm_right':{'rotation':kf((0,0,0,0),(0.3,-55,0,0),(1.0,-55,0,0))},
 'arm_left':{'rotation':kf((0,0,0,0),(0.3,-60,0,-20),(1.0,-60,0,-20))},
 'forearm_left':{'rotation':kf((0,0,0,0),(0.3,-50,0,0),(1.0,-50,0,0))},
 'thigh_right':{'rotation':kf((0,0,0,0),(0.3,12,0,0),(1.0,12,0,0))},
 'thigh_left':{'rotation':kf((0,0,0,0),(0.3,-14,0,0),(1.0,-14,0,0))},
 'pelvis':{'position':kf((0,0,0,0),(0.3,0,-1.5,0),(1.0,0,-1.5,0))}}}
rig['animations']['exposed']={'length':1.6,'loop':True,'tracks':{
 'head':{'rotation':kf((0,0,0,0),(0.5,22,0,6),(1.6,22,0,6))},
 'neck':{'rotation':kf((0,0,0,0),(0.5,10,0,0),(1.6,10,0,0))},
 'chest':{'rotation':kf((0,0,0,0),(0.5,14,0,-4),(0.8,16,0,-4),(1.1,14,0,-4),(1.6,14,0,-4))},
 'arm_right':{'rotation':kf((0,0,0,0),(0.5,8,0,10),(1.6,8,0,10))},
 'arm_left':{'rotation':kf((0,0,0,0),(0.5,8,0,-10),(1.6,8,0,-10))},
 'thigh_right':{'rotation':kf((0,0,0,0),(0.5,-8,0,0),(1.6,-8,0,0))},
 'shin_right':{'rotation':kf((0,0,0,0),(0.5,12,0,0),(1.6,12,0,0))},
 'pelvis':{'position':kf((0,0,0,0),(0.5,0,-2,0),(1.6,0,-2,0))}}}
rig['animations']['parry']={'length':0.5,'loop':False,'tracks':{
 'chest':{'rotation':kf((0,-4,0,0),(0.1,6,-18,4),(0.5,0,0,0))},
 'arm_right':{'rotation':kf((0,-70,0,25),(0.1,-95,15,-10),(0.5,-70,0,25))},
 'forearm_right':{'rotation':kf((0,-55,0,0),(0.1,-20,0,0),(0.5,-55,0,0))},
 'pelvis':{'rotation':kf((0,0,0,0),(0.1,0,-10,0),(0.5,0,0,0))}}}
rig['animations']['death']={'length':3.0,'loop':False,'tracks':{
 'thigh_right':{'rotation':kf((0,0,0,0),(1.2,-70,0,0),(3.0,-70,0,0))},
 'thigh_left':{'rotation':kf((0,0,0,0),(1.2,-20,0,0),(3.0,-20,0,0))},
 'shin_right':{'rotation':kf((0,0,0,0),(1.2,110,0,0),(3.0,110,0,0))},
 'shin_left':{'rotation':kf((0,0,0,0),(1.2,100,0,0),(3.0,100,0,0))},
 'pelvis':{'position':kf((0,0,0,0),(1.2,0,-11,2),(3.0,0,-11,2))},
 'chest':{'rotation':kf((0,0,0,0),(1.4,18,0,0),(3.0,26,0,0))},
 'head':{'rotation':kf((0,0,0,0),(1.6,20,0,0),(3.0,30,0,0))},
 'arm_right':{'rotation':kf((0,0,0,0),(1.4,-20,0,8),(3.0,-26,0,10))},
 'arm_left':{'rotation':kf((0,0,0,0),(1.4,-10,0,-8),(3.0,-12,0,-10))}}}
os.makedirs(ROOT+'data/godforged',exist_ok=True)
json.dump(rig,open(ROOT+'data/godforged/shogun_rig.json','w'),separators=(',',':'))
print('bones',len(rig['bones']),'static parts',sum(len(b['parts']) for b in rig['bones']),'extras',extras_total,'snapped',snapped)
print('anims',{k:(v['length'],len(v['tracks'])) for k,v in rig['animations'].items()})
print('json bytes',os.path.getsize(ROOT+'data/godforged/shogun_rig.json'), 'atlas bytes',len(png))
# sanity: sign check using existing slash
sl=rig['animations']['sword_slash']['tracks']
print('slash arm_right rot',sl.get('arm_right',{}).get('rotation',[])[:4])
