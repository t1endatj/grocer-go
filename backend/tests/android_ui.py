#!/usr/bin/env python3
"""Small adb UI driver for the dedicated GrocerGo test emulator."""
import argparse,pathlib,re,subprocess,time,xml.etree.ElementTree as E
ADB='/tmp/grocergo-android-sdk/platform-tools/adb'
def adb(*args):return subprocess.check_output([ADB,'-s','emulator-5586',*args],stderr=subprocess.STDOUT)
def nodes():
    for attempt in range(4):
        try:
            adb('shell','uiautomator','dump','/sdcard/grocergo-ui.xml')
            return list(E.fromstring(adb('shell','cat','/sdcard/grocergo-ui.xml')).iter('node'))
        except Exception:time.sleep(1)
    raise RuntimeError('Cannot inspect Android UI')
def tap(node):
    x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get('bounds')))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2));time.sleep(0.8)
def text(value):
    for n in nodes():
        if n.get('text')==value and n.get('enabled')=='true':tap(n);return
    raise AssertionError('UI text not found: '+value)
def entry(value,index=0):
    fields=[n for n in nodes() if n.get('class')=='android.widget.EditText']
    tap(fields[index]);adb('shell','input','text',value);adb('shell','input','keyevent','4');time.sleep(0.3)
def summary():
    print('\n'.join(n.get('text')+' '+n.get('bounds') for n in nodes() if n.get('text') or n.get('class')=='android.widget.EditText'))
def login(phone):
    entry(phone);text('Tiếp tục');time.sleep(2);entry('123456');text('Xác nhận');time.sleep(3);summary()
if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('command',nargs='?',choices=['list','login','tap','input']);p.add_argument('value',nargs='?');a=p.parse_args()
    if not a.command:p.print_help()
    elif a.command=='list':summary()
    elif a.command=='login':login(a.value)
    elif a.command=='tap':text(a.value);summary()
    elif a.command=='input':entry(a.value);summary()
