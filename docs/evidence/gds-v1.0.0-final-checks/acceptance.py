import concurrent.futures, http.cookiejar, json, subprocess, tempfile, threading, uuid
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, build_opener, HTTPCookieProcessor

sha = '9e32e5f54d885135cc0604972af790085a3430fe'
name = 'gds-final-accept-' + uuid.uuid4().hex
root = Path(__file__).resolve().parent

def docker(*args):
    return subprocess.check_output(['docker', *args], text=True).strip()

def request(path, client=None, data=None):
    opener = client or build_opener()
    req = Request(url + '/api/' + path, None if data is None else json.dumps(data).encode(),
                  {'Content-Type': 'application/json'})
    try:
        with opener.open(req, timeout=10) as response:
            return response.status, json.load(response)
    except HTTPError as response:
        return response.code, json.load(response)

def login(user):
    client = build_opener(HTTPCookieProcessor(http.cookiejar.CookieJar()))
    assert request('session', client, {'username': user, 'password': user + '-only'})[0] == 200
    return client

def sku(product, quantity):
    return {'productId': product, 'quantity': quantity}

def order(client, slot, product):
    return request('orders', client, {'items': [sku(product, 1)], 'slotId': slot,
        'deliveryAddress': 'Synthetic acceptance test', 'deliveryPhone': '0000000000'})

def code(response):
    return response[1].get('error', response[1])['code']

def race(slot, product):
    barrier = threading.Barrier(2)
    def submit(client):
        barrier.wait(timeout=5)
        return order(client, slot, product)
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        return list(pool.map(submit, [ada, bora]))

def available(slot):
    return next(s['available'] for s in request('slots')[1]['slots'] if s['slotId'] == slot)

fixture = (root / 'scripts/fixtures/nfr01-products-100.csv').read_text().splitlines()
fixture = ['P01,Whole milk 1 L,4250,2' if row.startswith('P01,') else row for row in fixture]
with tempfile.TemporaryDirectory() as temp:
    seed = Path(temp) / 'products.csv'
    seed.write_text('\n'.join(fixture) + '\n')
    try:
        docker('run','-d','--platform','linux/amd64','--name',name,'-p','127.0.0.1::8080',
               '-v',str(seed)+':/seed/products.csv:ro','-e','CATALOGUE_SEED_FILE=/seed/products.csv',
               'grocery-delivery:'+sha)
        assert docker('inspect','-f','{{index .Config.Labels "org.opencontainers.image.revision"}}',name)==sha
        url = 'http://' + docker('port',name,'8080/tcp')
        subprocess.run(['bash',str(root/'scripts/smoke-test.sh'),url],check=True)
        products = request('products')[1]
        assert len(products['products']) == 100
        for items, expected, error in [
            ([sku('P01',2)],200,None), ([sku('P01',3)],422,'INSUFFICIENT_STOCK'),
            *[([sku('P01',q)],422,'INVALID_QUANTITY') for q in (0,-1,1.5,6)],
            ([sku('UNLISTED',1)],422,'UNKNOWN_PRODUCT'), ([],422,'INVALID_CART')]:
            actual = request('cart/validate', data={'items':items})
            assert actual[0] == expected and (error is None or code(actual) == error), actual
        assert request('products')[1] == products
        assert request('cart/validate', data={'items':[sku('P01',2)]})[0]==200
        print('SC-01 PASS: valid cart, seven error cases and unchanged stock', flush=True)
        ada,bora = login('demo-ada'),login('demo-bora')
        slots = [s['slotId'] for s in request('slots')[1]['slots'] if s['available'] and s['slotId'].endswith(('-17','-18','-19'))][-2:]
        last_stock = race(slots[0],'P15')
        assert sorted(r[0] for r in last_stock)==[201,422]
        assert code(next(r for r in last_stock if r[0]==422))=='INSUFFICIENT_STOCK'
        assert all(p['inStock'] is False for p in request('products')[1]['products'] if p['productId']=='P15')
        assert order(ada, slots[1], 'P02')[0]==201
        assert order(ada, slots[1], 'P02')[0]==201
        last_slot = race(slots[1],'P02')
        assert sorted(r[0] for r in last_slot)==[201,422]
        assert code(next(r for r in last_slot if r[0]==422))=='SLOT_UNAVAILABLE'
        assert not available(slots[1])
        assert sum(len(request('orders',c)[1]['orders']) for c in (ada,bora))==4
        print('SC-02 PASS: last unit and last slot each produced one order and one expected rejection', flush=True)
        winner = next(i for i,r in enumerate(last_stock) if r[0]==201)
        owner,other = (ada,bora) if winner==0 else (bora,ada)
        ref = last_stock[winner][1]['reference']
        assert request('orders/'+ref+'/cancel',other,{})[0]==404
        for _ in range(2):
            response = request('orders/'+ref+'/cancel',owner,{})
            assert response[0]==200 and response[1]['status']=='CANCELLED', response
        assert request('cart/validate', data={'items':[sku('P15',1)]})[0]==200
        assert code(request('cart/validate', data={'items':[sku('P15',2)]}))=='INSUFFICIENT_STOCK'
        # Cancellation of one booking from the full slot must free a single place.
        owned = next(o for o in request('orders',ada)[1]['orders'] if o['slot']['slotId']==slots[1])
        for _ in range(2):
            assert request('orders/'+owned['reference']+'/cancel',ada,{})[0]==200
        assert available(slots[1]) and order(ada, slots[1], 'P02')[0]==201 and not available(slots[1])
        docker('restart',name)
        url = 'http://' + docker('port',name,'8080/tcp')
        subprocess.run(['bash',str(root/'scripts/smoke-test.sh'),url],check=True)
        owner = login('demo-ada' if winner==0 else 'demo-bora')
        assert request('orders/'+ref,owner)[1]['status']=='CANCELLED'
        assert not available(slots[1])
        print('SC-03 PASS: owner-only cancellation, single release, and persisted cancellation after restart')
    finally:
        docker('rm','-fv',name)
