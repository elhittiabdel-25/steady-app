"""How a mood sounds: melody, pace and the colour of the voice (a raised voice is brighter and denser, a sad one darker and softer)."""
import numpy as np
from scipy import signal as sg
SR=24000
#          pitch  range speed  bright  drive  level(dB)  slope(st over the line)
M=dict(
 neutral =( .0, 1.00, 1.00,  0.,   .00,  0.,   0.),
 thinking=(-.3,  .95,  .95, -.5,   .00, -1.,  -.4),
 happy   =( 1.6, 1.18, 1.04, 1.5,  .05,  .5,   .5),
 smug    =(-.4, 1.15,  .95,  .5,   .03,  0.,  -.3),
 worried =( .9, 1.00,  .97, -.5,   .00, -.5,   .4),
 sad     =(-1.0, .78,  .89, -3.,   .00, -2.5, -.8),
 hurt    =( .3,  .90,  .91, -1.5,  .00, -1.5, -.6),
 surprised=(2.8, 1.35, 1.03, 2.,   .05,  1.,  1.2),
 annoyed =( 1.0, 1.10, 1.05, 2.,   .12,  .5,   0.),
 angry   =( 2.4, 1.22, 1.08, 4.,   .25,  2.,  -.5),
 furious =( 4.0, 1.32, 1.12, 6.,   .45,  3.5, -.5),
 cold    =(-.8,  .72,  .97,  1.,   .05, -.5,  -.5),
 low     =(-1.2, .80,  .92, -2.,   .00, -3.,  -.6))
def shelf(f0,db,hi=True,q=.7):
    A=10**(db/40); w=2*np.pi*f0/SR; c,s=np.cos(w),np.sin(w); al=s/2*np.sqrt((A+1/A)*(1/q-1)+2); r=2*np.sqrt(A)*al; k=1 if hi else -1
    b=[A*((A+1)+k*(A-1)*c+r),-2*k*A*((A-1)+k*(A+1)*c),A*((A+1)+k*(A-1)*c-r)]; a=[(A+1)-k*(A-1)*c+r,2*k*((A-1)-k*(A+1)*c),(A+1)-k*(A-1)*c-r]; return np.array(b)/a[0],np.array(a)/a[0]
def peak(f0,db,q=1.):
    A=10**(db/40); w=2*np.pi*f0/SR; al=np.sin(w)/2/q; b=[1+al*A,-2*np.cos(w),1-al*A]; a=[1+al/A,-2*np.cos(w),1-al/A]; return np.array(b)/a[0],np.array(a)/a[0]
def comp(x,th=-24.,ratio=2.5,att=.004,rel=.09,knee=6.):
    e=np.abs(x); n=int(SR*.0025); e=np.sqrt(np.convolve(x**2,np.ones(n)/n,'same')+1e-12); db=20*np.log10(e); o=np.maximum(0,db-th); g=-(o*(1-1/ratio)); ka,kr=np.exp(-1/(SR*att)),np.exp(-1/(SR*rel)); y=np.empty_like(g); s=0.
    for i in range(0,len(g),12):
        v=g[i]; k=ka**12 if v<s else kr**12; s=v+(s-v)*k; y[i:i+12]=s
    return x*10**(y/20)
def colour(a,mood,body=0.,air=0.):
    """raw voice -> the voice in that mood, at a steady speech level. body: chest (low mids), air: brightness of the person"""
    p,r,s,br,dv,lv,sl=M[mood] if isinstance(mood,str) else mood; x=np.asarray(a,float); x=sg.sosfilt(sg.butter(2,75,'hp',fs=SR,output='sos'),x)
    for (b,aa) in ([shelf(1700,br+air)] if abs(br+air)>.05 else [])+([peak(2900,br*.45,.9)] if br>1 else [])+([shelf(260,body-max(0,br)*.35,False)] if abs(body-max(0,br)*.35)>.05 else []): x=sg.lfilter(b,aa,x)
    x=x/max(1e-6,np.sqrt(np.mean(x[np.abs(x)>.01]**2)))*.11; x=comp(x)
    if dv: g=1+3.2*dv; x=(1-dv*.55)*x+dv*.55*np.tanh(x*g*2.2)/(g*1.15)
    b,aa=shelf(9000,-1.5); x=sg.lfilter(b,aa,x); rms=np.sqrt(np.mean(x[np.abs(x)>.01]**2)); return x/rms*.10*10**(lv/20)
def trim(a,ph=None,pad=.03,th=.006):
    """without the silence around"""
    e=np.convolve(np.abs(a),np.ones(240)/240,'same'); i=np.nonzero(e>th*np.abs(a).max()/.5)[0]; s=max(0,i[0]-int(pad*SR)); e_=min(len(a),i[-1]+int(pad*2*SR)); y=a[s:e_].copy(); n=min(len(y)//4,120); y[:n]*=np.linspace(0,1,n); y[-n*2:]*=np.linspace(1,0,n*2); return y,s/SR
