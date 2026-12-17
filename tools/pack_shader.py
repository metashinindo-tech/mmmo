"""シェーダーパック shaderpacks/<名前> を zip にする(開発用の道具。jar には入れない)。

使い方:
  python3 tools/pack_shader.py [名前] [--out 出し先のフォルダ] [--install]
  --install: run/shaderpacks へ置き、run/config/iris.properties でそのパックを選んで有効にする(開発時の確認用。runClient -PwithIris)
"""
import os, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def pack(name, out_dir):
    src = os.path.join(ROOT, 'shaderpacks', name)
    os.makedirs(out_dir, exist_ok=True)
    dest = os.path.join(out_dir, name + '.zip')
    tmp = dest + '.part'
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as z:
        for base, _, files in os.walk(src):
            for f in sorted(files):
                p = os.path.join(base, f)
                z.write(p, os.path.relpath(p, src))
    os.replace(tmp, dest)
    return dest


def install(name, enable=True):
    dest = pack(name, os.path.join(ROOT, 'run', 'shaderpacks'))
    cfg = os.path.join(ROOT, 'run', 'config', 'iris.properties')
    lines = open(cfg).read().splitlines() if os.path.exists(cfg) else []
    keep = [l for l in lines if not l.startswith(('shaderPack=', 'enableShaders='))]
    keep += ['shaderPack=' + name + '.zip', 'enableShaders=' + ('true' if enable else 'false')]
    os.makedirs(os.path.dirname(cfg), exist_ok=True)
    open(cfg, 'w').write('\n'.join(keep) + '\n')
    return dest


if __name__ == '__main__':
    args = sys.argv[1:]
    name = next((a for a in args if not a.startswith('--') and (args.index(a) == 0 or args[args.index(a) - 1] != '--out')), 'MMMO-Anime')
    if '--install' in args:
        print(install(name, '--off' not in args))
    else:
        out = args[args.index('--out') + 1] if '--out' in args else os.path.join(ROOT, 'build', 'shaderpacks')
        print(pack(name, out))
