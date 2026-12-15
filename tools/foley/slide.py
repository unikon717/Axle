"""Original Axle slide foley. No recordings, external samples or input files."""
from pathlib import Path
import subprocess
import numpy as np

out = Path(__file__).resolve().parents[2]/"src/main/resources/assets/axle/sounds"
out.mkdir(parents=True, exist_ok=True)
rate = 48000

def smooth(x):
    a = np.clip(x,0,1)
    return a*a*(3-2*a)

def render(take, loop):
    rng = np.random.default_rng(81539+take+100*loop)
    duration = 3.7 if loop else .92
    t = np.arange(round(rate*duration))/rate
    f = np.fft.rfftfreq(len(t),1/rate)

    # FFT synthesis and circular amplitude control keep the loop continuous.
    def band(lo,hi):
        curve = ((1+(lo/np.maximum(f,1))**8)*(1+(f/hi)**10))**-.5
        x = np.fft.irfft(np.fft.rfft(rng.normal(size=len(t)))*curve)
        return x/x.std()

    def flutter(hz,low,high):
        a = rng.uniform(low,high,round(duration*hz))
        return np.interp(t,np.arange(len(a))*duration/len(a),a,period=duration)

    def rub(at,attack,decay):
        return smooth((t-at)/attack)*np.exp(-np.maximum(t-at-attack,0)/decay)

    body = band(85,265)*.49 + band(220,540)*.46
    rasp = band(490,1500)*.55 + band(1350,3200)*.32
    hiss = band(3100,6400)
    dust = np.zeros_like(t)
    for at in rng.uniform(.014,duration-.055,round(95*duration)):
        dust += rng.uniform(.12,.82)*rub(at,.0016,rng.uniform(.002,.009))
    grains = band(760,4200)*dust*smooth((duration-t)/.04)
    pressure = flutter(9,.72,1.14)*flutter(33,.65,1.24)
    drag = body*pressure + rasp*flutter(80,.3,.98) + .129*hiss + .41*grains
    if loop:
        y = drag*flutter(3,.54,1.13)
        rms = .020
        name = "slide_glide"
    else:
        # Settle, scrape under load, then transfer to the quieter glide.
        weight = (.92*band(70,158)+.56*band(155,360))*rub(.009,.018,.047)
        scuff = rub(.019,.043,.105)+.38*rub(.126,.028,.049)+.32*rub(.248,.045,.071)
        cuff = (rasp*.43+.12*hiss+grains*.43)*rub(.053,.022,.091)
        y = .91*weight + drag*(scuff+.19*rub(.071,.08,.35)) + cuff
        y += .25*body*rub(.189,.013,.039)
        y *= smooth(t/.006)*smooth((duration-t)/.51)
        rms = .064
        name = "slide_friction"
    ref = y if loop else y[:round(.38*rate)]
    y = .82*np.tanh(y*rms/ref.std())
    subprocess.run(['ffmpeg','-y','-v','error','-f','f32le','-ar',str(rate),'-ac','1',
                    '-i','-','-c:a','libvorbis','-q:a','6',str(out/f'{name}_{take}.ogg')],
                    input=y.astype('<f4').tobytes(),check=True)

for take in (1,2):
    render(take,False)
    render(take,True)
