"""Synthesize the extra Daybreak tones and sleep loops, without any sampled recordings."""
import math
import random
import sys
import wave
from array import array
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DESTINATIONS = [ROOT / "android/app/src/main/res/raw", ROOT / "ios/Daybreak"]
RATE = 22050
DURATION = 8


def samples(name):
    rng = random.Random(1920)
    brown = 0
    for frame in range(RATE * DURATION):
        t = frame / RATE
        white = rng.uniform(-1, 1)
        if name == "white_noise":
            yield 0.065 * white
        elif name == "brown_noise":
            brown = 0.992 * brown + 0.009 * white
            # Cross the loop seam quietly to avoid an audible click.
            yield brown * min(t * 25, (DURATION - t) * 25, 1)
        elif name == "daylight":
            hz = [392, 494, 587, 784, 740, 587, 494, 440][int(t)]
            phase = 2 * math.pi * hz * (t % 1)
            envelope = min(1, (t % 1) * 40) * math.exp(-4 * (t % 1))
            yield (0.5 * math.sin(phase) + 0.11 * math.sin(phase * 2)) * envelope
        elif name == "signal":
            # Three short pulses and a pause, alternating between two pitches.
            offset = t % 0.25
            if int(t * 4) % 4 == 3 or offset > 0.18:
                yield 0
            else:
                hz = 880 if int(t) % 2 == 0 else 1046
                envelope = min(1, offset * 100, (0.18 - offset) * 100)
                yield envelope * 0.44 * math.sin(2 * math.pi * hz * offset)
        else:
            raise ValueError(name)


if __name__ == "__main__":
    for sound in ["white_noise", "brown_noise", "daylight", "signal"]:
        pcm = array("h", (round(x * 32767) for x in samples(sound)))
        assert len(pcm) == RATE * DURATION and 0 < max(map(abs, pcm)) < 32767
        if sys.byteorder != "little":
            pcm.byteswap()
        for dest in DESTINATIONS:
            with wave.open(str(dest / (sound + ".wav")), "wb") as output:
                output.setparams((1, 2, RATE, 0, "NONE", ""))
                output.writeframes(pcm.tobytes())
