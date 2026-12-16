"""ReaDroid runtime validation: bounded, explicit ADB UI contracts for authorized apps."""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import re
import statistics
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = re.compile(r"[A-Za-z_][\w]*(?:\.[A-Za-z_][\w]*)+")
ACTIVITY = re.compile(r"\.?[A-Za-z_][\w]*(?:\.[A-Za-z_][\w]*)*")
LABEL = re.compile(r"[A-Za-z0-9_-]{1,48}")
BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
SELECTORS = {"text", "contains", "description", "resource", "class", "checked", "checkable", "near_text"}
ACTIONS = {"launch", "restart", "assert", "assert_absent", "assert_app", "tap", "capture", "assert_darker", "back", "type"}
MAX_STEPS = 40
MAX_SECONDS = 420


class ValidationError(RuntimeError):
    pass


class SelectorFailure(ValidationError):
    """The expected element could not be located; not proof of an app defect."""


def strict_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Chave JSON repetida: {key}")
        result[key] = value
    return result


def read_plan(path):
    path = Path(path)
    if path.stat().st_size > 64_000:
        raise ValueError("Plano demasiado grande.")
    data = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=strict_object)
    return validate_plan(data)


def validate_plan(data):
    if not isinstance(data, dict) or set(data) != {"version", "package", "activity", "steps"} or type(data["version"]) is not int or data["version"] != 1:
        raise ValueError("Plano de versão 1 inválido.")
    if not isinstance(data["package"], str) or not PACKAGE.fullmatch(data["package"]):
        raise ValueError("Pacote Android inválido.")
    if not isinstance(data["activity"], str) or not ACTIVITY.fullmatch(data["activity"]):
        raise ValueError("Activity inválida.")
    # The component always uses package/activity; Java namespace can differ from applicationId.
    if not data["activity"].startswith(".") and "." not in data["activity"]:
        raise ValueError("Activity deve ser relativa ou totalmente qualificada.")
    steps = data["steps"]
    if not isinstance(steps, list) or not 1 <= len(steps) <= MAX_STEPS:
        raise ValueError("1 a 40 passos permitidos.")
    captures=set()
    for i, step in enumerate(steps, 1):
        if not isinstance(step, dict) or not isinstance(step.get("action"),str) or step["action"] not in ACTIONS:
            raise ValueError(f"Passo {i} inválido.")
        action=step["action"]
        required={"action","name"}
        if action in ("tap","assert","assert_absent"): required.add("selector")
        if action=="capture": required.add("capture")
        if action=="assert_darker": required.update(("baseline","min_delta"))
        if action=="type": required.add("text")
        if set(step)!=required or not isinstance(step["name"],str) or not 1<=len(step["name"])<=120:
            raise ValueError(f"Campos inválidos no passo {i}.")
        if action in ("tap","assert","assert_absent"):
            selector=step["selector"]
            if not isinstance(selector,dict) or not selector or not set(selector).issubset(SELECTORS):
                raise ValueError(f"Seletor inválido no passo {i}.")
            if "near_text" in selector and selector.get("checkable") is not True:
                raise ValueError("near_text exige um controlo checkable explícito.")
            for key, value in selector.items():
                if key in ("checked","checkable"):
                    if type(value) is not bool: raise ValueError("Seletor booleano inválido.")
                elif not isinstance(value,str) or not 1<=len(value)<=150:
                    raise ValueError("Seletor de texto inválido.")
        if action=="capture":
            cap=step["capture"]
            if not isinstance(cap,str) or not LABEL.fullmatch(cap) or cap in captures:
                raise ValueError("Nome de captura inválido ou repetido.")
            captures.add(cap)
        if action=="assert_darker":
            base=step["baseline"]
            if not isinstance(base,str) or base not in captures or type(step["min_delta"]) is not int or not 1<=step["min_delta"]<=255:
                raise ValueError("Comparação visual inválida.")
        if action=="type" and (not isinstance(step["text"],str) or not re.fullmatch(r"[A-Za-z0-9 ._-]{1,80}",step["text"])):
            raise ValueError("Apenas texto de teste ASCII simples; nenhum comando shell.")
    if steps[0]["action"]!="launch" or not any(s["action"] in ("assert","assert_absent","assert_darker","assert_app") for s in steps):
        raise ValueError("O plano deve começar por launch e incluir uma validação.")
    return data


def matches(node,selector,package):
    a=node.attrib
    if node.tag!="node" or a.get("package")!=package or a.get("enabled")=="false":
        return False
    mapping={"text":"text","description":"content-desc","resource":"resource-id","class":"class","checkable":"checkable","checked":"checked"}
    for key,value in selector.items():
        if key=="contains":
            if value.casefold() not in (a.get("text","")+" "+a.get("content-desc","")).casefold(): return False
        elif a.get(mapping[key],"")!=(str(value).lower() if isinstance(value,bool) else value):
            return False
    return True


def rectangle(node):
    m=BOUNDS.fullmatch(node.attrib.get("bounds",""))
    if not m: return None
    left,top,right,bottom=map(int,m.groups())
    if not 0<=left<right<=10000 or not 0<=top<bottom<=10000: return None
    return left,top,right,bottom


def center(node):
    box=rectangle(node)
    if box is None: return None
    left,top,right,bottom=box
    return ((left+right)//2,(top+bottom)//2)


def find_nodes(root,selector,package):
    if "near_text" not in selector:
        return [n for n in root.iter("node") if matches(n,selector,package)]
    # Select the unique nearest checkable control FIRST, irrespective of its checked
    # state. Only then assert the requested checked value. Never substitute a
    # farther radio button when the intended switch has the opposite state.
    label=selector["near_text"].casefold()
    labels={rectangle(n) for n in root.iter("node") if n.attrib.get("package")==package
            and label in (n.attrib.get("text","").casefold(),n.attrib.get("content-desc","").casefold())
            and rectangle(n) is not None}
    if len(labels)!=1: return []
    target=next(iter(labels))
    criteria={k:v for k,v in selector.items() if k not in ("near_text","checked")}
    lx,ly,rx,ry=target
    cx,cy=(lx+rx)/2,(ly+ry)/2
    height=ry-ly
    candidates={}
    for n in root.iter("node"):
        if not matches(n,criteria,package): continue
        box=rectangle(n)
        if box is None: continue
        x,y=center(n)
        distance=((x-cx)**2+(y-cy)**2)**.5
        if distance>max(64,min(300,height*4)): continue
        existing=candidates.get(box)
        if existing and existing[1].attrib.get("checked")!=n.attrib.get("checked"): return []
        candidates[box]=(distance,n)
    ranked=sorted(candidates.values(),key=lambda z:z[0])
    if not ranked or len(ranked)>1 and ranked[1][0]-ranked[0][0]<max(8,height*.3):
        return []
    selected=ranked[0][1]
    return [selected] if matches(selected,{k:v for k,v in selector.items() if k!="near_text"},package) else []


def ui_inventory(root,package):
    """Small app-only hierarchy evidence; never include other packages."""
    rows=[]
    for node in root.iter("node"):
        a=node.attrib
        if a.get("package")!=package: continue
        if not (a.get("text") or a.get("content-desc") or a.get("checkable")=="true" or a.get("clickable")=="true"): continue
        rows.append({k:a.get(k,"")[:160] for k in ("text","content-desc","class","resource-id","checked","checkable","clickable","bounds")})
        if len(rows)>=100: break
    return rows


def tap_target(root,nodes,package):
    parents={child:parent for parent in root.iter() for child in parent}
    targets=set()
    for node in nodes:
        chosen=node
        ancestor=node
        while ancestor is not None and ancestor.attrib.get("package")==package:
            if ancestor.attrib.get("clickable")=="true":
                chosen=ancestor; break
            ancestor=parents.get(ancestor)
        point=center(chosen)
        if point: targets.add(point)
    if len(targets)!=1:
        raise ValidationError(f"Seletor de toque ambíguo ou sem coordenadas ({len(targets)} alvos).")
    return targets.pop()


def luminance(png):
    # Pillow is installed in the emulator job only when visual assertions are used.
    from PIL import Image
    with Image.open(io.BytesIO(png)) as im:
        im=im.convert("L")
        w,h=im.size
        if w<100 or h<100 or w*h>20_000_000: raise ValidationError("Captura de ecrã inválida.")
        im=im.crop((int(w*.05),int(h*.12),int(w*.95),int(h*.82))).resize((64,64))
        return round(statistics.median(im.getdata()),1)


def parse_viewport(size,density):
    # Android can report both physical and override values. Prefer real override
    # if present, independent of exact output whitespace/device resolution.
    dimensions=re.findall(r'(?im)^\s*(Physical|Override)\s+size\s*:\s*(\d+)\s*x\s*(\d+)\s*$',size)
    densities=re.findall(r'(?im)^\s*(Physical|Override)\s+density\s*:\s*(\d+)\s*$',density)
    def prefer(rows):
        return next((row for row in rows if row[0].lower()=="override"),rows[-1] if rows else None)
    dim=prefer(dimensions);dpi=prefer(densities)
    result={"size_output":size.strip()[:180],"density_output":density.strip()[:180]}
    if not dim or not dpi or not 1<=int(dpi[1])<=2000:
        result["warning"]="Perfil não interpretado; execução e evidência continuam."
        return result
    width,height,d=int(dim[1]),int(dim[2]),int(dpi[1])
    result.update(width_px=width,height_px=height,density_dpi=d,width_dp=round(width*160/d,1),height_dp=round(height*160/d,1))
    if result["height_dp"]<700:
        result["warning"]="Altura inferior a 700 dp; podem existir controlos parcialmente cortados."
    return result


def crash_for_package(raw,package):
    """Keep only AndroidRuntime crash blocks explicitly identifying this APK."""
    if not isinstance(raw,(str,bytes)): return ""
    if isinstance(raw,bytes): raw=raw[-200000:].decode("utf-8","replace")
    blocks=[];current=[]
    for line in raw[-200000:].splitlines():
        if "AndroidRuntime:" not in line: continue
        line=line.split("AndroidRuntime:",1)[1].strip()
        if line.startswith("FATAL EXCEPTION"):
            if current: blocks.append(current)
            current=[]
        if current or line.startswith("FATAL EXCEPTION"): current.append(line[:1000])
    if current: blocks.append(current)
    identity=re.compile(r"^Process: "+re.escape(package)+r"(?:[:][A-Za-z0-9_]+)?, PID: [0-9]+$")
    matches=[b for b in blocks if any(identity.fullmatch(line) for line in b)]
    if not matches: return ""
    text="\n".join(matches[-1][:100])[:16000]
    return re.sub(r"(?i)(?:ghp_|github_pat_|nvapi-|sk-)[A-Za-z0-9_-]+","[OCULTADO]",text)


class Android:
    def __init__(self,serial,package,activity):
        if not re.fullmatch(r"emulator-\d{4,5}",serial):
            raise ValueError("A execução automatizada só permite emuladores Android isolados.")
        self.serial=serial
        self.package=package
        self.component=package+"/"+activity
        self.deadline=time.monotonic()+MAX_SECONDS
        self.last_hierarchy=None
        self.viewport=None

    def adb(self,*args,timeout=20,check=True):
        remaining=self.deadline-time.monotonic()
        if remaining<=0: raise ValidationError("Limite global de execução atingido.")
        try:
            result=subprocess.run(["adb","-s",self.serial,*args],capture_output=True,timeout=min(timeout,remaining))
        except subprocess.TimeoutExpired as exc:
            raise ValidationError("Comando ADB excedeu o tempo.") from exc
        if check and result.returncode:
            raise ValidationError("ADB falhou: "+result.stderr.decode("utf-8","replace")[-250:])
        return result.stdout

    def verify_emulator(self):
        if self.adb("shell","getprop","ro.kernel.qemu").strip()!=b"1":
            raise ValidationError("Dispositivo não confirmado como emulador.")
        if self.adb("shell","getprop","sys.boot_completed").strip()!=b"1":
            raise ValidationError("Emulador ainda não iniciou.")

    def install(self,apk):
        self.verify_emulator()
        # The AVD hardware profile is selected by CI. Record the actual viewport;
        # never fail an otherwise usable emulator because of a display override.
        size=self.adb("shell","wm","size",check=False).decode("utf-8","replace")
        density=self.adb("shell","wm","density",check=False).decode("utf-8","replace")
        self.viewport=parse_viewport(size,density)
        print("[REA] Perfil efetivo:",json.dumps(self.viewport,ensure_ascii=False),flush=True)
        result=self.adb("install","-r",str(apk),timeout=90).decode("utf-8","replace")
        if "Success" not in result: raise ValidationError("Instalação não confirmada.")

    def begin_case(self):
        # The only target is the verified, dedicated CI emulator.
        self.verify_emulator()
        self.adb("logcat","-b","crash","-c",timeout=8,check=False)

    def app_crash(self):
        return crash_for_package(self.adb("logcat","-b","crash","-d","-t","300",timeout=8,check=False),self.package)

    def launch(self,restart=False):
        if restart: self.adb("shell","am","force-stop",self.package)
        result=self.adb("shell","am","start","-W","-n",self.component,timeout=30).decode("utf-8","replace")
        if re.search(r"(?im)^(?:Error|Exception|Status: timeout)",result):
            raise ValidationError("Activity não abriu: "+result[-250:])

    def hierarchy(self):
        self.adb("shell","uiautomator","dump","/sdcard/readroid-ui.xml",timeout=10)
        raw=self.adb("exec-out","cat","/sdcard/readroid-ui.xml",timeout=8)
        if not raw or len(raw)>2_000_000: raise ValidationError("Hierarquia UI ausente ou demasiado grande.")
        self.last_hierarchy=ET.fromstring(raw)
        return self.last_hierarchy

    def locate(self,selector,tap=False,absent=False):
        until=min(self.deadline,time.monotonic()+25)
        last=""; valid=0; missing=0
        while time.monotonic()<until:
            try:
                root=self.hierarchy()
                if not any(n.attrib.get("package")==self.package for n in root.iter("node")):
                    raise ValidationError("O ecrã não contém a aplicação autorizada.")
                valid+=1
                nodes=find_nodes(root,selector,self.package)
                if absent:
                    missing=missing+1 if not nodes else 0
                    if missing>=2: return 0
                elif nodes:
                    if tap: return tap_target(root,nodes,self.package)
                    return len(nodes)
            except (ValidationError,ET.ParseError) as exc: last=str(exc)
            time.sleep(.5)
        if valid==0:
            raise ValidationError("Não foi possível obter UI válida da aplicação: "+last[:180])
        raise SelectorFailure(("Elemento ainda presente: " if absent else "Seletor não encontrado ou ambíguo: ")+json.dumps(selector,ensure_ascii=False)+" "+last[:180])

    def assert_app(self):
        end=min(self.deadline,time.monotonic()+25)
        while time.monotonic()<end:
            try:
                root=self.hierarchy()
                if any(n.attrib.get("package")==self.package and rectangle(n) is not None for n in root.iter("node")):
                    return
            except (ValidationError,ET.ParseError): pass
            time.sleep(.5)
        raise SelectorFailure("Não foi possível confirmar a interface do pacote autorizado no ecrã.")

    def screenshot(self):
        raw=self.adb("exec-out","screencap","-p",timeout=12)
        if not raw.startswith(b"\x89PNG\r\n\x1a\n") or len(raw)>20_000_000:
            raise ValidationError("Captura PNG inválida.")
        return raw

    def type_text(self,text):
        # Plan has already restricted characters to ASCII alphanumerics, space, dot, underscore and hyphen.
        self.adb("shell","input","text",text.replace(" ","%s"))


def execute(android,plan,apk,output):
    output=Path(output); output.mkdir(parents=True,exist_ok=False)
    report={"engine":"ReaDroid Runtime Validation","version":"2.13","package":plan["package"],
            "apk_sha256":hashlib.sha256(Path(apk).read_bytes()).hexdigest(),"status":"infrastructure_error","steps":[],
            "limitations":["Plano explícito, não cobertura exaustiva.","Apenas um emulador Android; sem validação do dispositivo físico."]}
    start=time.monotonic()
    captures={}
    try:
        android.install(apk)
        if hasattr(android,"begin_case"): android.begin_case()
        report["viewport"]=getattr(android,"viewport",None)
        for i,step in enumerate(plan["steps"],1):
            t=time.monotonic(); row={"step":i,"name":step["name"],"action":step["action"],"status":"running"}
            report["steps"].append(row)
            try:
                action=step["action"]
                if action in ("launch","restart"): android.launch(restart=action=="restart")
                elif action=="assert_app": android.assert_app()
                elif action in ("assert","assert_absent"): row["matches"]=android.locate(step["selector"],absent=action=="assert_absent")
                elif action=="tap":
                    x,y=android.locate(step["selector"],tap=True)
                    android.adb("shell","input","tap",str(x),str(y))
                elif action=="back": android.adb("shell","input","keyevent","KEYCODE_BACK")
                elif action=="type": android.type_text(step["text"])
                elif action=="capture":
                    png=android.screenshot(); captures[step["capture"]]=luminance(png)
                    row["median_luminance"]=captures[step["capture"]]
                    (output/(step["capture"]+".png")).write_bytes(png)
                elif action=="assert_darker":
                    png=android.screenshot(); current=luminance(png)
                    delta=round(captures[step["baseline"]]-current,1)
                    row.update(baseline_luminance=captures[step["baseline"]],median_luminance=current,delta=delta)
                    (output/(f"step_{i:02d}.png")).write_bytes(png)
                    if delta<step["min_delta"]: raise ValidationError(f"Ecrã não escureceu o suficiente: {delta} < {step['min_delta']}.")
                row["status"]="passed"
                print(f"[OK] {i}: {step['name']}",flush=True)
            except Exception as exc:
                row.update(status="failed",error=str(exc)[:500])
                print(f"[FALHA] {i}: {step['name']}: {row['error']}",flush=True)
                try: (output/"failure.png").write_bytes(android.screenshot())
                except Exception: pass
                report["status"]="selector_unresolved" if isinstance(exc,SelectorFailure) else "functional_failure"
                if hasattr(android,"app_crash"):
                    try:
                        crash=android.app_crash()
                        if isinstance(crash,str) and crash:
                            report["status"]="app_crash"
                            row["crash"]=crash
                            (output/"failure_crash.txt").write_text(crash+"\n",encoding="utf-8")
                    except Exception: pass
                root=getattr(android,"last_hierarchy",None)
                if root is not None:
                    inventory=ui_inventory(root,plan["package"])
                    (output/"failure_ui.json").write_text(json.dumps(inventory,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
                    row["visible_controls"]=[{"text":r["text"] or r["content-desc"],"class":r["class"],"checked":r["checked"],"bounds":r["bounds"]} for r in inventory if r["checkable"]=="true"][:12]
                break
            finally: row["duration_seconds"]=round(time.monotonic()-t,2)
        else: report["status"]="passed"
    except Exception as exc:
        report["error"]=str(exc)[:500]
    finally:
        report["duration_seconds"]=round(time.monotonic()-start,2)
        report["passed_steps"]=sum(x["status"]=="passed" for x in report["steps"])
        report["planned_steps"]=len(plan["steps"])
        report["not_run_steps"]=len(plan["steps"])-len(report["steps"])
        (output/"report.json").write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
        lines=["READROID - Runtime Validation 2.13","Estado: "+report["status"],"Pacote: "+report["package"],
               "APK SHA256: "+report["apk_sha256"],f"Passos aprovados: {report['passed_steps']}/{report['planned_steps']}",
               f"Passos não executados: {report['not_run_steps']}",f"Duração: {report['duration_seconds']} segundos",""]
        for row in report["steps"]:
            lines.append(f"[{row['status']}] {row['step']}. {row['name']} ({row['duration_seconds']}s)")
            if "error" in row: lines.append("  "+row["error"])
            if "crash" in row: lines.append("  Crash Android confirmado; consultar failure_crash.txt.")
            if "visible_controls" in row: lines.append("  Controlos checkable: "+json.dumps(row["visible_controls"],ensure_ascii=False))
            if "delta" in row: lines.append(f"  Luminosidade mediana: {row['baseline_luminance']} → {row['median_luminance']}; diferença {row['delta']}")
        if report.get("viewport"): lines.append("Perfil do ecrã: "+json.dumps(report["viewport"],ensure_ascii=False))
        if report.get("error"): lines.append("Erro de infraestrutura: "+report["error"])
        lines+=["","Limitações:"]+report["limitations"]
        (output/"report.txt").write_text("\n".join(lines)+"\n",encoding="utf-8")
    return report


def select_emulator():
    p=subprocess.run(["adb","devices"],capture_output=True,text=True,check=True,timeout=15)
    available=[line.split()[0] for line in p.stdout.splitlines() if re.fullmatch(r"emulator-\d{4,5}\s+device",line.strip())]
    if len(available)!=1: raise ValidationError("É necessário um único emulador Android ligado.")
    return available[0]


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk",required=True,type=Path)
    parser.add_argument("--plan",required=True,type=Path)
    parser.add_argument("--output",required=True,type=Path)
    parser.add_argument("--allow-emulator",action="store_true")
    args=parser.parse_args()
    if not args.allow_emulator: parser.error("Autorize a instalação e execução no emulador isolado.")
    plan=read_plan(args.plan)
    if not args.apk.is_file() or not 0<args.apk.stat().st_size<=250_000_000: parser.error("APK inválido.")
    android=Android(select_emulator(),plan["package"],plan["activity"])
    report=execute(android,plan,args.apk,args.output)
    return 0 if report["status"]=="passed" else 1


if __name__=="__main__":
    raise SystemExit(main())
