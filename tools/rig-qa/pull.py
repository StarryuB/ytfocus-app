import subprocess,sys,base64
D='/work/shared/ytf-critic/shots/layout/'
for f in sys.argv[1:]:
    n=int(subprocess.run(['python3','hx.py','Y',f"base64 -w0 {D}{f} | wc -c"],capture_output=True,text=True).stdout.split()[0])
    s=''
    for i in range(0,n,50000):
        s+=subprocess.run(['python3','hx.py','Y',f"base64 -w0 {D}{f} | cut -c{i+1}-{i+50000}"],capture_output=True,text=True).stdout.strip().replace('\n','')
    open('./'+f,'wb').write(base64.b64decode(s)); print(f,len(s)==n)
