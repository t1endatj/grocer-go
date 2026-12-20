#!/usr/bin/env python3
"""Create a verified PostgreSQL custom-format backup for GrocerGo."""
import argparse, datetime, os, pathlib, subprocess, tempfile
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('command',nargs='?',choices=['backup','list','help'])
    args=parser.parse_args()
    if args.command in (None,'help'):parser.print_help();return
    folder=pathlib.Path(__file__).resolve().parent
    backups=folder/'backups';backups.mkdir(mode=0o700,exist_ok=True)
    if args.command=='list':
        for p in sorted(backups.glob('grocergo-*.dump')):print(p.name,p.stat().st_size)
        return
    compose=['docker','compose','-p','grocergo','-f',str(folder/'compose.yml'),'exec','-T','db']
    name='grocergo-'+datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')+'.dump'
    descriptor,temp=tempfile.mkstemp(prefix='.backup-',dir=backups)
    try:
        with os.fdopen(descriptor,'wb') as output:
            subprocess.run(compose+['pg_dump','-U','grocergo','-d','grocergo','--format=custom'],stdout=output,check=True)
            output.flush();os.fsync(output.fileno())
        with open(temp,'rb') as source:subprocess.run(compose+['pg_restore','--list'],stdin=source,stdout=subprocess.DEVNULL,check=True)
        target=backups/name;os.replace(temp,target)
        for old in sorted(backups.glob('grocergo-*.dump'))[:-14]:old.unlink()
        print('Backup verified:',target.name,target.stat().st_size,'bytes')
    finally:
        if os.path.exists(temp):os.unlink(temp)
if __name__=='__main__':main()
