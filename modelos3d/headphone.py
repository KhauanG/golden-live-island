"""Headphone circum-auricular fosco em prata-areia, com arco acolchoado e detalhes de cobre."""
import math, bpy, bmesh
from mathutils import Vector as V
PI = math.pi
def pot(c, e): return math.copysign(abs(c)**e, c)
def contorno(a, b, n, N=128):
    """Superelipse por raio, com pontos bem distribuídos; devolve [(y, z)]."""
    r = []
    for i in range(N):
        t = 2*PI*i/N; c, s = math.cos(t), math.sin(t); q = (abs(c/a)**n + abs(s/b)**n)**(-1/n); r.append((q*c, q*s))
    return r
def reamostrar(ps, n, ciclo=False):
    """Pontos igualmente espaçados ao longo do caminho."""
    ps = [V(p) for p in ps] + ([V(ps[0])] if ciclo else []); d = [0]
    for a, b in zip(ps, ps[1:]): d.append(d[-1] + (b-a).length)
    r = []; j = 0
    for i in range(n):
        x = d[-1]*i/(n if ciclo else n-1)
        while j < len(d)-2 and d[j+1] < x: j += 1
        r.append(ps[j].lerp(ps[j+1], (x-d[j])/max(1e-9, d[j+1]-d[j])))
    return r
def grade(aneis, mats, pai=None, u_fecha=True, v_fecha=False, tampas=(False, False), qual=None):
    """Malha de quadriláteros por anéis, com UV em unidades reais (perímetro múltiplo de 0,1 para a trama não emendar)."""
    A = [[V(p) for p in a] for a in aneis]; m, n = len(A), len(A[0]); me = bpy.data.meshes.new('grade'); vs = [p for a in A for p in a]; fs = []; uv = []; mi = []
    nu = n if u_fecha else n-1
    cu = max(([0] + [(a[(i+1) % n]-a[i]).length for i in range(nu)] for a in A), key=sum)
    for i in range(1, len(cu)): cu[i] += cu[i-1]
    fu = max(.1, round(cu[-1]*10)/10)/cu[-1]
    comp = [0]
    for k in range(m if v_fecha else m-1): comp.append(comp[-1] + sum((A[(k+1) % m][i]-A[k][i]).length for i in range(n))/n)
    for k in range(m if v_fecha else m-1):
        k2 = (k+1) % m
        for i in range(nu):
            j = (i+1) % n; fs.append((k*n+i, k*n+j, k2*n+j, k2*n+i)); u0, u1 = fu*cu[i], fu*cu[i+1]; uv += [(u0, comp[k]), (u1, comp[k]), (u1, comp[k+1]), (u0, comp[k+1])]; mi.append(qual(k) if qual else 0)
    for q, k, lado in ((tampas[0], 0, 0), (tampas[1], m-1, 1)):
        if q:
            c = len(vs); vs.append(sum(A[k], V())/n)
            for i in range(n): j = (i+1) % n; fs.append((k*n+i, c, k*n+j) if lado else (k*n+j, c, k*n+i)); uv += [(A[k][i].y, A[k][i].z)]*3; mi.append(qual(max(0, k-1)) if qual else 0)
    me.from_pydata(vs, [], fs); l = me.uv_layers.new(name='UVMap')
    for i, x in enumerate(uv): l.data[i].uv = x
    for i, p in enumerate(me.polygons): p.use_smooth = True; p.material_index = mi[i]
    for x in (mats if isinstance(mats, (list, tuple)) else [mats]): me.materials.append(x)
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new('grade', me); bpy.context.collection.objects.link(o); o.parent = pai; return o
def varrer(ps, secao, mat, pai, lateral=None, ciclo=False, escala=None):
    """Corre a seção [(largura, altura)] pelos pontos. lateral: direção fixa da largura (fitas e arcos)."""
    ps = [V(p) for p in ps]; n = len(ps); an = []; ant = None
    for i, p in enumerate(ps):
        t = (ps[(i+1) % n]-ps[i-1]) if ciclo else (ps[min(n-1, i+1)]-ps[max(0, i-1)]); t.normalize()
        if lateral: l = V(lateral) - t*t.dot(V(lateral))
        else: l = (ant - t*t.dot(ant)) if ant else t.orthogonal()
        l.normalize(); ant = l; h = t.cross(l); e = escala(i/(n-1)) if escala else (1, 1); an.append([p + l*x*e[0] + h*y*e[1] for x, y in secao])
    return grade(an, mat, pai, True, ciclo, (not ciclo, not ciclo))
def redondo(r, N=20): return [(r*math.cos(2*PI*i/N), r*math.sin(2*PI*i/N)) for i in range(N)]
def trama(k, nome, escura, clara, f=20, rug=.8, relevo=.012, brilho=.3, diagonal=False):
    """Tecido trançado: fios alternados em cor e relevo, pela UV."""
    m = k.material(nome, clara, rug=rug); nt = m.node_tree; N = nt.nodes; L = nt.links; b = next(x for x in N if x.type == 'BSDF_PRINCIPLED')
    def mat(op, a, c=None):
        x = N.new('ShaderNodeMath'); x.operation = op
        for i, q in enumerate((a, c)):
            if q is None: continue
            if isinstance(q, (int, float)): x.inputs[i].default_value = q
            else: L.new(q, x.inputs[i])
        return x.outputs[0]
    uv = N.new('ShaderNodeUVMap'); sp = N.new('ShaderNodeSeparateXYZ'); L.new(uv.outputs[0], sp.inputs[0]); u, v = sp.outputs[0], sp.outputs[1]
    if diagonal: u, v = mat('ADD', u, v), mat('SUBTRACT', u, v)
    h = mat('ADD', mat('MULTIPLY', mat('MULTIPLY', mat('SINE', mat('MULTIPLY', u, 2*PI*f)), mat('SINE', mat('MULTIPLY', v, 2*PI*f))), .5), .5)
    mx = N.new('ShaderNodeMix'); mx.data_type = 'RGBA'; L.new(h, mx.inputs[0]); mx.inputs[6].default_value = (*escura, 1); mx.inputs[7].default_value = (*clara, 1); L.new(mx.outputs[2], b.inputs['Base Color'])
    bp = N.new('ShaderNodeBump'); bp.inputs['Distance'].default_value = relevo; bp.inputs['Strength'].default_value = .8; L.new(h, bp.inputs['Height']); L.new(bp.outputs[0], b.inputs['Normal'])
    b.inputs['Sheen Weight'].default_value = brilho; b.inputs['Sheen Roughness'].default_value = .4; b.inputs['Specular IOR Level'].default_value = .25; return m

def couro(k, nome, cor, rug=.5):
    """Couro sintético macio: ondulação leve de material estofado."""
    m = k.material(nome, cor, rug=rug); N, L = m.node_tree.nodes, m.node_tree.links; b = next(x for x in N if x.type == 'BSDF_PRINCIPLED')
    c = N.new('ShaderNodeTexCoord'); r = N.new('ShaderNodeTexNoise'); r.inputs['Scale'].default_value = 7; r.inputs['Detail'].default_value = 3; L.new(c.outputs['Object'], r.inputs['Vector'])
    p = N.new('ShaderNodeBump'); p.inputs['Distance'].default_value = .02; p.inputs["Strength"].default_value = .3; L.new(r.outputs[0], p.inputs['Height']); L.new(p.outputs[0], b.inputs['Normal'])
    b.inputs['Sheen Weight'].default_value = .25; return m

def montar(k):
    g = k.vazio('fone'); G = k.vazio('escala', g); G.scale = (1.0,)*3; G.location = (0, 0, .045)
    corpo = k.material('fosco areia', (.50, .42, .335), .3, .4); claro = k.material('haste acetinada', (.72, .62, .51), .75, .27); cobre = k.material('cobre', (.95, .60, .40), 1, .3)
    estofo = couro(k, 'estofado', (.17, .135, .108)); escuro = k.material('vao', (.045, .04, .038), rug=.5); tela = trama(k, 'tela', (.04, .036, .034), (.15, .13, .12), 20); led = k.material('luz', (.8, .9, 1), emissao=(.75, .9, 1), forca=2.5)
    a, b, n = .335, .425, 2.35; C = contorno(a, b, n, 144)
    def anel(d, x, s=1): return [(x, y*s*(1-d/a), z*s*(1-d/b)) for y, z in C]
    for lado in (-1, 1):
        c = k.vazio('concha', G); c.location = (lado*.532, 0, -.42); c.rotation_euler = (0, 0, 0 if lado > 0 else PI)
        inc = k.vazio('inclina', c); inc.rotation_euler = (0, math.radians(-6), 0)
        pf = [(.05, -.01, 1), (.02, -.01, 1), (.006, -.004, 1), (0, .01, 1), (0, .05, 1), (0, .085, 1)]
        for i in range(1, 25): t = PI/2*i/24; pf.append((.15*(1-math.cos(t)), .085 + .135*math.sin(t), 1))
        pf += [(.15, .22 + .014*k.suave((1-q)/.55), q) for q in (.97, .9, .8, .65, .5, .35, .2, .05)]; grade([anel(*x) for x in pf], corpo, inc, tampas=(True, True))
        # friso de cobre na emenda da concha e microfones
        grade([[(p[0] + .010*math.sin(t), p[1]*(1+.018*math.cos(t)), p[2]*(1+.018*math.cos(t))) for p in anel(0, .035)] for t in [2*PI*i/12 for i in range(12)]], cobre, inc, v_fecha=True)
        # aro fino embutido na face externa
        fx = lambda q: .22 + .014*k.suave((1-q)/.55)
        grade([[(p[0] + .009*math.sin(t), p[1], p[2]) for p in anel(.15, fx(.72 + .034*math.cos(t)) + .001, .72 + .034*math.cos(t))] for t in [2*PI*i/12 for i in range(12)]], cobre, inc, v_fecha=True)
        grade([anel(.03, -.035), anel(.03, 0)], escuro, inc, tampas=(True, True))
        sec = [(.085 - .082*pot(math.cos(t), .85), -.125 + .105*pot(math.sin(t), .85)) for t in [2*PI*i/40 for i in range(40)]]
        grade([anel(d, x) for d, x in sec], estofo, inc, v_fecha=True); grade([anel(.14, -.06, s) for s in (1, .7, .4, .05)], tela, inc, tampas=(False, True))
        # garfo em C que abraça a concha, com pinos de articulação na frente e atrás
        xg = .115; e = .052; cam = [((a+e)*pot(math.cos(t), 2/2.35), (b+e)*pot(math.sin(t), 2/2.35)) for t in [PI*i/300 for i in range(301)]]
        cam = reamostrar([(xg, y, z) for y, z in [(a+e, -.07)] + cam + [(-a-e, -.07)]], 120)
        varrer(cam, k.superelipse(.066, .019, 3.2, 32), claro, inc, lateral=(1, 0, 0), escala=lambda q: ((.62 + .38*math.sin(PI*q)**.6, 1)))
        for s in (-1, 1):
            k.cilindro(.044, .036, (xg, s*(a+e), -.07), (PI/2, 0, 0), claro, inc, b=.008); k.cilindro(.020, .06, (xg, s*(a+.02), -.07), (PI/2, 0, 0), escuro, inc); k.cilindro(.020, .006, (xg, s*(a+e+.019), -.07), (PI/2, 0, 0), cobre, inc, b=.002)
        # haste regulável
        k.cilindro(.05, .05, (xg, 0, b+e+.012), mat=claro, pai=inc, b=.014)
        if lado > 0:  # botões, luz e entrada na borda de trás
            for ang, tam, m in ((-.42, .055, claro), (-.62, .03, claro), (-.78, .010, led)):
                q = (abs(math.cos(ang)/a)**n + abs(math.sin(ang)/b)**n)**(-1/n); o = grade([[(p*s, u*s, z) for p, u in contorno(.016 if m is claro else .009, tam, 4, 48)] for s, z in ((1, -.01), (1, .008), (.85, .013), (.1, .013))], m, inc, tampas=(True, True))
                y, z = q*math.cos(ang), q*math.sin(ang); nn = V((0, abs(y/a)**(n-1)/a, -abs(z/b)**(n-1)/b)).normalized(); M = __import__('mathutils').Matrix((V((1, 0, 0)), nn.cross(V((1, 0, 0))), nn)).transposed(); o.location = (.075, y, z); o.rotation_euler = M.to_euler()
    # arco: casca fina por fora, almofada macia por dentro
    X, Z0, H, e = .60, .22, .64, 2.25
    arco = reamostrar([(X*pot(math.cos(PI*i/600), 2/e), 0, Z0 + H*abs(math.sin(PI*i/600))**(2/e)) for i in range(601)], 161)
    lar = lambda q: .45 + .55*k.suave(min(q, 1-q)/.28)
    varrer(arco, k.superelipse(.135, .026, 3.5, 48), corpo, G, lateral=(0, 1, 0), escala=lambda q: (lar(q), 1))
    dentro = []
    for i in range(14, 147):
        t = arco[i+1]-arco[i-1]; t.normalize(); nn = V((-t.z, 0, t.x)); q = (i-14)/132; dentro.append(arco[i] - (nn if nn.dot(arco[i]-V((0, 0, .2))) > 0 else -nn)*.05)
    def cheio(q):  # pontas arredondadas e gomos discretos
        f = max(.03, 1-(1-min(1, min(q, 1-q)/.05))**2)**.5; return (f*lar(.09+.82*q), f*(1-.10*math.exp(-((((q*7) % 1)-.5)/.07)**2)))
    varrer(reamostrar(dentro, 260), k.superelipse(.128, .052, 2.5, 48), estofo, G, lateral=(0, 1, 0), escala=cheio)
    for l in (-1, 1):
        varrer(reamostrar([(l*X, 0, Z0+.05), (l*X, 0, .17), (l*(X-.006), 0, .07)], 16), k.superelipse(.042, .013, 3.5, 32), claro, G, lateral=(0, 1, 0))
        o = grade([[(x*s, y*s, z) for x, y in k.superelipse(.036, .070, 3.5, 48)] for s, z in ((.7, -.03), (.95, -.027), (1, -.018), (1, .03), (.9, .04), (.6, .042))], cobre, G, tampas=(True, True)); o.location = (l*X, 0, Z0)
    def animar(t):
        w = 2*PI*t; g.rotation_euler = (.05 + .035*math.sin(w), .035*math.sin(w), .62 + w - .3*math.sin(w)); g.location = (0, 0, .018*math.sin(w))
    return animar
