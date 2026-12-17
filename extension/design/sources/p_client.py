from common import *

nav = ["Marketplace", ("Tableau de bord", "home"), ("Nouvel envoi", "plus"), ("Mes réservations", "box", "14"), ("Suivi", "map"),
       ("Paiements", "card"), ("Carnet d'adresses", "pin"), "Compte", ("Organisation B2B", "building"), ("Clés API", "api"),
       ("Support", "headset", "1"), ("Paramètres", "settings")]

kpis = (kpi("Envois en cours", "3", "truck", "#2563EB", foot="1 en tournée aujourd'hui") +
        kpi("Livrés ce mois", "12", "check", "#16A34A", "4", True) +
        kpi("Dépenses du mois", "1 480", "wallet", ORANGE, "6%", False, " MAD") +
        kpi("Note donnée en moyenne", "4,8", "star", "#D97706", foot="sur 26 livraisons notées"))

steps = [("Réservé", "12/12 · 14:02", 2), ("Collecté", "13/12 · 09:15", 2), ("Hub Casablanca", "13/12 · 18:40", 2),
         ("En transit", "14/12 · 06:10", 2), ("En tournée", "Aujourd'hui · 08:30", 1), ("Livré", "ETA 15:30–16:00", 0)]
tl = ""
for i, (t, d, s) in enumerate(steps):
    col = "#16A34A" if s == 2 else (ORANGE if s == 1 else "#CBD5E1")
    inner = icon("check", 14, "#fff", 3) if s == 2 else (icon("truck", 14, "#fff", 2.2) if s == 1 else "")
    line = "" if i == len(steps) - 1 else f'<div style="position:absolute;top:15px;left:50%;width:100%;height:3px;background:{"#16A34A" if s==2 else "#E2E8F0"}"></div>'
    tl += f'''<div style="flex:1;text-align:center;position:relative">{line}<div style="position:relative;z-index:1;width:32px;height:32px;margin:0 auto;border-radius:50%;background:{col};display:grid;place-items:center;{"box-shadow:0 0 0 6px #FFE4D3" if s==1 else ""}">{inner}</div>
<div style="font-weight:700;font-size:13px;margin-top:10px">{t}</div><div class="muted" style="font-size:11.5px;margin-top:2px">{d}</div></div>'''

mapsvg = f'''<svg width="100%" height="190" viewBox="0 0 420 190" style="display:block;border-radius:12px;background:#EAF0F7">
<path d="M0 140 Q120 110 200 130 T420 100" stroke="#fff" stroke-width="10" fill="none"/>
<path d="M60 0 Q90 80 70 190" stroke="#fff" stroke-width="8" fill="none"/><path d="M300 0 Q280 90 330 190" stroke="#fff" stroke-width="8" fill="none"/>
<path d="M0 60 L420 40" stroke="#fff" stroke-width="5" fill="none"/>
<rect x="120" y="20" width="60" height="40" rx="6" fill="#DCE6F2"/><rect x="200" y="60" width="70" height="40" rx="6" fill="#DCE6F2"/><rect x="340" y="120" width="60" height="50" rx="6" fill="#D8F0DD"/>
<path d="M70 150 C140 120 180 150 230 110 S330 70 360 60" stroke="{ORANGE}" stroke-width="4" fill="none" stroke-dasharray="1 0"/>
<path d="M230 110 C260 90 330 70 360 60" stroke="{NAVY}" stroke-width="4" fill="none" stroke-dasharray="6 6"/>
<circle cx="70" cy="150" r="7" fill="{NAVY}"/><circle cx="360" cy="60" r="9" fill="{ORANGE}"/><circle cx="360" cy="60" r="18" fill="{ORANGE}" opacity=".2"/>
<g transform="translate(214 94)"><rect width="32" height="32" rx="10" fill="{NAVY}"/><g transform="translate(6 6) scale(.85)" stroke="#fff" fill="none" stroke-width="2">{ICONS["truck"]}</g></g>
<rect x="250" y="130" width="150" height="44" rx="10" fill="#fff"/><text x="262" y="149" font-size="11" fill="#64748B">Arrivée estimée</text><text x="262" y="166" font-size="13" font-weight="700" fill="#0F172A">15:30 – 16:00 · 3 arrêts</text>
</svg>'''

track = f'''<div class="card" style="grid-column:span 2"><div class="ch"><h3>{icon("map",18,ORANGE)}Envoi suivi en direct</h3><span class="badge b-orange">En tournée</span></div>
<div style="display:flex;gap:18px;align-items:center;margin-bottom:22px;white-space:nowrap"><div><div class="muted" style="font-size:12px">Référence</div><div class="ref" style="font-size:14px">LS-2026-004812</div></div>
<div style="height:34px;width:1px;background:#E7EBF2"></div><div><div class="muted" style="font-size:12px">Trajet</div><b>Rabat → Marrakech</b></div>
<div style="height:34px;width:1px;background:#E7EBF2"></div><div><div class="muted" style="font-size:12px">Transporteur</div><b>Atlas Express</b> <span style="color:#D97706">★ 4,7</span></div>
<a class="btn btn-w btn-sm" style="margin-left:auto">{icon("chat",14)}Partager le suivi</a></div>
<div style="display:flex">{tl}</div><div style="margin-top:22px">{mapsvg}</div></div>'''

quote = f'''<div class="card" style="background:{NAVY};color:#fff;border:0;position:relative;overflow:hidden">
<div style="position:absolute;right:-50px;top:-50px;width:180px;height:180px;border-radius:50%;border:28px solid rgba(242,107,29,.25)"></div>
<h3 style="color:#fff">{icon("tag",18,ORANGE)}Nouveau devis</h3><p style="color:#94A3B8;font-size:13px;margin:6px 0 16px">Comparez les transporteurs en quelques secondes.</p>
<div style="display:grid;gap:10px">''' + "".join(
    f'<div style="background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.1);border-radius:10px;padding:10px 12px"><div style="font-size:11px;color:#94A3B8;text-transform:uppercase;letter-spacing:.5px">{l}</div><div style="font-weight:600;margin-top:2px">{v}</div></div>'
    for l, v in [("Départ", "Rabat, Agdal"), ("Arrivée", "Tanger, Centre"), ("Colis", "1 colis · 3 kg · 30×20×15 cm")]) + f'''
<div style="display:flex;gap:8px"><span class="chip" style="background:rgba(255,255,255,.07);border-color:rgba(255,255,255,.1);color:#fff">Collecte à domicile</span><span class="chip" style="background:rgba(255,255,255,.07);border-color:rgba(255,255,255,.1);color:#fff">Express</span></div>
<a class="btn btn-o" style="justify-content:center;margin-top:4px">{icon("search",16)}Comparer les offres</a></div></div>'''

offers = '<div class="card"><div class="ch"><h3>Offres pour Rabat → Tanger</h3><span class="link">Tout voir</span></div><div style="display:grid;gap:10px">' + "".join(
    f'''<div style="display:flex;align-items:center;gap:12px;border:1px solid {"#F26B1D" if i==0 else "#EEF1F6"};border-radius:12px;padding:12px;{"background:#FFF8F3" if i==0 else ""}">
{avatar(ini,i+3,38)}<div style="flex:1"><b style="font-size:13.5px">{n}</b><div class="muted" style="font-size:12px">★ {r} · {d}</div></div>
<div style="text-align:right"><b style="font-size:15px">{p} MAD</b><div style="font-size:11px;color:{"#16A34A" if tag else "#94A3B8"};font-weight:600">{tag or "TTC"}</div></div></div>'''
    for i, (ini, n, r, d, p, tag) in enumerate([("AE", "Atlas Express", "4,7", "24 h · collecte incluse", "68", "Meilleur rapport"),
                                                ("RN", "Rif Navette", "4,5", "48 h · dépôt en agence", "45", "Le moins cher"),
                                                ("SC", "Sahel Cargo", "4,8", "Même jour · express", "120", "")])) + '</div></div>'

rows = [("LS-2026-004812", "Rabat → Marrakech", "Atlas Express", "b-orange", "En tournée", "96,00", "12/12"),
        ("LS-2026-004790", "Casablanca → Fès", "Rif Navette", "b-blue", "En transit", "54,00", "11/12"),
        ("LS-2026-004751", "Rabat → Agadir", "Sahel Cargo", "b-violet", "Confirmée", "142,00", "10/12"),
        ("LS-2026-004702", "Rabat → Tanger", "Atlas Express", "b-green", "Livrée", "68,00", "07/12"),
        ("LS-2026-004655", "Rabat → Oujda", "Oriental Trans", "b-red", "Incident", "88,00", "05/12")]
table = '<div class="card" style="grid-column:span 2"><div class="ch"><h3>Mes réservations récentes</h3><div style="display:flex;gap:8px"><span class="chip on">Toutes</span><span class="chip">En cours</span><span class="chip">Livrées</span><span class="chip">Annulées</span></div></div><table><tr><th>Référence</th><th>Trajet</th><th>Transporteur</th><th>Statut</th><th>Montant</th><th>Date</th></tr>' + "".join(
    f'<tr><td class="ref">{a}</td><td><b>{b}</b></td><td>{c}</td><td><span class="badge {d}">{e}</span></td><td><b>{f}</b> <span class="muted">MAD</span></td><td class="muted">{g}</td></tr>'
    for a, b, c, d, e, f, g in rows) + '</table></div>'

help = f'''<div class="card" style="display:flex;gap:14px;align-items:center"><div style="width:44px;height:44px;border-radius:12px;background:#FEF3C7;color:#B45309;display:grid;place-items:center;flex-shrink:0">{icon("alert",22)}</div>
<div style="flex:1"><b style="font-size:13.5px">Incident sur LS-2026-004655</b><div class="muted" style="font-size:12.5px">Destinataire absent · nouvelle tentative demain</div></div><a class="btn btn-w btn-sm">Voir</a></div>'''
content = f'''<div class="ph"><div><h1>Bonjour Salma 👋</h1><p>Voici l'état de vos envois aujourd'hui, 15 décembre 2026.</p></div>
<div class="acts"><a class="btn btn-w">{icon("download",16)}Exporter</a><a class="btn btn-o">{icon("plus",16)}Nouvel envoi</a></div></div>
<div class="grid" style="grid-template-columns:repeat(4,1fr);margin-bottom:18px">{kpis}</div>
<div class="grid" style="grid-template-columns:minmax(0,1fr) 380px;align-items:start"><div class="grid">{track}{table}</div><div class="grid">{quote}{help}{offers}</div></div>'''

html = shell("Client", nav, "Tableau de bord", ("Espace client", "Particulier · Rabat", "SB"),
             ("Salma Bennani", "Client particulier", "SB", 1), content)
open("/home/user/design/out/02_client.html", "w").write(html)
