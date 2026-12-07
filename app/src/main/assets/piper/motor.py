#!/usr/bin/env python3
"""Sahra için yerel Türkçe kadın sesli TTS sunucusu (Piper). Ubuntu (proot) içinde çalışır.

python motor.py            -> http://127.0.0.1:8765 (Sahra buraya bağlanır)
python motor.py --indir    -> iki sesi önceden indirir
"""
import io
import json
import sys
import urllib.request
import wave
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from urllib.parse import parse_qs, quote

from piper import PiperVoice, SynthesisConfig

PORT = 8765
# Topluluk modelleri (resmî Piper sesleri değil)
SESLER = {
    "antalia": "ozgurguler/piper-tr-antalia-medium",  # CC BY 4.0, kaynak belirtin
    "ilkiz": "ilkeraktuna/piper-tts-tr-ilkiz-medium",  # MIT
}
YUKLU = {}


def indir(url, hedef):
    if hedef.exists():
        return
    print("İndiriliyor:", url, flush=True)
    gecici = hedef.with_name(hedef.name + ".part")
    urllib.request.urlretrieve(url, gecici)
    gecici.replace(hedef)


def model_hazirla(ad):
    if ad in YUKLU:
        return YUKLU[ad]
    klasor = Path.home() / "sesler" / ad
    model, ayar = klasor / "model.onnx", klasor / "model.onnx.json"
    if not (model.exists() and ayar.exists()):
        depo = SESLER[ad]
        with urllib.request.urlopen(f"https://huggingface.co/api/models/{depo}") as r:
            dosyalar = sorted(d["rfilename"] for d in json.load(r)["siblings"])
        onnx = next((d for d in dosyalar if d.endswith(".onnx")), None)
        adaylar = [f"{onnx}.json"] + [d for d in dosyalar if d.endswith("config.json")]
        cfg = next((d for d in adaylar if d in dosyalar), None)
        if not onnx or not cfg:
            raise RuntimeError(f"Model dosyaları bulunamadı: {dosyalar}")
        klasor.mkdir(parents=True, exist_ok=True)
        taban = f"https://huggingface.co/{depo}/resolve/main/"
        indir(taban + quote(onnx), model)
        indir(taban + quote(cfg), ayar)
    YUKLU[ad] = PiperVoice.load(model, config_path=ayar)
    return YUKLU[ad]


def seslendir(ses, metin, hiz=1.0):
    tampon = io.BytesIO()
    with wave.open(tampon, "wb") as wav:
        ses.synthesize_wav(metin, wav, syn_config=SynthesisConfig(length_scale=1 / hiz))
    return tampon.getvalue()


class Istek(BaseHTTPRequestHandler):
    def yanit(self, tur, veri):
        self.send_response(200)
        self.send_header("Content-Type", tur)
        self.send_header("Content-Length", str(len(veri)))
        self.end_headers()
        self.wfile.write(veri)

    def log_message(self, *a):
        pass

    def do_GET(self):
        self.yanit("text/plain", b"ok")

    def do_POST(self):
        if self.path != "/tts":
            return self.send_error(404)
        try:
            boy = int(self.headers.get("Content-Length", 0))
            if not 0 < boy <= 100_000:
                return self.send_error(413)
            veri = parse_qs(self.rfile.read(boy).decode())
            metin = veri["metin"][0].strip()
            ad = veri.get("ses", ["antalia"])[0]
            if ad not in SESLER or not metin:
                return self.send_error(400)
            hiz = min(max(float(veri.get("hiz", ["1"])[0]), 0.5), 2.0)
            self.yanit("audio/wav", seslendir(model_hazirla(ad), metin, hiz))
        except Exception as hata:
            print("Hata:", hata, flush=True)
            self.send_error(500)


if __name__ == "__main__":
    if "--indir" in sys.argv:
        for ad in SESLER:
            model_hazirla(ad)
        print("Sesler hazır", flush=True)
    else:
        print(f"Hazır: 127.0.0.1:{PORT}", flush=True)
        HTTPServer(("127.0.0.1", PORT), Istek).serve_forever()
