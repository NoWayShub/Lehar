import math
from PIL import Image, ImageDraw
N=1728
bg=Image.new('RGBA',(N,N))
d=ImageDraw.Draw(bg)
for y in range(N):
    t=y/N
    d.line([(0,y),(N,y)],fill=(int(88-70*t),int(200-90*t),int(250-20*t),255))
fg=Image.new('RGBA',(N,N))
d=ImageDraw.Draw(fg)
for i,a in enumerate((255,190,125)):
    cy=N*(0.39+0.11*i); r=36
    for k in range(0,601):
        x=N*0.28+N*0.44*k/600
        y=cy+N*0.045*math.sin(k/600*2*math.pi)
        d.ellipse([x-r,y-r,x+r,y+r],fill=(255,255,255,a))
bg.resize((432,432),1).save('res/drawable-xxxhdpi/ic_bg.png')
fg.resize((432,432),1).save('res/drawable-xxxhdpi/ic_fg.png')
full=Image.alpha_composite(bg,fg).crop((288,288,1440,1440))
m=Image.new('L',full.size,0); ImageDraw.Draw(m).rounded_rectangle([0,0,1152,1152],260,fill=255)
full.putalpha(m); full.resize((192,192),1).save('res/mipmap-xxxhdpi/ic_launcher.png')
