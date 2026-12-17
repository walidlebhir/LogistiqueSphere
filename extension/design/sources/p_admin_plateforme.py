from common import *

nav = ["Plateforme", ("Vue d'ensemble", "home"), ("Transporteurs", "truck", "214"), ("Conformité KYC", "shield", "9"), ("Offres à valider", "tag", "6"),
       ("Clients", "users"), "Revenus", ("Abonnements", "layers"), ("Commissions", "wallet"), ("Règlements", "card"), ("Factures", "file"),
       "Service", ("Support", "headset", "17"), ("Audit et accès", "lock"), ("Paramètres", "settings")]

kpis = (kpi("Transporteurs actifs", "214", "truck", "#2563EB", "11 nouveaux") +
        kpi("Volume d'affaires (30 j)", "4,82 M", "chart", ORANGE, "14,6%", unit=" MAD") +
        kpi("Revenu récurrent (MRR)", "286 400", "layers", "#16A34A", "6,3%", unit=" MAD") +
        kpi("Commissions (30 j)", "468 900", "wallet", "#7C3AED", "12,1%", unit=" MAD"))

months = ["jan", "fév", "mar", "avr", "mai", "juin", "juil", "août", "sep", "oct", "nov", "déc"]
gmv = [1.9, 2.1, 2.3, 2.6, 2.8, 3.1, 3.0, 3.4, 3.8, 4.1, 4.4, 4.82]
com = [0.19, 0.21, 0.22, 0.25, 0.27, 0.3, 0.29, 0.33, 0.37, 0.4, 0.43, 0.469]
chart = f'''<div class="card" style="grid-column:span 2"><div class="ch"><div><h3>Volume d'affaires de la marketplace</h3><div class="muted" style="font-size:12.5px;margin-top:3px">En millions de MAD · 2026</div></div>
<div class="legend"><span><i style="background:{NAVY}"></i>Volume d'affaires</span><span><i style="background:{ORANGE}"></i>Commissions ×10</span></div></div>
{bar_chart([[v*1000 for v in gmv],[v*10000 for v in com]], months, w=760, h=240, colors=(NAVY, ORANGE), stacked=False, ymax=8000).replace("k</text>", " M</text>")}</div>'''
plans = [("Starter", 96, "#2563EB"), ("Pro", 98, ORANGE), ("Entreprise", 20, NAVY)]
dn = f'''<div class="card"><div class="ch"><h3>Transporteurs par plan</h3><span class="link">Abonnements</span></div>
<div style="display:flex;justify-content:center">{donut(plans, 170, 22, ("214", "abonnés"))}</div><div style="display:grid;gap:9px;margin-top:16px">''' + "".join(
    f'<div style="display:flex;align-items:center;gap:10px;font-size:13px"><i style="width:10px;height:10px;border-radius:3px;background:{c}"></i>{n}<b style="margin-left:auto">{v}</b></div>' for n, v, c in plans) + f'''
<div style="display:flex;align-items:center;gap:10px;font-size:13px;border-top:1px solid #EEF1F6;padding-top:9px"><span class="muted">Churn mensuel</span><b style="margin-left:auto;color:#16A34A">1,2 %</b></div></div></div>'''

cols = [("Soumis", "b-gray", [("Tanger Fret", "SARL · 12 véhicules", "Il y a 2 h"), ("Souss Livraison", "Auto-entrepreneur", "Il y a 5 h")]),
        ("En revue", "b-blue", [("Rif Navette", "SARL · RC, ICE, assurance", "Assigné à Hind"), ("Atlas Froid", "SA · transport frigorifique", "Assigné à Yassine"), ("Oasis Colis", "SARL · 4 véhicules", "Assigné à Hind")]),
        ("Complément demandé", "b-amber", [("Oriental Trans", "Attestation d'assurance expirée", "J-3 avant relance"), ("Med Express", "ICE illisible", "J-1 avant relance")]),
        ("Validé cette semaine", "b-green", [("Sahel Cargo", "Plan Pro · actif", "12/12"), ("Fès Coursier", "Plan Starter · actif", "11/12")])]
kb = '<div class="card" style="grid-column:1 / -1"><div class="ch"><h3>{}Dossiers de conformité des transporteurs</h3><span class="link">Ouvrir la file</span></div><div style="display:grid;grid-template-columns:repeat(4,1fr);gap:14px">'.format(icon("shield", 18, ORANGE))
for t, b, items in cols:
    kb += f'<div style="background:#F7F9FC;border-radius:14px;padding:12px;display:grid;gap:10px;align-content:start"><div style="display:flex;justify-content:space-between;align-items:center"><span class="badge {b}">{t}</span><b class="muted" style="font-size:12.5px">{len(items)}</b></div>'
    for n, d, m in items:
        kb += f'<div style="background:#fff;border:1px solid #E7EBF2;border-radius:12px;padding:12px"><b style="font-size:13px">{n}</b><div class="muted" style="font-size:12px;margin:3px 0 8px">{d}</div><div style="display:flex;justify-content:space-between;align-items:center;font-size:11.5px;color:#94A3B8"><span>{icon("clock",12)} {m}</span><span style="display:flex;gap:3px">{"".join(f"<i style=width:16px;height:4px;border-radius:2px;background:{c}></i>" for c in (["#16A34A"]*3 if b=="b-green" else ["#16A34A","#16A34A","#E2E8F0"] if b=="b-blue" else ["#16A34A","#F59E0B","#E2E8F0"] if b=="b-amber" else ["#E2E8F0"]*3))}</span></div></div>'
    kb += '</div>'
kb += '</div></div>'

tn = [("AE", "Atlas Express", "Casablanca", "Pro", "412 560", 98, "b-green", "Actif"),
      ("SC", "Sahel Cargo", "Agadir", "Pro", "268 300", 94, "b-green", "Actif"),
      ("RN", "Rif Navette", "Tanger", "Starter", "96 120", 71, "b-blue", "En revue"),
      ("OT", "Oriental Trans", "Oujda", "Starter", "54 800", 42, "b-amber", "Restreint"),
      ("MF", "Maghreb Fret", "Fès", "Entreprise", "1 024 900", 96, "b-green", "Actif")]
tt = '<div class="card" style="grid-column:span 2"><div class="ch"><h3>Transporteurs</h3><div style="display:flex;gap:8px"><span class="chip on">Tous</span><span class="chip">Actifs</span><span class="chip">Suspendus</span></div></div><table><tr><th>Transporteur</th><th>Ville</th><th>Plan</th><th>Volume 30 j</th><th>Santé</th><th>Statut</th></tr>' + "".join(
    f'<tr><td><div style="display:flex;gap:10px;align-items:center">{avatar(i_,k+1,32)}<b>{n}</b></div></td><td class="muted">{v}</td><td>{p}</td><td><b>{g}</b> <span class="muted">MAD</span></td>'
    f'<td style="width:130px"><div style="display:flex;align-items:center;gap:8px"><div class="bar" style="flex:1"><i style="width:{h}%;background:{"#16A34A" if h>85 else "#D97706" if h>60 else "#DC2626"}"></i></div><b style="font-size:12px">{h}</b></div></td><td><span class="badge {b}">{s}</span></td></tr>'
    for k, (i_, n, v, p, g, h, b, s) in enumerate(tn)) + '</table></div>'

tk = '<div class="card"><div class="ch"><h3>Support</h3><span class="badge b-orange">17 ouverts</span></div><div style="display:grid;gap:10px">' + "".join(
    f'<div style="display:flex;gap:10px;align-items:flex-start;padding-bottom:10px;border-bottom:1px solid #F1F4F8"><span class="badge {b}" style="font-size:10.5px;padding:3px 8px">{p}</span><div style="flex:1"><b style="font-size:13px">{t}</b><div class="muted" style="font-size:11.5px">{d}</div></div></div>'
    for b, p, t, d in [("b-red", "P1", "Paiement capturé, réservation bloquée", "Client · LS-004877 · SLA 1 h"),
                       ("b-amber", "P2", "Écart sur règlement W47", "Atlas Express · Finance"),
                       ("b-amber", "P2", "Webhook e-commerce en erreur", "ShopMaroc · API"),
                       ("b-gray", "P3", "Changement d'adresse de facturation", "Sahel Cargo")]) + '</div></div>'

content = f'''<div class="ph"><div><h1>Vue d'ensemble de la plateforme</h1><p>Exploitation LogiSphere · tous les tenants · décembre 2026</p></div>
<div class="acts"><a class="btn btn-w">{icon("calendar",16)}12 derniers mois</a><a class="btn btn-w">{icon("download",16)}Exporter</a><a class="btn btn-o">{icon("plus",16)}Inviter un transporteur</a></div></div>
<div class="grid" style="grid-template-columns:repeat(4,1fr);margin-bottom:18px">{kpis}</div>
<div class="grid" style="grid-template-columns:1fr 1fr 360px;align-items:start;margin-bottom:18px">{chart}{dn}{kb}</div>
<div class="grid" style="grid-template-columns:1fr 1fr 360px;align-items:start">{tt}{tk}</div>'''

html = shell("Admin LogiSphere", nav, "Vue d'ensemble", ("LogiSphere HQ", "Super administrateur", "LS"),
             ("Hind Benjelloun", "Super admin · Conformité", "HB", 5), content)
open("/home/user/design/out/07_admin_plateforme.html", "w").write(html)
