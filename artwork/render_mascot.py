from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter, ImageDraw
root=Path(__file__).resolve().parents[1]
N=900
a=(np.arange(N,dtype=np.float32)+.5)/N*2-1
X,Y=np.meshgrid(a,-a)
zbuf=np.full((N,N),-100,dtype=np.float32)
rgb=np.zeros((N,N,3),dtype=np.float32)
def color(h):
    return (np.array([int(h[i:i+2],16) for i in (1,3,5)],dtype=np.float32)/255)**2.2
def unit(x,y,z):
    d=np.sqrt(x*x+y*y+z*z)+1e-8
    return x/d,y/d,z/d
def shade(nx,ny,nz,h,gloss=40):
    lx,ly,lz=unit(-.48,.72,.85)
    diffuse=np.maximum(0,nx*lx+ny*ly+nz*lz)
    rim=np.maximum(0,nx*.76+ny*.15+nz*.38)
    fill=np.maximum(0,-nx*.65-ny*.2+nz*.5)
    hx,hy,hz=unit(lx,ly,lz+1)
    spec=np.maximum(0,nx*hx+ny*hy+nz*hz)**gloss
    hx,hy,hz=unit(.75,.6,1.4)
    glint=np.maximum(0,nx*hx+ny*hy+nz*hz)**75
    base=color(h)[None,None,:]
    light=(.30+.70*diffuse+.16*fill)[...,None]
    return base*light + spec[...,None]*np.array([.72,.85,1.0])*.47 + glint[...,None]*.18 + rim[...,None]**3*np.array([.035,.095,.16])
def paint(z,mask,nx,ny,nz,h,g=40):
    global rgb,zbuf
    take=mask & (z>zbuf)
    if not np.any(take): return
    v=shade(nx,ny,nz,h,g)
    rgb[take]=v[take]
    zbuf[take]=z[take]
def ell(cx,cy,cz,rx,ry,rz,h,ang=0,g=40,cut=None):
    t=np.deg2rad(ang); c=np.cos(t); s=np.sin(t)
    u=(X-cx)*c+(Y-cy)*s; v=-(X-cx)*s+(Y-cy)*c
    q=(u/rx)**2+(v/ry)**2
    w=np.sqrt(np.maximum(0,1-q))
    nx,ny,nz=unit(u/(rx*rx),v/(ry*ry),w/rz)
    paint(cz+rz*w,(q<=1) if cut is None else ((q<=1)&cut),nx*c-ny*s,nx*s+ny*c,nz,h,g)
def box(cx,cy,cz,hw,hh,r,bevel,h,ang=0,g=35):
    t=np.deg2rad(ang); c=np.cos(t); s=np.sin(t)
    u=(X-cx)*c+(Y-cy)*s; v=-(X-cx)*s+(Y-cy)*c
    qx=np.abs(u)-(hw-r); qy=np.abs(v)-(hh-r)
    ax=np.maximum(qx,0); ay=np.maximum(qy,0)
    length=np.sqrt(ax*ax+ay*ay)
    d=length+np.minimum(np.maximum(qx,qy),0)-r
    edge=np.clip((d+bevel)/bevel,0,1)
    zz=np.sqrt(np.maximum(0,1-edge*edge))
    dx=np.where(length>1e-7,ax/(length+1e-8),np.where(qx>qy,1,0))*np.sign(u)
    dy=np.where(length>1e-7,ay/(length+1e-8),np.where(qx>qy,0,1))*np.sign(v)
    nx=dx*edge; ny=dy*edge
    paint(cz+bevel*zz,d<=0,nx*c-ny*s,nx*s+ny*c,zz,h,g)
# Ears and soft inner ears
ell(-.25,.64,-.14,.155,.33,.14,'#56D9F6',24)
ell(-.25,.67,-.025,.085,.23,.055,'#FF99C7',24)
ell(.25,.63,-.13,.15,.32,.14,'#62E1F9',-29)
ell(.25,.65,-.015,.082,.22,.052,'#FF9FCB',-29)
# Head and muzzle
ell(0,.16,0,.55,.43,.31,'#57D6F5',-5,45)
ell(-.08,.49,.08,.14,.075,.10,'#79E8FA',-20)
ell(0,.015,.235,.245,.17,.105,'#FFF0CE',-5)
# Eyes
for x,y in [(-.23,.23),(.23,.19)]:
    ell(x,y,.26,.116,.168,.098,'#301D55',-6,65)
    ell(x+.025,y-.082,.335,.063,.047,.025,'#7660DD',-6,45)
    ell(x-.035,y+.059,.348,.041,.045,.026,'#FFFFFF',0,60)
    ell(x+.048,y-.015,.356,.017,.019,.015,'#BBF9FF')
# Blush and nose
ell(-.405,.045,.235,.092,.051,.047,'#FF83B5',-12)
ell(.405,.015,.23,.092,.051,.047,'#FF83B5',8)
ell(0,.095,.349,.083,.054,.061,'#F77CAF',-5,60)
# Happy smile and tongue
ell(.01,-.040,.337,.112,.076,.027,'#652951',-5,45,cut=Y<(-.025+.040*((X-.01)/.112)**2))
ell(.015,-.083,.359,.061,.023,.014,'#FF7096',-5,45,cut=Y<-.067)
# Handheld console, angled slightly
ang=-8
t=np.deg2rad(ang); c=np.cos(t); s=np.sin(t)
def local(x,y):
    return x*c-y*s, -.51+x*s+y*c
def bx(x,y,z,w,h,r,b,col,g=35):
    xx,yy=local(x,y); box(xx,yy,z,w,h,r,b,col,ang,g)
def el(x,y,z,rx,ry,rz,col,g=40):
    xx,yy=local(x,y); ell(xx,yy,z,rx,ry,rz,col,ang,g)
bx(0,-.018,.37,.61,.265,.095,.06,'#493085')
bx(0,0,.405,.60,.255,.09,.065,'#FFB94E',55)
bx(0,.004,.48,.273,.204,.049,.023,'#47316B')
bx(0,.006,.503,.234,.168,.035,.016,'#39D9D7',60)
# Screen landscape and pixel star
bx(0,-.105,.522,.204,.034,.014,.008,'#36A6CF')
bx(-.145,-.054,.523,.037,.026,.01,.006,'#74F4C8')
bx(.153,-.061,.523,.038,.027,.01,.006,'#82F4D0')
# Five-point star on the screen, with a softly beveled edge.
def star(cx,cy,z,r,col,angle=0):
    pts=[]
    for i in range(10):
        t=np.pi/2+i*np.pi/5+np.deg2rad(angle)
        rr=r if i%2==0 else r*.46
        pts.append((cx+rr*np.cos(t),cy+rr*np.sin(t)))
    im=Image.new('L',(N,N))
    ImageDraw.Draw(im).polygon([((x+1)*N/2,(1-y)*N/2) for x,y in pts],fill=255)
    mask=np.asarray(im)>0
    dx=(X-cx)/r; dy=(Y-cy)/r
    nx,ny,nz=unit(dx*.38,dy*.38,np.ones_like(X))
    paint(np.full_like(X,z)+.008*np.maximum(0,1-dx*dx-dy*dy),mask,nx,ny,nz,col,45)
sx,sy=local(0,.035)
star(sx,sy,.545,.082,'#FFE573',-8)
el(-.133,.082,.525,.017,.017,.012,'#D3FFFF')
el(.151,.078,.525,.013,.013,.012,'#D3FFFF')
# D-pad and colored buttons
bx(-.425,0,.481,.038,.119,.023,.015,'#53337F')
bx(-.425,0,.483,.119,.038,.023,.015,'#53337F')
el(-.425,0,.505,.025,.025,.016,'#B39CF8')
for x,y,col in [(.39,.065,'#FF6C9D'),(.475,-.003,'#B398FF'),(.39,-.073,'#54DDE5')]:
    el(x,y,.487,.049,.049,.034,'#553774')
    el(x,y+.004,.508,.041,.041,.029,col,55)
# Mittens grasp the sides
for x in (-.63,.63):
    ell(x,-.51 if x<0 else -.57,.48,.115,.14,.13,'#80E8F7',-15 if x<0 else 15)
    ell(x*.94,-.46 if x<0 else -.51,.575,.059,.078,.060,'#A7F4FC',-12 if x<0 else 12)
# Background, a luminous violet gradient with subtle texture
rad=np.sqrt(((X+.25)*.83)**2+((Y-.27)*.88)**2)
mix=np.clip(rad/1.65,0,1)[...,None]
bg=color('#8763E7')[None,None,:]*(1-mix)+color('#272264')[None,None,:]*mix
glow=np.exp(-((X+.35)**2+(Y-.35)**2)/.48)[...,None]
bg=bg+glow*np.array([.026,.035,.07])
halo=np.exp(-((np.sqrt(X*X+(Y-.08)**2)-.84)/.012)**2)
bg+=halo[...,None]*np.array([.018,.014,.045])
mask=zbuf>-99
alpha=Image.fromarray((mask*255).astype('uint8'))
shadow=alpha.filter(ImageFilter.GaussianBlur(19))
sh=np.asarray(shadow,dtype=np.float32)/255
sh=np.roll(sh,20,axis=0)
bg*=1-.62*sh[...,None]
# Screen-space ambient occlusion around intersecting objects
ao=np.zeros((N,N),dtype=np.float32)
for step in (3,8,16):
    for dy,dx in ((step,0),(-step,0),(0,step),(0,-step),(step,step),(-step,-step)):
        neighbor=np.roll(np.roll(zbuf,dy,0),dx,1)
        ao+=np.clip((neighbor-zbuf-.012)/.12,0,1)*mask/18
rgb*=1-.30*ao[...,None]
out=np.where(mask[...,None],rgb,bg)
def img(arr):
    return Image.fromarray(np.uint8(np.clip(arr,0,1)**(1/2.2)*255),'RGB')
full=img(out).resize((512,512),Image.Resampling.LANCZOS)
full.save(root/'artwork/sunny-silly-world-play-icon.png')
# Transparent foreground for Android adaptive icon
fg=img(rgb).convert('RGBA'); fg.putalpha(alpha)
fg=fg.resize((768,768),Image.Resampling.LANCZOS)
dest=root/'app/src/main/res/drawable-nodpi'
dest.mkdir(exist_ok=True)
fg.save(dest/'mascot_handheld.png',optimize=True)
