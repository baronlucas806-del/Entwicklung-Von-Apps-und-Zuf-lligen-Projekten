"""Compose 'Abendgold', a seamless, 32-bar original piano and guitar loop."""
import numpy as np
from scipy.signal import fftconvolve, butter, sosfilt
import subprocess

rng = np.random.default_rng(42)
rate, beat = 32000, 60 / 76
N = round(32 * 4 * beat * rate)
bus = np.zeros((2, N))
# Open voicings, bass, third, fifth, seventh and ninth
changes = [
    [38,50,54,57,61,64], [33,52,57,59,61,64],
    [35,50,54,57,59,62], [31,50,55,59,62,69],
    [40,52,55,59,62,66], [38,50,54,57,62,64],
    [31,50,55,59,62,66], [33,52,57,59,62,64],
    [35,50,54,57,62,66], [30,49,54,57,61,64],
    [31,50,55,59,62,66], [38,50,54,57,61,64],
    [40,52,55,59,62,66], [35,50,54,57,59,62],
    [31,50,55,59,62,69], [33,52,57,59,61,64]]
themes = [
    [69,73,74,0,0,76,73,0], [71,0,69,0,64,0,0,0],
    [66,0,69,71,0,74,0,0], [71,0,0,0,0,69,66,0],
    [67,71,0,74,0,0,76,0], [78,0,76,0,74,0,0,0],
    [0,0,71,69,0,66,0,0], [64,0,0,0,0,0,0,0]]
def note(midi, start, gain, kind, pan):
    t = np.arange(int(rate * [5,3,7][kind])) / rate
    f = 440 * 2 ** ((midi-69)/12) * rng.uniform(.9996,1.0004)
    signal = np.zeros_like(t)
    for k, amp in enumerate([[1,.34,.15,.062,.025,.02],[1,.54,.19,.26,.06,.02,.025],[1,.24,.055]][kind],1):
        angle = 2*np.pi*f*k*(1+.000055*k*k)*t
        signal += amp*(np.sin(angle)+.48*np.sin(angle*1.0014)) * np.exp(-t*(.68+.46*k)*[1.04,1.95,.25][kind])
    signal *= gain*rng.uniform(.86,1.1)*(1-np.exp(-t/[.013,.003,.55][kind])) * np.clip((t[-1]-t)/[.5,.4,3][kind],0,1)
    i = round((start * beat + rng.uniform(-.015,.015))*rate) % N
    for ch, level in enumerate([1-pan,1+pan]):
        left = min(N-i,len(t))
        bus[ch,i:i+left] += level*signal[:left]
        bus[ch,:len(t)-left] += level*signal[left:]
for bar in range(32):
    chord = changes[bar%16]
    when = bar*4
    note(chord[0],when,.33,0,0)
    for i in [1,2,3]:
        note(chord[i],when,.055,2,(i-2)*.5)
    for j,k in enumerate([[1,2,4,3,5,0,3,2],[1,3,2,4,0,3,5,0],[1,0,3,4,2,5,0,3]][bar%3]):
        if k: note(chord[k],when+j*.5, .15 if j%2==0 else .094,1,-.28)
    for j,m in enumerate(themes[(bar+(bar//16)*4)%8]):
        if m and bar%16 not in (7,15):
            note(m,when+j*.5,.21 if j%2 else .25,0,.24)
    if bar%4==3:
        for i,k in enumerate([2,4,5]):
            note(chord[k],when+1.5+i*.078,.141,0,.1)
for ch in range(2):
    t = np.arange(rate*4)/rate
    impulse = rng.normal(size=t.size)*np.exp(-2.0*t)*(1-np.exp(-20*t))
    impulse /= np.linalg.norm(impulse)
    wet = fftconvolve(bus[ch],impulse)
    wet[:len(t)-1] += wet[N:]
    bus[ch] += .32*wet[:N]
    # Quiet, slowly swelling wind in the trees
    wind = sosfilt(butter(2,[120,1350],fs=rate,btype='band',output='sos'),rng.normal(size=N))
    bus[ch] += .014*wind*(1+np.sin(np.arange(N)*np.pi*14/N))
bus = np.tanh(bus*.58)*.85
subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(rate),'-ac','2','-i','-',
                '-c:a','libvorbis','-q:a','2','assets/abendgold.ogg'],input=bus.T.astype('<f4').tobytes(),check=True)
