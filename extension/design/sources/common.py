"""Shared design system for LogiSphere mockups (HTML/CSS rendered to PNG)."""

NAVY = "#0B1F3A"
NAVY2 = "#13294B"
ORANGE = "#F26B1D"

ICONS = {
    "home": '<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
    "box": '<path d="M21 8 12 3 3 8v8l9 5 9-5z"/><path d="M3 8l9 5 9-5M12 13v8"/>',
    "truck": '<path d="M2 6h11v10H2zM13 10h4l4 4v2h-8z"/><circle cx="6" cy="18" r="2"/><circle cx="17" cy="18" r="2"/>',
    "map": '<path d="M9 4 3 6v14l6-2 6 2 6-2V4l-6 2z"/><path d="M9 4v14M15 6v14"/>',
    "users": '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.8-3.5 3.4-5.5 6.5-5.5s5.7 2 6.5 5.5"/><circle cx="17" cy="9" r="2.5"/><path d="M17 14.5c2.3.2 4 1.8 4.5 4.5"/>',
    "route": '<circle cx="6" cy="19" r="2"/><circle cx="18" cy="5" r="2"/><path d="M8 19h8.5a3.5 3.5 0 0 0 0-7h-9a3.5 3.5 0 0 1 0-7H16"/>',
    "wallet": '<rect x="3" y="6" width="18" height="14" rx="2"/><path d="M3 10h18M16 15h2"/><path d="M6 6l9-3 1 3"/>',
    "file": '<path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8z"/><path d="M14 3v5h5M8 13h8M8 17h5"/>',
    "settings": '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    "chart": '<path d="M3 3v18h18"/><path d="M7 15l4-4 3 3 6-7"/>',
    "bell": '<path d="M6 8a6 6 0 1 1 12 0c0 7 3 8 3 8H3s3-1 3-8"/><path d="M10 20a2 2 0 0 0 4 0"/>',
    "search": '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
    "shield": '<path d="M12 3 4 6v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V6z"/><path d="m9 12 2 2 4-4"/>',
    "headset": '<path d="M4 14v-2a8 8 0 0 1 16 0v2"/><rect x="2.5" y="13" width="4" height="7" rx="1.5"/><rect x="17.5" y="13" width="4" height="7" rx="1.5"/>',
    "plus": '<path d="M12 5v14M5 12h14"/>',
    "clock": '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    "alert": '<path d="M12 3 2 20h20z"/><path d="M12 10v4M12 17h.01"/>',
    "check": '<path d="m5 12 5 5 9-10"/>',
    "scan": '<path d="M3 7V4h3M21 7V4h-3M3 17v3h3M21 17v3h-3M7 8v8M10 8v8M13 8v8M17 8v8"/>',
    "building": '<path d="M4 21V5l8-2v18M12 8h8v13M8 8h.01M8 12h.01M8 16h.01M16 12h.01M16 16h.01M2 21h20"/>',
    "tag": '<path d="M3 12V4h8l10 10-8 8z"/><circle cx="7.5" cy="7.5" r="1.5"/>',
    "card": '<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20M6 15h4"/>',
    "download": '<path d="M12 4v11M7 10l5 5 5-5M4 20h16"/>',
    "globe": '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18"/>',
    "phone": '<rect x="6" y="2" width="12" height="20" rx="2.5"/><path d="M11 18h2"/>',
    "star": '<path d="m12 3 2.8 5.8 6.2.9-4.5 4.4 1 6.2L12 17.4 6.5 20.3l1-6.2L3 9.7l6.2-.9z"/>',
    "pin": '<path d="M12 21s7-6.2 7-12a7 7 0 1 0-14 0c0 5.8 7 12 7 12z"/><circle cx="12" cy="9" r="2.5"/>',
    "arrow": '<path d="M5 12h14M13 6l6 6-6 6"/>',
    "filter": '<path d="M3 5h18l-7 8v6l-4 2v-8z"/>',
    "camera": '<path d="M4 7h3l2-3h6l2 3h3a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1z"/><circle cx="12" cy="13" r="3.5"/>',
    "pen": '<path d="M4 20h4L19 9l-4-4L4 16z"/>',
    "wifioff": '<path d="M2 8.5a15 15 0 0 1 5-3M22 8.5a15 15 0 0 0-11-4M5 12a10 10 0 0 1 4-2.3M19 12a10 10 0 0 0-3.5-2M8.5 15.5a5 5 0 0 1 7 0M12 19h.01M3 3l18 18"/>',
    "chat": '<path d="M4 5h16v11H9l-5 4z"/>',
    "layers": '<path d="m12 3 9 5-9 5-9-5z"/><path d="m3 13 9 5 9-5"/>',
    "lock": '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
    "api": '<path d="M8 7 3 12l5 5M16 7l5 5-5 5M14 4l-4 16"/>',
    "dots": '<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
    "calendar": '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>',
    "refresh": '<path d="M20 11a8 8 0 0 0-14.9-3M4 4v4h4M4 13a8 8 0 0 0 14.9 3M20 20v-4h-4"/>',
}


def icon(name, size=18, color="currentColor", sw=1.8):
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" '
            f'stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">{ICONS[name]}</svg>')


def logo(dark_bg=True, size=34):
    txt = "#fff" if dark_bg else NAVY
    return f'''<div class="logo"><svg width="{size}" height="{size}" viewBox="0 0 40 40">
<circle cx="20" cy="20" r="13" fill="{ORANGE}"/>
<path d="M11 20a9 9 0 0 1 9-9" stroke="#fff" stroke-width="2.6" fill="none" stroke-linecap="round" opacity=".9"/>
<ellipse cx="20" cy="20" rx="19" ry="7.5" fill="none" stroke="{txt}" stroke-width="2.4" transform="rotate(-25 20 20)"/>
<circle cx="35.5" cy="12.5" r="2.6" fill="{txt}"/></svg>
<span style="color:{txt}">Logi<b style="color:{ORANGE}">Sphere</b></span></div>'''


BASE_CSS = f"""
*{{box-sizing:border-box;margin:0;padding:0}}
body{{font-family:Inter,sans-serif;color:#0F172A;background:#F4F6FA;-webkit-font-smoothing:antialiased;font-size:14px}}
.logo{{display:flex;align-items:center;gap:10px;font-weight:800;font-size:22px;letter-spacing:-.5px}}
.logo b{{font-weight:800}}
.badge{{display:inline-flex;align-items:center;gap:6px;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:600;white-space:nowrap}}
.badge:before{{content:"";width:6px;height:6px;border-radius:50%;background:currentColor}}
.b-green{{background:#DCFCE7;color:#15803D}} .b-blue{{background:#DBEAFE;color:#1D4ED8}}
.b-amber{{background:#FEF3C7;color:#B45309}} .b-red{{background:#FEE2E2;color:#B91C1C}}
.b-gray{{background:#E2E8F0;color:#475569}} .b-orange{{background:#FFEDD5;color:#C2410C}}
.b-violet{{background:#EDE9FE;color:#6D28D9}}
.btn{{display:inline-flex;align-items:center;gap:8px;padding:10px 16px;border-radius:10px;font-weight:600;font-size:13.5px;border:1px solid transparent;white-space:nowrap}}
.btn-o{{background:{ORANGE};color:#fff;box-shadow:0 6px 16px rgba(242,107,29,.28)}}
.btn-n{{background:{NAVY};color:#fff}}
.btn-w{{background:#fff;color:#0F172A;border-color:#E2E8F0}}
.btn-sm{{padding:6px 11px;font-size:12.5px;border-radius:8px}}
.muted{{color:#64748B}}
/* app shell */
.app{{display:flex;width:1440px;min-height:100vh}}
.side{{width:252px;background:{NAVY};color:#CBD5E1;padding:24px 16px;display:flex;flex-direction:column;flex-shrink:0;position:relative}}
.side .logo{{padding:0 8px 22px;font-size:21px}}
.tenant{{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.08);border-radius:12px;padding:10px 12px;display:flex;align-items:center;gap:10px;margin-bottom:22px}}
.tenant .av{{width:32px;height:32px;border-radius:8px;background:{ORANGE};color:#fff;display:grid;place-items:center;font-weight:800;font-size:13px}}
.tenant small{{display:block;color:#94A3B8;font-size:11px}}
.tenant div b{{color:#fff;font-size:13px}}
.nav-t{{font-size:10.5px;letter-spacing:1.2px;text-transform:uppercase;color:#64748B;padding:14px 12px 8px;font-weight:700}}
.nav a{{display:flex;align-items:center;gap:12px;padding:10px 12px;border-radius:10px;font-weight:500;font-size:13.5px;color:#CBD5E1;margin-bottom:2px}}
.nav a.on{{background:{ORANGE};color:#fff;box-shadow:0 6px 16px rgba(242,107,29,.35)}}
.nav a .cnt{{margin-left:auto;background:rgba(255,255,255,.12);color:#fff;font-size:11px;padding:2px 8px;border-radius:99px}}
.nav a.on .cnt{{background:rgba(255,255,255,.25)}}
.side .me{{margin-top:auto;display:flex;align-items:center;gap:10px;padding:12px;border-radius:12px;background:rgba(255,255,255,.05)}}
.avatar{{width:36px;height:36px;border-radius:50%;display:grid;place-items:center;font-weight:700;color:#fff;font-size:13px;flex-shrink:0}}
.side .me b{{color:#fff;font-size:13px;display:block}} .side .me small{{font-size:11.5px;color:#94A3B8}}
.main{{flex:1;display:flex;flex-direction:column;min-width:0}}
.top{{height:68px;background:#fff;border-bottom:1px solid #E7EBF2;display:flex;align-items:center;padding:0 28px;gap:16px}}
.searchbox{{white-space:nowrap;overflow:hidden;display:flex;align-items:center;gap:10px;background:#F4F6FA;border:1px solid #E7EBF2;border-radius:10px;padding:9px 14px;width:380px;color:#94A3B8;font-size:13px}}
.searchbox kbd{{margin-left:auto;font-family:Inter;font-size:11px;background:#fff;border:1px solid #E2E8F0;border-radius:5px;padding:1px 6px;color:#64748B}}
.iconbtn{{width:40px;height:40px;border-radius:10px;border:1px solid #E7EBF2;display:grid;place-items:center;color:#475569;position:relative;background:#fff}}
.iconbtn .dot{{position:absolute;top:8px;right:9px;width:8px;height:8px;border-radius:50%;background:{ORANGE};border:2px solid #fff}}
.lang{{font-size:13px;font-weight:600;color:#475569;border:1px solid #E7EBF2;border-radius:10px;padding:9px 12px}}
.content{{padding:26px 28px 32px}}
.ph{{display:flex;align-items:flex-end;justify-content:space-between;margin-bottom:22px}}
.ph h1{{font-size:24px;font-weight:800;letter-spacing:-.5px}}
.ph p{{color:#64748B;margin-top:4px}}
.ph .acts{{display:flex;gap:10px}}
.grid{{display:grid;gap:18px}} .grid>*{{min-width:0}}
.card{{background:#fff;border:1px solid #E7EBF2;border-radius:16px;padding:20px;box-shadow:0 1px 2px rgba(15,23,42,.03)}}
.card h3{{font-size:15px;font-weight:700;display:flex;align-items:center;gap:8px}}
.ch{{display:flex;justify-content:space-between;align-items:center;margin-bottom:16px}}
.ch .link{{color:{ORANGE};font-weight:600;font-size:13px}}
.kpi{{display:flex;flex-direction:column;gap:10px;position:relative;overflow:hidden}}
.kpi .ic{{width:42px;height:42px;border-radius:12px;display:grid;place-items:center}}
.kpi .row{{display:flex;justify-content:space-between;align-items:flex-start}}
.kpi .lbl{{color:#64748B;font-size:13px;font-weight:500}}
.kpi .val{{font-size:26px;font-weight:800;letter-spacing:-.6px}}
.kpi .val small{{font-size:14px;font-weight:600;color:#64748B;margin-left:3px}}
.delta{{font-size:12px;font-weight:600}}
.up{{color:#16A34A}} .down{{color:#DC2626}}
table{{width:100%;border-collapse:collapse}}
th{{text-align:left;font-size:11.5px;text-transform:uppercase;letter-spacing:.6px;color:#94A3B8;font-weight:600;padding:0 12px 10px;border-bottom:1px solid #EEF1F6}}
td{{white-space:nowrap;padding:13px 12px;border-bottom:1px solid #F1F4F8;font-size:13.5px;vertical-align:middle}}
tr:last-child td{{border-bottom:0}}
.ref{{font-family:'JetBrains Mono';font-size:12.5px;font-weight:600;color:{NAVY2}}}
.bar{{height:8px;background:#EEF1F6;border-radius:99px;overflow:hidden}}
.bar i{{display:block;height:100%;border-radius:99px;background:{ORANGE}}}
.chip{{white-space:nowrap;display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:9px;background:#F4F6FA;font-size:12.5px;font-weight:600;color:#475569;border:1px solid #E7EBF2}}
.chip.on{{background:{NAVY};color:#fff;border-color:{NAVY}}}
.legend{{display:flex;gap:16px;font-size:12.5px;color:#475569}}
.legend span{{white-space:nowrap;display:flex;align-items:center;gap:6px}}
.legend i{{width:10px;height:10px;border-radius:3px;display:inline-block}}
"""

COLORS = ["#2563EB", "#F26B1D", "#16A34A", "#D97706", "#DC2626", "#7C3AED", "#0891B2", "#DB2777"]


def avatar(initials, i=0, size=36):
    c = COLORS[i % len(COLORS)]
    return f'<div class="avatar" style="background:{c};width:{size}px;height:{size}px">{initials}</div>'


def shell(title, nav, active, tenant, user, content, top_extra="", app_label="Business"):
    items = ""
    for item in nav:
        if isinstance(item, str):
            items += f'<div class="nav-t">{item}</div>'
            continue
        name, ic, *cnt = item
        c = f'<span class="cnt">{cnt[0]}</span>' if cnt else ""
        items += f'<a class="{"on" if name == active else ""}">{icon(ic, 18)}{name}{c}</a>'
    t_name, t_sub, t_ini = tenant
    u_name, u_role, u_ini, u_i = user
    return f"""<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><title>{title}</title>
<style>{BASE_CSS}</style></head><body><div class="app">
<aside class="side">{logo(True)}
<div class="tenant"><div class="av">{t_ini}</div><div><b>{t_name}</b><small>{t_sub}</small></div>
<span style="margin-left:auto;color:#64748B">{icon('dots',16)}</span></div>
<nav class="nav">{items}</nav>
<div class="me">{avatar(u_ini, u_i)}<div><b>{u_name}</b><small>{u_role}</small></div></div>
</aside><div class="main">
<header class="top"><div class="searchbox">{icon('search',16)}Rechercher une réservation, un colis…<kbd>Ctrl K</kbd></div>
<div style="flex:1"></div>{top_extra}
<div class="lang">FR · العربية</div>
<div class="iconbtn">{icon('chat',18)}</div><div class="iconbtn">{icon('bell',18)}<span class="dot"></span></div>
</header><div class="content">{content}</div></div></div></body></html>"""


def kpi(label, value, ic, color, delta=None, up=True, unit="", foot=None):
    d = ""
    if delta:
        d = f'<span class="delta {"up" if up else "down"}">{"▲" if up else "▼"} {delta}</span> <span class="muted" style="font-size:12px">vs mois dernier</span>'
    if foot:
        d = f'<span class="muted" style="font-size:12px">{foot}</span>'
    return f"""<div class="card kpi"><div class="row"><span class="lbl">{label}</span>
<div class="ic" style="background:{color}1A;color:{color}">{icon(ic, 20)}</div></div>
<div class="val">{value}<small>{unit}</small></div><div>{d}</div></div>"""


def area_chart(series, w=640, h=220, labels=None, colors=(ORANGE, "#2563EB"), ymax=None, grid=4, fill=True):
    """series: list of lists of numbers."""
    pad_l, pad_b, pad_t = 36, 26, 8
    n = len(series[0])
    ymax = ymax or max(max(s) for s in series) * 1.15
    cw, chh = w - pad_l - 6, h - pad_b - pad_t
    out = [f'<svg width="100%" viewBox="0 0 {w} {h}" style="display:block">']
    out.append('<defs>' + "".join(
        f'<linearGradient id="g{i}" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="{c}" stop-opacity=".22"/>'
        f'<stop offset="1" stop-color="{c}" stop-opacity="0"/></linearGradient>' for i, c in enumerate(colors)) + '</defs>')
    for g in range(grid + 1):
        y = pad_t + chh * g / grid
        v = ymax * (1 - g / grid)
        out.append(f'<line x1="{pad_l}" x2="{w-6}" y1="{y:.1f}" y2="{y:.1f}" stroke="#EEF1F6"/>')
        lab = f"{v/1000:.0f}k" if ymax >= 2000 else f"{v:.0f}"
        out.append(f'<text x="{pad_l-8}" y="{y+4:.1f}" font-size="10.5" fill="#94A3B8" text-anchor="end">{lab}</text>')
    if labels:
        step = max(1, n // len(labels)) if len(labels) < n else 1
        for i, lab in enumerate(labels):
            idx = i * step if len(labels) < n else i
            x = pad_l + cw * idx / (n - 1)
            out.append(f'<text x="{x:.1f}" y="{h-6}" font-size="10.5" fill="#94A3B8" text-anchor="middle">{lab}</text>')
    for si, s in enumerate(series):
        pts = [(pad_l + cw * i / (n - 1), pad_t + chh * (1 - v / ymax)) for i, v in enumerate(s)]
        # smooth path
        d = f"M{pts[0][0]:.1f},{pts[0][1]:.1f}"
        for i in range(1, n):
            x0, y0 = pts[i - 1]; x1, y1 = pts[i]
            cx = (x0 + x1) / 2
            d += f" C{cx:.1f},{y0:.1f} {cx:.1f},{y1:.1f} {x1:.1f},{y1:.1f}"
        c = colors[si % len(colors)]
        if fill and si == 0:
            out.append(f'<path d="{d} L{pts[-1][0]:.1f},{pad_t+chh} L{pts[0][0]:.1f},{pad_t+chh}Z" fill="url(#g{si})"/>')
        dash = '' if si == 0 else ' stroke-dasharray="5 5"'
        out.append(f'<path d="{d}" fill="none" stroke="{c}" stroke-width="2.6"{dash} stroke-linecap="round"/>')
        if si == 0:
            x, y = pts[-4]
            out.append(f'<line x1="{x:.1f}" x2="{x:.1f}" y1="{pad_t}" y2="{pad_t+chh}" stroke="{c}" stroke-dasharray="3 3" opacity=".5"/>')
            out.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="5.5" fill="#fff" stroke="{c}" stroke-width="3"/>')
            out.append(f'<rect x="{x-38:.1f}" y="{y-40:.1f}" width="76" height="26" rx="7" fill="{NAVY}"/>'
                       f'<text x="{x:.1f}" y="{y-23:.1f}" font-size="12" font-weight="700" fill="#fff" text-anchor="middle">{s[-4]:,}'.replace(",", " ") + '</text>')
    out.append('</svg>')
    return "".join(out)


def bar_chart(groups, labels, w=640, h=230, colors=("#0B1F3A", ORANGE), stacked=True, ymax=None):
    pad_l, pad_b, pad_t = 40, 26, 8
    n = len(labels)
    totals = [sum(g[i] for g in groups) if stacked else max(g[i] for g in groups) for i in range(n)]
    ymax = ymax or max(totals) * 1.15
    cw, chh = w - pad_l - 6, h - pad_b - pad_t
    out = [f'<svg width="100%" viewBox="0 0 {w} {h}" style="display:block">']
    for g in range(5):
        y = pad_t + chh * g / 4
        v = ymax * (1 - g / 4)
        out.append(f'<line x1="{pad_l}" x2="{w-6}" y1="{y:.1f}" y2="{y:.1f}" stroke="#EEF1F6"/>')
        out.append(f'<text x="{pad_l-8}" y="{y+4:.1f}" font-size="10.5" fill="#94A3B8" text-anchor="end">{v/1000:.0f}k</text>')
    slot = cw / n
    bw = slot * (0.5 if stacked else 0.3)
    for i in range(n):
        x = pad_l + slot * i + (slot - (bw if stacked else bw * len(groups) + 4)) / 2
        base = pad_t + chh
        for gi, g in enumerate(groups):
            bh = chh * g[i] / ymax
            if stacked:
                r = 5 if gi == len(groups) - 1 else 0
                out.append(f'<rect x="{x:.1f}" y="{base-bh:.1f}" width="{bw:.1f}" height="{bh:.1f}" rx="{r}" fill="{colors[gi]}"/>')
                base -= bh
            else:
                xx = x + gi * (bw + 4)
                out.append(f'<rect x="{xx:.1f}" y="{base-bh:.1f}" width="{bw:.1f}" height="{bh:.1f}" rx="4" fill="{colors[gi]}"/>')
        out.append(f'<text x="{pad_l+slot*i+slot/2:.1f}" y="{h-6}" font-size="10.5" fill="#94A3B8" text-anchor="middle">{labels[i]}</text>')
    out.append('</svg>')
    return "".join(out)


def donut(parts, size=170, thick=22, center=("", "")):
    import math
    total = sum(v for _, v, _ in parts)
    r = (size - thick) / 2
    c = 2 * math.pi * r
    out = [f'<svg width="{size}" height="{size}" viewBox="0 0 {size} {size}"><g transform="rotate(-90 {size/2} {size/2})">']
    off = 0
    for _, v, col in parts:
        ln = c * v / total
        out.append(f'<circle cx="{size/2}" cy="{size/2}" r="{r}" fill="none" stroke="{col}" stroke-width="{thick}" '
                   f'stroke-dasharray="{max(ln-3,0):.1f} {c:.1f}" stroke-dashoffset="{-off:.1f}"/>')
        off += ln
    out.append('</g>')
    out.append(f'<text x="50%" y="47%" text-anchor="middle" font-size="24" font-weight="800" fill="#0F172A">{center[0]}</text>')
    out.append(f'<text x="50%" y="61%" text-anchor="middle" font-size="11.5" fill="#64748B">{center[1]}</text></svg>')
    return "".join(out)


def spark(vals, color=ORANGE, w=110, h=36):
    mx, mn = max(vals), min(vals)
    pts = " ".join(f"{w*i/(len(vals)-1):.1f},{h-4-(h-8)*(v-mn)/(mx-mn or 1):.1f}" for i, v in enumerate(vals))
    return f'<svg width="{w}" height="{h}"><polyline points="{pts}" fill="none" stroke="{color}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>'
