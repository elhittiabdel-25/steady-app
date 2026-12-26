"""The Arabic version of the texts.
texts.py list <file> ...   the texts that still need Arabic, numbered, in the order of the story -> tools/arabic/work/<file>.list.json
texts.py take <file> ...   reads tools/arabic/work/<file>.txt ("12|...") into the memory tools/arabic/memory/<file>.json
texts.py build             writes the Arabic files of the app and says what is missing or suspicious
What is only a sum of other sentences is put together by the script. Amounts are written as in the original: "€17,400" becomes dirhams (x4)."""
import sys, os, re, json, glob
R=os.path.dirname(os.path.abspath(__file__)); A=os.path.join(R,'..','..','app','src','main','assets'); W=os.path.join(R,'work'); M=os.path.join(R,'memory'); os.makedirs(W,exist_ok=True); os.makedirs(M,exist_ok=True)
SKIP={'id','weather','bias','bg','shot','tr','grade','sfx','fx','kind','tag','type','ev','url','stat','score','key','next','who','face','props','look','x','y','pan','zoom','side','over','of','is','if','set','stats','trust','src','case','part','move','style','icon','app','from','to','amb','music'}
LATIN=re.compile(r'[A-Za-zÀ-ÿ]{2}|\b[ap]\.m\.')
def variants(t): return [v['text'] for v in t] if isinstance(t,list) and t and isinstance(t[0],dict) and 'text' in t[0] else [t] if isinstance(t,str) else list(t) if isinstance(t,list) else []
class Walk:
    """every text of an episode, in reading order, with a hint of what it is"""
    def __init__(s,ep): s.out=[]; s.ep=ep; s.episode(json.load(open(os.path.join(A,'mind',ep+'.json'))))
    def add(s,t,hint):
        if isinstance(t,str) and LATIN.search(t): s.out.append((t,hint))
    def rest(s,o,hint):
        if isinstance(o,dict):
            for k,v in o.items():
                if k not in SKIP: s.rest(v,hint)
        elif isinstance(o,list):
            for v in o: s.rest(v,hint)
        else: s.add(o,hint)
    def shots(s,l):
        for x in l or []:
            s.add(x.get('card'),'T')
            face=next((c.get('face') for c in x.get('chars',[]) if c.get('who')==x.get('who')),None)
            for t in variants(x.get('text',[])): s.add(t,('~' if x.get('thought') else '')+x['who']+(' '+face if face and face!='neutral' else '') if x.get('who') else 'N')
            s.rest(x.get('insert'),'I'); s.rest(x.get('because'),'B')
            for k,v in x.items():
                if k not in SKIP|{'card','text','insert','because','chars','secs'}: s.rest(v,'?'+k)
    def episode(s,e):
        s.add(e['title'],'TITLE'); s.rest(e.get('topic'),'TOPIC'); s.rest(e['intro'],'INTRO'); s.rest(e.get('teaser'),'TEASER')
        for x in e['stats']: s.add(x['name'],'STAT')
        for c in e['scenes']:
            f=c.get('film') or {}; s.out.append(('','== '+c['id'])); s.shots(f.get('open')); s.rest(c.get('because'),'B')
            for t in variants(c['text']): s.add(t,'SUM')
            for b in c.get('talk',[]):
                for t in variants(b['line']): s.add(t,b['who'])
                for r in b['replies']: s.add(r['text'],'you?'); s.add(r.get('answer'),b['who'])
            s.rest(c.get('game'),'GAME'); s.shots(f.get('pre')); h=c['choice']; s.add(h['prompt'],'ASK'); s.rest(h.get('timer'),'NOTE')
            for i,o in enumerate(h['options']):
                s.add(o['text'],'OPTION'); s.add(o.get('note'),'NOTE'); s.rest(o.get('lock'),'LOCK'); s.shots((f.get('outcomes') or [])[i] if i<len(f.get('outcomes') or []) else None)
                for t in variants(o['outcome']): s.add(t,'SUM')
                s.rest({k:v for k,v in o.items() if k not in('text','note','lock','outcome','panel')},'?o'); s.panel(o.get('panel'))
            for p in c.get('panels',[]): s.panel(p)
            d=c.get('debrief') or {}
            for k in ('title','body','research','better'): s.add(d.get(k),k)
            s.rest(d.get('bar'),'BAR'); s.rest({k:v for k,v in d.items() if k not in('title','body','research','better','bar','bias')},'?d')
        s.out.append(('','== ending'))
        for p in e['ending']: s.add(p['title'],'T'); [s.add(t,'END') for t in variants(p['text'])]
        s.shots((e.get('film') or {}).get('ending'))
        for c in e['cards']: s.out.append(('','== card')); s.add(c['title'],'CARD'); s.add(c.get('idea'),'idea'); s.rest(c.get('more'),'more'); s.add(c.get('keep'),'keep'); s.rest({k:v for k,v in c.items() if k not in('title','idea','more','keep','src')},'?c')
        for q in e['quiz']: s.out.append(('','== quiz')); s.add(q['q'],'Q'); s.rest(q['options'],'a'); s.add(q.get('why'),'why'); s.rest({k:v for k,v in q.items() if k not in('q','options','why')},'?q')
        done={'id','season','number','topic','title','intro','stats','scenes','ending','teaser','cards','quiz','film'}; s.rest({k:v for k,v in e.items() if k not in done},'?e')
    def panel(s,p):
        if p: s.add(p.get('caption'),'P'); s.add((p.get('say') or {}).get('text'),(p.get('say') or {}).get('who','?')); s.rest({k:v for k,v in p.items() if k not in('caption','say','chars')},'?p')
JOIN=re.compile(r'[\s"“”]*')
def pieces(t,known):
    """the text as a row of known sentences: [(gap, sentence)], or None"""
    best={0:[]}; order=sorted(known,key=len,reverse=True); n=len(t); at=[0]; seen=set()
    while at:
        i=at.pop()
        if i in seen: continue
        seen.add(i); g=JOIN.match(t,i).group(0); j=i+len(g)
        if j>=n: return best[i]+[(g,'')]
        for q in order:
            if t.startswith(q,j) and (j+len(q)==n or not t[j+len(q)].isalnum()) and j+len(q) not in best: best[j+len(q)]=best[i]+[(g,q)]; at.append(j+len(q))
    return None
def memory():
    m=words(False)
    for f in sorted(glob.glob(os.path.join(M,'*.json'))): m.update(json.load(open(f)))
    return m
def todo(ep):
    """(numbered list, sums): what I write, and what the script puts together"""
    m=memory(); w=Walk(ep) if ep!='cards' else None; own=[t for t,h in w.out if h!='SUM' and t]; seen=set(); L=[]; sums=0
    base=[t for t in dict.fromkeys(own) if len(t.split())>1 or len(t)>14]
    for t,h in w.out:
        if not t: L.append((None,h,'')); continue
        if t in seen or t in m: continue
        seen.add(t); others=[q for q in base if q!=t and len(q)<len(t)]
        p=pieces(t,others) if (h in('SUM','END','OPTION','P','B') or '"' in t) else None
        if p and len([q for _,q in p if q])>=1: sums+=1; continue
        L.append((len([1 for x in L if x[0] is not None])+1,h,t))
    return L,sums

AR=re.compile('[\u0621-\u064A]'); EASTERN=re.compile('[\u0660-\u0669\u06F0-\u06F9]')
LATIN_OK=re.compile(r"NovaTech|GreenCell|TradeMax|ShopNow|Muy|bien|Sigue|sigue|Lo siento|Mañana|PDF|xlsx|zip|https?|www|KPI|SQL|CRM|VIP|USB|GPS|QR|Wi-?Fi|DataNova|Excel|Slack|Teams|org|v\d|[A-Z]$")
def dirhams(n,comma=True):
    """12 -> 48 درهمًا"""
    x=round(n*4,2); w=f'{x:,.2f}'.rstrip('0').rstrip('.') if x!=int(x) else f'{int(x):,}' if comma else str(int(x)); k=int(x)%100
    return w+(' دراهم' if x==int(x) and 3<=k<=10 and (x<100 or k!=0) else ' درهمًا' if x==int(x) and 11<=k<=99 else ' درهم')
def money(t,comma=True):
    def f(m):
        n=float(m.group(2).replace(',','')); u=m.group(3) or ''; sg=m.group(1) or ''
        if u in('k','K'): x=n*4; return sg+(f'{x:,.1f}'.rstrip('0').rstrip('.'))+(' آلاف درهم' if x==int(x) and 3<=x<=10 else ' ألف درهم')
        if u in('m','M'): x=n*4; return sg+(f'{x:,.1f}'.rstrip('0').rstrip('.'))+(' ملايين درهم' if x==int(x) and 3<=x<=10 else ' مليون درهم')
        return sg+dirhams(n,comma)
    return re.sub(r'([-+−]?)€\s?(\d[\d,]*(?:\.\d+)?)([kKmM]\b)?',f,t)
def digits(t): return sorted(re.findall(r'\d+',re.sub(r'€\s?\d[\d,.]*','',t.replace(',',''))))
def check(en,ar):
    """what looks wrong in a translation"""
    w=[]
    if EASTERN.search(ar): w.append('Arabic-Indic digits')
    if en.count('|')!=ar.count('|'): w.append('"|" lost')
    if en.count('"')!=ar.count('"'): w.append(f'quotes {en.count(chr(34))} -> {ar.count(chr(34))}')
    if en.startswith('> ')!=ar.startswith('> '): w.append('"> "')
    if en.count('\n')!=ar.count('\n'): w.append('line breaks')
    if en.count('€')!=ar.count('€'): w.append(f'€ {en.count("€")} -> {ar.count("€")}')
    lat=[x for x in re.findall(r"[A-Za-zÀ-ÿ][A-Za-zÀ-ÿ'’.-]*",ar) if not LATIN_OK.match(x)]
    if lat: w.append('Latin: '+' '.join(lat[:5]))
    if AR.search(ar) is None and LATIN.search(en): w.append('no Arabic')
    a=digits(en); b=digits(ar)
    if a!=b: w.append(f'numbers {a} -> {b}')
    r=len(ar)/max(1,len(en))
    if len(en)>25 and not .45<r<1.35: w.append(f'length x{r:.2f}')
    return w
SAY=re.compile(r'\{([^{}=]*)=([^{}]*)\}')
def shown(t): return SAY.sub(r'\1',t)
def spoken(t): return SAY.sub(r'\2',t)
class Book:
    """English -> Arabic for one episode, also for texts that are put together from others"""
    def __init__(s,m,own): s.m=m; s.missing=[]; s.base=[t for t in dict.fromkeys(own) if (len(t.split())>1 or len(t)>14) and t in m]
    def get(s,t):
        if t in s.m: return s.m[t]
        p=pieces(t,[q for q in s.base if q!=t and len(q)<len(t)])
        if p and any(q for _,q in p): return ''.join(g+(s.m[q] if q else '') for g,q in p)
        s.missing.append(t); return t
def deeds():
    """what makes people act (Director.kt)"""
    k=open(os.path.join(A,'..','java','app','steady','mind','Director.kt')).read(); i=k.index('private val deeds'); i=i if i>0 else 0
    return [re.compile(x) for x in re.findall(r'Regex\("""(.+?)"""\)',k[i:k.index('fun deed(')])] or [re.compile(x.replace('\\\\','\\')) for x in re.findall(r'"((?:\\\\b|\().+?)"\s*(?:to|\)|,)',k[i:k.index('fun deed(')])]
SPOKEN={}   # how a line is said when it isn't said as it is written (numbers)
def translate(ep,m,D):
    e=json.load(open(os.path.join(A,'mind',ep+'.json'))); b=Book(m,[t for t,h in Walk(ep).out if t and h!='SUM'])
    def tr(t,comma=True):
        if isinstance(t,str) and LATIN.search(t):
            a=b.get(t); x=money(shown(a),comma)
            if '{' in a: SPOKEN[x]=spoken(a); SPOKEN.update({money(shown(q),comma):spoken(q) for q in re.findall(r'"([^"]+)"',a) if '{' in q})
            return x
        return money(t,comma) if isinstance(t,str) and '€' in t else t
    def walk(o,key=None):
        if isinstance(o,list): return [walk(x,key) for x in o]
        if not isinstance(o,dict): return tr(o) if key not in SKIP else o
        if o.get('type')=='gauge' and '€' in o.get('unit',''): # a guess in euros
            o=dict(o); k='k' in o['unit']; rest=o['unit'].replace('€','').replace('k','').strip()
            for f in('min','max','answer','tol'): o[f]*=4
            out={f:walk(x,f) for f,x in o.items() if f!='unit'}; out['unit']=('ألف درهم' if k else 'درهم')+(' '+b.get(rest) if rest else ''); return out
        if o.get('kind')=='bars': out={f:(x if f in SKIP else [tr(y,False) for y in x] if f=='lines' else walk(x,f)) for f,x in o.items()}; return out
        out={}
        for f,x in o.items(): out[f]=x if f in SKIP and f!='unit' else walk(x,f)
        return out
    def shots(src,dst):
        for x,y in zip(src or [],dst or []):
            for v,w in zip(x['text'],y['text']) if isinstance(x.get('text'),list) else []:
                if 'fx' in v: k=len(w['text'])/max(1,len(v['text'])); w['fx']=[[n,round(at*k)] for n,at in v['fx']]
                if any(r.search(v['text'].lower()) for r in D): w['en']=v['text']
    r=walk(e)
    for c,d in zip(e['scenes'],r['scenes']):
        f=c.get('film') or {}; g=d.get('film') or {}; shots(f.get('open'),g.get('open')); shots(f.get('pre'),g.get('pre'))
        for a_,b_ in zip(f.get('outcomes') or [],g.get('outcomes') or []): shots(a_,b_)
    shots((e.get('film') or {}).get('ending'),(r.get('film') or {}).get('ending'))
    return r,b.missing
def words(done=True):
    """words.txt -> {English: Arabic}"""
    m={}
    for l in open(os.path.join(R,'words.txt')):
        l=l.rstrip('\n')
        if not l or l.startswith('#') and ' = ' not in l or l.startswith('## ') or l.startswith('# The') or l.startswith('# Four'): continue
        k,v=l.split(' = ',1); v=v.replace('\\n','\n'); m[k.replace('\\n','\n')]=money(v) if done else v
    return m

def main(cmd,*files):
    if cmd=='list':
        for ep in files:
            L,sums=todo(ep); json.dump([x for x in L if x[0]],open(os.path.join(W,ep+'.list.json'),'w'),ensure_ascii=False,indent=0)
            print(f"#### {ep}: {sum(1 for x in L if x[0])} texts, {sum(len(x[2].split()) for x in L)} words, {sums} put together by the script")
            for n,h,t in L: print(h if n is None else f"{n} [{h}] "+t.replace('\n','⏎'))
    elif cmd=='take':
        for ep in files:
            J=json.load(open(os.path.join(W,ep+'.list.json'))); L={n:t for n,h,t in J}; H={n:h for n,h,t in J}; f=os.path.join(M,ep+'.json'); m=json.load(open(f)) if os.path.exists(f) else {}; bad=0; got=set()
            for l in open(os.path.join(W,ep+'.txt')):
                l=l.rstrip('\n')
                if not re.match(r'\d+\|',l): continue
                n,v=l.split('|',1); n=int(n); v=v.replace('⏎','\n')
                if n not in L: print('?',n); continue
                w=check(L[n],shown(v)); h=H[n].lstrip('~').split()[0]; q=' '.join(re.findall(r'"([^"]+)"',v)) if h=='you?' else v
                if h=='you?' or h.islower() and h not in('title','body','research','better','idea','more','keep','a','why'):
                    if re.search(r'[\d%€]',spoken(q)): w.append('a number to say in words')
                got.add(n); m[L[n]]=v
                if w: bad+=1; print(n,'; '.join(w),'|',L[n][:90].replace('\n','⏎'),'|',v[:90].replace('\n','⏎'))
            json.dump(m,open(f,'w'),ensure_ascii=False,indent=0); miss=[n for n in L if n not in got]
            print(f"{ep}: {len(got)} taken, {bad} to look at, missing: {miss[:40]}")
    elif cmd=='build':
        m=memory(); D=deeds(); O=os.path.join(A,'ar','mind'); os.makedirs(O,exist_ok=True); eps=files or sorted(os.path.basename(f)[:-5] for f in glob.glob(os.path.join(A,'mind','s?e?.json'))); n=0
        for ep in eps:
            r,miss=translate(ep,m,D); n+=len(miss); json.dump(r,open(os.path.join(O,ep+'.json'),'w'),ensure_ascii=False,indent=1)
            if miss: print(ep,len(miss),'without Arabic, e.g.',miss[:2])
        f=os.path.join(R,'say.json'); o=json.load(open(f)) if files and os.path.exists(f) else {}; o.update(SPOKEN); json.dump(o,open(f,'w'),ensure_ascii=False,indent=0)
        w=words(); json.dump(w,open(os.path.join(A,'ar','words.json'),'w'),ensure_ascii=False,indent=0); print(len(eps),'episodes,',n,'texts missing;',len(w),'words of the screens;',len(D),'kinds of acting')
if __name__=='__main__': main(*sys.argv[1:])
