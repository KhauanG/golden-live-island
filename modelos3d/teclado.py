"""Teclado compacto fino de alumínio com teclas individuais (malha única) e mouse sem fio ao lado. Oscila em vez de girar."""
import math, bpy, numpy as np

U = .092; VAO = .0125; ALT = .030   # passo das teclas, vão entre elas e altura
LINHAS = [  # (legenda, largura em passos), de cima para baixo; 15 passos por linha
    [('esc', 1.5)]+[(f'F{i}', 1) for i in range(1, 13)]+[('del', 1.5)],
    [(c, 1) for c in "`1234567890-="]+[('back', 2)],
    [('tab', 1.5)]+[(c, 1) for c in 'QWERTYUIOP[]']+[('\\', 1.5)],
    [('caps', 1.8)]+[(c, 1) for c in "ASDFGHJKL;'"]+[('enter', 2.2)],
    [('shift', 2.3)]+[(c, 1) for c in 'ZXCVBNM,./']+[('shift', 1.7), ('', 1)],
    [('fn', 1), ('ctrl', 1.25), ('', 1.25), ('alt', 1.25), ('', 5.25), ('alt', 1), ('ctrl', 1), ('<', 1), ('', 1), ('>', 1)],
]
def junta(nome, vs, fs, mat, pai, liso=True):
    me = bpy.data.meshes.new(nome); me.from_pydata(vs, [], fs); me.polygons.foreach_set('use_smooth', [liso]*len(fs)); o = bpy.data.objects.new(nome, me); bpy.context.collection.objects.link(o)
    me.materials.append(mat); o.parent = pai; return o
def anel(w, d, r, n=6):
    """Retângulo arredondado, anti-horário."""
    r = min(r, w/2-1e-4, d/2-1e-4); return [(sx*(w/2-r)+r*math.cos(a0+i*math.pi/2/n), sy*(d/2-r)+r*math.sin(a0+i*math.pi/2/n)) for sx, sy, a0 in ((1, 1, 0), (-1, 1, math.pi/2), (-1, -1, math.pi), (1, -1, 1.5*math.pi)) for i in range(n+1)]
def pilha(vs, fs, cx, cy, niveis, r):
    """Acrescenta um sólido de anéis (largura, fundura, z) com topo fechado."""
    base = len(vs); m = 0
    for w, d, z in niveis: c = anel(w, d, r-(niveis[0][0]-w)/2*.6); m = len(c); vs += [(cx+x, cy+y, z) for x, y in c]
    for k in range(len(niveis)-1): fs += [(base+k*m+i, base+k*m+(i+1) % m, base+(k+1)*m+(i+1) % m, base+(k+1)*m+i) for i in range(m)]
    fs.append(tuple(range(base+(len(niveis)-1)*m, base+len(niveis)*m))); fs.append(tuple(reversed(range(base, base+m))))
def letra(txt, x, y, z, tam):
    cu = bpy.data.curves.new('letra', 'FONT'); cu.body = txt; cu.size = tam; cu.align_x = 'CENTER'; cu.align_y = 'CENTER'; cu.resolution_u = 2; o = bpy.data.objects.new('letra', cu); bpy.context.collection.objects.link(o)
    bpy.context.view_layer.update(); me = o.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh(); v = [(a.co.x+x, a.co.y+y, z) for a in me.vertices]; f = [tuple(p.vertices) for p in me.polygons]
    bpy.data.objects.remove(o); return v, f

def montar(k):
    pi = math.pi; g = k.vazio(); mesa = k.vazio('mesa', g); tec = k.vazio('teclado', mesa); rato = k.vazio('mouse', mesa)
    alum = k.material('aluminio', (.72, .73, .76), .85, .30); poco = k.material('poco', (.02, .02, .023), rug=.6); tecla = k.material('tecla', (.030, .031, .036), rug=.42, verniz=.15); acento = k.material('acento', (.02, .13, .55), rug=.4, verniz=.15)
    leg = k.material('legenda', (.85, .86, .9), rug=.5, emissao=(.8, .85, 1), forca=.25)
    W = 15*U; D = 6*U-.022; mx = .034; w, d = W+2*mx, D+2*mx+.022; vs, fs = [], []
    pilha(vs, fs, 0, 0, [(w-.05, d-.05, -.050), (w-.018, d-.018, -.047), (w-.004, d-.004, -.036), (w, d, -.022), (w, d, -.008), (w-.003, d-.003, -.002), (w-.010, d-.010, 0)], .052); junta('base', vs, fs, alum, tec)
    vs, fs = [], []; pilha(vs, fs, 0, 0, [(W+.004, D+.008, -.004), (W+.004, D+.008, .0015)], .02); junta('poco', vs, fs, poco, tec, False)
    vs, fs, va, fa, vl, fl = [], [], [], [], [], []; y = D/2+.0
    for n, lin in enumerate(LINHAS):
        h = U-.022 if n == 0 else U; cy = y-h/2; y -= h; x = -W/2; esc = 15/sum(l for _, l in lin)
        for i, (t, l) in enumerate(lin):
            l *= esc; cx = x+l*U/2; x += l*U; kw, kd = l*U-VAO, h-VAO; destino = (va, fa) if t in ('esc', 'enter') else (vs, fs)
            def cap(cy, kd): pilha(*destino, cx, cy, [(kw, kd, .0), (kw, kd, ALT-.010), (kw-.003, kd-.003, ALT-.004), (kw-.008, kd-.008, ALT-.001), (kw-.014, kd-.014, ALT)], .015)
            if n == 5 and i == 8: cap(cy+kd/4+.002, kd/2-.004); cap(cy-kd/4-.002, kd/2-.004)      # setas para cima e para baixo
            else: cap(cy, kd)
            def seta(cy, a, e=.011): b = len(vl); vl.extend((cx+e*math.cos(a+q*2*pi/3), cy+e*math.sin(a+q*2*pi/3), ALT+.0006) for q in range(3)); fl.append((b, b+1, b+2))
            if n == 5 and i == 8: seta(cy+kd/4+.002, pi/2, .009); seta(cy-kd/4-.002, -pi/2, .009)
            elif t in ('<', '>'): seta(cy, pi if t == '<' else 0)
            elif t: v, f = letra(t, cx, cy, ALT+.0006, .038 if len(t) == 1 else .026); b = len(vl); vl += v; fl += [tuple(b+q for q in p) for p in f]
    junta('teclas', vs, fs, tecla, tec); junta('teclas de cor', va, fa, acento, tec); junta('legendas', vl, fl, leg, tec, False)
    # mouse: contornos empilhados com dorso mais alto atrás
    A, B, H = .158, .262, .125; corpo = k.material('mouse', (.50, .51, .54), rug=.36, verniz=.5); fenda = k.material('fenda', (.02, .02, .022), rug=.5)
    def cont(s, e=0): return [(x*(1-.05*math.cos(math.pi*yy/B/2)*(abs(yy) < B)), yy) for x, yy in k.superelipse(A*s, B*s, 2.5, 96)]
    def alt(yy): return H*(1-.20*(yy/B)-.28*(yy/B)**2)                                   # perfil do dorso
    N = 26; vs, fs = [], []; m = 96
    for q in range(N+1):
        a = q/N*pi/2; s = math.cos(a)**.62 if q < N else 0; s = max(s, .0005); h = math.sin(a)
        for x, yy in cont(s): vs.append((x, yy, alt(yy)*h))
    for q in range(N): fs += [(q*m+i, q*m+(i+1) % m, (q+1)*m+(i+1) % m, (q+1)*m+i) for i in range(m)]
    b = len(vs); vs += [(x*.95, yy*.95, -.012) for x, yy in cont(1)]; fs += [(b+i, b+(i+1) % m, (i+1) % m, i) for i in range(m)]; fs.append(tuple(reversed(range(b, b+m)))); fs.append(tuple(range(N*m, N*m+m)))
    casca = junta('mouse', vs, fs, corpo, rato)
    def topo(yy):                                                                          # altura do dorso na linha central
        s = min(abs(yy)/B, .9999); a = math.acos(s**(1/.62)); return alt(yy)*math.sin(a)
    k.tubo([(0, yy, topo(yy)-.0005) for yy in np.linspace(-.01, .245, 14)], .0036, fenda, rato)
    o = k.camadas([(k.superelipse(.017, .046, 3, 48), -.03), (k.superelipse(.017, .046, 3, 48), .0022)], fenda, rato, (0, .135, topo(.135))); o.rotation_euler = (math.atan2(topo(.17)-topo(.10), .07), 0, 0)
    r = k.cilindro(.030, .019, (0, .135, topo(.135)-.012), (0, pi/2, 0), alum, rato, 64, .005)
    tec.location = (-.205, .01, 0); rato.location = (.775, -.13, -.02); rato.rotation_euler = (0, 0, .10); mesa.scale = (1.08,)*3
    def animar(t):
        s, c = math.sin(2*pi*t), math.cos(2*pi*t)
        g.rotation_euler = (math.radians(44)+.05*s, 0, 0); mesa.rotation_euler = (0, 0, -.10-.34*c); g.location = (0, 0, .03+.02*s)
        tec.location.z = .012*s; rato.location.z = -.02+.022*math.sin(2*pi*t-.9)
    return animar
