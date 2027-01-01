"""予定表の引き直し（01/01 16:17 利用者「スケジュールをもう一度引き直せって言ってるのだけど、理解できない？」）。
終わっていない項目を優先の順（急ぎ→先に効率→論理的な問題解決→連想→段階 2〜7→見える化→その他）に並べ、
直近 3 日の実績（1 日の完了数・種類ごとの所要の中央値）から同時の本数を決めて、全部の見積もり開始・完了と「当初の見積もり完了」を組み直す。
段階（stages.json）の目安も、その段階の項目の終わり＋見届けの期間で組み直す。優先の順が変わった回・当初より遅れた項目が出た回に動かす。"""
import sys,re,json,datetime as dt,statistics as st,collections,heapq
sys.path.insert(0,'scripts')
import build_effort
P=build_effort.parse_time
JST=dt.timezone(dt.timedelta(hours=9))
NOW=dt.datetime.now(JST).replace(second=0,microsecond=0)
T=NOW.strftime('%m/%d %H:%M')
path='docs/autonomy/ROADMAP.md'
L=open(path,encoding='utf-8').read().split('\n')
def fmt(t): return t.strftime('%m/%d %H:%M')
rows=[]; phase=''
for i,l in enumerate(L):
    c=l.split('|')
    if len(c)>3 and c[1].strip()=='フェーズ': phase=c[2].strip()
    if len(c)>9 and c[1].strip() in ('項目','子'):
        rows.append(dict(i=i,kind=c[1].strip(),name=c[2].strip(),state=c[3].strip(),aS=c[4].strip(),aE=c[5].strip(),eS=c[6].strip(),eE=c[7].strip(),bE=c[8].strip(),phase=phase))
# parent links
par=None
for r in rows:
    if r['kind']=='項目': par=r; r['kids']=[]
    elif par is not None and par['phase']==r['phase']: par['kids'].append(r); r['parent']=par
def is_open(r): return r['state'] not in ('完了','保留') and not r['state'].startswith('打ち切り')
# durations by phase group from done items (actual)
def grp(r):
    p=r['phase']
    if '[急ぎ]' in r['name']: return 0
    if p.startswith('先に効率'): return 1
    if p.startswith('論理的な問題解決'): return 2
    if p.startswith('8 ') or r['name'].startswith('記憶を同じ失敗の防止'): return 3
    m=re.match(r'段階(\d)',p)
    if m: return 10+int(m.group(1))
    if p.startswith('見える化'): return 20
    return 30
dur=collections.defaultdict(list)
for r in rows:
    if r['state']=='完了' and P(r['aS']) and P(r['aE']):
        h=(P(r['aE'])-P(r['aS'])).total_seconds()/3600
        if 0<h<24*7: dur[grp(r)].append(h)
allh=[h for v in dur.values() for h in v]
med_all=st.median(allh)
def est(r):
    v=dur.get(grp(r))
    h=st.median(v) if v and len(v)>=3 else med_all
    if r['state'] in ('実行中','着手') or r['aS']: h=max(2.0,h/2)
    return dt.timedelta(hours=h)
# leaves to schedule
leaves=[r for r in rows if is_open(r) and not (r['kind']=='項目' and any(is_open(k) for k in r.get('kids',[])))]
# throughput-derived lanes
done_recent=[r for r in rows if r['state']=='完了' and P(r['aE']) and P(r['aE'])>NOW-dt.timedelta(days=3)]
rate=len(done_recent)/3.0
lanes=max(4,round(rate*med_all/24))
def key(r):
    running=0 if (r['state'] in ('実行中','着手') or r['aS']) else 1
    return (grp(r), running, P(r['eS']) or NOW, rows.index(r))
leaves.sort(key=key)
free=[NOW]*lanes; heapq.heapify(free)
sched={}
for r in leaves:
    s=heapq.heappop(free)
    if r['aS'] and P(r['aS']) and P(r['aS'])<s: start=P(r['aS'])
    else: start=s
    e=s+est(r)
    sched[r['i']]=(start,e); heapq.heappush(free,e)
# parents
for r in rows:
    if r['kind']=='項目' and is_open(r) and r['i'] not in sched:
        ks=[sched[k['i']] for k in r.get('kids',[]) if k['i'] in sched]
        if ks:
            st_=P(r['aS']) or min(a for a,b in ks)
            sched[r['i']]=(st_,max(b for a,b in ks))
# write
for r in rows:
    if r['i'] not in sched: continue
    s,e=sched[r['i']]
    c=L[r['i']].split('|')
    old_b=c[8].strip()
    c[6]=f' {fmt(s)} '; c[7]=f' {fmt(e)} '; c[8]=f' {fmt(e)} '
    c[9]=c[9].rstrip()+f' {T} 引き直し：理由＝優先の順（急ぎ→先に効率→論理的な問題解決→連想→段階 2〜7→見える化→その他）に並べ直し、実績の速さで全体を組み直した（旧 当初の見積もり完了 {old_b or "なし"}）。根拠＝直近 3 日の完了 {len(done_recent)} 件（1 日 {rate:.1f} 件）・所要の中央値 {med_all:.0f} 時間（種類ごとの中央値を使い、着手済みは残り半分）・同時 {lanes} 本。 '
    L[r['i']]='|'.join(c)
open(path,'w',encoding='utf-8').write('\n'.join(L))
# stages
sp='app/src/main/assets/product/stages.json'
S=json.load(open(sp,encoding='utf-8'))
ends=collections.defaultdict(list); starts=collections.defaultdict(list)
for r in rows:
    m=re.match(r'段階(\d)',r['phase'])
    if m and r['i'] in sched: ends[int(m.group(1))].append(sched[r['i']][1]); starts[int(m.group(1))].append(sched[r['i']][0])
def md(s): 
    return dt.datetime(2026 if int(s[:2])>=10 else 2027,int(s[:2]),int(s[3:5]),tzinfo=JST) if s else None
prev_end=NOW
for idx,stg in enumerate(S['stages'],start=1):
    if stg['status']=='完了': continue
    e=max(ends[idx]) if ends.get(idx) else prev_end
    wl=(md(stg['waitTo'])-md(stg['waitFrom'])) if stg.get('waitFrom') and stg.get('waitTo') else dt.timedelta(0)
    # 01/01 16:40 段階の開始（start）も項目の最初の見積もり開始に合わせる（start を置き去りにして waitFrom より後になり、違和感 work_gap が出ていた）。
    if starts.get(idx) and stg['status']!='進行中': stg['start']=min(starts[idx]).strftime('%m/%d')
    stg['waitFrom']=e.strftime('%m/%d'); stg['target']=(e+wl).strftime('%m/%d'); stg['waitTo']=stg['target']
    stg['why']=(stg.get('why','')+f' {T} 引き直し：この段階の項目の終わり {e:%m/%d %H:%M}＋見届けの期間 {wl.days} 日。').strip()
    prev_end=e
# 01/01 21:00：先に効率（pre）の行も、先に効率・論理的な問題解決の項目の終わりで組み直す（前は 01/01 のまま残った）。
pre_end=[sched[r['i']][1] for r in rows if r['i'] in sched and grp(r) in (1,2)]
for x in S.get('pre',[]):
    if pre_end:
        x['target']=max(pre_end).strftime('%m/%d')
        x['why']=(x.get('why','').split(' 引き直し')[0]+f' {T} 引き直し：先に効率と論理的な問題解決の項目の終わり {max(pre_end):%m/%d %H:%M}。').strip()
json.dump(S,open(sp,'w',encoding='utf-8'),ensure_ascii=False,indent=1)
print('lanes',lanes,'rate',round(rate,1),'med',round(med_all,1),'leaves',len(leaves))
last=max(b for a,b in sched.values()); print('全部の終わり',fmt(last))
for idx,stg in enumerate(S['stages'],start=1): print(idx,stg['name'][:12],stg['status'],stg.get('target'))
