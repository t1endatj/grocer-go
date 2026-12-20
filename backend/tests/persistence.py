#!/usr/bin/env python3
"""Verify restart persistence and restore a backup in the disposable test database."""
import pathlib,subprocess,time,sys
sys.path.insert(0,str(pathlib.Path(__file__).parent))
from integration import Client
root=pathlib.Path(__file__).resolve().parents[1]
compose=['docker','compose','-p','grocergo-test','-f',str(root/'compose.yml')]
c=Client(register=True);c.command('saveCustomerName','Persist after restart');c.command('topUp',50000)
before=c.snapshot['state']
subprocess.run(compose+['restart','api'],check=True,stdout=subprocess.DEVNULL)
for attempt in range(30):
    try:
        after=c.refresh()['state'];break
    except Exception:time.sleep(1)
else:raise RuntimeError('API did not restart')
assert before==after,'State changed after API restart'
subprocess.run(compose+['restart','db'],check=True,stdout=subprocess.DEVNULL)
for attempt in range(30):
    try:
        after=c.refresh()['state'];break
    except Exception:time.sleep(1)
else:raise RuntimeError('Database did not restart')
assert before==after,'State changed after PostgreSQL restart'
dump=subprocess.run(compose+['exec','-T','db','pg_dump','-U','grocergo','-d','grocergo','--format=custom'],stdout=subprocess.PIPE,check=True).stdout
subprocess.run(compose+['exec','-T','db','createdb','-U','grocergo','grocergo_restore_check'],check=True)
try:
    subprocess.run(compose+['exec','-T','db','pg_restore','-U','grocergo','-d','grocergo_restore_check'],input=dump,check=True)
    def count(database):return subprocess.check_output(compose+['exec','-T','db','psql','-U','grocergo','-d',database,'-Atc',"SELECT (SELECT count(*) FROM account_state),(SELECT count(*) FROM order_records),(SELECT count(*) FROM media),(SELECT md5(shared::text||admin::text) FROM domain_state)"]).strip()
    assert count('grocergo')==count('grocergo_restore_check'),'Restored database differs'
finally:subprocess.run(compose+['exec','-T','db','dropdb','-U','grocergo','grocergo_restore_check'],check=True)
print('PASS: API restart, PostgreSQL restart, backup restore and data checksums')
