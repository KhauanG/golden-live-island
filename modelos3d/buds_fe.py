"""Fones no estilo Buds FE: estojo branco fosco em pebble quadrado, fones grafite com ponteira e aleta de silicone.
As funções de malha daqui (aneis, plano, estojo, dobrar...) também servem ao buds_live.py."""
import math, bpy, bmesh
from mathutils import Vector, Quaternion, Matrix, Euler
PI = math.pi

# ---------- malhas ----------
def aneis(k, lista, mat, pai=None, nome='aneis', mats=None):
    """Liga anéis de pontos 3D (mesma contagem) e fecha as pontas; mats={indice_do_anel: material}."""
    n = len(lista[0]); vs = [tuple(p) for a in lista for p in a]; fs = []; quem = []
    for j in range(len(lista)-1):
        for i in range(n):
            q = (i+1) % n; fs.append((j*n+i, j*n+q, (j+1)*n+q, (j+1)*n+i)); quem.append(j)
    for a in (0, len(lista)-1):
        c = sum((Vector(p) for p in lista[a]), Vector())/n; vs.append(tuple(c)); ic = len(vs)-1
        for i in range(n): fs.append((a*n+i, a*n+(i+1) % n, ic)); quem.append(min(a, len(lista)-2))
    me = bpy.data.meshes.new(nome); me.from_pydata(vs, [], fs); lm = [mat]
    for m in (mats or {}).values():
        if m not in lm: lm.append(m)
    for m in lm: me.materials.append(m)
    for p, j in zip(me.polygons, quem): p.material_index = lm.index((mats or {}).get(j, mat)); p.use_smooth = True
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new(nome, me); bpy.context.collection.objects.link(o); o.parent = pai; return o

def plano(n, passos=192):
    """Direções unitárias de um quadrado arredondado (n=2 círculo), com passo angular uniforme."""
    r = []
    for i in range(passos):
        a = 2*PI*i/passos; c, s = math.cos(a), math.sin(a); q = (abs(c)**n+abs(s)**n)**(-1/n); r.append((c*q, s*q))
    return r

def varrer(k, pontos, raios, lado, mat, pai=None, passos=40, seg=28, n=2.0, redondo=0.):
    """Corpo afilado ao longo de uma curva (Catmull-Rom); raios=[(meia largura, meia espessura)...]; lado=direção da espessura."""
    P = [Vector(p) for p in pontos]; N = len(P)-1; lado = Vector(lado).normalized(); an = []; sec = plano(n, seg)
    def cr(a, u):
        i = min(int(u), N-1); f = u-i; g = lambda j: a[max(0, min(N, j))]
        p0, p1, p2, p3 = g(i-1), g(i), g(i+1), g(i+2)
        return .5*((2*p1)+(p2-p0)*f+(2*p0-5*p1+4*p2-p3)*f*f+(3*p1-p0-3*p2+p3)*f**3)
    ra = [Vector(r) for r in raios]
    for j in range(passos+1):
        u = N*(1-math.cos(PI*j/passos))/2; c = cr(P, u); t = (cr(P, min(N, u+.01))-cr(P, max(0, u-.01))).normalized()
        b = (lado-t*lado.dot(t)).normalized(); w = t.cross(b); r = cr(ra, u)
        if redondo and u > N-redondo: r = r*max(.03, math.sqrt(max(0, 1-((u-N+redondo)/redondo)**2)))
        an.append([c+w*(x*r[0])+b*(y*r[1]) for x, y in sec])
    return aneis(k, an, mat, pai, 'varrido')

def perfil(p, h, a0, a1, m):
    """Pontos (escala, z) de uma lateral superelíptica entre dois ângulos."""
    r = []
    for i in range(m+1):
        a = a0+(a1-a0)*i/m; c, s = math.cos(a), math.sin(a); q = (abs(c)**p+abs(s)**p)**(-1/p); r.append((max(c*q, .004), h*s*q))
    return r

# ---------- estojo ----------
def estojo(k, pai, a, h, corte, mat, dentro, fundo, n=3.7, p=2.5, folga=.007, borda=.045, abaixo=.03):
    """Base com berço esculpido (fundo(x, y) dá a profundidade 0..) e tampa oca. Devolve o pivô da tampa, no eixo da dobradiça."""
    d = plano(n, 224); ang = math.atan2(corte/h, (1-abs(corte/h)**p)**(1/p)); r = .014
    an = lambda e, z: [(a*e*x, a*e*y, z) for x, y in d]
    def quina(e, z, s):  # canto arredondado da boca do estojo
        return [an(e-r/a*(1-math.cos(q)), z-s*r*(1-math.sin(q))) for q in [PI/2*i/5 for i in range(6)]]
    zb = corte-folga/2; pf = perfil(p, h, -PI/2, ang, 40); eb = pf[-1][0]
    L = [an(e, z) for e, z in pf if z < zb-r*1.3] + quina(eb, zb, 1)
    e1 = eb-borda/a; L += [an(e1+.012, zb), an(e1+.003, zb-.004), an(e1, zb-.012), an(e1-.002, zb-abaixo+.006), an(e1-.012, zb-abaixo)]
    marca = len(L)-3; m = 84
    for i in range(1, m+1):
        e = (e1-.012)*(1-i/m)+.002; L.append([(x, y, zb-abaixo-fundo(x, y)) for x, y, _ in an(e, 0)])
    aneis(k, L, mat, pai, 'base', {j: dentro for j in range(marca, len(L))})
    eixo = Vector((0, a*eb-.018, corte)); piv = k.vazio('tampa', pai); piv.location = eixo
    zt = corte+folga/2; pf = perfil(p, h, PI/2, ang, 40)
    L = [an(e, z) for e, z in pf if z > zt+r*1.3] + quina(eb, zt, -1); H = h-.05-zt
    L += [an(e1+.014, zt), an(e1+.004, zt+.004), an(e1, zt+.014)]; marca = len(L)-2
    for i in range(1, 30):
        q = PI/2*i/29; c, s = math.cos(q), math.sin(q); f = (c**2.6+s**2.6)**(-1/2.6); L.append(an(max(e1*c*f, .004), zt+.014+(H-.014)*s*f))
    t = aneis(k, L, mat, piv, 'tampa', {j: dentro for j in range(marca, len(L))}); t.data.transform(Matrix.Translation(-eixo))
    # dobradiça: cilindro da base no meio e dois laterais presos à tampa, todos no mesmo eixo
    k.cilindro(.02, .30, eixo-Vector((0, .0, 0)), (0, PI/2, 0), mat, pai, v=40, b=.005)
    for s in (-1, 1): k.cilindro(.02, .09, (s*.2, 0, 0), (0, PI/2, 0), mat, piv, v=40, b=.005)
    return piv

def cova(x, y, cx, cy, a, b, prof, giro=0, n=2.3, macio=.16):
    """Cavidade oval de borda macia."""
    c, s = math.cos(giro), math.sin(giro); u, v = x-cx, y-cy; u, v = (c*u+s*v)/a, (-s*u+c*v)/b
    q = (abs(u)**n+abs(v)**n)**(1/n)
    if q >= 1+macio: return 0.
    w = min(1., (1+macio-q)/(2.9*macio)); return prof*w*w*(3-2*w)

def junta(*v, r=.07):
    """Máximo suave, para as cavidades se unirem sem vinco."""
    m = v[0]
    for b in v[1:]:
        if m > 0 and b > 0: h = max(r-abs(m-b), 0)/r; m = max(m, b)+h*h*r/4*min(1, 12*min(m, b)/r)
        else: m = max(m, b)
    return m
def pastilha(k, larg, alt, esp, pos, rot, mat, pai):
    """Pílula fina (LED, microfone, porta)."""
    r = alt/2; m = 14; c = [(larg/2-r+r*math.cos(q), r*math.sin(q)) for q in [-PI/2+PI*i/m for i in range(m+1)]]; c += [(-x, -y) for x, y in c]
    an = [[(x*e, y*e, z) for x, y in c] for e, z in ((1, -esp), (1, 0), (.93, esp*.35))]
    o = aneis(k, an, mat, pai, 'pastilha'); o.location = pos; o.rotation_euler = rot; return o

# ---------- fone ----------
def contato(k, corpo, de, r, mat, pai, para=(0, 0, 1)):
    """Pino metálico assentado exatamente na superfície do corpo."""
    ok, p, n, _ = corpo.ray_cast(Vector(de), Vector(para)); o = k.cilindro(r, .010, p, mat=mat, pai=pai, v=32, b=.003); o.rotation_euler = n.to_track_quat('Z', 'Y').to_euler(); return o

def ponteira(k, pai, pos, direcao, r, comp, mat, escuro, bico):
    """Ponteira de silicone em cogumelo com furo e tela, mais o bico por baixo."""
    e = k.vazio('ponteira', pai); e.location = pos; e.rotation_mode = 'QUATERNION'; e.rotation_quaternion = Vector(direcao).to_track_quat('Z', 'Y')
    k.torneado([(0, -.11), (.62*r, -.11), (.55*r, 0), (.5*r, comp*.5), (0, comp*.5)], bico, e, passos=48)
    f = .40*r; cup = [(.56*r, .02*comp), (.90*r, .0), (.985*r, .05*comp), (1.0*r, .16*comp), (.97*r, .34*comp), (.89*r, .55*comp), (.77*r, .75*comp), (.63*r, .91*comp), (.52*r, .985*comp), (.45*r, comp), (f, .975*comp), (f*.95, .9*comp), (f*.93, .72*comp), (0, .72*comp)]
    o = k.torneado(cup, mat, e, passos=64); k.subdiv(o, 1); k.cilindro(f*.98, .012, (0, 0, .74*comp), mat=escuro, pai=e, v=40)
    return e

def fone_fe(k, lado, M):
    """Fone com a face externa para +Z, comprido em Y; lado=+-1 espelha."""
    g = k.vazio('fone'); an = []; d = plano(2.35, 96); c = lambda x, y, z: Vector((lado*x, y, z))
    # (escala x, escala y, z, desvio x, desvio y): da face até o lado do ouvido
    T = [(.006, .008, .1385), (.06, .085, .138), (.11, .155, .135), (.150, .212, .128), (.172, .240, .118), (.183, .2535, .105), (.186, .257, .098),
         (.184, .2555, .094), (.184, .2555, .089), (.188, .260, .085), (.200, .272, .066), (.207, .279, .040), (.209, .281, .012), (.207, .279, -.018), (.202, .272, -.048),
         (.192, .256, -.082), (.176, .228, -.114), (.152, .190, -.143), (.118, .144, -.165), (.075, .09, -.179), (.03, .036, -.184), (.004, .005, -.185)]
    for sx, sy, z in T:
        q = max(0, -z-.03); an.append([c(sx*x-.25*q, sy*y-.32*q, z) for x, y in d])
    corpo = aneis(k, an, M['corpo'], g, 'corpo', {**{j: M['face'] for j in range(0, 6)}, 6: M['escuro'], 7: M['escuro'], 8: M['escuro']})
    # cinta de silicone com a aleta
    cin = [(.200, .272, .030), (.213, .285, .030), (.2175, .2895, .024), (.219, .291, .006), (.218, .290, -.016), (.214, .286, -.034), (.206, .277, -.041), (.196, .266, -.041)]
    aneis(k, [[c(sx*x, sy*y, z) for x, y in d] for sx, sy, z in cin], M['asa'], g, 'cinta')
    varrer(k, [c(-.045, .150, -.006), c(-.050, .240, -.006), c(-.032, .315, -.012), c(.018, .368, -.022), c(.080, .384, -.034), c(.122, .368, -.040)],
           [(.120, .034), (.112, .033), (.082, .030), (.056, .027), (.043, .026), (.036, .024)], (0, 0, 1), M['asa'], g, 72, redondo=.75)
    ponteira(k, g, c(-.062, -.088, -.165), c(-.42, -.42, -1), .150, .165, M['ponta'], M['escuro'], M['corpo'])
    pastilha(k, .062, .017, .006, c(0, .2155, .1265), (-.42, 0, 0), M['escuro'], g)
    for x in (-.032, .032): contato(k, corpo, c(.055+x, .105-x*.4, -.4), .0135, M['ouro'], g)
    return g

# ---------- animação ----------
def quat(rx, ry, rz): return Euler((rx, ry, rz)).to_quaternion()
def coreografia(k, g, piv, fones, abre=101, giro=(-.36, .34), z=(0, .2), esc=(1, 1.3), volta=1.35, cresce=1.12):
    """fones=[(objeto, posição guardada, quat guardado, posição no ar, quat no ar)]. t=0: aberto e com os fones no ar."""
    for f in fones: f[0].parent = g; f[0].rotation_mode = 'QUATERNION'
    def animar(t):
        c = bpy.context.scene.cycles; c.samples = min(c.samples, 28)   # 28 com redução de ruído já fica limpo e mantém o quadro abaixo de 4 s
        t %= 1; u = t if t <= .5 else t-1          # -0.5..0.5, zero é a pose de vitrine
        x = max(-1, min(1, u/.34)); ar = 1-k.suave((abs(u)-.05)/.27); sobe = 1-k.suave((abs(u)-.12)/.20); lado = k.suave((ar-.12)/.88)
        tampa = 1-k.suave((abs(u)-.30)/.145)
        y = giro[0]+giro[1]*math.sin(2*PI*t); g.rotation_euler = (0, 0, y); e = esc[1]+(esc[0]-esc[1])*k.suave(tampa*1.15); g.scale = (e, e, e)
        g.location = (.27*e*tampa*math.sin(y), 0, z[0]+(z[1]-z[0])*(1-k.suave(tampa*1.15))); piv.rotation_euler = (-math.radians(abre)*tampa, 0, 0)
        for i, (o, p0, q0, p1, q1) in enumerate(fones):
            p0, p1 = Vector(p0), Vector(p1); w = k.suave(ar*1.0)
            o.location = (p0.x+(p1.x-p0.x)*lado+math.copysign(.10*math.sin(PI*x)**2*lado, p1.x), p0.y+(p1.y-p0.y)*lado, p0.z+(p1.z-p0.z)*sobe+.018*math.sin(4*PI*t+i*1.6)*w)
            o.scale = [1+(cresce-1)*w]*3
            o.rotation_quaternion = Quaternion((0, 0, 1), volta*math.sin(PI*x)*w) @ q0.slerp(q1, w)
    return animar

def montar(k):
    g = k.vazio()
    branco = k.material('branco', (.83, .835, .845), rug=.42); dentro = k.material('dentro', (.70, .71, .73), rug=.38)
    esc = k.material('escuro', (.012, .012, .014), rug=.6)
    M = dict(corpo=k.material('grafite', (.060, .063, .070), .25, .36, .25), face=k.material('face', (.075, .079, .088), .45, .24, .6), escuro=esc,
             asa=k.material('silicone', (.035, .037, .042), 0, .48), ponta=k.material('silicone2', (.045, .047, .053), 0, .42), ouro=k.material('ouro', (.9, .62, .28), 1, .25))
    a, h, corte = .625, .345, .055
    def fundo(x, y):
        s = abs(x); return junta(cova(s, y, .262, .02, .222, .315, .20, -.12), cova(s, y, .232, -.11, .12, .13, .30), cova(s, y, .30, .35, .13, .11, .085))
    piv = estojo(k, g, a, h, corte, branco, dentro, fundo)
    led = k.material('led', (.02, .5, .12), emissao=(.02, .85, .16), forca=1.1)
    pastilha(k, .05, .016, .006, (0, -.6235, -.045), (PI/2+.03, 0, 0), led, g)
    pastilha(k, .05, .014, .006, (0, -.14, corte-.0315), (0, 0, 0), led, g)
    pastilha(k, .20, .07, .006, (0, .6075, -.11), (-PI/2-.09, 0, 0), esc, g)
    fones = []
    for s in (-1, 1):
        f = fone_fe(k, s, M); b = k.vazio('fone_g'); f.parent = b
        fones.append((b, (s*.262, .02, corte-.016), quat(0, 0, s*-.12), (s*.36, -.20, .56), quat(1.25, 0, .95) if s < 0 else quat(1.75, .1, PI-.62)))
    g2 = k.vazio('palco'); g.parent = g2; g2.location = (.05, 0, -.53)
    return coreografia(k, g, piv, fones, z=(0, .47), esc=(1.1, 1.38))
