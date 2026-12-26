"""Puts the recorded Arabic lines into the app: voices, the times the mouth is open (comic pictures) and the shapes of the lips (3D films).
  collect.py <folder with info_*.json and *.ogg> [more folders]        -> assets/ar/voice/*.ogg, voices.json, assets/ar/live/lips.bin, recorded.json
The recorder noted when each letter is heard. Arabic is written without its short vowels, so the time between two consonants is given to one."""
import sys,os,re,json,glob,shutil,struct,subprocess,numpy as np
H=os.path.dirname(os.path.abspath(__file__)); APP=os.path.join(H,'..','..','app','src','main','assets'); AR=os.path.join(APP,'ar')
# the order is the same in Act.kt (MOUTHS) and tools/live/lips.py
IDS=['-','ɑ','æ','ʌ','ə','ɛ','ɜ','ɔ','o','ɪ','i','ʊ','u','A','I','O','W','Y','p','f','w','j','θ','t','l','s','ʃ','k','ɹ','h']; N={c:i for i,c in enumerate(IDS)}
CON={**dict.fromkeys('بم','p'),'ف':'f',**dict.fromkeys('تدنطض','t'),**dict.fromkeys('ثذظ','θ'),**dict.fromkeys('سزص','s'),**dict.fromkeys('شج','ʃ'),'ل':'l','ر':'ɹ',**dict.fromkeys('كقغخ','k'),**dict.fromkeys('هحعءأإؤئ','h')}
DEEP=set('طضصظقخغرع')   # after these an a is darker
LAT={**dict.fromkeys('BMP','p'),**dict.fromkeys('FV','f'),**dict.fromkeys('TDN','t'),**dict.fromkeys('SZCX','s'),'L':'l','R':'ɹ',**dict.fromkeys('KGQ','k'),'H':'h','J':'ʃ','W':'w','Y':'j','A':'æ','E':'ɛ','I':'ɪ','O':'o','U':'u'}
def env(f,fr=100):
    b=subprocess.run(['ffmpeg','-loglevel','error','-i',f,'-f','f32le','-ar','24000','-ac','1','-'],capture_output=True).stdout; y=np.frombuffer(b,'<f4'); h=24000//fr; n=len(y)//h; return np.sqrt((y[:n*h].reshape(n,h)**2).mean(1)+1e-12)
def sounds(ph,sec):
    """[mouth, start, end, strong] from the letters and when they are heard"""
    W=[[]]
    for c,t in ph:
        if c in ' |': W.append([]); continue
        W[-1].append((c,t))
    W=[w for w in W if w]; out=[]
    for wi,w in enumerate(W):
        nxt=W[wi+1][0][1]-.03 if wi+1<len(W) else sec
        for i,(c,t) in enumerate(w):
            a=t-.03; b=w[i+1][1]-.03 if i+1<len(w) else min(nxt,a+.24); b=max(b,a+.02); p=w[i-1][0] if i else None; q=w[i+1][0] if i+1<len(w) else None; last=q is None; deep=p in DEEP or q in DEEP
            if c.upper() in LAT and c.isascii():
                s=LAT[c.upper()]; out.append([s,a,b,s in'æɛɪou' and b-a>.09]); continue
            v=None
            if c in 'اىآ': v='ɑ' if deep else 'æ'
            elif c=='ة': v='æ'
            elif c=='و' and i and (last or q not in 'اوية'): v='u'
            elif c=='ي' and i and (last or q not in 'اوية'): v='i'
            if c=='آ' : out.append(['h',a,min(b,a+.03),False]); a=min(b,a+.03)
            if v: out.append([v,a,b,b-a>.10]); continue
            s={'و':'w','ي':'j'}.get(c) or CON.get(c)
            if s is None: continue
            k=min(b,a+(.085 if s in'sʃ' else .07)); out.append([s,a,k,False])
            # a short vowel fills the time to the next consonant; at the end of a word the voice usually rests on the consonant
            if b-k>.035 and q not in('ا','ى','و','ي','ة') and not(last and nxt-a>.30): out.append(['ɪ' if c=='إ' else 'ʌ' if deep or c in DEEP else 'ə',k,b,False])
        if wi+1<len(W) and out and nxt-out[-1][2]>.09: out.append(['-',out[-1][2],nxt,False])
    return out
VOW=set('ɑæʌəɛɜɔoɪiʊuAIOWY'); LOUD=dict(t=.12,p=.12,k=.12,s=.30,f=.15,h=.35,w=.7,j=.7,l=.7); LOUD.update({'ʃ':.30,'θ':.2,'ɹ':.7,'-':0.})
def settle(S,e,fr=100):
    """the small shift for which loud and quiet fall into place"""
    x=np.clip(e/np.percentile(e,92),0,1.2)**.5; x=x-x.mean(); x/=np.linalg.norm(x)+1e-9; m=np.zeros(len(e)+60)
    for s,a,b,_ in S: m[max(0,int(a*fr))+30:max(0,int(b*fr))+30]=1. if s in VOW else LOUD.get(s,.3)
    m=np.convolve(m,np.ones(5)/5,'same'); best=(-9,0.)
    for d in range(-9,10):
        y=m[30-d:30-d+len(e)]; y=y-y.mean(); q=float(y@x/(np.linalg.norm(y)+1e-9))-abs(d)*.004
        if q>best[0]: best=(q,d/fr)
    return best
def mouth(S,e,fps=15):
    """when the mouth is open, fifteen times a second, as hexadecimal"""
    n=int(np.ceil(len(e)/100*fps)); g=np.array([e[int(i*100/fps):max(int(i*100/fps)+1,int((i+1)*100/fps))].mean() for i in range(n)]); m=g>np.percentile(g,95)*.30
    for s,a,b,_ in S:
        i,j=int(round(a*fps)),int(round(b*fps))
        if s in'pf' and 0<=i<n: m[i]=0
        elif s=='-' and b-a>.10: m[max(0,i):min(n,j)]=0
    for i in range(1,n-1):
        if m[i-1] and m[i+1] and not m[i] and g[i]>np.percentile(g,95)*.55: m[i]=1
    r=0
    for i in range(n):
        r=r+1 if m[i] else 0
        if r==4: m[i]=0; r=0
    b=''.join('1' if x else '0' for x in m); b+='0'*(-len(b)%4); return ''.join('%x'%int(b[i:i+4],2) for i in range(0,len(b),4))
def pack(S,e,d):
    top=np.percentile(e,92); w=[]
    for s,a,b,st in S:
        if w and s=='-' and w[-1][0]=='-': w[-1][2]=b; continue
        w.append([s,a+d,b+d,st])
    while w and w[0][0]=='-': w.pop(0)
    while w and w[-1][0]=='-': w.pop()
    # every sound begins where the one before it ends
    for i in range(1,len(w)): w[i-1][2]=w[i][1]
    at=lambda a,b:float(np.mean(e[max(0,int(a*100)):max(1,int(b*100)+1)])) if int(a*100)<len(e) else 0.
    return round(max(0.,w[0][1])*100),[(N[s]|(128 if st else 0),max(1,min(255,round((b-a)*100))),int(np.clip(at(a,b)/top,0,1.55)*160)) for s,a,b,st in w]
_rec=None
def recorder():
    """record.py of this folder (tools/voice has a file of the same name)"""
    global _rec
    if _rec is None:
        import importlib.util as U; q=U.spec_from_file_location('ar_record',os.path.join(H,'record.py')); _rec=U.module_from_spec(q); q.loader.exec_module(_rec)
    return _rec
def tidy(f,v):
    """takes a stray sound off the ends of a recording; second result: what is wrong with it"""
    R=recorder(); x=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-ac','1','-ar',str(R.SR),'-f','f32le','-'],capture_output=True).stdout,'<f4').copy(); y,bad=R.clean(x,v['ph']); wrong=[]
    if bad: wrong.append('stray sound')
    if not v['ph']: wrong.append('no letters')
    lang='ar' if re.search('[\u0621-\u064A]',v['say']) else 'x'
    if lang=='ar':
        R.heard=lambda a,b,h=v['heard']:h; v['err']=R.cer(None,v['say'])[0]; n=len(R.norm(v['say']))
        if v['err']>max(.085,1.6/n): wrong.append('words')
    if v['voice']<(.30 if v['sec']<1.6 else .42): wrong.append('voice')
    if len(x)-len(y)>.10*R.SR:
        o=R.clean.start; y=np.r_[y,np.zeros(int(.05*R.SR),'float32')]; g=f+'.cut.ogg'
        subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(R.SR),'-ac','1','-i','-','-c:a','libopus','-b:a','30k','-application','audio','-frame_duration','60','-vbr','on',g],input=y.astype('<f4').tobytes(),check=True); v['ph']=[[c,round(t-o,3)] for c,t in v['ph']]; v['sec']=round(len(y)/R.SR,3); v['cut']=round((len(x)-len(y))/R.SR,2); return g,wrong
    return f,wrong
def main(dirs):
    """of several recordings of a line the best one is taken; what is not good enough goes into again.json and is left out of have.json, so the next run of the recorder says it again"""
    J={}; src={}; os.environ.setdefault('OUT','/tmp/rec'); sys.path.insert(0,H); import lines as L; want={l['key'] for l in L.lines()}; vo=os.path.join(AR,'voice'); os.makedirs(vo,exist_ok=True); os.makedirs(os.path.join(AR,'live'),exist_ok=True)
    for d in dirs:
        for f in sorted(glob.glob(os.path.join(d,'info_*.json'))):
            for k,v in json.load(open(f)).items():
                o=os.path.join(d,k+'.ogg')
                if k not in want or not os.path.exists(o): continue
                g,wrong=tidy(o,v); v['wrong']=wrong; mark=(len(wrong),v['err'],-v['voice'])
                if k not in J or mark<J[k][0]: J[k]=(mark,v); src[k]=g
    J={k:v for k,(m,v) in J.items()}
    for k in J: shutil.copy(src[k],os.path.join(vo,k+'.ogg'))
    rec=os.path.join(H,'recorded.json'); R=json.load(open(rec)) if os.path.exists(rec) else {}; R.update(J); R={k:v for k,v in R.items() if k in want and os.path.exists(os.path.join(vo,k+'.ogg'))}
    for f in glob.glob(os.path.join(vo,'*.ogg')):
        if os.path.basename(f)[:-4] not in R: os.remove(f)
    again={k:v['wrong'] for k,v in R.items() if v.get('wrong')}; json.dump(again,open(os.path.join(H,'again.json'),'w'),indent=0)
    M={}; P={}; low=[]
    for k,v in sorted(R.items()):
        e=env(os.path.join(vo,k+'.ogg')); S=sounds(v['ph'],v['sec'])
        if not S: low.append((k,'no letters',v['say'])); M[k]=mouth([],e); continue
        q,d=settle(S,e); M[k]=mouth([[s,a+d,b+d,t] for s,a,b,t in S],e); P[k]=pack(S,e,d)
        if q<.35: low.append((k,round(q,2),v['say'][:50]))
    json.dump(dict(sorted(M.items())),open(os.path.join(vo,'voices.json'),'w'),separators=(',',':')); json.dump(dict(sorted(R.items())),open(rec,'w'),ensure_ascii=False,indent=0)
    ks=sorted(P); A=bytearray(); B=bytearray()
    for k in ks: t,p=P[k]; B+=bytes.fromhex(k)+struct.pack('<HH',t,len(p))
    for f in range(3):
        for k in ks: A+=bytes(x[f] for x in P[k][1])
    open(os.path.join(AR,'live','lips.bin'),'wb').write(b'LIPS'+struct.pack('<I',len(ks))+bytes(B)+bytes(A))
    json.dump(sorted(k for k in R if k not in again),open(os.path.join(H,'have.json'),'w')); size=sum(os.path.getsize(f) for f in glob.glob(os.path.join(vo,'*.ogg')))
    print(len(again),'to be said again:',*[(v,R[k]['who'],R[k]['say'][:50],R[k]['heard'][:50]) for k,v in list(again.items())[:40]],sep='\n   '); print('shortened:',sum('cut' in v for v in R.values())); print(len(R),'of',len(want),'lines,',round(size/1e6,1),'MB,',len(ks),'with lips; loose fit:',len(low)); [print('  ',x) for x in low[:20]]
if __name__=='__main__': main(sys.argv[1:])
