"""効果音を Stable Audio 3 Small SFX(文章から効果音を作る AI)で作る。

開発用の道具で、配る jar には入れない。重みと規約: Stability AI Community License
(売上 100 万ドル未満は商用も無料。商用の製品に組み込む時は Stability AI へ届け出る)。
  実行には stable-audio-3(下の版)と torch を入れた Python が要る:
    python3 -m venv ~/sa3-venv
    ~/sa3-venv/bin/pip install torch torchaudio --index-url https://download.pytorch.org/whl/cpu
    ~/sa3-venv/bin/pip install git+https://github.com/Stability-AI/stable-audio-3@<SA3_REV>
  重みは環境変数 SA3_DIR のフォルダ(model_config.json・model.safetensors・t5gemma の
  フォルダ。Hugging Face の stabilityai/stable-audio-3-small-sfx の中身)。無ければ ~/stable-audio-3-small-sfx。

使い方:
  ~/sa3-venv/bin/python tools/gen_sa3.py              SFX を全部 sounds/ へ書く
  ~/sa3-venv/bin/python tools/gen_sa3.py ui-click     名前を選んで書く
  ~/sa3-venv/bin/python tools/gen_sa3.py --trial      TRIALS を tools/preview/sa3/ へ mp3 で書く(試し聞き用)
  ~/sa3-venv/bin/python tools/gen_sa3.py --bgm        BGM(選ばれた曲)を sounds/music/ へ ogg で書く(SA3_MUSIC_DIR の重み)
  ~/sa3-venv/bin/python tools/gen_sa3.py --music      MUSIC(地域の曲の試し)を tools/preview/sa3/ へ mp3 で書く。
    重みは Stable Audio 3 Small Music(環境変数 SA3_MUSIC_DIR。無ければ ~/stable-audio-3-small-music。t5gemma のフォルダは効果音と同じ物)
入れた音を変える時はここを直して実行する(sounds/ の ogg を手で直さない)。
1.5 秒以下で作らせると壊れた音になるので、3 秒で作って後ろを切る。"""
import json, os, subprocess, sys, tempfile

SA3_URL = 'https://github.com/Stability-AI/stable-audio-3'
SA3_REV = '4007b6f2987bcb760626c2b4ae3e3541753984e9'   # 2026-12-06 に使った版
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOUNDS = os.path.join(ROOT, 'src/main/resources/assets/mmmo/sounds')
PREVIEW = os.path.join(ROOT, 'tools/preview/sa3')
GEN_SEC, STEPS, PAD = 3.0, 8, 1.0


def S(prompt, seed, cap, peak=-1.0, init=None, noise=1.0):
    """prompt: 文、seed: 種、cap: 切る長さ(秒)、peak: 一番大きい所の音量(dB)、
    init: 元にする音(sounds/ からの道。似せる時)、noise: 元の音をどれだけ崩すか(0〜1。小さいほど元に近い)。"""
    return dict(prompt=prompt, seed=seed, cap=cap, peak=peak, init=init, noise=noise)


# 入れた音(依頼者が選んだ物: 2026-12-06)。名前 → (書き出す先, 作り方)
SFX = {
    'ui-click': ('ui/click.ogg', S('soft wooden button click, ui', 11, 0.5, -9.5)),
    'ui-open': ('ui/open.ogg', S('paper book page open, soft ui menu open', 11, 0.5, -7.7)),
    'heal': ('skill/heal.ogg', S('healing magic, soft warm chime sparkle', 11, 2.0, -6.0)),
    # スキルボードのマスを開く音(依頼者が選んだ物: 2026-12-07「11、23、11」= board_stat_11・board_passive_23・board_keystone_11)
    'board-stat': ('ui/board_stat.ogg', S('small magical node unlock, soft crystal tick with tiny sparkle, ui', 11, 0.8)),
    'board-passive': ('ui/board_passive.ogg', S('magical rune activation, warm resonant chime with shimmer', 23, 1.4)),
    'board-keystone': ('ui/board_keystone.ogg', S('powerful ancient seal unlocking, deep magical boom with rising shimmer', 11, 2.5)),
}

# 試し(依頼者に聞いてもらう物)。名前 → 作り方
TRIALS = {}
# 振りの音は今の音を元に崩して似せる(長さも今の音に合わせる。依頼者「スイング系は今のに似せて」)
for src, prompt, cap in [
        ('swing/blade_normal1.ogg', 'sword swing whoosh, sharp air cut', 0.4),
        ('swing/crunch_light.ogg', 'quick light weapon swing whoosh, bright airy swish', 0.2),
        ('swing/crunch_heavy.ogg', 'heavy weapon swing whoosh, bright airy swish', 0.3),
        ('hit/normal1.ogg', 'spear thrust whoosh, quick stab through air', 0.75)]:
    base = os.path.splitext(src)[0].replace('/', '_')
    for n in (0.3, 0.5, 0.7):
        TRIALS['%s_n%d' % (base, round(n * 10))] = S(prompt, 11, cap, init=src, noise=n)
# 槍の振りと当たりの音も今の音を元に似せる(長さ・大きさも元に合わせる。依頼者「槍の振る音も今のに似せて、ヒット音も今のに似せて」2026-12-06)
LIKE = [('hit/normal%d.ogg' % i, 'spear thrust whoosh, quick stab through air') for i in range(1, 9)] + [
    ('hit/crunch_light.ogg', 'light punchy weapon hit impact'),
    ('hit/crunch_heavy.ogg', 'heavy crunchy weapon hit impact'),
    ('hit/crunch_ultimate.ogg', 'massive powerful finishing hit impact with boom'),
    ('hit/blade.ogg', 'sword slicing hit, sharp blade impact'),
    ('hit/blade_normal1.ogg', 'sword slash hit, blade cutting impact'),
    ('hit/blade_normal2.ogg', 'sword slash hit, blade cutting impact'),
    ('hit/spear.ogg', 'spear piercing hit impact'),
    ('hit/staff.ogg', 'wooden staff blunt hit impact'),
    ('hit/fist.ogg', 'heavy punch hit impact'),
    ('hit/arcane.ogg', 'magic hit impact, arcane burst')]
for src, prompt in LIKE:
    base = 'like_' + os.path.splitext(src)[0].replace('/', '_')
    for n in (0.3, 0.5):
        TRIALS['%s_n%d' % (base, round(n * 10))] = S(prompt, 11, None, None, init=src, noise=n)
for name, prompt, cap in [
        ('ui_close', 'soft book closing, ui menu close', 0.5),
        ('ui_tab', 'light paper flip, ui tab switch', 0.4),
        ('ui_error', 'soft muted wooden knock, ui error buzz', 0.5),
        ('ui_buy', 'coins dropping on wooden counter, purchase', 1.0),
        ('ui_equip', 'equipping armor, leather and metal rustle', 0.8),
        ('quest_accept', 'quill writing on parchment, quest accepted', 1.2),
        ('quest_clear', 'fantasy quest complete fanfare, short bright chime', 2.5),
        ('level_up', 'fantasy level up, rising magical chime with sparkle', 2.5),
        ('buff', 'magic power up, rising shimmer whoosh', 1.5),
        ('mana', 'mana restore, soft blue magic hum and chime', 1.5),
        ('cure', 'purifying magic, clean bright bell chime', 1.5),
        ('cast_light', 'small magic spell cast, quick sparkle whoosh', 0.8),
        ('cast_heavy', 'powerful magic spell cast, deep magical surge', 1.5),
        ('mat_flesh', 'blade cutting flesh, wet slash impact', 0.6),
        ('mat_slime', 'hitting slime, wet squishy splat', 0.6),
        ('mat_hard', 'weapon hitting stone, hard rock impact', 0.6)]:
    for seed in (11, 23):
        TRIALS['%s_%d' % (name, seed)] = S(prompt, seed, cap)

# スキルボードのノードを開く音(種類ごとに 3 つ。依頼者「スキルボードのノード解放音をツールで作成して 種類ごとに三つ」2026-12-07)
for name, prompt, cap in [
        ('board_stat', 'small magical node unlock, soft crystal tick with tiny sparkle, ui', 0.8),
        ('board_passive', 'magical rune activation, warm resonant chime with shimmer', 1.4),
        ('board_keystone', 'powerful ancient seal unlocking, deep magical boom with rising shimmer', 2.5)]:
    for seed in (11, 23, 37):
        TRIALS['%s_%d' % (name, seed)] = S(prompt, seed, cap)

# 地域の曲の試し(依頼者「1 地域の曲」2026-12-07)。名前 → (文, 長さ秒, 種)。BGM はループに整えてから入れる(まだ入れない)
MUSIC_SEC = 90
_REGIONS = [
    ('riefe_plains', 'Bright pastoral fantasy RPG overworld field theme, acoustic guitar strumming, warm flute melody, light strings, gentle hand percussion, hopeful and adventurous, 100 BPM, instrumental, no vocals'),
    ('elda_forest', 'Mystical ancient forest fantasy RPG theme, harp arpeggios, soft celtic flute, airy choir pads, wind chimes, calm and mysterious, 80 BPM, instrumental, no vocals'),
    ('calm_wastes', 'Dry desert wasteland fantasy RPG theme, oud melody, frame drums, dusty wind ambience, sparse slide guitar, tense and lonely, 90 BPM, instrumental, no vocals'),
    ('glacie_mountains', 'Frozen snowy mountain fantasy RPG theme, celesta and glockenspiel, cold airy strings, distant french horn, majestic and lonely, 75 BPM, instrumental, no vocals'),
    ('nocte_marsh', 'Dark misty swamp fantasy RPG theme, low cello drones, eerie marimba, muted woodblocks, distant bells, mysterious and uneasy, 70 BPM, instrumental, no vocals'),
    ('ashvel', 'Ruined ash city final area fantasy RPG theme, solemn choir, pipe organ, deep taiko drums, tragic and epic strings, 85 BPM, instrumental, no vocals'),
]
# ボス・各レイドボス・町と村・ダンジョンの曲の試し(依頼者「ボス曲とそれぞれのレイドボスと街や村とダンジョンの曲も作成して」2026-12-07)
_OTHERS = [
    ('boss', 'Intense fantasy RPG boss battle theme, driving orchestral string ostinato, brass stabs, heavy timpani and taiko, choir accents, 160 BPM, epic and urgent, instrumental, no vocals'),
    ('raid_crater_dragon', 'Epic volcanic dragon raid boss battle, roaring brass, pounding war drums, dark choir chanting, distorted low strings, fiery and apocalyptic, 165 BPM, instrumental, no vocals'),
    ('raid_star_ram', 'Celestial night sky raid boss battle, shimmering celesta and harp over driving strings, starry synth pads, heroic horns, 150 BPM, majestic and magical, instrumental, no vocals'),
    ('raid_mask_owl', 'Eerie night forest raid boss battle, staccato pizzicato strings, hooting woodwinds, tribal mask ritual percussion, tense whispering choir, 145 BPM, mysterious and dangerous, instrumental, no vocals'),
    ('raid_vessel_colossus', 'Ancient stone colossus raid boss battle, massive low brass, temple bells, heavy ceremonial drums, solemn choir, 140 BPM, overwhelming and sacred, instrumental, no vocals'),
    ('raid_frost_wyvern', 'Icy wyvern raid boss battle, crystalline glockenspiel motif, fast tremolo strings, soaring horns, cold synth shimmer, 170 BPM, fierce and freezing, instrumental, no vocals'),
    ('raid_grudge_whale', 'Haunted whale bones raid boss battle, deep bowed bass and cello, ghostly choir, heavy slow drums building to fast rhythm, sorrowful and vengeful, 135 BPM, instrumental, no vocals'),
    ('city', 'Grand fantasy RPG capital city theme, lively orchestra, marching snare, bright brass fanfare motifs, bustling and proud, 110 BPM, instrumental, no vocals'),
    ('town', 'Warm fantasy RPG town theme, accordion and mandolin, light strings, friendly bustling market feel, 105 BPM, instrumental, no vocals'),
    ('village', 'Peaceful fantasy RPG village theme, solo acoustic guitar, soft recorder, gentle bells, cozy and nostalgic, 85 BPM, instrumental, no vocals'),
    ('dungeon', 'Dark fantasy RPG dungeon exploration theme, low ambient drones, dripping water echoes, sparse piano notes, distant metallic percussion, tense and mysterious, 70 BPM, instrumental, no vocals'),
]
MUSIC = {}
for _n, _p in _REGIONS + _OTHERS:
    for _seed in (11, 23):
        MUSIC['music_%s_%d' % (_n, _seed)] = S(_p, _seed, MUSIC_SEC, peak=-1.0)
# 願いの大器の巨像の曲の作り直し(依頼者 2026-12-07「コロッサスは別の曲作って」。前の 23 は灰に沈む王の曲へ回した)
_COLOSSUS_B = ('Ancient desert colossus raid boss battle, ominous low brass ostinato, duduk and oud in a dark middle-eastern scale, '
               'thunderous war drums, massive choir swells, grinding stone percussion, 145 BPM, colossal and relentless, instrumental, no vocals')
for _seed in (11, 23, 37):
    MUSIC['music_raid_vessel_colossus_b_%d' % _seed] = S(_COLOSSUS_B, _seed, MUSIC_SEC, peak=-1.0)
# 作り直しの 2 回目(依頼者 2026-12-07「コロッサスちょっと神々しすぎる」): 合唱・聖なる響きを抜き、土臭く重く荒々しく
_COLOSSUS_C = ('Brutal desert stone golem raid boss battle, heavy tribal war drums and frame drums, distorted low cello and bass ostinato, '
               'gritty darbuka rhythm, harsh rattling percussion, grinding rock impacts, aggressive and menacing, no choir, 150 BPM, instrumental, no vocals')
for _seed in (11, 23, 37):
    MUSIC['music_raid_vessel_colossus_c_%d' % _seed] = S(_COLOSSUS_C, _seed, MUSIC_SEC, peak=-1.0)

# 入れる曲(依頼者が選んだ物 2026-12-07「ドラゴン23、羊23、梟はボスの23、コロッサスの23を灰の王の曲に、フロストワイバーン23、クジラ23、ボスは11」)。
# 名前 → (書き出す先, 作り方)。`--bgm` で sounds/ へ ogg で書く(同じ種なら試しと同じ曲になる)
_P = dict(_REGIONS + _OTHERS)
BGM = {
    'boss': ('music/boss.ogg', S(_P['boss'], 11, MUSIC_SEC, peak=-1.0)),
    'raid_crater_dragon': ('music/raid_crater_dragon.ogg', S(_P['raid_crater_dragon'], 23, MUSIC_SEC, peak=-1.0)),
    'raid_star_ram': ('music/raid_star_ram.ogg', S(_P['raid_star_ram'], 23, MUSIC_SEC, peak=-1.0)),
    'raid_mask_owl': ('music/raid_mask_owl.ogg', S(_P['boss'], 23, MUSIC_SEC, peak=-1.0)),
    'raid_frost_wyvern': ('music/raid_frost_wyvern.ogg', S(_P['raid_frost_wyvern'], 23, MUSIC_SEC, peak=-1.0)),
    'raid_grudge_whale': ('music/raid_grudge_whale.ogg', S(_P['raid_grudge_whale'], 23, MUSIC_SEC, peak=-1.0)),
    'ash_king': ('music/ash_king.ogg', S(_P['raid_vessel_colossus'], 23, MUSIC_SEC, peak=-1.0)),
    # 依頼者 2026-12-07「c23で、カルムとグラシエ入れ替えて」
    'raid_vessel_colossus': ('music/raid_vessel_colossus.ogg', S(_COLOSSUS_C, 23, MUSIC_SEC, peak=-1.0)),
    'calm_wastes': ('music/calm_wastes.ogg', S(_P['calm_wastes'], 23, MUSIC_SEC, peak=-1.0)),
    'glacie_mountains': ('music/glacie_mountains.ogg', S(_P['glacie_mountains'], 23, MUSIC_SEC, peak=-1.0)),
}
# 取っておく曲(依頼者「良いので取っておいて」2026-12-07。まだ入れない。--music で同じ曲を作り直せる)
KEEP = ['music_raid_mask_owl_23', 'music_ashvel_11']   # カルム 23・グラシエ 23 は 2026-12-07 に入れた


def load_model(music=False):
    import torch
    from stable_audio_3 import model_configs, StableAudioModel
    w = (os.environ.get('SA3_MUSIC_DIR') or os.path.expanduser('~/stable-audio-3-small-music')) if music else (os.environ.get('SA3_DIR') or os.path.expanduser('~/stable-audio-3-small-sfx'))
    cfg = json.load(open(os.path.join(w, 'model_config.json')))

    def local(o):   # 文の読み手(t5gemma)を手元のフォルダから読む
        if isinstance(o, dict):
            if 'repo_id' in o and 'subfolder' in o:
                o.pop('repo_id')
                o['model_path'] = w
            for v in o.values():
                local(v)
        elif isinstance(o, list):
            for v in o:
                local(v)
    local(cfg)
    tmp = tempfile.NamedTemporaryFile('w', suffix='.json', delete=False)
    json.dump(cfg, tmp)
    tmp.close()

    class Local(model_configs.ModelConfig):
        def resolve(self):
            return tmp.name, os.path.join(w, 'model.safetensors')
    import stable_audio_3.model as sm
    sm.all_models['small-sfx'] = Local('local', 'model_config.json', 'model.safetensors')
    torch.set_num_threads(os.cpu_count())
    return StableAudioModel.from_pretrained('small-sfx', device='cpu')


def generate(model, s):
    import torch, soundfile as sf
    kw = dict(prompt=s['prompt'], duration=max(GEN_SEC, s['cap']), seed=s['seed'], steps=STEPS, duration_padding_sec=PAD)
    if s['init']:
        a, sr = sf.read(os.path.join(SOUNDS, s['init']), always_2d=True)
        kw.update(init_audio=(sr, torch.tensor(a.T, dtype=torch.float32)), init_noise_level=s['noise'])
    a = model.generate(**kw)
    if isinstance(a, (list, tuple)):
        a = a[0]
    a = a.squeeze(0) if a.dim() == 3 else a
    return a.float().cpu().numpy().T, 44100


def shape(a, sr, s):
    """頭の無音を切り、cap 秒で切り、peak dB へ揃え、終わりを細く消す。cap・peak が None なら元の音(init)に合わせる。"""
    import numpy as np, soundfile as sf
    if s['cap'] is None or s['peak'] is None:
        b, _ = sf.read(os.path.join(SOUNDS, s['init']), always_2d=True)
        s = dict(s, cap=s['cap'] or len(b) / sr, peak=s['peak'] if s['peak'] is not None else 20 * np.log10(np.abs(b).max()))
    m = np.abs(a).max(1)
    w = int(sr * 0.01)
    env = np.array([m[j:j + w].max() for j in range(0, len(m), w)])
    on = np.where(env > env.max() * 10 ** (-40 / 20))[0]
    st = max(0, on[0] * w - int(sr * 0.005))
    en = min(len(a), (on[-1] + 1) * w, st + int(sr * s['cap']))
    a = a[st:en]
    a = a / np.abs(a).max() * 10 ** (s['peak'] / 20)
    n = min(len(a) // 3, int(sr * (2.0 if s['cap'] > 20 else 0.08)))   # 曲は 2 秒で消す
    a[-n:] *= np.linspace(1, 0, n)[:, None]
    return a


def write(a, sr, dest, mp3=False):
    import soundfile as sf
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    with tempfile.TemporaryDirectory() as t:
        wav = os.path.join(t, 'a.wav')
        sf.write(wav, a, sr)
        part = dest + ('.part.mp3' if mp3 else '.part.ogg')
        codec = ['-b:a', '192k'] if mp3 else ['-ac', '1', '-ar', '44100', '-c:a', 'libvorbis', '-q:a', '6']
        subprocess.check_call(['ffmpeg', '-nostdin', '-y', '-loglevel', 'error', '-i', wav] + codec + [part])
        os.replace(part, dest)


def main():
    bgm = '--bgm' in sys.argv
    music = '--music' in sys.argv
    trial = '--trial' in sys.argv or music
    names = [a for a in sys.argv[1:] if not a.startswith('--')]
    out = BGM if bgm else SFX
    table = MUSIC if music else TRIALS if trial else {k: v[1] for k, v in out.items()}
    names = names or list(table)
    model = load_model(music or bgm)
    for n in names:
        s = table[n]
        a, sr = generate(model, s)
        a = shape(a, sr, s)
        dest = os.path.join(PREVIEW, n + '.mp3') if trial else os.path.join(SOUNDS, out[n][0])
        write(a, sr, dest, mp3=trial)
        print('%-28s → %s  %.2f 秒' % (n, os.path.relpath(dest, ROOT), len(a) / sr), flush=True)


if __name__ == '__main__':
    main()
