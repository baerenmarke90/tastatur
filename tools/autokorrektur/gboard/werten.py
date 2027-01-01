# werten.py soll.json ist.txt [zeig] : ist.txt hat eine Zeile je Satz
import json,sys,re,difflib
soll=json.load(open(sys.argv[1]));ist=open(sys.argv[2],encoding='utf-8').read().split('\n');zeig=len(sys.argv)>3
n=vert=gut=rest=kaputt=ganz=gross=0;F=[];KP=[]
T=lambda s:re.findall(r"[^\s,.!?]+",s)
ALT=json.load(open('alt_neu.json')) if __import__('os').path.exists('alt_neu.json') else {}
NEU=lambda w:ALT.get(w,w)  # alte Rechtschreibung in den Sätzen: daß ist als dass richtig
def ausr(a,b):  # Wörter einander zuordnen, auch getrennte und zusammengezogene
    A=[x.lower() for x in a];B=[x.lower() for x in b];m=len(A);k=len(B)
    d=[[0]*(k+1) for _ in range(m+1)];w={}
    c=lambda x,y:0 if x==y else 1-.5*difflib.SequenceMatcher(None,x,y).ratio()
    for i in range(m+1):
        for j in range(k+1):
            if i==j==0: continue
            o=[]
            if i and j:o.append((d[i-1][j-1]+c(A[i-1],B[j-1]),'m'))
            if i:o.append((d[i-1][j]+1,'f'))
            if j:o.append((d[i][j-1]+1,'z'))
            d[i][j],w[i,j]=min(o)
    r=[None]*m;i,j=m,k
    while i or j:
        q=w[i,j]
        if q=='m': r[i-1]=b[j-1];i-=1;j-=1
        elif q=='f': i-=1
        else: j-=1
    return r
for i,s in enumerate(soll):
    if i>=len(ist) or not ist[i].strip(): continue
    r=ausr([w[0] for w in s],T(ist[i])); alles=True
    for (w,art,fern,_),x in zip(s,r):
        n+=1;ok=x is not None and (x.lower()==w.lower() or x.lower()==NEU(w.lower()));v=bool(art or fern);alles&=ok
        if v: vert+=1;gut+=ok
        elif not ok: kaputt+=1
        if ok and x!=w and w!=s[0][0]: gross+=1
        if not ok: (F if v else KP).append(f'{w} → {x}   [{" ".join(q[0] for q in s)}]')
    ganz+=alles
m=sum(1 for i in range(len(soll)) if i<len(ist) and ist[i].strip())
print(f'{m} Sätze, {n} Wörter, {vert} vertippt: richtig {100*gut/max(1,vert):.1f} % | ohne Vertipper, aber falsch {kaputt} ({100*kaputt/max(1,n-vert):.2f} %) | groß/klein falsch {100*gross/max(1,n):.1f} % | am Ende falsch {100*(vert-gut+kaputt)/max(1,n):.2f} % | ganze Sätze richtig {100*ganz/max(1,m):.0f} %')
if zeig: print('--- Vertipper nicht richtig');print('\n'.join(F[:int(sys.argv[3])]));print('--- ohne Vertipper falsch');print('\n'.join(KP[:int(sys.argv[3])]))
