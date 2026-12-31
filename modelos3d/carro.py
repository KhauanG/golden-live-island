"""Carro compacto (SUV cupê) estilizado: carroceria por campo de distância, com vidros, faróis e frisos definidos por campos no material. Medidas em metros."""
import math, bpy, numpy as np

# ---------- malha a partir de campo de distância ----------
def smin(a, b, k): h = np.maximum(k-np.abs(a-b), 0)/k; return np.minimum(a, b)-h*h*k*.25
def smax(a, b, k): return -smin(-a, -b, k)
def malha(k, f, lo, hi, h, mat, pai=None, attrs=None, nome='sdf'):
    """Superfície f=0 (f<0 dentro) por redes de superfície, com vértices projetados e normais exatas. attrs(x,y,z) devolve campos para o material."""
    ex = [np.arange(a, b+h, h) for a, b in zip(lo, hi)]; n = [len(e) for e in ex]
    F = np.broadcast_to(f(ex[0][:, None, None], ex[1][None, :, None], ex[2][None, None, :]), n); D = F < 0
    c = sum(D[i:n[0]-1+i, j:n[1]-1+j, l:n[2]-1+l].astype(np.int8) for i in (0, 1) for j in (0, 1) for l in (0, 1))
    cel = np.argwhere((c > 0) & (c < 8)); idx = np.full([m-1 for m in n], -1, np.int64); idx[tuple(cel.T)] = np.arange(len(cel))
    soma = np.zeros((len(cel), 3)); cont = np.zeros(len(cel)); cantos = [(i, j, l) for i in (0, 1) for j in (0, 1) for l in (0, 1)]
    for a in cantos:
        for e in range(3):
            if a[e]: continue
            b = list(a); b[e] = 1; fa = F[tuple((cel+a).T)]; fb = F[tuple((cel+b).T)]; m = (fa < 0) != (fb < 0)
            t = np.where(m, fa/np.where(m, fa-fb, 1), 0); p = np.array(a, float)[None].repeat(len(cel), 0); p[:, e] = t; soma += p*m[:, None]; cont += m
    P = np.array(lo)+(cel+soma/cont[:, None])*h
    def grad(P):
        g = np.zeros_like(P); e = h*.3
        for i in range(3): d = np.zeros(3); d[i] = e; g[:, i] = (f(*(P+d).T)-f(*(P-d).T))/(2*e)
        return g
    for _ in range(3): g = grad(P); P = P-np.clip(f(*P.T)/np.maximum((g*g).sum(1), .05), -h*.5, h*.5)[:, None]*g
    fs = []
    for e in range(3):
        u, v = (e+1) % 3, (e+2) % 3; s = [slice(None)]*3; s2 = list(s); s[e] = slice(0, -1); s2[e] = slice(1, None)
        A, B = D[tuple(s)], D[tuple(s2)]; q = np.argwhere(A != B); q = q[(q[:, u] > 0) & (q[:, v] > 0) & (q[:, u] < n[u]-1) & (q[:, v] < n[v]-1)]
        fora = A[tuple(q.T)]; du = np.eye(3, dtype=int)[u]; dv = np.eye(3, dtype=int)[v]
        Q = np.stack([idx[tuple((q-o).T)] for o in (0*du, du, du+dv, dv)], 1); fs.append(np.where(fora[:, None], Q, Q[:, ::-1]))
    fs = np.concatenate(fs); me = bpy.data.meshes.new(nome); me.from_pydata(P, [], fs.tolist()); me.polygons.foreach_set('use_smooth', [True]*len(fs))
    g = grad(P); me.normals_split_custom_set_from_vertices((g/np.linalg.norm(g, axis=1)[:, None]).tolist())
    for q, v in (attrs(*P.T) if attrs else {}).items(): me.attributes.new(q, 'FLOAT', 'POINT').data.foreach_set('value', np.broadcast_to(v, len(P)).astype(np.float32))
    o = bpy.data.objects.new(nome, me); bpy.context.collection.objects.link(o); me.materials.append(mat); o.parent = pai; return o
def misturar(m, attr, cor, rug, larg=.004, linha=False, extra=None):
    """Sobre o material m, pinta com cor/rug onde o campo attr > 0 (ou só na linha attr = 0)."""
    N = m.node_tree.nodes; L = m.node_tree.links; b = next(n for n in N if n.type == 'BSDF_PRINCIPLED')
    a = N.new('ShaderNodeAttribute'); a.attribute_name = attr; s = a.outputs['Fac']
    if linha: ab = N.new('ShaderNodeMath'); ab.operation = 'ABSOLUTE'; L.new(s, ab.inputs[0]); s = ab.outputs[0]
    r = N.new('ShaderNodeMapRange'); L.new(s, r.inputs['Value']); r.inputs['From Min'].default_value = (larg*1.6 if linha else -larg/2); r.inputs['From Max'].default_value = (larg*.5 if linha else larg/2)
    for ent, val in (('Base Color', (*cor, 1)), ('Roughness', rug), *(extra or {}).items()):
        i = b.inputs[ent]; x = N.new('ShaderNodeMix'); x.data_type = 'RGBA' if 'Color' in ent else 'FLOAT'; t = 2 if x.data_type == 'RGBA' else 0
        e = [q for q in x.inputs if q.type == ('RGBA' if t else 'VALUE')]; A, B = (e[-2], e[-1]); f = next(q for q in x.inputs if q.name == 'Factor' and q.type == 'VALUE')
        if i.is_linked: L.new(i.links[0].from_socket, A)
        else: A.default_value = i.default_value
        B.default_value = val; L.new(r.outputs['Result'], f); L.new(next(q for q in x.outputs if q.type == ('RGBA' if t else 'VALUE')), i)


# ---------- formas (x para a frente, z para cima) ----------
def curva(pts, n=8):
    """Contorno fechado suave (Catmull-Rom) pelos pontos."""
    P = np.array(pts, float); t = np.linspace(0, 1, n, endpoint=False)[:, None]; r = []
    for i in range(len(P)):
        a, b, c, d = P[i-1], P[i], P[(i+1) % len(P)], P[(i+2) % len(P)]; r.append(.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    return np.concatenate(r)
def poli(P, x, z):
    """Distância com sinal a um polígono fechado no plano xz (negativa dentro)."""
    x, z = np.broadcast_arrays(x, z); d = np.full(x.shape, 1e9); dentro = np.zeros(x.shape, bool)
    for (ax, az), (bx, bz) in zip(P, np.roll(P, -1, 0)):
        ex, ez = bx-ax, bz-az; t = np.clip(((x-ax)*ex+(z-az)*ez)/(ex*ex+ez*ez+1e-12), 0, 1); d = np.minimum(d, (x-ax-t*ex)**2+(z-az-t*ez)**2)
        dentro ^= ((az > z) != (bz > z)) & (x < ex*(z-az)/(ez if abs(ez) > 1e-12 else 1e-12)+ax)
    return np.where(dentro, -1, 1)*np.sqrt(d)
COMP = .92; EIXOS = (1.215, -1.20); RAIO = .415; ARCO = .475   # COMP encurta a carroceria sem deformar as rodas
BAIXO = curva([(1.98, .30), (2.10, .46), (2.11, .68), (2.02, .84), (1.60, .955), (1.0, 1.03), (.2, 1.06), (-.8, 1.09), (-1.5, 1.12), (-1.98, 1.12), (-2.08, 1.0), (-2.08, .75), (-2.07, .5), (-1.95, .31), (-1.2, .24), (0, .22), (1.2, .24)])
CABINE = curva([(1.12, .98), (.72, 1.27), (.32, 1.49), (-.12, 1.575), (-.60, 1.56), (-1.1, 1.46), (-1.6, 1.28), (-1.98, 1.10), (-1.9, .85), (-.6, .8), (.8, .8)])
PORTAS = curva([(.84, .43), (.94, .7), (.92, 1.0), (.60, 1.6), (0, 1.9), (-.8, 1.8), (-1.06, 1.25), (-1.02, 1.02), (-.84, .74), (-.74, .46), (-.60, .42), (.1, .41), (.70, .41)], 6)
def gau(v, s): return np.exp(-(v/s)**2)
def lado(x, y, z):
    w = .915*(1-np.minimum(np.abs(x)/2.52, .999)**5.5)**.6                  # planta: afina nas pontas
    w = w-.10*np.maximum(z-.84, 0)-.55*np.maximum(z-.86, 0)**2*2-.10*np.maximum(.45-z, 0)
    w = w+.030*sum(gau(x-e/COMP, .52) for e in EIXOS)*gau(z-.62, .42)             # para-lamas
    w = w-.050*gau(x+.05, .72)*gau(z-.56, .17)+.012*gau(x+.05, 1.1)*gau(z-.84, .05)  # cava e vinco das portas
    return np.abs(y)-w
def lado_cab(x, y, z): return (np.abs(y)-(.80-.50*(z-1.02)-.055*np.maximum(np.abs(x+.1)-.4, 0)**1.6))*.9
def carroceria(x, y, z):
    xr = x; x = x/COMP
    b = poli(BAIXO, x, z); f = smax(b+.02*(y/.9)**2, lado(x, y, z), .16)
    f = smin(f, smax(poli(CABINE, x, z)+.045*(y/.7)**2, lado_cab(x, y, z), .14), .055)
    for e in EIXOS: f = smax(f, smin(ARCO-np.sqrt((xr-e)**2+(z-RAIO)**2), np.abs(y)-.52, .02), .025)
    return f
def campos(x, y, z):
    xr = x; x = x/COMP
    a, b = lado_cab(x, y, z), poli(CABINE, x, z)+.045*(y/.7)**2; cab = z-(1.085+.012*np.maximum(-x, 0))
    ds = a-b                                                                    # > 0 na lateral, < 0 em cima
    lat = np.minimum.reduce([cab, ds-.035, .9-x, -b-.075, x+1.62, np.abs(x+.13)-.022])
    para = np.minimum.reduce([-ds-.040, x-.33, z-1.065+.05*(y/.7)**2, 1.6-z]); vig = np.minimum.reduce([-ds-.045, -.98-x, z-1.175, x+1.80])
    teto = np.minimum.reduce([z-1.3, -ds-.10, .20-x, x+.84])
    arc = np.maximum.reduce([.535-np.sqrt((xr-e)**2+(z-RAIO)**2) for e in EIXOS])
    saia = np.maximum(.345-z+.0*x, smin(arc, .75-z, .03))
    boca = np.minimum.reduce([x-1.8, .60-np.abs(y)+.35*(z-.45), z-.375, .56-z]); saia = np.maximum(saia, np.maximum(boca, np.minimum.reduce([-1.8-x, .55-z, .68-np.abs(y)])))
    y1 = np.abs(y); f0 = .775+.05*np.maximum(y1-.3, 0)
    farol = np.minimum.reduce([x-1.3, .024-np.abs(z-f0), y1-.34]); moldf = np.minimum.reduce([x-1.3, .055-np.abs(z-f0+.012), y1-.30])
    lan = np.minimum.reduce([-1.55-x, .020-np.abs(z-.915)]); moldl = np.minimum.reduce([-1.5-x, .048-np.abs(z-.915)])
    p1 = np.maximum(poli(PORTAS, x, z), .012-ds-3*np.maximum(1.15-z, 0)); p2 = np.maximum(p1, x+.13)      # contorno das portas e da porta traseira
    capo = np.maximum.reduce([np.abs(y)-(.70-.10*(x-1)), x-1.86, .97-x+.10*(y/.7)**2, .7-z]); mala = np.maximum(smax(y1-.62, np.abs(z-.86)-.205, .08), x+1.75)
    return {'vidro': np.maximum.reduce([lat, para, vig, teto]), 'plastico': saia, 'farol': farol, 'moldura': np.maximum(moldf, moldl), 'lanterna': lan,
            'p1': p1, 'p2': p2, 'capo': capo, 'mala': mala}

def montar(k):
    pi = math.pi; g = k.vazio(); inc = k.vazio('eixo', g); c = k.vazio('carro', inc); E = .495; c.scale = (E,)*3; c.location = (0, 0, -.78*E)
    tinta = k.material('tinta', (.010, .075, .36), .50, .36, verniz=.85)
    next(n for n in tinta.node_tree.nodes if n.type == 'BSDF_PRINCIPLED').inputs['Coat Roughness'].default_value = .10
    for q in ('p1', 'p2', 'capo', 'mala'): misturar(tinta, q, (.002, .004, .012), .8, .010, True, {'Coat Weight': 0, 'Metallic': 0})
    misturar(tinta, 'plastico', (.018, .018, .021), .5, .008, extra={'Coat Weight': 0, 'Metallic': 0})
    misturar(tinta, 'vidro', (.006, .007, .010), .12, .008, extra={'Metallic': 0, 'Coat Weight': .4})
    misturar(tinta, 'moldura', (.006, .006, .008), .35, .008, extra={'Metallic': 0})
    misturar(tinta, 'farol', (.9, .95, 1), .2, .008, extra={'Metallic': 0, 'Emission Color': (.85, .93, 1, 1), 'Emission Strength': 6.0})
    misturar(tinta, 'lanterna', (.4, .0, .0), .3, .008, extra={'Metallic': 0, 'Emission Color': (1, .0, .0, 1), 'Emission Strength': 1.0})
    malha(k, carroceria, (-2.2, -1.05, .15), (2.2, 1.05, 1.65), .026, tinta, c, campos, 'carroceria')
    preto = k.material('preto', (.012, .012, .014), rug=.2, verniz=1); pneu = k.material('pneu', (.042, .042, .046), rug=.6); aro = k.material('aro', (.78, .80, .84), .75, .28); esc = k.material('aro escuro', (.05, .052, .058), .8, .35); disco = k.material('disco', (.12, .12, .13), .8, .4)
    pintura = k.material('pintura', (.010, .075, .36), .50, .36, verniz=.85)
    # rodas: perfil em volta de Z, depois deitado no eixo Y
    R = RAIO; rodas = []
    for ex in EIXOS:
        for s in (-1, 1):
            r = k.vazio('roda', c); r.location = (ex, s*.775, R); r.rotation_euler = (0, 0, 0); fr = k.vazio('face', r); fr.rotation_euler = (-s*pi/2, 0, 0); fr.scale = (R/.385, R/.385, 1)
            k.torneado([(.27, -.11), (.33, -.118), (.365, -.11), (.383, -.085), (.385, -.04), (.385, .04), (.383, .085), (.365, .11), (.33, .118), (.285, .112), (.278, .10), (.27, .05), (.27, -.11)], pneu, fr, passos=72)
            k.torneado([(.284, .104), (.279, .116), (.266, .116), (.258, .10), (.252, .02), (.25, -.05), (0, -.05)], aro, fr, passos=72)
            k.torneado([(0, -.02), (.19, -.02), (.19, .005), (.10, .005), (.09, .03), (0, .03)], disco, fr, passos=48)
            vs, fs = [], []
            for i in range(5):                                                  # raios duplos em Y, malha única
                for d in (-1, 1):
                    a0 = 2*pi*i/5; a1 = a0+d*.21; n = len(vs)
                    p0 = np.array((math.cos(a0+d*.35), math.sin(a0+d*.35)))*.045; p1 = np.array((math.cos(a1), math.sin(a1)))*.268; u = (p1-p0)/np.linalg.norm(p1-p0); q = np.array((-u[1], u[0]))
                    for p, l, z0, z1 in ((p0, .026, .03, .085), (p1, .019, .05, .108)):
                        for w, z in ((-l, z0), (l, z0), (l, z1), (-l, z1)): vs.append((*(p+q*w), z))
                    fs += [[n+v for v in f] for f in ((0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (3, 2, 1, 0), (4, 5, 6, 7))]
            me = bpy.data.meshes.new('raios'); me.from_pydata(vs, [], fs); o = bpy.data.objects.new('raios', me); bpy.context.collection.objects.link(o); me.materials.append(aro); o.parent = fr; k.bisel(o, .006, 2)
            k.torneado([(0, .02), (.062, .02), (.062, .088), (.054, .098), (.036, .10), (.034, .094), (0, .094)], esc, fr, passos=48); rodas.append(r)
    # lâminas da grade, coladas à superfície da frente
    def frente(y, z):
        a, b = 1.75, 2.2
        for _ in range(24): m = (a+b)/2; a, b = (m, b) if float(carroceria(np.array([m]), np.array([y]), np.array([z]))[0]) < 0 else (a, m)
        return a
    for z in (.435, .47, .505): k.tubo([(frente(y, z)+.007, y, z) for y in np.linspace(-.52, .52, 5)], .008, aro, c)
    # retrovisores e maçanetas
    for s in (-1, 1):
        m = k.caixa((.125, .20, .125), (.62, s*.925, 1.145), (0, 0, s*.12), pintura, c, .052, 8); o = k.caixa((.08, .20, .045), (.62, s*.82, 1.085), (s*.25, 0, 0), preto, c, .018, 3)
        for x in (.05, -.66): k.caixa((.17, .022, .026), (x, s*.898, .925), mat=pintura, pai=c, b=.010, seg=3)
    def animar(t):
        inc.rotation_euler = (0, 0, 2*pi*t-.72); g.rotation_euler = (math.radians(5), 0, 0); g.location = (0, 0, .09+.018*math.sin(2*pi*t))
        for r in rodas: r.rotation_euler = (0, 4*pi*t, 0)
    return animar
