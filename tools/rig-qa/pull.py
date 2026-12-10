import subprocess,sys,base64
D='/data/shared/ytf-critic/shots/layout/'
for f in sys.argv[1:]:
    n=int(subprocess.run(['python3','/home/sandbox/w/hx.py','Y',f"base64 -w0 {D}{f} | wc -c"],capture_output=True,text=True).stdout.split()[0])
    s=''
    for i in range(0,n,50000):
        s+=subprocess.run(['python3','/home/sandbox/w/hx.py','Y',f"base64 -w0 {D}{f} | cut -c{i+1}-{i+50000}"],capture_output=True,text=True).stdout.strip().replace('\n','')
    open('/downloads/'+f,'wb').write(base64.b64decode(s)); print(f,len(s)==n)
