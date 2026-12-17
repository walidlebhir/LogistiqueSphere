from common import *
from p_transporteur import BIZ_NAV, TENANT

kpis = (kpi("CA brut (décembre)", "198 420", "wallet", "#2563EB", "9,2%", unit=" MAD") +
        kpi("Commissions LogiSphere", "19 842", "tag", ORANGE, foot="Taux moyen 10 % · marketplace", unit=" MAD") +
        kpi("Net à recevoir", "171 360", "card", "#16A34A", foot="Prochain règlement le 19/12", unit=" MAD") +
        kpi("Remboursements", "7 218", "refresh", "#DC2626", "0,4 pt", False, unit=" MAD"))

weeks = ["S41", "S42", "S43", "S44", "S45", "S46", "S47", "S48", "S49", "S50"]
net = [38000, 41000, 39500, 44000, 47000, 45500, 49000, 52000, 50500, 55000]
com = [4200, 4500, 4400, 4900, 5200, 5100, 5400, 5800, 5600, 6100]
ref = [900, 1200, 700, 1500, 1100, 800, 1300, 1600, 900, 1400]
chart = f'''<div class="card" style="grid-column:span 2"><div class="ch"><div><h3>Répartition du chiffre d'affaires par semaine</h3><div class="muted" style="font-size:12.5px;margin-top:3px">Montants en MAD · net transporteur + commission + remboursements = CA brut</div></div>
<div class="legend"><span><i style="background:{NAVY}"></i>Net transporteur</span><span><i style="background:{ORANGE}"></i>Commission</span><span><i style="background:#FCA5A5"></i>Remboursements</span></div></div>
{bar_chart([net, com, ref], weeks, w=760, h=250, colors=(NAVY, ORANGE, "#FCA5A5"))}</div>'''

sett = [("RG-2026-W50", "08/12 – 14/12", "61 240", "6 124", "1 410", "53 706", "b-blue", "Éligible", "—"),
        ("RG-2026-W49", "01/12 – 07/12", "65 980", "6 598", "1 152", "58 230", "b-green", "Payé", "PSP-88231"),
        ("RG-2026-W48", "24/11 – 30/11", "63 110", "6 311", "1 600", "55 199", "b-green", "Rapproché", "PSP-87902"),
        ("RG-2026-W47", "17/11 – 23/11", "57 020", "5 702", "2 940", "48 378", "b-red", "En litige", "—")]
st = '<div class="card"><div class="ch"><h3>Règlements</h3><div style="display:flex;gap:8px"><a class="btn btn-w btn-sm">{}PDF</a><a class="btn btn-w btn-sm">{}CSV</a></div></div><table><tr><th>Règlement</th><th>Période</th><th>Brut</th><th>Commission</th><th>Rembours.</th><th>Net</th><th>Statut</th></tr>'.format(icon("download", 14), icon("download", 14)) + "".join(
    f'<tr><td class="ref">{a}</td><td class="muted">{b}</td><td>{c}</td><td style="color:{ORANGE}">− {d}</td><td style="color:#DC2626">− {e}</td><td><b>{f} MAD</b></td><td><span class="badge {g}">{h}</span></td></tr>'
    for a, b, c, d, e, f, g, h, i in sett) + '</table></div>'

pay = [("Carte", 62, "#2563EB"), ("Contre-remboursement", 24, ORANGE), ("Virement B2B", 14, "#16A34A")]
dn = f'''<div class="card"><div class="ch"><h3>Moyens de paiement</h3><span class="muted" style="font-size:12.5px">Décembre</span></div>
<div style="display:flex;justify-content:center">{donut(pay, 170, 22, ("1 042", "paiements"))}</div><div style="display:grid;gap:9px;margin-top:16px">''' + "".join(
    f'<div style="display:flex;align-items:center;gap:10px;font-size:13px"><i style="width:10px;height:10px;border-radius:3px;background:{c}"></i>{n}<b style="margin-left:auto">{v} %</b></div>' for n, v, c in pay) + '</div></div>'

cod = [("YA", "Youssef A.", "1 240", "1 240", "0", "b-green", "Équilibré"), ("SE", "Sara E.", "860", "780", "80", "b-red", "Écart 26 h"),
       ("HB", "Hamza B.", "1 530", "1 530", "0", "b-green", "Équilibré"), ("KM", "Karim M.", "410", "—", "410", "b-amber", "À remettre")]
cd = '<div class="card"><div class="ch"><h3>Caisse COD · aujourd\'hui</h3><span class="link">Historique</span></div><table><tr><th>Chauffeur</th><th>Attendu</th><th>Remis</th><th>Écart</th><th>État</th></tr>' + "".join(
    f'<tr><td><div style="display:flex;gap:8px;align-items:center">{avatar(i_,k,28)}<b style="font-size:13px">{n}</b></div></td><td>{a}</td><td>{r}</td><td style="color:{"#DC2626" if e!="0" else "#16A34A"};font-weight:600">{e}</td><td><span class="badge {b}" style="font-size:11px">{s}</span></td></tr>'
    for k, (i_, n, a, r, e, b, s) in enumerate(cod)) + '</table></div>'

inv = '<div class="card"><div class="ch"><h3>Factures LogiSphere</h3><span class="link">Toutes</span></div><div style="display:grid;gap:10px">' + "".join(
    f'<div style="display:flex;gap:12px;align-items:center;border:1px solid #EEF1F6;border-radius:12px;padding:11px 12px"><div style="width:36px;height:36px;border-radius:10px;background:#F1F5F9;color:#475569;display:grid;place-items:center">{icon("file",18)}</div><div style="flex:1"><b style="font-size:13px">{t}</b><div class="muted" style="font-size:11.5px">{d}</div></div><span class="badge {b}" style="font-size:11px">{s}</span></div>'
    for t, d, b, s in [("Abonnement Pro · décembre", "FA-2026-1204 · 1 490 MAD", "b-green", "Payée"),
                       ("Commissions · novembre", "FA-2026-1187 · 24 610 MAD", "b-green", "Déduite"),
                       ("Abonnement Pro · janvier", "FA-2027-0012 · 1 490 MAD", "b-amber", "À venir")]) + '</div></div>'

ind = '<div class="card"><div class="ch"><h3>Indicateurs</h3></div><div style="display:grid;gap:14px">' + "".join(
    f'<div style="display:flex;align-items:center;gap:10px"><div style="flex:1"><div class="muted" style="font-size:12.5px">{l}</div><b style="font-size:18px">{v}</b></div>{spark(s,c)}</div>'
    for l,v,s,c in [("Panier moyen","190 MAD",[170,175,172,180,184,181,190],ORANGE),("Taux de remboursement","3,6 %",[4.2,4.0,4.4,3.9,3.8,3.7,3.6],"#16A34A"),("Délai moyen de règlement","4,2 jours",[6,5.5,5.8,5,4.6,4.4,4.2],"#2563EB")]) + '</div></div>'
content = f'''<div class="ph"><div><h1>Finance</h1><p>Paiements, commissions, règlements et contre-remboursements · décembre 2026</p></div>
<div class="acts"><a class="btn btn-w">{icon("calendar",16)}Décembre 2026</a><a class="btn btn-w">{icon("headset",16)}Contester une ligne</a><a class="btn btn-o">{icon("download",16)}Export comptable</a></div></div>
<div style="display:flex;gap:8px;margin-bottom:18px">''' + "".join(f'<span class="chip {"on" if i==0 else ""}">{t}</span>' for i, t in enumerate(["Vue d'ensemble", "Réservations", "Règlements", "COD", "Remboursements", "Factures"])) + f'''</div>
<div class="grid" style="grid-template-columns:repeat(4,1fr);margin-bottom:18px">{kpis}</div>
<div class="grid" style="grid-template-columns:1fr 1fr 360px;align-items:start;margin-bottom:18px">{chart}{dn}</div>
<div class="grid" style="grid-template-columns:minmax(0,1fr) 360px;align-items:start"><div class="grid">{st}{cd}</div><div class="grid">{inv}{ind}</div></div>'''

html = shell("Comptable", BIZ_NAV, "Finance", TENANT, ("Leila Kettani", "Comptable", "LK", 2), content)
open("/home/user/design/out/06_comptable.html", "w").write(html)
