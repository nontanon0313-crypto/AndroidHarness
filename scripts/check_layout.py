# 役割：進捗ページ（harness-results の index.html）で、狭い画面・大きい文字のときに右端で切れて見えない文字が無いかを確かめる。
# 12/28 利用者「表示が右端で切れてるよ」。使い方：harness-results の作業ツリーで python3 -m http.server 8765 を動かし、
# python3 scripts/check_layout.py progress eval device（google-chrome と playwright が要る）。切れた文字があれば終了コード 1。
import asyncio,sys
from playwright.async_api import async_playwright
SCALE='''()=>{for(const e of document.querySelectorAll('body *'))e.dataset.fs=parseFloat(getComputedStyle(e).fontSize);for(const e of document.querySelectorAll('body *'))e.style.fontSize=(parseFloat(e.dataset.fs)*1.2)+'px'}'''
# 右端で切れている（はみ出して見えない）文字を探す：表示中の文字の右端が、はみ出しを隠す親の右端より右、または画面の右端より右
JS='''()=>{const W=document.documentElement.clientWidth,out=[];const w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);let n;
while(n=w.nextNode()){if(!n.textContent.trim())continue;const el=n.parentElement;if(!el||!el.offsetParent)continue;const r=document.createRange();r.selectNodeContents(n);
for(const b of r.getClientRects()){if(b.width<2)continue;let p=el,clipR=W,scrollable=false;while(p&&p!==document.body){const s=getComputedStyle(p);if(/(auto|scroll)/.test(s.overflowX)){scrollable=true;break}if(/hidden|clip/.test(s.overflowX))clipR=Math.min(clipR,p.getBoundingClientRect().right);p=p.parentElement}
if(!scrollable&&b.right>clipR+1){out.push(n.textContent.trim().slice(0,20)+' 右端 '+Math.round(b.right)+'>'+Math.round(clipR)+' @'+Math.round(b.top+scrollY));break}}if(out.length>30)break}return out}'''
BAD=[]
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    for vw in [360,390]:
      for sc in [1,1.2]:
        pg=await b.new_page(viewport={'width':vw,'height':800})
        pg.on('pageerror',lambda e:(print('  ページの誤り',e),BAD.append(str(e))) if 'BAD' in globals() else print('  ページの誤り',e))
        for tab in sys.argv[1:]:
          await pg.goto(f'http://localhost:8765/index.html#{tab}'); await pg.wait_for_timeout(3500)
          if sc>1: await pg.evaluate(SCALE); await pg.wait_for_timeout(300)
          res=await pg.evaluate(JS); print(vw,sc,tab,len(res)); [print('  ',x) for x in res[:12]]
          BAD.extend(res)
        await pg.close()
    await b.close()
asyncio.run(main())
sys.exit(1 if BAD else 0)
