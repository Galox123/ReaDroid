import os,subprocess,re,time,json,hashlib,xml.etree.ElementTree as ET
from pathlib import Path
out=Path('proof');out.mkdir(exist_ok=True)
apk=Path('app/build/outputs/apk/debug/app-debug.apk')
pkg='pt.readroid.studio.a04'
def adb(*args):return subprocess.check_output(['adb',*map(str,args)],timeout=60)
def sh(*args):return adb('shell',*args).decode().strip()
def start():
 sh('am','force-stop',pkg);sh('am','start','-W','-n',pkg+'/pt.readroid.studio.MainActivity');time.sleep(1)
def snap(name):
 (out/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))
def ui():
 sh('uiautomator','dump','/sdcard/rea.xml')
 return ET.fromstring(adb('exec-out','cat','/sdcard/rea.xml'))
def find(s,click=False,part=False,external=False):
 for _ in range(5):
  tree=ui()
  for n in tree.iter('node'):
   t=n.get('text','')
   if (s in t if part else t==s) and (external or n.get('package')==pkg):
    if click:
     a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
     sh('input','tap',(a+c)//2,(b+d)//2);time.sleep(.6)
    return t
  time.sleep(.5)
 raise Exception('Missing '+s+' '+str([x.get('text') for x in tree.iter('node') if x.get('text')])[:700])
def tap(s):find(s,True)
def passed(msg):
 print('PASS',msg,flush=True)
 with (out/'checks.txt').open('a') as f:f.write(msg+'\n')
try:
 assert sh('getprop','ro.kernel.qemu')=='1'
 adb('install','-r',apk)
 sh('pm','clear',pkg)
 sh('logcat','-b','crash','-c')
 start();find('Importar APK');snap('home');passed('Standalone launch')
 tap('Aplicações instaladas');tap('Pesquisar aplicações');sh('input','text','readroid');time.sleep(.6);sh('input','keyevent','KEYCODE_BACK');time.sleep(.7);find(pkg,True);find('Exportar relatório');snap('analysis');passed('Installed app analysis')
 tap("Rever e criar APK");tap("Criar APK")
 filename=find("Downloads/Editado_",part=True).split("/")[-1]
 adb("pull","/sdcard/Download/"+filename,"edited.apk")
 import zipfile
 with zipfile.ZipFile(apk) as original,zipfile.ZipFile("edited.apk") as edited:
  dex=[n for n in original.namelist() if n.endswith(".dex")]
  assert dex and all(original.read(n)==edited.read(n) for n in dex)
 (out/"signature.txt").write_bytes(subprocess.check_output([os.environ["ANDROID_HOME"]+"/build-tools/35.0.0/apksigner","verify","--min-sdk-version","29","--verbose","edited.apk"]))
 passed("Independent apksigner verification and byte-identical DEX")
 assert "Success" in adb("install","edited.apk").decode()
 clone=pkg+".rdcopy"
 sh("am","start","-W","-n",clone+"/pt.readroid.studio.MainActivity");time.sleep(2)
 assert any(n.get("package")==clone and n.get("text")=="Importar APK" for n in ui().iter("node"))
 snap("clone")
 find("Definições",True,False,True)
 assert any(n.get("package")==clone and n.get("text")=="Tema escuro" for n in ui().iter("node"))
 passed("Variant installed alongside original, launched and opened Settings")
 start();find(pkg,True);tap("Copiar")
 tap("Copiar APK");filename=find("Downloads/Copia_",part=True).split("/")[-1]
 assert adb("exec-out","cat","/sdcard/Download/"+filename)==apk.read_bytes()
 passed("Byte-identical APK copy in Downloads")
 tap("OK");sh("input","swipe",520,1530,520,720,450);time.sleep(.8)
 tap("Gerar projeto ZIP");filename=find("Downloads/Projeto_",part=True).split("/")[-1]
 adb("pull","/sdcard/Download/"+filename,out/"project.zip")
 passed("Project ZIP exported")
 start();find(pkg,True);find("Exportar relatório")
 tap('Motor');find('Índice DEX');snap('motor');passed('DEX index opens')
 tap('Manifesto');find('android.permission.INTERNET',part=True);passed('Manifest permissions')
 tap('Exportar relatório');path=find('Downloads/ReaDroid_',part=True)
 name=path.split('/')[-1]
 raw=adb('exec-out','cat','/sdcard/Download/'+name)
 report=json.loads(raw.split(b'\n',1)[1])
 assert report['sha256']==hashlib.sha256(apk.read_bytes()).hexdigest() and report['package']==pkg and report['dex']>0
 d=report['deep'];assert d['dexRead']==report['dex'] and d['classes']>100 and 'Compose' in d['frameworks'] and 'pt.readroid.studio.MainActivity' in d['candidates'];passed('DEX tables and Compose detected')
 (out/'report.txt').write_bytes(raw)
 passed('Exported report verified against original APK SHA256')
 start();find(pkg);tap('Projetos');find(pkg);passed('Project survives process restart')
 tap('Definições');find('Tema escuro')
 def toggle():
  return next(n for n in ui().iter('node') if n.get('package')==pkg and n.get('checkable')=='true')
 n=toggle();assert n.get('checked')=='true'
 a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')));sh('input','tap',(a+c)//2,(b+d)//2);time.sleep(.6)
 assert toggle().get('checked')=='false';start();tap('Definições');assert toggle().get('checked')=='false';snap('settings');passed('Light theme persisted')
 find('Fornecedor ·',True,True);tap('OpenAI');find('api.openai.com',part=True);snap('provider');passed('Switch to OpenAI profile')
 def field(index,txt):
  n=[n for n in ui().iter("node") if n.get("class")=="android.widget.EditText"][index]
  a,b,c,d=map(int,re.findall(r'\d+',n.get("bounds")))
  sh("input","tap",(a+c)//2,(b+d)//2);time.sleep(.8)
  sh("input","text",txt);time.sleep(.4);sh("input","keyevent","KEYCODE_BACK");time.sleep(.7)
 def down():
  sh("input","swipe",520,1420,520,510,450);time.sleep(1)
 down()
 field(0,"samplemodel");down();field(-1,"synthetic123456");down()
 tap("Guardar e ativar");find("Perfil ativo",part=True)
 prefs=sh("run-as",pkg,"cat","shared_prefs/settings.xml")
 assert "secret.OpenAI" in prefs and "synthetic123456" not in prefs and "secret.NVIDIA" not in prefs
 start();tap("Definições");find("Ativo · OpenAI");down();find("Testar ligação");snap("encrypted")
 passed("Synthetic token encrypted, profile persists, test button available")
 tap("Remover chave");tap("Remover");find("Chave removida",part=True)
 assert "secret.OpenAI" not in sh("run-as",pkg,"cat","shared_prefs/settings.xml")
 passed("Remove saved key")
 tap('Início');find('Importar APK');snap('projects')
 adb('push',apk,'/sdcard/Download/AlphaSample.apk')
 sh('am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d','file:///sdcard/Download/AlphaSample.apk')
 time.sleep(2);tap('Importar APK');snap('picker')
 def external_click(needles):
  for n in ui().iter('node'):
   if any(x.lower() in (n.get('text','')+' '+n.get('content-desc','')).lower() for x in needles):
    a,b,c,d=map(int,re.findall(r'\d+',n.get('bounds')))
    sh('input','tap',(a+c)//2,(b+d)//2);time.sleep(1);return True
  return False
 if not external_click(['AlphaSample']):
  if not external_click(['Downloads']):
   external_click(['Show roots','Navigate up','Open navigation drawer'])
   external_click(['Downloads'])
  snap('downloads')
  find('AlphaSample',True,True,True)
 find('Exportar relatório');passed('Android file picker imports APK')
 start();find(pkg);assert len([n for n in ui().iter('node') if n.get('text')==pkg])==1;passed('Duplicate import deduplicated')
 import zipfile
 with zipfile.ZipFile(out/"project.zip") as z:
  spec=json.loads(z.read("app/src/main/assets/screens.json"))
  assert spec["sourceSHA256"]==report["sha256"]
  assert any(v["layout"]=="activity_demo" for v in spec["views"])
  z.extractall("preview")
 subprocess.run(["gradle","-p","preview","assembleDebug"],check=True,timeout=240)
 preview="pt.readroid.preview.p"+report["sha256"][:12]
 adb("install","-r","preview/app/build/outputs/apk/debug/app-debug.apk")
 sh("am","start","-W","-n",preview+"/.MainActivity")
 time.sleep(1)
 find("activity_demo",True,False,True)
 find("Amostra de reconstrução",False,False,True)
 find("Guardar preferência",True,False,True)
 snap("preview")
 assert any(n.get("checked")=="true" and n.get("package")==preview for n in ui().iter("node"))
 passed("Generated Android project builds, launches, recovers XML controls and toggles checkbox")
 (out/'verified').write_text(hashlib.sha256(apk.read_bytes()).hexdigest())
finally:
 snap('last')
 (out/'last.xml').write_bytes(ET.tostring(ui()))
 (out/'crash.txt').write_text(sh('logcat','-b','crash','-d','-t','80'))
