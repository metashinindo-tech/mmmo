"""竜の翼の向きの計算(gen_fafnir.py と gen_anims.py の fafnir() で共通)。
回転は Java の ModelPart と同じ R = Rz·Ry·Rx(度)。骨の +y が骨の伸びる向き、骨の x が翼の面の法線(指は x 軸まわりに扇に開く)。
"""
import math
import numpy as np


def rotm(x, y, z):
    x, y, z = math.radians(x), math.radians(y), math.radians(z)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def euler(R, near=None):
    """R = Rz·Ry·Rx を (x, y, z) 度に。near を渡せば、それに近い同じ回転の表し方を選ぶ(動きの途中で角度が飛ばないように)。"""
    sy = max(-1.0, min(1.0, -R[2, 0]))
    y = math.asin(sy)
    if abs(R[2, 0]) < 0.9999:
        x = math.atan2(R[2, 1], R[2, 2]); z = math.atan2(R[1, 0], R[0, 0])
    else:
        x = math.atan2(-R[1, 2], R[1, 1]); z = 0.0
    a = (math.degrees(x), math.degrees(y), math.degrees(z))
    if near is None: return a
    b = (a[0] + 180, 180 - a[1], a[2] + 180)   # もう一つの分解
    def wrap(v, n): return v + 360 * round((n - v) / 360)
    best = None
    for c in (a, b):
        c = tuple(wrap(v, n) for v, n in zip(c, near))
        d = sum((v - n) ** 2 for v, n in zip(c, near))
        if best is None or d < best[0]: best = (d, c)
    return best[1]


def norm(v):
    v = np.array(v, dtype=float)
    return v / (np.linalg.norm(v) or 1.0)


def aim(direction, normal, back):
    """骨の +y を direction へ、x を normal(direction に直交化)へ向ける回転。z(指の開く向き)が back の側を向くよう x の符号を選ぶ。"""
    Y = norm(direction)
    X = np.array(normal, dtype=float)
    X = norm(X - X.dot(Y) * Y)
    Z = np.cross(X, Y)
    if Z.dot(np.array(back, dtype=float)) < 0:
        X = -X
        Z = -Z
    return np.stack([X, Y, Z], axis=1)


def wing(s, hum_dir, fore_dir, hum_n, fore_n, back=(0, 0, 1), near_h=None, near_f=None):
    """左右 s(+1=左)の上腕・前腕の回転(親の空間での Euler 度)。hum_dir/fore_dir は体の空間の向き。"""
    Rh = aim(hum_dir, hum_n, back)
    Rf = aim(fore_dir, fore_n, back)
    return euler(Rh, near_h), euler(Rh.T @ Rf, near_f)


# ------------------------------------------------------------------ ファフニールの翼の寸法(gen_fafnir.py と動きで共通)
BODY_Y = -2.8                      # 体の骨の高さ(Java の y)
SHOULDER = (7.2, -5.5, -10.0)      # 左の肩(体の空間)
HUM_L, FORE_L = 14.5, 24.0         # 上腕・前腕の長さ
WRIST_H = 5.3                      # 手首の要から地面まで
FINGER_FOLD = (150, 160, 168, 176) # 畳んだ指の開き(度)
FINGER_SPREAD = (28, 58, 90, 122)  # 広げた指の開き


def shoulder(s):
    return np.array([s * SHOULDER[0], SHOULDER[1], SHOULDER[2]])


def elbow_ik(S, H, a, b, pole):
    """二関節: 肩 S から手 H へ、長さ a・b、肘は pole の側へ。届かなければ伸ばし切る。"""
    d = H - S
    L = np.linalg.norm(d)
    u = d / (L or 1.0)
    L = min(L, a + b - 1e-3)
    x = (a * a - b * b + L * L) / (2 * L)
    h = math.sqrt(max(0.0, a * a - x * x))
    p = np.array(pole, dtype=float)
    p = p - p.dot(u) * u
    p = p / (np.linalg.norm(p) or 1.0)
    return S + u * x + p * h


def folded_dirs(s, hand=None, pole=None):
    """畳んだ翼: 手首を hand(体の空間)に置く時の上腕・前腕の向き。既定は休みの姿勢の位置。"""
    S = shoulder(s)
    if hand is None:
        hand = (s * 11.5, 24.0 - BODY_Y - WRIST_H, -17.0)
    E = elbow_ik(S, np.array(hand, dtype=float), HUM_L, FORE_L, pole if pole is not None else (s * 0.6, -0.2, 0.8))
    return norm(E - S), norm(np.array(hand) - E)


FOLD_N, FOLD_BACK = (0, -1, 0), None


def fold_back(s):
    return (-s, -0.2, 0.4)


def rest_wing(s):
    hd, fd = folded_dirs(s)
    return wing(s, hd, fd, FOLD_N, FOLD_N, back=fold_back(s))
