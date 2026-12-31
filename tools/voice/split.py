"""cuts the Kokoro model in three, so that timing, melody and energy can be directed between the parts"""
import os, onnx, collections
from onnx import helper, TensorProto as T
os.chdir(os.environ.get("VOICE_DIR","/tmp/voice")); m=onnx.load("model/kokoro-v1.0.onnx"); g=m.graph
prod={o:n for n in g.node for o in n.output}; init={i.name:i for i in g.initializer}
def cut(ins,outs,path,extra=None):
    need=set(); seen=set(ins); st=list(outs); inp=[]; ini=set()
    while st:
        o=st.pop()
        if o in seen or o=='': 
            if o in ins and o not in inp: inp.append(o)
            continue
        seen.add(o)
        if o in init: ini.add(o); continue
        n=prod[o]; need.add(id(n)); st+=[x for x in n.input]
        for a in n.attribute:   # sub graphs can use outer values
            if a.type==onnx.AttributeProto.GRAPH:
                for k in a.g.node: st+=[x for x in k.input if x in prod or x in init or x in ins]
    nodes=[n for n in g.node if id(n) in need]; used={x for n in nodes for x in n.input}|set(outs)
    types={'tokens':T.INT64,'speed':T.FLOAT,'/encoder/Clip_output_0':T.FLOAT}
    gi=[helper.make_tensor_value_info(i,types.get(i,T.FLOAT),None) for i in ins if i in used]
    go=[helper.make_tensor_value_info(o,T.FLOAT,None) for o in outs]
    mm=helper.make_model(helper.make_graph(nodes,'k',gi,go,[init[i] for i in ini]),opset_imports=m.opset_import); mm.ir_version=m.ir_version
    onnx.save(mm,path); print(path,len(nodes),[i.name for i in gi],outs)
D,E='/encoder/Clip_output_0','/encoder/Transpose_output_0'; X='/encoder/text_encoder/Transpose_2_output_0'
cut(['tokens','style','speed'],['/encoder/Div_output_0',E,X],'model/a.onnx')
cut([D,E,X,'style'],['/encoder/MatMul_1_output_0','/encoder/Reshape_output_0','/encoder/Reshape_1_output_0'],'model/b.onnx')
cut(['/encoder/MatMul_1_output_0','/encoder/Reshape_output_0','/encoder/Reshape_1_output_0','style'],['audio'],'model/c.onnx')
