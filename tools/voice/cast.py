"""Who sounds like what: blends of the free voices (timbre), the melody they borrow, their pitch and pace."""
import re, numpy as np, kok, moods
# t: blend of voices, p: whose melody, pitch in semitones, rng: how lively, speed, body: chest, air: brightness
P=dict(
 you_a=dict(t={'am_michael':.65,'em_alex':.35}), you_b=dict(t={'am_michael':.75,'am_liam':.25}), you_c=dict(t={'am_michael':.5,'am_onyx':.5}),
 hamza_a=dict(t={'am_fenrir':.6,'bm_lewis':.4}), hamza_b=dict(t={'am_fenrir':.55,'pm_alex':.45}), hamza_c=dict(t={'am_fenrir':.6,'hm_psi':.4}),
 yassine=dict(t={'am_puck':.65,'em_santa':.35},pitch=1.2,rng=1.12,speed=1.05,air=1.),                       # your friend, lively
 christian=dict(t={'am_onyx':.55,'bm_george':.45},pitch=-.8,speed=.98,body=1.5),                             # your manager, fifties
 karim=dict(t={'am_eric':.6,'im_nicola':.4},pitch=-1.2,speed=1.0),                                            # developer, calm
 julien=dict(t={'am_liam':.6,'bm_fable':.4},pitch=1.0,speed=1.04,air=1.),                                     # Paris office
 mehdi=dict(t={'am_echo':.55,'hm_omega':.45},pitch=1.0,rng=1.15,speed=1.06,air=2.),                           # the too smooth salesman
 nabil=dict(t={'am_adam':.4,'hm_psi':.6},pitch=1.6,speed=1.05),                                            # Yassine's friend
 bruno=dict(t={'bm_daniel':.7,'zm_yunjian':.3},pitch=-.6,rng=1.1,body=1.),                                     # car dealer
 marc=dict(t={'bm_fable':.55,'am_onyx':.45},pitch=.2),                                                        # DataNova
 karl=dict(t={'am_adam':.55,'zm_yunyang':.45},pitch=-.2,air=1.),                                              # at the airport
 theo=dict(t={'am_liam':.5,'zm_yunxi':.5},pitch=2.6,speed=1.0,rng=.9,air=1.),                                 # teenager upstairs
 vendor=dict(t={'hm_omega':.55,'jm_kumo':.45},pitch=-2.2,rng=1.15,speed=.97,body=1.5),                        # the seller in Fes
 farid=dict(t={'bm_lewis':.6,'hm_psi':.4},pitch=-1.4,speed=1.05,body=1.5),                                    # the caterer
 witness=dict(t={'bm_daniel':.6,'jm_kumo':.4},pitch=-2.4,speed=.92,body=1.),                                  # an older man in the street
 alaoui=dict(t={'bm_george':.5,'im_nicola':.5},pitch=-1.6,speed=.94,body=1.),                                 # the family doctor
 mum=dict(t={'bf_emma':.5,'if_sara':.5},pitch=-2.0,speed=.93,rng=1.05,body=1.5,air=-1.),                      # sixty, warm
 salma=dict(t={'af_heart':.7,'ef_dora':.3},pitch=.3,speed=1.03),                                              # your sister
 nadia=dict(t={'af_sarah':.6,'hf_alpha':.4},pitch=-.4,speed=1.02),                                            # colleague, data team
 ines=dict(t={'af_bella':.55,'ff_siwis':.45},pitch=1.0,speed=1.07,rng=1.08,air=1.),                           # marketing, quick
 lina=dict(t={'af_nova':.5,'jf_alpha':.5},pitch=-.3),                                                         # data
 roux=dict(t={'bf_isabella':.5,'ff_siwis':.5},pitch=-2.6,speed=.90,air=-1.5),                                 # the old neighbour
 durand=dict(t={'af_kore':.6,'bf_alice':.4},pitch=-1.6,speed=1.0,rng=.9),                                     # police officer
 bennani=dict(t={'af_aoede':.55,'if_sara':.45},pitch=-1.0,speed=.97),                                         # bank adviser
 lea=dict(t={'af_sky':.55,'pf_dora':.45},pitch=1.2,speed=1.05),                                               # buys a bike
 sophie=dict(t={'ff_siwis':1.},pitch=-1.4,lang='fr-fr'),                                                      # the director, in French
 khadija=dict(t={'hf_beta':.75,'bf_lily':.25},pitch=-2.2,speed=.95,rng=1.12,body=1.5,air=-1.),                  # the aunt
 youw=dict(t={'af_bella':.55,'bf_emma':.45},pitch=-.7,speed=1.0,rng=1.03),                                  # the heroine of the public game
 yasmine=dict(t={'af_jessica':.45,'af_heart':.55},pitch=1.1,rng=1.12,speed=1.06,air=1.),                    # her friend, lively
 examiner=dict(t={'ef_dora':1.},pitch=.0,lang='es'))
P['you']=P['you_a']; P['hamza']=P['hamza_a']
def line(who,text,mood='neutral',speed=1.,pitch=0.,rng=1.,k=1.,slope=None,**kw):
    """one spoken line. k: how strongly the mood is played"""
    c=P[who] if isinstance(who,str) else who; p,r,s,br,dv,lv,sl=moods.M[mood]; o=kok.say(text,c['t'],prosody=c.get('p'),pitch=c.get('pitch',0)+p*k+pitch,rng=c.get('rng',1)*(1+(r-1)*k)*rng,speed=c.get('speed',1)*(1+(s-1)*k)*speed,slope=sl*k if slope is None else slope,exag=c.get('exag',1.),lang=c.get('lang','en'),**kw)
    a=moods.colour(o['a'],(p,r,s,br*k,dv*k,lv*k,sl),c.get('body',0.),c.get('air',0.)); y,off=moods.trim(a); o.update(a=y,ph=[(x,a_-off,b-off,w) for x,a_,b,w in o['ph']],words=[(w,a_-off,b-off) for w,a_,b in o['words']]); return o
