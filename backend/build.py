#!/usr/bin/env python3
"""Build the shared Java domain and atomically stage an API artifact."""
import argparse,os,pathlib,shutil,subprocess,tempfile
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('command',nargs='?',choices=['build','help'])
    parser.add_argument('--stage',choices=['test','prod'],default='test')
    args=parser.parse_args()
    if args.command!='build':parser.print_help();return
    folder=pathlib.Path(__file__).resolve().parent
    subprocess.run(['python3',str(folder/'prepare.py'),'generate'],check=True)
    subprocess.run(['mvn','-q','-f',str(folder/'pom.xml'),'package'],check=True)
    runtime=folder/'runtime';runtime.mkdir(exist_ok=True)
    descriptor,temp=tempfile.mkstemp(prefix='.api-',dir=runtime);os.close(descriptor)
    try:
        shutil.copyfile(folder/'target/grocergo-api-1.0.0.jar',temp);os.chmod(temp,0o644)
        os.replace(temp,runtime/(args.stage+'.jar'))
    finally:
        if os.path.exists(temp):os.unlink(temp)
    print('API artifact staged:',args.stage)
if __name__=='__main__':main()
