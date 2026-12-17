from common import *

css = BASE_CSS + f"""
body{{background:#fff;width:1440px}}
.wrap{{width:1200px;margin:0 auto}}
.topbar{{background:#081629;color:#94A3B8;font-size:12.5px}}
.topbar .wrap{{display:flex;gap:24px;align-items:center;height:38px}}
.topbar span{{display:flex;align-items:center;gap:7px}}
header.nv{{background:{NAVY};position:relative;z-index:3}}
header.nv .wrap{{display:flex;align-items:center;height:82px;gap:40px}}
header.nv nav{{display:flex;gap:30px;font-weight:500;font-size:14.5px;color:#CBD5E1}}
header.nv nav a.on{{color:{ORANGE};position:relative}}
header.nv nav a.on:after{{content:"";position:absolute;left:0;right:0;bottom:-10px;height:2px;background:{ORANGE}}}
.hero{{background:radial-gradient(1200px 600px at 75% 20%,#1B3A66 0%,{NAVY} 55%);color:#fff;position:relative;overflow:hidden;padding:70px 0 130px}}
.hero:before{{content:"";position:absolute;right:-160px;bottom:-60px;width:900px;height:260px;background:{ORANGE};transform:skewY(-8deg);opacity:.95}}
.hero:after{{content:"";position:absolute;inset:0;background-image:radial-gradient(rgba(255,255,255,.07) 1px,transparent 1px);background-size:22px 22px}}
.hero .wrap{{display:grid;grid-template-columns:1fr 1.05fr;gap:50px;position:relative;z-index:2}}
.pill{{display:inline-flex;align-items:center;gap:8px;border:1px solid rgba(255,255,255,.2);background:rgba(255,255,255,.06);padding:7px 14px;border-radius:99px;font-size:13px;font-weight:500}}
.pill i{{width:8px;height:8px;border-radius:50%;background:{ORANGE};box-shadow:0 0 0 4px rgba(242,107,29,.25)}}
.hero h1{{font-size:54px;line-height:1.08;font-weight:800;letter-spacing:-1.6px;margin:22px 0 18px}}
.hero h1 em{{font-style:normal;color:{ORANGE}}}
.hero p.lead{{font-size:17px;line-height:1.6;color:#CBD5E1;max-width:520px}}
.quote{{margin-top:34px;background:#fff;border-radius:18px;padding:8px;color:#0F172A;box-shadow:0 30px 60px rgba(0,0,0,.35);width:560px}}
.quote .tabs{{display:flex;gap:4px;padding:6px 6px 10px}}
.quote .tabs span{{padding:8px 14px;border-radius:9px;font-weight:600;font-size:13px;color:#64748B;display:flex;gap:7px;align-items:center}}
.quote .tabs span.on{{background:#FFF1E8;color:{ORANGE}}}
.qf{{display:grid;grid-template-columns:1fr 1fr .7fr auto;gap:6px;padding:0 6px 6px}}
.qf div{{background:#F4F6FA;border-radius:10px;padding:10px 12px}}
.qf label{{font-size:11px;color:#64748B;font-weight:600;text-transform:uppercase;letter-spacing:.5px}}
.qf b{{display:block;font-size:14px;margin-top:3px}}
.qf .btn{{height:100%;border-radius:10px}}
.trust{{display:flex;gap:26px;margin-top:26px;font-size:13px;color:#CBD5E1}}
.trust span{{display:flex;align-items:center;gap:7px}}
/* mock stack */
.stack{{position:relative;height:560px}}
.mock{{position:absolute;background:#fff;border-radius:16px;box-shadow:0 30px 70px rgba(0,0,0,.4);color:#0F172A;overflow:hidden}}
.m1{{left:0;top:10px;width:600px;height:400px}}
.m1 .bar-top{{height:34px;background:#F1F4F8;display:flex;align-items:center;gap:6px;padding:0 14px}}
.m1 .bar-top i{{width:10px;height:10px;border-radius:50%;background:#CBD5E1}}
.m2{{right:-10px;top:250px;width:290px;padding:18px}}
.m3{{left:-40px;top:330px;width:270px;padding:16px;display:flex;gap:12px;align-items:center}}
.section{{padding:96px 0}}
.eyebrow{{display:inline-block;background:#FFF1E8;color:{ORANGE};font-weight:700;font-size:12.5px;padding:6px 14px;border-radius:99px;letter-spacing:.3px}}
.st{{text-align:center;max-width:720px;margin:0 auto 52px}}
.st h2,.h2{{font-size:38px;font-weight:800;letter-spacing:-1px;line-height:1.15;margin:14px 0 12px;color:{NAVY}}}
.st p,.sub{{color:#64748B;font-size:16px;line-height:1.6}}
.apps{{display:grid;grid-template-columns:repeat(3,1fr);gap:24px}}
.app-c{{border:1px solid #E7EBF2;border-radius:20px;padding:30px;position:relative;background:#fff;box-shadow:0 10px 30px rgba(15,23,42,.05)}}
.app-c .ic{{width:58px;height:58px;border-radius:16px;display:grid;place-items:center;background:{NAVY};color:#fff;margin-bottom:22px}}
.app-c.hl{{background:{NAVY};color:#fff;border-color:{NAVY}}}
.app-c.hl .ic{{background:{ORANGE}}}
.app-c h3{{font-size:20px;font-weight:700;margin-bottom:6px}}
.app-c .for{{font-size:13px;font-weight:600;color:{ORANGE};margin-bottom:14px}}
.app-c ul{{list-style:none;display:grid;gap:10px;font-size:14px;color:#475569}}
.app-c.hl ul{{color:#CBD5E1}}
.app-c li{{display:flex;gap:10px;align-items:center}}
.app-c li svg{{color:{ORANGE};flex-shrink:0}}
.stats{{background:{NAVY};position:relative;overflow:hidden}}
.stats:after{{content:"";position:absolute;inset:0;background-image:radial-gradient(rgba(255,255,255,.06) 1px,transparent 1px);background-size:22px 22px}}
.stats .wrap{{display:grid;grid-template-columns:repeat(4,1fr);gap:20px;padding:54px 0;position:relative;z-index:1}}
.stat{{border:1px solid rgba(255,255,255,.1);background:rgba(255,255,255,.04);border-radius:16px;padding:24px;display:flex;gap:18px;align-items:center;color:#fff}}
.stat .ic{{width:56px;height:56px;border-radius:14px;border:1.5px dashed {ORANGE};display:grid;place-items:center;color:{ORANGE}}}
.stat b{{font-size:32px;font-weight:800;display:block;letter-spacing:-.8px}}
.stat span{{color:#94A3B8;font-size:13.5px}}
.steps{{display:grid;grid-template-columns:repeat(4,1fr);gap:22px;position:relative}}
.steps:before{{content:"";position:absolute;top:36px;left:12%;right:12%;border-top:2px dashed #F5B48E}}
.step{{text-align:center;position:relative}}
.step .n{{width:72px;height:72px;border-radius:50%;background:#fff;border:2px solid {ORANGE};display:grid;place-items:center;margin:0 auto 20px;color:{ORANGE};box-shadow:0 0 0 8px #FFF5EE}}
.step .k{{font-size:12px;font-weight:700;color:{ORANGE};letter-spacing:1px}}
.step h4{{font-size:18px;margin:6px 0 8px;color:{NAVY}}}
.step p{{font-size:14px;color:#64748B;line-height:1.55;padding:0 10px}}
.split{{display:grid;grid-template-columns:1fr 1fr;gap:70px;align-items:center}}
.feats{{display:grid;grid-template-columns:1fr 1fr;gap:16px 22px;margin:28px 0 32px}}
.feat{{display:flex;gap:12px}}
.feat .ic{{width:40px;height:40px;border-radius:11px;background:#FFF1E8;color:{ORANGE};display:grid;place-items:center;flex-shrink:0}}
.feat b{{display:block;font-size:14.5px;color:{NAVY}}}
.feat span{{font-size:13px;color:#64748B;line-height:1.45}}
.plans{{display:grid;grid-template-columns:repeat(3,1fr);gap:24px;align-items:stretch}}
.plan{{border:1px solid #E7EBF2;border-radius:20px;padding:32px;background:#fff}}
.plan.pro{{background:{NAVY};color:#fff;transform:translateY(-12px);box-shadow:0 30px 60px rgba(11,31,58,.3);position:relative}}
.plan .pr{{font-size:40px;font-weight:800;letter-spacing:-1px;margin:16px 0 4px}}
.plan .pr small{{font-size:14px;font-weight:500;color:#94A3B8}}
.plan ul{{list-style:none;display:grid;gap:11px;margin:22px 0 28px;font-size:14px}}
.plan li{{display:flex;gap:10px;align-items:center}}
.plan li svg{{color:#16A34A}} .plan.pro li svg{{color:{ORANGE}}}
.plan .btn{{width:100%;justify-content:center;padding:13px}}
.cta{{background:linear-gradient(110deg,{ORANGE},#FF8A3D);border-radius:26px;padding:50px 56px;display:flex;align-items:center;justify-content:space-between;color:#fff;position:relative;overflow:hidden}}
.cta:after{{content:"";position:absolute;right:-60px;top:-80px;width:320px;height:320px;border-radius:50%;border:40px solid rgba(255,255,255,.12)}}
footer{{background:#081629;color:#94A3B8;padding:64px 0 26px;margin-top:96px}}
footer .cols{{display:grid;grid-template-columns:1.6fr 1fr 1fr 1fr 1.2fr;gap:40px}}
footer h5{{color:#fff;font-size:15px;margin-bottom:16px}}
footer li{{list-style:none;font-size:13.5px;margin-bottom:10px}}
footer .bottom{{border-top:1px solid rgba(255,255,255,.08);margin-top:44px;padding-top:22px;display:flex;justify-content:space-between;font-size:13px}}
"""

mini_kpis = "".join(
    f'<div style="flex:1;border:1px solid #EEF1F6;border-radius:10px;padding:10px"><div style="font-size:10px;color:#64748B">{l}</div>'
    f'<div style="font-weight:800;font-size:17px;margin-top:2px">{v}</div><div style="font-size:10px;color:#16A34A;font-weight:600">{d}</div></div>'
    for l, v, d in [("Réservations", "1 284", "▲ 12%"), ("Livrés à l'heure", "96,2%", "▲ 1,4 pt"), ("CA brut", "412k MAD", "▲ 8%")])

mock1 = f"""<div class="mock m1"><div class="bar-top"><i></i><i></i><i></i>
<div style="margin-left:14px;background:#fff;border-radius:6px;padding:3px 12px;font-size:10.5px;color:#64748B">business.logisphere.ma/tableau-de-bord</div></div>
<div style="display:flex;height:366px">
<div style="width:120px;background:{NAVY};padding:14px 10px">{logo(True,18).replace('class="logo"','class="logo" style="font-size:12.5px;gap:5px"')}
<div style="margin-top:16px;display:grid;gap:6px">""" + "".join(
    f'<div style="height:22px;border-radius:6px;background:{"#F26B1D" if i==0 else "rgba(255,255,255,.07)"}"></div>' for i in range(8)) + f"""</div></div>
<div style="flex:1;padding:14px;background:#F7F9FC"><div style="font-weight:800;font-size:14px;margin-bottom:10px">Bonjour, Atlas Express 👋</div>
<div style="display:flex;gap:8px">{mini_kpis}</div>
<div style="background:#fff;border:1px solid #EEF1F6;border-radius:10px;margin-top:10px;padding:8px">
{area_chart([[30,42,38,55,49,62,58,71,66,80,76,92]], w=440, h=130, colors=(ORANGE,))}</div>
<div style="display:flex;gap:8px;margin-top:8px">""" + "".join(
    f'<div style="flex:1;background:#fff;border:1px solid #EEF1F6;border-radius:8px;padding:8px;font-size:10px;display:flex;justify-content:space-between"><span class="ref" style="font-size:9.5px">{r}</span><span class="badge {b}" style="font-size:9px;padding:2px 7px">{s}</span></div>'
    for r, b, s in [("LS-4812", "b-blue", "En transit"), ("LS-4807", "b-green", "Livré")]) + """</div></div></div></div>"""

mock2 = f"""<div class="mock m2"><div style="display:flex;justify-content:space-between;align-items:center">
<div><div style="font-size:11px;color:#64748B">Suivi colis</div><div class="ref">LS-2026-004812</div></div><span class="badge b-orange">En tournée</span></div>
<div style="margin:16px 0 6px;display:grid;gap:12px">""" + "".join(
    f'<div style="display:flex;gap:10px;align-items:center"><div style="width:22px;height:22px;border-radius:50%;background:{c};display:grid;place-items:center;color:#fff">{icon("check",12,"#fff",3) if c!="#E2E8F0" else ""}</div>'
    f'<div style="flex:1"><div style="font-size:12.5px;font-weight:600">{t}</div><div style="font-size:11px;color:#94A3B8">{s}</div></div></div>'
    for t, s, c in [("Collecté à Casablanca", "Aujourd'hui · 08:12", "#16A34A"), ("Hub Settat", "Aujourd'hui · 10:40", "#16A34A"),
                    ("En tournée · Marrakech", "ETA 15:30 – 16:00", ORANGE), ("Livré", "—", "#E2E8F0")]) + "</div></div>"

mock3 = f"""<div class="mock m3"><div style="width:44px;height:44px;border-radius:12px;background:#DCFCE7;display:grid;place-items:center;color:#16A34A">{icon('shield',22)}</div>
<div><div style="font-weight:700;font-size:14px">Paiement sécurisé</div><div style="font-size:12px;color:#64748B">Fonds libérés après livraison</div></div></div>"""

apps = [
    ("Marketplace", "Pour les clients particuliers et professionnels", "globe", False,
     ["Comparer les transporteurs vérifiés", "Devis instantané et réservation en ligne", "Paiement carte, virement ou contre-remboursement", "Suivi en temps réel et preuve de livraison"]),
    ("Business", "Pour les transporteurs (SaaS multi-tenant)", "layers", True,
     ["Offres, grilles tarifaires et clients", "Planification, tournées et dispatch", "Flotte, chauffeurs, hubs et agences", "Règlements, commissions et reporting"]),
    ("Driver", "Pour les chauffeurs, même hors connexion", "phone", False,
     ["Missions du jour et itinéraires", "Scan des colis à chaque étape", "Signature, photo et code OTP", "Encaissement COD et incidents"]),
]
apps_html = "".join(f"""<div class="app-c {'hl' if hl else ''}"><div class="ic">{icon(ic,28)}</div><h3>LogiSphere {n}</h3>
<div class="for">{f}</div><ul>{''.join(f'<li>{icon("check",16,sw=2.6)}{x}</li>' for x in li)}</ul>
<div style="margin-top:24px;font-weight:600;color:{ORANGE};display:flex;gap:6px;align-items:center">Découvrir {icon('arrow',16)}</div></div>"""
                    for n, f, ic, hl, li in apps)

stats = "".join(f'<div class="stat"><div class="ic">{icon(ic,26)}</div><div><b>{v}</b><span>{l}</span></div></div>' for ic, v, l in
                [("box", "50k+", "Colis livrés"), ("truck", "250+", "Transporteurs vérifiés"), ("pin", "12", "Villes couvertes"), ("clock", "96%", "Livrés à l'heure")])

steps = "".join(f'<div class="step"><div class="n">{icon(ic,28)}</div><div class="k">ÉTAPE {i+1}</div><h4>{t}</h4><p>{d}</p></div>' for i, (ic, t, d) in enumerate([
    ("search", "Comparez", "Indiquez départ, arrivée et colis : les offres des transporteurs s'affichent avec prix et délai."),
    ("card", "Réservez et payez", "Paiement sécurisé : le montant n'est versé au transporteur qu'après la livraison."),
    ("map", "Suivez en direct", "Chaque scan met à jour le suivi. Le destinataire reçoit un lien sans créer de compte."),
    ("check", "Recevez", "Livraison confirmée par signature, photo ou code OTP. Notez votre transporteur.")]))

feats = "".join(f'<div class="feat"><div class="ic">{icon(ic,20)}</div><div><b>{t}</b><span>{d}</span></div></div>' for ic, t, d in [
    ("tag", "Offres et tarifs", "Grilles par zone, poids et volume"),
    ("route", "Dispatch intelligent", "Tournées, affectations, temps réel"),
    ("building", "Hubs et agences", "Scans d'entrée, de sortie, inventaires"),
    ("wallet", "Finance claire", "Règlements, commissions, COD"),
    ("users", "Rôles et équipes", "Admin, dispatcher, comptable…"),
    ("api", "API et webhooks", "E-commerce et partenaires")])

dash_preview = f"""<div style="position:relative">
<div style="position:absolute;inset:30px -30px -30px 30px;background:{ORANGE};border-radius:24px"></div>
<div class="card" style="position:relative;border-radius:20px;padding:22px;box-shadow:0 30px 60px rgba(11,31,58,.18)">
<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px"><b style="font-size:15px">Tournées du jour</b><span class="chip on">Aujourd'hui</span></div>
<table><tr><th>Chauffeur</th><th>Tournée</th><th>Progression</th><th>Statut</th></tr>""" + "".join(
    f'<tr><td><div style="display:flex;gap:8px;align-items:center">{avatar(a,i,28)}<b style="font-size:13px">{n}</b></div></td><td class="ref">{t}</td>'
    f'<td style="width:150px"><div class="bar"><i style="width:{p}%;background:{c}"></i></div><small class="muted">{p}% · {s}</small></td><td><span class="badge {b}">{st}</span></td></tr>'
    for i, (a, n, t, p, s, c, b, st) in enumerate([
        ("YA", "Youssef A.", "T-CASA-07", 72, "13/18 arrêts", ORANGE, "b-blue", "En cours"),
        ("KM", "Karim M.", "T-RBT-02", 100, "11/11 arrêts", "#16A34A", "b-green", "Terminée"),
        ("SE", "Sara E.", "T-CASA-09", 35, "6/17 arrêts", ORANGE, "b-amber", "Retard 12 min"),
        ("HB", "Hamza B.", "T-MRK-03", 54, "7/13 arrêts", ORANGE, "b-blue", "En cours")])) + """</table></div></div>"""

def plan(name, price, unit, desc, li, pro=False):
    return f"""<div class="plan {'pro' if pro else ''}">{'<span class="badge b-orange" style="position:absolute;top:24px;right:24px">Le plus choisi</span>' if pro else ''}
<div style="font-weight:700;font-size:18px">{name}</div><div class="{'muted' if not pro else ''}" style="font-size:13.5px;margin-top:6px;{'color:#94A3B8' if pro else ''}">{desc}</div>
<div class="pr">{price}<small> {unit}</small></div><div style="font-size:12.5px;color:#94A3B8">+ commission par réservation marketplace</div>
<ul>{''.join(f'<li>{icon("check",16,sw=2.6)}{x}</li>' for x in li)}</ul>
<a class="btn {'btn-o' if pro else 'btn-w'}">{'Démarrer l’essai gratuit' if pro else 'Choisir ' + name}</a></div>"""

plans = (plan("Starter", "490", "MAD / mois", "Pour démarrer sur la marketplace.", ["10 véhicules · 15 chauffeurs", "5 utilisateurs", "Profil marketplace", "Application Driver"]) +
         plan("Pro", "1 490", "MAD / mois", "Pour les transporteurs en croissance.", ["50 véhicules · 60 chauffeurs", "20 utilisateurs", "Dispatch et tournées", "Hubs, agences, COD", "Reporting avancé"], True) +
         plan("Entreprise", "Sur devis", "", "Réseaux multi-agences et partenaires.", ["Quotas sur mesure", "API, webhooks et SSO", "Sous-traitance et douane", "Accompagnement dédié"]))

html = f"""<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><style>{css}</style></head><body>
<div class="topbar"><div class="wrap"><span>{icon('pin',14,'#F26B1D')}Casablanca, Maroc</span><span>{icon('chat',14,'#F26B1D')}contact@logisphere.ma</span>
<span>{icon('clock',14,'#F26B1D')}Lun – Sam · 8h00 – 19h00</span><span style="margin-left:auto">FR · العربية · EN</span></div></div>
<header class="nv"><div class="wrap">{logo(True,38)}<nav><a class="on">Accueil</a><a>Fonctionnalités</a><a>Transporteurs</a><a>Tarifs</a><a>Suivre un colis</a><a>Contact</a></nav>
<div style="margin-left:auto;display:flex;gap:12px;align-items:center"><a style="color:#fff;font-weight:600;font-size:14px">Se connecter</a><a class="btn btn-o">Demander une démo {icon('arrow',16)}</a></div></div></header>
<section class="hero"><div class="wrap"><div>
<span class="pill"><i></i>Marketplace logistique + TMS SaaS · Maroc</span>
<h1>Expédiez, transportez,<br>livrez. <em>Tout au même<br>endroit.</em></h1>
<p class="lead">LogiSphere relie les clients aux transporteurs vérifiés et donne à chaque transporteur son propre espace pour gérer offres, flotte, chauffeurs, tournées et paiements.</p>
<div class="quote"><div class="tabs"><span class="on">{icon('tag',15)}Comparer un envoi</span><span>{icon('search',15)}Suivre un colis</span></div>
<div class="qf"><div><label>Départ</label><b>Casablanca</b></div><div><label>Arrivée</label><b>Marrakech</b></div><div><label>Poids</label><b>4,5 kg</b></div>
<a class="btn btn-o">{icon('search',16)}Voir les offres</a></div></div>
<div class="trust"><span>{icon('shield',16,'#F26B1D')}Transporteurs vérifiés</span><span>{icon('lock',16,'#F26B1D')}Paiement sécurisé</span><span>{icon('wifioff',16,'#F26B1D')}App chauffeur hors connexion</span></div>
</div><div class="stack">{mock1}{mock2}{mock3}</div></div></section>

<section class="section"><div class="wrap"><div class="st"><span class="eyebrow">Une plateforme, trois applications</span>
<h2>Chaque acteur de la livraison a son espace</h2><p>Clients, transporteurs et chauffeurs travaillent sur les mêmes données, en temps réel, chacun avec les droits de son rôle.</p></div>
<div class="apps">{apps_html}</div></div></section>

<section class="stats"><div class="wrap">{stats}</div></section>

<section class="section"><div class="wrap"><div class="st"><span class="eyebrow">Comment ça marche</span><h2>De la demande de devis à la livraison</h2>
<p>Un parcours simple pour le client, une exécution maîtrisée pour le transporteur.</p></div><div class="steps">{steps}</div></div></section>

<section class="section" style="background:#F7F9FC"><div class="wrap split"><div><span class="eyebrow">Pour les transporteurs</span>
<h2 class="h2">Votre TMS complet, sans installation</h2><p class="sub">Un espace isolé et sécurisé pour votre entreprise : vos données restent les vôtres, vos équipes y accèdent selon leur rôle.</p>
<div class="feats">{feats}</div><div style="display:flex;gap:12px"><a class="btn btn-n">Devenir transporteur partenaire {icon('arrow',16)}</a><a class="btn btn-w">Voir une démo</a></div></div>
{dash_preview}</div></section>

<section class="section"><div class="wrap"><div class="st"><span class="eyebrow">Tarifs</span><h2>Des abonnements simples pour les transporteurs</h2>
<p>Essai gratuit de 14 jours. Sans engagement. Les clients n'ont rien à payer pour utiliser la marketplace.</p></div><div class="plans">{plans}</div></div></section>

<section><div class="wrap"><div class="cta"><div style="position:relative;z-index:1"><h2 style="font-size:34px;font-weight:800;letter-spacing:-.8px">Prêt à digitaliser vos livraisons ?</h2>
<p style="font-size:16px;margin-top:8px;opacity:.9">Créez votre espace transporteur en 10 minutes ou envoyez votre premier colis dès aujourd'hui.</p></div>
<div style="display:flex;gap:12px;position:relative;z-index:1"><a class="btn" style="background:#fff;color:{NAVY};padding:14px 22px">Envoyer un colis</a><a class="btn btn-n" style="padding:14px 22px">Créer mon espace transporteur</a></div></div></div></section>

<footer><div class="wrap"><div class="cols"><div>{logo(True,36)}<p style="margin-top:16px;font-size:13.5px;line-height:1.6;max-width:280px">La marketplace logistique et le TMS SaaS des transporteurs marocains.</p></div>
<div><h5>Produit</h5><li>Marketplace</li><li>Business</li><li>Driver</li><li>API</li></div>
<div><h5>Entreprise</h5><li>À propos</li><li>Carrières</li><li>Presse</li><li>Contact</li></div>
<div><h5>Ressources</h5><li>Centre d'aide</li><li>Documentation API</li><li>Statut du service</li><li>Blog</li></div>
<div><h5>Newsletter</h5><div style="display:flex;background:rgba(255,255,255,.06);border-radius:10px;padding:5px"><span style="padding:9px;font-size:13px;flex:1">Votre e-mail</span><a class="btn btn-o btn-sm">OK</a></div></div></div>
<div class="bottom"><span>© 2026 LogiSphere. Tous droits réservés.</span><span>Mentions légales · Confidentialité · CGU</span></div></div></footer>
</body></html>"""

open("/home/user/design/out/01_accueil.html", "w").write(html)
