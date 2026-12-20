"""Confronto locale su ZIP. Non trasmette dati, non stampa testo o identificativi."""
import json,re,zipfile,sys,unicodedata,random
from collections import Counter,defaultdict
from statistics import median
from datetime import datetime
from zoneinfo import ZoneInfo
MODES=('offline','ibrida','online')
def tokens(s):
    return re.findall(r"\w+(?:'\w+)*|[^\w\s]|\n",unicodedata.normalize("NFC",s.replace('’',"'").replace('\r\n','\n')))
def kind(x):
    return 'righe' if x=='\n' else 'parole' if x[0].isalnum() or x[0]=='_' else 'segni'
def delta(s,t):
    a,b=tokens(s),tokens(t)
    c=Counter(testi=1,parole_rif=sum(kind(x)=='parole' for x in b),pronti=int(a==b))
    if a==b:return c
    # Alignment with distinct costs for lexical and formatting operations.
    if len(a)*len(b)>4_000_000:raise ValueError("Brano troppo lungo per il confronto")
    w={'parole':4,'segni':1,'righe':1}
    prev=[0]
    for y in b:prev.append(prev[-1]+w[kind(y)])
    paths=[]
    for x in a:
        row=[prev[0]+w[kind(x)]]
        p=bytearray([1])
        for j,y in enumerate(b,1):
            sub=0 if x==y else 1 if x.casefold()==y.casefold() else w[kind(x)] if kind(x)==kind(y) else 99
            costs=(prev[j-1]+sub,prev[j]+w[kind(x)],row[-1]+w[kind(y)])
            v=min(costs);row.append(v);p.append(costs.index(v))
        paths.append(p);prev=row
    i,j=len(a),len(b)
    while i or j:
        op=paths[i-1][j] if i else 2
        x=a[i-1] if op!=2 else '';y=b[j-1] if op!=1 else ''
        i-=bool(x);j-=bool(y)
        if x==y:continue
        k='maiuscole' if x.casefold()==y.casefold() else kind(x or y)
        c[k]+=1;c['modifiche']+=1
        if k=='parole':c[('sostituite','tolte','aggiunte')[op]]+=1
        if '?' in (x,y):c['domande']+=1
        if ',' in (x,y):c['virgole']+=1
    return c
def load(files):
    records={}
    for file in files:
        with zipfile.ZipFile(file) as z:
            for f in z.infolist():
                if not f.filename.endswith('.json') or f.file_size>5000000:continue
                r=json.loads(z.read(f))
                if isinstance(r,dict) and r.get('id') and r.get('corrected','').strip() and 'result' in r:
                    records[r['id']]=r
    return records.values()
def mode(r):
    p=r.get('profile','')
    return next((m for m,t in zip(MODES,('Voce locale · Polish locale','Voce locale · Polish cloud','Voce cloud · Polish cloud')) if p.startswith(t)),'altro')
def report(rows):
    groups=defaultdict(Counter);pairs=[];days=set();votes=[]
    for r in rows:
        t=r['corrected'];d=delta(r['result'],t)
        if not d['parole_rif']:continue
        score=r.get('rating')
        if type(score)==int and score in range(1,6):d.update(voti=1,somma=score)
        groups[mode(r)].update(d)
        variants=r.get('labResults',{})
        v=r.get('labRatings',{})
        if isinstance(v,dict) and all(type(v.get(m))==int and 0<=v[m]<=10 for m in MODES):votes.append(v)
        if all(isinstance(variants.get(m),str) and variants[m].strip() for m in MODES):
            pairs.append({m:delta(variants[m],t) for m in MODES})
            days.add(datetime.fromtimestamp(r['timeMs']/1000,ZoneInfo('Europe/Rome')).date())
    def rates(c):
        return dict(c,per100=round(100*c['modifiche']/c['parole_rif'],2),gradimento=round(c['somma']/c['voti'],2) if c['voti'] else None)
    out={'descrittivo':{m:rates(c) for m,c in groups.items()},'terne':len(pairs),'giorni':len(days)}
    out['voti_stessi_brani_0_10']={'testi':len(votes),'medie':{m:round(sum(v[m] for v in votes)/len(votes),2) for m in MODES} if votes else {}}
    if not pairs:return out
    out['stessi_brani']={m:rates(sum((p[m] for p in pairs),Counter())) for m in MODES}
    rng=random.Random(137)
    for a,b in [('online','ibrida'),('online','offline'),('ibrida','offline')]:
        v=[(p[b]['modifiche']-p[a]['modifiche'],p[b]['parole_rif']) for p in pairs]
        def gain(sample):return 100*sum(x for x,n in sample)/sum(n for x,n in sample)
        vals=sorted(gain(rng.choices(v,k=len(v))) for _ in range(3000))
        out[a+' rispetto a '+b]={'risparmio_per100':round(gain(v),2),'IC95_bootstrap':[round(vals[i],2) for i in [75,2924]],'vince':sum(x>0 for x,n in v),'pari':sum(x==0 for x,n in v),'perde':sum(x<0 for x,n in v)}
    return out
if __name__=='__main__':print(json.dumps(report(load(sys.argv[1:])),indent=2))
