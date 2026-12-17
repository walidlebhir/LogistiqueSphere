from common import *
from p_transporteur import BIZ_NAV, TENANT

strip = "".join(f'<div class="card" style="padding:14px 16px;display:flex;align-items:center;gap:12px"><div style="width:38px;height:38px;border-radius:10px;background:{c}1A;color:{c};display:grid;place-items:center">{icon(ic,18)}</div><div><div class="muted" style="font-size:12px">{l}</div><b style="font-size:19px">{v}</b></div></div>'
                for ic, c, l, v in [("box", ORANGE, "Missions à affecter", "17"), ("route", "#2563EB", "Tournées en cours", "12"),
                                    ("users", "#16A34A", "Chauffeurs disponibles", "8 / 31"), ("clock", "#D97706", "En retard", "3"), ("alert", "#DC2626", "Incidents ouverts", "4")])

unassigned = [("PICKUP", "b-blue", "LS-004871", "Aïn Sebaâ → Hub Casa", "3 colis · 18 kg", "09:00–12:00", True),
              ("DELIVERY", "b-orange", "LS-004866", "Hub Casa → Maarif", "2 colis · 9 kg", "10:00–14:00", False),
              ("PICKUP", "b-blue", "LS-004869", "Bouskoura → Hub Casa", "1 colis · 2 kg", "11:00–13:00", False),
              ("TRANSFER", "b-violet", "LS-004862", "Hub Casa → Hub Tanger", "1 palette · 240 kg", "14:00", False),
              ("RETURN", "b-red", "LS-004655", "Hay Hassani → Agence", "1 colis · 4 kg", "15:00–18:00", False),
]
ml = "".join(f'''<div style="border:1px solid {"#F26B1D" if sel else "#EEF1F6"};{"background:#FFF8F3;" if sel else ""}border-radius:12px;padding:12px;display:grid;gap:6px">
<div style="display:flex;justify-content:space-between;align-items:center"><span class="badge {b}" style="font-size:11px">{t}</span><span class="ref" style="font-size:11.5px">{r}</span></div>
<b style="font-size:13px">{tr}</b><div style="display:flex;justify-content:space-between;font-size:12px" class="muted"><span>{q}</span><span>{icon("clock",12)} {w}</span></div></div>'''
             for t, b, r, tr, q, w, sel in unassigned)
left = f'''<div class="card" style="padding:16px;display:flex;flex-direction:column;gap:10px"><div class="ch" style="margin-bottom:4px"><h3>Missions à affecter</h3><span class="badge b-orange">17</span></div>
<div style="display:flex;gap:6px"><span class="chip on" style="padding:5px 10px">Toutes</span><span class="chip" style="padding:5px 10px">Collectes</span><span class="chip" style="padding:5px 10px">Livraisons</span></div>{ml}</div>'''

# stylised city map
roads = ""
for d, wdt in [("M0 300 C200 280 400 330 620 300 S900 260 1000 280", 16), ("M300 0 C320 200 280 400 330 620", 14),
               ("M700 0 C680 180 720 420 690 620", 12), ("M0 120 L1000 160", 8), ("M0 480 C300 460 600 520 1000 470", 10),
               ("M120 0 L180 620", 6), ("M520 0 L480 620", 6), ("M860 0 L900 620", 6), ("M0 40 C200 60 300 20 500 50", 5)]:
    roads += f'<path d="{d}" stroke="#fff" stroke-width="{wdt}" fill="none" stroke-linecap="round"/>'
blocks = "".join(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="{c}"/>' for x, y, w, h, c in [
    (190, 170, 90, 90, "#DFE7F1"), (360, 180, 110, 80, "#DFE7F1"), (540, 190, 120, 70, "#DFE7F1"), (740, 190, 100, 70, "#D5EBDC"),
    (190, 340, 90, 110, "#DFE7F1"), (360, 350, 100, 90, "#D5EBDC"), (540, 340, 120, 100, "#DFE7F1"), (740, 330, 120, 120, "#DFE7F1"),
    (40, 170, 60, 100, "#DFE7F1"), (920, 200, 70, 230, "#DFE7F1"), (360, 520, 100, 80, "#DFE7F1"), (560, 520, 100, 80, "#DFE7F1")])
sea = '<path d="M0 0 L1000 0 L1000 0 L0 0Z"/>'
routes = [("#2563EB", "M330 300 C400 250 520 240 600 200 S760 120 820 100", "YA", 600, 200),
          (ORANGE, "M330 300 C300 380 220 420 150 470 S80 560 60 590", "SE", 150, 470),
          ("#16A34A", "M330 300 C420 360 560 380 690 420 S860 500 940 540", "HB", 690, 420),
          ("#7C3AED", "M330 300 C340 200 420 120 520 80", "KM", 470, 108)]
rt = ""
for c, d, ini, x, y in routes:
    rt += f'<path d="{d}" stroke="{c}" stroke-width="4.5" fill="none" stroke-linecap="round" opacity=".9"/>'
for c, d, ini, x, y in routes:
    rt += f'<circle cx="{x}" cy="{y}" r="19" fill="{c}" stroke="#fff" stroke-width="3"/><text x="{x}" y="{y+4.5}" font-size="12" font-weight="700" fill="#fff" text-anchor="middle">{ini}</text>'
stops = "".join(f'<circle cx="{x}" cy="{y}" r="6" fill="#fff" stroke="{c}" stroke-width="3"/>' for x, y, c in [
    (820, 100, "#2563EB"), (740, 140, "#2563EB"), (60, 590, ORANGE), (230, 420, ORANGE), (940, 540, "#16A34A"), (820, 480, "#16A34A"), (520, 80, "#7C3AED")])
pending = "".join(f'<g transform="translate({x-14} {y-34})"><path d="M14 34 C14 34 0 20 0 12 A14 14 0 0 1 28 12 C28 20 14 34 14 34Z" fill="{NAVY}"/><circle cx="14" cy="12" r="5" fill="{ORANGE}"/></g>'
                  for x, y in [(640, 300), (420, 450), (860, 260)])
hub = f'<g transform="translate(330 300)"><circle r="30" fill="{NAVY}" opacity=".12"/><rect x="-20" y="-20" width="40" height="40" rx="11" fill="{NAVY}"/><g transform="translate(-11 -11) scale(.92)" stroke="#fff" fill="none" stroke-width="2">{ICONS["building"]}</g></g>'
mapsvg = f'''<svg viewBox="0 0 1000 620" width="100%" style="display:block;background:#EAF0F7;border-radius:14px">{blocks}{roads}
<path d="M0 0 L260 0 C200 40 120 60 0 70Z" fill="#CFE3F5"/>{rt}{stops}{pending}{hub}
<rect x="344" y="316" rx="8" width="138" height="28" fill="#fff"/><text x="356" y="335" font-size="12.5" font-weight="700" fill="{NAVY}">Hub Casablanca</text></svg>'''

popup = f'''<div style="position:absolute;left:520px;top:200px;background:#fff;border-radius:14px;box-shadow:0 18px 40px rgba(15,23,42,.18);padding:14px;width:250px">
<div style="display:flex;gap:10px;align-items:center">{avatar("YA",0,36)}<div><b style="font-size:13.5px">Youssef Amrani</b><div class="muted" style="font-size:12px">T-CASA-07 · Renault Master</div></div></div>
<div style="display:flex;justify-content:space-between;font-size:12px;margin:12px 0 6px"><span class="muted">13 / 18 arrêts</span><b>72%</b></div><div class="bar"><i style="width:72%;background:#2563EB"></i></div>
<div style="display:flex;gap:6px;margin-top:12px"><span class="badge b-blue">À l'heure</span><span class="badge b-gray">ETA fin 16:40</span></div></div>'''

mapcard = f'''<div class="card" style="padding:14px;position:relative"><div class="ch" style="padding:2px 4px 0"><h3>{icon("map",18,ORANGE)}Carte temps réel · Casablanca</h3>
<div style="display:flex;gap:8px"><span class="chip on">Chauffeurs</span><span class="chip">Missions</span><span class="chip">Hubs</span><span class="chip">{icon("refresh",13)} il y a 20 s</span></div></div>
{mapsvg}{popup}
<div style="position:absolute;left:30px;bottom:30px;background:#fff;border-radius:12px;padding:10px 14px;box-shadow:0 8px 20px rgba(15,23,42,.1)" class="legend">
<span><i style="background:#2563EB"></i>T-CASA-07</span><span><i style="background:{ORANGE}"></i>T-CASA-09</span><span><i style="background:#16A34A"></i>T-CASA-11</span><span><i style="background:#7C3AED"></i>T-CASA-02</span><span><i style="background:{NAVY}"></i>Non affectée</span></div></div>'''

drivers = [("KM", "Karim M.", "Permis C · Fragile", "Iveco Daily", "b-green", "Disponible", 2),
           ("NB", "Nabil B.", "Permis B · Frigo", "Kangoo frigo", "b-green", "Disponible", 3),
           ("IA", "Imane A.", "Permis B", "Moto 125", "b-green", "Disponible", 5),
           ("SE", "Sara E.", "Permis B · ADR", "Peugeot Partner", "b-amber", "Retard 12 min", 1),
           ("TO", "Tarik O.", "Permis C", "—", "b-gray", "En pause", 6),
           ("AH", "Adil H.", "Permis C · Inter.", "Renault Master", "b-red", "Absent", 7)]
dr = "".join(f'''<div style="display:flex;gap:10px;align-items:center;padding:10px 0;border-bottom:1px solid #F1F4F8">{avatar(i_,k,34)}<div style="flex:1;min-width:0"><b style="font-size:13px">{n}</b>
<div class="muted" style="font-size:11.5px">{p} · {v}</div></div><span class="badge {b}" style="font-size:11px">{s}</span></div>''' for i_, n, p, v, b, s, k in drivers)
right = f'''<div class="card" style="padding:16px"><div class="ch" style="margin-bottom:6px"><h3>Chauffeurs</h3><span class="link">31</span></div>{dr}
<div style="margin-top:14px;border:1.5px dashed {ORANGE};border-radius:12px;padding:12px;background:#FFF8F3">
<b style="font-size:13px">Proposition d'affectation</b><div class="muted" style="font-size:12px;margin:4px 0 10px">LS-004871 → <b style="color:#0F172A">Karim M.</b> · Iveco Daily<br>Capacité OK · 4,2 km · compétences OK</div>
<div style="display:flex;gap:8px"><a class="btn btn-o btn-sm" style="flex:1;justify-content:center">Affecter</a><a class="btn btn-w btn-sm">Autre</a></div></div></div>'''

# gantt
hours = list(range(8, 20))
rowsg = [("T-CASA-07", "Youssef A.", [(8.5, 12, "#2563EB", "Collectes ·  8"), (13, 16.7, "#2563EB", "Livraisons · 10")]),
         ("T-CASA-09", "Sara E.", [(9, 13.2, ORANGE, "Livraisons · 11"), (14, 17.5, "#FDBA74", "Retours · 6")]),
         ("T-CASA-11", "Hamza B.", [(8, 11, "#16A34A", "Transfert hub"), (11.5, 15.5, "#16A34A", "Livraisons · 13")]),
         ("T-CASA-02", "Karim M.", [(8, 10.5, "#7C3AED", "Collectes · 5"), (15, 18, "#C4B5FD", "Libre · à planifier")])]
W = 600
def X(h): return (h - 8) / 12 * W
g = f'<div style="position:relative;margin-left:150px;height:22px">' + "".join(f'<span style="position:absolute;left:{X(h)}px;font-size:11px;color:#94A3B8">{h}h</span>' for h in hours) + '</div>'
for t, n, segs in rowsg:
    g += f'<div style="display:flex;align-items:center;height:44px;border-top:1px solid #F1F4F8"><div style="width:150px"><b class="ref" style="font-size:12px">{t}</b><div class="muted" style="font-size:11.5px">{n}</div></div><div style="position:relative;flex:1;height:100%">'
    for a, b, c, lab in segs:
        g += f'<div style="position:absolute;left:{X(a)}px;width:{X(b)-X(a)}px;top:9px;height:26px;border-radius:7px;background:{c};color:#fff;font-size:11.5px;font-weight:600;padding:5px 10px;white-space:nowrap;overflow:hidden">{lab}</div>'
    g += '</div></div>'
now = X(13.4) + 150
gantt = f'''<div class="card" style="position:relative"><div class="ch"><h3>Planning des tournées · lundi 15 décembre</h3><div style="display:flex;gap:8px"><span class="chip">Jour</span><span class="chip on">Tournées</span><span class="chip">Véhicules</span></div></div>
<div style="position:relative">{g}<div style="position:absolute;left:{now+20}px;top:18px;bottom:0;width:2px;background:#DC2626"></div><div style="position:absolute;left:{now+2}px;top:0;background:#DC2626;color:#fff;font-size:10.5px;font-weight:700;padding:2px 6px;border-radius:5px">13:24</div></div></div>'''

inc = '<div class="card"><div class="ch"><h3>{}Échecs et incidents à décider</h3><span class="link">4 ouverts</span></div><table><tr><th>Référence</th><th>Événement</th><th>Chauffeur</th><th>Depuis</th><th style="text-align:right">Décision</th></tr>'.format(icon("alert",18,"#DC2626")) + "".join(
    f'<tr><td class="ref">{a}</td><td><span class="badge {b}">{c}</span></td><td>{d}</td><td class="muted">{e}</td><td style="text-align:right"><a class="btn btn-w btn-sm">{f}</a> <a class="btn btn-n btn-sm">{g}</a></td></tr>'
    for a,b,c,d,e,f,g in [("LS-004655","b-amber","Destinataire absent (2/3)","Sara E.","45 min","Retour agence","Replanifier"),
                          ("LS-004790","b-red","Colis endommagé","Hamza B.","1 h 10","Photos","Ouvrir incident"),
                          ("LS-004812","b-red","Panne véhicule","Youssef A.","12 min","Appeler","Réaffecter")]) + '</table></div>'
content = f'''<div class="ph"><div><h1>Dispatch</h1><p>Agence Casablanca · lundi 15 décembre 2026</p></div>
<div class="acts"><a class="btn btn-w">{icon("filter",16)}Filtres</a><a class="btn btn-w">{icon("route",16)}Optimiser les tournées</a><a class="btn btn-o">{icon("plus",16)}Nouvelle tournée</a></div></div>
<div class="grid" style="grid-template-columns:repeat(5,1fr);margin-bottom:18px">{strip}</div>
<div class="grid" style="grid-template-columns:280px 1fr;align-items:start;margin-bottom:18px">{left}{mapcard}</div>
<div class="grid" style="grid-template-columns:1fr 330px;align-items:start"><div class="grid">{gantt}{inc}</div>{right}</div>'''

html = shell("Dispatcher", BIZ_NAV, "Dispatch", TENANT, ("Nadia El Amrani", "Dispatcher", "NE", 0), content)
open("/home/user/design/out/04_dispatcher.html", "w").write(html)
