import argparse, json, pathlib, sys
import numpy as np
import soundfile as sf
from piper import PiperVoice
from piper.config import SynthesisConfig

parser=argparse.ArgumentParser(description='Render the Kristin/Cori Piper voices into the Still asset pack.')
parser.add_argument('--still-root', default='.', help='Still checkout root (default: current directory)')
parser.add_argument('--elsewhere-root', required=True, help='Elsewhere checkout containing .tools/voices Piper models')
args=parser.parse_args()
still=pathlib.Path(args.still_root).resolve()
elsewhere=pathlib.Path(args.elsewhere_root).resolve()
assets=still/'app/src/main/assets'
prompts=json.loads((assets/'prompts.json').read_text(encoding='utf-8'))
for name,model in [('kristin','en_US-kristin-medium'),('cori','en_GB-cori-medium')]:
    voice=PiperVoice.load(elsewhere/'.tools/voices'/(model+'.onnx'))
    folder=assets/'voices'/name; folder.mkdir(parents=True,exist_ok=True)
    for i,p in enumerate(prompts):
        out=folder/(p['id']+'.wav')
        if out.exists(): continue
        chunks=list(voice.synthesize(p['text'],SynthesisConfig(length_scale=1.08,noise_scale=0.5,noise_w_scale=0.65)))
        a=np.concatenate([c.audio_float_array for c in chunks]).astype(np.float32); sr=chunks[0].sample_rate
        active=np.flatnonzero(np.abs(a)>0.003)
        if not len(active): raise ValueError(p['id'])
        a=a[max(0,active[0]-int(.045*sr)):min(len(a),active[-1]+int(.1*sr))]
        a=np.interp(np.arange(round(len(a)*24000/sr))*sr/24000,np.arange(len(a)),a)
        rms=np.sqrt(np.mean(a*a)); peak=np.max(np.abs(a)); a*=min(.085/max(rms,1e-8),.65/max(peak,1e-8))
        ramp=min(360,len(a)//2); a[:ramp]*=np.linspace(0,1,ramp); a[-ramp:]*=np.linspace(1,0,ramp)
        sf.write(out,a,24000,subtype='PCM_16')
        if i%50==0: print(name,i,flush=True)
    print(name,'complete',flush=True)
