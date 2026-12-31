"""The actors: Kokoro cut in three, so every line can be directed (melody, energy, timing, stress), then checked."""
import os, re, numpy as np, onnxruntime as ort
from speak import TK, sounds
D=os.environ.get("VOICE_DIR","/tmp/voice")+"/model/"; SR=24000; HOP=600
_so=ort.SessionOptions(); _so.intra_op_num_threads=int(os.environ.get("CORES","2")); _so.log_severity_level=3
S={k:ort.InferenceSession(f"{D}{k}.onnx",_so,providers=['CPUExecutionProvider']) for k in 'abc'}; V=np.load(D+"voices-v1.0.bin"); V={k:V[k] for k in V.files}
def style(mix,n):
    if isinstance(mix,str): mix={mix:1.}
    w=sum(mix.values()); return sum(V[k][min(n,509)]*(x/w) for k,x in mix.items()).astype(np.float32)
def say(text,timbre,prosody=None,speed=1.,pitch=0.,rng=1.,effort=0.,drawl=1.28,tail=1.,exag=1.,lang="en",stress=1.,idx=None,seed=0,slope=0.,ph=None):
    words=ph or sounds(text,lang); seq=[]; own=[]
    for i,(w,p,st,dr,sp) in enumerate(words):
        if p=='|':
            if seq and seq[-1] not in ',.;:!?…—' and ''.join(seq[-2:]).strip()[-1:] not in ',.;:!?…—': seq.append(','); own.append(i); seq.append(' '); own.append(i)
            continue
        for c in p: seq.append(c); own.append(i)
        if sp and i<len(words)-1: seq.append(' '); own.append(i)
    keep=[(c,o,TK.vocab[c]) for c,o in zip(seq,own) if c in TK.vocab]; ids=[k[2] for k in keep]; n=len(ids); tok=np.array([[0,*ids,0]],np.int64)
    st_t=style(timbre,n if idx is None else idx); st_p=style(prosody or timbre,n if idx is None else idx)
    if exag!=1: mean=np.mean([style({k:1.},n) for k in V],0); st_p=mean+(st_p-mean)*exag
    s=np.concatenate([st_t[:,:128],st_p[:,128:]],1).astype(np.float32)
    d,e,x=S['a'].run(None,{'tokens':tok,'style':s,'speed':np.array([1.],np.float32)}); d=d.ravel().astype(float)/speed
    vow=set('aeiouæɑɐɒɔəɛɜɝɞɪʊʌᵻɚAIOWYᵊøœyɯ')
    for j,(c,o,_) in enumerate(keep):
        w,p,st,dr,sp=words[o]
        if st and c in vow: d[j+1]*=1+.22*st*stress
        elif st and c not in ' ,.;:!?…—': d[j+1]*=1+.10*st*stress
        if dr and c in vow: d[j+1]*=drawl**dr
        if c in ',;' : d[j+1]*=tail
        if p=='|' : d[j+1]*=1.6
    d[-1]=min(max(d[-1],3),10); r=np.maximum(1,np.round(d)); er=0.
    for j in range(len(d)): k=d[j]+er; r[j]=max(1,round(k)); er=np.clip(k-r[j],-1,1)
    r=r.astype(np.float32); rr=r[None]; asr,f0,N=S['b'].run(None,{'/encoder/Clip_output_0':rr,'/encoder/Transpose_output_0':e,'/encoder/text_encoder/Transpose_2_output_0':x,'style':s})
    f=f0.ravel().astype(float); q=N.ravel().astype(float); v=f>45; T=len(f); end=np.cumsum(r)*2; beg=end-r*2; tt=np.arange(T)
    if v.any():
        lo=12*np.log2(np.maximum(f,1)/100); med=np.median(lo[v]); bump=np.zeros(T); nb=np.zeros(T)
        for i,(w,p,st,dr,sp) in enumerate(words):
            if not st: continue
            js=[j+1 for j,k in enumerate(keep) if k[1]==i and k[0] in vow]
            if not js: continue
            c=(beg[js[0]]+end[js[-1]])/2; wd=max(5,(end[js[-1]]-beg[js[0]])*.75); g=np.exp(-.5*((tt-c)/wd)**2); bump+=g*2.6*st*stress; nb+=g*.55*st*stress
        l2=med+(lo-med)*rng+pitch+bump+slope*(tt/T-.5); f2=np.where(v,100*2**(l2/12),f); f=np.clip(f2,-5,480); q=q+np.where(q>0,effort,effort*.35)+nb
    au=S['c'].run(None,{'/encoder/MatMul_1_output_0':asr,'/encoder/Reshape_output_0':f[None].astype(np.float32),'/encoder/Reshape_1_output_0':q[None].astype(np.float32),'style':s})[0].ravel()
    t=np.r_[0,np.cumsum(r)]*HOP/SR; ph_=[(keep[j][0],t[j+1],t[j+2],keep[j][1]) for j in range(n)]
    pz=set(' ,.;:!?…—"“”()'); return dict(a=au,ph=ph_,words=[(w[0],min([x[1] for x in ph_ if x[3]==i and x[0] not in pz],default=0),max([x[2] for x in ph_ if x[3]==i and x[0] not in pz],default=0)) for i,w in enumerate(words) if w[1]!='|' and any(c not in pz for c in w[1])],f0=f,N=q)
