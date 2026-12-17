"""箱(キューブ)を組み合わせてモブのモデルを書くための小さな道具。geo_export.export() で GeckoLib の .geo.json と絵に書き出す。

座標は Java のモデルの空間: 単位は 1/16 ブロック、y は下向き、足元が y=24、前が z 負、+x がモブの左。
part(親, 名前, 位置, 回転) で骨(動かせる部位)を作り、box(親, 材質, x, y, z, 幅, 高さ, 奥行き) で箱を付ける。
回転はラジアン(Java の ModelPart と同じ向き): x 正=前へ倒れる(下向きの脚なら後ろへ振れる)、z 正=+x 向きの腕が下がる。
名前を付けない部位(pivot)は親の骨にまとめられる(動かさない飾り向け)。
"""


class Part:
    def __init__(self, name, parent=None, off=(0, 0, 0), rot=(0, 0, 0)):
        self.name, self.parent, self.off, self.rot = name, parent, off, rot
        self.cubes, self.children = [], []
        if parent: parent.children.append(self)


class Model:
    def __init__(self):
        self.n = 0
        self.root = Part('root')

    def part(self, parent, off=(0, 0, 0), rot=(0, 0, 0), name=None):
        if name is None:
            name = 'p%d' % self.n; self.n += 1
        return Part(name, parent, off, rot)

    def box(self, parent, mat, x, y, z, w, h, d, off=(0, 0, 0), rot=(0, 0, 0)):
        q = self.part(parent, off, rot)
        q.cubes.append((mat, x, y, z, w, h, d))
        return q

    def pivot(self, parent, x, y, z, xr, yr, zr):
        return self.part(parent, (x, y, z), (xr, yr, zr))
