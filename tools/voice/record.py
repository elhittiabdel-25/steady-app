"""Records every line the characters say, with free voices (Kokoro, Apache 2.0) directed line by line.
python3 record.py <out folder> [part] [parts]      only what isn't recorded yet
Each line is spoken in its mood, listened to by two speech recognisers and a quality meter, and spoken again when something is off.
The key of a line must match Speaker.clipKey in the app."""
import sys, os, re, json, glob, hashlib, subprocess, time, numpy as np
ROOT=os.path.dirname(os.path.abspath(__file__)); APP=os.path.join(ROOT,'..','..','app','src','main','assets'); PACE=.90; SR=24000
FACE=dict(neutral='neutral',happy='happy',thinking='thinking',angry='angry',worried='worried',smug='smug',sad='sad',surprised='surprised')
SHORT={'CRM','HR','SMS','SUV','AI','TV','DELE','PDF','VIP','OK','IT','CV','UK','US','EU','GPS','DM','DJ','B','A','I','ID','PIN','ATM','KPI','CEO','OMG','RF','LOL','DNS','URL'}
_r=np.random.default_rng(5); _t=np.arange(int(.20*SR))/SR; ROOM=_r.normal(size=len(_t))*np.exp(-_t*32)*(_t>.006); ROOM=np.convolve(ROOM,np.ones(5)/5,'same'); ROOM/=np.sqrt((ROOM**2).sum())   # a small furnished room, barely there
def key_of(who,text): return hashlib.sha1(f"{who}\n{text}".encode()).hexdigest()[:16]
def quoted(t): return ' '.join(re.findall(r'"([^"]+)"',t))
def lines():
    """{(who, text): mood}, in the order of the story"""
    L={}
    if os.environ.get('LINES'): return {(d['who'],d['text']):(d['mood'],d['k']) for d in json.load(open(os.environ['LINES']))}   # a list of its own: tools/game/lines.py
    def put(who,text,mood,k=1.):
        if re.sub(r"\([^)]*\)","",text).strip(' .,!?…"') and (who,text) not in L: L[(who,text)]=(mood,k)
    for f in sorted(glob.glob(os.path.join(APP,'mind','*.json'))):
        ep=json.load(open(f))
        def film(o):
            if isinstance(o,dict):
                if 'shot' in o and o.get('who'):
                    face=next((c.get('face') for c in o.get('chars',[]) if c.get('who')==o['who']),None) or 'neutral'
                    for v in o.get('text',[]): put(o['who'],v['text'],'low' if o.get('thought') and face in('sad','worried') else 'thinking' if o.get('thought') else FACE.get(face,'neutral'))
                for v in o.values(): film(v)
            elif isinstance(o,list):
                for v in o: film(v)
        film(ep.get('film'))
        for s in ep['scenes']:
            film(s.get('film'))
            for b in s.get('talk',[]):
                last=[c.get('face') for p in s.get('panels',[]) for c in p.get('chars',[]) if c.get('who')==b['who']]
                for v in b['line']: put(b['who'],v['text'],FACE.get(last[-1] if last else 'neutral','neutral'),.8)
                for r in b['replies']:
                    t=quoted(r['text']); tr=sum((r.get('trust') or {}).values())
                    if t: put('you',t,*(('annoyed',.8) if tr<0 else ('low',.7) if r.get('face')=='sad' else ('happy',.6) if r.get('face')=='happy' or tr>0 else ('neutral',1.)))
                    if r.get('answer'): put(b['who'],r['answer'],FACE.get(r.get('face') or (last[-1] if last else 'neutral'),'neutral'))
    return L
def direct(t,mood):
    """stress marks from the way it is written"""
    return ' '.join('**'+re.sub(r"([A-Z]{2,})",lambda m:m[1].lower(),w)+'**' if re.sub(r"[^A-Z]","",w)==re.sub(r"[^A-Za-z]","",w) and len(re.sub(r"[^A-Z]","",w))>1 and re.sub(r"[^A-Z]","",w) not in SHORT else w for w in t.split())
def mouth(o,fps=15):
    """when the mouth is open, fifteen times a second, as hexadecimal"""
    n=int(np.ceil(len(o['a'])/SR*fps)); e=np.array([np.sqrt(np.mean(o['a'][int(i*SR/fps):int((i+1)*SR/fps)]**2)+1e-12) for i in range(n)]); m=e>np.percentile(e,95)*.30
    for p,a,b,_ in o['ph']:
        i,j=int(round(a*fps)),int(round(b*fps))
        if p in 'pbmfv' and 0<=i<n: m[max(0,i):max(i+1,min(n,j))]=0
        elif p in ' ,.;:!?' and b-a>.10: m[max(0,i):min(n,j)]=0
    for i in range(1,n-1):   # it never flickers for a single picture inside a word
        if m[i-1] and m[i+1] and not m[i] and e[i]>np.percentile(e,95)*.55: m[i]=1
    # long vowels: the mouth closes a little now and then, like the drawings in films
    r=0
    for i in range(n):
        r=r+1 if m[i] else 0
        if r==4: m[i]=0; r=0
    b=''.join('1' if x else '0' for x in m); b+='0'*(-len(b)%4); return ''.join('%x'%int(b[i:i+4],2) for i in range(0,len(b),4))
FRENCH={"Oui, oui, euh...","Simple, oui. Je veux être précis.","J'aimerais ajouter quelque chose, si vous permettez."}
def one(who,text,mood,k,out,extra=0):
    """records one line, up to five times, and keeps the clearest"""
    import cast, critic as C, moods, speak
    key=key_of(who,text); w=who if who in cast.P else 'nadia'; lang='fr-fr' if text in FRENCH else cast.P[w].get('lang','en'); r=np.random.default_rng(int(key[:8],16)+extra); best=None
    for a in range(5):
        z=0 if a==0 and not extra else 1; d=dict(speed=PACE*(1+.035*r.normal()*(1+z)-(.05 if a>2 else 0)),pitch=.35*r.normal(),rng=1+.06*r.normal(),stress=1.)
        if a or extra: d['idx']=int(r.choice([24,40,60,90]))
        try: o=cast.line(dict(cast.P[w],lang=lang),direct(text,mood),mood,k=k*(1. if a<3 else .6),**d)
        except Exception as ex: print('!!',who,text,repr(ex)[:200],flush=True); continue
        q=C.quality(o['a'])[0]; e,h=C.heard(speak.tidy(text),o['a']) if lang=='en' else (0.,''); sc=-min(e,1.5)*2+min(q,3.6)-(0 if len(o['a'])/SR>.18 else 2)
        if best is None or sc>best[0]: best=(sc,o,e,q,h,a)
        if e<=.10 and q>3.25: break
    if best is None: return key,None
    sc,o,e,q,h,a=best; lv=moods.M[mood][5]*k; x=o['a']*10**(-lv*.5/20); x=x+.08*np.convolve(x,ROOM)[:len(x)]; x=np.clip(x*1.9,-1,1); pre=.30 if text.lstrip('(').startswith('...') else .02; x=np.concatenate([np.zeros(int(pre*SR)),x,np.zeros(int(.05*SR))])
    subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libopus','-b:a','22k','-application','voip','-frame_duration','60','-vbr','on',os.path.join(out,key+'.ogg')],input=x.astype('<f4').tobytes()); o['a']=x; o['ph']=[(s,b+pre,c+pre,i) for s,b,c,i in o['ph']]
    return key,dict(who=who,text=text,mood=mood,sec=round(len(x)/SR,2),mouth=mouth(o),err=round(float(e),2),q=round(float(q),2),heard=h if e>.1 else '',tries=a+1)
def main(out,part=0,parts=1):
    os.makedirs(out,exist_ok=True); L=lines(); done={}; J=os.path.join(out,f'info_{part}.json')
    if os.path.exists(J): done=json.load(open(J))
    V=os.path.join(APP,'voice','voices.json'); have=set(json.load(open(V))) if os.path.exists(V) else set(); only=[w for w in os.environ.get('WHO','').split(',') if w]   # WHO=hamza,you records these two again
    L={k:v for k,v in L.items() if (k[0] in only if only else key_of(*k) not in have)}
    todo=[(k,v) for k,v in sorted(L.items(),key=lambda x:key_of(*x[0])) if int(key_of(*k),16)%parts==part and key_of(*k) not in done]; print(len(L),'lines,',len(todo),'here,',sum(len(t) for (_,t),_ in todo),'characters',flush=True); t0=time.time(); bad=0; sec=0
    for n,((who,text),(mood,k)) in enumerate(todo):
        key,v=one(who,text,mood,k,out)
        if v is None: continue
        done[key]=v; sec+=v['sec']; bad+=v['err']>.25
        if n%20==19 or n==len(todo)-1: json.dump(done,open(J,'w'),ensure_ascii=False,indent=0); print(n+1,'of',len(todo),f'{sec/60:.1f} min of speech in {(time.time()-t0)/60:.1f} min, unsure {bad}',flush=True)
if __name__=='__main__': main(sys.argv[1],int(sys.argv[2]) if len(sys.argv)>2 else 0,int(sys.argv[3]) if len(sys.argv)>3 else 1)
