#!/usr/bin/env python3
"""Generate the JVM domain source set from the Android source of truth."""
import argparse, pathlib, re, shutil
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('command',nargs='?',choices=['generate','help'])
args=parser.parse_args()
if args.command!='generate':
    parser.print_help();raise SystemExit(0)
root = pathlib.Path(__file__).resolve().parent.parent
out = root / 'backend/target/domain-src'
shutil.rmtree(out, ignore_errors=True)
def write(name, text):
    path = out / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding='utf-8')
base = root / 'app/src/main/java'
files = [p for p in (base/'com/example/grocergo/data').glob('*.java') if p.name != 'RemoteActions.java']
files += [base/('com/example/grocergo/'+p) for p in ['model/MarketData.java','util/Formatters.java','service/Money.java','service/SettlementService.java','service/ShippingCalculator.java','service/SubOrderService.java','service/OrderDispatchService.java','service/WalletComplaintService.java','service/ImageCategory.java']]
combined = ''
for p in files:
    text = p.read_text(encoding='utf-8'); combined += text
    write(str(p.relative_to(base)), text)
photos = (base/'com/example/grocergo/ui/common/OrderPhotos.java').read_text(encoding='utf-8')
photos = photos[photos.index('// Ảnh đồng hồ cân'):photos.index('// --- Tiện ích hiển thị')]
write('com/example/grocergo/ui/common/OrderPhotos.java','package com.example.grocergo.ui.common;\nimport java.util.*;\nimport com.example.grocergo.service.ImageCategory;\npublic final class OrderPhotos {\n'+photos+'}\n')
resources = {}
for kind, name in re.findall(r'R\.(\w+)\.(\w+)', combined): resources.setdefault(kind,set()).add(name)
write('com/example/grocergo/R.java','package com.example.grocergo; public final class R {\n'+'\n'.join('public static final class '+k+' {'+' '.join('public static final int '+n+'='+str(i+1)+';' for i,n in enumerate(sorted(v)))+'}' for k,v in resources.items())+'}')
write('android/content/SharedPreferences.java','''package android.content;
public interface SharedPreferences { String getString(String key,String fallback); Editor edit();
interface Editor { Editor putString(String key,String value); void apply(); } }''')
write('android/util/Log.java','''package android.util;
public final class Log { public static int w(String tag,String message,Throwable error) { throw new IllegalStateException(message,error); } }''')
write('com/example/grocergo/BuildConfig.java','''package com.example.grocergo;
public final class BuildConfig {
 public static final boolean DEBUG = false;
 public static final String API_BASE_URL = System.getenv().getOrDefault("PUBLIC_URL", "http://127.0.0.1:18088");
}''')
write('com/example/grocergo/data/RemoteActions.java','''package com.example.grocergo.data;
import org.json.*;
public final class RemoteActions {
 public static final String BASE = com.example.grocergo.BuildConfig.API_BASE_URL;
 public static boolean enabled(){return false;}
 public static void send(String name,Object... args){}
 public static void draft(String name,Object... args){}
 public static void admin(JSONObject state){}
}''')
