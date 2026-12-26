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
 examiner=('f','A woman in her forties with a clear, kind teacher voice, speaking Castilian Spanish'))
REF="صباح الخير. أعمل هنا منذ ثلاث سنوات، وأحب هذه المدينة كثيرًا. الجو جميل اليوم، وأظن أننا سننتهي من العمل مبكرًا. ماذا عنك؟ هل كل شيء بخير؟"
REFS=dict(examiner="Buenos días. Trabajo aquí desde hace tres años, y me gusta mucho esta ciudad. Hoy hace buen tiempo, y creo que terminaremos pronto. ¿Y usted? ¿Todo bien?")
#            how it is said                                                     louder(dB)
MOOD=dict(neutral=('natural, conversational',0),happy=('cheerful, smiling',.5),thinking=('quiet, thinking to himself',-1.5),angry=('angry, raised voice',2.),worried=('worried, tense',-.5),smug=('self-satisfied, amused',0),sad=('sad, soft, slow',-2.5),surprised=('surprised',1.),low=('low, quiet, hurt',-3.),annoyed=('annoyed, sharp',.5))
EMOJI={'😂':'laughing','😄':'smiling, happy','😅':'a little embarrassed, smiling','💪':'encouraging, energetic','😏':'teasing','🤐':'playful'}
MARKS=re.compile('[\u064B-\u0652\u0670\u0640]')
def norm(t):
    t=MARKS.sub('',t.lower()); t=re.sub('[أإآٱ]','ا',t); t=t.replace('ة','ه').replace('ى','ي').replace('ؤ','و').replace('ئ','ي').replace('ء','').replace('گ','ك').replace('ڤ','ف'); return re.sub(r'[^\u0600-\u06FFa-záéíóúñü0-9]','',re.sub('[،؛؟]','',t))
def dist(a,b):
    p=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        q=[i]
        for j,y in enumerate(b,1): q.append(min(p[j]+1,q[-1]+1,p[j-1]+(x!=y)))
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
def cer(x,text,lang='ar'):
    h=heard(x,lang); a=norm(text); b=norm(h); return round(dist(a,b)/max(1,len(a)),3),h
def quality(x):
    from speechmos import dnsmos; from scipy.signal import resample_poly
    y=resample_poly(x,1,3).astype('float32'); y=y/max(1e-6,np.abs(y).max())*.7; y=np.tile(y,int(np.ceil(16000*1.2/len(y)))) if len(y)<16000*1.2 else y; r=dnsmos.run(y,16000); return float(r['sig_mos']),float(r['ovrl_mos'])
_enc=None
def voice(x):
    """a fingerprint of the voice"""
    global _enc
    if _enc is None:
        from resemblyzer import VoiceEncoder
        _enc=VoiceEncoder('cpu',verbose=False)
    from scipy.signal import resample_poly
    y=resample_poly(x,1,3).astype('float32'); y=y/max(1e-6,np.abs(y).max())*.5; y=np.tile(y,int(np.ceil(16000*1.7/len(y)))) if len(y)<16000*1.7 else y; e=_enc.embed_utterance(y); return e/np.linalg.norm(e)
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
if __name__=='__main__':
    if sys.argv[1]=='design': design(sys.argv[2],[int(x) for x in (sys.argv[3] if len(sys.argv)>3 else '101,102,103,104').split(',')])
