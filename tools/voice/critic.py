"""listens: what was said (Whisper, SenseVoice), the mood heard, the sound quality, the melody"""
import os, re, numpy as np, onnxruntime as ort, sherpa_onnx, kaldi_native_fbank as knf, librosa
from speechmos import dnsmos
A=os.environ.get("VOICE_DIR","/tmp/voice")+"/asr/"; W=A+"sherpa-onnx-whisper-base.en/base.en-"; SV=A+"sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17/"
_w=None
def whisper(a,sr=24000):
    global _w
    if _w is None: _w=sherpa_onnx.OfflineRecognizer.from_whisper(encoder=W+"encoder.int8.onnx",decoder=W+"decoder.int8.onnx",tokens=W+"tokens.txt",num_threads=2,tail_paddings=800)
    s=_w.create_stream(); s.accept_waveform(sr,np.concatenate([np.zeros(int(sr*.2),np.float32),a.astype(np.float32),np.zeros(int(sr*.4),np.float32)])); _w.decode_stream(s); return s.result.text.strip()
_so=ort.SessionOptions(); _so.intra_op_num_threads=2; _so.log_severity_level=3; _s=ort.InferenceSession(SV+"model.int8.onnx",_so,providers=['CPUExecutionProvider']); _m=_s.get_modelmeta().custom_metadata_map
_nm=np.array([float(x) for x in _m['neg_mean'].split(',')],np.float32); _is=np.array([float(x) for x in _m['inv_stddev'].split(',')],np.float32)
_tok=[l.rsplit(' ',1)[0] for l in open(SV+'tokens.txt',encoding='utf-8').read().split('\n') if l]
EMO=dict(happy=25001,sad=25002,angry=25003,neutral=25004,fear=25005,disgust=25006,surprise=25007,unk=25009)
def sense(a,sr=24000):
    y=librosa.resample(a.astype(np.float32),orig_sr=sr,target_sr=16000) if sr!=16000 else a; o=knf.FbankOptions(); o.frame_opts.dither=0; o.frame_opts.samp_freq=16000; o.frame_opts.window_type='hamming'; o.frame_opts.snip_edges=False; o.mel_opts.num_bins=80
    f=knf.OnlineFbank(o); f.accept_waveform(16000,(y*32768).tolist()); f.input_finished(); X=np.stack([f.get_frame(i) for i in range(f.num_frames_ready)]); X=np.vstack([np.repeat(X[:1],3,0),X]); n=int(np.ceil((len(X)-3)/6)); X=np.vstack([X,np.repeat(X[-1:],7,0)]); L=np.stack([X[i*6:i*6+7].ravel() for i in range(n)]).astype(np.float32); L=(L+_nm)*_is
    g=_s.run(None,{'x':L[None],'x_length':np.array([len(L)],np.int32),'language':np.array([4],np.int32),'text_norm':np.array([15],np.int32)})[0][0]; e=g[1,list(EMO.values())]; e=np.exp(e-e.max()); e/=e.sum()
    z=g[4:].argmax(1); t=''; p=0
    for c in z:
        if c!=p and c!=0: t+=_tok[c]
        p=c
    return re.sub(r'<\|.*?\|>','',t).replace('▁',' ').strip(),dict(zip(EMO,np.round(e,3)))
def quality(a,sr=24000):
    y=librosa.resample(a.astype(np.float32),orig_sr=sr,target_sr=16000); y=y/max(1e-6,np.abs(y).max())*.7; r=dnsmos.run(y,16000); return float(r['sig_mos']),float(r['ovrl_mos'])
def norm(t): return re.sub(r"[^a-z0-9' ]",' ',t.lower().replace('’',"'")).split()
def wer(ref,hyp):
    r,h=norm(ref),norm(hyp); d=np.arange(len(h)+1)
    for i,x in enumerate(r,1):
        p=d.copy(); d[0]=i
        for j,y in enumerate(h,1): d[j]=min(p[j]+1,d[j-1]+1,p[j-1]+(x!=y))
    return d[-1]/max(1,len(r))
_x=None
def who(a,sr=24000):
    """a fingerprint of the voice"""
    global _x
    if _x is None: _x=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=A+"spk.onnx",num_threads=2))
    y=librosa.resample(a.astype(np.float32),orig_sr=sr,target_sr=16000); s=_x.create_stream(); s.accept_waveform(16000,y); s.input_finished(); e=np.array(_x.compute(s)); return e/np.linalg.norm(e)

def heard(ref,a,sr=24000):
    """the better of two listeners, so that one of them stumbling over a short line doesn't matter"""
    w=whisper(a,sr); e=wer(ref,w)
    if e<=.12: return e,w
    t,_=sense(np.concatenate([np.zeros(int(sr*.35),np.float32),np.asarray(a,np.float32),np.zeros(int(sr*.35),np.float32)]),sr); f=wer(ref,t); return (e,w) if e<=f else (f,t)
