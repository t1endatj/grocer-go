#!/usr/bin/env python3
"""GitHub issue regressions against the disposable grocergo-test API only."""
import datetime, unittest
from zoneinfo import ZoneInfo
from integration import Client, BASE
assert BASE == 'http://127.0.0.1:18088', 'Refusing to test production'

def day(offset=0):
    return (datetime.datetime.now(ZoneInfo('Asia/Ho_Chi_Minh'))+datetime.timedelta(days=offset)).date().isoformat()

class Issues(unittest.TestCase):
    def test_operational_evidence_is_admin_only(self):
        c=Client(register=True)
        for key in ['alerts','alertDetails','alertRecords']:
            self.assertNotIn(key,c.snapshot['admin'])
        self.assertEqual(c.snapshot['state'].get('payoutReceipts',[]),[])
        seller=Client('0900000002')
        self.assertNotIn('alertRecords',seller.snapshot['admin'])
        self.assertTrue(all(r['shop']=='Sạp Rau Cô Lan' for r in seller.snapshot['state'].get('payoutReceipts',[])))

    def test_new_account_has_no_seeded_order(self):
        c=Client(register=True)
        self.assertEqual(c.snapshot['state']['orders'],[])
        self.assertEqual(Client(c.phone).snapshot['state']['orders'],[])

    def test_admin_rejects_invalid_rules(self):
        import copy
        admin=Client('0900000001')
        for field,value in [('normal',101),('rotation',-1),('gap',0)]:
            bad=copy.deepcopy(admin.refresh()['admin']);bad[field]=value
            admin.command('admin.update',bad,expected=400)
        bad=copy.deepcopy(admin.refresh()['admin']);bad['areas'][0]['end']='00:00'
        admin.command('admin.update',bad,expected=400)

    def test_duplicate_scale_evidence_and_review_roundtrip(self):
        admin=Client('0900000001')
        alerts=admin.snapshot['admin'].get('alertRecords',[])
        matches=[a for a in alerts if a['id'].startswith('PHOTO:')]
        self.assertTrue(matches,'Run integration.py first to create identical scale photos on two orders')
        alert=matches[0];key=alert['id'];state=admin.snapshot['admin']
        details=state['alertDetails'][key]
        self.assertGreater(details['createdAt'],0);self.assertEqual(len(details['photos']),2)
        for photo in details['photos']:
            self.assertEqual(admin.call('GET',photo[len(BASE):])[0],200)
        state['alerts'][key]=True;details['note']='Đã đối chiếu ảnh gốc';details['reviewedAt']=int(datetime.datetime.now().timestamp()*1000)
        admin.command('admin.update',state)
        saved=Client('0900000001').snapshot['admin']
        self.assertTrue(saved['alerts'][key]);self.assertEqual(saved['alertDetails'][key]['note'],'Đã đối chiếu ảnh gốc')

    def test_profile_sync_and_isolation(self):
        c=Client(register=True);values=['Khách kiểm thử','test@example.com','2000-01-01','Khác','']
        c.command('saveCustomerProfile',values)
        self.assertEqual(Client(c.phone).snapshot['state']['customerProfiles'][c.phone],values)
        other=Client(register=True);self.assertNotIn(c.phone,other.snapshot['state']['customerProfiles'])
        c.command('saveCustomerProfile',['Tên','bad@','2000-01-01','Khác',''],expected=409)
    def test_avatar_ownership(self):
        c=Client(register=True);other=Client(register=True);photo=c.upload('AVATAR')
        c.command('saveCustomerProfile',['Khách','','','Chưa cung cấp',photo])
        other.command('saveCustomerProfile',['Khác','','','Chưa cung cấp',photo],expected=403)
        self.assertEqual(other.call('GET',photo[len(BASE):])[0],403)
    def test_daily_listing_price_isolation(self):
        seller=Client('0900000002');item=next(x for x in seller.snapshot['state']['listings'] if x['sellerId']=='S01')
        today=item.get('days',{}).get(day(),{}).get('price',item['price'])
        seller.command('saveListingFull',item['id'],item['name'],today+1000,item['department'],item['unit'],'Test brand','500 g',day(1),10000,1000)
        updated=next(x for x in Client('0900000002').snapshot['state']['listings'] if x['id']==item['id'])
        self.assertEqual(updated['days'][day()]['price'],today);self.assertEqual(updated['days'][day(1)]['price'],today+1000)
        customer=Client(register=True);customer.command('saveDailyListing',item['id'],day(),50000,True,10000,1000,expected=403)
        seller.command('saveDailyListing',item['id'],day(3),50000,True,10000,1000,expected=409)
    def test_product_upload_is_published_and_cannot_be_stolen(self):
        seller=Client('0900000002');photo=seller.upload('PRODUCT');seller.command('setListingPhoto',1,photo)
        customer=Client(register=True);self.assertEqual(customer.call('GET',photo[len(BASE):])[0],200)
        other=Client('0900000003');other.command('setListingPhoto',4,photo,expected=403)
    def test_full_seller_profile_and_public_images(self):
        seller=Client('0900000002');logo=seller.upload('AVATAR');cover=seller.upload('COVER')
        values=['Sạp Rau Cô Lan','Chợ Thảo Điền','12','0900000002','06:00–18:00','Rau quả tươi','Rau quả',logo,cover]
        seller.command('saveSellerProfile',values)
        c=Client(register=True);self.assertEqual(c.call('GET',logo[len(BASE):])[0],200);self.assertEqual(c.call('GET',cover[len(BASE):])[0],200)
        seller.command('saveSellerProfile',values[:3]+['bad']+values[4:],expected=400)
    def test_fish_modes_persist_and_small_fish_has_no_portions(self):
        seller=Client('0900000003')
        seller.command('configureFish',4,day(),{'kg':True,'large':False,'sizes':[500,800,0],'parts':[99000,100000,90000,150000]})
        listings=Client('0900000003').snapshot['state']['listings']
        variants=[x for x in listings if x['sellerId']=='S02' and x.get('fishFamily')=='Cá chẽm tươi']
        self.assertTrue(any(x.get('fishMode')=='whole' and x.get('fishGrams')==800 for x in variants))
        self.assertFalse(any(x.get('fishMode')=='portion' and x.get('days',{}).get(day(),{}).get('available') for x in variants))
    def test_driver_offline_state_is_per_driver(self):
        one=Client('0900000007');two=Client('0900000008')
        one.command('setDriverOnline',False);self.assertFalse(Client(one.phone).snapshot['state']['driverOnline'])
        self.assertTrue(two.refresh()['state'].get('driverOnline',True));one.command('setDriverOnline',True)

if __name__=='__main__': unittest.main(verbosity=2)
