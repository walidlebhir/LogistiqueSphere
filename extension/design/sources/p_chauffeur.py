from common import *

css = BASE_CSS + f"""
body{{width:1440px;background:linear-gradient(160deg,{NAVY} 0%,#13294B 60%,#1B3A66 100%);padding:60px 70px 70px;position:relative;overflow:hidden}}
body:after{{content:"";position:absolute;inset:0;background-image:radial-gradient(rgba(255,255,255,.06) 1px,transparent 1px);background-size:22px 22px;pointer-events:none}}
.hd{{display:flex;justify-content:space-between;align-items:flex-end;color:#fff;margin-bottom:46px;position:relative;z-index:1}}
.hd h1{{font-size:38px;font-weight:800;letter-spacing:-1px;margin-top:16px}}
.hd p{{color:#94A3B8;font-size:16px;margin-top:8px;max-width:620px;line-height:1.5}}
.phones{{display:flex;justify-content:space-between;position:relative;z-index:1}}
.ph-w{{display:flex;flex-direction:column;align-items:center;gap:22px}}
.ph-w .cap{{color:#fff;text-align:center}} .ph-w .cap b{{font-size:17px}} .ph-w .cap div{{color:#94A3B8;font-size:13.5px;margin-top:4px}}
.phone{{width:390px;height:820px;background:#0A0F1A;border-radius:54px;padding:12px;box-shadow:0 40px 80px rgba(0,0,0,.45),inset 0 0 0 2px #2A3447}}
.scr{{width:100%;height:100%;background:#F4F6FA;border-radius:43px;overflow:hidden;position:relative;display:flex;flex-direction:column}}
.sb{{height:46px;display:flex;justify-content:space-between;align-items:center;padding:0 28px;font-weight:700;font-size:14px}}
.notch{{position:absolute;top:10px;left:50%;transform:translateX(-50%);width:110px;height:30px;background:#0A0F1A;border-radius:20px}}
.tabbar{{margin-top:auto;height:78px;background:#fff;border-top:1px solid #E7EBF2;display:flex;justify-content:space-around;align-items:flex-start;padding-top:12px;font-size:10.5px;color:#94A3B8;font-weight:600}}
.tabbar div{{display:flex;flex-direction:column;align-items:center;gap:4px}}
.tabbar .on{{color:{ORANGE}}}
.m-card{{background:#fff;border-radius:18px;padding:14px;border:1px solid #E7EBF2}}
"""

def sb(dark=False):
    col = "#fff" if dark else "#0F172A"
    return f'<div class="notch"></div><div class="sb" style="color:{col}"><span>9:41</span><span style="display:flex;gap:6px;align-items:center">{icon("wifioff",15,col)}<span style="width:24px;height:11px;border:1.5px solid {col};border-radius:3px;display:inline-block;position:relative"><i style="position:absolute;inset:1.5px;right:6px;background:{col};border-radius:1px"></i></span></span></div>'

def tabbar(active):
    return '<div class="tabbar">' + "".join(f'<div class="{"on" if n==active else ""}">{icon(ic,22)}{n}</div>' for n, ic in
        [("Accueil","home"),("Missions","route"),("Scanner","scan"),("Caisse","wallet"),("Profil","users")]) + '</div>'

offline = f'<div style="background:#FEF3C7;color:#92400E;font-size:12px;font-weight:600;padding:8px 16px;display:flex;gap:8px;align-items:center">{icon("wifioff",14)}Hors connexion · 3 scans en attente de synchronisation</div>'

# Phone 1 — Ma journée
missions = [("check", "#16A34A", "Collecte · Aïn Sebaâ", "3 colis · ShopMaroc", "Terminée", "b-green"),
            ("check", "#16A34A", "Livraison · Maarif", "LS-004790 · 1 colis", "Terminée", "b-green"),
            ("truck", ORANGE, "Livraison · Gauthier", "LS-004812 · 2 colis · COD 96 MAD", "En cours", "b-orange"),
            ("pin", "#94A3B8", "Livraison · Racine", "LS-004833 · 1 colis", "14:30–15:30", "b-gray"),
            ("pin", "#94A3B8", "Retour · Agence Casa", "LS-004655 · 1 colis", "16:00", "b-gray")]
ml = "".join(f'''<div style="display:flex;gap:12px;align-items:center;padding:11px 0;border-bottom:1px solid #F1F4F8">
<div style="width:34px;height:34px;border-radius:10px;background:{c}1F;color:{c};display:grid;place-items:center;flex-shrink:0">{icon(ic,16,sw=2.2)}</div>
<div style="flex:1;min-width:0"><b style="font-size:13px">{t}</b><div class="muted" style="font-size:11.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">{d}</div></div><span class="badge {b}" style="font-size:10.5px;padding:3px 8px">{s}</span></div>''' for ic, c, t, d, s, b in missions)
p1 = f'''<div class="scr"><div style="background:{NAVY};color:#fff;padding-bottom:70px;position:relative">{sb(True)}
<div style="padding:8px 22px 0;display:flex;justify-content:space-between;align-items:center"><div><div style="color:#94A3B8;font-size:13px">Bonjour,</div><b style="font-size:21px">Youssef 👋</b></div>{avatar("YA",0,44)}</div>
<div style="margin:18px 22px 0;display:flex;align-items:center;gap:10px;background:rgba(255,255,255,.08);border-radius:14px;padding:10px 12px;font-size:12.5px">
<span style="width:9px;height:9px;border-radius:50%;background:#22C55E;box-shadow:0 0 0 4px rgba(34,197,94,.25)"></span>En service depuis 07:52 · Renault Master<span style="margin-left:auto;color:{ORANGE};font-weight:700">Pause</span></div></div>
<div style="margin:-52px 16px 0;position:relative" class="m-card"><div style="display:flex;justify-content:space-between;align-items:center"><b>Tournée T-CASA-07</b><span class="muted" style="font-size:12px">13 / 18 arrêts</span></div>
<div class="bar" style="margin:10px 0 12px"><i style="width:72%"></i></div>
<div style="display:grid;grid-template-columns:repeat(3,1fr);text-align:center;gap:6px">''' + "".join(
    f'<div style="background:#F4F6FA;border-radius:10px;padding:8px 4px"><b style="font-size:16px">{v}</b><div class="muted" style="font-size:10.5px">{l}</div></div>' for v, l in [("42 km", "parcourus"), ("410", "MAD COD"), ("0", "incident")]) + f'''</div></div>
<div style="padding:16px 20px 0;flex:1"><div style="display:flex;justify-content:space-between;align-items:center"><b style="font-size:15px">Missions du jour</b><span style="color:{ORANGE};font-size:12.5px;font-weight:600">Voir la carte</span></div>{ml}</div>
{tabbar("Accueil")}</div>'''

# Phone 2 — Navigation / mission en cours
road = f'''<svg viewBox="0 0 366 330" width="100%" style="display:block">
<rect width="366" height="330" fill="#E6EDF5"/>
<rect x="20" y="30" width="80" height="70" rx="8" fill="#D9E3EF"/><rect x="130" y="20" width="100" height="80" rx="8" fill="#D9E3EF"/><rect x="260" y="40" width="90" height="100" rx="8" fill="#D3EAD9"/>
<rect x="20" y="160" width="90" height="120" rx="8" fill="#D9E3EF"/><rect x="250" y="190" width="100" height="100" rx="8" fill="#D9E3EF"/>
<path d="M0 130 L366 120" stroke="#fff" stroke-width="18"/><path d="M180 0 L170 330" stroke="#fff" stroke-width="18"/><path d="M0 300 L366 290" stroke="#fff" stroke-width="10"/><path d="M120 0 L120 330" stroke="#fff" stroke-width="7"/>
<path d="M175 300 L178 128 L300 122" stroke="{ORANGE}" stroke-width="7" fill="none" stroke-linecap="round" stroke-linejoin="round"/>
<circle cx="175" cy="290" r="18" fill="#2563EB" opacity=".2"/><circle cx="175" cy="290" r="9" fill="#2563EB" stroke="#fff" stroke-width="3"/>
<g transform="translate(286 86)"><path d="M14 34 C14 34 0 20 0 12 A14 14 0 0 1 28 12 C28 20 14 34 14 34Z" fill="{NAVY}"/><circle cx="14" cy="12" r="5" fill="{ORANGE}"/></g></svg>'''
p2 = f'''<div class="scr">{sb()}{offline}
<div style="position:relative">{road}
<div style="position:absolute;top:12px;left:14px;right:14px;background:{NAVY};color:#fff;border-radius:16px;padding:12px 14px;display:flex;gap:12px;align-items:center">
<div style="width:40px;height:40px;border-radius:12px;background:{ORANGE};display:grid;place-items:center">{icon("arrow",22,"#fff",2.4)}</div><div><b style="font-size:17px">350 m</b><div style="font-size:12px;color:#CBD5E1">puis à droite · Bd Moulay Youssef</div></div></div></div>
<div style="margin:-26px 12px 0;position:relative" class="m-card"><div style="display:flex;justify-content:space-between;align-items:center"><span class="badge b-orange">Livraison · arrêt 14</span><span class="ref">LS-2026-004812</span></div>
<b style="font-size:17px;display:block;margin-top:10px">Mme Kenza Idrissi</b><div class="muted" style="font-size:13px;margin-top:2px">24 rue Jean Jaurès, Gauthier · 3e étage</div>
<div style="display:flex;gap:8px;margin:12px 0"><span class="chip">{icon("box",14)}2 colis</span><span class="chip">{icon("wallet",14)}COD 96</span><span class="chip">{icon("clock",14)}3 min</span></div>
<div style="background:#F4F6FA;border-radius:12px;padding:10px 12px;font-size:12.5px;color:#475569">« Sonner à l'interphone 3B, laisser au gardien si absent. »</div>
<div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:12px"><a class="btn btn-w" style="justify-content:center">{icon("phone",16)}Appeler</a><a class="btn btn-w" style="justify-content:center">{icon("alert",16)}Problème</a></div>
<a class="btn btn-o" style="width:100%;justify-content:center;margin-top:8px;padding:14px">{icon("scan",18)}Scanner et livrer</a></div>
{tabbar("Missions")}</div>'''

# Phone 3 — Preuve de livraison
sig = f'<svg viewBox="0 0 300 90" width="100%" height="90"><path d="M20 60 C40 20 60 20 60 50 S80 80 100 40 S130 10 140 50 C150 80 170 30 190 45 S230 70 250 40 L280 35" stroke="{NAVY}" stroke-width="3" fill="none" stroke-linecap="round"/></svg>'
p3 = f'''<div class="scr">{sb()}
<div style="padding:4px 18px 10px;display:flex;align-items:center;gap:10px"><span style="transform:rotate(180deg);display:inline-flex">{icon("arrow",22)}</span><b style="font-size:17px">Preuve de livraison</b><span class="ref" style="margin-left:auto;font-size:11px">LS-004812</span></div>
<div style="padding:0 14px;display:grid;gap:10px">
<div class="m-card"><div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px"><b style="font-size:13.5px">Colis scannés</b><span class="badge b-green">2 / 2</span></div>''' + "".join(
    f'<div style="display:flex;justify-content:space-between;font-size:12.5px;padding:5px 0"><span class="ref" style="font-size:12px">{c}</span><span style="color:#16A34A;display:flex;gap:4px;align-items:center">{icon("check",14,sw=2.6)}Scanné</span></div>' for c in ["PKG-004812-01", "PKG-004812-02"]) + f'''</div>
<div class="m-card"><b style="font-size:13.5px">Code OTP du destinataire</b><div style="display:flex;gap:8px;margin-top:10px">''' + "".join(
    f'<div style="flex:1;height:46px;border-radius:12px;border:1.5px solid {"#F26B1D" if i==3 else "#E2E8F0"};display:grid;place-items:center;font-size:20px;font-weight:800">{d}</div>' for i, d in enumerate("4 8 2 ".split(" ")[:3] + [""])) + f'''</div></div>
<div class="m-card"><div style="display:flex;justify-content:space-between"><b style="font-size:13.5px">Signature</b><span class="muted" style="font-size:12px">Effacer</span></div>
<div style="border:1.5px dashed #CBD5E1;border-radius:12px;margin-top:8px;background:#FAFBFD">{sig}</div></div>
<div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
<div class="m-card" style="display:flex;flex-direction:column;align-items:center;gap:6px;padding:16px"><div style="width:42px;height:42px;border-radius:12px;background:#DBEAFE;color:#2563EB;display:grid;place-items:center">{icon("camera",20)}</div><b style="font-size:12.5px">Photo ajoutée</b></div>
<div class="m-card" style="display:flex;flex-direction:column;align-items:center;gap:6px;padding:16px;border-color:{ORANGE};background:#FFF8F3"><div style="width:42px;height:42px;border-radius:12px;background:#FFEDD5;color:{ORANGE};display:grid;place-items:center">{icon("wallet",20)}</div><b style="font-size:12.5px">COD 96,00 MAD</b></div></div>
<a class="btn" style="background:#16A34A;color:#fff;justify-content:center;padding:15px;border-radius:14px;font-size:15px">{icon("check",18,"#fff",2.6)}Confirmer la livraison</a>
<div class="muted" style="text-align:center;font-size:11.5px">Enregistré sur le téléphone · envoi automatique au retour du réseau</div></div>
{tabbar("Scanner")}</div>'''

html = f'''<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><style>{css}</style></head><body>
<div class="hd"><div>{logo(True,36)}<h1>LogiSphere Driver · application chauffeur</h1><p>Missions du jour, navigation, scans et preuve de livraison. Tout fonctionne hors connexion : les actions sont synchronisées dès le retour du réseau.</p></div>
<div style="display:flex;gap:10px"><span class="badge" style="background:rgba(255,255,255,.1);color:#fff;padding:8px 14px">iOS · Android</span><span class="badge" style="background:{ORANGE};color:#fff;padding:8px 14px">Mode hors connexion</span></div></div>
<div class="phones">
<div class="ph-w"><div class="phone">{p1}</div><div class="cap"><b>1 · Ma journée</b><div>Service, véhicule, tournée et missions</div></div></div>
<div class="ph-w" style="margin-top:40px"><div class="phone">{p2}</div><div class="cap"><b>2 · Mission en cours</b><div>Itinéraire, consignes, appel et signalement</div></div></div>
<div class="ph-w"><div class="phone">{p3}</div><div class="cap"><b>3 · Preuve de livraison</b><div>Scan, code OTP, signature, photo et COD</div></div></div>
</div></body></html>'''
open("/home/user/design/out/05_chauffeur_mobile.html", "w").write(html)
