"""The spoken lines of Hamza's call in Arabic: the recorded pieces (record.py pieces call) fitted to the acting, in the form that clips.py and scene_call.py read.
call.py <folder with pieces_call_*.json and call_NN_R.flac> <out>      then: CALL_VOICE=<out>/ CLIP_OUT=… python3 bake.py; CALL_VOICE=<out>/ SND_LANG=ar python3 scene_call.py"""
import sys,os,json,glob,subprocess,numpy as np,soundfile as sf
from scipy.signal import resample_poly
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,H); import collect as C
#    take, start, latest end, mood
AT=[('call',5.08,5.98,'neutral'),('call',6.20,8.3,'cold'),('call',10.25,11.95,'angry'),('call',12.03,14.5,'furious'),('call',17.15,19.2,'furious'),
 ('fired',.40,2.62,'angry'),('fired',2.70,4.36,'furious'),('fired',5.72,7.15,'hurt'),('fired',7.28,8.18,'low'),('fired',8.25,9.12,'low'),('fired',9.22,10.7,'cold'),
 ('named',1.03,1.9,'low'),('named',2.03,3.65,'low'),('named',3.72,6.25,'low'),('named',8.05,9.0,'low'),('named',9.22,10.4,'hurt'),('named',10.85,13.55,'hurt'),('hungup',5.02,5.8,'annoyed'),('hungup',6.27,7.2,'hurt')]
PICK=json.load(open(os.path.join(H,'call_pick.json'))) if os.path.exists(os.path.join(H,'call_pick.json')) else {}
def faster(x,sr,k): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(sr),'-ac','1','-i','-','-af',f'atempo={k:.4f}','-f','f32le','-'],input=x.astype('<f4').tobytes(),capture_output=True).stdout,'<f4')
def main(src,out):
    os.makedirs(out,exist_ok=True); P={}
    for f in glob.glob(os.path.join(src,'pieces_call_*.json')):
        for p in json.load(open(f)): P[p['n'],p['rank']]=p
    res=[]
    for n,(take,t,end,mood) in enumerate(AT):
        p=P.get((n,PICK.get(str(n),0))) or P[n,0]; x,sr=sf.read(os.path.join(src,p['file'].replace('.wav','.flac')),dtype='float32'); x=x if x.ndim==1 else x.mean(1); S=C.sounds(p['ph'],p['sec']); a,b=S[0][1],min(S[-1][2],p['sec']); a=max(0.,a); room=end-t; k=1.
        if b-a>room: k=min(1.22,(b-a)/room); x=faster(x,sr,k); S=[[s,u/k,v/k,w] for s,u,v,w in S]; a/=k; b/=k
        y=resample_poly(x,1,sr//24000).astype('float32'); g=np.sqrt(np.mean(y[np.abs(y)>np.abs(y).max()*.05]**2)); y=y/g*.10; m=np.abs(y).max(); y=y*min(1.,.97/m); sf.write(os.path.join(out,f'{n:02d}.wav'),y,24000)
        W=[]; ws=p['text'].replace('،','').replace('.','').replace('؟','').replace('!','').split(); L=[[]]
        for c,u in p['ph']:
            if c in' |': L.append([])
            else: L[-1].append(u/k)
        L=[l for l in L if l]
        for i,w in enumerate(ws[:len(L)]): W.append((w,round(L[i][0]-a,3),round((L[i+1][0] if i+1<len(L) else b)-a,3)))
        res.append(dict(take=take,t=t,lead=round(a,4),who=p['who'],said=p['text'],mood=mood,dur=round(b-a,3),ph=[(' ' if s=='-' else s,round(u-a,3),round(v-a,3)) for s,u,v,_ in S],words=W,file=f'{n:02d}.wav')); print(f"{n:02d} {take:7}{t:6.2f}-{t+b-a:5.2f} (until {end}) faster x{k:.2f} err {p['err']} voice {p['voice']} clean {p['q']} | {p['text']}")
    json.dump(res,open(os.path.join(out,'call.json'),'w'),ensure_ascii=False)
if __name__=='__main__': main(*sys.argv[1:])
