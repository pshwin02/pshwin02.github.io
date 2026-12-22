"""빌드할 때 호출어 엔진을 점검해요.
앱이 받는 것과 같은 한국어 음성 파일로, 기계가 읽은 소리를 받아 적게 해서
음성 파일 주소가 살아 있는지, 폴더 모양이 앱이 기대하는 대로인지, 호출어가 어떻게 들리는지 적어 둬요.
기계 목소리라 사람 목소리와는 달라요. 참고용이에요.
"""
import json
import os
import subprocess
import sys
import wave

from vosk import KaldiRecognizer, Model

root = sys.argv[1]
kids = [root] + [os.path.join(root, k) for k in sorted(os.listdir(root))]
path = next((k for k in kids if os.path.isdir(os.path.join(k, "am"))), None)
print("am 폴더가 있는 곳:", path)
if not path:
    sys.exit("앱이 음성 파일을 못 찾는 모양이에요")
model = Model(path)
phrases = ["헤이 승호", "헤이 승호", "승호야", "헤이 자전거", "자전거 모드", "오늘 날씨가 좋아서 한강에 나왔습니다"]
for i, ph in enumerate(phrases):
    subprocess.run(["espeak-ng", "-v", "ko", "-s", str(130 + 15 * (i % 2)), "-w", "a.wav", ph], check=True)
    w = wave.open("a.wav")
    r = KaldiRecognizer(model, w.getframerate())
    out, partial = [], set()
    while True:
        d = w.readframes(1600)
        if not d:
            break
        if r.AcceptWaveform(d):
            out.append(json.loads(r.Result())["text"])
        else:
            partial.add(json.loads(r.PartialResult())["partial"])
    out.append(json.loads(r.FinalResult())["text"])
    print(f"말: {ph} => 들림: {' | '.join(x for x in out if x)} (중간: {sorted(p for p in partial if p)})")
