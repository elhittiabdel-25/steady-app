"""Which free engine speaks Arabic best? The same short scene in four engines, every line with and without vowel marks.
voice_test.py voxcpm <who>      invents a voice for that person, then speaks the lines with it
voice_test.py silma|chatterbox|supertonic      the same lines with the voices found by the first step (folder refs)
All are allowed in a published app: VoxCPM2 and SILMA (Apache 2.0), Chatterbox (MIT), Supertonic 3 (OpenRAIL-M)."""
import sys, os, re, json, time, glob
OUT='out'; os.makedirs(OUT,exist_ok=True)
WHO=dict(
 you="A man in his early thirties with a warm, medium-low voice, calm, natural and close, speaking clear Modern Standard Arabic",
 hamza="A man in his late twenties with a slightly rough, energetic voice, natural, speaking clear Modern Standard Arabic",
 mum="A woman in her sixties with a soft, warm, slow motherly voice, speaking clear Modern Standard Arabic",
 nadia="A woman of about thirty with a friendly, clear, intelligent voice, natural, speaking clear Modern Standard Arabic",
 christian="A man in his fifties with a deep, confident, authoritative voice, a company manager, speaking clear Modern Standard Arabic",
 yassine="A man of about thirty with a bright, lively, playful voice, a funny friend, speaking clear Modern Standard Arabic",
 salma="A woman in her late twenties with a light, warm, natural voice, speaking clear Modern Standard Arabic")
REF=dict(
 m="صَبَاحُ الخَيْر. أَعْمَلُ هُنَا مُنْذُ ثَلَاثِ سَنَوَات، وَأُحِبُّ هَذِهِ المَدِينَةَ كَثِيرًا. الجَوُّ جَمِيلٌ اليَوْم، وَأَظُنُّ أَنَّنَا سَنَنْتَهِي مِنَ العَمَلِ مُبَكِّرًا.",
 f="صَبَاحُ الخَيْر. أَعْمَلُ هُنَا مُنْذُ ثَلَاثِ سَنَوَات، وَأُحِبُّ هَذِهِ المَدِينَةَ كَثِيرًا. الجَوُّ جَمِيلٌ اليَوْم، وَأَظُنُّ أَنَّنَا سَنَنْتَهِي مِنَ العَمَلِ مُبَكِّرًا.")
LINES=[
 ('hamza','angry, raised voice','أُمِّي أَخْبَرَتْنِي بِكُلِّ شَيْء.'),
 ('hamza','very angry, shouting','أَنْتَ تُقَرِّرُ عَنْهَا، وَلَسْتَ هُنَا أَبَدًا! مَنْ تَظُنُّ نَفْسَك؟'),
 ('hamza','angry, impatient','هَلْ تَسْمَعُنِي أَصْلًا؟'),
 ('you','tense, holding back anger, quiet','نَعَم، أَسْمَعُك. وَأَنَا أَغْضَبُ أَيْضًا، فَأَعْطِنِي ثَانِيَةً وَاحِدَة.'),
 ('hamza','calming down, hesitant','حَسَنًا... ثَانِيَةً وَاحِدَة.'),
 ('you','calm, honest, slow','اِنْتَظِر. أَنَا غَاضِبٌ الآن، وَلَا أُرِيدُ أَنْ أَقُولَ كَلَامًا أَنْدَمُ عَلَيْه.'),
 ('hamza','worried, softer','نَعَم. أَنَا غَاضِب... أَنَا قَلِقٌ عَلَيْهَا، هَذَا كُلُّ مَا فِي الأَمْر.'),
 ('mum','tender, a little worried','هَلْ أَكَلْتَ يَا بُنَيّ؟ صَوْتُكَ مُتْعَب.'),
 ('mum','warm, smiling','تَعَالَ يَوْمَ الجُمُعَة. سَأَطْبُخُ لَكَ مَا تُحِبّ.'),
 ('nadia','relieved, grateful','شُكْرًا لَك. كُنْتُ أَحْتَاجُ فَقَطْ أَنْ أَسْمَعَ أَنَّ كُلَّ شَيْءٍ بِخَيْر.'),
 ('nadia','whispering, secretive','هَلْ سَمِعْتَ مَا يَقُولُونَهُ عَنْ كَرِيم؟'),
 ('christian','annoyed, stern','سِتُّ سَاعَاتٍ بِلَا رَسَائِل، فِي الجُمُعَةِ البَيْضَاء! أَلَمْ يَنْتَبِهْ أَحَدٌ إِلَى ذَلِك؟'),
 ('christian','pleased, confident','هَذَا مَا أُسَمِّيهِ عَمَلًا مُتْقَنًا. أَحْسَنْتُم.'),
 ('yassine','cheerful, excited','يَا أَخِي، عَلَيْكَ أَنْ تُخْرِجَ مَا فِي صَدْرِك! تَعَالَ اللَّيْلَةَ إِلَى المُلَاكَمَة، وَتَخَيَّلْ وَجْهَهُ عَلَى الكِيس!'),
 ('yassine','joking, laughing','أَنْتَ؟ تَسْتَيْقِظُ فِي السَّادِسَة؟ هَذَا خَبَرٌ عَاجِل!'),
 ('salma','nervous','هَلْ أَبْدُو خَائِفَةً كَمَا أَشْعُر؟'),
 ('salma','teasing, warm','كُنْتُ أَعْرِفُ أَنَّكَ سَتَقُولُ ذَلِك.')]
MARKS=re.compile('[\u064B-\u0652\u0670\u0640]')
def plain(t): return MARKS.sub('',t)
def norm(t): t=re.sub('[أإآٱ]','ا',plain(t)); t=t.replace('ة','ه').replace('ى','ي').replace('ؤ','و').replace('ئ','ي').replace('ء',''); return re.sub(r'[^\u0600-\u06FF ]',' ',re.sub('[،؛؟.!]',' ',t)).split()
def dist(a,b):
    p=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        q=[i]
        for j,y in enumerate(b,1): q.append(min(p[j]+1,q[-1]+1,p[j-1]+(x!=y)))
        p=q
    return p[-1]
_asr=None
def heard(f):
    global _asr
    if _asr is None:
        from faster_whisper import WhisperModel
        _asr=WhisperModel('large-v3-turbo',device='cpu',compute_type='int8',cpu_threads=4)
    s,_=_asr.transcribe(f,language='ar',beam_size=5,condition_on_previous_text=False); return ' '.join(x.text for x in s).strip()
def cer(f,text):
    h=heard(f); a=' '.join(norm(text)); b=' '.join(norm(h)); return round(dist(a.replace(' ',''),b.replace(' ',''))/max(1,len(a.replace(' ',''))),3),h
def save(name,x,sr):
    import soundfile as sf, numpy as np; x=np.asarray(x,'float32').squeeze(); f=f'{OUT}/{name}.wav'; sf.write(f,x,sr); return f,len(x)/sr
LOG=[]
def log(**k): LOG.append(k); print(json.dumps(k,ensure_ascii=False),flush=True)
def main(engine,who=None):
    if engine=='voxcpm':
        import torch; torch.set_num_threads(4); from voxcpm import VoxCPM
        t=time.time(); m=VoxCPM.from_pretrained('openbmb/VoxCPM2',load_denoiser=False,optimize=False,device='cpu'); sr=m.tts_model.sample_rate; print('loaded',round(time.time()-t),'s',sr,flush=True)
        def say(text,seed,**k): torch.manual_seed(seed); return m.generate(text=text,cfg_value=2.0,inference_timesteps=10,**k)
        rt=REF['f' if who in('mum','nadia','salma') else 'm']; best=None
        for seed in (11,12,13):
            t=time.time(); f,d=save(f'design_{who}_{seed}',say(f'({WHO[who]}){rt}',seed),sr); c,h=cer(f,rt); log(engine=engine,who=who,kind='design',seed=seed,sec=round(d,2),took=round(time.time()-t),cer=c,heard=h)
            if best is None or c<best[0]-.02: best=(c,f)
        import shutil; ref=f'{OUT}/ref_{who}.wav'; shutil.copy(best[1],ref); open(f'{OUT}/ref_{who}.txt','w').write(rt)
        for i,(w,style,text) in enumerate(LINES):
            if w!=who: continue
            for kind,x in (('marks',text),('plain',plain(text))):
                t=time.time(); f,d=save(f'voxcpm_{i:02d}_{who}_{kind}',say(f'({style}){x}',21+i,reference_wav_path=ref),sr); c,h=cer(f,text); log(engine=engine,who=who,line=i,kind=kind,sec=round(d,2),took=round(time.time()-t),cer=c,heard=h)
    else:
        refs={os.path.basename(f)[4:-4]:f for f in glob.glob('refs/ref_*.wav')}
        if engine=='silma':
            from silma_tts.api import SilmaTTS; m=SilmaTTS(device='cpu')
            def say(w,style,x,seed): y,sr,_=m.infer(ref_file=refs[w],ref_text=open(refs[w][:-3]+'txt').read(),gen_text=x,seed=seed,nfe_step=32,speed=.95); return y,sr
        elif engine=='chatterbox':
            import torch; torch.set_num_threads(4); from chatterbox.mtl_tts import ChatterboxMultilingualTTS as C
            try: m=C.from_pretrained(device='cpu',t3_model='v3')
            except TypeError: m=C.from_pretrained(device='cpu')
            def say(w,style,x,seed): torch.manual_seed(seed); ex=.8 if re.search('angry|excited|shout|laugh',style) else .5; return m.generate(x,language_id='ar',audio_prompt_path=refs[w],exaggeration=ex,cfg_weight=.4).numpy(),m.sr
        else:
            from supertonic import TTS; m=TTS(auto_download=True); V=dict(you='M1',hamza='M2',christian='M4',yassine='M3',mum='F3',nadia='F1',salma='F2')
            def say(w,style,x,seed): y,_=m.synthesize(x,voice_style=m.get_voice_style(voice_name=V[w]),lang='ar',total_steps=12,speed=1.); return y,44100
        for i,(w,style,text) in enumerate(LINES):
            for kind,x in (('marks',text),('plain',plain(text))):
                try:
                    t=time.time(); y,sr=say(w,style,x,21+i); f,d=save(f'{engine}_{i:02d}_{w}_{kind}',y,sr); c,h=cer(f,text); log(engine=engine,who=w,line=i,kind=kind,sec=round(d,2),took=round(time.time()-t),cer=c,heard=h)
                except Exception as e: log(engine=engine,who=w,line=i,kind=kind,error=repr(e)[:300])
    json.dump(LOG,open(f'{OUT}/log_{engine}{"_"+who if who else ""}.json','w'),ensure_ascii=False,indent=0)
if __name__=='__main__': main(*sys.argv[1:])
