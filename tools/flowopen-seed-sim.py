# Simulates FlowOpenTest.seededFailuresCloseExactlyWhatWasOpened with java.util.Random's LCG and FlowOpen.open (UdpNat.kt:66-73).
class R:
    def __init__(s,seed): s.s=(seed^0x5DEECE66D)&((1<<48)-1)
    def nxt(s,bits):
        s.s=(s.s*0x5DEECE66D+0xB)&((1<<48)-1)
        v=s.s>>(48-bits)
        return v-(1<<bits) if v>=(1<<(bits-1)) and bits==32 else v
    def nextInt(s,b):
        r=s.nxt(31); m=b-1
        if b&m==0: return (b*r)>>31
        u=r
        while True:
            r=u%b
            if u-r+m < (1<<31): return r
            u=s.nxt(31)
def run(seed):
    r=R(seed); live=0
    # open
    live+=1
    if r.nextInt(4)==0: live-=1; return live,None   # open threw: returns null, nothing to close
    # prepare
    if r.nextInt(3)==0: live-=1; return live,None   # prepare threw: FlowOpen closes s
    # start
    if r.nextInt(3)==0: live-=1; return live,None   # start threw: FlowOpen closes s
    return live,"flow"                              # success: resource stays open by design
old=0; new=0; first=None; succ=0
for seed in range(1,501):
    live,f=run(seed)
    if f: succ+=1
    if live!=0:
        old+=1
        if first is None: first=(seed,live,f)
    if live!=(1 if f else 0): new+=1
print("old assertion (live==0) fails on",old,"of 500 seeds; first",first)
print("successful opens",succ,"; corrected assertion (live==1 iff flow!=null) fails on",new)
