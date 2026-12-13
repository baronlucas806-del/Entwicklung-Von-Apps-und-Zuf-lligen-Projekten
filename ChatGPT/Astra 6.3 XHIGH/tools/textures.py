"""Generate original tileable noise and cutout vegetation for the renderer."""
import random, math
from PIL import Image, ImageDraw
import numpy as np
from scipy.ndimage import map_coordinates
r = random.Random(37)
gen = np.random.default_rng(42)
def tile(n):
    v=np.mgrid[0:512,0:512]*n/512
    a=map_coordinates(gen.normal(size=(n,n)),v,order=2,mode='grid-wrap')
    return a/a.std()
def texture(layers):
    x=sum(tile(n)*a for n,a in layers)
    return np.clip(128+44*x/x.std(),0,255).astype('uint8')
a=texture([(32,.46),(64,.5),(128,.8),(256,1),(512,1.4)])
b=texture([(4,1),(8,.7),(16,.48),(32,.33),(64,.24),(128,.17),(256,.12)])
c=texture([(3,1),(6,.8),(12,.6),(24,.35),(48,.27),(96,.2)])
Image.fromarray(np.stack([a,b,c],axis=2)).save('assets/soil.png')

# Leaves with lit upper surfaces and a shaded core.
def card(name,kind):
    im=Image.new('RGBA',(768,768))
    d=ImageDraw.Draw(im)
    if kind=='leaf':
        for k in range(260):
            angle=r.uniform(0,6.283)
            radius=math.sqrt(r.random())*294
            x=384+radius*math.cos(angle)
            y=384+radius*math.sin(angle)
            v=r.randint(-26,22)
            for i in range(66):
                u,w=r.gauss(x,30),r.gauss(y,29)
                if (u-384)**2+(w-384)**2>375**2: continue
                q=max(64,min(254,int(223-.158*w+r.uniform(-28,53)+v)))
                a=r.randint(7,19)
                d.ellipse((u-a,w-a*.69,u+a,w+a*.69),(q,q,int(.92*q)))
    if kind=='pine':
        d.polygon([(377,18),(391,18),(400,762),(365,762)],(80,63,38))
        for j in range(26,0,-1):
            y=20+j*25
            for sign in (-1,1):
                for k in range(3):
                    length=(y*.41+23)*r.uniform(.54,1.13)
                    drop=r.uniform(.09,.36)
                    for i in range(int(length)):
                        x=384+sign*i
                        z=y+drop*i+.19*length*math.sin(i/length*3)
                        q=int(90+80*i/length+r.uniform(0,60))
                        s=r.uniform(7,29)
                        d.line((x,z,x+sign*s*.8,z+s*r.uniform(-.6,1.4)),(q,q,q),width=r.randint(3,8))
        for j in range(100):
            y=r.uniform(10,95)
            d.line((384,y,384+r.uniform(-y*.31,y*.31),y+r.uniform(2,32)),(199,213,167),width=4)
    if kind in ('flowers','wild','grass'):
        for i in range(320):
            x=r.randint(40,728)
            y=r.randint(270,700) if kind!='grass' else r.randint(135,640)
            bend=r.randint(-80,80)
            q=r.randint(80,180)
            d.polygon([(x-8,768),(x+8,768),(x+bend,y)],(q,int(q*1.27),int(q*.47)))
        if kind!='grass':
            for j in range(64):
                x,y=r.randint(30,738),r.randint(66,537)
                d.line((x+r.randint(-70,70),767,x,y),(111,136,51),width=5)
                col=r.choice(['#fffcea','#fffcea','#ffce46'] if kind=='flowers' else ['#cbadff','#9263d5','#ff9290','#fff3dc'])
                size=r.randint(9,24)
                for k in range(6):
                    a=x+.7*size*math.cos(k*1.047)
                    b=y+.54*size*math.sin(k*1.047)
                    d.ellipse((a-size*.51,b-size*.44,a+size*.51,b+size*.44),col)
                d.ellipse((x-6,y-6,x+6,y+6),'#f2a32e')
    im.resize((256,256),Image.Resampling.LANCZOS).save('assets/'+name+'.png')
for kind in ['grass','leaf','pine','flowers','wild']: card(kind,kind)

# Launcher mark
im=Image.new('RGB',(768,768),'#163e36')
d=ImageDraw.Draw(im)
d.ellipse((226,112,542,428),'#ffcc6d')
d.polygon([(0,438),(268,242),(397,362),(508,265),(768,417),(768,768),(0,768)],'#598966')
d.polygon([(0,328),(156,393),(314,402),(612,349),(768,387),(768,768),(0,768)],'#20554a')
for x in [220,548]:
    d.ellipse((x-104,389,x+104,597),outline='#fffae8',width=22)
d.line([(220,493),(320,344),(384,493),(220,493),(320,344),(496,344),(384,493),(320,344),(298,300)],'#fffae8',width=23,joint='curve')
d.line((548,493,474,254,552,254),'#fffae8',width=22,joint='curve')
d.rounded_rectangle((244,275,337,309),16,'#fffae8')
im.resize((192,192),Image.Resampling.LANCZOS).save('res/drawable-nodpi/icon.png')
