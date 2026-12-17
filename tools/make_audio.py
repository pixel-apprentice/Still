"""Build-time only. No model, inference, network, or Python needed by the app."""
import json, pathlib, urllib.request, hashlib, wave, os
import numpy as np
import soundfile as sf

ROOT = pathlib.Path(__file__).resolve().parents[1]
CACHE = ROOT / '.cache'
ASSETS = ROOT / 'app/src/main/assets'
CACHE.mkdir(exist_ok=True)

OBJECTS = {
'fruit': 'a pear|an apple|a peach|a plum|an orange|a lemon|a lime|a melon|an apricot|a fig|a coconut|a pineapple|a mango|a raspberry|a blueberry|a strawberry|a cherry|a bunch of grapes|a tangerine|a grapefruit',
'cloth': 'a folded towel|a linen napkin|a cotton scarf|a wool blanket|a velvet ribbon|a striped cushion|a soft mitten|a knitted hat|a felt square|a cotton sheet|a woven rug|a silk ribbon|a wool sock|a canvas bag|a plain apron|a spool of thread|a cloth pouch|a quilt|a lace collar|a satin bow',
'wood': 'a wooden spoon|a small stool|a rolling pin|a wicker basket|a wooden bowl|a picture frame|a wooden bead|a smooth dowel|a bamboo mat|a cork coaster|a wooden tray|a window shutter|a cedar box|a round table|a rocking chair|a wooden peg|a bookshelf|a carved duck|a wooden button|a pencil',
'garden': 'a fern|a tulip|a maple leaf|a sprig of mint|a daisy|a pine cone|a sunflower|a clover leaf|a blade of grass|a dandelion|a magnolia leaf|a petal|a mossy stone|a lavender sprig|an acorn|a palm leaf|a marigold|a willow branch|a rose leaf|a seed pod',
'ceramic': 'a ceramic cup|a blue saucer|a small vase|a round plate|a white bowl|a teapot|a porcelain bead|a clay pot|a glazed tile|a ceramic jug|an egg cup|a butter dish|a spoon rest|a cream pitcher|a sugar bowl|a terracotta saucer|a ceramic rabbit|a pottery jar|a porcelain thimble|a little ramekin',
'shore': 'a smooth pebble|a seashell|a piece of driftwood|a sand dollar|a piece of sea glass|a striped stone|a white shell|a rounded rock|a little sandcastle|a flat pebble|a spiral shell|a reed|a grain of sand|a scallop shell|a piece of quartz|a gray stone|a pale shell|a piece of chalk|a water lily|a river stone',
'shapes': 'a paper circle|a cardboard tube|a glass marble|a wooden cube|a paper fan|a yellow oval|a paper star|a silver ring|a ribbon curl|a round bead|a paper triangle|a brass button|a glass sphere|a small cone|a blue rectangle|a folded paper boat|a paper lantern|a cardboard square|a gold ribbon|a paper snowflake',
'food': 'a loaf of bread|a bread roll|a biscuit|a jar of honey|a bowl of rice|a cucumber|a carrot|a potato|a walnut|an almond|a hazelnut|a mushroom|a pea pod|a radish|a slice of toast|a squash|a cinnamon stick|a vanilla pod|a breadstick|a sesame seed',
'room': 'a lampshade|a curtain|a window ledge|a bookend|a round mirror|a woven lampshade|a curtain ring|a doormat|a floor cushion|a cupboard|a drawer handle|a window latch|a shelf|a lampshade tassel|a wall tile|a door knob|a curtain tie|a chair cushion|a small footstool|a window frame',
'outdoors': 'a canoe|a garden bench|a watering can|a flower pot|a bird bath|a garden gate|a wooden fence|a stepping stone|a picnic basket|a flower box|a sundial|a trellis|a gazebo|a windmill|a little bridge|a birdhouse|a garden path|a plant label|a garden arch|a park bench',
'paper': 'a blank postcard|a bookmark|a notebook|a sheet of paper|a paper envelope|a sketchbook|a crayon|a pastel stick|a colored pencil|a sheet of tissue paper|a paper bag|a ribbon bookmark|a watercolor brush|a roll of paper|a blank label|a sheet of tracing paper|a paper doily|a folded card|a cardboard box|a paper coaster',
'small': 'a glass bottle|a comb|a cork|a wooden toy train|a toy sailboat|a rubber ball|a glass jar|a wicker coaster|a spool of ribbon|a cotton ball|a bar of soap|a round sponge|a wooden hairbrush|a small bell|a soap dish|a glass paperweight|a toy block|a fabric patch|a feather|a wooden spinning top'
}
SCENES = {
'garden': 'sunlight on a wooden fence|a leaf floating on still water|dew on a clover leaf|a fern beside a stone|a tulip in a clay pot|moss along a garden path|a petal resting on a leaf|a little patch of daisies|a vine around a wooden post|a maple leaf on the grass|a flower beside a low wall|a shadow beneath a fern',
'cloth': 'a towel folded on a shelf|a linen curtain moving softly|a ribbon resting on cotton|a wool blanket over a chair|a cushion on a window seat|a scarf draped over a rail|a quilt folded at the corner|a napkin beside a plain bowl|soft folds in a cotton sheet|a mitten on a wooden stool|a rug on a smooth floor|a spool beside a square of felt',
'sky': 'a small cloud in a pale sky|moonlight on a windowsill|a pink cloud above a hill|soft light through a frosted window|a cloud reflected in a puddle|a pale moon above a rooftop|sunlight on a white wall|a long shadow on the sand|a cloud above a meadow|a silver line along a cloud|a patch of blue between clouds|a round moon over a field',
'ceramic': 'a blue cup on a wooden tray|a white bowl beside a pear|a small vase on a shelf|a teapot on a round table|light on a glazed tile|a clay pot on a stone step|a saucer on a linen cloth|a ceramic jug near a window|a spoon resting beside a bowl|a tiny vase with one leaf|a pottery jar on a ledge|a plain plate on a woven mat',
'shore': 'a smooth pebble under clear water|small ripples across a pond|a shell resting on pale sand|a reed reflected in water|a piece of sea glass on a stone|a scallop shell beside driftwood|a leaf beside a shallow puddle|a round stone in a stream|light across a still pond|a lily pad near the bank|a curved line in the sand|water around a smooth rock',
'wood': 'the grain of a wooden table|a basket beneath a bench|a pencil beside a blank page|a wooden bowl on a shelf|a wicker chair on a porch|a cork beside a glass bottle|a wooden bead on a ribbon|a plain box with a round lid|a rocking chair in soft light|a bamboo mat on a table|a wooden spoon beside a cup|a little stool on a woven rug',
'fruit': 'a pear on a blue plate|a lemon beside a folded cloth|three plums in a shallow bowl|a peach on a windowsill|a leaf beside an apple|a tangerine on a wooden tray|a bowl of blueberries|a melon on a linen cloth|a cherry beside a green leaf|an apricot in a small basket|a lime beside a white cup|a coconut on a woven mat',
'paper': 'a paper fan opened halfway|a bookmark on a closed book|a paper circle on a table|a blank card beside a ribbon|a paper boat on a shelf|a crayon beside a blank page|a paper star on a windowsill|a roll of paper tied with cotton|a folded envelope on a tray|a cardboard box with a round lid|a brush beside a blue pencil|a sheet of paper in soft light'
}
items=[]
for kind, groups in [('objects',OBJECTS),('scenes',SCENES)]:
    for category, texts in groups.items():
        for text in texts.split('|'):
            items.append(dict(id=f'p{len(items):03}', kind=kind, category=category, text=text))
items += [dict(id='intro',kind='intro',category='intro',text='Let yourself rest here. There is nothing to follow. A few simple images, with space between. If one passes by, that is fine. You do not need to picture anything clearly.'), dict(id='preview',kind='preview',category='preview',text='A pear. A folded towel. Sunlight on a wooden fence.')]
items += [dict(id='intro1',kind='intro',category='intro',text='Let yourself rest here.'), dict(id='intro2',kind='intro',category='intro',text='There is nothing to follow. A few simple images, with space between.'), dict(id='intro3',kind='intro',category='intro',text='If one passes by, that is fine. You do not need to picture anything clearly.')]
(ASSETS/'prompts.json').write_text(json.dumps(items,indent=2),encoding='utf-8')

def download(url,path):
    if not path.exists():
        print('Downloading',path.name,flush=True)
        urllib.request.urlretrieve(url,path.with_suffix('.part'))
        path.with_suffix('.part').rename(path)

if __name__=='__main__':
    download('https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/kokoro-v1.0.onnx',CACHE/'kokoro.onnx')
    download('https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/voices-v1.0.bin',CACHE/'voices.bin')
    from kokoro_onnx import Kokoro
    import onnxruntime as ort
    options=ort.SessionOptions(); options.intra_op_num_threads=4; options.inter_op_num_threads=1
    engine=Kokoro.from_session(ort.InferenceSession(str(CACHE/'kokoro.onnx'),sess_options=options,providers=['CPUExecutionProvider']),str(CACHE/'voices.bin'))
    report=[]
    for voice,lang in [('af_heart','en-us'),('bf_emma','en-gb')]:
        folder=ASSETS/'voices'/voice; folder.mkdir(parents=True,exist_ok=True)
        for i,p in enumerate(items):
            path=folder/(p['id']+'.wav')
            if not path.exists():
                audio,sr=engine.create(p['text'],voice=voice,speed=0.88,lang=lang)
                # Trim model padding, retain 35ms safety at each edge; taper 8ms.
                active=np.where(np.abs(audio)>0.003)[0]
                if not len(active): raise ValueError('Silent synthesis: '+p['id'])
                audio=audio[max(0,active[0]-840):min(len(audio),active[-1]+840)]
                rms=np.sqrt(np.mean(audio**2))
                audio*=min(0.085/max(rms,1e-6),0.65/max(np.max(np.abs(audio)),1e-6))
                ramp=np.linspace(0,1,192); audio[:192]*=ramp; audio[-192:]*=ramp[::-1]
                sf.write(path,audio,sr,subtype='PCM_16')
            a,sr=sf.read(path)
            report.append(dict(voice=voice,id=p['id'],seconds=len(a)/sr,peak=float(np.max(np.abs(a))),rms=float(np.sqrt(np.mean(a*a))),sha256=hashlib.sha256(path.read_bytes()).hexdigest()))
            if i%20==0: print(voice,i,'/',len(items),flush=True)
    # Original periodic filtered noise: the Fourier construction has no boundary discontinuity.
    rng=np.random.default_rng(20261103); n=24000*60
    f=np.fft.rfftfreq(n,1/24000)
    spectrum=(rng.normal(size=len(f))+1j*rng.normal(size=len(f)))/np.maximum(f,40)
    spectrum[f<35]=0; spectrum[f>2500]=0
    air=np.fft.irfft(spectrum,n); air*=0.09/np.max(np.abs(air))
    sf.write(ASSETS/'air.wav',air,24000,subtype='PCM_16')
    (ROOT/'docs/audio-audit.json').write_text(json.dumps(report,indent=2))
    print('Complete:',len(report),'recordings',flush=True)
