# Selecting, hiding, sharing and picking for another app. The mock bridge and helpers come from ui.py.
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'ui.py')).read().split('async def main')[0])
async def main():
  async with async_playwright() as pw:
    b=await pw.chromium.launch();c=await b.new_context(viewport={'width':360,'height':740},device_scale_factor=1,has_touch=True,is_mobile=True)
    p=await c.new_page();errs=[];p.on('pageerror',lambda e:errs.append(str(e)));ev=p.evaluate
    await p.add_init_script("window.ASK=sessionStorage.ASK||''");await p.add_init_script(MOCK+"S.ok=true;S.root='/x';");await p.route('**/*',route)
    cd=await c.new_cdp_session(p)
    async def boot(ask=''):
        await p.goto(H+'/index.html');await ev("a=>{sessionStorage.ASK=a}",ask);await p.goto(H+'/index.html');await p.wait_for_selector('.t img');await p.wait_for_timeout(300)
    async def hold(i):
        q=await ev("i=>{const r=tiles.get(i).getBoundingClientRect();return[r.x+r.width/3,r.y+r.height*.7]}",i)
        await cd.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':q[0],'y':q[1]}]});await p.wait_for_timeout(550)
        await cd.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]});await p.wait_for_timeout(100)
    async def tap(i,s=''):
        await p.tap(f'.t[data-i="{i}"] {s}'.strip(),position=None if s else {'x':30,'y':90});await p.wait_for_timeout(60)
    N=lambda:ev('sel.size');sent=lambda:ev("L.filter(x=>x[0]==='send').pop()");text=lambda s:p.inner_text(s)
    await boot();ck('no bar at first',await ev("$('selbar').hidden"))
    await hold(4);ck('hold selects',await N()==1 and not await ev('V.open') and '1 selected' in await text('#selcount'))
    await tap(1);await tap(2);await tap(2);ck('tap toggles',await ev('[...sel].join()===[results[4].path,results[1].path].join()'))
    await p.wait_for_timeout(50);await tap(5,'.eye');ck('⤢ views, selection kept',await ev('V.open&&V.i===5')and await N()==2)
    w=await ev("[...document.querySelectorAll('#tools>*')].every(e=>e.getBoundingClientRect().right<=360)&&$('pos').scrollWidth<=$('pos').clientWidth");ck('toolbar fits, at the bottom',w and await ev("$('bot').getBoundingClientRect().bottom===innerHeight&&$('vid').hidden"))
    await p.tap('#viewsel');ck('select in viewer',await N()==3 and await text('#viewsel')=='✓')
    await p.tap('#viewsend');ck('viewer shares only its image',await sent()==['send',[await ev('results[5].path')],True],await sent())
    if os.environ.get('SHOT'):await p.wait_for_timeout(300);await p.screenshot(path=os.environ['SHOT']+'/view.png')
    await p.tap('#close');ck('still selected after closing',await N()==3)
    await hold(7);ck('hold views while selecting',await ev('V.open&&V.i===7')and await N()==3);await ev('onBack()')
    ck('marks match selection',await ev("[...tiles.values()].every(e=>e.classList.contains('on')===sel.has(e.f.path))"))
    if os.environ.get('SHOT'):await p.wait_for_timeout(300);await p.screenshot(path=os.environ['SHOT']+'/select.png')
    await ev("setQuery('cat')");ck('survives a search',await N()==3);await ev("setQuery('')")
    await p.tap('#send');ck('shares all, names hidden by default',len((await sent())[1])==3 and (await sent())[2] is True)
    await p.tap('#menu');await p.select_option('select[aria-label^=Filenames]','');await ev('closeSheet()');await p.tap('#send');ck('names shown when switched off',(await sent())[2] is False)
    ck('setting is remembered',await ev("localStorage.hideNames")=='false')
    gone=await ev('[...sel]');await p.tap('#hide');ck('hide removes them',await ev('g=>results.length===6000&&!results.some(f=>g.includes(f.path))',gone)and await N()==0 and '3 hidden' in await text('#count'),await text('#count'))
    await ev("sort='old';refresh()");await ev("rawText='';load()");await p.wait_for_timeout(500);ck('sorting and rescanning keep them hidden',await ev('results.length')==6000)
    await ev("setQuery('cat')");await ev("setQuery('')");ck('next search brings them back',await ev('results.length')==6003)
    await hold(0);await p.tap('#hide');await p.tap('#menu');await p.tap('text="Show"');ck('or the menu does',await ev('results.length')==6003)
    await hold(0);await p.tap('#hide');await boot();ck('or a restart',await ev('results.length')==6003)
    await hold(0);ck('back clears selection first',await ev('onBack()&&!sel.size')and not await ev('onBack()'))
    await cd.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':200,'y':400}]})
    for k in range(12):await cd.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':200,'y':400-k*15}]});await p.wait_for_timeout(50)
    await cd.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]});ck('slow scroll does not select',await N()==0 and await ev("$('grid').scrollTop")>50)
    # hold, then drag
    async def drag(i,*to,rest=0):
        T=lambda t,*q:cd.send('Input.dispatchTouchEvent',{'type':t,'touchPoints':[{'x':x,'y':y} for x,y in q]})
        at=lambda i:ev("i=>{const r=tiles.get(i).getBoundingClientRect();return[r.x+r.width/2,r.y+r.height/2]}",i)
        x,y=await at(i);await T('touchStart',(x,y));await p.wait_for_timeout(550)
        for j in to:
            u,v=await at(j) if isinstance(j,int) else j
            for k in range(1,6):await T('touchMove',(x+(u-x)*k/5,y+(v-y)*k/5))
            x,y=u,v
        await p.wait_for_timeout(rest+60);await T('touchEnd');await p.wait_for_timeout(150)
    S=lambda:ev("results.map((f,i)=>sel.has(f.path)?i:-1).filter(i=>i>=0)")
    await ev("clearSel();$('grid').scrollTop=0;sort='new';refresh()");await p.wait_for_timeout(200)
    await drag(1,8);ck('hold and drag selects from the start',await S()==list(range(1,9)) and not await ev('V.open'),await S())
    await drag(10,13);ck('drag adds while selecting',await S()==[*range(1,9),*range(10,14)] and not await ev('V.open'),await S())
    await drag(4,7);ck('drag from a selected one unselects',await S()==[1,2,3,8,10,11,12,13],await S())
    await drag(4,8,5);ck('dragging back undoes',await S()==[1,2,3,4,5,8,10,11,12,13],await S())
    await drag(8,5,2);ck('unselects upwards',await S()==[1,10,11,12,13],await S())
    ck('grid did not scroll',await ev("$('grid').scrollTop")==0);await hold(6);ck('hold without dragging still views',await ev('V.open&&V.i===6'));await ev('closeView();clearSel()')
    await drag(4,(180,590),rest=900);q=await S();ck('scrolls at the edge and keeps selecting',await ev("$('grid').scrollTop")>200 and len(q)>30 and q==list(range(4,4+len(q))),(await ev("$('grid').scrollTop"),len(q)))
    ck('drag ends with the finger',await ev('drag===null&&!document.querySelector(".armed")'));await ev('clearSel()')
    # another app asks
    await boot('one\nimage/*');ck('one: only images',await ev('results.every(f=>!f.video)&&results.length===6002')and await ev("$('send').hidden&&$('hide').hidden"))
    await tap(4,'.eye');ck('one: can look first',await ev('V.open')and not await sent()and await ev("$('viewsend').hidden"));await p.tap('#viewsel');ck('one: use from viewer',(await sent())[1]==[await ev('results[4].path')])
    await ev('closeView();L.length=0');await tap(2);ck('one: tap picks',(await sent())[1]==[await ev('results[2].path')])
    await boot('multi\nimage/jpeg\nvideo/*');ck('multi: accepted types',await ev("results.length===search(ix,'system:ext=jpg OR system:video').files.length"))
    ck('multi: Done waits for a choice',await ev("$('send').disabled&&$('send').textContent==='Done'"))
    await tap(0);await tap(4);await p.tap('#send');ck('multi: sends in order',(await sent())[1]==await ev('[results[0].path,results[4].path]'))
    ck('no page errors',not errs,errs[:3]);print('FAILED' if bad else 'ALL OK',bad);await b.close()
asyncio.run(main())
