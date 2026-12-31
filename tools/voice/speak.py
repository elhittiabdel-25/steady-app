"""text -> sounds: the dictionary the voices were trained with (misaki), names the way we say them, stage marks.
marks: *word* stressed, **word** strongly stressed, word~ drawn out, | a breath"""
import re
from misaki import en
from misaki.en import apply_stress
from kokoro_onnx.tokenizer import Tokenizer
TK=Tokenizer()
NAMES={k.lower():v for k,v in dict(Yassine='jɑsˈin',Hamza='hˈɑmzə',Salma='sˈɑlmə',Khadija='kədˈiʤə',Karim='kəɹˈim',Inès='inˈɛs',Julien='ʒˌuljˈɛn',Nabil='nəbˈil',Mehdi='mˈɛdi',Farid='fəɹˈid',Bennani='bɛnˈɑni',Bennanis='bɛnˈɑniz',Alaoui='ˌɑləwˈi',Dupont='dupˈɔnt',Minou='minˈu',Monsieur='məsjˈɜ',Madame='mədˈɑm',Mesdames='mAdˈɑm',Bon='bˈɔn',Bonjour='bɔnʒˈʊɹ',Bonsoir='bɔnswˈɑɹ',Merci='mɛɹsˈi',Anas='ˈɑnəs',Adam='ˈædəm',Agadir='ˌɑɡədˈɪɹ',Meknès='mɛknˈɛs',Fès='fˈɛs',Rabat='ɹəbˈɑt',Marrakech='mˌɑɹəkˈɛʃ',Tangier='tænʤˈɪɹ',Lyon='liˈOn',Montpellier='mˌɔnpɛljˈA',Théo='tˈAO',Léa='lˈAə',DELE='dˈɛlA',Montréal='mˌɑntɹiˈɔl',Clio='klˈiO',Nadia='nˈɑdjə',Lina='lˈinə',Sara='sˈɑɹə',Fatma='fˈɑtmə',Mama='mˈɑmə',Allah='əlˈɑ',Inshallah='ˌɪnʃəlˈɑ',Hamdullah='hˌɑmdulˈɑ',Yalla='jˈɑlə',Ya='jˈɑ',Couscous='kˈuskus',Tajine='təʒˈin',Tagine='təʒˈin',DataNova='dˌATənˈOvə',TextFlow='tˈɛkstflˌO',Hm='hˈəm',Hmm='hˈəm',Samir='səmˈɪɹ',Msemen='məsˈɛmən',Lalla='lˈɑlə',Zhor='zˈɔɹ',Yesss='jˈɛs',Booooo='bˈu',Muy='mˈui',bien='bjˈɛn',Phew='fjˈu',Shala='ʃˈɑlə',Mm='ˈəm',Mhm='əmhˈʌm',Mmhm='əmhˈʌm',Ha='hˈɑ',Haha='hˌɑhˈɑ',Ugh='ˈʌɡ',Pff='pˈəf',Psst='pˈɪst',Oof='ˈuf',Roux='ɹˈu',Durand='dəɹˈɑn',Sophie='sˈOfi',Lambert='lˈæmbəɹt',Marc='mˈɑɹk',Karl='kˈɑɹl',CRM='sˌiˌɑɹˈɛm',HR='ˌAʧˈɑɹ',SUV='ˌɛsjˌuvˈi',SMS='ˌɛsˌɛmˈɛs',WhatsApp='wˈʌtsˌæp',Kamal='kəmˈɑl',Jawad='ʤəwˈɑd',Enas='ɪnˈɑs',Safa='sˈɑfə',Dabbagh='dəbˈɑɡ',AlDabbagh='ˌældəbˈɑɡ',Mishmish='mˈɪʃmɪʃ',Rabab='ɹəbˈɑb',Tamer='tˈɑməɹ',Layan='ləjˈɑn',Dalal='dəlˈɑl',Burhan='bʊɹhˈɑn',Marwan='mˈɑɹwɑn',Khalil='kəlˈil',Yasmine='jɑzmˈin',Samira='səmˈɪɹə',Sharjah='ʃˈɑɹʤə',Eid='ˈid',Dirham='dˈɪɹəm',Dirhams='dˈɪɹəmz',Tariq='tˈɑɹɪk',Ghassan='ɡəsˈɑn').items()}
E2M=[('aɪ','I'),('aʊ','W'),('dʒ','ʤ'),('eɪ','A'),('tʃ','ʧ'),('ɔɪ','Y'),('oʊ','O'),('əl','ᵊl'),('ɚ','əɹ'),('ɜːɹ','ɜɹ'),('ɜː','ɜɹ'),('ɪə','iə'),('ɾ','T'),('ʔ','t'),('ɐ','ə'),('r','ɹ'),('x','k'),('ː',''),('e','A'),('o','ɔ'),('̃','')]
def fallback(t):
    w=t.text; k=re.sub(r"[^\w]","",w.lower()); s=''
    if k not in NAMES and w.lower().endswith(("'s","’s")): k=re.sub(r"[^\w]","",w.lower()[:-2]); s='z'
    if k in NAMES: p=NAMES[k]; return (p+(('ᵻz' if p[-1] in 'szʃʧʤ' else 's' if p[-1] in 'ptkf' else 'z') if s else ''),4)
    p=TK.phonemize(w,'en-us').strip().replace(' ','')
    for a,b in E2M: p=p.replace(a,b)
    return p or '',2
G=en.G2P(trf=False,british=False,fallback=fallback)
def tidy(t,lang='en'):
    """what a person would say for what is written"""
    t=re.sub(r"\([^)]*\)"," ",t); t=t.replace('’',"'").replace('“','').replace('”','').replace('"','').replace('…','...').replace(' - ',', ').replace('–','-').replace('—',', '); t=re.sub(r"[\U0001F000-\U0001FFFF\u2600-\u27BF\uFE0F]","",t)
    t=re.sub(r"^[\s.]+","",t)   # a line that begins with "..." begins with silence (record.py)
    if lang!='en':
        if lang.startswith('fr'): t=re.sub(r"(\d),(\d)",r"\1 virgule \2",t); t=re.sub(r"\s?%"," pour cent",t); t=re.sub(r"\s+([?!:;])",r"\1",t)
        return re.sub(r"\s+"," ",t.replace('¿','').replace('¡','')).strip()
    t=re.sub(r"(?<=\d)\s?k\b"," thousand",t) if '€' not in t else t; t=re.sub(r"€\s?([\d.,]*\d)\s?k\b",r"\1 thousand euros",t); t=re.sub(r"€\s?([\d.,]*\d)",r"\1 euros",t); t=re.sub(r"\b(\d{1,2}):00\b",r"\1 o'clock",t); t=re.sub(r"\b(\d{1,2}):(\d\d)\b",r"\1 \2",t); t=re.sub(r"(?<=\d)\s?%"," percent",t); t=re.sub(r"\bvs\.?\b","versus",t); t=re.sub(r"\s*/\s*"," or ",t); return re.sub(r"\s+"," ",t).strip()
def sounds(text,lang='en'):
    """[(word, sounds, stress 0..2, drawn out, space after)], breaths as ('|',…)"""
    ws=re.findall(r"\S+",tidy(text,lang)); mark=[]; plain=[]
    for w in ws:
        if w=='|': mark.append((len(plain),'|')); continue
        st=2 if w.count('**')>=2 else 1 if w.count('*')>=2 else 0; plain.append((w.replace('*','').replace('~',''),st,w.count('~')))
    if lang!='en':
        out=[]
        for w,st,dr in plain: out.append([w,st,dr])
        ph=TK.phonemize(' '.join(w for w,_,_ in plain),lang).strip().split(' '); r=[(plain[min(i,len(plain)-1)][0],p,plain[min(i,len(plain)-1)][1],plain[min(i,len(plain)-1)][2],True) for i,p in enumerate(ph)]
    else:
        s=' '.join(w for w,_,_ in plain); own=[]; [own.extend([i]*len(w)+[i]) for i,(w,_,_) in enumerate(plain)]; 
        for i,(w,_,_) in enumerate(plain):   # names keep our way of saying them even when the dictionary has another
            pass
        _,tk=G(s); r=[]; c=0
        for t in tk:
            j=s.find(t.text,c) if t.text else c; j=c if j<0 else j; c=j+len(t.text); i=own[min(j,len(own)-1)]; w,st,dr=plain[i]; p=t.phonemes or ''; k=re.sub(r"[^\w]","",t.text.lower())
            if k in NAMES: p=NAMES[k]
            if st and re.search(r"[a-zA-Zɑ-ʯæðŋɹᵊ]",p) and p not in '.,!?;:': p=apply_stress(p,1 if st==1 else 2) if 'ˈ' not in p else p
            r.append((t.text,p,st,dr,bool(t.whitespace)))
        for n,(i,_) in enumerate(mark):   # breaths go after the i-th written word
            k=0; seen=0
            for q,x in enumerate(r):
                if seen>=i: k=q; break
                if x[0]!='|' and x[4]: seen+=1
                k=q+1
            r.insert(k,('|','|',0,0,True))
    return r
if __name__=='__main__':
    import sys
    for t in ("Mum told me **everything.**","And you're *never* | even **there!**","Yassine, Khadija's cake and Inès's report cost €2,500.","It's at 11:30, 8% more than in 1999. (shrugs)","Hm. Tangier? No way!","Wow~."): print([ (a,b,c,d) for a,b,c,d,e in sounds(t)])
    print(sounds("Attendez. Ce chiffre de 3,1 %, il est comparé à quoi ?",'fr-fr'))
