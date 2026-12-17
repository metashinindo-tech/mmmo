"""生成した PNG を、画素が今のファイルと同じなら書き直さない(2026-12-08)。

PNG はまとめて圧縮し直した(96f2927c)ので、生成元が同じ絵を書くと圧縮の違いだけの差分が出る。
生成元の頭で `import stable_png  # noqa: F401` とすると、Image.save が PNG の時だけこの判定を通る。
"""
import os

from PIL import Image

_save = Image.Image.save


def _stable_save(self, fp, format=None, **params):
    if isinstance(fp, (str, os.PathLike)) and str(fp).lower().endswith('.png') and os.path.exists(fp):
        try:
            with Image.open(fp) as old:
                if old.size == self.size and old.convert('RGBA').tobytes() == self.convert('RGBA').tobytes():
                    return None
        except OSError:
            pass
    out = _save(self, fp, format, **params)
    # 書いた PNG は、入っている物と同じ圧縮へ(tools/slim_png。画素は同じ。消してから書き直す生成元でも、中身が同じなら同じファイルになる。2026-12-09)
    if isinstance(fp, (str, os.PathLike)) and str(fp).lower().endswith('.png') and '/src/main/resources/' in os.path.abspath(str(fp)).replace(os.sep, '/'):
        try:
            import slim_png
            slim_png.slim_file(str(fp))
        except ImportError:
            pass
    return out


Image.Image.save = _stable_save
