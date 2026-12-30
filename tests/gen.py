import os,random,json,hashlib
from PIL import Image
random.seed(1);R='export';os.makedirs(R+'/art/sub',exist_ok=True);os.makedirs(R+'/.stversions',exist_ok=True)
pool=[f'tag {i}' for i in range(3000)]+['blue eyes','cat','dog','comic','saber (fate)',':)','character:saber (fate)','-_-','creator:some one','series:fate/stay night']
for i in range(6000):
    h=hashlib.sha256(str(i).encode()).hexdigest();d=['','art/','art/sub/'][i%3];e=['jpg','png','webp','gif','avif','svg'][i%6]
    p=f'{R}/{d}{h}.{e}'
    c=tuple(random.randrange(256) for _ in 'rgb');w,H=random.choice([(60,90),(90,60),(50,300)])
    if e=='svg': open(p,'w').write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {H}"><circle cx="{w/2}" cy="{H/2}" r="25" fill="rgb{c}"/></svg>')
    else:
        try: Image.new('RGB',(w,H),c).save(p)
        except Exception as x: open(p,'wb').write(b'broken')
    os.utime(p,(1.6e9+i,)*2)
    t=random.sample(pool,15)+(['blue eyes'] if i%2 else [])+(['cat'] if i%5==0 else [])
    if i==7: continue
    if i%2: open(p+'.json','w').write(json.dumps({'metadata':{'tags':t},'urls':['https://x.y/z'],'notes':{'n':'a note'}}))
    else: open(p+'.tags.txt','w').write('\n'.join(t))
Image.new('RGB',(60,60),'red').save(R+'/Blue Eyes, creator_x, 100% #1 ünï+?.jpg')
Image.new('RGB',(60,60)).save(R+'/.stversions/old.jpg')
os.system(f'ffmpeg -v error -y -f lavfi -i testsrc=d=4:s=320x240 -c:v libvpx -b:v 200k "{R}/clip.webm"');open(R+'/clip.webm.json','w').write('["video tag","cat"]')
open(R+'/art/broken.png','w').write('x');open(R+'/art/broken.png.json','w').write('{oops')
