"""The Arabic voices of the game, invented and recorded with VoxCPM2 (Apache 2.0). Nobody's real voice is copied: each one is made from a description.
Runs on GitHub (record.yml).
  record.py design <who>            a few candidates for the voice of a person         -> out/cand_<who>_<seed>.wav, out/design_<who>.json
  record.py lines <part> <parts>    speaks the lines of lines.json with voices/<who>   -> out/<key>.ogg, out/info_<part>.json
Every take is listened to by a speech recogniser, a quality meter and a voice comparer; a line is spoken again when something is off."""
import sys,os,re,json,time,subprocess,numpy as np
H=os.path.dirname(os.path.abspath(__file__)); OUT=os.environ.get('OUT','out'); os.makedirs(OUT,exist_ok=True); SR=48000
MSA='speaking clear, natural Modern Standard Arabic'
WHO=dict(
 you=('m',f'A man in his early thirties with a warm, medium-low, slightly husky voice, calm and close, {MSA}'),
 hamza=('m',f'A man in his late thirties with a rough, energetic, impatient voice, {MSA}'),
 mum=('f',f'A woman in her sixties with a soft, warm, slow motherly voice, {MSA}'),
 salma=('f',f'A woman in her late twenties with a light, warm, lively voice, {MSA}'),
 nadia=('f',f'A woman of about thirty with a friendly, clear, intelligent voice, {MSA}'),
 yassine=('m',f'A man of about thirty with a bright, lively, playful voice, a funny friend, {MSA}'),
 christian=('m',f'A man in his fifties with a deep, confident, authoritative voice, a company manager, {MSA}'),
 ines=('f',f'A woman in her late twenties with a bright, quick, cheerful voice, she works in marketing, {MSA}'),
 karim=('m',f'A man of about thirty-five with a low, dry, relaxed voice, a software developer, {MSA}'),
 lina=('f',f'A young woman with a calm, soft, slightly low voice, precise and shy, {MSA}'),
 julien=('m',f'A man in his mid thirties with a smooth, friendly, light voice, {MSA}'),
 nabil=('m',f'A man of about thirty with a loud, jolly, good-humoured voice, {MSA}'),
 mehdi=('m',f'A man in his late thirties with a silky, charming, over-friendly salesman voice, {MSA}'),
 bruno=('m',f'A man in his late forties with a hearty, booming car dealer voice, {MSA}'),
 marc=('m',f'A man of forty with a polished, confident business voice, medium pitch, {MSA}'),
 karl=('m',f'A man in his forties with a tired, slightly hoarse voice, a traveller, {MSA}'),
 theo=('m',f'A young man of about eighteen with a light, high, casual voice, {MSA}'),
 vendor=('m',f'A man in his late fifties with a gravelly, theatrical market trader voice, {MSA}'),
 farid=('m',f'A man in his forties with a brisk, busy, slightly nasal voice, a caterer, {MSA}'),
 witness=('m',f'A man in his late sixties with a slow, cracked, elderly voice, {MSA}'),
 alaoui=('m',f'A man in his late fifties with a calm, gentle, reassuring baritone voice, a family doctor, {MSA}'),
 roux=('f',f'A woman in her seventies with a thin, trembling, elderly voice, {MSA}'),
 durand=('f',f'A woman of about forty with a firm, official, clear voice, a police officer, {MSA}'),
 bennani=('f',f'A woman in her mid forties with a polite, composed, professional voice, a bank adviser, {MSA}'),
 lea=('f',f'A woman in her early twenties with a high, fresh, curious voice, {MSA}'),
 sophie=('f',f'A woman of about fifty with a low, elegant, unhurried, commanding voice, a director, {MSA}'),
 khadija=('f',f'A woman in her sixties with a loud, expressive, affectionate voice, an aunt, {MSA}'),
 examiner=('f','A woman in her forties with a clear, kind teacher voice, speaking Castilian Spanish'),
 youw=('f',f'A woman in her early thirties with a warm, medium-low, slightly husky voice, calm and close, {MSA}'),
 yasmine=('f',f'A woman of about thirty with a bright, lively, playful voice, a funny friend who teases, {MSA}'),
 narrator=('f',f'A woman in her thirties with a warm, low, captivating narrator voice, confident and clear, {MSA}'))
REF="صباح الخير. أعمل هنا منذ ثلاث سنوات، وأحب هذه المدينة كثيرًا. الجو جميل اليوم، وأظن أننا سننتهي من العمل مبكرًا. ماذا عنك؟ هل كل شيء بخير؟"
REFS=dict(examiner="Buenos días. Trabajo aquí desde hace tres años, y me gusta mucho esta ciudad. Hoy hace buen tiempo, y creo que terminaremos pronto. ¿Y usted? ¿Todo bien?")
#            how it is said                                                     louder(dB)
MOOD=dict(neutral=('natural, conversational, lively pace',0),happy=('cheerful, smiling',.5),thinking=('quiet, thinking to himself',-1.5),angry=('angry, raised voice, fast',2.),worried=('worried, tense',-.5),smug=('self-satisfied, amused',0),sad=('sad, soft, slow',-2.5),surprised=('surprised',1.),low=('low, quiet, hurt',-3.),annoyed=('annoyed, sharp',.5))
EMOJI={'😂':'laughing','😄':'smiling, happy','😅':'a little embarrassed, smiling','💪':'encouraging, energetic','😏':'teasing','🤐':'playful'}
MARKS=re.compile('[\u064B-\u0652\u0670\u0640]')
def norm(t):
    t=MARKS.sub('',t.lower()); t=re.sub('[أإآٱ]','ا',t); t=t.replace('ة','ه').replace('ى','ي').replace('ؤ','و').replace('ئ','ي').replace('ء','').replace('گ','ك').replace('ڤ','ف'); return re.sub(r'[^\u0600-\u06FFa-záéíóúñü0-9]','',re.sub('[،؛؟]','',t))
def dist(a,b):
    p=[0]
    for y in b: p.append(p[-1]+(y!='#'))
    for i,x in enumerate(a,1):
        q=[i]
        for j,y in enumerate(b,1): q.append(min(p[j],q[-1],p[j-1]) if y=='#' else min(p[j]+1,q[-1]+1,p[j-1]+(x!=y)))   # '#': a number written in figures, which may stand for any words
        p=q
    return p[-1]
_asr=None
def heard(x,lang):
    global _asr
    if _asr is None:
        from faster_whisper import WhisperModel
        _asr=WhisperModel('large-v3-turbo',device='cpu',compute_type='int8',cpu_threads=4)
    from scipy.signal import resample_poly
    y=resample_poly(x,1,3).astype('float32'); y=np.concatenate([np.zeros(4000,'float32'),y/max(1e-6,np.abs(y).max())*.6,np.zeros(8000,'float32')]); s,_=_asr.transcribe(y,language=lang,beam_size=5,condition_on_previous_text=False,without_timestamps=True); return ' '.join(q.text for q in s).strip()
DIG={'0':'صفر','1':'واحد','2':'اثنان','3':'ثلاثه','4':'اربعه','5':'خمسه','6':'سته','7':'سبعه','8':'ثمانيه','9':'تسعه'}
HUM=re.compile(r'(?<![\u0600-\u06FF])(?:[إا]?ا?مم+|هه+|آه|أه|ام|أوه|اوه|آخ|همم*)(?![\u0600-\u06FF])')   # sounds that a recogniser writes any way it likes
def cer(x,text,lang='ar'):
    """how much of the text is heard wrong"""
    h=heard(x,lang); a=norm(HUM.sub(' ',text)) or norm(text); q=HUM.sub(' ',h)
    if not re.search(r'\d',text): q=re.sub(r'\d+(?:[.,٫٬:]\d+)*\s*[%٪]?','\uE000',q)
    b=''.join('#' if i else norm(t) for i,t in enumerate(re.split('(\uE000)',q)) for i in [t=='\uE000']); return round(dist(a,b)/max(1,len(a)),3),h
def quality(x):
    from speechmos import dnsmos; from scipy.signal import resample_poly
    y=resample_poly(x,1,3).astype('float32'); y=y/max(1e-6,np.abs(y).max())*.7; y=np.tile(y,int(np.ceil(16000*1.2/len(y)))) if len(y)<16000*1.2 else y; r=dnsmos.run(y,16000); return float(r['sig_mos']),float(r['ovrl_mos'])
_enc=None
def voice(x,sr=SR):
    """a fingerprint of the voice (3D-Speaker CAM++, Apache 2.0)"""
    global _enc
    import sherpa_onnx
    if _enc is None: _enc=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=os.environ.get('SPK','spk.onnx'),num_threads=4))
    from scipy.signal import resample_poly
    y=resample_poly(x,1,sr//16000).astype('float32') if sr%16000==0 else resample_poly(x,2,sr//8000).astype('float32'); s=_enc.create_stream(); s.accept_waveform(16000,y); s.input_finished(); e=np.array(_enc.compute(s)); return e/np.linalg.norm(e)
def pitch(x):
    import librosa
    from scipy.signal import resample_poly
    f,v,_=librosa.pyin(resample_poly(x,1,3).astype('float32'),fmin=60,fmax=420,sr=16000,frame_length=1024); f=f[v&~np.isnan(f)] if f is not None else np.array([]); return (round(float(np.median(f)),1),round(float(12*np.log2(np.percentile(f,90)/np.percentile(f,10))),1)) if len(f)>5 else (0.,0.)
_m=None
def model():
    global _m,SR
    if _m is None:
        import torch; torch.set_num_threads(4); from voxcpm import VoxCPM
        t=time.time(); _m=VoxCPM.from_pretrained('openbmb/VoxCPM2',load_denoiser=False,optimize=False,device='cpu'); assert _m.tts_model.sample_rate==SR,_m.tts_model.sample_rate; print('loaded in',round(time.time()-t),'s',flush=True)
    return _m
def say(text,seed,**k):
    import torch; m=model(); torch.manual_seed(seed); return np.asarray(m.generate(text=text,cfg_value=2.0,inference_timesteps=10,**k),'float32').squeeze()
def trim(x,a=.03,b=.09):
    """without the silence around it"""
    h=int(.01*SR); n=len(x)//h; e=np.sqrt((x[:n*h].reshape(n,h)**2).mean(1)+1e-12); on=np.where(e>max(e.max()*.02,.0015))[0]
    if not len(on): return x
    i=max(0,int((on[0]*.01-a)*SR)); j=min(len(x),int((on[-1]*.01+.01+b)*SR)); y=x[i:j].copy(); k=int(.012*SR); y[:k]*=np.linspace(0,1,k); y[-3*k:]*=np.linspace(1,0,3*k); return y
def design(who,seeds):
    import soundfile as sf; g,d=WHO[who]; rt=REFS.get(who,REF); L=[]
    for s in seeds:
        t=time.time(); x=trim(say(f'({d}){rt}',s)); c,h=cer(x,rt,'es' if who=='examiner' else 'ar'); q=quality(x); p=pitch(x); sf.write(f'{OUT}/cand_{who}_{s}.wav',x,SR)
        L.append(dict(who=who,seed=s,sec=round(len(x)/SR,2),cer=c,q=round(q[0],2),ovr=round(q[1],2),f0=p[0],span=p[1],took=round(time.time()-t),heard=h,emb=[round(float(v),4) for v in voice(x)])); print({k:v for k,v in L[-1].items() if k!='emb'},flush=True)
    json.dump(L,open(f'{OUT}/design_{who}.json','w'),ensure_ascii=False)
# ---- the lines of the story
def lang_of(l): return 'ar' if re.search('[\u0621-\u064A]',l['say']) else 'es' if l['who']=='examiner' or re.search('[¿¡ñ]',l['say']) else 'en'
def style(l): e=next((v for k,v in EMOJI.items() if k in l['text']),None); return e or MOOD[l['mood']][0]
def comp(x,th=-24.,ratio=2.2,att=.004,rel=.09):
    """evens out the loudness a little, so that soft words are heard on a phone"""
    n=int(SR*.0025); e=np.sqrt(np.convolve(x**2,np.ones(n)/n,'same')+1e-12); db=20*np.log10(e); g=-(np.maximum(0,db-th)*(1-1/ratio)); s=24; ka,kr=np.exp(-s/(SR*att)),np.exp(-s/(SR*rel)); y=np.empty(len(g)); q=0.
    for i in range(0,len(g),s): v=g[i]; k=ka if v<q else kr; q=v+(q-v)*k; y[i:i+s]=q
    return x*10**(y/20)
_r=np.random.default_rng(5); _t=np.arange(int(.20*SR))/SR; ROOM=_r.normal(size=len(_t))*np.exp(-_t*32)*(_t>.006); ROOM=np.convolve(ROOM,np.ones(9)/9,'same'); ROOM/=np.sqrt((ROOM**2).sum())   # a small furnished room, barely there
def finish(x,gain):
    from scipy import signal as sg
    x=sg.sosfilt(sg.butter(2,70,'hp',fs=SR,output='sos'),np.asarray(x,float)); a=lambda y:np.sqrt(np.mean(y[np.abs(y)>np.abs(y).max()*.03]**2)+1e-12); x=comp(x/a(x)*.11); x=x/a(x)*.205*10**(gain*.5/20); x=x+.07*sg.fftconvolve(x,ROOM)[:len(x)]; k=.80; m=np.abs(x)>k; x[m]=np.sign(x[m])*(k+(1-k)*np.tanh((np.abs(x[m])-k)/(1-k))); return np.r_[np.zeros(int(.02*SR)),x,np.zeros(int(.05*SR))].astype('float32')
def clean(x,ph):
    """takes off sounds before the first and after the last word (the voice model sometimes adds a breath or a syllable); second result: something is wrong in the middle"""
    if not ph: return x,False
    L=[t for c,t in ph if c not in ' |']; n=len(x)/SR; g=still(x,.16); e=[0.]+[q for a,b in g for q in(a,b)]+[n]; S=[(e[i],e[i+1]) for i in range(0,len(e),2)]; k=[sum(a-.07<=t<=b+.03 for t in L) for a,b in S]; bad=False
    while len(S)>1 and k[-1]==0: S.pop(); k.pop()
    while len(S)>1 and k[0]==0: S.pop(0); k.pop(0)
    if 0 in k: bad=True
    for (c1,t1),(c2,t2) in zip(ph,ph[1:]):
        if c1 not in ' |' and c2 not in ' |' and any(b-a>=.28 and t1<a and b<=t2+.07 for a,b in g): bad=True
    i=max(0,int((S[0][0]-.03)*SR)) if S[0][0]>0 else 0; j=min(len(x),int((S[-1][1]+.10)*SR)) if S[-1][1]<n else len(x); y=x[i:j].copy()
    clean.start=i/SR
    if i: q=int(.012*SR); y[:q]*=np.linspace(0,1,q)
    if j<len(x): q=int(.05*SR); y[-q:]*=np.linspace(1,0,q)
    return y,bad
# ---- pace: the recordings come out slow; people who talk to each other are quicker
RATE=dict(neutral=12.5,happy=13.,angry=13.,annoyed=13.,surprised=12.5,worried=12.5,smug=12.,thinking=11.,sad=10.5,low=10.8); CALM=dict(mum=.92,roux=.9,witness=.9,alaoui=.95,khadija=.96)
def still(x,least=.12):
    """the silences inside a line: [from, to] in seconds"""
    h=int(.01*SR); n=len(x)//h; e=np.sqrt((x[:n*h].reshape(n,h)**2).mean(1)+1e-12); on=e>e.max()*.03; o=[]; i=0
    while i<n:
        j=i
        while j<n and on[j]==on[i]: j+=1
        if not on[i] and i>0 and j<n:
            if o and i*.01-o[-1][1]<.035: o[-1]=(o[-1][0],j*.01)      # a click in the middle of a silence is no sound
            else: o.append((i*.01,j*.01))
        i=j
    return [(a,b) for a,b in o if b-a>least]
def tempo(x,k):
    """k times as fast, the same voice"""
    for f in (f'rubberband=tempo={k:.4f}:pitchq=quality:formant=preserved',f'atempo={k:.4f}'):
        r=subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-af',f,'-f','f32le','-ar',str(SR),'-'],input=np.asarray(x,'<f4').tobytes(),capture_output=True)
        if r.returncode==0 and len(r.stdout)>1000: return np.frombuffer(r.stdout,'<f4').copy()
    return x
def lively(x,letters_,mood,who,pause=None):
    """brings a line to the pace of a conversation (at most a quarter faster) and shortens long pauses"""
    g=still(x); talk=len(x)/SR-.12-sum(b-a for a,b in g); r=letters_/max(talk,.1); k=float(np.clip(RATE[mood]*CALM.get(who,1.)/r,1.,1.25))
    if k>1.02: x=tempo(x,k)
    most=pause or (.62 if mood in('sad','low','thinking') else .42); c=int(.015*SR)
    for a,b in reversed(still(x,most)):
        i=int((a+most/2)*SR); j=int((b-most/2)*SR); u=np.linspace(0,1,c); x=np.r_[x[:i-c],x[i-c:i]*(1-u)+x[j-c:j]*u,x[j:]]
    return x.astype('float32'),k,r
_al={}
def letters(x,text,lang):
    """when each letter is heard: [letter, second]. A recogniser that writes letter by letter is led along the known text (CTC)."""
    import torch; from transformers import AutoModelForCTC,Wav2Vec2CTCTokenizer
    from scipy.signal import resample_poly
    k='ar' if lang=='ar' else 'en'
    if k not in _al: n={'ar':'jonatasgrosman/wav2vec2-large-xlsr-53-arabic','en':'facebook/wav2vec2-base-960h'}[k]; _al[k]=(AutoModelForCTC.from_pretrained(n).eval(),Wav2Vec2CTCTokenizer.from_pretrained(n))
    m,tk=_al[k]; V=tk.get_vocab(); y=resample_poly(x,1,3).astype('float32'); y=(y-y.mean())/(y.std()+1e-7)
    with torch.no_grad(): P=torch.log_softmax(m(torch.from_numpy(y)[None]).logits[0],-1).numpy()
    if k=='ar': s=MARKS.sub('',text); alt={'ٱ':'ا','أ':'ا','إ':'ا','آ':'ا','ؤ':'و','ئ':'ي','ى':'ي','ة':'ه','ء':None}
    else:
        import unicodedata; s=''.join(c for c in unicodedata.normalize('NFD',text) if not unicodedata.combining(c)).upper(); alt={}
    ids=[];ch=[]
    for c in re.sub(r'\s+',' ',re.sub(r"[^\w\s]",' ',s)).strip():
        c2='|' if c==' ' else c
        if c2 not in V: c2=alt.get(c2)
        if c2 and c2 in V: ids.append(V[c2]); ch.append(c)
    if not ids: return []
    B=tk.pad_token_id; Y=[B]
    for i in ids: Y+= [i,B]
    T,S=len(P),len(Y); D=np.full((T,S),-1e9); K=np.zeros((T,S),np.int8); D[0,0]=P[0,B]; D[0,1]=P[0,Y[1]]
    for q in range(1,T):
        e=P[q,Y]; a=D[q-1]; b=np.r_[-1e9,a[:-1]]; c=np.r_[-1e9,-1e9,a[:-2]]; ok=np.array([j%2==1 and j>1 and Y[j]!=Y[j-2] for j in range(S)]); c=np.where(ok,c,-1e9); Z=np.stack([a,b,c]); K[q]=Z.argmax(0); D[q]=Z.max(0)+e
    j=S-1 if D[-1,-1]>=D[-1,-2] else S-2; first={}
    for q in range(T-1,-1,-1): first[j]=q; j-=int(K[q,j])
    sec=len(x)/SR/T; return [[c,round(first[2*n+1]*sec,3)] for n,c in enumerate(ch) if 2*n+1 in first]
def speak(l,ref,emb,most=4):
    """one line, said until everything is right (at most four times); keeps the best"""
    lang=lang_of(l); st=style(l).replace('himself','herself' if WHO[l['who']][0]=='f' else 'himself'); n=len(norm(l['say'])); s0=int(l['key'][:7],16)+1013*int(os.environ.get('PASS') or 0); best=None
    for a in range(most):
        t=time.time()
        try: x=trim(say(f"({st}){l['say']}" if a<3 else l['say'],s0+a*7919,reference_wav_path=ref))
        except Exception as e: print('!!',l['key'],repr(e)[:200],flush=True); continue
        try: x,bad=clean(x,letters(x,l['say'],lang))
        except Exception as e: print('!! clean',repr(e)[:200]); bad=False
        sec=len(x)/SR; c,h=cer(x,l['say'],lang); q=quality(x)[0]; v=float(voice(x)@emb); r=n/max(sec-.12,.1); pace=0 if 7<=r<=19 or n<9 and sec<1.6 else min(1.,(7-r)/3 if r<7 else (r-19)/5)
        sc=-3*min(c,1.)+.35*min(q,3.6)+1.4*min(v,.75)-1.2*pace-1.1*bad; print(f"  {l['who']:9} take {a+1}{' STRAY' if bad else ''} err {c:.2f} q {q:.2f} voice {v:.2f} {r:4.1f} letters/s {sec:.2f}s in {time.time()-t:.0f}s | {h[:70]}",flush=True)
        if best is None or sc>best[0]: best=(sc,x,c,h,q,v,a,sec)
        if c<=max((.03,.045,.06,.06)[a],1.01/n) and q>2.8 and v>(.38 if sec<1.4 else .46 if sec<2.4 else .55) and pace==0 and not bad: break   # a short word says little about whose voice it is
    return best
def lines(part,parts,limit=5.3*3600):
    import soundfile as sf; t0=time.time(); L=json.load(open(os.environ.get('LINES') or os.path.join(H,'lines.json'))); have=set(json.load(open(os.path.join(H,'have.json')))) if os.path.exists(os.path.join(H,'have.json')) else set(); only=[w for w in os.environ.get('WHO','').split(',') if w]; J={}; E={}
    todo=[l for l in L if int(l['key'][:8],16)%parts==part and l['key'] not in have and (not only or l['who'] in only)]; todo.sort(key=lambda l:l['who']); print(len(todo),'lines here',flush=True)
    for i,l in enumerate(todo):
        if time.time()-t0>limit: print('out of time at',i); break
        w=l['who']; ref=os.path.join(H,'voices',w+'.wav')
        if w not in E: E[w]=voice(*sf.read(ref,dtype='float32'))
        b=speak(l,ref,E[w])
        if b is None: continue
        sc,x,c,h,q,v,a,sec=b; x,quick,rate=lively(x,len(norm(l['say'])),l['mood'],w,.7 if l['text'].count('...')+l['text'].count('…')>0 else None); y=finish(x,MOOD[l['mood']][1]*l['k']); f=os.path.join(OUT,l['key']+'.ogg')
        subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libopus','-b:a','30k','-application','audio','-frame_duration','60','-vbr','on',f],input=y.astype('<f4').tobytes(),check=True)
        try: ph=letters(y,l['say'],lang_of(l))
        except Exception as e: print('!! letters',repr(e)[:200]); ph=[]
        J[l['key']]=dict(who=w,text=l['text'],say=l['say'],mood=l['mood'],sec=round(len(y)/SR,3),err=c,heard=h,q=round(q,2),voice=round(v,2),tries=a+1,rate=round(rate,1),quick=round(quick,2),ph=ph); json.dump(J,open(os.path.join(OUT,f'info_{part}.json'),'w'),ensure_ascii=False)
        print(f"{i+1}/{len(todo)} {l['key']} err {c} after {a+1}, {rate:.1f} letters/s x{quick:.2f} | {l['say'][:60]}",flush=True)
# ---- single pieces: Hamza's call (each has its place in the film, so the length matters) and the video about the game
CALL=[('you','neutral, a little careful','أهلًا يا حمزة.',.925),('hamza','cold, tense, holding back anger','أمي أخبرتني بكل شيء.',1.525),('hamza','angry, raised voice','أنت تقرّر عنها،',1.525),('hamza','furious, shouting','ولست هنا أبدًا!',1.85),('hamza','furious, shouting','من تظن نفسك؟',1.6),
 ('you','angry, raised voice, fast','أين كنت أنت حين احتاجت إلى المساعدة؟',1.95),('you','furious, shouting, fast','أنت تتّصل مرتين في السنة!',1.6),('hamza','hurt, disbelieving','مرتين في السنة؟',1.1),('hamza','bitter, quiet, ironic','يا سلام.',.7),('hamza','quiet, hurt','حسنًا.',.8),('hamza','cold, final','انتهى الكلام.',1.),
 ('you','quiet, stopping himself','انتظر.',.6),('you','quiet, honest, breathing out','أنا غاضب الآن،',1.4),('you','quiet, honest, slow','ولا أريد أن أقول كلامًا أندم عليه.',2.3),('hamza','quiet, tired','نعم.',.75),('hamza','quiet, hurt, honest','أنا غاضب.',1.),('hamza','worried, soft, sad','أنا قلق عليها، هذا كل ما في الأمر.',2.5),('hamza','annoyed, on the phone','ألو؟',.6),('hamza','hurt, on the phone','ألو؟',.7)]
V='confident, intriguing film trailer narration, brisk pace'
PROMO=[('narrator',V,'أخوك غاضب. ماذا تقول له؟',2.3),('narrator',V,'جملة واحدة، وأغلق الخط.',2.),('narrator',V,'حاول من جديد.',1.),('narrator','warm, reassuring narration, brisk pace','سَمِّ شعورك، يهدأ جهاز الإنذار في دماغك. هذا علم حقيقي.',4.2),
 ('narrator','energetic film trailer narration, brisk pace','خمس وأربعون حلقة: في العمل، والمال، والعائلة، والأصدقاء.',4.),('narrator','energetic, mysterious film trailer narration, brisk pace','وفي كل حلقة فخ يقع فيه عقلك كل يوم.',2.7),('narrator','warm, inspiring narration, brisk pace','الناس يتذكرون ما تختاره، وأنت تبدأ في فهم نفسك.',3.4),('narrator','confident, slow, final film trailer narration','قرارات.',.9),('narrator','warm, confident, inspiring narration','عِشِ القصة، وافهم عقلك.',2.),('narrator','warm, inviting narration','قريبًا على متجر التطبيقات.',1.8)]
# the name of the game, said together with the line after it, so that it sounds like the end of a trailer and not like a word on its own
NAME=[('narrator','confident, warm, final film trailer narration','قرارات. عِشِ القصة، وافهم عقلك.',3.4),('narrator','confident film trailer narration','«قرارات». قصةٌ تعيشها، وعقلٌ تفهمه.',3.4),('narrator','warm, confident narration','هذه لعبة قرارات. عِشِ القصة، وافهم عقلك.',3.8)]
def pieces(name,takes=6,of=0,parts=1):
    """several takes of every piece; the best two are kept: right words, right voice, right length"""
    import soundfile as sf; E={}; J=[]
    for n,(w,st,x0,want) in enumerate(dict(call=CALL,promo=PROMO,name=NAME)[name]):
        if n%parts!=of: continue
        ref=os.path.join(H,'voices',w+'.wav'); T=[]
        if w not in E: E[w]=voice(*sf.read(ref,dtype='float32'))
        for a in range(takes):
            t=time.time(); x=trim(say(f'({st}){x0}',1000*(n+1)+a*37,reference_wav_path=ref)); sec=len(x)/SR; c,h=cer(x,x0); q=quality(x)[0]; v=float(voice(x)@E[w]); sc=-3*min(c,1.)+.35*min(q,3.6)+1.4*min(v,.75)-1.3*max(0.,abs(np.log(sec/want))-.08); T.append((sc,x,c,h,q,v,sec,a)); print(f'{n:02d} {w} take {a} err {c:.2f} q {q:.2f} voice {v:.2f} {sec:.2f}s (wanted {want}) {time.time()-t:.0f}s | {h[:60]}',flush=True)
        T.sort(key=lambda z:-z[0])
        for r,(sc,x,c,h,q,v,sec,a) in enumerate(T[:2]):
            f=f'{name}_{n:02d}_{r}.wav'; sf.write(os.path.join(OUT,f),x,SR)
            try: ph=letters(x,x0,'ar')
            except Exception as e: print('!! letters',repr(e)[:200]); ph=[]
            J.append(dict(n=n,rank=r,who=w,text=x0,file=f,sec=round(sec,3),err=c,heard=h,q=round(q,2),voice=round(v,2),ph=ph))
        json.dump(J,open(os.path.join(OUT,f'pieces_{name}_{of}.json'),'w'),ensure_ascii=False)
if __name__=='__main__':
    if sys.argv[1]=='pieces': pieces(sys.argv[2],int(os.environ.get('TAKES','6')),int(sys.argv[3]),int(sys.argv[4]))
    if sys.argv[1]=='design':
        # the same number gives similar voices to different people, so everybody gets numbers of their own ("new:3" = the third set)
        a=sys.argv[3] if len(sys.argv)>3 else 'new:3'; design(sys.argv[2],[int(a[4:])*1000+10*list(WHO).index(sys.argv[2])+j for j in range(4)] if a.startswith('new:') else [int(x) for x in a.split(',')])
    elif sys.argv[1]=='lines': lines(int(sys.argv[2]),int(sys.argv[3]))
