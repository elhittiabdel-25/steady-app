"""The single sounds come straight from their makers (freesound.org), not from the ESC-50 collection, whose licence forbids selling.
Runs on GitHub: finds for each clip we use the same seconds in the original recording, and keeps only those. python3 originals.py <out> <list.json>"""
import sys,os,re,io,json,html,time,subprocess,urllib.request,numpy as np
from scipy.signal import fftconvolve
SR=44100; UA={'User-Agent':'Mozilla/5.0 (X11; Linux x86_64) steady-game-sounds'}
def get(u):
    for k in range(4):
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=60).read()
        except Exception as e: err=e; time.sleep(3+5*k)
    raise err
def pcm(b): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i','-','-f','f32le','-ac','1','-ar',str(SR),'-'],input=b,capture_output=True).stdout,'<f4')
def main(out,lst):
    os.makedirs(out,exist_ok=True); log=[]
    for name in json.load(open(lst)):
        i=name.split('-')[1]; r=dict(clip=name,id=i)
        try:
            page=get(f'https://freesound.org/s/{i}/').decode('utf8','replace')
            m=re.search(r'https?://[^"\']*?/previews/[^"\']*?-hq\.(?:ogg|mp3)',page) or re.search(r'https?://[^"\']*?/previews/[^"\']*?\.(?:ogg|mp3)',page); assert m,'no preview'
            t=re.search(r'<title>(.*?)</title>',page,re.S); r['title']=html.unescape(t[1]).strip() if t else ''
            r['licence']=sorted(set(re.findall(r'creativecommons\.org/(?:licenses|publicdomain)/[a-z+-]+(?:/\d\.\d)?',page)))[:3]; r['preview']=m[0]
            x=pcm(get(m[0])); y=pcm(get(f'https://raw.githubusercontent.com/karolpiczak/ESC-50/master/audio/{name}.wav')); n=np.where(np.abs(y)>1e-4)[0]; y0=y; y=y[:n[-1]+1] if len(n) else y
            X=np.r_[np.zeros(len(y)),x,np.zeros(len(y))]; c=fftconvolve(X,y[::-1],'valid'); e=np.r_[0,np.cumsum(X**2)]; c=c/(np.sqrt(np.maximum(e[len(y):]-e[:-len(y)],1e-9))*np.sqrt((y**2).sum())+1e-9); k=int(np.argmax(np.abs(c))); how='wave'
            if abs(c[k])<.6:   # another mix of the two sides: compare how loud it is from moment to moment instead
                h=441; f=lambda v:np.sqrt((v[:len(v)//h*h].reshape(-1,h)**2).mean(1)); p,q=f(X),f(y); q0=q-q.mean(); d=np.array([((p[i:i+len(q)]-p[i:i+len(q)].mean())*q0).sum()/(np.std(p[i:i+len(q)])*np.std(q)*len(q)+1e-9) for i in range(len(p)-len(q)+1)]); k=int(np.argmax(d))*h; c=np.zeros(len(X)); c[k]=d.max(); how='loudness'
            r.update(at=round((k-len(y))/SR,3),match=round(float(c[k]),3),how=how,long=round(len(x)/SR,1)); x=X
            z=x[k:k+len(y0)]; z=np.pad(z,(0,len(y0)-len(z))); g=np.sqrt((y**2).sum()/max((z[:len(y)]**2).sum(),1e-9)); z=z*g
            subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-sample_fmt','s16',f'{out}/{name}.flac'],input=z.astype('<f4').tobytes(),check=True)
        except Exception as e: r['error']=repr(e)[:200]
        log.append(r); print(json.dumps(r,ensure_ascii=False),flush=True); time.sleep(1.5)
    json.dump(log,open(f'{out}/originals.json','w'),ensure_ascii=False,indent=0)
if __name__=='__main__': main(*sys.argv[1:])
