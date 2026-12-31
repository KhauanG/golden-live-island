"""Controle de videogame branco com detalhes pretos e faixa de luz azul. Corpo por campo de distância (formas fundidas), sem caixas."""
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
def misturar(m, attr, cor, rug, larg=.004, linha=False):
    """Sobre o material m, pinta com cor/rug onde o campo attr > 0 (ou só na linha attr = 0)."""
    N = m.node_tree.nodes; L = m.node_tree.links; b = next(n for n in N if n.type == 'BSDF_PRINCIPLED')
    a = N.new('ShaderNodeAttribute'); a.attribute_name = attr; s = a.outputs['Fac']
    if linha: ab = N.new('ShaderNodeMath'); ab.operation = 'ABSOLUTE'; L.new(s, ab.inputs[0]); s = ab.outputs[0]
    r = N.new('ShaderNodeMapRange'); L.new(s, r.inputs['Value']); r.inputs['From Min'].default_value = (larg*1.6 if linha else -larg/2); r.inputs['From Max'].default_value = (larg*.5 if linha else larg/2)
    for ent, val in (('Base Color', (*cor, 1)), ('Roughness', rug)):
        i = b.inputs[ent]; x = N.new('ShaderNodeMix'); x.data_type = 'RGBA' if ent == 'Base Color' else 'FLOAT'; t = 2 if x.data_type == 'RGBA' else 0
        e = [q for q in x.inputs if q.type == ('RGBA' if t else 'VALUE')]; A, B = (e[-2], e[-1]); f = next(q for q in x.inputs if q.name == 'Factor' and q.type == 'VALUE')
        if i.is_linked: L.new(i.links[0].from_socket, A)
        else: A.default_value = i.default_value
        B.default_value = val; L.new(r.outputs['Result'], f); L.new(next(q for q in x.outputs if q.type == ('RGBA' if t else 'VALUE')), i)

# ---------- formas ----------
def punho(x, y, z):
    """Punho: esfera que percorre um arco e afina aos poucos."""
    a, b, ra, rb = np.array((.595, .19, -.03)), np.array((.775, -.50, -.15)), .315, .180
    d = b-a; t = np.clip(((x-a[0])*d[0]+(y-a[1])*d[1]+(z-a[2])*d[2])/(d@d)-.05, 0, 1); q = np.sin(math.pi*t)
    return np.sqrt((x-a[0]-t*d[0]-.030*q)**2+(y-a[1]-t*d[1])**2+(z-a[2]-t*d[2]+.02*q)**2)-(ra+(rb-ra)*t)
def rbox(x, y, z, c, d, r):
    q = [np.abs(p-e)-m+r for p, e, m in zip((x, y, z), c, d)]
    return np.sqrt(sum(np.maximum(v, 0)**2 for v in q))+np.minimum(np.maximum(np.maximum(q[0], q[1]), q[2]), 0)-r
FACE = .165; AX, AY = .285, -.09   # altura da face e centro dos analógicos
def corpo(x, y, z):
    x = np.abs(x); m = rbox(x, y, z, (0, .16, -.02), (.62, .335, .21), .16)
    c = punho(x, y, z)
    f = smin(m, c, .24); f = smax(f, z-FACE, .10)                 # frente plana, com colarinho nos analógicos
    return smin(f, smax(np.sqrt((x-AX)**2+(y-AY)**2)-.205, np.abs(z-.08)-.105, .03), .05)
def campos(x, y, z):
    x = np.abs(x); d = .222-np.sqrt((x-AX)**2+(y-AY)**2)
    meio = np.minimum(np.minimum(.30-x, .055-y), 1)             # ponte central entre os analógicos
    p = smax(d, meio, .10); p = smin(p, z+.10+.25*np.maximum(x-.1, 0), .06)   # faixa preta termina numa curva limpa atrás
    return {'preto': p, 'junta': np.where(p > -.02, 1, z+.035+.10*np.clip(.3-y, 0, 1))}
def montar(k):
    g = k.vazio(); inc = k.vazio('inclinado', g); inc.rotation_euler = (math.radians(62), 0, 0); inc.location = (0, .03, .055); inc.scale = (1.04,)*3; pi = math.pi
    branco = k.material('branco', (.70, .71, .735), rug=.36, verniz=.3); misturar(branco, 'preto', (.012, .012, .015), .3); misturar(branco, 'preto', (.02, .02, .02), .8, .0035, True); misturar(branco, 'junta', (.10, .10, .11), .7, .005, True)
    preto = k.material('preto', (.014, .014, .017), rug=.32, verniz=.3); borr = k.material('borracha', (.022, .022, .025), rug=.55); brilho = k.material('piano', (.012, .012, .015), rug=.12, verniz=1)
    cinza = k.material('cinza', (.55, .56, .58), rug=.4); metal = k.material('anel', (.35, .36, .4), 1, .25); azul = k.material('luz', (.0, .02, .25), emissao=(.0, .07, 1), forca=1.5); pad = k.material('pad', (.66, .67, .70), rug=.45)
    malha(k, corpo, (-1.02, -.85, -.42), (1.02, .6, .3), .0165, branco, inc, campos, 'corpo')
    # botões superiores acompanham o corpo; gatilhos atrás
    malha(k, lambda x, y, z: smax(corpo(x, y, z)-.018, rbox(np.abs(x), y, z, (.60, .52, .045), (.235, .13, .062), .03), .02), (-.9, .3, -.1), (.9, .65, .2), .012, preto, inc)
    def gat(x, y, z):
        x = np.abs(x); aba = np.sqrt((y-.27)**2+(z+.375)**2)-.045
        return smax(smin(corpo(x, y, z)-.05, aba, .12), rbox(x, y, z, (.605, .48, -.235), (.158, .215, .185), .075), .05)
    malha(k, gat, (-.9, .05, -.5), (.9, .75, .15), .0125, preto, inc)
    # superfície de toque com luz em volta
    def trap(ex, dy=0): return [(x*(1+.13*(y+.16)/.32), y+.285+dy) for x, y in k.superelipse(.285+ex, .165+ex, 7)]
    k.camadas([(trap(.022), .10), (trap(.022), FACE+.004), (trap(.018), FACE+.009)], azul, inc)
    k.camadas([(trap(.0), .10), (trap(.0), FACE+.014), (trap(-.004), FACE+.019), (trap(-.010), FACE+.021)], pad, inc)
    for s in (-1, 1):
        # analógico
        k.torneado([(.165, -.03), (.165, .018), (.172, .026), (.182, .026), (.188, .018), (.188, -.03)], metal, inc, (s*AX, AY, FACE+.02))
        k.torneado([(0, -.0), (.164, .0), (.164, .006), (.12, .012), (.10, .03), (.075, .06), (.07, .10), (0, .10)], brilho, inc, (s*AX, AY, FACE+.02))
        k.torneado([(0, .092), (.105, .092), (.128, .100), (.134, .112), (.134, .126), (.128, .136), (.118, .140), (.108, .137), (.098, .128), (.06, .121), (0, .119)], borr, inc, (s*AX, AY, FACE+.02))
        o = k.camadas([(k.superelipse(.017, .042, 2.6, 40), .1), (k.superelipse(.017, .042, 2.6, 40), FACE+.012), (k.superelipse(.012, .036, 2.6, 40), FACE+.018)], cinza, inc, (s*.405, .385, 0)); o.rotation_euler = (0, 0, -s*.2)
    # direcional em cruz, sobre prato rebaixado
    prato = [(0, -.02), (.178, -.02), (.178, .004), (.172, .008), (.166, .006), (.15, .003), (0, .002)]
    for s in (-1, 1): k.torneado(prato, cinza if False else pad, inc, (s*.60, .235, FACE))
    a, b = .046, .135; cruz = [(a, a), (a, b), (-a, b), (-a, a), (-b, a), (-b, -a), (-a, -a), (-a, -b), (a, -b), (a, -a), (b, -a), (b, a)][::-1]
    cruz = cruz[::-1]; o = k.camadas([(cruz, 0), (cruz, .04)], brilho, inc, (-.60, .235, FACE)); k.bisel(o, .012, 4, 30)
    for i in range(4): t = i*pi/2; k.torneado([(0, 0), (.056, 0), (.056, .028), (.051, .036), (.04, .040), (0, .042)], brilho, inc, (.60+.103*math.cos(t), .235+.103*math.sin(t), FACE), passos=48)
    # botão central e alto-falante
    k.torneado([(0, 0), (.034, 0), (.034, .010), (.028, .015), (0, .016)], metal, inc, (0, -.085, FACE), passos=48)
    for i in range(3): k.caixa((.10-.012*i, .009, .02), (0, .052-.024*i, FACE+.0), mat=metal, pai=inc, b=.004, seg=3)
    k.caixa((.13, .05, .05), (0, .487, -.035), mat=borr, pai=inc, b=.02); k.caixa((.095, .03, .024), (0, .505, -.035), mat=metal, pai=inc, b=.0115)
    def animar(t):
        g.rotation_euler = (.03*math.sin(2*pi*t), 0, 2*pi*t+.42); g.location = (0, 0, .025*math.sin(2*pi*t))
    return animar
