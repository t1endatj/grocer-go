#!/usr/bin/env python3
"""Independent Round 4 QA Live HTTP + PostgreSQL Audit Script.
Tests R3-BUG-01..04, R3-BUG-08, TC-16 API, and Part D (cancel at all stages & snapshot inspection)
directly against the isolated real PostgreSQL backend at http://127.0.0.1:18088.
Does NOT fail fast on known bugs; records PASS/FAIL per probe with exact HTTP codes and raw JSON.
"""
import datetime, json, os, struct, sys, time, urllib.error, urllib.request, uuid, zlib
from zoneinfo import ZoneInfo

BASE = os.environ.get('TEST_URL', 'http://127.0.0.1:18088')
assert BASE.startswith('http://127.0.0.1:18088'), f'Refusing to run against non-test URL: {BASE}'

SHOPS = {
    'Sạp Rau Cô Lan': '0900000002',
    'Sạp Cá Anh Tư': '0900000003',
    'Sạp Gà Bà Năm': '0900000004',
    'Tiệm Gạo Hương Đồng': '0900000005',
    'Sạp Gà Cô Hạnh': '0900000010',
    'Sạp Cá Chú Sáu': '0900000011',
    'Tiệm Gạo Chợ Mới': '0900000012',
}

def chunk(kind, data):
    return struct.pack('!I', len(data)) + kind + data + struct.pack('!I', zlib.crc32(kind + data) & 0xffffffff)

PNG = (
    b'\x89PNG\r\n\x1a\n'
    + chunk(b'IHDR', struct.pack('!2I5B', 1, 1, 8, 2, 0, 0, 0))
    + chunk(b'IDAT', zlib.compress(b'\x00\xff\x00\x00'))
    + chunk(b'IEND', b'')
)

class Client:
    def __init__(self, phone=None, register=False, role='CUSTOMER'):
        self.token = None
        self.snapshot = {}
        self.phone = phone or ('09' + str(uuid.uuid4().int % 100000000).zfill(8))
        self.ip = 'qa4-' + uuid.uuid4().hex
        if phone or register:
            s, r = self.call('POST', '/v1/auth', {
                'phone': self.phone, 'otp': '123456', 'register': register,
                'role': role, 'name': 'QA4 ' + self.phone, 'detail': 'QA4'
            })
            assert s == 200, (phone, s, r)
            self.token = r['token']
            self.snapshot = r

    def call(self, method, path, body=None, raw=None, category=None):
        headers = {'Content-Type': 'application/json', 'CF-Connecting-IP': self.ip}
        if self.token:
            headers['Authorization'] = 'Bearer ' + self.token
        if category:
            headers['X-Image-Category'] = category
        data = raw if raw is not None else (json.dumps(body).encode('utf-8') if body is not None else None)
        try:
            with urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers, method=method), timeout=30) as r:
                raw_out = r.read()
                return r.status, (json.loads(raw_out) if 'json' in r.headers.get('Content-Type', '') else raw_out)
        except urllib.error.HTTPError as e:
            raw_out = e.read()
            try:
                return e.code, json.loads(raw_out)
            except Exception:
                return e.code, raw_out

    def refresh(self):
        s, r = self.call('GET', '/v1/state')
        assert s == 200, (s, r)
        self.snapshot = r
        return r

    def cmd(self, op, *args, extra=None):
        body = {
            'op': op,
            'args': list(args),
            'requestId': str(uuid.uuid4()),
            'adminVersion': self.snapshot.get('adminVersion', ''),
            'cartBase': self.snapshot.get('state', {}).get('cart', []),
        }
        if extra:
            body.update(extra)
        s, r = self.call('POST', '/v1/commands', body)
        if s == 200:
            self.snapshot = r
        return s, r

    def upload(self, category):
        s, r = self.call('POST', '/v1/media', raw=PNG, category=category)
        assert s == 200, (s, r)
        return r['url']

    def find_order(self, num):
        return next((o for o in self.snapshot['state']['orders'] if o['number'] == num), None)

def tomorrow_ms():
    t = datetime.datetime.now(ZoneInfo('Asia/Ho_Chi_Minh')).replace(
        hour=0, minute=0, second=0, microsecond=0
    ) + datetime.timedelta(days=1)
    return int(t.timestamp() * 1000)

lines = []
def log(msg):
    print(msg)
    lines.append(msg)

def main():
    log('=== Round 4 Independent QA Live HTTP + PostgreSQL 18.6 Audit ===')
    log(f'Timestamp: {datetime.datetime.now(ZoneInfo("Asia/Ho_Chi_Minh")).isoformat()}')
    log(f'Target: {BASE}')

    # 1. R3-BUG-01: Forbidden fields top-level, batch item top-level, and nested 2 levels
    log('\n--- [R3-BUG-01] Forbidden client fields (top-level vs batch item vs nested 2 levels) ---')
    c1 = Client(register=True)
    s_add, _ = c1.cmd('add', 1, 500, 'init')
    assert s_add == 200
    bal_before = c1.snapshot['wallet']['balance']
    for field in ['walletBalance', 'deliveryFee', 'commissionPercent', 'totalAmount']:
        s_top, r_top = c1.cmd('topUp', 50000, extra={field: 999999})
        s_b1, r_b1 = c1.cmd('batch', [{'op': 'setCartNote', 'args': [0, 'b1-' + field], field: 999999}])
        s_b2, r_b2 = c1.cmd('batch', [{'op': 'setCartNote', 'args': [0, 'b2-' + field], 'nested': {'lvl2': {field: 999999}}}])
        log(f'  field={field}: topLevel={s_top} (expect 400) | batchItemTop={s_b1} (expect 400) | batchItemNested2={s_b2} (expect 400)')
    c1.refresh()
    bal_after = c1.snapshot['wallet']['balance']
    s_valid_batch, _ = c1.cmd('batch', [
        {'op': 'setCartNote', 'args': [0, 'valid-batch']},
        {'op': 'setCartQuantity', 'args': [0, 1000]},
    ])
    log(f'  validBatch={s_valid_batch} (expect 200) | walletBefore={bal_before} walletAfter={bal_after}')

    # 2. R3-BUG-03: Seller reportOutOfStock while order is still PLACED
    log('\n--- [R3-BUG-03] Seller visibility and reportOutOfStock on PLACED order ---')
    c3 = Client(register=True)
    bal_c3_before = c3.snapshot['wallet']['balance']
    assert c3.cmd('add', 1, 500, 'note-placed')[0] == 200
    assert c3.cmd('chooseDelivery', tomorrow_ms(), '08:30 – 09:30')[0] == 200
    s_pl, r_pl = c3.cmd('placeOrder')
    assert s_pl == 200, r_pl
    num_placed = r_pl['result']
    o_placed = c3.find_order(num_placed)
    owner_shop = o_placed['assignedShops'][0]
    seller_placed = Client(SHOPS[owner_shop])
    seller_placed.refresh()
    sees_placed = seller_placed.find_order(num_placed) is not None
    s_oos_placed, r_oos_placed = seller_placed.cmd('reportOutOfStock', num_placed, 0, 0)
    c3.refresh()
    o_placed_after = c3.find_order(num_placed)
    log(f'  order=#{num_placed} shop={owner_shop} dispatchStarted={o_placed.get("dispatchStarted")}')
    log(f'  sellerSeesPlacedOrder={sees_placed} (expect False)')
    log(f'  seller reportOutOfStock on PLACED -> HTTP {s_oos_placed} (expect 409/404)')
    log(f'  after reportOutOfStock: cancelledLines={o_placed_after.get("cancelledLines")} walletBefore={bal_c3_before} walletAfter={c3.snapshot["wallet"]["balance"]}')

    # 3. Part D: Customer cancelOrder at PLACED (immediate full refund including ship)
    log('\n--- [Part D] Customer cancelOrder at PLACED ---')
    c_can_pl = Client(register=True)
    b0 = c_can_pl.snapshot['wallet']['balance']
    assert c_can_pl.cmd('add', 1, 500, 'cancel-placed')[0] == 200
    assert c_can_pl.cmd('chooseDelivery', tomorrow_ms(), '08:30 – 09:30')[0] == 200
    s_p, r_p = c_can_pl.cmd('placeOrder')
    assert s_p == 200
    num_cp = r_p['result']
    b_held = c_can_pl.snapshot['wallet']['balance']
    held_cp = c_can_pl.snapshot['wallet']['held']
    s_c, _ = c_can_pl.cmd('cancelOrder', num_cp)
    b_after = c_can_pl.snapshot['wallet']['balance']
    held_after = c_can_pl.snapshot['wallet']['held']
    log(f'  PLACED order=#{num_cp}: b0={b0} afterPlace={b_held} (held={held_cp}) -> cancelOrder={s_c} -> bAfter={b_after} (held={held_after})')

    # 4. R3-BUG-02 + R3-BUG-04 + TC-16 API + Part D (multi-shop order, PREPARING/READY/DISPATCHING)
    log('\n--- [R3-BUG-02 & R3-BUG-04 & TC-16 & Part D] Multi-shop order raw snapshot, state guards, cross-shop ops ---')
    c2 = Client(register=True)
    assert c2.cmd('add', 1, 500, 'SECRET_NOTE_SHOP_A')[0] == 200  # Sạp Rau Cô Lan
    assert c2.cmd('add', 4, 500, 'SECRET_NOTE_SHOP_B')[0] == 200  # Sạp Cá Anh Tư
    assert c2.cmd('chooseDelivery', tomorrow_ms(), '08:30 – 09:30')[0] == 200
    s_m, r_m = c2.cmd('placeOrder')
    assert s_m == 200, r_m
    num_multi = r_m['result']
    bal_multi_placed = c2.snapshot['wallet']['balance']
    held_multi_placed = c2.snapshot['wallet']['held']
    log(f'  Created 2-shop order=#{num_multi}: wallet={bal_multi_placed} held={held_multi_placed}; sleeping 16s for dispatch...')
    time.sleep(16)
    c2.refresh()
    o_multi = c2.find_order(num_multi)
    shops_in_order = list(dict.fromkeys(o_multi['assignedShops']))
    log(f'  Dispatched order=#{num_multi} assignedShops={o_multi["assignedShops"]} uniqueStops={shops_in_order}')

    # Customer cancelOrder while DISPATCHING (R3-BUG-04)
    s_can_disp, _ = c2.cmd('cancelOrder', num_multi)
    o_after_can_disp = c2.find_order(num_multi)
    log(f'  [R3-BUG-04] cancelOrder while DISPATCHING -> HTTP {s_can_disp} (expect 409) customerCancelled={o_after_can_disp.get("customerCancelled")} wallet={c2.snapshot["wallet"]["balance"]}')

    sA = Client(SHOPS[shops_in_order[0]])
    sB = Client(SHOPS[shops_in_order[1]])
    sA.refresh(); sB.refresh()

    # R4-NEW-01: attachPhotos(SCALE) when stop is PENDING (not ACCEPTED) -> 409 & JSON identical
    scaleA_pend_url = sA.upload('SCALE')
    before_pend_json = json.dumps(sA.find_order(num_multi), sort_keys=True, ensure_ascii=False)
    s_att_pend, _ = sA.cmd('attachPhotos', num_multi, 'SCALE', 0, [scaleA_pend_url], True)
    sA.refresh()
    o_after_pend = sA.find_order(num_multi)
    after_pend_json = json.dumps(o_after_pend, sort_keys=True, ensure_ascii=False)
    pend_identical = before_pend_json == after_pend_json
    log(f'  [R4-NEW-01] attachPhotos(SCALE) on PENDING stop -> HTTP {s_att_pend} (expect 409) scalePhotosAfter={o_after_pend.get("scalePhotos")} jsonIdentical={pend_identical}')
    assert s_att_pend == 409 and pend_identical, (s_att_pend, pend_identical)

    # TC-16 API: Seller B tries all 7 ops on Seller A stop 0
    scaleA_url = sA.upload('SCALE')
    scaleB_url = sB.upload('SCALE')
    t16 = {
        'acceptStop': sB.cmd('acceptStop', num_multi, 0)[0],
        'fillSampleMeasurements': sB.cmd('fillSampleMeasurements', num_multi, 0)[0],
        'updateWeight': sB.cmd('updateWeight', num_multi, 0, 0, 500)[0],
        'updateActualPrice': sB.cmd('updateActualPrice', num_multi, 0, 0, 20000)[0],
        'attachPhotos(SCALE)': sB.cmd('attachPhotos', num_multi, 'SCALE', 0, [scaleB_url], True)[0],
        'reportOutOfStock': sB.cmd('reportOutOfStock', num_multi, 0, 0)[0],
        'prepareStop': sB.cmd('prepareStop', num_multi, 0)[0],
    }
    log(f'  [TC-16 API] Seller B calling 7 ops on Seller A stop 0 -> {t16}')

    # Seller A accepts, weighs, prices, attaches scale photo, marks READY
    assert sA.cmd('acceptStop', num_multi, 0)[0] == 200
    # Customer cancelOrder while PREPARING (stop 0 ACCEPTED)
    s_can_prep, _ = c2.cmd('cancelOrder', num_multi)
    log(f'  [Part D] cancelOrder while PREPARING -> HTTP {s_can_prep} (expect 409) customerCancelled={c2.find_order(num_multi).get("customerCancelled")}')

    assert sA.cmd('fillSampleMeasurements', num_multi, 0)[0] == 200
    assert sA.cmd('attachPhotos', num_multi, 'SCALE', 0, [scaleA_url], True)[0] == 200
    assert sA.cmd('prepareStop', num_multi, 0)[0] == 200

    # R3-BUG-04 & R4-NEW-01: reportOutOfStock & attachPhotos(SCALE) on READY stop 0
    scaleA_url2 = sA.upload('SCALE')
    s_oos_ready, _ = sA.cmd('reportOutOfStock', num_multi, 0, 0)
    sA.refresh()
    before_ready_json = json.dumps(sA.find_order(num_multi), sort_keys=True, ensure_ascii=False)
    s_att_ready, _ = sA.cmd('attachPhotos', num_multi, 'SCALE', 0, [scaleA_url2], True)
    sA.refresh()
    o_sA = sA.find_order(num_multi)
    after_ready_json = json.dumps(o_sA, sort_keys=True, ensure_ascii=False)
    ready_identical = before_ready_json == after_ready_json
    log(f'  [R3-BUG-04] reportOutOfStock on READY -> HTTP {s_oos_ready} (expect 409) cancelledLines={o_sA.get("cancelledLines")}')
    log(f'  [R4-NEW-01] attachPhotos(SCALE) on READY -> HTTP {s_att_ready} (expect 409) scalePhotosAfter={o_sA.get("scalePhotos")} mutatedToUrl2={scaleA_url2 in str(o_sA.get("scalePhotos"))} jsonIdentical={ready_identical}')
    assert s_att_ready == 409 and ready_identical and o_sA['scalePhotos'][0] == scaleA_url, (s_att_ready, ready_identical, o_sA['scalePhotos'])

    # R3-BUG-02: Raw JSON snapshot inspection for Seller B (S02)
    sB.refresh()
    raw_sB_order = sB.find_order(num_multi)
    raw_sB_json = json.dumps(raw_sB_order, ensure_ascii=False)
    log('  [R3-BUG-02] Raw Seller B order JSON audit:')
    log(f'    customerPhone seen by S02: {raw_sB_order.get("customerPhone")} (expect absent/empty)')
    log(f'    customer address seen by S02: {raw_sB_order.get("address")} (leaks full delivery address)')
    log(f'    actualPrices seen by S02: {raw_sB_order.get("actualPrices")} (S01 price leaked at index 0)')
    log(f'    weights seen by S02: {raw_sB_order.get("weights")} (S01 weight leaked at index 0)')
    log(f'    scalePhotos seen by S02: {raw_sB_order.get("scalePhotos")} (S01 photo URL leaked at index 0)')
    log(f'    scalePhotoGroups seen by S02: {raw_sB_order.get("scalePhotoGroups")}')
    log(f'    SECRET_NOTE_SHOP_A in S02 raw JSON: {"SECRET_NOTE_SHOP_A" in raw_sB_json} (expect False)')
    log(f'    stops seen by S02: {raw_sB_order.get("stops")}')
    log(f'    order keys exposed to S02: {sorted(raw_sB_order.keys())}')

    # Seller B finishes stop 1 so order becomes READY (awaiting driver)
    assert sB.cmd('acceptStop', num_multi, 1)[0] == 200
    assert sB.cmd('fillSampleMeasurements', num_multi, 1)[0] == 200
    assert sB.cmd('attachPhotos', num_multi, 'SCALE', 1, [scaleB_url], True)[0] == 200
    assert sB.cmd('prepareStop', num_multi, 1)[0] == 200

    # Customer cancelOrder while READY
    s_can_ready, _ = c2.cmd('cancelOrder', num_multi)
    log(f'  [Part D] cancelOrder while READY -> HTTP {s_can_ready} (expect 409) customerCancelled={c2.find_order(num_multi).get("customerCancelled")}')

    # Driver visibility check (R3-BUG-02 + Part D)
    d1 = Client('0900000007')
    d2 = Client('0900000008')
    d1.refresh(); d2.refresh()
    assert d1.cmd('claimTrip', num_multi)[0] == 200
    d1.refresh(); d2.refresh()
    d1_sees = d1.find_order(num_multi) is not None
    d2_sees = d2.find_order(num_multi) is not None
    log(f'  [R3-BUG-02 Driver] After d1 claims #{num_multi}: d1Sees={d1_sees} (expect True) | d2Sees={d2_sees} (expect False)')

    # Finish trip -> DELIVERED snapshot audit for all 4 roles
    assert d1.cmd('pickupStop', num_multi, 0)[0] == 200
    assert d1.cmd('pickupStop', num_multi, 1)[0] == 200
    h_url = d1.upload('HANDOVER')
    assert d1.cmd('attachPhotos', num_multi, 'HANDOVER', -1, [h_url], True)[0] == 200
    assert d1.cmd('finishTrip', num_multi)[0] == 200
    c2.refresh(); sA.refresh(); sB.refresh(); d1.refresh()
    adm = Client('0900000001'); adm.refresh()
    log(f'  [Part D DELIVERED snapshot] customerSees={c2.find_order(num_multi) is not None} walletAfter={c2.snapshot["wallet"]["balance"]} held={c2.snapshot["wallet"]["held"]}')
    log(f'  [Part D DELIVERED snapshot] sA_sees={sA.find_order(num_multi) is not None} sB_sees={sB.find_order(num_multi) is not None} d1_sees={d1.find_order(num_multi) is not None} admin_sees={adm.find_order(num_multi) is not None}')

    # R4-NEW-01 after DELIVERED: attachPhotos(SCALE) must return 409 & keep JSON identical
    scaleA_deliv_url = sA.upload('SCALE')
    before_deliv_json = json.dumps(sA.find_order(num_multi), sort_keys=True, ensure_ascii=False)
    s_att_deliv, _ = sA.cmd('attachPhotos', num_multi, 'SCALE', 0, [scaleA_deliv_url], True)
    sA.refresh()
    after_deliv_json = json.dumps(sA.find_order(num_multi), sort_keys=True, ensure_ascii=False)
    deliv_identical = before_deliv_json == after_deliv_json
    log(f'  [R4-NEW-01] attachPhotos(SCALE) after DELIVERED -> HTTP {s_att_deliv} (expect 409) jsonIdentical={deliv_identical}')
    assert s_att_deliv == 409 and deliv_identical, (s_att_deliv, deliv_identical)

    # R4-NEW-02: Media download isolation (GET /v1/media/{id}) across all roles
    log('\n--- [R4-NEW-02] GET /v1/media/{id} role & per-stop isolation ---')
    other_cust = Client(register=True)
    p_scaleA = scaleA_url[len(BASE):]
    p_scaleB = scaleB_url[len(BASE):]
    p_handover = h_url[len(BASE):]

    comp_url = c2.upload('COMPLAINT')
    p_comp = comp_url[len(BASE):]
    assert c2.cmd('attachPhotos', num_multi, 'COMPLAINT', -1, [comp_url], True)[0] == 200
    # Before submitComplaint (complaintLine == -1): neither seller can download complaint photo
    s_comp_before_sA = sA.call('GET', p_comp)[0]
    s_comp_before_sB = sB.call('GET', p_comp)[0]
    assert c2.cmd('submitComplaint', num_multi, 0, 'QA4 complaint on shop A line 0')[0] == 200

    media_checks = {
        'sB_get_scaleA': (sB.call('GET', p_scaleA)[0], (403, 404)),
        'sA_get_scaleA': (sA.call('GET', p_scaleA)[0], (200,)),
        'sA_get_scaleB': (sA.call('GET', p_scaleB)[0], (403, 404)),
        'sB_get_scaleB': (sB.call('GET', p_scaleB)[0], (200,)),
        'c2_get_scaleA': (c2.call('GET', p_scaleA)[0], (200,)),
        'c2_get_scaleB': (c2.call('GET', p_scaleB)[0], (200,)),
        'otherCust_get_scaleA': (other_cust.call('GET', p_scaleA)[0], (403, 404)),
        'otherCust_get_scaleB': (other_cust.call('GET', p_scaleB)[0], (403, 404)),
        'adm_get_scaleA': (adm.call('GET', p_scaleA)[0], (200,)),
        'c2_get_handover': (c2.call('GET', p_handover)[0], (200,)),
        'd1_get_handover': (d1.call('GET', p_handover)[0], (200,)),
        'adm_get_handover': (adm.call('GET', p_handover)[0], (200,)),
        'sA_get_handover': (sA.call('GET', p_handover)[0], (403, 404)),
        'sB_get_handover': (sB.call('GET', p_handover)[0], (403, 404)),
        'd2_get_handover': (d2.call('GET', p_handover)[0], (403, 404)),
        'otherCust_get_handover': (other_cust.call('GET', p_handover)[0], (403, 404)),
        'sA_get_comp_before_submit': (s_comp_before_sA, (403, 404)),
        'sB_get_comp_before_submit': (s_comp_before_sB, (403, 404)),
        'c2_get_comp': (c2.call('GET', p_comp)[0], (200,)),
        'adm_get_comp': (adm.call('GET', p_comp)[0], (200,)),
        'sA_get_comp_line0': (sA.call('GET', p_comp)[0], (200,)),
        'sB_get_comp_line0': (sB.call('GET', p_comp)[0], (403, 404)),
        'd1_get_comp': (d1.call('GET', p_comp)[0], (403, 404)),
        'otherCust_get_comp': (other_cust.call('GET', p_comp)[0], (403, 404)),
    }
    for k, (actual, allowed_codes) in media_checks.items():
        log(f'  [R4-NEW-02] {k} -> HTTP {actual} (expect {allowed_codes})')
        assert actual in allowed_codes, f'{k}: got {actual}, expected {allowed_codes}'

    # 5. Part D: Multi-shop order where 1 stop is cancelled -> snapshot check
    log('\n--- [Part D] Order with 1 cancelled stop snapshot & wallet check ---')
    c_part = Client(register=True)
    b_start = c_part.snapshot['wallet']['balance']
    assert c_part.cmd('selectStockOption', 1)[0] == 200  # Cancel line if out of stock
    assert c_part.cmd('add', 1, 500, 'keep-shop-A')[0] == 200
    assert c_part.cmd('add', 4, 500, 'cancel-shop-B')[0] == 200
    assert c_part.cmd('chooseDelivery', tomorrow_ms(), '08:30 – 09:30')[0] == 200
    s_pc, r_pc = c_part.cmd('placeOrder')
    assert s_pc == 200
    num_part = r_pc['result']
    b_placed = c_part.snapshot['wallet']['balance']
    held_placed = c_part.snapshot['wallet']['held']
    time.sleep(16)
    c_part.refresh()
    o_part = c_part.find_order(num_part)
    shop_list = list(dict.fromkeys(o_part['assignedShops']))
    seller0 = Client(SHOPS[shop_list[0]])
    seller1 = Client(SHOPS[shop_list[1]])
    assert seller1.cmd('acceptStop', num_part, 1)[0] == 200
    assert seller1.cmd('reportOutOfStock', num_part, 1, 1)[0] == 200
    c_part.refresh(); seller0.refresh(); seller1.refresh()
    b_after_cancel_line = c_part.snapshot['wallet']['balance']
    held_after_cancel_line = c_part.snapshot['wallet']['held']
    log(f'  order=#{num_part} bStart={b_start} bPlaced={b_placed}(held={held_placed}) -> cancel stop 1 -> bAfter={b_after_cancel_line}(held={held_after_cancel_line})')
    o_part_after = c_part.find_order(num_part)
    log(f'  cancelledLines={o_part_after.get("cancelledLines")} stops={o_part_after.get("stops")}')
    log(f'  seller0Sees={seller0.find_order(num_part) is not None} seller1Sees={seller1.find_order(num_part) is not None}')

    # 6. R3-BUG-08: OTP demo check on backend
    log('\n--- [R3-BUG-08] Backend fixed OTP 123456 & DEMO_OTP_ENABLED check ---')
    s_h, r_h = Client().call('GET', '/health')
    s_ok_otp, _ = Client().call('POST', '/v1/auth', {'phone': '0900000000', 'otp': '123456'})
    s_bad_otp, _ = Client().call('POST', '/v1/auth', {'phone': '0900000000', 'otp': '000000'})
    log(f'  /health -> {s_h} {r_h}')
    log(f'  /v1/auth otp=123456 (no DEMO_OTP_ENABLED flag in Server.java) -> HTTP {s_ok_otp} (unconditionally accepted)')
    log(f'  /v1/auth otp=000000 -> HTTP {s_bad_otp} (expect 401)')

    out_path = os.environ.get(
        'QA4_API_LOG',
        os.path.join(os.path.dirname(__file__), '..', '..', 'docs', 'qa-evidence', 'round4-live-api-audit.log'),
    )
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines) + '\n')
    log(f'\nSaved live API audit log to: {os.path.abspath(out_path)}')

if __name__ == '__main__':
    main()
