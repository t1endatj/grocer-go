#!/usr/bin/env python3
"""Issues 70–75: catalog provenance, public assets and private driver profile persistence."""
import hashlib, unittest
from integration import Client, BASE
assert BASE=='http://127.0.0.1:18088','Refusing to test production'
class CatalogIssues(unittest.TestCase):
 def test_public_catalog_images_match_sources(self):
  c=Client();status,manifest=c.call('GET','/v1/catalog');self.assertEqual(status,200)
  self.assertEqual(len(manifest['products']),8);self.assertEqual(len(manifest['shops']),8)
  names=set()
  for item in manifest['products']+manifest['shops']:
   self.assertNotIn(item['asset'],names);names.add(item['asset'])
   status,data=c.call('GET','/v1/catalog/images/'+item['asset']);self.assertEqual(status,200)
   self.assertEqual(hashlib.sha256(data).hexdigest(),item['sha256'])
  for item in manifest['shops']:
   self.assertTrue(item['referenceOnly']);self.assertTrue(item['license']);self.assertTrue(item['author'])
  self.assertEqual(c.call('GET','/v1/catalog/images/not-found.jpg')[0],404)
  self.assertEqual(c.call('GET','/v1/catalog/images/..%2f..%2f.env')[0],404)
  self.assertEqual(c.call('POST','/v1/catalog',{})[0],405)
  self.assertEqual(c.call('GET','/v1/state')[0],401)
 def test_driver_avatar_roundtrip_legacy_and_ownership(self):
  one=Client('0900000007');two=Client('0900000008');customer=Client(register=True)
  original=one.snapshot['state']['driverProfile']
  self.assertGreaterEqual(len(original),3)
  photo=one.upload('AVATAR');values=['Tài xế kiểm thử','59X1-12345','Xe máy',photo]
  one.command('saveDriverProfile',values)
  self.assertEqual(Client(one.phone).snapshot['state']['driverProfile'],values)
  one.command('saveDriverProfile',values[:3])
  self.assertEqual(Client(one.phone).snapshot['state']['driverProfile'],values)
  self.assertNotEqual(Client(two.phone).snapshot['state']['driverProfile'],values)
  two.command('saveDriverProfile',values,expected=403)
  customer.command('saveDriverProfile',values,expected=403)
  one.command('saveDriverProfile',['','59X1-12345','Xe máy',''],expected=400)
  wrong=one.upload('HANDOVER')
  one.command('saveDriverProfile',values[:3]+[wrong],expected=403)
  self.assertEqual(two.call('GET',photo[len(BASE):])[0],403)
  self.assertEqual(Client().call('GET',photo[len(BASE):])[0],401)
  one.command('saveDriverProfile',original)
if __name__=='__main__':unittest.main(verbosity=2)
