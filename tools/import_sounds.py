import subprocess
import sys
import urllib.request
from pathlib import Path

import numpy as np

UA = "AtmosSoundImport/1.0"
SOURCES = {
    "de_alert.ogg": "https://upload.wikimedia.org/wikipedia/commons/8/80/E57_Motorsirene_Heulton_Neu-Ulm.ogg",
    "de_all_clear.ogg": "https://upload.wikimedia.org/wikipedia/commons/4/4e/Sirene_Entwarnung_Dauerton_1_Min.ogg",
    "us_siren.mp3": "https://cdn.freesound.org/previews/714/714426_8796027-hq.mp3",
    "wind_howl.mp3": "https://cdn.freesound.org/previews/185/185070_3279921-hq.mp3",
    "wind_strong.mp3": "https://cdn.freesound.org/previews/376/376533_3256739-hq.mp3",
    "freight.mp3": "https://cdn.freesound.org/previews/637/637568_612689-hq.mp3",
    "hail.mp3": "https://cdn.freesound.org/previews/685/685618_10556713-hq.mp3",
    "pneumatic.ogg": "https://upload.wikimedia.org/wikipedia/commons/b/b5/Pneumatische_Sirene_-_Alarm.ogg",
}
LOUD = "loudnorm=I=-14:TP=-1.5:LRA=11"


def fetch(raw: Path):
    raw.mkdir(parents=True, exist_ok=True)
    for name, url in SOURCES.items():
        target = raw / name
        if not target.exists():
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            target.write_bytes(urllib.request.urlopen(req, timeout=120).read())


def loudest(path: Path, seconds: float) -> float:
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "s16le", "-ac", "1", "-ar", "8000", "-"],
                         capture_output=True, check=True).stdout
    energy = np.frombuffer(raw, np.int16).astype(float) ** 2
    window = int(seconds * 8000)
    sums = np.convolve(energy, np.ones(window), "valid")[::800]
    return float(np.argmax(sums) * 800 / 8000)


def ffmpeg(inputs, graph, out: Path):
    args = ["ffmpeg", "-v", "error", "-y"]
    for i in inputs:
        args += ["-i", str(i)]
    args += ["-filter_complex", graph, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", str(out)]
    subprocess.run(args, check=True)


def loop(src: Path, start: float, length: float, fade: float, out: Path):
    ffmpeg([src],
           f"[0]atrim={start}:{start + length + fade},asetpts=N/SR/TB,{LOUD},asplit=3[a][b][c];"
           f"[a]atrim=0:{fade},asetpts=N/SR/TB,afade=t=in:d={fade}:curve=qsin[head];"
           f"[b]atrim={fade}:{length},asetpts=N/SR/TB[body];"
           f"[c]atrim={length}:{length + fade},asetpts=N/SR/TB,afade=t=out:d={fade}:curve=qsin[tail];"
           "[head][tail]amix=inputs=2:normalize=0[join];[join][body]concat=n=2:v=0:a=1", out)


GUSTS = [(1, 7.5), (11.5, 14.5), (16, 21.5), (23, 28.5), (32, 38.5), (43, 48.5), (52.5, 57.5)]


def storm(raw: Path) -> Path:
    mix = raw / "storm_mix.wav"
    parts = "".join(f"[0]atrim={a}:{b},asetpts=N/SR/TB[g{i}];" for i, (a, b) in enumerate(GUSTS))
    chain, last = "", "g0"
    for i in range(1, len(GUSTS)):
        chain += f"[{last}][g{i}]acrossfade=d=1.5:c1=qsin:c2=qsin[j{i}];"
        last = f"j{i}"
    graph = (f"[0]asplit={len(GUSTS)}" + "".join(f"[s{i}]" for i in range(len(GUSTS))) + ";"
             + parts.replace("[0]atrim", "[s{}]atrim").format(*range(len(GUSTS)))
             + chain + f"[1]atrim=30:62,asetpts=N/SR/TB[bed];[{last}][bed]amix=inputs=2:weights=1 0.6:duration=shortest:normalize=0")
    args = ["ffmpeg", "-v", "error", "-y", "-i", str(raw / "wind_howl.mp3"), "-i", str(raw / "wind_strong.mp3"),
            "-filter_complex", graph, "-ac", "1", "-ar", "44100", str(mix)]
    subprocess.run(args, check=True)
    return mix


def main():
    raw, out = Path(sys.argv[1]), Path(sys.argv[2])
    fetch(raw)
    out.mkdir(parents=True, exist_ok=True)
    ffmpeg([raw / "de_alert.ogg"], f"[0]atrim=1.5:80,asetpts=N/SR/TB,afade=t=in:d=0.5,afade=t=out:st=75.5:d=3,{LOUD}", out / "siren_de_alert.ogg")
    ffmpeg([raw / "de_all_clear.ogg"], f"[0]atrim=1.5:80,asetpts=N/SR/TB,afade=t=in:d=0.5,afade=t=out:st=75.5:d=3,{LOUD}", out / "siren_de_all_clear.ogg")
    ffmpeg([raw / "us_siren.mp3"],
           "[0]asplit[a][b];[a]atrim=0:50,asetpts=N/SR/TB,afade=t=in:d=2.5[s];[b]atrim=198:224,asetpts=N/SR/TB[e];"
           f"[s][e]acrossfade=d=3,{LOUD}", out / "siren_us.ogg")
    ffmpeg([raw / "pneumatic.ogg"], f"[0]atrim=1:61.5,asetpts=N/SR/TB,afade=t=in:d=0.5,afade=t=out:st=58.5:d=2,{LOUD}", out / "siren_pneumatic_alert.ogg")
    loop(raw / "wind_strong.mp3", 6, 16, 3, out / "wind.ogg")
    loop(storm(raw), 0, 24, 3, out / "wind_strong.ogg")
    hail_start = loudest(raw / "hail.mp3", 12)
    loop(raw / "hail.mp3", hail_start, 10, 2, out / "hail.ogg")
    train_start = loudest(raw / "freight.mp3", 8 / 0.78)
    ffmpeg([raw / "freight.mp3", raw / "wind_howl.mp3"],
           "[0]atrim={t0}:{t1},asetpts=N/SR/TB,asetrate=44100*0.78,aresample=44100,lowpass=f=1100,volume=1.6[train];"
           "[1]atrim=20:28,asetpts=N/SR/TB,highpass=f=200[wind];"
           f"[train][wind]amix=inputs=2:weights=1 0.7:duration=shortest,afade=t=in:d=0.8,afade=t=out:st=7.2:d=0.8,{LOUD}"
           .format(t0=train_start, t1=train_start + 8 / 0.78), out / "tornado.ogg")


if __name__ == "__main__":
    main()
