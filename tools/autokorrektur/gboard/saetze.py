# erzeugt dieselben Fingertipps für beide Tastaturen: saetze.py held.txt anzahl streuung schlampig -> zeilen.txt soll.json
import random,re,sys,json
held,n,st,sch,out=sys.argv[1],int(sys.argv[2]),float(sys.argv[3]),float(sys.argv[4]),sys.argv[5]
z=random.Random(int(sys.argv[6]) if len(sys.argv)>6 else 4711); L=[l.strip() for l in open(held,encoding='utf-8')][int(sys.argv[7]) if len(sys.argv)>7 else 9000:]
ok=re.compile(r"^[A-ZÄÖÜ][A-Za-zÄÖÜäöüß]*(,? [A-Za-zÄÖÜäöüß]+)*[.!?]?$"); name=re.compile(r'\b(Toms?|Maria|Mary|Johannes)\b')
S=[]; 
for l in L:
    if ok.match(l) and not name.search(l) and 4<=len(l.split())<=12: S.append(re.sub(r'[.!?]$','',l))
S=S[:n]; zeilen=[];soll=[]
g=lambda s:max(-1.4,min(1.4,z.gauss(0,s)))
for s in S:
    taps=[];woerter=[]
    for i,w in enumerate(s.split(' ')):
        komma=w.endswith(',');w=w.rstrip(','); q=[];k=list(w.lower());j=0;art=''
        while j<len(k):
            r=z.random()
            if r<sch and j+1<len(k) and k[j]!=k[j+1]: q+=[k[j+1],k[j]];j+=2;art+='D';continue
            if r<2*sch and len(k)>2: j+=1;art+='F';continue
            q.append(k[j])
            if 2*sch<=r<2.5*sch: q.append(k[j]);art+='2'
            j+=1
        fern=0
        for c in q:
            for e in (['s','s'] if c=='ß' else [c]):
                dx,dy=g(st),g(st*.72)+.03; fern+=abs(dx)>.5 or abs(dy)>.5; taps.append(f'{e}:{dx:.3f}:{dy:.3f}')
        woerter.append([w,art,int(fern),komma])
        if komma: taps.append(f'komma:{g(.15):.3f}:{g(.15):.3f}')
        if i+1<len(s.split(' ')): taps.append(f'leer:{g(.6):.3f}:{g(st*.72):.3f}')
    taps+=['leer:0:0','enter:0:0']; zeilen.append(' '.join(taps));soll.append(woerter)
open(out+'.txt','w').write('\n'.join(zeilen)+'\n');json.dump(soll,open(out+'.json','w'),ensure_ascii=False)
w=[x for s in soll for x in s];print(len(soll),'Sätze',len(w),'Wörter',sum(1 for x in w if x[1] or x[2]),'mit Vertipper',sum(len(l.split()) for l in zeilen),'Tipps')
