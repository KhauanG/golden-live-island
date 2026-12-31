"""Caixa de som portátil cilíndrica em tecido, com radiadores passivos que pulsam, alça e botões em relevo."""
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
    g = k.vazio('caixa'); G = k.vazio('escala', g); G.scale = (1.09,)*3; G.location = (0, 0, -.03)
    tecido = trama(k, 'tecido', (.008, .045, .17), (.035, .20, .62), 20, rug=.75, relevo=.012, brilho=.35, diagonal=True)
    borr = k.material('borracha', (.022, .030, .050), rug=.42); alma = k.material('membrana', (.016, .02, .032), rug=.33); met = k.material('disco', (.42, .60, .95), 1, .24); aro = k.material('aro', (.72, .80, .92), 1, .2)
    icone = k.material('icones', (.86, .90, .96), rug=.4); led = k.material('luz', (.8, .95, 1), emissao=(.7, .92, 1), forca=3); fita = trama(k, 'fita', (.012, .018, .032), (.06, .08, .125), 30, rug=.7, relevo=.006)
    R, M = .375, .70
    def volta(pf, mats, pai, qual=None, tampas=(False, False), N=144): return grade([[(x, r*math.cos(2*PI*i/N), r*math.sin(2*PI*i/N)) for i in range(N)] for r, x in pf], mats, pai, tampas=tampas, qual=qual)
    # corpo de tecido, com as pontas virando para dentro
    pt = [(R - .03*(1-math.sin(PI/2*i/8)), .03*(1-math.cos(PI/2*i/8))) for i in range(9)]
    volta([(R-.03, -M+.0)] + [(r, -M+x) for r, x in pt[1:]] + [(R, -M+.03+(2*M-.06)*i/24) for i in range(1, 24)] + [(r, M-x) for r, x in reversed(pt[1:])] + [(R-.03, M)], tecido, G)
    pulsos = []
    for l in (-1, 1):
        e = k.vazio('ponta', G); e.rotation_euler = (0, 0, 0 if l > 0 else PI)
        # para-choque de borracha, aro metálico e poço
        pf = [(R-.05, M-.03), (R-.022, M-.004), (R-.012, M+.004)] + [(R-.012+.014*math.sin(PI/2*i/6), M+.004+.016*(1-math.cos(PI/2*i/6))) for i in range(1, 7)] + [(R+.002, M+.05)]
        pf += [(R+.002-.055*(1-math.cos(PI/2*i/12)), M+.05+.085*math.sin(PI/2*i/12)) for i in range(1, 13)] + [(R-.062-.018*math.sin(PI/2*i/6), M+.135-.018*(1-math.cos(PI/2*i/6))) for i in range(1, 7)] + [(R-.082, M+.05), (R-.084, M+.03)]
        volta(pf, borr, e)
        volta([(R-.072+.009*math.cos(t), M+.122+.007*math.sin(t)) for t in [2*PI*i/12 for i in range(13)]], aro, e)
        # radiador passivo: suspensão em meia-cana e disco; a chave de forma empurra tudo
        def rad(p):
            x0 = M+.055; ps = [(R-.078, x0)]
            for i in range(1, 17): q = i/16; ps.append((R-.082-.066*q, x0 + p*k.suave(q) + .026*math.sin(PI*q)))
            r = ps[-1][0]; b = x0+p; return ps + [(r-.004, b+.002), (r-.008, b+.012), (r-.014, b+.016), (r-.05, b+.014), (r-.10, b+.008), (r-.106, b+.004), (r-.112, b+.008), (r-.15, b+.010), (.02, b+.011)]
        N = 144; rp, rg = rad(0), rad(.065); o = volta(rp, [alma, met], e, qual=lambda i: 0 if i < 17 else 1, tampas=(False, True))
        o.shape_key_add(name='Base'); ch = o.shape_key_add(name='pulso'); ch.slider_min = -1
        for i, v in enumerate(ch.data): v.co.x += rg[min(i//N, len(rg)-1)][1] - rp[min(i//N, len(rp)-1)][1]
        pulsos.append(ch)
    # peças que acompanham a curva do cilindro: (posição no comprimento, arco) em torno do ângulo A
    def curvo(cont, niveis, mat, A, cx=0, cs=0):
        an = []
        for s, h in niveis:
            an.append([(cx+x*s, -(R+h)*math.cos(A+(cs+y*s)/R), (R+h)*math.sin(A+(cs+y*s)/R)) for x, y in cont])
        return grade(an, mat, G, tampas=(False, True))
    def ret(a, b, r, n=10):
        c = []
        for sx, sy, t0 in ((1, 1, 0), (-1, 1, 1), (-1, -1, 2), (1, -1, 3)):
            c += [(sx*(a-r)+r*math.cos(PI/2*(t0+i/n)), sy*(b-r)+r*math.sin(PI/2*(t0+i/n))) for i in range(n+1)]
        return [tuple(p[:2]) for p in reamostrar([(*p, 0) for p in c], 160, True)]
    A = math.radians(43)
    curvo(ret(.50, .078, .076), [(1.02, -.01), (1.02, .004), (1.0, .012), (.985, .015), (.95, .015), (.7, .015), (.4, .015), (.1, .015)], borr, A)
    alto = lambda f=1: [(1, .008), (1, .022), (.93, .027), (.8, .028), (.4, .028), (.05, .028)]
    def barra(x, a, b, ang=0):
        c = ret(a, b, min(a, b)*.95, 6); ca, sa = math.cos(ang), math.sin(ang); curvo([(p*ca-q*sa, p*sa+q*ca) for p, q in c], alto(), icone, A, x)
    barra(-.17, .040, .011); barra(.17, .040, .011); barra(.17, .011, .040)
    tri = [(.040*math.cos(2*PI*i/3), .040*math.sin(2*PI*i/3), 0) for i in range(3)]; tr = []  # triângulo de tocar com cantos redondos
    for i in range(3): tr += [V(tri[i]) + V((.010*math.cos(2*PI*i/3+u*PI/15), .010*math.sin(2*PI*i/3+u*PI/15), 0)) for u in range(-5, 6)]
    curvo([(p.x, p.y) for p in reamostrar(tr, 90, True)], alto(), icone, A, 0)
    def fio(ps, r=.0085): varrer([(x, -(R+.018)*math.cos(A+y/R), (R+.018)*math.sin(A+y/R)) for x, y in ps], redondo(r, 14), icone, G)
    fio([(-.36 + .034*math.sin(t), -.003 + .034*math.cos(t)) for t in [.65 + (2*PI-1.3)*i/40 for i in range(41)]]); fio([(-.36, .004 + .036*i/6) for i in range(7)])
    for i in range(4): curvo(ret(.011, .011, .0108, 6), [(1, .01), (1, .018), (.8, .020), (.1, .020)], led, A, .32 + .038*i)
    # base de borracha e porta de carga atrás
    curvo(ret(.52, .10, .07), [(1.02, -.01), (1.02, .006), (1, .016), (.95, .020), (.5, .020), (.1, .020)], borr, -PI/2)
    curvo(ret(.17, .055, .05), [(1.03, -.01), (1.03, .004), (1, .011), (.95, .013), (.5, .013), (.1, .013)], borr, PI-.25)
    curvo(ret(.035, .010, .0095), [(1, .01), (1, .019), (.8, .020), (.1, .020)], aro, PI-.25, .10)
    # alça de fita presa nos para-choques
    xa, za, al = M+.055, R, .20; cam = [(xa*pot(math.cos(PI*i/300), 2/3.4), 0, za + al*math.sin(PI*i/300)**(2/2.6)) for i in range(301)]
    varrer(reamostrar(cam, 160), k.superelipse(.058, .0125, 3.5, 40), fita, G, lateral=(0, 1, 0))
    for l in (-1, 1): k.caixa((.072, .155, .05), (l*xa, 0, za+.006), mat=borr, pai=G, b=.016); k.caixa((.05, .128, .016), (l*xa, 0, za+.042), mat=aro, pai=G, b=.006)
    def animar(t):
        w = 2*PI*t; g.rotation_euler = (.04 + .03*math.sin(w), .03*math.sin(w), .60 + w - .3*math.sin(w)); g.location = (0, 0, .015*math.sin(w))
        f = (6*t) % 1; p = math.sin(PI*f**.62)**2  # seis batidas por volta: sobe rápido, volta macio
        for i, c in enumerate(pulsos): c.value = p*1.0 - .15*math.sin(PI*f)**2
    return animar
