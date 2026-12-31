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
    # queries against an independent evaluator
    import re
    raw=json.loads(IDX);N=[]
    for x in raw:
        t=[]
        for n,s in x['c']:
            if n.endswith('txt'):t+=s.split('\n')
            else:
                try:j=json.loads(s);t+=j if isinstance(j,list) else j['metadata']['tags']
                except Exception:pass
        if not x['c'] and ',' in x['p']:t=x['p'].rsplit('/',1)[-1].rsplit('.',1)[0].split(',')
        N.append({re.sub(r'[_\s]+',' ',s.lower()).strip() for s in t})
    h=lambda t,s:any(y==s or (':' in y[1:] and y.split(':',1)[1]==s) for y in t)
    B,C,D,M=[lambda t,s=s:h(t,s) for s in('blue eyes','cat','dog','comic')]
    for q,f in {'blue_eyes':B,'blue_eyes -cat':lambda t:B(t)and not C(t),'blue_eyes -comic (cat OR dog)':lambda t:B(t)and not M(t)and(C(t)or D(t)),'cat or dog blue_eyes':lambda t:C(t)or(D(t)and B(t)),
      '-(cat | dog)':lambda t:not(C(t)or D(t)),'NOT cat':lambda t:not C(t),'saber_(fate)':lambda t:h(t,'saber (fate)'),'character:saber_(fate)':lambda t:'character:saber (fate)'in t,'(saber_(fate) cat)':lambda t:h(t,'saber (fate)')and C(t),
      '":)"':lambda t:':)'in t,'"-_-"':lambda t:'- -'in t,'creator:*':lambda t:any(y.startswith('creator:')for y in t),'"blue eyes" cat':lambda t:B(t)and C(t),'creator:"some one"':lambda t:'creator:some one'in t,'tag_1*':lambda t:any(y.startswith('tag 1')for y in t),
      'cat (':C,'cat OR':C,'cat -':C,'BLUE_EYES':B,'system:tags>16':lambda t:len(t)>16,'system:untagged':lambda t:not t,'fate/stay_night':lambda t:h(t,'fate/stay night'),'':lambda t:True}.items():
        g=await ev('q=>search(ix,q).files.length',q);w=sum(map(f,N));ck(f'query {q!r} = {w}',g==w,g)
    ck('video','clip.webm'==await ev("search(ix,'system:video').files.map(f=>f.path).join()"))
    r=await ev("ix.tags.filter(t=>{const f=search(ix,asQuery(t)).files.length;return f<t.files.length}).map(t=>t.norm)");ck('every tag is reachable from autocomplete',not r,r)
    print('search ms',await ev("(()=>{const t=performance.now();for(let i=0;i<20;i++)search(ix,'blue_eyes -comic (cat OR dog) tag_1*');return (performance.now()-t)/20})()"))
    # typing + autocomplete
    await p.tap('#q');await p.keyboard.type('blue_eyes -ca');await p.wait_for_selector('#sug .row')
    await p.tap('#sug .row >> nth=0');ck('completion keeps minus',await p.input_value('#q')=='blue_eyes -cat ',await p.input_value('#q'))
    await p.keyboard.press('Enter');await p.wait_for_timeout(300)
    await ev("setQuery('zzz')");ck('unknown tag note','No tag matches' in await p.inner_text('#note'))
    await ev("setQuery('')")
    # scroll virtualisation
    await ev("$('grid').scrollTop=1e9");await p.wait_for_timeout(500);n=await ev("tiles.size");ck('virtual grid',0<n<80,n)
    # odd filename shows
    await ev("sort='name';refresh();setQuery('creator_x')");await p.wait_for_timeout(400);ck('odd filename loads',await ev("document.querySelector('.t img').naturalWidth")==60)
    # viewer
    await ev("setQuery('blue_eyes')");cd=await c.new_cdp_session(p)
    async def swipe(x0,y0,x1,y1):
        await cd.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x0,'y':y0}]})
        for k in range(1,7):await cd.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':x0+(x1-x0)*k/6,'y':y0+(y1-y0)*k/6}]})
        await cd.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]});await p.wait_for_timeout(350)
    await p.tap('.t >> nth=4');await p.wait_for_timeout(300);ck('opens',await ev('V.open&&V.i==4'))
    await swipe(300,400,60,400);ck('swipe next',await ev('V.i')==5);await swipe(60,400,300,400);await swipe(60,400,300,400);ck('swipe prev',await ev('V.i')==3)
    await cd.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':150,'y':400,'id':0},{'x':250,'y':400,'id':1}]})
    await cd.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':50,'y':400,'id':0},{'x':350,'y':400,'id':1}]})
    await cd.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]});await p.wait_for_timeout(100);z=await ev('V.s');ck('pinch',2.5<z<3.5,z)
    await swipe(300,400,60,400);ck('pan while zoomed keeps image',await ev('V.i')==3)
    for _ in 1,2:await p.touchscreen.tap(200,400)
    await p.wait_for_timeout(300);ck('double tap resets',await ev('V.s')==1)
    await p.touchscreen.tap(200,400);await p.wait_for_timeout(400);ck('tap hides controls',await ev("$('bot').hidden"));await p.touchscreen.tap(200,400);await p.wait_for_timeout(400)
    await p.tap('#tagbtn');await p.wait_for_timeout(100)
    await ev("SHOWN=[...results[V.i].tags].filter(t=>!t.ns).sort((a,b)=>a.sub<b.sub?-1:1)[0];preset='-comic'");await p.tap('#sheet .row span >> nth=0');await ev("preset=''");v=await p.input_value('#q');ck('tapping a tag searches only that tag',v.strip()==await ev('asQuery(SHOWN)') and not await ev('V.open'),v)
    await ev("setQuery('cat')");await p.tap('.t >> nth=2');await p.wait_for_timeout(200);await swipe(200,300,200,330);ck('short swipe stays',await ev('V.open'));await swipe(200,300,200,600);ck('swipe down closes',not await ev('V.open'))
    await p.tap('.t >> nth=2');await p.wait_for_timeout(200);await swipe(200,600,200,300);ck('swipe up closes',not await ev('V.open')and await ev("$('shade').hidden"))
    # typing only searches finished tags
    n=lambda:ev('results.length');await ev("setQuery('')");await p.tap('#q');seen=[]
    for ch in 'cat':await p.keyboard.type(ch);await p.wait_for_timeout(150);seen.append(await n())
    ck('half-typed tags leave the grid alone',seen==[6003]*3 and not await ev("$('sug').hidden"),seen)
    await p.keyboard.type(' ');cat=await ev("search(ix,'cat').files.length");ck('space searches',await n()==cat,await n())
    await p.keyboard.type('dog');ck('next tag waits too',await n()==cat);await ev("$('q').blur()");ck('leaving the box searches',await n()==await ev("search(ix,'cat dog').files.length"))
    await p.tap('#q');[await p.keyboard.press('Backspace') for _ in range(3)];ck('deleting a whole tag searches',await n()==cat,await n())
    await p.keyboard.type('do');await p.tap('#clear');ck('clear shows all',await n()==6003)
    await p.set_viewport_size({'width':393,'height':480});await p.wait_for_timeout(100);await p.keyboard.type('dog');await p.wait_for_timeout(50);a=await ev("$('sug').hidden");await p.set_viewport_size({'width':393,'height':520});await p.wait_for_timeout(100);m=await ev("$('sug').hidden")
    await p.set_viewport_size({'width':393,'height':800});await p.wait_for_timeout(100);ck('closing the keyboard closes suggestions and searches',[a,m,await ev("$('sug').hidden")]==[False,False,True] and await n()==await ev("search(ix,'dog').files.length"),[a,m,await n()])
    await ev("setQuery('system:video')");await p.wait_for_timeout(100);await p.tap('.t');await p.wait_for_timeout(1500);ck('video plays',await ev("video().currentTime>0.3&&!video().paused"),await ev("video()&&video().error&&video().error.message"))
    ck('back closes viewer',await ev('onBack()&&!V.open'));ck('back clears search',await ev("onBack()&&!$('q').value"));ck('back leaves',not await ev('onBack()'))
    await p.tap('#menu');await p.wait_for_timeout(100);await p.select_option('select >> nth=1','art');ck('folder filter',await ev("results.length")==sum(x['p'].startswith('art/') for x in raw))
    await ev("closeSheet();setQuery('system:ext=avif')");await p.wait_for_timeout(500);ck('avif renders via fallback',await ev("[...document.querySelectorAll('.t img')].filter(m=>m.naturalWidth).length")>3)
    await p.wait_for_timeout(300);sv=await ev("L.filter(x=>x[0]==='save').map(x=>[x[1],x[2]])");import base64,io;from PIL import Image;szs=[Image.open(io.BytesIO(base64.b64decode(d))).size for _,d in sv];ck('page-made thumbs',any(a.endswith('svg') for a,_ in sv) and all(min(z)<=320 for z in szs),(len(sv),szs[:4]));print(len(sv),szs[:5])
    await ev("folder='';setQuery('');window.R=0;new PerformanceObserver(l=>R+=l.getEntries().length).observe({type:'resource'})");await p.wait_for_timeout(600)
    n0=await ev('R');await ev("$('grid').scrollTop=900");await p.wait_for_timeout(500);await ev("$('grid').scrollTop=0");await p.wait_for_timeout(500);ck('scrolling back reuses tiles',await ev('pool.size')>0 and await ev("[...tiles.values()].filter(e=>!e.todo).length")==await ev('tiles.size'))
    await ev("window.Q=0;const _f=fill;fill=e=>{Q++;_f(e)};0");await ev("new Promise(r=>{let n=0;(function k(){$('grid').scrollTop+=1500;++n<60?requestAnimationFrame(k):r()})()})");q=await ev('Q');await p.wait_for_timeout(500);ck('fling skips images',q<300 and not await ev("[...tiles.values()].some(e=>e.todo)"),q);print('fills during fling',q)
    ck('no page errors',not errs,errs[:4]);print('FAILED' if bad else 'ALL OK',bad);await b.close()
asyncio.run(main())
