"""Inventario locale, senza invii o estrazione di registrazioni sul disco."""
from laboratorio import delta,load
import sys,zipfile,io,wave,hashlib
from collections import Counter,defaultdict

def inventory(files):
    records={r['id']:r for r in load(files)}
    clips=defaultdict(dict)
    for path in files:
        with zipfile.ZipFile(path) as z:
            for info in z.infolist():
                key=info.filename[:-4]
                if not info.filename.endswith('.wav') or key not in records:continue
                if info.file_size>100_000_000:continue
                data=z.read(info)
                with wave.open(io.BytesIO(data)) as a:
                    n=a.getnframes()
                    if not n or len(a.readframes(n))!=n*a.getsampwidth()*a.getnchannels():continue
                    clips[key][hashlib.sha256(data).digest()]=n/a.getframerate()
    out=defaultdict(Counter)
    for key,r in records.items():
        group='senza_audio' if not clips[key] else 'conflitto' if len(clips[key])!=1 else 'incluso' if r.get('includeAudio') is True else 'escluso' if r.get('includeAudio') is False else 'senza_scelta'
        for cat in [group,'tutti']+(['con_audio'] if group not in ('senza_audio','conflitto') else []):
            c=out[cat]
            c.update(delta(r['result'],r['corrected']))
            if len(clips[key])==1:
                duration=next(iter(clips[key].values()))
                c.update(secondi=duration,fatturabili=max(10,duration))
    return out
if __name__=='__main__':
    for group,c in inventory(sys.argv[1:]).items():
        print(group,dict(c),round(100*c['modifiche']/c['parole_rif'],2) if c['parole_rif'] else None)
