# Compiles the shader taken from Glass.java with Skia (same language as AGSL) and renders a mock-up.
import re, skia, numpy as np
src=open('src/com/lehar/browser/Glass.java').read()
block=src[src.index('SHADER ='):src.index('* Everything behind')]
code=''.join(bytes(m,'ascii').decode('unicode_escape') for m in re.findall(r'"((?:[^"\\]|\\.)*)"',block))
fx=skia.RuntimeEffect.MakeForShader(code)
print('shader compiled')
W,H=780,330
def scene(c):
    c.clear(skia.Color(242,242,247))
    cols=[(0,122,255),(255,59,48),(52,199,89),(255,149,0),(175,82,222)]
    for i in range(10):
        c.drawRoundRect(skia.Rect.MakeXYWH(i*92-20,30+(i%3)*45,80,150),18,18,skia.Paint(Color=skia.Color(*cols[i%5]),AntiAlias=True))
    f=skia.Font(skia.Typeface('DejaVu Sans',skia.FontStyle.Bold()),34)
    for k,t in enumerate(['Glass surface effect preview','Lehar browser  -  wikipedia.org','abcdefghijklmnopqrstuvwxyz 0123']):
        c.drawString(t,40,215+k*42,f,skia.Paint(Color=skia.ColorBLACK,AntiAlias=True))
s=skia.Surface(W,H); scene(s.getCanvas()); bg=s.makeImageSnapshot()
out=skia.Surface(W,H); c=out.getCanvas(); c.drawImage(bg,0,0)
def pane(x,y,w,h):
    d=2.0
    t=skia.Surface(w,h); tc=t.getCanvas()
    tc.drawImage(bg,-x,-y,skia.SamplingOptions(),skia.Paint(ImageFilter=skia.ImageFilters.Blur(2.5*d*.6,2.5*d*.6)))
    img=t.makeImageSnapshot()
    b=skia.RuntimeShaderBuilder(fx)
    b.setUniform('size',skia.V2(w,h)); b.setUniform('radius',h/2); b.setUniform('band',min(min(w,h)*.45,26*d)); b.setUniform('bend',min(min(w,h)*.4,24*d))
    b.setChild('img',img.makeShader(skia.TileMode.kClamp,skia.TileMode.kClamp,skia.SamplingOptions(skia.FilterMode.kLinear)))
    c.save(); c.translate(x,y)
    rr=skia.RRect.MakeRectXY(skia.Rect.MakeWH(w,h),h/2,h/2)
    c.clipRRect(rr,True)
    c.drawRect(skia.Rect.MakeWH(w,h),skia.Paint(Shader=b.makeShader()))
    c.drawRRect(rr,skia.Paint(Color=skia.Color(255,255,255,25)))
    g=skia.GradientShader.MakeLinear([(0,0),(w*.35,h)],[0xE0FFFFFF,0x22000000,0xE0FFFFFF])
    c.drawRRect(rr,skia.Paint(Shader=g,Style=skia.Paint.kStroke_Style,StrokeWidth=3,AntiAlias=True))
    c.restore()
pane(24,196,104,104); pane(144,196,492,104); pane(652,196,104,104)
out.makeImageSnapshot().save('/home/claude/glass-preview.png',skia.kPNG)
