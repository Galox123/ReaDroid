"""ReaDroid 3.0: frozen, multi-requirement product contracts and traceability."""
from __future__ import annotations
import hashlib
import json
import os
import tempfile
import re
from pathlib import Path
try:
    from .runtime_validation import validate_plan, strict_object
except ImportError:
    from runtime_validation import validate_plan, strict_object

MAX_REQUIREMENTS=5
MAX_STEPS_TOTAL=90
KINDS={"interaction","navigation","persistence","appearance"}

def digest(value):
    return hashlib.sha256(json.dumps(value,ensure_ascii=False,sort_keys=True,separators=(",",":")).encode()).hexdigest()

def bounded_text(value,limit):
    if not isinstance(value,str) or not 1<=len(value)<=limit or not value.strip() or any(ord(x)<32 for x in value):
        raise ValueError("Texto inesperado, vazio ou demasiado longo.")
    return value

def evidence_catalog(summary):
    """Only numeric static indicators are sent; no source, strings, APK or asset."""
    if not summary: return {}
    result={"manifest_components":len(summary.get("manifest",{}).get("components") or []),
            "resource_layouts":summary.get("observed_resource_layouts",0),
            "resource_navigation_edges":summary.get("resource_navigation_edges",0)}
    for key,item in summary.get("source_evidence",{}).get("indicators",{}).items():
        if re.fullmatch(r"[a-z_]{1,60}",key) and isinstance(item,dict) and type(item.get("files")) is int:
            result[key]=item["files"]
    return {k:v for k,v in result.items() if isinstance(v,int) and v>0}

def validate_requirements(spec,evidence):
    if not isinstance(spec,dict) or set(spec)!={"requirements","gaps"}: raise ValueError("Especificação inválida.")
    reqs=spec["requirements"]; gaps=spec["gaps"]
    if not isinstance(reqs,list) or not 1<=len(reqs)<=MAX_REQUIREMENTS or not isinstance(gaps,list) or len(gaps)>12:
        raise ValueError("Limite de requisitos ou lacunas.")
    for i,r in enumerate(reqs,1):
        if not isinstance(r,dict) or set(r)!={"id","description","kind","evidence"} or r["id"]!=f"R{i:02d}" or r["kind"] not in KINDS:
            raise ValueError("Requisito inválido.")
        bounded_text(r["description"],360)
        if not isinstance(r["evidence"],list) or len(r["evidence"])>8 or any(not isinstance(x,str) or x not in evidence for x in r["evidence"]) or len(set(r["evidence"]))!=len(r["evidence"]):
            raise ValueError("Evidência não observada.")
    if len({r["description"].casefold() for r in reqs})!=len(reqs): raise ValueError("Requisito duplicado.")
    for gap in gaps: bounded_text(gap,360)
    return spec

def validate_behavior(plan,kind):
    validate_plan(plan)
    steps=plan["steps"]
    if not 4<=len(steps)<=32 or len({s["name"] for s in steps})!=len(steps):
        raise ValueError("Cada cenário deve ter 4–32 passos com nomes únicos.")
    if any(s["action"]=="launch" for s in steps[1:]): raise ValueError("Usar restart após launch.")
    if any("near_text" in s.get("selector",{}) or "contains" in s.get("selector",{}) for s in steps):
        raise ValueError("Usar seletores de identidade diretos e inequívocos.")
    actions=[s["action"] for s in steps]
    if "tap" not in actions: raise ValueError("Não basta abrir a aplicação.")
    for s in steps:
        if s["action"] in ("assert","assert_absent","tap") and not any(k in s["selector"] for k in ("description","text","resource")):
            raise ValueError("Seletor sem identidade.")
    if not any(s["action"] in ("assert","assert_absent","assert_darker") for s in steps[actions.index("tap")+1:]):
        raise ValueError("Falta resultado observável após uma ação.")
    if kind=="appearance":
        if not any(s["action"]=="assert_darker" for s in steps): raise ValueError("A aparência requer uma medição visual.")
    if kind=="persistence":
        for i,s in enumerate(steps):
            if s["action"]!="restart": continue
            for j,before in enumerate(steps[:i]):
                if before["action"] not in ("assert","assert_absent"): continue
                selector=before["selector"]
                if before["action"]=="assert_absent":
                    after=dict(action="assert",selector=selector)
                elif type(selector.get("checked")) is bool:
                    after=dict(action="assert",selector=dict(selector,checked=not selector["checked"]))
                else:
                    after=dict(action="assert_absent",selector=selector)
                for k,changed in enumerate(steps[j+1:i],j+1):
                    if changed["action"]==after["action"] and changed.get("selector")==after["selector"] and any(x["action"]=="tap" for x in steps[j+1:k]) and any(x["action"]==after["action"] and x.get("selector")==after["selector"] for x in steps[i+1:]):
                        return plan
        raise ValueError("Falta mudança observável antes do restart e prova do mesmo estado depois.")
    return plan

def validate_suite(suite):
    if not isinstance(suite,dict) or set(suite)!={"version","package","activity","goal","evidence","requirements","gaps","cases"} or type(suite["version"]) is not int or suite["version"]!=1:
        raise ValueError("Suite inválida.")
    bounded_text(suite["goal"],6000)
    ev=suite["evidence"]
    if not isinstance(ev,dict) or len(ev)>96 or any(not isinstance(k,str) or not re.fullmatch(r"[a-z_]{1,60}",k) or type(v) is not int or v<1 for k,v in ev.items()): raise ValueError("Catálogo de evidência inválido.")
    reqs=validate_requirements({"requirements":suite["requirements"],"gaps":suite["gaps"]},ev)["requirements"]
    cases=suite["cases"]
    if not isinstance(cases,list) or len(cases)!=len(reqs): raise ValueError("Cada requisito exige um contrato.")
    total=0
    for case,r in zip(cases,reqs):
        if not isinstance(case,dict) or set(case)!={"id","plan"} or case["id"]!=r["id"]: raise ValueError("Caso sem requisito correspondente.")
        p=validate_behavior(case["plan"],r["kind"])
        if p["package"]!=suite["package"] or p["activity"]!=suite["activity"]: raise ValueError("Pacote ou activity divergente.")
        total+=len(p["steps"])
    if total>MAX_STEPS_TOTAL: raise ValueError("Suite excede 90 passos; declarar requisitos não abrangidos como lacunas.")
    return suite

def read_suite(path):
    p=Path(path)
    if p.stat().st_size>150_000: raise ValueError("Suite demasiado grande.")
    return validate_suite(json.loads(p.read_text(encoding="utf-8"),object_pairs_hook=strict_object))

def model_document(raw):
    """Parse one complete unambiguous JSON document; never guess missing data.

    Accept a single Markdown fence, explicitly recognisable short prose wrappers,
    and identical repeated JSON documents. Reject contradictory or partial data,
    duplicate keys, and unbounded output. Disk contracts remain strictly parsed.
    """
    if not isinstance(raw,str) or not raw.strip() or len(raw)>24000:
        raise ValueError("Resposta demasiado extensa ou inválida.")
    raw=raw.strip().lstrip("\ufeff").strip()
    # Recognise only a short conventional introductory line, not arbitrary instructions.
    raw=re.sub(r"(?i)^(?:here is (?:the |your )?(?:json|response|plan|contract)|json|resposta(?: em json)?|aqui está (?:o json|o plano|a resposta))\s*:\s*", "",raw,count=1)
    fenced=raw.startswith("```")
    if fenced:
        m=re.fullmatch(r"```(?:json)?[ \t]*\r?\n([\s\S]*?)\r?\n```[ \t]*(?:\r?\n(?:REA_DONE|END_OF_JSON))?",raw,re.I)
        if not m: raise ValueError("Bloco JSON incompleto ou conteúdo exterior não reconhecido.")
        raw=m.group(1).strip()
    def reject_constant(value):
        raise ValueError("Constante JSON não permitida: "+value)
    decoder=json.JSONDecoder(object_pairs_hook=strict_object,parse_constant=reject_constant)
    value,end=decoder.raw_decode(raw)
    if not isinstance(value,(dict,list)):
        raise ValueError("Esperado um objeto ou array JSON.")
    tail=raw[end:].strip()
    repeats=0
    while tail.startswith(("{","[")):
        duplicate,end=decoder.raw_decode(tail)
        if json.dumps(duplicate,sort_keys=True,ensure_ascii=False)!=json.dumps(value,sort_keys=True,ensure_ascii=False):
            raise ValueError("Documentos JSON contraditórios: resposta ambígua.")
        repeats+=1
        if repeats>2: raise ValueError("Demasiados documentos repetidos.")
        tail=tail[end:].strip()
    if tail and not re.fullmatch(r"(?i)(?:REA_DONE|END_OF_JSON|fim do json|end of json|done|concluído|concluido)[.!]?",tail):
        raise ValueError("Conteúdo adicional após o JSON; devolver somente um objeto completo.")
    return value


def ask_json(prompt,validate,ask=None,kind="product_spec",progress=print):
    from .incremental_v210 import RemoteFailure
    if ask is None:
        from .incremental_v210 import request_model
        def ask(prompt,event):
            return request_model(prompt,kind,event,wire=event["wire"])
    reason=""
    network_retry=False
    for attempt in range(3):
        try:
            event={"wire":"schema" if attempt==0 else "lines"}
            raw=ask(prompt+("\nCorrect this exact validation error: "+reason+"\nReturn one complete JSON object, not a JSON string or duplicate sections." if reason else ""),event)
            data=model_document(raw)
            if kind=="product_steps" and isinstance(data,dict) and set(data)=={"steps"}:
                data=data["steps"]
            return validate(data)
        except RemoteFailure as exc:
            # One retry within the same three-call budget, only for known transient
            # transport failures. No retry on authentication, quota or rate limit.
            if not exc.retryable or network_retry or attempt==2:
                raise
            network_retry=True
            progress("[REA] Rede temporariamente indisponível; uma única nova tentativa.")
            import time
            time.sleep(2)
        except (ValueError,RecursionError) as exc:
            reason=str(exc)[:240]
            progress(f"[REA] Planeamento: resposta {attempt+1}/3 recusada ({reason}).")
    raise ValueError("Planeamento recusado após três respostas: "+reason)

def create_suite(project,goal,summary=None,ask=None,progress=print,checkpoint=None):
    from .runtime_plan import create_smoke_plan
    smoke,_=create_smoke_plan(project)
    bounded_text(goal,6000)
    ev=evidence_catalog(summary)
    context={"version":1,"package":smoke["package"],"activity":smoke["activity"],"goal":goal,"evidence":ev}
    checkpoint=Path(checkpoint) if checkpoint is not None else None
    stored_cases=[]
    if checkpoint is not None and checkpoint.exists():
        if checkpoint.is_symlink() or not checkpoint.is_file() or checkpoint.stat().st_size>150_000:
            raise ValueError("Checkpoint de planeamento inválido.")
        stored=json.loads(checkpoint.read_text(encoding="utf-8"),object_pairs_hook=strict_object)
        if not isinstance(stored,dict) or set(stored)!={"context","spec","cases","digest"}:
            raise ValueError("Checkpoint de planeamento inválido.")
        payload={k:stored[k] for k in ("context","spec","cases")}
        if stored["context"]!=context or stored["digest"]!=digest(payload):
            raise ValueError("Checkpoint de planeamento divergente; não substituir.")
        spec=validate_requirements(stored["spec"],ev)
        stored_cases=stored["cases"]
        if not isinstance(stored_cases,list) or len(stored_cases)>len(spec["requirements"]):
            raise ValueError("Casos guardados inválidos.")
        progress(f"[REA] Planeamento retomado: {len(stored_cases)}/{len(spec['requirements'])} cenários guardados.")
    else:
        spec=ask_json(
            "Define an independent Android product scope for the exact user goal. Return one direct JSON object, no prose or nested JSON string. "
            'Format: {"requirements":[{"id":"R01","description":"specific behavior","kind":"interaction|navigation|persistence|appearance","evidence":["observed_key"]}],"gaps":["explicit goal portions outside scope"]}. '
            "Use 1 to 5 distinct concrete requirements, sequential IDs R01 etc, no generic launch/smoke items. "
            "Cover the entire explicit goal or put every excluded/uncertain part in gaps. Do NOT infer behavior from static indicators; evidence references are context only. "
            "For appearance use appearance only for a measurable light/dark change. No account access, network dependencies or permissions. "
            "Do not copy proprietary design/assets. Goal: "+json.dumps(goal,ensure_ascii=False)+"\nObserved static indicator counts: "+json.dumps(ev),
            lambda s:validate_requirements(s,ev),ask,kind="product_spec",progress=progress)

    def save_checkpoint(cases):
        if checkpoint is None: return
        payload={"context":context,"spec":spec,"cases":cases}
        content=json.dumps(dict(payload,digest=digest(payload)),ensure_ascii=False,indent=2)+"\n"
        fd,name=tempfile.mkstemp(prefix=".planning_",dir=checkpoint.parent)
        temp=Path(name)
        try:
            with os.fdopen(fd,"w",encoding="utf-8") as file:
                file.write(content)
            temp.replace(checkpoint)
        finally:
            temp.unlink(missing_ok=True)
    if not stored_cases: save_checkpoint([])
    suite={"version":1,"package":smoke["package"],"activity":smoke["activity"],"goal":goal,"evidence":ev,**spec,"cases":[]}
    budget=MAX_STEPS_TOTAL
    for i,r in enumerate(spec["requirements"]):
        progress(f'[REA] Contrato {r["id"]}: {r["description"]}')
        cap=min(32,budget//(len(spec["requirements"])-i))
        def verify(steps):
            if not isinstance(steps,list) or len(steps)>cap: raise ValueError("Limite de passos do cenário.")
            return validate_behavior({**{k:smoke[k] for k in ("version","package","activity")},"steps":steps},r["kind"])
        if i<len(stored_cases):
            case=stored_cases[i]
            if not isinstance(case,dict) or set(case)!={"id","plan"} or case["id"]!=r["id"] or not isinstance(case["plan"],dict):
                raise ValueError("Caso guardado não corresponde ao requisito.")
            plan=verify(case["plan"].get("steps"))
            if plan!=case["plan"]:
                raise ValueError("Identidade do cenário guardado divergente.")
        else:
            plan=ask_json(
                "Create an acceptance test BEFORE implementation for this independent product. Return one direct JSON object containing the key \"steps\" and its array of step objects, not code. "
                f"4 to {cap} steps. Each case starts on a fresh install with no saved data. First launch then assert_app. "
                'Step schemas: {"action":"launch|restart|assert_app|back","name":"unique name"}; '
                '{"action":"tap|assert|assert_absent","name":"unique name","selector":{"text":"exact label"}}; '
                'selector can use exact description or resource, optionally checked/checkable booleans. '
                '{"action":"type","name":"unique name","text":"Fictional 123"}; '
                '{"action":"capture","name":"unique name","capture":"baseline"}; '
                '{"action":"assert_darker","name":"unique name","baseline":"baseline","min_delta":30}. '
                "Use unique accessible control labels, ASCII fictional input, action then independent observable assertions. For persistence assert initial absence or check state, change it, assert the change, restart and assert the unchanged result. "
                "For appearance capture light screen and compare dark screen. Include all preconditions such as adding sample records. Do not expect preseeded values. "
                "No external services or proprietary UI. Specify meaningful behavior, not a shallow label check. "
                "Product scope: "+json.dumps(spec["requirements"],ensure_ascii=False)+"\nTarget requirement: "+json.dumps(r,ensure_ascii=False),
                verify,ask,kind="product_steps",progress=progress)
        suite["cases"].append({"id":r["id"],"plan":plan})
        budget-=len(plan["steps"])
        if i>=len(stored_cases): save_checkpoint(suite["cases"])
        progress(f"[REA] Cenários aceites: {i+1}/{len(spec['requirements'])}; {MAX_STEPS_TOTAL-budget} passos.")
    return validate_suite(suite)

def implementation_goal(suite):
    # The acceptance tests remain independent, outside the mutable project.
    return ("Implement a new independent Android product with visually original design. "
            "All specified requirements and scenarios must work together, with actual state transitions and persistent data where required. "
            "No preseeded test values, fake states, special-case test labels, copied proprietary assets, new permissions or unlisted dependencies. "
            "Prefer Android platform SharedPreferences/private files for local persistence; existing Gradle dependencies only. "
            "Use exact accessibility labels on interactive controls, real visible result nodes, responsive scrolling and keyboard-safe layout. "
            "The immutable product scope and acceptance cases were created before implementation: "+
            json.dumps(suite,ensure_ascii=False,separators=(",",":")))

def coverage(suite,report):
    """Confirm exact test identity, action sequence and result, not a success string."""
    rows=[]
    report=report if isinstance(report,dict) else {}
    reported=report.get("cases",[])
    if not isinstance(reported,list): reported=[]
    for req,case in zip(suite["requirements"],suite["cases"]):
        expected=case["plan"]["steps"]
        hits=[r for r in reported if isinstance(r,dict) and r.get("id")==case["id"]]
        result=hits[0] if len(hits)==1 else {}
        steps=result.get("steps",[])
        if not isinstance(steps,list): steps=[]
        exact=bool(steps) and len(steps)<=len(expected) and all(isinstance(a,dict) and a.get("step")==i and a.get("name")==b["name"] and a.get("action")==b["action"] for i,(a,b) in enumerate(zip(steps,expected),1))
        n=sum(a["status"]=="passed" for a in steps if isinstance(a,dict) and "status" in a) if exact else 0
        ok=exact and n==len(expected) and result.get("status")=="passed" and isinstance(report.get("apk_sha256"),str) and bool(re.fullmatch(r"[0-9a-f]{64}",report["apk_sha256"])) and result.get("apk_sha256")==report["apk_sha256"]
        rows.append({"id":req["id"],"description":req["description"],"status":"passed" if ok else "failed" if exact else "not_verified","passed_steps":n,"planned_steps":len(expected)})
    return rows
