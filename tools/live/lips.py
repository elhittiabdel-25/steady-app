"""When every sound of every recorded line happens, so that mouths follow the voices: lips.py -> assets/live/lips.bin
Only the part of the voice that decides how long each sound lasts is run again (with the same settings as record.py), then laid over the recording."""
import sys, os, json, struct, subprocess, numpy as np
R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','voice'); sys.path.insert(0,R)
import record as rec, kok, cast, moods, speak
from record import SR, PACE
OUT=os.path.join(rec.APP,'live','lips.bin'); VOI=os.environ.get('VOI') or os.path.join(rec.APP,'voice')
# the order is the same in Act.kt (MOUTHS)
IDS=['-','ɑ','æ','ʌ','ə','ɛ','ɜ','ɔ','o','ɪ','i','ʊ','u','A','I','O','W','Y','p','f','w','j','θ','t','l','s','ʃ','k','ɹ','h']
SAME={'a':'ɑ','ᵊ':'ə','ɐ':'ə','e':'ɛ','ᵻ':'ɪ','b':'p','m':'p','v':'f','ð':'θ','d':'t','n':'t','ɾ':'t','T':'t','z':'s','ʒ':'ʃ','ʧ':'ʃ','ʤ':'ʃ','ɡ':'k','g':'k','ŋ':'k','r':'ɹ','ʁ':'k','ø':'ɜ','œ':'ɜ','y':'u','ɥ':'w','ɲ':'j','x':'k','β':'w','ɣ':'k','ʎ':'j','ɒ':'ɑ','ʝ':'j','ɕ':'ʃ','ɟ':'k','c':'k','q':'k'}
VOW=set('ɑæʌəɛɜɔoɪiʊuAIOWY')
_say=kok.say
def timing(text,timbre,prosody=None,speed=1.,lang='en',stress=1.,idx=None,drawl=1.28,tail=1.,exag=1.,ph=None,**k):
    """the first third of kok.say: how long each sound lasts"""
    from speak import TK, sounds
    words=ph or sounds(text,lang); seq=[]; own=[]
    for i,(w,p,st,dr,sp) in enumerate(words):
        if p=='|':
            if seq and seq[-1] not in ',.;:!?…—' and ''.join(seq[-2:]).strip()[-1:] not in ',.;:!?…—': seq.append(','); own.append(i); seq.append(' '); own.append(i)
            continue
        for c in p: seq.append(c); own.append(i)
        if sp and i<len(words)-1: seq.append(' '); own.append(i)
    keep=[(c,o,TK.vocab[c]) for c,o in zip(seq,own) if c in TK.vocab]; ids=[k_[2] for k_ in keep]; n=len(ids); tok=np.array([[0,*ids,0]],np.int64)
    st_t=kok.style(timbre,n if idx is None else idx); st_p=kok.style(prosody or timbre,n if idx is None else idx); s=np.concatenate([st_t[:,:128],st_p[:,128:]],1).astype(np.float32)
    d,e,x=kok.S['a'].run(None,{'tokens':tok,'style':s,'speed':np.array([1.],np.float32)}); d=d.ravel().astype(float)/speed; vow=set('aeiouæɑɐɒɔəɛɜɝɞɪʊʌᵻɚAIOWYᵊøœyɯ')
    for j,(c,o,_) in enumerate(keep):
        w,p,st,dr,sp=words[o]
        if st and c in vow: d[j+1]*=1+.22*st*stress
        elif st and c not in ' ,.;:!?…—': d[j+1]*=1+.10*st*stress
        if dr and c in vow: d[j+1]*=drawl**dr
        if p=='|': d[j+1]*=1.6
    d[-1]=min(max(d[-1],3),10); r=np.maximum(1,np.round(d)); er=0.
    for j in range(len(d)): k_=d[j]+er; r[j]=max(1,round(k_)); er=np.clip(k_-r[j],-1,1)
    t=np.r_[0,np.cumsum(r)]*kok.HOP/SR; return [(keep[j][0],t[j+1],t[j+2]) for j in range(n)],t[-1]
def settings(who,text,mood,k,tries,extra=0):
    key=rec.key_of(who,text); w=who if who in cast.P else 'nadia'; lang='fr-fr' if text in rec.FRENCH else cast.P[w].get('lang','en'); r=np.random.default_rng(int(key[:8],16)+extra)
    for a in range(tries):
        z=0 if a==0 and not extra else 1; d=dict(speed=PACE*(1+.035*r.normal()*(1+z)-(.05 if a>2 else 0))); r.normal(); r.normal()
        if a or extra: d['idx']=int(r.choice([24,40,60,90]))
    c=dict(cast.P[w],lang=lang); p,_,s,*_=moods.M[mood]; kk=k*(1. if tries-1<3 else .6)
    return dict(text=rec.direct(text,mood),timbre=c['t'],prosody=c.get('p'),lang=lang,speed=c.get('speed',1)*(1+(s-1)*kk)*d['speed'],idx=d.get('idx'))
def env(key,fr=100):
    b=subprocess.run(['ffmpeg','-loglevel','error','-i',os.path.join(VOI,key+'.ogg'),'-f','f32le','-ar','24000','-ac','1','-'],capture_output=True).stdout; y=np.frombuffer(b,'<f4'); h=SR//fr; n=len(y)//h; return np.sqrt((y[:n*h].reshape(n,h)**2).mean(1)+1e-12)
def level(p):
    """how loud a sound usually is"""
    q=SAME.get(p,p)
    if q in VOW: return 1.
    return .55 if p in 'mnŋ' else {'t':.12,'p':.12,'k':.12,'s':.30,'ʃ':.30,'f':.15,'θ':.2,'h':.25,'w':.7,'j':.7,'l':.7,'ɹ':.7}.get(q,0.)
def fit(ph,e,fr=100):
    """how far into the recording the first sound begins: the shift for which loud and quiet fall into place (the voice is always about 50 ms ahead of its own plan)"""
    n=len(e); x=np.clip(e/np.percentile(e,92),0,1.2)**.5; X=x-x.mean(); X/=np.linalg.norm(X)+1e-9; P=[]; hold=None
    for p,a,b in ph:
        if p in 'ˈˌ': hold=a; continue
        P.append((p,a if hold is None else hold,b)); hold=None
    T=int(P[-1][2]*fr)+2; m=np.zeros(T)
    for p,a,b in P: m[int(a*fr):int(b*fr)]=level(p)
    m=np.convolve(m,np.ones(5)/5,'same'); best=None
    for s in range(-int(.55*fr),int(.40*fr)):
        y=np.zeros(n); a,b=max(0,s),min(n,s+T)
        if b-a<min(n,T)*.55: continue
        y[a:b]=m[a-s:b-s]; Y=y-y.mean(); q=float(Y@X/(np.linalg.norm(Y)+1e-9))
        if best is None or q>best[0]: best=(q,s/fr)
    return best
def known():
    """which attempt of record.py was kept, where that is known"""
    import glob; D={}
    for f in glob.glob(os.environ.get('CLIPS','/tmp')+'/*/info_*.json'):
        for k,v in json.load(open(f)).items(): D.setdefault(k,[]).append((v['sec'],v.get('tries')))
    return D
def main():
    T=known()
    J=json.load(open(os.environ.get('RECORDED') or os.path.join(R,'recorded.json'))); L=rec.lines(); mood={rec.key_of(*k):v for k,v in L.items()}; out=[]; odd=[]; part,parts=(int(x) for x in os.environ.get('PART','0/1').split('/')); done={}; keys=[k for k in sorted(J) if not os.environ.get('KEYS') or k in os.environ['KEYS'].split(',')]   # KEYS=… only these lines
    for n,key in enumerate(keys):
        if n%parts!=part: continue
        v=J[key]; md,k=mood.get(key,(v['mood'],1.)); e=env(key); want=len(e)/100; ok=None
        first=next((t for s_,t in T.get(key,[]) if abs(s_-v['sec'])<.006),None)
        if first: ph,tot=timing(**settings(v['who'],v['text'],md,k,first,0)); q=fit(ph,e); ok=(q[0],q[1],ph,0,first) if q else None
        if ok is None or ok[0]<.33:
            # not known which attempt it was: the plan, stretched until it lies on the recording
            c=settings(v['who'],v['text'],md,k,1,0)
            for ix in (None,40,90):
                ph0,_=timing(**dict(c,idx=ix))
                for z in np.arange(.80,1.24,.03):
                    ph=[(p,a_*z,b_*z) for p,a_,b_ in ph0]; q=fit(ph,e)
                    if q and (ok is None or q[0]>ok[0]): ok=(q[0],q[1],ph,round(float(z),2),ix)
        if ok is None: ph,tot=timing(**settings(v['who'],v['text'],md,k,1,0)); s=(want-.1)/tot; ph=[(p,a*s,b*s) for p,a,b in ph]; ok=(0.,.02,ph,-1,0)
        if ok[0]<.40: odd.append((key,round(ok[0],2),ok[3],v['text'][:50]))
        P=[]; hold=None; sh=ok[1]; top=np.percentile(e,92)
        for p,a,b in ok[2]:
            if p in 'ˈˌ': hold=(a,p=='ˈ'); continue
            q=SAME.get(p,p); 
            if p in 'ːʲʰ̃ˑ' and P: P[-1][2]=b; continue
            a0=a if hold is None else hold[0]; i=IDS.index(q) if q in IDS else 0; P.append([i,a0,b,hold is not None and hold[1]]); hold=None
        w=[]; 
        for i,a,b,st in P:
            if w and i==0 and w[-1][0]==0: w[-1][2]=b; continue
            w.append([i,a,b,st])
        while w and w[0][0]==0: w.pop(0)
        while w and w[-1][0]==0: w.pop()
        loud=[int(np.clip(np.mean(e[max(0,int((a+sh)*100)):max(1,int((b+sh)*100)+1)])/top if int((a+sh)*100)<len(e) else 0,0,1.55)*160) for i,a,b,st in w]
        t0=max(0.,w[0][1]+sh); done[key]=(round(t0*100),[(i|(128 if st else 0),max(1,min(255,round((b-a)*100))),l) for (i,a,b,st),l in zip(w,loud)])
        if len(done)%100==0: print(len(done),'odd',len(odd),flush=True)
    import pickle; pickle.dump(done,open(f'/tmp/lips_{part}.pkl','wb')); print('done',len(done),'odd',len(odd)); [print(o) for o in odd[:60]]
def join(parts):
    import pickle; D={}; [D.update(pickle.load(open(f'/tmp/lips_{p}.pkl','rb'))) for p in range(parts)]; ks=sorted(D); A=bytearray(); H=bytearray()
    for k in ks: t,p=D[k]; H+=bytes.fromhex(k)+struct.pack('<HH',t,len(p))
    for f in range(3):
        for k in ks: A+=bytes(x[f] for x in D[k][1])
    open(OUT,'wb').write(b'LIPS'+struct.pack('<I',len(ks))+bytes(H)+bytes(A)); print(len(ks),'lines',len(A)//3,'sounds',os.path.getsize(OUT))
if __name__=='__main__': join(int(sys.argv[2])) if len(sys.argv)>1 and sys.argv[1]=='join' else main()
