"""Headphone premium: conchas de alumínio, hastes de aço, arco com malha e almofadas de tecido."""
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

def montar(k):
    g = k.vazio('fone'); G = k.vazio('escala', g); G.scale = (.96,)*3; G.location = (0, 0, .06)
    alu = k.material('aluminio', (.86, .87, .89), .82, .36); aco = k.material('aco', (.9, .9, .92), 1, .2); capa = k.material('capa macia', (.62, .63, .65), rug=.42)
    vao = k.material('vao', (.05, .05, .055), rug=.6); malha = trama(k, 'malha', (.30, .31, .33), (.74, .75, .78), 25, relevo=.009); almo = trama(k, 'almofada', (.46, .47, .49), (.74, .75, .77), 30, relevo=.005)
    tela = trama(k, 'tela', (.05, .05, .055), (.16, .16, .17), 20)
    a, b = .375, .455
    def anel(d, x, s=1, R=.215):
        """Retângulo de cantos redondos recuado em d, com o mesmo número de pontos em todos os anéis."""
        A, B, q, ps = a-d, b-d, R-d*.62, []
        for i, (sx, sy) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
            for j in range(25):
                t = PI/2*j/24; c, e = (math.cos(t)**(2/2.25), math.sin(t)**(2/2.25)) if j < 24 else (0, 1)
                if i % 2: c, e = e, c
                ps.append((x, s*sx*(A-q+q*c), s*sy*(B-q+q*e)))
            pr = [(-1, 0), (0, -1), (1, 0), (0, 1)][i]; m = (2*(A-q) if pr[0] else 2*(B-q))
            ps += [(x, y0+s*pr[0]*m*u/8, z0+s*pr[1]*m*u/8) for y0, z0 in [ps[-1][1:]] for u in range(1, 8)]
        return ps
    for lado in (-1, 1):
        c = k.vazio('concha', G); c.location = (lado*.535, 0, -.43); c.rotation_euler = (0, 0, 0 if lado > 0 else PI)
        inc = k.vazio('inclina', c); inc.rotation_euler = (0, math.radians(-5), 0)
        # concha: face externa quase plana, borda generosa, lábio interno fino
        pf = [(.03, -.012, 1), (.014, -.012, 1), (.005, -.005, 1), (0, .012, 1)]
        for i in range(0, 25): t = PI/2*i/24; pf.append((.175*(1-abs(math.cos(t))**(2/2.1)), .08 + .20*math.sin(t)**(2/2.1), 1))
        pf += [(.175, .28 + .010*k.suave((1-q)/.9), q) for q in (.97, .9, .8, .65, .5, .35, .2, .05)]; grade([anel(*x) for x in pf], alu, inc, tampas=(True, True))
        grade([anel(.03, -.03), anel(.03, 0)], vao, inc, tampas=(True, True))
        # almofada: rosca de seção arredondada
        sec = [(.092 - .08*pot(math.cos(t), .75), -.105 + .088*pot(math.sin(t), .75)) for t in [2*PI*i/36 for i in range(36)]]
        grade([anel(s, x) for s, x in sec], almo, inc, v_fecha=True); grade([anel(.15, -.06, s) for s in (1, .7, .4, .05)], tela, inc, tampas=(False, True))
        # colar e haste de aço
        k.cilindro(.062, .03, (.13, 0, b+.002), mat=aco, pai=inc, b=.01)
        if lado < 0:  # coroa serrilhada e botão no alto da concha
            topo = lambda y: b - .215*(1-(1-max(0, (abs(y)-a+.215)/.215)**2.25)**(1/2.25))
            y = -.185; o = k.cilindro(.05, .022, (.13, y, topo(y)+.0), mat=vao, pai=inc)
            R = [[((.054 - r + (.0022 if i % 4 < 2 else 0))*math.cos(2*PI*i/144), (.054 - r + (.0022 if i % 4 < 2 else 0))*math.sin(2*PI*i/144), z) for i in range(144)] for r, z in ((.0, 0), (0, .05), (.004, .058), (.012, .061))]
            o = grade(R, aco, inc, tampas=(True, True)); o.location = (.13, y, topo(y)+.004)
            y = .19; S = contorno(.026, .075, 5, 64); o = grade([[(p*e, q*(1-(1-e)*.35), z) for p, q in S] for e, z in ((1, -.03), (1, .012), (.9, .02), (.6, .022), (.1, .022))], alu, inc, tampas=(True, True)); o.location = (.13, y, topo(y)-.003); o.rotation_euler = (-.12, 0, 0)
    # arco
    X, Z0, H, e = .625, .30, .56, 2.3
    arco = reamostrar([(X*pot(math.cos(PI*i/400), 2/e), 0, Z0 + H*abs(math.sin(PI*i/400))**(2/e)) for i in range(401)], 241)
    def em(q):
        x = max(0, min(1, q))*240; i = min(239, int(x)); return arco[i].lerp(arco[i+1], x-i)
    def nor(q): t = em(q+.004)-em(q-.004); t.normalize(); return V((t.z, 0, -t.x))*-1
    W = .165; comp = sum((q-p).length for p, q in zip(arco, arco[1:])); PT = .17/comp  # pontas arredondadas da moldura
    def larg(q): x = min(1, max(0, min(q, 1-q))/PT); return W*max(0, 1-(1-x)**2.3)**(1/2.3)
    qs = [PT*(1-math.cos(PI/2*i/40))/1 for i in range(40)]; qs += [PT + (1-2*PT)*i/200 for i in range(201)] + [1-q for q in reversed(qs)]
    volta = [em(q) + V((0, larg(q), 0)) for q in qs] + [em(q) - V((0, larg(q), 0)) for q in reversed(qs[1:-1])]
    varrer(reamostrar(volta, 360, True), redondo(.03), capa, G, ciclo=True)
    F = []
    for i in range(121):
        q = .012 + .976*i/120; w = larg(q); nn = nor(q); F.append([em(q) + V((0, w*v, 0)) - nn*.028*(1-v*v)*min(1, w/W) for v in [j/16-1 for j in range(33)]])
    grade(F, malha, G, u_fecha=False)
    for l in (-1, 1):
        varrer(reamostrar([(l*X, 0, Z0-.005), (l*X, 0, .15), (l*(X+.002), 0, 0)], 20), redondo(.031, 32), aco, G); k.cilindro(.042, .06, (l*X, 0, Z0-.018), mat=capa, pai=G, b=.015)
    def animar(t):
        w = 2*PI*t; g.rotation_mode = 'XYZ'; g.rotation_euler = (.05 + .035*math.sin(w), .035*math.sin(w), .62 + w - .3*math.sin(w)); g.location = (0, 0, .018*math.sin(w))
    return animar
