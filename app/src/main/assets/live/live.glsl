//@body.vert
layout(location=0) in vec3 p; layout(location=1) in vec4 n; layout(location=2) in vec2 uv; layout(location=3) in vec4 c; layout(location=4) in vec4 a;
#if BONES
layout(location=5) in uvec4 bi; layout(location=6) in vec4 bw;
#endif
layout(location=7) in vec3 rest;
uniform mat4 VP,SM; uniform vec4 uvs,wuv; uniform vec2 lag,pull; uniform vec3 eye,L;
out vec3 P; out vec3 N; out vec2 U; out vec2 UW; out vec3 C; out vec4 A; out vec3 S; out vec2 HP;
#if BONES
layout(std140) uniform Bones{ vec4 B[240]; };
#else
uniform vec4 M[3];
#endif
void main(){
  vec3 q=p;
#if MAT==2
  q+=vec3(a.w*lag.x,-a.w*lag.y,0.);
#endif
  vec4 h=vec4(q,1.);
#if BONES
  ivec4 i=ivec4(bi)*3;
  vec4 r0=B[i.x]*bw.x+B[i.y]*bw.y+B[i.z]*bw.z+B[i.w]*bw.w, r1=B[i.x+1]*bw.x+B[i.y+1]*bw.y+B[i.z+1]*bw.z+B[i.w+1]*bw.w, r2=B[i.x+2]*bw.x+B[i.y+2]*bw.y+B[i.z+2]*bw.z+B[i.w+2]*bw.w;
#else
  vec4 r0=M[0],r1=M[1],r2=M[2];
#endif
  P=vec3(dot(r0,h),dot(r1,h),dot(r2,h)); N=normalize(vec3(dot(r0.xyz,n.xyz),dot(r1.xyz,n.xyz),dot(r2.xyz,n.xyz)));
  U=uv*uvs.xy+uvs.zw; UW=U*wuv.xy+wuv.zw; C=c.rgb; A=vec4(a.xy,a.z*.25,a.w); S=(SM*vec4(P+N*.025,1.)).xyz*.5+.5;
#if MOUTH && TEX
  A.x*=smoothstep(-.20,.30,n.z);   // the inner side of the teeth
#endif
  HP=vec2(dot(rest,vec3(.49206,.82009,.28704)),dot(rest,vec3(-.86268,.47448,.17254))); gl_Position=VP*vec4(P,1.);
  // the end of a hijab lies on the robe, also when the robe moves with the arms: a little closer to the eye than it is
  if(pull.x>0.){ float k=pull.x*(1.-smoothstep(pull.y-.7,pull.y,p.y))*(1.+2.2*smoothstep(.1,-.4,n.z)); vec4 g=VP*vec4(P+normalize(eye-P)*k,1.); gl_Position.z=g.z/g.w*gl_Position.w; S=(SM*vec4(P+N*.025+L*k,1.)).xyz*.5+.5; }
}
//@body.frag
precision highp float; precision highp sampler2DShadow;
in vec3 P; in vec3 N; in vec2 U; in vec2 UW; in vec3 C; in vec4 A; in vec3 S; in vec2 HP; out vec4 o;
uniform vec3 eye,L,Lc,Sc,Rd,Rc,Pp,Pc,Ac,Pn; uniform float thr,soft,hatchK,texel;
uniform sampler2DShadow sm; uniform sampler2D tex,wri,noi; uniform vec4 W; uniform vec3 ec[2]; uniform mat3 er[2]; uniform vec3 iris; uniform float pup; uniform vec2 lids; uniform vec4 grade; uniform vec4 tint;
// soft noise from a small picture of random dots
float ns(vec2 p){ vec2 i=floor(p),f=p-i; f=f*f*(3.-2.*f); return texture(noi,(i+f+.5)/256.).r; }
float shadow(){
  if(S.z>1.||S.x<0.||S.y<0.||S.x>1.||S.y>1.) return 1.;
  float z=S.z-.0012,t=texel*1.4,s=0.;
#if FINE
  for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) s+=texture(sm,vec3(S.xy+vec2(float(i),float(j))*t,z)); s/=9.;
#else
  t*=.72; s=texture(sm,vec3(S.xy+vec2(t,t),z))+texture(sm,vec3(S.xy+vec2(-t,t),z))+texture(sm,vec3(S.xy+vec2(t,-t),z))+texture(sm,vec3(S.xy+vec2(-t,-t),z)); s*=.25;
#endif
  return smoothstep(.30,.70,s); }
void main(){
#if MAT==4
  o=vec4(C,1.);
#elif MAT==5
  o=vec4(texture(tex,U).rgb,1.);
#else
  vec3 n=normalize(N),v=normalize(eye-P),b=C; float spec=A.y,ao=A.x; if(!gl_FrontFacing) n=-n;
#if TEX
  b=texture(tex,U).rgb;
#endif
#if MAT!=3
  b=mix(b*(tint.a>1.5?vec3(1.):tint.rgb),tint.rgb*dot(b,vec3(.30,.59,.11)),tint.a>1.5?step(max(b.r,.01)*1.35,b.b):tint.a);   // the colours the player chose; above 1.5: only what is blue (collar, cuffs, hems)
#endif
#if WRI
  if(UW.x>0.&&UW.x<1.&&UW.y>0.&&UW.y<1.) b=mix(b,b*vec3(.30,.20,.20),clamp(dot(textureLod(wri,UW,max(log2(max(length(dFdx(UW)),length(dFdy(UW)))*1024.),0.)),W),0.,1.));
#endif
  float ndl=dot(n,L),sh=shadow(),lidsh=1.;
#if MAT==3
  int e=A.w>.5?1:0; vec3 u=normalize(P-ec[e]),d=u*er[e]; float an=acos(clamp(d.z,-1.,1.)),ri=.50,rp=.215*pup;
  b=mix(vec3(.97,.95,.92),vec3(.86,.70,.66),smoothstep(.75,1.25,abs(d.x)*1.3));
  float ray=ns(vec2(atan(d.y,d.x)*9.+64.,an*6.))*.35+.75; vec3 ic=iris*ray*(1.+.55*smoothstep(.1,-.55,d.y/max(sin(an),.01)*step(rp,an)));
  ic=mix(ic,iris*.28,smoothstep(ri*.76,ri*.97,an)); b=mix(b,ic,1.-smoothstep(ri-.02,ri+.02,an)); b=mix(b,vec3(.035,.025,.03),1.-smoothstep(rp-.02,rp+.02,an));
  lidsh=1.-.52*smoothstep(lids[e]-.30,lids[e]-.12,u.y);
#endif
#if MAT==2
  b*=.62+.55*ns(vec2(U.x*34.,U.y*1.6+U.x*3.))+.28*ns(vec2(U.x*80.,U.y*2.5));
#endif
#if ROOM
  float st=.5;
#else
  float st=ns(vec2(HP.x*7.,HP.y*62.)+128.)*.65+ns(vec2(HP.x*16.,HP.y*130.)+128.)*.35;
#endif
  float t=min(smoothstep(-soft,soft,ndl-thr+A.z+(st-.5)*hatchK),sh);
#if MAT==3
  t=.55+.45*sh;
#endif
  vec3 col=b*(mix(Sc,Lc,t)+Lc*.09*smoothstep(.62,.72,ndl)*t);
#if MAT!=3
  col*=mix(1.,.62,1.-smoothstep(-.75,-.35,ndl+A.z+(st-.5)*hatchK*1.6));
#endif
  col*=mix(Ac,vec3(1.),smoothstep(0.,1.,ao));
#if MAT==0
  col=mix(vec3(.085,.022,.03),col,smoothstep(.02,.10,ao)); float open=smoothstep(.02,.16,ao);
#elif MOUTH
  float open=smoothstep(.02,.55,ao); col=mix(vec3(.085,.022,.03),col,open);   // teeth far back in the mouth are in the dark, whatever the light in the room
#else
  const float open=1.;
#endif
  col*=mix(vec3(.42,.36,.46),vec3(1.),lidsh);
  // the phone or a lamp close by
  if(dot(Pc,Pc)>.0001){ vec3 q=Pp-P; float d2=dot(q,q); q/=sqrt(d2); float dirl=step(.1,dot(Pn,Pn)); float em=mix(1.,smoothstep(.30,.92,dot(-q,Pn)),dirl); float pl=dot(n,q)*.65+.35; float ps=smoothstep(.25,.45,pl)*.75+smoothstep(.62,.78,pl)*.25;
    col+=(b*.85+.15)*Pc*ps/(1.+d2*mix(.16,.045,dirl))*mix(.35,1.,ao)*open*em; }
#if MAT!=3 && !ROOM
  float f=1.-max(dot(n,v),0.),r0=MAT==0?.77:.50,rd=dot(n,Rd); col+=(b*.84+.10)*Rc*smoothstep(r0,r0+.16,f*(.35+.95*max(rd,0.)))*smoothstep(-.05,.25,rd)*mix(.3,1.,ao)*open;
#endif
  vec3 hv=normalize(L+v);
#if MAT==1 && !ROOM
  if(spec>.02) col+=Lc*smoothstep(.32,.42,pow(max(dot(n,hv),0.),mix(18.,60.,step(.5,spec)))*spec)*.30*t;
#endif
#if MAT==2
  col+=(min(b*2.,vec3(.40))+.09)*Lc*smoothstep(.80,.90,dot(n,hv)+(ns(vec2(U.x*46.,U.y*2.))-.5)*.30)*.75*t;
#endif
#if MAT==3
  vec3 gz=er[e]*vec3(0.,0.,1.); col=mix(col,.55+.45*Lc,smoothstep(.980,.988,dot(u,normalize(v*.30+gz*.70+vec3(-.17,.24,.0))))*.95); col=mix(col,vec3(.8),smoothstep(.988,.994,dot(u,normalize(v*.30+gz*.70+vec3(.20,-.20,.0))))*.35);
#endif
  o=vec4(mix(vec3(dot(col,vec3(.30,.59,.11))),col,grade.w)*grade.rgb,1.);
#endif
}
//@hull.vert
layout(location=0) in vec3 p; layout(location=1) in vec4 n; layout(location=3) in vec4 c; layout(location=4) in vec4 a;
#if BONES
layout(location=5) in uvec4 bi; layout(location=6) in vec4 bw; layout(std140) uniform Bones{ vec4 B[240]; };
#else
layout(location=5) in vec4 hn; uniform vec4 M[3];
#endif
uniform mat4 VP; uniform vec3 eye; uniform float px,hk; uniform vec2 vp,lag,pull;
void main(){
  vec4 h=vec4(p,1.);
#if MAT==2
  h.xyz+=vec3(a.w*lag.x,-a.w*lag.y,0.);
#endif
#if BONES
  ivec4 i=ivec4(bi)*3; vec3 m=n.xyz;
  vec4 r0=B[i.x]*bw.x+B[i.y]*bw.y+B[i.z]*bw.z+B[i.w]*bw.w, r1=B[i.x+1]*bw.x+B[i.y+1]*bw.y+B[i.z+1]*bw.z+B[i.w+1]*bw.w, r2=B[i.x+2]*bw.x+B[i.y+2]*bw.y+B[i.z+2]*bw.z+B[i.w+2]*bw.w;
#else
  vec4 r0=M[0],r1=M[1],r2=M[2]; vec3 m=hn.xyz;
#endif
  vec3 P=vec3(dot(r0,h),dot(r1,h),dot(r2,h)),N=vec3(dot(r0.xyz,m),dot(r1.xyz,m),dot(r2.xyz,m));
  float d=length(eye-P); vec4 g=VP*vec4(P,1.),g2=VP*vec4(P+N*.01,1.); vec2 s=(g2.xy/g2.w-g.xy/g.w)*vp; float l=length(s); vec2 dir=l>1e-6?s/l:vec2(0.); float k=clamp(l/(.01*px/d)*1.6,0.,1.);
  g.xy+=dir*k*c.a*4.*hk*2./vp*g.w; g.z+=.0004*g.w;
  if(pull.x>0.){ vec4 q=VP*vec4(P+normalize(eye-P)*pull.x*(1.-smoothstep(pull.y-.7,pull.y,p.y))*(1.+2.2*smoothstep(.1,-.4,n.z)),1.); g.z=(q.z/q.w+.0004)*g.w; }
  gl_Position=g;
}
//@hull.frag
precision mediump float; out vec4 o; void main(){ o=vec4(.045,.035,.045,1.); }
//@depth.vert
layout(location=0) in vec3 p; layout(location=4) in vec4 a;
#if BONES
layout(location=5) in uvec4 bi; layout(location=6) in vec4 bw; layout(std140) uniform Bones{ vec4 B[240]; };
#else
uniform vec4 M[3];
#endif
uniform mat4 SM; uniform vec2 lag;
void main(){
  vec4 h=vec4(p,1.);
#if MAT==2
  h.xyz+=vec3(a.w*lag.x,-a.w*lag.y,0.);
#endif
#if BONES
  ivec4 i=ivec4(bi)*3; vec4 r0=B[i.x]*bw.x+B[i.y]*bw.y+B[i.z]*bw.z+B[i.w]*bw.w, r1=B[i.x+1]*bw.x+B[i.y+1]*bw.y+B[i.z+1]*bw.z+B[i.w+1]*bw.w, r2=B[i.x+2]*bw.x+B[i.y+2]*bw.y+B[i.z+2]*bw.z+B[i.w+2]*bw.w;
#else
  vec4 r0=M[0],r1=M[1],r2=M[2];
#endif
  gl_Position=SM*vec4(dot(r0,h),dot(r1,h),dot(r2,h),1.);
}
//@depth.frag
precision mediump float; void main(){}
//@full.vert
out vec2 U; uniform float z; void main(){ vec2 q=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2)); U=q; gl_Position=vec4(q*2.-1.,z,1.); }
//@blur.frag
precision highp float; in vec2 U; out vec4 o; uniform sampler2D tex; uniform vec2 r; uniform vec4 g1,g2; uniform vec3 c1,c2; uniform float asp;
// out of focus: a round disc, and bright points stay bright
vec3 p(vec2 q){ vec3 c=texture(tex,q).rgb; return c*c*sqrt(c); }
void main(){
#if FAR
  vec3 s=p(U); float w=1.; for(int k=1;k<=3;k++){ int m=k*6; for(int i=0;i<m;i++){ float a=(float(i)+.5*float(k&1))*6.2831853/float(m); s+=p(U+vec2(cos(a),sin(a))*(float(k)/3.)*r); w+=1.; } } vec3 c=pow(s/w,vec3(.4));
#else
  vec3 c=texture(tex,U).rgb*.2; for(int i=0;i<8;i++){ float a=float(i)*.7853982; c+=texture(tex,U+vec2(cos(a),sin(a))*r*((i&1)==0?.85:.5)).rgb*.1; }
#endif
  vec2 q=U-g1.xy; q.y/=asp; c+=c1*exp(-dot(q,q)*g1.z)*g1.w*(1.-c); q=U-g2.xy; q.y/=asp; c+=c2*exp(-dot(q,q)*g2.z)*g2.w*(1.-c); o=vec4(c,1.); }
//@copy.frag
precision mediump float; in vec2 U; out vec4 o; uniform sampler2D tex; void main(){ o=vec4(texture(tex,U).rgb,1.); }
//@dot.vert
// dust and glows: x, y (screen), size, strength
uniform vec4 d[26]; uniform float asp; uniform float z; out vec2 q; out float s;
void main(){ vec4 k=d[gl_InstanceID]; q=vec2(float(gl_VertexID&1),float(gl_VertexID>>1))*2.-1.; s=k.w; gl_Position=vec4(k.xy+q*k.z*vec2(1.,asp),z,1.); }
//@dot.frag
precision mediump float; in vec2 q; in float s; out vec4 o; uniform vec3 col; void main(){ float r=dot(q,q); o=vec4(col*(s*max(exp(-r*3.2)-.041,0.)),1.); }
//@finish.frag
// darker corners, room for the words, film grain: one layer that multiplies
precision highp float; in vec2 U; out vec4 o; uniform sampler2D noi; uniform vec4 g; uniform float low,fade; uniform vec2 res;
void main(){ vec2 k=vec2((U.x-.5)/.78,((1.-U.y)-.40)/.66); float v=1.-.62*pow(clamp((length(k)-.55)/.6,0.,1.),1.3); float y=1.-U.y; float w=mix(.66,1.,smoothstep(0.,.13,y))*mix(1.,low,smoothstep(.56,.86,y)); float n=texture(noi,gl_FragCoord.xy/256.+g.xy).g-.5; o=vec4(vec3((v*w+n*.055)*fade*.5),1.); }
//@paint.frag
// a painted place: the part we see, its light, rain behind the glass, a beam from a window outside the frame
precision highp float; in vec2 U; out vec4 o; uniform sampler2D tex; uniform vec4 crop,grade,haze,beam; uniform float asp,t,rain,fine; uniform vec2 pane[6];
float inside(vec2 p){ float c=0.; int j=5; for(int i=0;i<6;i++){ vec2 a=pane[i],b=pane[j]; if((a.y>p.y)!=(b.y>p.y)&&p.x<(b.x-a.x)*(p.y-a.y)/(b.y-a.y)+a.x) c=1.-c; j=i; } return c; }
float band(float x,float a,float w){ float u=(x-a)/w; return u<0.||u>1.?0.:u<.35?u/.35:u<.6?1.-.8*(u-.35):.8*(1.-u)/.4; }
void main(){
  float y=1.-U.y; vec2 q=crop.xy+vec2(U.x,y)*crop.zw; vec3 c=texture(tex,q).rgb;
  if(rain>.5){ float g=inside(q); float n=mix(30.,78.,fine),u=(U.x+y/asp*.10)*n,k=floor(u),h=fract(sin(k*12.9898+3.)*43758.5453),h2=fract(h*57.31),f=fract((y/.8-t*(1.3+h*.9))/1.15+h2),l=mix(.075,.052,fine); float s=smoothstep(.16,.06,abs(fract(u)-.5))*step(f,l)*smoothstep(0.,.3,f/l); c=mix(c,vec3(.094,.16,.24),.20*g)+vec3(.89,.93,1.)*s*g*mix(.24,.40,fine); }
  c=mix(vec3(dot(c,vec3(.213,.715,.072))),c,grade.a)*grade.rgb;
  float x=.75+.9135*(U.x-.75)+.4067*y/asp; c=1.-(1.-c)*(1.-beam.rgb*beam.a*(band(x,.42,.62)+.7*band(x,.62,.20)));
  o=vec4(mix(c,haze.rgb,haze.a),1.); }
//@kept.frag
// a picture that was kept: over the new one, sliding away, or alone and getting darker
precision mediump float; in vec2 U; out vec4 o; uniform sampler2D tex; uniform float slide,dark,a;
void main(){ vec2 q=U+vec2(slide,0.); if(a<0.){ o=texture(tex,q); return; } vec3 c=texture(tex,q).rgb; if(slide>0.){ for(int i=1;i<8;i++) c+=texture(tex,q+vec2(float(i)*.022,0.)).rgb; c/=8.; } o=vec4(c*dark,q.x>1.?0.:a); }
//@blurnear.frag
// something close to the lens, out of focus, with soft edges
precision mediump float; in vec2 U; out vec4 o; uniform sampler2D tex; uniform vec2 r;
void main(){ vec4 s=texture(tex,U); float w=1.; for(int k=1;k<=2;k++){ int m=k*7; for(int i=0;i<m;i++){ float a=(float(i)+.5*float(k&1))*6.2831853/float(m); s+=texture(tex,U+vec2(cos(a),sin(a))*(float(k)*.5)*r); w+=1.; } } o=s/w; }
//@floor.vert
uniform mat4 VP,SM; out vec3 S; out vec2 F;
void main(){ vec2 q=vec2(float(gl_VertexID&1),float(gl_VertexID>>1)); vec3 p=vec3((q.x*2.-1.)*30.,0.,mix(-26.,14.,q.y)); F=p.xz; S=(SM*vec4(p,1.)).xyz*.5+.5; gl_Position=VP*vec4(p,1.); }
//@floor.frag
// shadows on a painted floor: it multiplies
precision highp float; precision highp sampler2DShadow; in vec3 S; in vec2 F; out vec4 o; uniform sampler2DShadow sm; uniform float texel; uniform vec4 feet[8]; uniform vec3 col;
void main(){ float s=0.; if(S.x>0.&&S.x<1.&&S.y>0.&&S.y<1.&&S.z<1.){ for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) s+=1.-texture(sm,vec3(S.xy+vec2(float(i),float(j))*texel*2.4,S.z-.0015)); s/=25.; }
  float near=99.,c=0.; for(int k=0;k<8;k++){ vec2 d=(F-feet[k].xy)/feet[k].z; float q=dot(d,d); c=max(c,feet[k].w*exp(-q*1.5)); near=min(near,q); }
  s*=.66*exp(-near*.012); o=vec4(mix(vec3(1.),col,clamp(max(s,c)+.35*min(s,c),0.,1.)),1.); }
