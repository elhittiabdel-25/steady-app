"""The spoken lines of Hamza's call in Arabic: the recorded pieces (record.py pieces call) fitted to the acting, in the form that clips.py and scene_call.py read.
call.py <folder with pieces_call_*.json and call_NN_R.flac> <out>      then: CALL_VOICE=<out>/ CLIP_OUT=… python3 bake.py; CALL_VOICE=<out>/ SND_LANG=ar python3 scene_call.py"""
import sys,os,json,glob,subprocess,numpy as np,soundfile as sf
from scipy.signal import resample_poly
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,H); import collect as C; os.environ.setdefault('OUT','/tmp/rec'); import record as R
#    take, start, latest end, mood
AT=[('call',5.08,5.98,'neutral'),('call',6.20,8.3,'cold'),('call',10.25,11.95,'angry'),('call',12.03,14.5,'furious'),('call',17.15,19.2,'furious'),
 ('fired',.40,2.62,'angry'),('fired',2.70,4.36,'furious'),('fired',5.62,6.85,'hurt'),('fired',6.98,8.22,'low'),('fired',8.36,9.12,'low'),('fired',9.22,10.7,'cold'),
 ('named',1.03,1.9,'low'),('named',2.03,3.65,'low'),('named',3.72,6.25,'low'),('named',8.05,9.0,'low'),('named',9.22,10.7,'hurt'),('named',10.85,13.55,'hurt'),('hungup',5.02,5.8,'annoyed'),('hungup',6.27,7.2,'hurt')]
LEVEL=dict(neutral=.105,cold=.106,angry=.134,furious=.162,hurt=.092,low=.077,annoyed=.112)   # as loud as the English lines
PICK=json.load(open(os.path.join(H,'call_pick.json'))) if os.path.exists(os.path.join(H,'call_pick.json')) else {}
def faster(x,sr,k): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(sr),'-ac','1','-i','-','-af',f'atempo={k:.4f}','-f','f32le','-'],input=x.astype('<f4').tobytes(),capture_output=True).stdout,'<f4')
def main(src,out):
    os.makedirs(out,exist_ok=True); P={}
    for f in glob.glob(os.path.join(src,'pieces_call_*.json')):
        for p in json.load(open(f)): P[p['n'],p['rank']]=p
    res=[]
    for n,(take,t,end,mood) in enumerate(AT):
        T=[]
        for r in (PICK.get(str(n),0),1-PICK.get(str(n),0)):
            p=P.get((n,r)); 
            if not p: continue
            x,sr=sf.read(os.path.join(src,p['file'].replace('.wav','.flac')),dtype='float32'); x=x if x.ndim==1 else x.mean(1); y_,bad=R.clean(x,p['ph']); T.append((bad,dict(p,ph=[[c_,t_-R.clean.start] for c_,t_ in p['ph']]),y_,sr))
        T.sort(key=lambda z:z[0]); bad,p,x,sr=T[0]; print('  stray sound in the middle' if bad else '',end='')
        sec=len(x)/sr; S=C.sounds(p['ph'],sec); a,b=S[0][1],min(S[-1][2],sec); a=max(0.,a); room=end-t; k=1.
        if b-a>room: k=min(1.22,(b-a)/room); x=faster(x,sr,k); S=[[s,u/k,v/k,w] for s,u,v,w in S]; a/=k; b/=k
        y=resample_poly(x,1,sr//24000).astype('float32'); g=np.sqrt(np.mean(y[np.abs(y)>np.abs(y).max()*.05]**2)); y=y/g*LEVEL[mood]; m=np.abs(y).max(); y=np.r_[y*min(1.,.97/m),np.zeros(3600,'float32')]; sf.write(os.path.join(out,f'{n:02d}.wav'),y,24000)
        W=[]; ws=p['text'].replace('،','').replace('.','').replace('؟','').replace('!','').split(); L=[[]]
        for c,u in p['ph']:
            if c in' |': L.append([])
            else: L[-1].append(u/k)
        L=[l for l in L if l]
        for i,w in enumerate(ws[:len(L)]): W.append((w,round(L[i][0]-a,3),round((L[i+1][0] if i+1<len(L) else b)-a,3)))
        res.append(dict(take=take,t=t,lead=round(a,4),who=p['who'],said=p['text'],mood=mood,dur=round(b-a,3),ph=[(' ' if s=='-' else s,round(u-a,3),round(v-a,3)) for s,u,v,_ in S],words=W,file=f'{n:02d}.wav')); print(f"{n:02d} {take:7}{t:6.2f}-{t+b-a:5.2f} (until {end}) faster x{k:.2f} err {p['err']} voice {p['voice']} clean {p['q']} | {p['text']}")
    json.dump(res,open(os.path.join(out,'call.json'),'w'),ensure_ascii=False)
if __name__=='__main__': main(*sys.argv[1:])
