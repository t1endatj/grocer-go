#!/usr/bin/env python3
"""Real HTTP/PostgreSQL tests. Run only against the isolated grocergo-test stack."""
import concurrent.futures, datetime, json, os, time, unittest, urllib.request, urllib.error, uuid, struct, zlib
from zoneinfo import ZoneInfo
BASE=os.environ.get('TEST_URL','http://127.0.0.1:18088')
assert BASE.startswith('http://127.0.0.1:18088'), 'Refusing to test a production URL'
def chunk(kind,data):return struct.pack('!I',len(data))+kind+data+struct.pack('!I',zlib.crc32(kind+data)&0xffffffff)
PNG=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('!2I5B',1,1,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b'\x00\xff\x00\x00'))+chunk(b'IEND',b'')
class Client:
    def __init__(self,phone=None,register=False,role='CUSTOMER'):
        self.token=None; self.snapshot={};self.phone=phone or '09'+str(uuid.uuid4().int%100000000).zfill(8)
        self.ip='test-'+uuid.uuid4().hex
        if phone or register:
            status,r=self.call('POST','/v1/auth',{'phone':self.phone,'otp':'123456','register':register,'role':role,'name':'Test '+self.phone,'detail':'Integration test'})
            assert status==200,(status,r)
            self.token=r['token'];self.snapshot=r
    def call(self,method,path,body=None,raw=None,category=None):
        headers={'Content-Type':'application/json','CF-Connecting-IP':self.ip}
        if self.token:headers['Authorization']='Bearer '+self.token
        if category:headers['X-Image-Category']=category
        data=raw if raw is not None else json.dumps(body).encode() if body is not None else None
        try:
            with urllib.request.urlopen(urllib.request.Request(BASE+path,data,headers,method=method),timeout=30) as r:
                data=r.read();return r.status,json.loads(data) if 'json' in r.headers.get('Content-Type','') else data
        except urllib.error.HTTPError as e:
            raw=e.read()
            try:return e.code,json.loads(raw)
            except:return e.code,raw
    def refresh(self):
        s,r=self.call('GET','/v1/state');assert s==200,(s,r);self.snapshot=r;return r
    def command(self,op,*args,request=None,expected=200):
        body=request or {'op':op,'args':args,'requestId':str(uuid.uuid4()),'adminVersion':self.snapshot.get('adminVersion',''),'cartBase':self.snapshot.get('state',{}).get('cart',[])}
        s,r=self.call('POST','/v1/commands',body)
        assert s==expected,(op,s,r)
        if s==200:self.snapshot=r
        return r
    def order(self,number):return next(o for o in self.snapshot['state']['orders'] if o['number']==number)
    def checkout(self):
        self.command('add',1,500,'Kiểm thử')
        tomorrow=datetime.datetime.now(ZoneInfo('Asia/Ho_Chi_Minh')).replace(hour=0,minute=0,second=0,microsecond=0)+datetime.timedelta(days=1)
        self.command('chooseDelivery',int(tomorrow.timestamp()*1000),'08:30 – 09:30')
        return self.command('placeOrder')['result']
    def upload(self,category):
        s,r=self.call('POST','/v1/media',raw=PNG,category=category);assert s==200,(s,r);return r['url']
class API(unittest.TestCase):
    def test_01_health_and_auth(self):
        c=Client();self.assertEqual(c.call('GET','/health')[0],200)
        self.assertEqual(c.call('GET','/v1/state')[0],401)
        self.assertEqual(c.call('POST','/v1/auth',{'phone':'0900000000','otp':'wrong'})[0],401)
        self.assertEqual(c.call('POST','/v1/auth',{'phone':'not-a-phone','otp':'123456'})[0],401)
        self.assertEqual(c.call('POST','/v1/auth',{'phone':c.phone,'otp':'123456'})[0],409)
    def test_02_registration_persistence_and_logout(self):
        c=Client(register=True);c.command('saveCustomerName','Người kiểm thử');c.command('saveDeliveryAddress',-1,'Nhà riêng','Địa chỉ riêng tư',10.8,106.7)
        other=Client(c.phone);self.assertEqual(other.snapshot['state']['customerNames'][c.phone],'Người kiểm thử')
        self.assertEqual(other.snapshot['state']['addresses'][-1]['street'],'Địa chỉ riêng tư')
        self.assertEqual(c.call('POST','/v1/auth',{'phone':c.phone,'otp':'123456','register':True,'role':'CUSTOMER'})[0],409)
        self.assertEqual(c.call('POST','/v1/logout',{})[0],200)
        self.assertEqual(c.call('GET','/v1/state')[0],401)
    def test_03_no_admin_signup_and_pending_partner(self):
        c=Client();self.assertEqual(c.call('POST','/v1/auth',{'phone':c.phone,'otp':'123456','register':True,'role':'ADMIN'})[0],403)
        seller=Client(register=True,role='SELLER');seller.command('saveListing',-1,'Bad',1000,0,'kg',expected=403)
        admin=Client('0900000001');admin.refresh();state=admin.snapshot['admin'];state['partners'][seller.phone]=1
        admin.command('admin.update',state);seller.refresh();seller.command('saveSellerProfile',['Test shop','Test market'])
    def test_04_roles_and_input_limits(self):
        c=Client(register=True)
        c.command('saveListing',-1,'Bad',1000,0,'kg',expected=403)
        c.command('recordPayout','Sạp Rau Cô Lan',expected=403)
        c.command('add',1,-1,'',expected=400)
        c.command('saveDeliveryAddress',-1,'x','x',999,106,expected=400)
        c.command('selectAddress',999,expected=400)
        c.command('topUp',123,expected=409)
        c.command('not-a-command',expected=400)
    def test_05_idempotency_and_duplicate_payload(self):
        c=Client(register=True);request={'op':'topUp','args':[50000],'requestId':str(uuid.uuid4())}
        one=c.command('topUp',request=request);two=c.command('topUp',request=request)
        self.assertEqual(two['state']['walletTopUps'][c.phone],50000)
        request['args']=[100000];c.command('topUp',request=request,expected=409)
    def test_06_private_data_and_private_media(self):
        c=Client(register=True);other=Client(register=True)
        c.command('saveDeliveryAddress',-1,'Private','SECRET',10.8,106.7);c.command('topUp',50000)
        other.refresh();self.assertNotIn(c.phone,other.snapshot['state']['walletTopUps']);self.assertNotIn('SECRET',json.dumps(other.snapshot))
        ref=c.upload('COMPLAINT');path=ref[len(BASE):]
        self.assertEqual(c.call('GET',path)[0],200)
        self.assertEqual(other.call('GET',path)[0],403)
        self.assertEqual(Client().call('GET',path)[0],401)
        self.assertEqual(c.call('POST','/v1/media',raw=b'not an image',category='COMPLAINT')[0],400)
    def test_07_cart_conflict_and_batch_rollback(self):
        c=Client(register=True);c.command('add',1,500,'original');other=Client(c.phone)
        c.command('setCartNote',0,'changed')
        other.command('removeCartLine',0,expected=409)
        c.refresh();before=c.snapshot['state']['walletTopUps'].get(c.phone,0)
        c.command('batch',[{'op':'topUp','args':[50000]},{'op':'not-supported','args':[]}],expected=400)
        c.refresh();self.assertEqual(c.snapshot['state']['walletTopUps'].get(c.phone,0),before)
        c.command('batch',[{'op':'setCartNote','args':[0,'new note']},{'op':'setCartQuantity','args':[0,1000]}])
        self.assertEqual(c.snapshot['state']['cart'][0][2:4],[1000,'new note'])
    def test_08_admin_stale_update(self):
        one=Client('0900000001');two=Client('0900000001');state=one.snapshot['admin'];state['normal']=state['normal']+1;one.command('admin.update',state)
        two.command('admin.update',two.snapshot['admin'],expected=409)
    def test_09_order_cancellation_and_isolation(self):
        c=Client(register=True);number=c.checkout();other=Client(register=True);other.refresh()
        self.assertNotIn(number,[o['number'] for o in other.snapshot['state']['orders']])
        other.command('cancelOrder',number,expected=404)
        c.command('cancelOrder',number);self.assertTrue(c.order(number)['customerCancelled'])
        c.command('cancelOrder',number,expected=409)
    def test_10_full_fulfillment_concurrent_drivers_and_settlement(self):
        c=Client(register=True);number=c.checkout();number2=c.checkout()
        held_before=c.snapshot['wallet']['held'];balance_before=c.snapshot['wallet']['balance']
        self.assertGreater(held_before,0)
        time.sleep(16)
        c.refresh();order=c.order(number)
        # Map the seeded shop names to the public demo seller accounts.
        shops={'Sạp Rau Cô Lan':'0900000002','Sạp Cá Anh Tư':'0900000003','Sạp Gà Bà Năm':'0900000004','Tiệm Gạo Hương Đồng':'0900000005','Sạp Gà Cô Hạnh':'0900000010','Sạp Cá Chú Sáu':'0900000011','Tiệm Gạo Chợ Mới':'0900000012'}
        for n in (number,number2):
            c.refresh();o=c.order(n)
            for stop,shop in enumerate(dict.fromkeys(o['assignedShops'])):
                seller=Client(shops[shop]);seller.command('acceptStop',n,stop)
                seller.command('prepareStop',n,stop,expected=409)
                seller.command('fillSampleMeasurements',n,stop)
                for line,owner in enumerate(o['assignedShops']):
                    if owner==shop:
                        ref=seller.upload('SCALE');seller.command('attachPhotos',n,'SCALE',line,[ref],True)
                seller.command('prepareStop',n,stop)
        drivers=[Client('0900000007'),Client('0900000008')]
        def claim(driver):
            return driver.call('POST','/v1/commands',{'op':'claimTrip','args':[number],'requestId':str(uuid.uuid4())})
        with concurrent.futures.ThreadPoolExecutor() as pool: results=list(pool.map(claim,drivers))
        self.assertEqual(sorted(r[0] for r in results),[200,409])
        driver=drivers[next(i for i,r in enumerate(results) if r[0]==200)];driver.refresh()
        driver.command('claimTrip',number2,expected=409)
        driver.command('finishTrip',number,expected=409)
        driver.command('pickupStop',number,0)
        ref=driver.upload('HANDOVER');driver.command('attachPhotos',number,'HANDOVER',-1,[ref],True)
        driver.command('finishTrip',number);c.refresh();self.assertTrue(c.order(number)['delivered'])
        self.assertLess(c.snapshot['wallet']['held'],held_before)
        self.assertGreaterEqual(c.snapshot['wallet']['balance'],balance_before)
        after_delivery=c.snapshot['wallet']['balance']
        c.command('submitReview',number,[5,5],['Tốt','Tốt'])
        c.command('submitReview',number,[5,5],['Tốt','Tốt'],expected=409)
        ref=c.upload('COMPLAINT');c.command('attachPhotos',number,'COMPLAINT',-1,[ref],True)
        c.command('submitComplaint',number,0,'Kiểm thử hoàn tiền')
        admin=Client('0900000001');admin.command('resolveComplaint',number,0,True)
        c.refresh();self.assertEqual(c.order(number)['complaintStatus'],1)
        self.assertEqual(c.snapshot['wallet']['balance'],after_delivery+c.order(number)['refundAmount'])
        admin.command('resolveComplaint',number,0,True,expected=409)
        c.refresh();self.assertEqual(c.snapshot['wallet']['balance'],after_delivery+c.order(number)['refundAmount'])
        # Re-login on another device reads the exact same completed order.
        relogin=Client(c.phone);self.assertTrue(relogin.order(number)['delivered'])
    def test_11_insufficient_balance_and_concurrent_checkout(self):
        c=Client(register=True);c.command('add',10006,20000,'')
        tomorrow=datetime.datetime.now(ZoneInfo('Asia/Ho_Chi_Minh')).replace(hour=0,minute=0,second=0,microsecond=0)+datetime.timedelta(days=1)
        c.command('chooseDelivery',int(tomorrow.timestamp()*1000),'08:30 – 09:30')
        c.command('placeOrder',expected=409)
        c=Client(register=True);c.command('add',1,500,'')
        c.command('chooseDelivery',int(tomorrow.timestamp()*1000),'08:30 – 09:30')
        other=Client(c.phone)
        def checkout(client):return client.call('POST','/v1/commands',{'op':'placeOrder','args':[],'requestId':str(uuid.uuid4())})[0]
        with concurrent.futures.ThreadPoolExecutor() as pool: results=list(pool.map(checkout,[c,other]))
        self.assertEqual(sorted(results),[200,409])
    def _record_evidence(self,lines):
        log_path=os.environ.get('EVIDENCE_LOG',os.path.join(os.path.dirname(__file__),'..','..','docs','qa-evidence','integration-concurrency.log'))
        os.makedirs(os.path.dirname(os.path.abspath(log_path)),exist_ok=True)
        with open(log_path,'a',encoding='utf-8') as f:
            for line in lines: f.write(line+'\n')
    def _prepare_ready_order(self,customer):
        number=customer.checkout()
        time.sleep(16)
        customer.refresh();o=customer.order(number)
        shops={'Sạp Rau Cô Lan':'0900000002','Sạp Cá Anh Tư':'0900000003','Sạp Gà Bà Năm':'0900000004','Tiệm Gạo Hương Đồng':'0900000005','Sạp Gà Cô Hạnh':'0900000010','Sạp Cá Chú Sáu':'0900000011','Tiệm Gạo Chợ Mới':'0900000012'}
        for stop,shop in enumerate(dict.fromkeys(o['assignedShops'])):
            seller=Client(shops[shop]);seller.command('acceptStop',number,stop)
            seller.command('fillSampleMeasurements',number,stop)
            for line,owner in enumerate(o['assignedShops']):
                if owner==shop:
                    ref=seller.upload('SCALE');seller.command('attachPhotos',number,'SCALE',line,[ref],True)
            seller.command('prepareStop',number,stop)
        return number
    def test_12_concurrent_claim_trip_barrier_3x(self):
        import threading
        evidence=['[BUG-07 / TC-28] 2 drivers claimTrip same trip x3 (Barrier=2)']
        for run in range(1,4):
            c=Client(register=True);number=self._prepare_ready_order(c)
            d1,d2=Client('0900000007'),Client('0900000008')
            barrier=threading.Barrier(2)
            def claim(drv):
                barrier.wait(timeout=15)
                return drv.phone,drv.call('POST','/v1/commands',{'op':'claimTrip','args':[number],'requestId':str(uuid.uuid4())})[0]
            with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
                res=list(pool.map(claim,[d1,d2]))
            statuses=sorted(code for _,code in res)
            evidence.append(f'  Run {run}: order={number} results={res} sorted={statuses}')
            self.assertEqual(statuses,[200,409])
            winner=next(d for d,(p,code) in zip([d1,d2],res) if code==200)
            winner.refresh();winner.command('pickupStop',number,0)
            ref=winner.upload('HANDOVER');winner.command('attachPhotos',number,'HANDOVER',-1,[ref],True)
            winner.command('finishTrip',number)
        self._record_evidence(evidence)
    def test_13_concurrent_resolve_complaint_barrier_3x(self):
        import threading
        evidence=['[BUG-07 / TC-29] 2 admins resolveComplaint same complaint x3 (Barrier=2)']
        for run in range(1,4):
            c=Client(register=True);number=self._prepare_ready_order(c)
            d1=Client('0900000007');d1.command('claimTrip',number);d1.command('pickupStop',number,0)
            ref=d1.upload('HANDOVER');d1.command('attachPhotos',number,'HANDOVER',-1,[ref],True)
            d1.command('finishTrip',number);c.refresh()
            before_bal=c.snapshot['wallet']['balance']
            comp_ref=c.upload('COMPLAINT');c.command('attachPhotos',number,'COMPLAINT',-1,[comp_ref],True)
            c.command('submitComplaint',number,0,f'Concurrency refund run {run}')
            a1,a2=Client('0900000001'),Client('0900000001')
            barrier=threading.Barrier(2)
            def resolve(adm):
                barrier.wait(timeout=15)
                return adm.call('POST','/v1/commands',{'op':'resolveComplaint','args':[number,0,True],'requestId':str(uuid.uuid4())})[0]
            with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
                statuses=sorted(pool.map(resolve,[a1,a2]))
            c.refresh();after_bal=c.snapshot['wallet']['balance'];refund=c.order(number)['refundAmount']
            evidence.append(f'  Run {run}: order={number} statuses={statuses} before={before_bal} refund={refund} after={after_bal}')
            self.assertEqual(statuses,[200,409])
            self.assertEqual(after_bal,before_bal+refund)
        self._record_evidence(evidence)
    def test_14_concurrent_independent_place_order_barrier_3x(self):
        import threading
        evidence=['[BUG-07 / TC-30] 1 customer 2 independent placeOrder x3 (Barrier=2)']
        tomorrow=int((datetime.datetime.now(ZoneInfo('Asia/Ho_Chi_Minh')).replace(hour=0,minute=0,second=0,microsecond=0)+datetime.timedelta(days=1)).timestamp()*1000)
        for run in range(1,4):
            # Khách mới có 500.000đ; mỗi đơn 2.5kg Cá chẽm (~345.000đ, hold ~412k > 250k -> chỉ đủ 1 đơn!)
            c1=Client(register=True);c2=Client(c1.phone)
            bal_before=c1.snapshot['wallet']['balance']
            barrier=threading.Barrier(2)
            def place_independent(cli):
                batch=[
                    {'op':'add','args':[4,2500,'']},
                    {'op':'chooseDelivery','args':[tomorrow,'08:30 – 09:30']},
                    {'op':'placeOrder','args':[]},
                ]
                barrier.wait(timeout=15)
                return cli.call('POST','/v1/commands',{'op':'batch','args':[batch],'requestId':str(uuid.uuid4()),'cartBase':[]})[0]
            with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
                statuses=sorted(pool.map(place_independent,[c1,c2]))
            c1.refresh();bal_after=c1.snapshot['wallet']['balance'];held_after=c1.snapshot['wallet']['held']
            evidence.append(f'  Run {run}: customer={c1.phone} statuses={statuses} before={bal_before} after={bal_after} held={held_after}')
            self.assertEqual(statuses,[200,409])
            self.assertGreaterEqual(bal_after,0)
        self._record_evidence(evidence)
if __name__=='__main__':unittest.main(verbosity=2)
