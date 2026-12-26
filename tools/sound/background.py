"""People in the background (colleagues, a television next door, a station announcement), in the language of the country the story plays in.
Runs on GitHub with Supertonic 3 (OpenRAIL-M: allowed in published apps). python3 background.py <out>; voices.py and places.py read the files."""
import sys,os,json
NEWS="مساء الخير. إليكم أهمّ أخبار المساء. شهدت المدينة اليوم حركة سير كثيفة بسبب أعمال الصيانة في عدد من الشوارع الرئيسية. وفي الاقتصاد، أُعلن اليوم عن برنامج جديد لدعم المشاريع الصغيرة، وسيبدأ التسجيل في الأسبوع القادم. وفي الرياضة، يستعد الفريق الوطني لمباراته القادمة، وقال المدرّب إن جميع اللاعبين في حالة جيدة. وأخيرًا الطقس: تنخفض درجات الحرارة قليلًا ابتداءً من يوم غد، مع رياح خفيفة على الساحل. طابت ليلتكم."
# name: (language, voice, text)
AR=dict(
 w1a=('ar','M2',"أرسلت لك الأرقام هذا الصباح، هل اطّلعت عليها؟"),w1b=('ar','F1',"ليس بعد، كنت في اجتماع حتى الآن."),w1c=('ar','M2',"لا بأس. نراجعها معًا بعد الغداء."),w1d=('ar','F1',"ممتاز، شكرًا لك."),
 w2a=('ar','F2',"نعم، تفضّل، أنا أسمعك."),w2b=('ar','F2',"حسنًا، سأرسل لك الملف اليوم."),w2c=('ar','F2',"شكرًا جزيلًا، نهارك سعيد."),
 w3a=('ar','M3',"هل نلتقي غدًا صباحًا قبل الاجتماع؟"),w3b=('ar','F3',"نعم، نحو التاسعة، إن كان يناسبك."),w3c=('ar','M3',"ممتاز، إلى الغد."),
 gym1=('ar','M4',"هيّا، مرّتان أخريان. أحسنت، واصل."),gym2=('ar','M4',"ممتاز. استرح دقيقة."),
 mall=('ar','F4',"انتباه من فضلكم. يغلق المركز أبوابه بعد ثلاثين دقيقة. شكرًا لزيارتكم."),
 tram1=('ar','F5',"المحطة القادمة، المرسى."),tram2=('ar','F5',"المحطة القادمة، المحطة المركزية. للانتقال إلى الخط الثاني، يرجى النزول هنا."),
 air1=('ar','F4',"انتباه من فضلكم. على المسافرين إلى طنجة التوجّه إلى البوابة الثانية عشرة."),air2=('ar','M5',"النداء الأخير للمسافرين إلى إسطنبول. يرجى التوجّه إلى البوابة السابعة."),
 news=('ar','M5',NEWS))
EN=dict(
 w1a=('en','M2',"I sent you the numbers this morning, did you have time to look?"),w1b=('en','F1',"Not yet, I was in a meeting until now."),w1c=('en','M2',"No rush. We can check them after lunch."),w1d=('en','F1',"Perfect, thank you."),
 w2a=('fr','F2',"Bonjour, oui, je vous écoute."),w2b=('fr','F2',"D'accord, je vous envoie le dossier dans la journée."),w2c=('fr','F2',"Merci beaucoup, bonne journée à vous."),
 w3a=('fr','M3',"On se retrouve demain matin pour la réunion ?"),w3b=('fr','F3',"Oui, vers neuf heures, si ça te va."),w3c=('fr','M3',"Très bien, à demain."),
 gym1=('en','M4',"Come on, two more. That's it, keep going."),gym2=('en','M4',"Good. Take a minute."),
 mall=('fr','F4',"Votre attention, s'il vous plaît. Le magasin fermera ses portes dans trente minutes. Merci de votre visite."),
 tram1=('fr','F5',"Prochain arrêt : place des Nations unies."),tram2=('fr','F5',"Prochain arrêt : gare centrale. Correspondance avec la ligne deux."),
 air1=('fr','F4',"Votre attention, s'il vous plaît. Les passagers du vol à destination de Tanger sont invités à se présenter porte douze."),air2=('en','M5',"Attention please. This is the final call for passengers travelling to Lisbon. Please go to gate seven."),
 news=AR['news'])
if __name__=='__main__':
    import soundfile as sf,numpy as np; from supertonic import TTS; m=TTS(auto_download=True); o=sys.argv[1]; os.makedirs(o,exist_ok=True)
    for l,d in(('ar',AR),('en',EN)):
        for k,(g,v,t) in d.items():
            y,_=m.synthesize(t,voice_style=m.get_voice_style(voice_name=v),lang=g,total_steps=16,speed=1.); y=np.asarray(y,'float32').squeeze(); sf.write(f'{o}/{l}_{k}.flac',y,44100); print(l,k,round(len(y)/44100,2),flush=True)
