"""Fones brancos de haste com estojo em pé. Também guarda as peças comuns de fones (campo de distância,
estojo com cavidades e dobradiça, animação) usadas por airpods_pro.py e tws.py. Medidas em milímetros."""
import math, bpy, bmesh
import numpy as np
from mathutils import Vector

# ---------- corpo orgânico: campo de distância -> malha lisa ----------
def _p(*v): return np.array(v, float)
def elipsoide(c, r):
    c, r = _p(*c), _p(*r)
    def f(p):
        q = p-c; a = np.linalg.norm(q/r, axis=-1); b = np.linalg.norm(q/r**2, axis=-1)
        return a*(a-1)/np.maximum(b, 1e-9)
    return f
def cone(a, b, ra, rb, esc=(1, 1, 1)):
    """Bastão de pontas redondas de a até b, com raio variando de ra a rb; esc achata a seção."""
    e = _p(*esc); a, b = _p(*a)/e, _p(*b)/e; d = b-a; l = d@d; m = e.min()
    def f(p):
        q = p/e; h = np.clip(((q-a)@d)/l, 0, 1); return (np.linalg.norm(q-a-h[..., None]*d, axis=-1)-(ra+(rb-ra)*h))*m
    return f
def plano(c, n):
    c, n = _p(*c), _p(*n); n = n/np.linalg.norm(n); return lambda p: (p-c)@n
def une(f, g, k):
    def h(p): a, b = f(p), g(p); t = np.maximum(k-np.abs(a-b), 0)/k; return np.minimum(a, b)-t*t*k/4
    return h
def corta(f, g, k):
    m = une(lambda p: -f(p), lambda p: -g(p), k); return lambda p: -m(p)
def grad(f, p, e=.02):
    g = np.stack([f(p+_p(*d)*e)-f(p-_p(*d)*e) for d in np.eye(3)], -1)/(2*e); return g
def malha(k, f, mn, mx, passo, mat, pai, nome='corpo'):
    """Extrai a superfície f=0 (redes de superfície) e assenta cada ponto exatamente nela."""
    mn = _p(*mn); n = np.ceil((_p(*mx)-mn)/passo).astype(int)+1
    G = np.stack(np.meshgrid(*[mn[i]+passo*np.arange(n[i]) for i in range(3)], indexing='ij'), -1); s = f(G) < 0
    c = [s[i:n[0]-1+i, j:n[1]-1+j, l:n[2]-1+l] for i in (0, 1) for j in (0, 1) for l in (0, 1)]
    q = sum(x.astype(int) for x in c); viva = (q > 0) & (q < 8); idx = -np.ones(viva.shape, int); idx[viva] = np.arange(viva.sum())
    v = mn+passo*(np.argwhere(viva)+.5)
    for _ in range(12):
        g = grad(f, v); v = v-np.clip(f(v)/np.maximum((g*g).sum(-1), .05), -passo, passo)[:, None]*g
    fs = []
    for ax in range(3):
        b, d = (ax+1) % 3, (ax+2) % 3; A = np.moveaxis(s, (ax, b, d), (0, 1, 2)); I = np.moveaxis(idx, (ax, b, d), (0, 1, 2))
        e0 = A[:-1, 1:-1, 1:-1]; e1 = A[1:, 1:-1, 1:-1]; w = np.argwhere(e0 != e1)
        for i, j, l in w:
            t = [I[i, j, l], I[i, j+1, l], I[i, j+1, l+1], I[i, j, l+1]]; fs.append(t if e0[i, j, l] else t[::-1])
    me = bpy.data.meshes.new(nome); me.from_pydata(v.tolist(), [], [list(map(int, t)) for t in fs]); me.update()
    o = bpy.data.objects.new(nome, me); bpy.context.collection.objects.link(o); return k._fim(o, mat, True, pai)
def decalque(k, f, c, dire, a, b, mat, pai, cima=(0, 0, 1), alto=.07, nexp=2.0, aneis=8):
    """Peça fina (grade, furo, plaquinha) moldada sobre a superfície f, vista da direção dire."""
    w = Vector(dire).normalized(); u = Vector(cima).cross(w).normalized(); v = w.cross(u); ct = k.superelipse(a, b, nexp, 56)
    pts = [(0, 0, alto)]+[(x*r, y*r, alto) for r in np.linspace(1/aneis, 1, aneis) for x, y in ct]+[(x*1.03, y*1.03, -.2) for x, y in ct]
    P = np.array([list(Vector(c)+u*x+v*y+w*12) for x, y, _ in pts]); h = np.array([q[2] for q in pts]); W = _p(*w); n = 56
    for _ in range(90): P = P-((f(P)-h)*.8)[:, None]*W
    fs = [(0, 1+i, 1+(i+1) % n) for i in range(n)]+[(1+r*n+i, 1+(r+1)*n+i, 1+(r+1)*n+(i+1) % n, 1+r*n+(i+1) % n) for r in range(aneis) for i in range(n)]
    me = bpy.data.meshes.new('decalque'); me.from_pydata(P.tolist(), [], fs); me.update(); o = bpy.data.objects.new('decalque', me); bpy.context.collection.objects.link(o)
    return k._fim(o, mat, True, pai)

# ---------- estojo ----------
def pilula(a, b, n=2.2, cx=0, cy=0, m=20):
    """Contorno alongado: lados retos e pontas redondas (raio = metade da profundidade)."""
    r = min(a, b)*.999; pts = []
    for sx, sy, i0 in ((1, 1, 0), (-1, 1, 1), (-1, -1, 2), (1, -1, 3)):
        for i in range(m+1):
            t = math.pi/2*(i0+i/m); c, s = math.cos(t), math.sin(t); g = lambda x: math.copysign(abs(x)**(2/n), x) if abs(x) > 1e-9 else 0
            pts.append((cx+sx*(a-r)+r*g(c), cy+sy*(b-r)+r*g(s)))
        if sy*sx > 0: pts += [(cx+sx*(a-r)*(1-j/7), cy+sy*b) for j in range(1, 14)]
    return pts
def abaula(o, a, H, z0, q):
    """Estufa de leve a frente do estojo, para o brilho correr pela superfície em vez de ficar chapado."""
    for v in o.data.vertices:
        x, y, z = v.co; h = min(1, max(-1, 2*(z+z0)/H-1))
        if y < 0: v.co.y = y*(1+q*(1-min(1, (x/a)**2))*(1-h*h))
def acaba(o, ang=35):
    """Aplica os modificadores e deixa planos planos, curvas lisas e cantos vivos."""
    bpy.context.view_layer.update(); me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())); o.modifiers.clear(); o.data = me
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    for p in me.polygons: p.use_smooth = True
    me.set_sharp_from_angle(angle=math.radians(ang)); w = o.modifiers.new('n', 'WEIGHTED_NORMAL'); w.keep_sharp = True; w.weight = 80; return o
def arco(n, i0=0): return [math.pi/2*i/n for i in range(i0, n+1)]
def estojo(k, g, mat, dentro, metal, a, b, H, zs, R, Rz, cavs, nc=2.2, e=2.15, parede=1.5, deck=1.1, dob=20, Rt=None, fresta=.09, bojo=.1):
    """Corpo de z=0 a zs e tampa de zs a H. cavs: (x da cavidade, meia largura, meia profundidade, x da haste, raio da haste, fundo, y da haste). Devolve o eixo da tampa."""
    Rt = Rt or Rz; q = 2/e; lb = .45; P = lambda i: pilula(a-i, b-i, nc)
    casca = lambda t, rz: (R*(1-math.sin(t)**q), rz*(1-math.cos(t)**q) if t < math.pi/2-1e-6 else rz)
    fora = [casca(t, Rz) for t in arco(22, 1)]+[(0, zs-lb-fresta)]; labio = [(lb*(1-math.cos(t)), zs-fresta-lb+lb*math.sin(t)) for t in arco(5, 1)]
    dl = [(parede-.3+.3*math.sin(t), zs-fresta-.3+.3*math.cos(t)) for t in arco(4)]
    corpo = k.camadas([(P(i), z) for i, z in fora+labio+dl+[(parede, zs-deck)]], mat, g); corpo.data.materials.append(dentro)
    abaula(corpo, a, H, 0, bojo); zd = zs-deck
    for cx, ca, cb, hx, hr, fundo, hy in cavs:
        L = [(pilula(hr, hr, 2, hx, hy), zd-fundo), (pilula(hr, hr, 2, hx, hy), zd-12)]
        for s in np.linspace(0, 1, 7)[1:]: m = math.sin(s*math.pi/2); L.append((pilula(hr+(ca-hr)*m, hr+(cb-hr)*m, 2, hx+(cx-hx)*m, hy*(1-m)), zd-12+7*(1-math.cos(s*math.pi/2))))
        L += [(pilula(ca+.8*(1-math.cos(t)), cb+.8*(1-math.cos(t)), 2, cx), zd-.8+.8*math.sin(t)) for t in arco(6)]
        L.append((pilula(ca+.8, cb+.8, 2, cx), zd+3)); c = k.camadas(L, dentro, g); k.booleano(corpo, c); c.hide_viewport = False
    acaba(corpo)
    piv = k.vazio('tampa', g); py = b-.2; piv.location = (0, py, zs); ht = H-zs
    dentroT = [(parede+(R-1)*(1-math.sin(t)**q), ht-parede-(Rt-1)*(1-math.cos(t)**q)) for t in arco(16, 1)]
    dl2 = [(parede-.3+.3*math.sin(t), fresta+.3-.3*math.cos(t)) for t in reversed(arco(4))]; lab2 = [(lb*(1-math.cos(t)), fresta+lb-lb*math.sin(t)) for t in reversed(arco(5, 1))]
    top = [(0, fresta+lb)]+[(i, ht-z) for i, z in reversed([casca(t, Rt) for t in arco(22, 1)])]
    tampa = k.camadas([(P(i), z) for i, z in dentroT+dl2+lab2+top], mat, piv, pos=(0, -py, 0)); abaula(tampa, a, H, zs, bojo); acaba(tampa)
    # dobradiça: eixo no ponto de giro, uma aba em cada parte
    if dob:
        k.cilindro(.95, dob, (0, 0, 0), (0, math.pi/2, 0), metal, piv, 40, .2)
        for z, pai, y in ((2.0, piv, .12), (zs-2.0, g, b-.08)):
            L = [(k.superelipse(dob/2-i, 1.95-i, 7, 96), h) for h, i in ((-.4, 0), (.12, 0), (.24, .06), (.3, .2))]; acaba(k.camadas(L, metal, pai, (0, y, z), (-math.pi/2, 0, 0)))
    return piv

# ---------- animação comum ----------
def animacao(k, g, piv, fones, casa, solto, centro, zoom=1.15, escala=1, abre=105, yaw0=0, b_tampa=8):
    """fones: [(objeto, lado)]. casa/solto: (x, y, z, giro z, tomba x, tomba y) guardado e flutuando; valores para o lado -1 (o outro é espelhado)."""
    def animar(t):
        cy = bpy.context.scene.cycles; cy.max_bounces = 4; cy.diffuse_bounces = 2; cy.glossy_bounces = 2; cy.caustics_reflective = False; cy.use_light_tree = False  # quadro mais rápido, sem diferença visível
        t = t % 1; baixo = k.janela(t, .05, .32, .68, .95); fecha = k.janela(t, .27, .43, .57, .73); w = 2*math.pi*t
        z = escala*(1+(zoom-1)*fecha); g.scale = (z, z, z); gz = yaw0+w-.8*math.sin(w); g.rotation_euler = (0, 0, gz); fy = b_tampa*(1-fecha)*z
        zc = centro[0]+(centro[1]-centro[0])*(fecha+baixo)/2; g.location = (fy*math.sin(gz), 0, -zc*z); piv.rotation_euler = (-math.radians(abre)*(1-fecha), 0, 0)
        for o, s in fones:
            v = [q+(p-q)*baixo for p, q in zip(casa, solto)]; m = (1-baixo)
            # sobe primeiro na vertical e só depois se afasta, para não encostar nas bordas
            lat = k.suave((m-.55)/.45); v[0] = casa[0]+(solto[0]-casa[0])*lat; v[1] = casa[1]+(solto[1]-casa[1])*lat
            for i in (3, 4, 5): v[i] = casa[i]+(solto[i]-casa[i])*lat
            o.location = (-s*v[0], v[1], v[2]+m*.9*math.sin(w*1+(0 if s < 0 else math.pi))); o.rotation_euler = (math.radians(v[4]), -s*math.radians(v[5]), -s*math.radians(v[3]))
    return animar
def espelha(o):
    """Segundo fone: cópia espelhada em X com a malha realmente invertida (sem escala negativa)."""
    def cop(x, pai):
        n = x.copy()
        if x.data: n.data = x.data.copy()
        bpy.context.collection.objects.link(n); n.parent = pai; M = None
        if x.data and pai:
            from mathutils import Matrix
            S = Matrix.Diagonal((-1, 1, 1, 1)); n.data.transform(x.matrix_basis); n.matrix_basis = Matrix.Identity(4); n.data.transform(S); n.data.flip_normals(); n.data.update()
        for f in x.children: cop(f, n if x.data is None else n)
        return n
    return cop(o, o.parent)

def volume(m, claro, escuro, de=-.45, ate=.62, luz=(-.5, -.5, .7)):
    """Escurece de leve as faces que fogem da luz principal: dá volume ao branco sem estourar."""
    nt = m.node_tree; b = next(n for n in nt.nodes if n.type == 'BSDF_PRINCIPLED'); N = nt.nodes.new
    ge = N('ShaderNodeNewGeometry'); d = N('ShaderNodeVectorMath'); d.operation = 'DOT_PRODUCT'; d.inputs[1].default_value = Vector(luz).normalized()
    mr = N('ShaderNodeMapRange'); mr.inputs['From Min'].default_value = de; mr.inputs['From Max'].default_value = ate; ra = N('ShaderNodeValToRGB')
    ra.color_ramp.elements[0].color = (*escuro, 1); ra.color_ramp.elements[1].color = (*claro, 1)
    nt.links.new(ge.outputs['Normal'], d.inputs[0]); nt.links.new(d.outputs['Value'], mr.inputs['Value']); nt.links.new(mr.outputs['Result'], ra.inputs[0]); nt.links.new(ra.outputs[0], b.inputs['Base Color']); return m
def brancos(k):
    return dict(br=volume(k.material('branco', (.74, .75, .765), rug=.18, verniz=.7), (.88, .885, .89), (.38, .4, .44)), de=volume(k.material('branco_dentro', (.6, .6, .6), rug=.38), (.7, .705, .72), (.24, .26, .3)),
        me=k.material('metal', (.86, .87, .89), 1, .42), pr=k.material('grade', (.03, .03, .034), .3, .5), ci=k.material('aro', (.45, .46, .48), 1, .3))

def fone(k, g, M):
    """Fone esquerdo: haste em -z, saída de som para +x, frente -y."""
    o = k.vazio('fone', g); f = une(elipsoide((4.6, .6, 0), (6.6, 7.6, 7.7)), cone((5, .4, 0), (11.2, .2, 1.2), 6.0, 3.9), 3.5)
    f = une(f, cone((0, -1.2, -1.5), (0, -1.2, -34), 3.3, 2.95), 4.2); f = corta(f, plano((13, .2, 1.4), (1, 0, .12)), 1.1); f = corta(f, plano((0, 0, -30), (0, 0, -1)), .5)
    malha(k, f, (-6, -11, -32), (18, 11, 11), .5, M['br'], o)
    k.torneado([(0, -31.6), (2.1, -31.6), (2.6, -31.45), (2.95, -31), (3.0, -30.4), (3.0, -29.7), (0, -29.7)], M['ci'], o, pos=(0, -1.2, 0))
    k.cilindro(1.3, .2, (0, -1.2, -31.62), mat=M['pr'], pai=o, v=32)
    decalque(k, f, (14, .2, 1.4), (1, 0, .12), 2.0, 2.6, M['pr'], o, alto=.03); decalque(k, f, (5.5, -7, 3.4), (.25, -1, .35), 2.3, 1.05, M['pr'], o); decalque(k, f, (0, 0, -8), (-1, -.4, 0), .9, 2.1, M['pr'], o)
    return o

def montar(k):
    g = k.vazio(); M = brancos(k); a, b, H, zs = 22.2, 10.8, 53.5, 37.5; c = 14.6
    cavs = [(s*10.2, 9.45, 8.3, s*c, 3.7, 33, -1.8) for s in (-1, 1)]
    piv = estojo(k, g, M['br'], M['de'], M['me'], a, b, H, zs, 9.6, 9.6, cavs)
    k.cilindro(.55, .3, (0, -b*1.1+.02, 28), (math.pi/2, 0, 0), k.material('led', (.1, .5, .2), emissao=(.25, 1, .4), forca=2.5), g, 24)
    k.cilindro(3.6, .3, (0, b, 20), (math.pi/2, 0, 0), M['br'], g, 64, .1)
    f1 = fone(k, g, M); f2 = espelha(f1)
    return animacao(k, g, piv, [(f1, -1), (f2, 1)], (-c, -.6, zs-1.5, 0, 0, 0), (-13.5, -5, 74, -48, 6, 8), (42, 26.7), 1.25, .0235, yaw0=.12)
