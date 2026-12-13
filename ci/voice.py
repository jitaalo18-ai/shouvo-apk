import subprocess as sp,time,re,xml.etree.ElementTree as ET
def adb(*a):
    return sp.check_output(["adb",*a],timeout=20)
def shot(name):
    open("emulator-results/"+name+".png","wb").write(adb("exec-out","screencap","-p"))
def tap(label):
    for _ in range(7):
        data=adb("exec-out","uiautomator","dump","/dev/tty")
        if b"</hierarchy>" not in data: continue
        root=ET.fromstring(data[:data.index(b"</hierarchy>")+12])
        for n in root.iter("node"):
            if n.get("text","").startswith(label):
                a,b,c,d=map(int,re.findall(r"[0-9]+",n.get("bounds")))
                print("Tapping",label,flush=True)
                adb("shell","input","tap",str((a+c)//2),str((b+d)//2))
                time.sleep(.6)
                return
    raise Exception("Missing "+label)
try:
    tap("Edited")
    time.sleep(3)
    shot("loaded")
    tap("Audio")
    tap("Voice")
    tap("Record")
    time.sleep(5)
    shot("active")
    tap("Stop")
    tap("Use take")
    time.sleep(2)
    shot("saved")
    files=adb("shell","run-as","com.videoeditor.app","find","files","-iname","*.m4a").decode().strip()
    print("Recording",files)
    assert files
    assert len(adb("exec-out","run-as","com.videoeditor.app","cat",files.splitlines()[0]))>200
finally:
    shot("final")
