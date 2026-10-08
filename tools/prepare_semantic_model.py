"""Pinned E5 INT8 assets + exact XLM-R SentencePiece ONNX tokenizer. No app-start training.
Run with work/model-venv/Scripts/python.exe; requirements in semantic-requirements.txt.
"""
from pathlib import Path
import os,json,hashlib,shutil,urllib.request,time,sys
sys.stdout.reconfigure(encoding='utf-8')
ROOT=Path(__file__).resolve().parents[1]; WORK=ROOT/'work/semantic-prep'; WORK.mkdir(parents=True,exist_ok=True)
os.environ['HF_HOME']=str(WORK/'hf-cache')
import numpy as np, onnx, onnxruntime as ort
from transformers import AutoTokenizer
from onnxruntime_extensions import gen_processing_models,get_library_path
SOURCE='614241f622f53c4eeff9890bdc4f31cfecc418b3'; EXPORT='761b726dd34fb83930e26aab4e9ac3899aa1fa78'
files={'model.onnx':f'https://huggingface.co/Xenova/multilingual-e5-small/resolve/{EXPORT}/onnx/model_quantized.onnx'}
for name in ['sentencepiece.bpe.model','tokenizer.json','tokenizer_config.json','special_tokens_map.json','config.json']:
    files[name]=f'https://huggingface.co/intfloat/multilingual-e5-small/resolve/{SOURCE}/onnx/{name}'
for name,url in files.items():
    if not (WORK/name).exists(): urllib.request.urlretrieve(url,WORK/name)
tokenizer=AutoTokenizer.from_pretrained(str(WORK),use_fast=False,local_files_only=True)
graph=gen_processing_models(tokenizer,pre_kwargs={})[0];onnx.save(graph,WORK/'tokenizer.onnx')
opts=ort.SessionOptions();opts.register_custom_ops_library(get_library_path());opts.intra_op_num_threads=2
sp=ort.InferenceSession(str(WORK/'tokenizer.onnx'),opts,providers=['CPUExecutionProvider'])
model=ort.InferenceSession(str(WORK/'model.onnx'),opts,providers=['CPUExecutionProvider'])
data=json.loads((ROOT/'tools/semantic_examples.json').read_text(encoding='utf-8'));cache={};times=[];fixtures=[]
def embed(text):
    if text in cache:return cache[text]
    start=time.perf_counter();prefixed='query: '+text
    ids=sp.run(None,{'inputs':np.array([prefixed],dtype=object)})[0].astype(np.int64)
    expected=tokenizer(prefixed)['input_ids']
    assert ids.tolist()==expected,('tokenizer mismatch',text)
    if len(fixtures)<10 or any(c>'\u0900' for c in text) and len(fixtures)<35:fixtures.append({'text':text,'ids':ids.tolist()})
    assert len(ids)<=128,('too long',text)
    mask=np.ones((1,len(ids)),dtype=np.int64)
    y=model.run(None,{'input_ids':ids[None,:],'attention_mask':mask,'token_type_ids':np.zeros_like(mask)})[0]
    v=y[0].mean(axis=0);v=v/np.linalg.norm(v)
    assert v.shape==(384,) and np.isfinite(v).all() and abs(np.linalg.norm(v)-1)<1e-5
    times.append((time.perf_counter()-start)*1000);cache[text]=v;return v
kinds=['CAMERA','READING','SHOW_LOCATION','SETTINGS','GUIDE','BACK_HOME']
centroids=[]
for kind in kinds:
    group=[]
    for language in ['en','hi','kn','mr','te']:
        v=np.mean([embed(r['text']) for r in data['training'] if r['intent']==kind and r['language']==language],axis=0);group.append(v/np.linalg.norm(v))
    centroids.append(group)
centroids=np.array(centroids)
rows=[]
for r in data['validation']:
    scores=(centroids@embed(r['text'])).max(axis=1);order=np.argsort(scores)[::-1]
    rows.append(dict(r,predicted=kinds[order[0]],best=float(scores[order[0]]),second=float(scores[order[1]]),margin=float(scores[order[0]]-scores[order[1]])))
# Conservative calibration: no accepted wrong/negative cases; maximize accepted positive cases.
choices=[]
for confidence in np.arange(.80,.981,.0025):
    for margin in np.arange(.01,.101,.0025):
        accepted=[r for r in rows if r['best']>=confidence and r['margin']>=margin]
        if any(r['intent']!=r['predicted'] for r in accepted):continue
        choices.append((len(accepted),float(confidence),float(margin)))
assert choices,'no conservative calibration found'
count,confidence,margin=max(choices,key=lambda x:(x[0],-x[1],-x[2]))
for r in rows:r['accepted']=r['best']>=confidence and r['margin']>=margin;r['actual']=r['predicted'] if r['accepted'] else 'NONE'
DEST=ROOT/'app/src/main/assets/semantic';DEST.mkdir(parents=True,exist_ok=True)
for name in ['model.onnx','tokenizer.onnx']:shutil.copyfile(WORK/name,DEST/name)
metadata={'model':'intfloat/multilingual-e5-small','source_revision':SOURCE,'onnx_export':'Xenova/multilingual-e5-small','export_revision':EXPORT,'license':'MIT','quantized':True,'dimensions':384,'max_tokens':128,'prefix':'query: ','pooling':'attention-mask mean, L2 normalization','tokenizer':'Exact XLMRobertaTokenizer SentencePiece + fairseq mapping via ONNX Extensions','min_confidence':confidence,'min_margin':margin,'calibration_positive_accepts':count,'validation_count':len(rows),'cpu_median_ms':float(np.median(times)),'sha256':{n:hashlib.sha256((DEST/n).read_bytes()).hexdigest() for n in ['model.onnx','tokenizer.onnx']},'bytes':sum((DEST/n).stat().st_size for n in ['model.onnx','tokenizer.onnx'])}
(DEST/'metadata.json').write_text(json.dumps(metadata,indent=2),encoding='utf-8')
(DEST/'intent_embeddings.json').write_text(json.dumps(dict(zip(kinds,centroids.tolist()))),encoding='utf-8')
(DEST/'validation_checks.json').write_text(json.dumps(rows,ensure_ascii=False),encoding='utf-8')
(DEST/'tokenizer_checks.json').write_text(json.dumps(fixtures,ensure_ascii=False),encoding='utf-8')
(ROOT/'outputs/semantic-validation.json').write_text(json.dumps({'metadata':metadata,'results':rows,'limitations':'Calibration is a small development set, not real-world accuracy. Some supplied validation phrases were in the examples and were excluded from centroids.'},ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(metadata,indent=2));print('Rejected positives:',[(r['language'],r['text'],r['best'],r['margin']) for r in rows if r['intent']!='NONE' and r['actual']!=r['intent']])

