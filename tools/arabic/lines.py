"""Every Arabic line somebody says aloud, with its mood, for the recorder -> lines.json   (python3 lines.py)"""
import sys,os,json,re
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,os.path.join(H,'..','voice'))
import record as R
R.APP=os.path.join(H,'..','..','app','src','main','assets','ar')
SAY=json.load(open(os.path.join(H,'say.json')))
FIX=[('الـاثنين وسبعين','الاثنين والسبعين'),('\u0640',''),(r'[^\w\s.,،؛؟?!¿¡:…%«»"()/\'\u064B-\u0652-]',''),(r'أ/ب','ألف باء'),(r'%',' بالمئة'),(r'[«»"]',''),(r'\s*\([^)]*\)\s*',' '),(r'…','...'),(r'\s+',' ')]
def spoken(t):
    x=SAY.get(t,t)
    for a,b in FIX: x=re.sub(a,b,x)
    return x.strip()
def lines(): return [dict(key=R.key_of(w,t),who=w,text=t,say=spoken(t),mood=m,k=k) for (w,t),(m,k) in R.lines().items()]
if __name__=='__main__':
    L=lines(); json.dump(L,open(os.path.join(H,'lines.json'),'w'),ensure_ascii=False,indent=0)
    odd=[l for l in L if re.search(r'[^\u0621-\u063A\u0641-\u0652 .,،؛؟!:\-]',l['say'])]; print(len(L),'lines',sum(len(l['say']) for l in L),'characters;',len(odd),'with something unusual')
    for l in odd: print('  ',l['who'],'|',l['say'])
