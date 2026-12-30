"""Run from repository root with Python 3 and both release images loaded."""
import datetime, http.cookiejar, json, sqlite3, subprocess, tempfile, time, uuid
from pathlib import Path
from urllib.request import Request, build_opener, HTTPCookieProcessor

if not __debug__:
    raise RuntimeError("Run without -O: assertions are required")
sha = {1: 'e373b2ac4a4d6753d83101907d2657ce95e1aaa4', 2: 'b27c6375f2aef855f7ecdb0afd733e58b87fc2ae'}
name = 'gds16-' + uuid.uuid4().hex
volumes = []
orders = []
slot = None

def docker(*args):
    return subprocess.check_output(['docker', *args], text=True, timeout=60).strip()

def volume():
    v = name + '-' + str(len(volumes))
    volumes.append(docker('volume','create',v))
    return v

def api(path, data=None, status=200):
    req = Request(url+'/api/'+path, None if data is None else json.dumps(data).encode(),
                  {'Content-Type':'application/json'})
    with client.open(req,timeout=10) as r:
        assert r.status == status
        return json.load(r)

def start(rc, v):
    global client, url, slot
    t = time.monotonic()
    docker('run','-d','--platform','linux/amd64','--name',name,'-p','127.0.0.1::8080',
           '-v',v+':/app/data','grocery-delivery:'+sha[rc])
    assert docker('inspect','-f','{{index .Config.Labels "org.opencontainers.image.revision"}}',name) == sha[rc]
    url = 'http://'+docker('port',name,'8080/tcp')
    subprocess.run(['bash','scripts/smoke-test.sh',url],check=True)
    print('RC%d %s smoke %.2fs' % (rc,sha[rc],time.monotonic()-t))
    client = build_opener(HTTPCookieProcessor(http.cookiejar.CookieJar()))
    api('session',{'username':'demo-ada','password':'demo-ada-only'})
    if slot is None:
        slot = [s['slotId'] for s in api('slots')['slots'] if s['slotId'].endswith('-18')][-1]
        print('Slot',slot)

def place(product,qty):
    o = api('orders',{'items':[{'productId':product,'quantity':qty}],'slotId':slot,
        'deliveryAddress':'Synthetic test 16','deliveryPhone':'0000000000'},201)
    assert o['reference']=='ORD-%06d'%(len(orders)+1) and o['status']=='PLACED'
    assert o['items'][0]['productId']==product and o['items'][0]['quantity']==qty and o['slot']['slotId']==slot
    orders.append(o)
    print('HTTP 201',o['reference'], product,qty)

def check():
    assert api('orders')['orders']==orders[::-1]
    for o in orders:
        assert api('orders/'+o['reference'])==o
    products = api('products')['products']
    assert len(products)==100
    stock = next(p['inStock'] for p in products if p['productId']=='P15')
    free = next(s['available'] for s in api('slots')['slots'] if s['slotId']==slot)
    active = [o for o in orders if o['status']=='PLACED']
    assert stock == (not any(o['items'][0]['productId']=='P15' for o in active))
    assert free == (len(active)<3)
    print('HTTP orders/detail OK',len(orders),'P15 inStock',stock,'slot available',free)

def stop(kill=False):
    if kill:
        docker('kill',name)
        assert docker('inspect','-f','{{.State.ExitCode}}',name)=='137'
        print('SIGKILL exit 137')
    else:
        docker('stop',name)
    docker('rm',name)

def snapshot(v, expected):
    with tempfile.TemporaryDirectory() as path:
        docker('run','--rm','--platform','linux/amd64','--user','0','--entrypoint','sh',
               '-v',v+':/app/data:ro','-v',path+':/out','grocery-delivery:'+sha[2],
               '-c','cp -a /app/data/. /out/')
        db = Path(path)/'grocery.db'
        assert db.is_file()
        con = sqlite3.connect(db)
        assert con.execute('pragma integrity_check').fetchall()==[('ok',)]
        assert not con.execute('pragma foreign_key_check').fetchall()
        rows = con.execute("select available from product_stock where product_id in ('P01','P15') order by product_id").fetchall()
        counts = tuple(r[0] for r in rows)+con.execute('select used,capacity from delivery_slot where slot_id=?',(slot,)).fetchone()
        print('SQLite integrity OK; P01 P15 used capacity',counts)
        assert counts==expected
        assert con.execute('select reference,status from customer_order order by reference').fetchall()==[(o['reference'],o['status']) for o in orders]
        state = sorted(con.iterdump())
        con.close()
        return state

def archive(v, mode):
    docker('run','--rm','--platform','linux/amd64','--user','0','--entrypoint','tar',
           '-v',v+':/app/data'+(':ro' if mode=='czf' else ''),'-v',tmp+':/backup',
           'grocery-delivery:'+sha[2],mode,'/backup/data.tgz','-C','/app/data','.')

print(datetime.datetime.now(datetime.timezone.utc).isoformat(), 'Docker',docker('version','-f','{{.Server.Version}}'))
with tempfile.TemporaryDirectory() as tmp:
    try:
        live = volume()
        start(2,live); check(); place('P01',2); check(); stop()
        saved = snapshot(live,(23,1,1,3))
        archive(live,'czf')
        print('Offline backup complete. Roll back to RC1.')
        start(1,live); check(); place('P01',1); check(); stop()
        snapshot(live,(22,1,2,3))
        print('Roll forward to RC2.')
        start(2,live); check(); place('P15',1); stop(kill=True)
        start(2,live); check(); stop()
        snapshot(live,(22,0,3,3))
        print('Reset with fresh volume.')
        first = orders[0]
        orders.clear()
        reset = volume()
        start(2,reset); check(); stop()
        snapshot(reset,(25,1,0,3))
        print('Restore offline backup into separate volume.')
        restored = volume()
        archive(restored,'xzf')
        orders.append(first)
        assert snapshot(restored,(23,1,1,3))==saved
        print('All SQL dump rows match original snapshot.')
        start(2,restored); check(); place('P15',1); check(); stop()
        snapshot(restored,(23,0,2,3))
    finally:
        if docker('ps','-aq','--filter','name=^/'+name+'$'):
            docker('rm','-f',name)
        for v in volumes:
            docker('volume','rm',v)
print('PASS; isolated volumes removed')
