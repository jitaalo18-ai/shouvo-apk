import subprocess as sp, re, time, xml.etree.ElementTree as ET
def adb(*args):
    return sp.check_output(['adb', *args],text=True,timeout=45).strip()
def sh(cmd):
    return adb('shell',cmd)
def tap(label):
    for _ in range(4):
        root=ET.fromstring(device.dump_hierarchy())
        for n in root.iter('node'):
            if n.get('text','').lower()==label.lower():
                a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
                sh(f'input tap {(a+c)//2} {(b+d)//2}')
                time.sleep(1)
                return
    raise RuntimeError((label,[n.get('text') for n in root.iter('node')]))
def power(on,case):
    time.sleep(3)
    status=sh("dumpsys power")
    state=re.search(r'mWakefulness=(\w+)',status).group(1)
    print(case,state,flush=True)
    assert (state=='Awake')==on
    if not on:
        policy=sh('dumpsys window policy')
        print([l.strip() for l in policy.splitlines() if 'showing' in l.lower()])
        assert 'showing=true' in policy
def unlock():
    sh('input keyevent KEYCODE_WAKEUP')
    time.sleep(1)
    sh('wm dismiss-keyguard')
    time.sleep(1)
    sh('input text 567890; input keyevent 66')
    time.sleep(1)
    policy=sh("dumpsys window policy")
    print([line.strip() for line in policy.splitlines() if 'showing=' in line])
    assert 'showing=false' in policy or 'mShowingLockscreen=false' in policy
def level(p):
    sh(f'dumpsys battery set level {p}')
try:
    assert 'Success' in adb('install','-r','-g','Reserve30-v1.0.apk')
    print('APK installed',flush=True)
    sh('settings put system screen_off_timeout 600000')
    sh('dumpsys battery unplug')
    level(45)
    sh('wm dismiss-keyguard')
    print(sh('locksettings set-pin 567890'))
    print(sh('dpm set-active-admin bd.reserve.guard/.Admin'))
    launch=sh('am start -W -n bd.reserve.guard/.Home')
    print(launch,flush=True)
    assert 'Status: ok' in launch
    import uiautomator2
    device=uiautomator2.connect()
    device.jsonrpc.setConfigurator({'waitForIdleTimeout': 0, 'waitForSelectorTimeout': 0})
    tap('Start protection')
    tap('Start')
    assert 'bd.reserve.guard/.Watch' in sh('dumpsys activity services bd.reserve.guard')
    level(31)
    power(True,'31% above threshold')
    level(30)
    power(False,'30% lock')
    sh('dumpsys battery set ac 1')
    level(29)
    unlock()
    power(True,'manual recovery window')
    time.sleep(13)
    power(False,'re-lock while charging below threshold')
    unlock()
    sh('dumpsys battery unplug')
    power(False,'unplug at 29%')
    sh('dumpsys battery set ac 1')
    level(31)
    unlock()
    time.sleep(17)
    power(True,'recovered at 31%')
    sh('am start -W -n bd.reserve.guard/.Home')
    tap('Stop protection')
    level(25)
    power(True,'monitor stopped')
    print('PASS')
finally:
    print(sh('logcat -b crash -d')[-1500:])
    sh('dumpsys battery reset')

