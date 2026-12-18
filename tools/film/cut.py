"""PV の編集(開発用)。撮影のコマ(FilmDirector が書く raw/<場面>/NNNNNN.png と times.txt)を、編集表どおりに並べて mp4 にする。

py -3 tools/film/cut.py <編集表の JSON> [--preview]   (--preview: 960×540・速い符号化で確認用)

編集表:
{
  "raw": "C:/tools/mmmo-video/raw", "out": "C:/tools/mmmo-video/mmmo_pv.mp4", "fps": 30, "size": [1920, 1080],
  "music": "<ogg>", "music_from": 0.0, "music_gain": -3, "fade_out": 2.0,
  "clips": [
    {"shot": "<場面>", "from": 0.5, "len": 2.0, "speed": 1.0, "text": "字幕", "sub": "小さい字幕", "fade_in": 0, "fade_out": 0, "flash": 0, "zoom": [1.0, 1.08], "center": [0.5, 0.5], "bright": 1.4},
    {"card": true, "len": 3.0, "text": "MMMO", "sub": "...", "bg": [0, 0, 0]}
  ],
  "sfx": [{"at": 12.3, "file": "<ogg>", "gain": -6}]
}
- コマは撮影のゲームの時刻で引く: 出力の i 枚目 = 場面の from + i / fps × speed 秒に一番近いコマ(遅回しは speed < 1)。
- 音は ffmpeg で 48kHz に起こし、numpy で重ねて、映像と一緒に符号化する。
"""
import json
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

import imageio_ffmpeg

FF = imageio_ffmpeg.get_ffmpeg_exe()
RATE = 48000
FONT_B = 'C:/Windows/Fonts/YuGothB.ttc'
FONT_M = 'C:/Windows/Fonts/YuGothM.ttc'


def load_times(d):
    ts = []
    with open(os.path.join(d, 'times.txt'), encoding='utf-8') as f:
        for line in f:
            p = line.split()
            if len(p) == 2 and os.path.exists(os.path.join(d, '%06d.png' % int(p[0]))):
                ts.append((float(p[1]), int(p[0])))
    ts.sort()
    return np.array([t for t, _ in ts]), [i for _, i in ts]


def text_layer(size, clip, scale):
    w, h = size
    im = Image.new('RGBA', size, (0, 0, 0, 0))
    if not clip.get('text') and not clip.get('sub'):
        return None
    d = ImageDraw.Draw(im)
    card = clip.get('card')
    big = int((150 if card else 64) * scale * clip.get('text_scale', 1.0))
    small = int((40 if card else 30) * scale)
    fb = ImageFont.truetype(FONT_B, big)
    fs = ImageFont.truetype(FONT_M, small)
    pos = clip.get('pos', 'center' if card else 'bottom_left')
    t, s = clip.get('text', ''), clip.get('sub', '')
    tw = d.textbbox((0, 0), t, font=fb)[2] if t else 0
    sw = d.textbbox((0, 0), s, font=fs)[2] if s else 0
    th = big * 1.2 if t else 0
    if pos == 'center':
        x0, y0 = (w - tw) // 2, h // 2 - int(th * 0.6)
        xs = (w - sw) // 2
    else:
        x0 = xs = int(90 * scale)
        y0 = h - int(150 * scale) - int(th)
    # 影(にじませた黒)を敷いて、どの背景でも読めるように
    sh = Image.new('RGBA', size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    if t:
        sd.text((x0, y0), t, font=fb, fill=(0, 0, 0, 200))
    if s:
        sd.text((xs, y0 + th), s, font=fs, fill=(0, 0, 0, 200))
    sh = sh.filter(ImageFilter.GaussianBlur(6 * scale))
    im.alpha_composite(sh)
    if t:
        d.text((x0, y0), t, font=fb, fill=tuple(clip.get('color', [255, 244, 222])) + (255,))
    if s:
        d.text((xs, y0 + th), s, font=fs, fill=(230, 226, 214, 255))
    return im


def frames(spec, size, fps):
    raw = spec['raw']
    cache = {}
    scale = size[0] / 1920
    for clip in spec['clips']:
        n = int(round(clip['len'] * fps))
        layer = text_layer(size, clip, scale)
        if clip.get('card'):
            bg = Image.new('RGB', size, tuple(clip.get('bg', [0, 0, 0])))
            base = bg.convert('RGBA')
            if layer:
                base.alpha_composite(layer)
            for i in range(n):
                a = fade(clip, i, n, fps)
                yield dim(base.convert('RGB'), a)
            continue
        d = os.path.join(raw, clip['shot'])
        if d not in cache:
            cache[d] = load_times(d)
        ts, idx = cache[d]
        z0, z1 = clip.get('zoom', [1.0, 1.0])
        for i in range(n):
            t = clip.get('from', 0) + i / fps * clip.get('speed', 1.0)
            k = int(np.argmin(np.abs(ts - t)))
            im = Image.open(os.path.join(d, '%06d.png' % idx[k])).convert('RGB')
            zz = z0 + (z1 - z0) * (i / max(1, n - 1))
            im = fit(im, size, zz, clip.get('center'))
            if clip.get('bright'):
                g = 1.0 / clip['bright']
                im = im.point([int(255 * (v / 255) ** g) for v in range(256)] * 3)
            if layer:
                rgba = im.convert('RGBA')
                rgba.alpha_composite(layer)
                im = rgba.convert('RGB')
            a = fade(clip, i, n, fps)
            if clip.get('flash') and i < clip['flash'] * fps:
                f = 1 - i / (clip['flash'] * fps)
                im = Image.blend(im, Image.new('RGB', size, (255, 255, 255)), f * 0.85)
            yield dim(im, a)


def fit(im, size, zoom=1.0, center=None):
    w, h = size
    s = max(w / im.width, h / im.height) * zoom
    im = im.resize((max(w, int(im.width * s)), max(h, int(im.height * s))), Image.LANCZOS)
    x, y = (im.width - w) // 2, (im.height - h) // 2
    if center:   # 寄せる中心(元の絵の割合 [横, 縦])
        x = min(max(0, int(center[0] * im.width - w / 2)), im.width - w)
        y = min(max(0, int(center[1] * im.height - h / 2)), im.height - h)
    return im.crop((x, y, x + w, y + h))


def fade(clip, i, n, fps):
    a = 1.0
    fi, fo = clip.get('fade_in', 0) * fps, clip.get('fade_out', 0) * fps
    if fi > 0 and i < fi:
        a = min(a, i / fi)
    if fo > 0 and i >= n - fo:
        a = min(a, (n - 1 - i) / fo)
    return max(0.0, a)


def dim(im, a):
    if a >= 0.999:
        return im
    return Image.blend(Image.new('RGB', im.size, (0, 0, 0)), im, a)


def decode(path):
    r = subprocess.run([FF, '-v', 'error', '-i', path, '-f', 's16le', '-ac', '2', '-ar', str(RATE), '-'], capture_output=True, check=True)
    return np.frombuffer(r.stdout, dtype=np.int16).reshape(-1, 2).astype(np.float32) / 32768


def audio(spec, total, path):
    mix = np.zeros((int(total * RATE) + RATE, 2), np.float32)
    if spec.get('music'):
        m = decode(spec['music'])[int(spec.get('music_from', 0) * RATE):]
        m = m[:len(mix)] * 10 ** (spec.get('music_gain', 0) / 20)
        fo = int(spec.get('fade_out', 2.0) * RATE)
        end = min(len(m), int(total * RATE))
        m = m[:end].copy()
        if fo > 0:
            m[max(0, end - fo):end] *= np.linspace(1, 0, end - max(0, end - fo))[:, None]
        mix[:len(m)] += m
    for s in spec.get('sfx', []):
        a = decode(s['file']) * 10 ** (s.get('gain', 0) / 20)
        st = int(s['at'] * RATE)
        if st >= len(mix):
            continue
        a = a[:len(mix) - st]
        mix[st:st + len(a)] += a
    mix = mix[:int(total * RATE)]
    peak = np.max(np.abs(mix)) if len(mix) else 0
    if peak > 0.98:
        mix *= 0.98 / peak
    pcm = (mix * 32767).astype(np.int16)
    import wave
    with wave.open(path, 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())


def main():
    spec = json.load(open(sys.argv[1], encoding='utf-8'))
    preview = '--preview' in sys.argv
    fps = spec.get('fps', 30)
    size = tuple(spec.get('size', [1920, 1080]))
    if preview:
        size = (size[0] // 2, size[1] // 2)
    out = spec['out'] if not preview else spec['out'].replace('.mp4', '_preview.mp4')
    total = sum(c['len'] for c in spec['clips'])
    wav = out + '.wav'
    audio(spec, total, wav)
    cmd = [FF, '-y', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '%dx%d' % size, '-r', str(fps), '-i', '-', '-i', wav,
           '-c:v', 'libx264', '-preset', 'veryfast' if preview else 'slow', '-crf', '23' if preview else '17', '-pix_fmt', 'yuv420p',
           '-c:a', 'aac', '-b:a', '192k', '-shortest', '-movflags', '+faststart', out]
    p = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    n = 0
    for im in frames(spec, size, fps):
        p.stdin.write(im.tobytes())
        n += 1
    p.stdin.close()
    p.wait()
    os.remove(wav)
    print('cut OK %s(%d コマ・%.1f 秒)' % (out, n, n / fps))


if __name__ == '__main__':
    main()
