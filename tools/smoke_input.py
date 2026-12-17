"""画面なしのクライアント(client_smoke.sh の Xvfb)に、キー・文字・クリックを送って画面を撮る。開発用(jar には入らない)。

python3 tools/smoke_input.py <表示 :N> <XAUTHORITY のファイル> <手順のファイル>
手順のファイルは 1 行に 1 つ(# から後は注記):
  key <名前>        キーを 1 回押す(X の keysym の名前: t, Return, Escape, c, F1 など)
  type <文字>       文字を打つ(英数字と記号。空白も可)
  cmd <コマンド>    チャットを開いてコマンドを打つ(先頭の / は付けない)
  click <x> <y>     左クリック(画面の画素。854×480)
  move <x> <y>      カーソルを動かすだけ
  scroll <n>        今のカーソルの所でホイールを n 段回す(正 = 下、負 = 上)
  press             今の場所で左クリック(カーソルを動かさない。視点を動かさずに攻撃する)
  use               今の場所で右クリック(視点の先のブロックや実体を使う)
  down / up         左クリックを押したまま / 離す
  rdown / rup       右クリックを押したまま / 離す
  kdown / kup <名前> キーを押したまま / 離す(移動しながらの回避など)
  rec <名前>        画面の録画を始める(tools/preview/client_rec_<名前>.mp4。ffmpeg の x11grab)
  stoprec           録画を止める
  wait <秒>         待つ
  shot <名前>       画面を tools/preview/client_ui_<名前>.png に撮る
"""
import os
import subprocess
import sys
import time

from Xlib import X, XK, display
from Xlib.ext import xtest

# 打つ文字 → (keysym の名前, Shift を押すか)。US 配列
SHIFTED = {'!': '1', '@': '2', '#': '3', '$': '4', '%': '5', '^': '6', '&': '7', '*': '8', '(': '9', ')': '0', '_': 'minus', '+': 'equal',
           '{': 'bracketleft', '}': 'bracketright', '|': 'backslash', ':': 'semicolon', '"': 'apostrophe', '<': 'comma', '>': 'period', '?': 'slash', '~': 'grave'}
PLAIN = {' ': 'space', '-': 'minus', '=': 'equal', '[': 'bracketleft', ']': 'bracketright', '\\': 'backslash', ';': 'semicolon', "'": 'apostrophe',
         ',': 'comma', '.': 'period', '/': 'slash', '`': 'grave'}


def code(d, name):
    sym = XK.string_to_keysym(name)
    if sym == 0:
        raise SystemExit('知らないキー: ' + name)
    return d.keysym_to_keycode(sym)


def press(d, name, shift=False):
    shift_code = code(d, 'Shift_L')
    if shift:
        xtest.fake_input(d, X.KeyPress, shift_code)
    c = code(d, name)
    xtest.fake_input(d, X.KeyPress, c)
    d.sync()
    time.sleep(0.04)
    xtest.fake_input(d, X.KeyRelease, c)
    if shift:
        xtest.fake_input(d, X.KeyRelease, shift_code)
    d.sync()
    time.sleep(0.04)


def strip(disp, auth):
    """画面の左下(会話欄の入力の帯が出る所。ホットバーより左)の明るさの平均。撮れなければ None。"""
    try:
        png = subprocess.run(['import', '-display', disp, '-window', 'root', '-crop', '200x20+2+456', 'png:-'],
                             env=dict(os.environ, XAUTHORITY=auth), capture_output=True, timeout=10).stdout
        from PIL import Image
        import io
        im = Image.open(io.BytesIO(png)).convert('L')
        return sum(im.getdata()) / (im.width * im.height)
    except Exception:
        return None


def chat_opened(disp, auth, before, wait=3.0):
    """会話欄が開いた(左下の帯が変わった)か。撮れない時は 1 秒待って True。wait 秒で変わらなければ False。"""
    if before is None:
        time.sleep(1.0)
        return True
    end = time.time() + wait
    while time.time() < end:
        time.sleep(0.2)
        now = strip(disp, auth)
        if now is None or abs(now - before) > max(3.0, before * 0.05):
            return True
    return False


def type_text(d, text):
    for ch in text:
        if ch.isalpha() and ch.isupper():
            press(d, ch.lower(), True)
        elif ch.isalnum():
            press(d, ch)
        elif ch in SHIFTED:
            press(d, SHIFTED[ch], True)
        elif ch in PLAIN:
            press(d, PLAIN[ch])
        else:
            raise SystemExit('打てない文字: ' + ch)


def move(d, x, y):
    xtest.fake_input(d, X.MotionNotify, x=x, y=y)
    d.sync()
    time.sleep(0.08)


def click(d, x, y):
    move(d, x, y)
    xtest.fake_input(d, X.ButtonPress, 1)
    d.sync()
    time.sleep(0.06)
    xtest.fake_input(d, X.ButtonRelease, 1)
    d.sync()
    time.sleep(0.1)


def main():
    disp, auth, steps = sys.argv[1], sys.argv[2], sys.argv[3]
    os.environ['XAUTHORITY'] = auth
    d = display.Display(disp)
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
    rec = None
    for raw in open(steps, encoding='utf-8'):
        line = raw.split('#', 1)[0].strip() if not raw.lstrip().startswith(('cmd', 'type')) else raw.strip()
        if not line:
            continue
        op, _, arg = line.partition(' ')
        if op == 'key':
            press(d, arg)
        elif op == 'type':
            type_text(d, arg)
        elif op == 'hold':
            # hold <キー> <秒>: キーを押し続ける(長押しの確認)
            name, secs = arg.split()
            c = code(d, name)
            xtest.fake_input(d, X.KeyPress, c)
            d.sync()
            time.sleep(float(secs))
            xtest.fake_input(d, X.KeyRelease, c)
            d.sync()
        elif op == 'cmd':
            # 会話欄が開いたのを画面の左下の帯の変わり方で確かめてから打つ(重い時に開く前に打ち始めて頭の文字を落とすため。2026-11-26 の総点検)。
            # 押し直すと開いていた時に「t」が入るので、押すのは 1 回だけ。分からなければ 3 秒待ってから打つ
            before = strip(disp, auth)
            press(d, 't')
            chat_opened(disp, auth, before)
            time.sleep(0.3)
            type_text(d, '/' + arg)
            press(d, 'Return')
            time.sleep(0.4)
        elif op == 'click':
            x, y = arg.split()
            click(d, int(x), int(y))
        elif op == 'use':
            xtest.fake_input(d, X.ButtonPress, 3)
            d.sync()
            time.sleep(0.06)
            xtest.fake_input(d, X.ButtonRelease, 3)
            d.sync()
        elif op == 'press':
            xtest.fake_input(d, X.ButtonPress, 1)
            d.sync()
            time.sleep(0.06)
            xtest.fake_input(d, X.ButtonRelease, 1)
            d.sync()
        elif op in ('rdown', 'rup'):
            # rdown / rup: 右クリックを押したまま / 離す(ピンボールの発射の溜め。2026-11-26)
            xtest.fake_input(d, X.ButtonPress if op == 'rdown' else X.ButtonRelease, 3)
            d.sync()
        elif op in ('down', 'up'):
            # down / up: 左クリックを押したまま / 離す(長押しの確認。弓の溜め射ち)
            xtest.fake_input(d, X.ButtonPress if op == 'down' else X.ButtonRelease, 1)
            d.sync()
        elif op == 'move':
            x, y = arg.split()
            move(d, int(x), int(y))
        elif op == 'scroll':
            n = int(arg)
            for _ in range(abs(n)):
                b = 5 if n > 0 else 4
                xtest.fake_input(d, X.ButtonPress, b)
                xtest.fake_input(d, X.ButtonRelease, b)
                d.sync()
                time.sleep(0.05)
        elif op in ('kdown', 'kup'):
            xtest.fake_input(d, X.KeyPress if op == 'kdown' else X.KeyRelease, code(d, arg))
            d.sync()
        elif op == 'rec':
            out = os.path.join(root, 'tools/preview', 'client_rec_%s.mp4' % arg)
            rec = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'x11grab', '-framerate', '20', '-video_size', '854x480', '-i', disp,
                                    '-c:v', 'libx264', '-preset', 'ultrafast', '-pix_fmt', 'yuv420p', out],
                                   env=dict(os.environ, XAUTHORITY=auth), stdin=subprocess.PIPE)
        elif op == 'stoprec':
            if rec:
                rec.communicate(b'q', timeout=30)
                rec = None
        elif op == 'wait':
            time.sleep(float(arg))
        elif op == 'shot':
            out = os.path.join(root, 'tools/preview', 'client_ui_%s.png' % arg)
            subprocess.run(['import', '-display', disp, '-window', 'root', out], env=dict(os.environ, XAUTHORITY=auth), check=False)
            print('画面:', os.path.relpath(out, root))
        else:
            raise SystemExit('知らない手順: ' + line)
    if rec:
        rec.communicate(b'q', timeout=30)


if __name__ == '__main__':
    main()
