from common import *

BIZ_NAV = ["Pilotage", ("Tableau de bord", "home"), ("Réservations", "box", "23"), ("Offres et tarifs", "tag"), ("Clients", "users"),
           "Opérations", ("Planification", "calendar"), ("Dispatch", "route"), ("Suivi temps réel", "map"), ("Hubs et agences", "building"),
           ("Flotte", "truck"), ("Incidents", "alert", "4"),
           "Gestion", ("Finance", "wallet"), ("Équipe et rôles", "shield"), ("Abonnement", "layers"), ("Intégrations", "api"), ("Paramètres", "settings")]
TENANT = ("Atlas Express", "Plan Pro · Casablanca", "AE")

if __name__ == "__main__":
    kpis = (kpi("Réservations (30 j)", "1 284", "box", "#2563EB", "12,4%") +
            kpi("CA brut (30 j)", "412 560", "wallet", ORANGE, "8,1%", unit=" MAD") +
            kpi("Livrés à l'heure", "96,2", "clock", "#16A34A", "1,4 pt", unit=" %") +
            kpi("Note marketplace", "4,7", "star", "#D97706", foot="312 avis · rang 3 / 41 à Casablanca"))

    vals = [31, 38, 35, 42, 47, 40, 36, 44, 51, 49, 55, 53, 46, 50, 58, 61, 57, 63, 60, 52, 59, 66, 64, 70, 68, 62, 71, 74, 69, 77]
    prev = [28, 30, 33, 35, 32, 36, 34, 38, 37, 40, 41, 39, 42, 44, 43, 41, 45, 47, 46, 44, 48, 50, 49, 47, 51, 52, 50, 53, 54, 55]
    chart = f'''<div class="card" style="grid-column:span 2"><div class="ch"><div><h3>Réservations par jour</h3><div class="muted" style="font-size:12.5px;margin-top:3px">Marketplace + canal direct + API</div></div>
<div style="display:flex;gap:16px;align-items:center"><div class="legend"><span><i style="background:{ORANGE}"></i>Décembre</span><span><i style="background:#2563EB"></i>Novembre</span></div>
<span class="chip">7 j</span><span class="chip on">30 j</span><span class="chip">12 mois</span></div></div>
{area_chart([vals, prev], w=760, h=250, labels=["16 nov","23 nov","30 nov","7 déc","14 déc"], colors=(ORANGE,"#2563EB"), ymax=90)}</div>'''

    parts = [("Livrées", 846, "#16A34A"), ("En transit", 212, "#2563EB"), ("Confirmées", 128, "#7C3AED"), ("En attente", 23, ORANGE), ("Incidents / retours", 75, "#DC2626")]
    dn = f'''<div class="card"><div class="ch"><h3>Statut des expéditions</h3><span class="link">Détails</span></div>
<div style="display:flex;justify-content:center">{donut(parts, 180, 24, ("1 284", "expéditions"))}</div>
<div style="display:grid;gap:9px;margin-top:16px">''' + "".join(
        f'<div style="display:flex;align-items:center;gap:10px;font-size:13px"><i style="width:10px;height:10px;border-radius:3px;background:{c}"></i>{n}<b style="margin-left:auto">{v}</b><span class="muted" style="width:44px;text-align:right">{v*100/1284:.0f}%</span></div>'
        for n, v, c in parts) + '</div></div>'

    pend = [("LS-2026-004871", "Casablanca → Agadir", "Marketplace", "3 colis · 18 kg", "540,00", "00:42", "b-red"),
            ("LS-2026-004869", "Casablanca → Rabat", "API · ShopMaroc", "1 colis · 2 kg", "45,00", "01:15", "b-amber"),
            ("LS-2026-004866", "Mohammedia → Fès", "Marketplace", "2 colis · 9 kg", "128,00", "02:50", "b-gray"),
            ("LS-2026-004862", "Casablanca → Tanger", "Direct", "1 palette · 240 kg", "1 450,00", "03:30", "b-gray")]
    tbl = f'''<div class="card" style="grid-column:span 2"><div class="ch"><h3>Réservations à accepter <span class="badge b-orange">23</span></h3><span class="link">Voir toutes</span></div>
<table><tr><th>Référence</th><th>Trajet</th><th>Montant</th><th>SLA restant</th><th style="text-align:right">Action</th></tr>''' + "".join(
        f'''<tr><td class="ref">{a}</td><td><b>{b}</b><div class="muted" style="font-size:11.5px">{c} · {d}</div></td><td><b>{e}</b> <span class="muted">MAD</span></td>
<td><span class="badge {g}">{icon("clock",12)} {f}</span></td><td style="text-align:right"><a class="btn btn-w btn-sm">Refuser</a> <a class="btn btn-n btn-sm">Accepter</a></td></tr>'''
        for a, b, c, d, e, f, g in pend) + '</table></div>'

    quota = f'''<div class="card"><div class="ch"><h3>Abonnement · Pro</h3><span class="badge b-green">Actif</span></div>
<div class="muted" style="font-size:12.5px;margin:-6px 0 16px">Renouvellement le 01/01/2027 · 1 490 MAD / mois</div><div style="display:grid;gap:15px">''' + "".join(
        f'<div><div style="display:flex;justify-content:space-between;font-size:13px;margin-bottom:6px"><span>{n}</span><b>{u} / {t}</b></div><div class="bar"><i style="width:{u*100/t:.0f}%;background:{"#DC2626" if u/t>.9 else ORANGE if u/t>.75 else "#2563EB"}"></i></div></div>'
        for n, u, t in [("Véhicules", 38, 50), ("Chauffeurs", 56, 60), ("Utilisateurs", 14, 20), ("Agences et hubs", 4, 5)]) + f'''</div>
<a class="btn btn-w" style="width:100%;justify-content:center;margin-top:18px">Passer au plan Entreprise</a></div>'''

    alerts = '<div class="card" style="grid-column:span 2"><div class="ch"><h3>Alertes à traiter</h3><span class="link">Tout voir</span></div><div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">' + "".join(
        f'<div style="display:flex;gap:12px;align-items:center;border:1px solid #EEF1F6;border-radius:12px;padding:12px"><div style="width:38px;height:38px;border-radius:10px;background:{c}1A;color:{c};display:grid;place-items:center;flex-shrink:0">{icon(ic,18)}</div><div><b style="font-size:13px">{t}</b><div class="muted" style="font-size:12px">{d}</div></div></div>'
        for ic, c, t, d in [("file", "#D97706", "Assurance expire dans 7 j", "Véhicule 12345-A-6 · Renault Master"),
                            ("alert", "#DC2626", "Incident : colis endommagé", "LS-2026-004702 · déclaré par le client"),
                            ("users", "#2563EB", "Permis à renouveler", "Hamza B. · catégorie C · J-30"),
                            ("wallet", "#16A34A", "Règlement payé", "Semaine 49 · 58 230 MAD versés")]) + '</div></div>'

    team = '<div class="card"><div class="ch"><h3>Équipe connectée</h3><span class="muted" style="font-size:12.5px">9 / 14</span></div><div style="display:grid;gap:12px">' + "".join(
        f'<div style="display:flex;gap:10px;align-items:center">{avatar(i_, k, 32)}<div style="flex:1"><b style="font-size:13px">{n}</b><div class="muted" style="font-size:11.5px">{r}</div></div><span style="width:8px;height:8px;border-radius:50%;background:{"#16A34A" if on else "#CBD5E1"}"></span></div>'
        for k, (i_, n, r, on) in enumerate([("NE", "Nadia El A.", "Dispatcher · Casablanca", 1), ("OT", "Omar T.", "Commercial", 1),
                                            ("LK", "Leila K.", "Comptable", 0), ("RM", "Rachid M.", "Responsable flotte", 1)])) + '</div></div>'

    content = f'''<div class="ph"><div><h1>Tableau de bord</h1><p>Vue d'ensemble d'Atlas Express · du 16 novembre au 15 décembre 2026</p></div>
<div class="acts"><a class="btn btn-w">{icon("calendar",16)}30 derniers jours</a><a class="btn btn-w">{icon("download",16)}Rapport</a><a class="btn btn-o">{icon("plus",16)}Nouvelle offre</a></div></div>
<div class="grid" style="grid-template-columns:repeat(4,1fr);margin-bottom:18px">{kpis}</div>
<div class="grid" style="grid-template-columns:1fr 1fr 360px;align-items:start;margin-bottom:18px">{chart}{dn}</div>
<div class="grid" style="grid-template-columns:1fr 1fr 360px;align-items:start">{tbl}{quota}{alerts}{team}</div>'''

    html = shell("Transporteur", BIZ_NAV, "Tableau de bord", TENANT, ("Mehdi Alaoui", "Administrateur", "MA", 0), content)
    open("/home/user/design/out/03_admin_transporteur.html", "w").write(html)
