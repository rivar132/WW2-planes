"""Creates every texture, sound and data file. Original procedural assets; rerun after editing."""
import json, os, random, subprocess, wave
import numpy as np
from PIL import Image, ImageDraw

R = 'src/main/resources/'
A = R + 'assets/warplanes/'
D = R + 'data/warplanes/'
for d in ['textures/entity', 'textures/gui', 'textures/item', 'sounds', 'items', 'models/item', 'lang']:
    os.makedirs(A + d, exist_ok=True)
os.makedirs(D + 'recipe', exist_ok=True)
random.seed(1945); rng = np.random.default_rng(1945)

def jdump(path, obj):
    with open(path, 'w') as f: json.dump(obj, f, indent=2, ensure_ascii=False)

# upper colour, second camouflage colour, underside
PLANES = {
 'p51d': ('P-51D Mustang', 'usa', (168,172,176), (154,158,164), (184,188,192)),
 'spitfire': ('Spitfire Mk IX', 'uk', (92,100,108), (74,92,66), (150,166,178)),
 'bf109': ('Bf 109 G-6', 'de', (102,108,112), (72,78,86), (150,172,190)),
 'zero': ('A6M5 Zero', 'jp', (54,78,56), (46,68,48), (170,174,166)),
 'b17': ('B-17G Flying Fortress', 'usa', (96,96,62), (86,88,56), (140,142,140)),
 'lancaster': ('Avro Lancaster', 'uk', (78,82,52), (100,76,52), (32,32,36)),
 'he111': ('He 111 H-6', 'de', (68,76,56), (50,58,44), (140,164,184)),
 'g4m': ('G4M2 Betty', 'jp', (58,80,52), (96,92,66), (160,164,156)),
}

def noisy(img, box, colour, second=None, blobs=0):
    d = ImageDraw.Draw(img)
    x0, y0 = box
    tile = Image.new('RGBA', (32, 32), colour + (255,))
    t = ImageDraw.Draw(tile)
    for _ in range(blobs):
        x, y = random.randrange(32), random.randrange(32)
        t.ellipse([x-7, y-5, x+7, y+5], fill=second + (255,))
    px = tile.load()
    for x in range(32):
        for y in range(32):
            n = random.randint(-6, 6)
            r, g, b, a = px[x, y]
            px[x, y] = (max(0, min(255, r+n)), max(0, min(255, g+n)), max(0, min(255, b+n)), a)
    t.line([(0, 16), (31, 16)], fill=tuple(int(c*0.8) for c in colour) + (255,))  # panel line
    img.paste(tile, (x0, y0))

def insignia(nation):
    S = 128
    im = Image.new('RGBA', (S, S), (0,0,0,0)); d = ImageDraw.Draw(im)
    def disc(r, c): d.ellipse([64-r, 64-r, 64+r, 64+r], fill=c)
    if nation == 'usa':
        d.rectangle([2, 48, 126, 80], fill=(30,40,90)); d.rectangle([8, 56, 120, 72], fill=(235,235,235))
        disc(40, (30,40,90))
        pts = [(64 + r*np.sin(i*np.pi/5), 64 - r*np.cos(i*np.pi/5)) for i in range(10) for r in [38 if i % 2 == 0 else 15]]
        d.polygon(pts, fill=(240,240,240))
    elif nation == 'uk':
        disc(60, (220,180,50)); disc(52, (30,40,90)); disc(38, (235,235,235)); disc(20, (160,35,35))
    elif nation == 'jp':
        disc(58, (235,235,235)); disc(50, (170,30,30))
    else:  # Balkenkreuz
        d.rectangle([40, 6, 88, 122], fill=(235,235,235)); d.rectangle([6, 40, 122, 88], fill=(235,235,235))
        d.rectangle([50, 10, 78, 118], fill=(15,15,15)); d.rectangle([10, 50, 118, 78], fill=(15,15,15))
    return im.resize((32, 32), Image.LANCZOS).point(lambda v: v)

for pid, (title, nation, top, second, belly) in PLANES.items():
    img = Image.new('RGBA', (128, 128), (0,0,0,0))
    noisy(img, (0,0), top, second, 9 if pid not in ('p51d',) else 2)
    noisy(img, (32,0), belly)
    noisy(img, (64,0), (30,30,32))
    noisy(img, (96,0), (130,134,140))
    g = ImageDraw.Draw(img)
    for o in (0, 15, 31):  # glazing frames; the panes are holes
        g.line([(o, 32), (o, 63)], fill=(45,50,55,255), width=1)
        g.line([(0, 32+o), (31, 32+o)], fill=(45,50,55,255), width=1)
    img.alpha_composite(insignia(nation), (32, 32))
    noisy(img, (64,32), (232,190,40))
    noisy(img, (96,32), (78,96,82) if nation in ('usa','uk') else (90,100,104))
    noisy(img, (0,64), (196,152,118))
    img.save(A + f'textures/entity/{pid}.png')

    icon = Image.new('RGBA', (16,16), (0,0,0,0)); d = ImageDraw.Draw(icon)
    c = top + (255,)
    big = pid in ('b17','lancaster','he111','g4m')
    d.rectangle([7, 1, 8, 14], fill=c); d.rectangle([0 if big else 1, 5, 15 if big else 14, 7], fill=c)
    d.rectangle([4, 12, 11, 13], fill=c)
    for x in ((3, 12) if big else ()): d.rectangle([x, 3, x, 6], fill=(30,30,30,255))
    mark = insignia(nation).resize((5,5), Image.LANCZOS); icon.alpha_composite(mark, (1,4))
    icon.save(A + f'textures/item/{pid}.png')

plate = Image.new('RGBA', (16,16), (0,0,0,0)); d = ImageDraw.Draw(plate)
d.rectangle([2,3,13,12], fill=(110,116,122,255), outline=(60,64,70,255))
for x in (4, 11):
    for y in (5, 10): d.point((x,y), fill=(200,200,205,255))
plate.save(A + 'textures/item/armor_plate.png')
plate.resize((128,128), Image.NEAREST).save(A + 'icon.png')

# Gauge faces: 4x2 atlas of 128 px dials
def gauges(name, speed_labels, speed_unit, speed_max, alt_unit):
    atlas = Image.new('RGBA', (512, 256), (0,0,0,0))
    def dial(i, title, labels):
        im = Image.new('RGBA', (128,128), (0,0,0,0)); d = ImageDraw.Draw(im)
        d.ellipse([1,1,126,126], fill=(150,150,145,255)); d.ellipse([7,7,120,120], fill=(14,14,14,255))
        for k in range(36):
            a = np.radians(k*10)
            d.line([(64+50*np.sin(a), 64-50*np.cos(a)), (64+56*np.sin(a), 64-56*np.cos(a))], fill=(220,220,210,255), width=2)
        for deg, text in labels:
            a = np.radians(deg)
            d.text((64+39*np.sin(a), 64-39*np.cos(a)), text, fill=(240,240,230,255), anchor='mm', font_size=14)
        d.text((64, 86), title, fill=(200,200,120,255), anchor='mm', font_size=12)
        atlas.paste(im, ((i%4)*128, (i//4)*128))
    dial(0, speed_unit, [(v/speed_max*300, str(v)) for v in speed_labels])
    dial(1, alt_unit, [(k*36, str(k)) for k in range(10)])
    dial(2, '', [])
    dial(3, 'HDG', [(0,'N'), (90,'E'), (180,'S'), (270,'W')])
    dial(4, 'CLIMB', [(270,'0'), (0,'UP'), (180,'DN')])
    dial(5, 'RPM', [(k*60, str(k*6)) for k in range(6)])
    dial(6, 'FUEL', [(240,'E'), (0,'1/2'), (120,'F')])
    atlas.save(A + f'textures/gui/{name}.png')
gauges('gauges_imperial', [0,100,200,300,400], 'MPH', 500, 'FT')
gauges('gauges_metric', [0,200,400,600], 'km/h', 800, 'm')

# ---- sounds (mono, so they fade with distance) ----
SR = 32000
def save(name, x):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.8
    with wave.open('/tmp/s.wav', 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg','-y','-loglevel','error','-i','/tmp/s.wav','-c:a','libvorbis','-q:a','4', A+f'sounds/{name}.ogg'], check=True)

def band(n, lo, hi):
    f = np.fft.rfft(rng.standard_normal(n)); fr = np.fft.rfftfreq(n, 1/SR)
    f[(fr < lo) | (fr > hi)] = 0
    x = np.fft.irfft(f, n); return x / np.abs(x).max()

T = 2.0; N = int(SR*T); t = np.arange(N)/SR   # every frequency is a multiple of 0.5 Hz, so loops are seamless
def engine(cyl, rpm, radial, harmonics, rough, motors):
    out = np.zeros(N)
    for m in range(motors):
        det = 1 + (m - (motors-1)/2) * 0.012
        fire = round(cyl/2 * rpm/60 * det * 2)/2
        crank = round(rpm/60 * det * 2)/2
        x = sum(a*np.sin(2*np.pi*fire*(k+1)*t + k*m) for k, a in enumerate(harmonics))
        x += 0.5*np.sin(2*np.pi*crank*t) + 0.45*np.sin(2*np.pi*crank*1.5*t)        # propeller beat
        lump = 1 + (0.45 if radial else 0.15)*np.sin(2*np.pi*round(crank)/2*t + m)
        x = x*lump + rough*band(N, 60, 1400)*(1 + np.sin(2*np.pi*fire*t))
        out += np.tanh(x * (1.4 if radial else 0.9))
    return out
save('merlin', engine(12, 2400, False, [1, .7, .35, .25, .12], 0.35, 1))
save('db605',  engine(12, 2300, False, [1, .3, .65, .1, .3, .15], 0.3, 1))
save('sakae',  engine(14, 1900, True,  [1, .45, .2], 0.8, 1))
save('cyclone',engine(9,  2100, True,  [1, .6, .35, .2], 0.9, 4))
save('jumo',   engine(12, 1800, False, [1, .55, .5, .2, .1], 0.55, 2))
save('kasei',  engine(14, 1750, True,  [1, .5, .3], 0.7, 2))
save('airframe', band(N, 200, 2500)*(1 + 0.35*np.sin(2*np.pi*1.5*t)) + 0.15*np.sin(2*np.pi*410*t + 6*np.sin(2*np.pi*2*t)))

def shot(dur, lo, hi, thump, decay):
    n = int(SR*dur); s = np.arange(n)/SR
    return (band(n, lo, hi) + np.sin(2*np.pi*thump*s)) * np.exp(-s*decay)
save('mg', shot(0.14, 200, 6000, 140, 38))
save('cannon', shot(0.28, 60, 2500, 75, 17))
save('hit', shot(0.2, 900, 7000, 520, 28))
n = int(SR*1.2); s = np.arange(n)/SR
save('rocket', band(n, 300, 5000)*np.minimum(1, s*25)*np.exp(-s*2.2))
n = int(SR*1.8); s = np.arange(n)/SR
save('bomb', np.sin(2*np.pi*(1500*s - 260*s*s))*np.minimum(1, s*3)*np.minimum(1, (1.8-s)*4))
def motor(dur, f, clunk):
    n = int(SR*dur); s = np.arange(n)/SR
    x = (np.sin(2*np.pi*f*s) + 0.5*np.sin(2*np.pi*f*2.02*s) + 0.6*band(n, 400, 2000))*np.minimum(1, s*8)*np.minimum(1, (dur-s)*8)
    if clunk:
        m = int(SR*0.2); x[-m:] += 4*shot(0.2, 40, 900, 90, 22)[:m]
    return x
save('flaps', motor(1.1, 230, False))
save('gear', motor(2.0, 150, True))

# ---- JSON ----
sounds = {}
for s in ['merlin','db605','sakae','cyclone','jumo','kasei','airframe','mg','cannon','rocket','bomb','flaps','gear','hit']:
    sounds[s] = {'subtitle': f'subtitles.warplanes.{s}', 'sounds': [{'name': f'warplanes:{s}', 'attenuation_distance': 48}]}
jdump(A + 'sounds.json', sounds)
for item in list(PLANES) + ['armor_plate']:
    jdump(A + f'items/{item}.json', {'model': {'type': 'minecraft:model', 'model': f'warplanes:item/{item}'}})
    jdump(A + f'models/item/{item}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'warplanes:item/{item}'}})

lang = {'itemGroup.warplanes': 'WWII Warplanes', 'entity.warplanes.ordnance': 'Ordnance', 'item.warplanes.armor_plate': 'Aircraft Armor Plate',
        'key.category.warplanes.flight': 'Warplanes', 'key.warplanes.gear': 'Landing gear', 'key.warplanes.flaps': 'Flaps',
        'key.warplanes.fire': 'Fire guns', 'key.warplanes.rocket': 'Fire rocket', 'key.warplanes.bomb': 'Drop bomb',
        'key.warplanes.free_look': 'Free look (hold)'}
for pid, p in PLANES.items():
    lang[f'item.warplanes.{pid}'] = p[0]; lang[f'entity.warplanes.{pid}'] = p[0]
for s in sounds:
    lang[f'subtitles.warplanes.{s}'] = 'Aircraft engine' if s in ('merlin','db605','sakae','cyclone','jumo','kasei') else 'Aircraft ' + s
jdump(A + 'lang/en_us.json', lang)

def recipe(name, pattern, key, count=1):
    jdump(D + f'recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'pattern': pattern,
        'key': {k: 'minecraft:' + v for k, v in key.items()}, 'result': {'id': f'warplanes:{name}', 'count': count}})
recipe('armor_plate', ['II','II'], {'I':'iron_ingot'}, 2)
dyes = {'usa':'blue_dye', 'uk':'red_dye', 'de':'black_dye', 'jp':'green_dye'}
for pid, p in PLANES.items():
    big = pid in ('b17','lancaster','he111','g4m')
    core = 'iron_block' if big else 'iron_ingot'
    extra = {'b17':'glass','lancaster':'coal_block','he111':'glass_pane','g4m':'bamboo'}.get(pid) or {'p51d':'gold_ingot','spitfire':'copper_ingot','bf109':'flint','zero':'bamboo'}[pid]
    recipe(pid, [' E ', 'IPI', 'XDX'], {'E':extra, 'I':core, 'P':'piston', 'X':core, 'D':dyes[p[1]]})
