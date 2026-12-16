"""Run independent frozen acceptance scenarios on a single isolated CI emulator."""
from __future__ import annotations
import argparse
import hashlib
import json
import shutil
import time
from pathlib import Path
try:
    from . import runtime_validation as rt
    from .product_contract import read_suite, digest, coverage
except ImportError:
    import runtime_validation as rt
    from product_contract import read_suite, digest, coverage

def execute_suite(suite,apk,output,android_factory=None):
    from pathlib import Path
    output=Path(output); output.mkdir(parents=True,exist_ok=False)
    apk=Path(apk)
    data={"engine":"ReaDroid Acceptance Suite","version":"3.0","status":"infrastructure_error","package":suite["package"],
          "contract_sha256":digest(suite),"apk_sha256":hashlib.sha256(apk.read_bytes()).hexdigest(),"cases":[]}
    start=time.monotonic()
    try:
        if android_factory is None:
            serial=rt.select_emulator()
            android_factory=lambda:rt.Android(serial,suite["package"],suite["activity"])
        for case in suite["cases"]:
            if time.monotonic()-start>390: break
            print("[REA] Cenário",case["id"],flush=True)
            a=android_factory()
            try:
                # The only data cleared belong to the newly built application on an isolated emulator.
                a.verify_emulator()
                a.install(apk)
                if b"Success" not in a.adb("shell","pm","clear",suite["package"],timeout=20):
                    raise rt.ValidationError("Não foi possível iniciar cenário com dados limpos.")
                result=rt.execute(a,case["plan"],apk,output/case["id"])
                data["cases"].append({"id":case["id"],**result})
            except Exception as exc:
                data["cases"].append({"id":case["id"],"status":"infrastructure_error","error":str(exc)[:300],"steps":[]})
        data["coverage"]=coverage(suite,data)
        data["status"]="passed" if all(r["status"]=="passed" for r in data["coverage"]) else "functional_or_infrastructure_failure"
        # This is the EXACT binary used for the emulator suite, not a separately compiled APK.
        if data["status"]=="passed":
            shutil.copyfile(apk,output/"tested.apk")
    finally:
        data["duration_seconds"]=round(time.monotonic()-start,2)
        (output/"report.json").write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
        lines=["READROID - Acceptance Suite 3.0","Estado: "+data["status"],"SHA256: "+data["apk_sha256"],"Contrato: "+data["contract_sha256"]]
        for r in coverage(suite,data): lines.append(f'[{r["status"]}] {r["id"]}: {r["description"]} — {r["passed_steps"]}/{r["planned_steps"]} passos')
        for c in data["cases"]:
            for row in c.get("steps",[]):
                if row.get("status")=="failed": lines.append(f'Falha {c["id"]}: {row["name"]}: {row.get("error","")}')
            if c.get("error"): lines.append(f'Erro {c["id"]}: {c["error"]}')
        lines+=["Lacunas: "+("; ".join(suite["gaps"]) or "Nenhuma declarada no âmbito."),"Limite: um emulador, casos explícitos; não equivalência total à origem."]
        (output/"report.txt").write_text("\n".join(lines)+"\n",encoding="utf-8")
    return data

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--apk",required=True,type=Path);p.add_argument("--suite",required=True,type=Path);p.add_argument("--output",required=True,type=Path);p.add_argument("--allow-emulator",action="store_true")
    args=p.parse_args()
    if not args.allow_emulator: p.error("Autorize o emulador isolado.")
    if not args.apk.is_file() or not 0<args.apk.stat().st_size<=250_000_000: p.error("APK inválido.")
    return 0 if execute_suite(read_suite(args.suite),args.apk,args.output)["status"]=="passed" else 1

if __name__=="__main__": raise SystemExit(main())
