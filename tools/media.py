"""Render the Daybreak launcher artwork and synthesize seamless ambient sounds."""
import array
import math
import random
import shutil
import wave
from pathlib import Path

from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1]
ios = root / "ios/Daybreak"
raw = root / "android/app/src/main/res/raw"
# iOS applies its own corner mask. Match the Android vector in a 108-unit grid.
img = Image.new("RGB", (4320, 4320), "#161B20")
draw = ImageDraw.Draw(img)
gold = "#FFC877"
draw.pieslice((1080, 1480, 3240, 3640), 180, 360, fill=gold)
for x, y, u, v in [(17,70,91,70), (31,80,77,80), (46,90,62,90),
                   (54,21,54,29), (26,32,31,38), (82,32,77,38)]:
    draw.line((40*x,40*y,40*u,40*v), fill=gold, width=160)
    for a, b in [(x,y), (u,v)]:
        draw.ellipse((a*40-80,b*40-80,a*40+80,b*40+80),fill=gold)
img.resize((1024,1024),Image.Resampling.LANCZOS).save(ios / "Assets.xcassets/AppIcon.appiconset/Daybreak.png")
for sound in ["rain", "surf", "ember"]:
    rng = random.Random(481)
    values = array.array("h")
    low = 0
    for i in range(22050 * 8):
        t = i / 22050
        white = rng.uniform(-1, 1)
        low = .97 * low + .03 * white
        if sound == "surf":
            sample = (low * .8 + white * .025) * (1 - .55 * math.cos(t * math.pi / 4))
        elif sound == "rain":
            sample = white * .07 + .24 * low
        else:
            note = [659, 784, 988, 1318][int(t * 2) % 4]
            decay = math.exp(-7 * (t % .5))
            sample = .62 * math.sin(2 * math.pi * note * t) * decay
        values.append(round(sample * 30000))
    with wave.open(str(raw / (sound + ".wav")), "wb") as out:
        out.setparams((1, 2, 22050, 0, "NONE", ""))
        out.writeframes(values.tobytes())
for name in raw.glob("*.wav"):
    shutil.copyfile(name, ios / name.name)
