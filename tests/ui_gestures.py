import asyncio,os,json,urllib.parse,mimetypes
from playwright.async_api import async_playwright
H='https://dehydrus.invalid';R='export';IDX=open('index.json').read()
MOCK='''window.L=[];window.S={ok:false,root:''};window.Native={buzz:()=>L.push('buzz'),pick:()=>window.ASK||'',send:(p,h)=>L.push(['send',JSON.parse(p),h]),allowed:()=>S.ok,root:()=>S.root,immersive:x=>L.push('imm'+x),requestAccess(){S.ok=true;setTimeout(()=>onNative('resume',''))},
dirs:p=>p===''?'/storage/emulated/0\\n/storage/AB-12':p==='/storage/emulated/0'?p+'/DCIM\\n'+p+'/hydrus':'',setRoot(p){S.root=p},thumbInfo(){setTimeout(()=>onNative('thumbinfo','5 thumbnails saved'),50)},saveThumb(p,d){L.push(['save',p,d])},scan(){setTimeout(()=>onNative('progress','250'),20);setTimeout(()=>onNative('scanned',''),60)}};'''
async def route(r):
    u=urllib.parse.urlparse(r.request.url);p=urllib.parse.unquote(u.path)
    if p=='/index.html':return await r.fulfill(path=os.environ['PAGE'],content_type='text/html')
    if p=='/api/index':return await r.fulfill(body=IDX,content_type='application/json')
    if p[:3]=='/t/' and not p.endswith(('jpg','png','webp')):return await r.fulfill(status=404)
    f=R+'/'+p[3:]
    if p[:3] in('/f/','/t/') and os.path.isfile(f):
        e=f.rsplit('.',1)[1];ct={'svg':'image/svg+xml','webm':'video/webm','jpg':'image/jpeg'}.get(e,'image/'+e)
        d=open(f,'rb').read();rg=r.request.headers.get('range')
        if rg:
            a=int(rg[6:].split('-')[0]);return await r.fulfill(status=206,body=d[a:],content_type=ct,headers={'Content-Range':f'bytes {a}-{len(d)-1}/{len(d)}','Accept-Ranges':'bytes','Content-Type':ct})
        return await r.fulfill(body=d,content_type=ct)
    await r.fulfill(status=404)
bad=0
def ck(n,c,x=''):
    global bad;bad+=not c;print('ok ' if c else 'BAD',n,'' if c else x)
async def main():
  async with async_playwright() as pw:
    b=await pw.chromium.launch();c=await b.new_context(viewport={'width':393,'height':800},device_scale_factor=1,has_touch=True,is_mobile=True)
    p=await c.new_page();errs=[];p.on('pageerror',lambda e:errs.append(str(e)));p.on('console',lambda m:errs.append(m.text) if m.type=='error' and '404' not in m.text else None)
    await p.add_init_script(MOCK);await p.route('**/*',route);await p.goto(H+'/index.html')
    ev=p.evaluate
    await p.tap('text=Allow file access');await p.tap('text="/storage/emulated/0"');await p.tap('.row >> text=hydrus');await p.tap('text=Use this folder')
    await p.wait_for_selector('.t img');await p.wait_for_timeout(700)
    ck('count','6,003 of 6,003' in await p.inner_text('#count'),await p.inner_text('#count'));ck('scan msg cleared',await p.inner_text('#stat')=='')
    print('build ms',await ev('(()=>{const t=performance.now();buildIndex(JSON.parse(rawText));return performance.now()-t})()'))
    cd=await c.new_cdp_session(p)
    T=lambda t,*q:cd.send('Input.dispatchTouchEvent',{'type':t,'touchPoints':[{'x':x,'y':y} for x,y in q]})
    async def dts(y0,y1,x=200):
        await T('touchStart',(x,y0));await T('touchEnd');await p.wait_for_timeout(60);await T('touchStart',(x,y0))
        for k in range(1,9):await T('touchMove',(x,y0+(y1-y0)*k/8))
        await T('touchEnd');await p.wait_for_timeout(350)
    await p.tap('.t >> nth=4');await p.wait_for_timeout(500)
    await dts(300,460);z=await ev('V.s');ck('slide down zooms in',2<z<4,z);ck('controls did not toggle',not await ev("$('bot').hidden"));ck('same image, still open',await ev('V.open&&V.i==4'))
    await dts(460,420);z2=await ev('V.s');ck('slide up zooms out',1<z2<z,z2)
    await dts(600,200);ck('zooms out to fit, stays open',await ev('V.s==1&&V.x==0&&V.open'))
    await T('touchStart',(200,300));await T('touchEnd');await p.wait_for_timeout(60);await T('touchStart',(200,300));await T('touchEnd');await p.wait_for_timeout(350);ck('plain double tap still zooms',await ev('V.s')==2.5)
    await p.touchscreen.tap(200,300);await p.touchscreen.tap(200,300);await p.wait_for_timeout(400);ck('and resets',await ev('V.s')==1)
    await T('touchStart',(300,400));[await T('touchMove',(300-k*40,400)) for k in range(1,7)];await T('touchEnd');await p.wait_for_timeout(400);ck('swipe still works',await ev('V.i')==5)
    await p.touchscreen.tap(200,300);await p.wait_for_timeout(400);ck('single tap still toggles',await ev("$('bot').hidden"));await ev('closeView()')
    # default search
    async def boot():
        await p.goto(H+'/index.html');await ev("S.ok=true;S.root='/x';start()");await p.wait_for_selector('.t img');await p.wait_for_timeout(400)
    await p.tap('#menu');await p.tap('#preset');await p.keyboard.type('-comix');ck('typo is pointed out','No tag matches' in await p.inner_text('#sheet'))
    await p.fill('#preset','-comic');ck('no warning when valid','No tag matches' not in await p.inner_text('#sheet'));await p.wait_for_timeout(100);await ev('closeSheet()')
    ck('current search untouched',await p.input_value('#q')=='')
    seen=[];p.on('request',lambda r:seen.append(r.url));await boot()
    ck('filled in at start',await p.input_value('#q')=='-comic ');n=await ev("search(ix,'-comic').files.length");ck('and applied',await ev('results.length')==n and n<6003,n)
    import re as R2
    hid=set(await ev("search(ix,'comic').files.map(f=>encodeURI(f.path))"));ck('excluded images never requested',not[u for u in seen if any(u.split('?')[0].endswith(h) for h in hid)])
    ck('back leaves from default',not await ev('onBack()'));await ev("setQuery('cat')");ck('back returns to default',await ev("onBack()&&$('q').value=='-comic '"))
    await p.tap('#clear');ck('clear shows everything',await ev('results.length')==6003)
    await ev("$('q').blur();preset='cat OR dog';closeSheet();tagSheet(ix.files.find(f=>f.tags.length))");SHOW="tagSheet(ix.files.find(f=>f.tags.length))";one=await p.inner_text('#sheet .row span >> nth=0');await p.tap('#sheet .row span >> nth=0');v=await p.input_value('#q');ck('tapping a tag searches only that',v.strip().replace('_',' ')==one,v)
    await ev("setQuery('cat OR dog')");await ev(SHOW);ck('one button per tag',await ev("[...document.querySelectorAll('#sheet .row')].every(r=>r.querySelectorAll('button').length===1)"));await p.tap('#sheet .row button >> nth=0');w=await p.input_value('#q');ck('plus adds to the search',w=='(cat OR dog) '+v,w)
    ck('no page errors',not errs,errs[:3]);print('FAILED' if bad else 'ALL OK',bad);await b.close()
asyncio.run(main())
