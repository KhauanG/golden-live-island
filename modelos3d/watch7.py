"""Relógio redondo fino de alumínio verde-escuro. As funções de cima também servem a watch_ultra.py e pulseira.py.
Peças montadas com a tela para +Z e 12 h em +Y; o grupo "corpo" vira a tela para a câmera."""
import bpy, math, os
from mathutils import Vector, Euler, Matrix
PI = math.pi

# ---------- ferramentas ----------
def malha(vs, fs, mat, pai, liso=True, angulo=35):
    import bmesh
    me = bpy.data.meshes.new('peca'); me.from_pydata(vs, [], fs); me.validate()
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-6); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new('peca', me); bpy.context.collection.objects.link(o); o.parent = pai; me.materials.append(mat)
    if liso: vincar(o, angulo)
    return o
def vincar(o, angulo=35):
    """Sombreado suave, mas com quina viva acima do ângulo."""
    for p in o.data.polygons: p.use_smooth = True
    o.data.set_sharp_from_angle(angle=math.radians(angulo)); return o
def curva(pontos, passos=14):
    """Catmull-Rom centrípeta simples por pontos (y, z, largura, espessura)."""
    P = [Vector(p) for p in pontos]; P = [2*P[0]-P[1]] + P + [2*P[-1]-P[-2]]; r = []
    for i in range(1, len(P)-2):
        a, b, c, d = P[i-1:i+3]
        for j in range(passos):
            t = j/passos; r.append(.5*((2*b)+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    return r + [P[-2]]
def fita(k, pontos, mat, pai, n=3.6, lados=48, passos=24, ponta=.13):
    """Pulseira: seção arredondada que percorre a curva no plano YZ com largura e espessura variáveis."""
    c = curva(pontos, passos); vs = []; fs = []; m = len(c); d = 0
    for i in range(m-2, -1, -1):  # arredonda a ponta solta
        d += math.hypot(c[i][0]-c[i+1][0], c[i][1]-c[i+1][1])
        if i == m-2: c[-1] = Vector((*c[-1][:2], max(.02, c[-1][2]-2*ponta), c[-1][3]*.8))
        if d < ponta: c[i] = Vector((*c[i][:2], c[i][2]-2*ponta*(1-math.sqrt(1-((ponta-d)/ponta)**2)), c[i][3]))
    for i, p in enumerate(c):
        a, b = c[max(0, i-1)], c[min(m-1, i+1)]; t = Vector((b[0]-a[0], b[1]-a[1])).normalized(); nx, nz = -t[1], t[0]
        for x, e in k.superelipse(p[2]/2, p[3]/2, n, lados): vs.append((x, p[0]+nx*e, p[1]+nz*e))
    for i in range(m-1):
        for j in range(lados): q = (j+1) % lados; fs.append((i*lados+j, i*lados+q, (i+1)*lados+q, (i+1)*lados+j))
    fs += [tuple(range(lados)), tuple(range((m-1)*lados, m*lados))]
    return malha(vs, fs, mat, pai, angulo=60)
def arco(r, larg, a0, a1, z, mat, pai, pos=(0, 0)):
    """Faixa plana de pontas redondas; ângulos em graus no sentido do relógio, 0 = 12 h."""
    n = max(8, int(abs(a1-a0)/3)); A, B = math.radians(90-a0), math.radians(90-a1); h = larg/2; fora, dentro = [], []
    for i in range(n+1): a = A+(B-A)*i/n; fora.append(((r+h)*math.cos(a), (r+h)*math.sin(a))); dentro.append(((r-h)*math.cos(a), (r-h)*math.sin(a)))
    if abs(a1-a0) > 359.9:
        vs = [(x+pos[0], y+pos[1], z) for x, y in fora[:-1]+dentro[:-1]]; return malha(vs, [(i, (i+1) % n, n+(i+1) % n, n+i) for i in range(n)], mat, pai, False)
    def ponta(ang, s):
        cx, cy = r*math.cos(ang), r*math.sin(ang); return [(cx+h*math.cos(ang+s*PI*j/10), cy+h*math.sin(ang+s*PI*j/10)) for j in range(1, 10)]
    c = fora + ponta(B, -1) + dentro[::-1] + [(r*math.cos(A)+h*math.cos(A+PI-PI*j/10), r*math.sin(A)+h*math.sin(A+PI-PI*j/10)) for j in range(1, 10)]
    vs = [(x+pos[0], y+pos[1], z) for x, y in c]; N = len(fora); cap = 9; tot = len(vs)
    fs = [(i, i+1, N+cap+N-2-i, N+cap+N-1-i) for i in range(N-1)] + [tuple(range(N-1, N+cap+1)), tuple([tot-cap-1]+list(range(tot-cap, tot))+[0])]
    return malha(vs, fs, mat, pai, False)
def disco(r, z, mat, pai, pos=(0, 0), n=96): return plano([(pos[0]+r*math.cos(2*PI*i/n), pos[1]+r*math.sin(2*PI*i/n)) for i in range(n)], z, mat, pai)
def plano(cont, z, mat, pai):
    o = malha([(x, y, z) for x, y in cont], [tuple(range(len(cont)))], mat, pai, False)
    if o.data.polygons[0].normal.z < 0: o.data.flip_normals()  # virado para fora, senão o Fresnel do vidro reflete tudo
    return o
FONTE = os.path.join(bpy.utils.resource_path('LOCAL'), 'datafiles', 'fonts', 'Inter.woff2')
def texto(s, tam, x, y, z, mat, pai, peso=0.0, alinhar='CENTER', esp=1.0):
    cu = bpy.data.curves.new('texto', 'FONT'); cu.body = s; cu.size = tam; cu.align_x = alinhar; cu.align_y = 'CENTER'; cu.offset = peso; cu.space_character = esp; cu.fill_mode = 'FRONT'
    if os.path.exists(FONTE): cu.font = bpy.data.fonts.load(FONTE, check_existing=True)
    o = bpy.data.objects.new('texto', cu); bpy.context.collection.objects.link(o); cu.materials.append(mat); o.parent = pai; o.location = (x, y, z); return o
def coracao(tam, x, y, z, mat, pai):
    c = []
    for i in range(48): a = 2*PI*i/48; c.append((x+tam*math.sin(a)**3, y+tam*(13*math.cos(a)-5*math.cos(2*a)-2*math.cos(3*a)-math.cos(4*a))/16))
    return plano(c, z, mat, pai)
def luz(k, cor, forca=1.6): return k.material('tela', (0, 0, 0), rug=1, emissao=cor, forca=forca)
def fosco(m, nivel=.22):
    """Menos brilho branco: a cor do silicone fica cheia."""
    next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED').inputs['Specular IOR Level'].default_value = nivel; return m
def pelicula(forca=.5, rug=.03):
    """Vidro barato: transparente com reflexo de Fresnel, para a tela aparecer por baixo."""
    m = bpy.data.materials.new('vidro'); m.use_nodes = True; nt = m.node_tree; nt.nodes.clear()
    s = nt.nodes.new('ShaderNodeOutputMaterial'); mx = nt.nodes.new('ShaderNodeMixShader'); tr = nt.nodes.new('ShaderNodeBsdfTransparent'); gl = nt.nodes.new('ShaderNodeBsdfGlossy'); fr = nt.nodes.new('ShaderNodeFresnel'); mu = nt.nodes.new('ShaderNodeMath')
    gl.inputs['Roughness'].default_value = rug; fr.inputs[0].default_value = 1.45; mu.operation = 'MULTIPLY'; mu.inputs[1].default_value = forca
    nt.links.new(fr.outputs[0], mu.inputs[0]); nt.links.new(mu.outputs[0], mx.inputs[0]); nt.links.new(tr.outputs[0], mx.inputs[1]); nt.links.new(gl.outputs[0], mx.inputs[2]); nt.links.new(mx.outputs[0], s.inputs[0]); return m
def enquadrar(g, angulo, inclina, alvo, n=72):
    """Mede a silhueta em toda a volta: devolve a escala que cabe no quadro e o desvio suave que mantém a peça centrada."""
    import numpy as np
    bpy.context.view_layer.update(); dg = bpy.context.evaluated_depsgraph_get(); inv = g.matrix_world.inverted(); V = []
    for o in g.children_recursive:
        if o.type != 'MESH' or o.hide_render: continue
        e = o.evaluated_get(dg); m = inv @ e.matrix_world; V += [tuple(m @ v.co) for v in e.data.vertices]
    V = np.array(V); cam = Vector((0, -6.1, 1.35)); fr = -cam.normalized(); ci = fr.cross(Vector((0, 0, 1))).cross(fr).normalized(); foco = 98/18
    def medir(esc, des):
        r = []
        for i in range(n):
            M = np.array(Euler((inclina(i/n), 0, angulo(i/n))).to_matrix()); P = esc*(V @ M.T) + np.array([des[i][0], 0, des[i][1]]) - np.array(cam)
            d = P @ np.array(fr); u = foco*P[:, 0]/d; w = foco*(P @ np.array(ci))/d; r.append((u.min(), u.max(), w.min(), w.max()))
        return np.array(r)
    des = np.zeros((n, 2)); esc = 1.0; nucleo = np.exp(-.5*(np.arange(-9, 10)/3.5)**2); nucleo /= nucleo.sum()
    for _ in range(3):
        m = medir(esc, des); passo = -np.stack([(m[:, 0]+m[:, 1])/2, (m[:, 2]+m[:, 3])/2], 1)*6.25/foco
        passo = sum(np.roll(passo, q-9, 0)*nucleo[q] for q in range(19)); des = des+passo; f = alvo/np.abs(medir(esc, des)).max(); esc *= f; des = des*f
    return esc, des
def girador(g, base=-26, inclina=-.13, alvo=.88):
    """Volta completa que quase para na frente e passa depressa pelas costas; t=0 é a pose 3/4."""
    ang = lambda t: 2*PI*t - 1.2*math.sin(2*PI*t) + .15*math.sin(4*PI*t) + math.radians(base); inc = lambda t: inclina + .03*math.sin(2*PI*t)
    esc, des = enquadrar(g, ang, inc, alvo); g.scale = (esc,)*3; n = len(des)
    def animar(t):
        i = (t % 1)*n; a = int(i) % n; q = i-int(i); x, z = des[a]*(1-q) + des[(a+1) % n]*q
        g.rotation_euler = (inc(t), 0, ang(t)); g.location = (x, 0, z + .012*math.sin(2*PI*t))
    return animar
def luz_extra(pos, tam, forca, cor=(1, 1, 1), tam2=None):
    l = bpy.data.lights.new('extra', 'AREA'); l.energy = forca; l.size = tam; l.color = cor
    if tam2: l.shape = 'RECTANGLE'; l.size_y = tam2
    o = bpy.data.objects.new('extra', l); bpy.context.collection.objects.link(o); o.location = pos; o.rotation_euler = (-Vector(pos)).to_track_quat('-Z', 'Y').to_euler()
def luzes_de_borda():
    luz_extra((1.2, -2.6, -3.2), 3, 60, (.9, .96, 1), 1); luz_extra((4, -.2, 0), 1.6, 130, (.92, .97, 1), 4); luz_extra((-4, -.6, 0), 1.2, 90, (1, 1, 1), 4)
def corpo_de_frente(k):
    g = k.vazio('gira'); c = k.vazio('corpo', g); c.rotation_euler = (PI/2, 0, 0); return g, c

# ---------- relógio ----------
def montar(k):
    g, c = corpo_de_frente(k)
    luzes_de_borda(); alu = k.material('aluminio', (.135, .20, .155), 1, .34); alu2 = k.material('chanfro', (.30, .40, .335), 1, .2)
    sil = fosco(k.material('silicone', (.024, .046, .034), rug=.5), .3); preto = k.material('preto', (.004, .004, .005), rug=.12); furo = k.material('furo', (.004, .005, .004), rug=.8); aco = k.material('aco', (.45, .5, .47), 1, .25)
    # caixa
    R = .63
    v = k.torneado([(0,.235),(.40,.235),(.50,.245),(.575,.275),(.612,.315),(.626,.355),(R,.40),(R,.445),(.626,.462)], alu, c, passos=160); vincar(v)
    v = k.torneado([(.40,.30),(.626,.462),(.618,.478),(.604,.490),(.594,.492),(.588,.486),(.588,.40)], alu2, c, passos=160); vincar(v, 50)
    # vidro e tela
    disco(.589, .4845, preto, c); disco(.586, .4905, pelicula(), c)
    seg = mostrador(k, c, .4860)
    # sensor nas costas
    k.torneado([(0,.185),(.15,.188),(.27,.200),(.33,.222),(.345,.24)], k.material('sensor', (.01,.012,.012), rug=.08, verniz=1), c)
    for x, y, cor in ((.07, 0, (.05, 1, .2)), (-.07, 0, (.05, 1, .2)), (0, .07, (1, .05, .03)), (0, -.07, (1, .05, .03))): o = disco(.022, .1835, luz(k, cor, 1.5), c, (x, y), 24)
    # botões
    for s in (1, -1):
        a = math.radians(27*s); o = k.caixa((.075, .205, .088), ((R+.005)*math.cos(a), (R+.005)*math.sin(a), .385), (0, 0, a), alu2, c, b=.034, seg=6)
    for a in (-4, 4): k.cilindro(.008, .01, ((R-.003)*math.cos(math.radians(a)), (R-.003)*math.sin(math.radians(a)), .385), (0, PI/2, 0), furo, c, v=16)
    pulseira(k, c, sil, furo, aco)
    gira = girador(g)
    def animar(t): gira(t); seg.rotation_euler = (0, 0, -2*PI*t)
    return animar
def furar(k, c, f, i, furo, larg=.026, x=0):
    """Furo oval que segue a normal da pulseira na amostra i da curva f."""
    t = Vector((0, f[i+1][0]-f[i-1][0], f[i+1][1]-f[i-1][1])).normalized(); n = Vector((0, -t.z, t.y)); m = Matrix((Vector((1, 0, 0)), t, n)).transposed()
    k.cilindro(larg, f[i][3]+.004, (x, f[i][0], f[i][1]), m.to_euler(), furo, c, v=32)
def pulseira(k, c, sil, furo, aco):
    cima = [(.47,.365,.70,.10),(.60,.362,.68,.105),(.70,.315,.60,.095),(.785,.18,.53,.078),(.82,-.02,.49,.068),(.775,-.25,.46,.064),(.62,-.44,.44,.062),(.36,-.545,.43,.06),(.05,-.575,.42,.06),(-.22,-.555,.42,.06)]
    baixo = [(-y, z, w, e) for y, z, w, e in cima[:7]] + [(-.36,-.50,.43,.055),(-.05,-.51,.42,.05),(.2,-.495,.40,.05)]
    fita(k, cima, sil, c); fita(k, baixo, sil, c)
    # furos de ajuste na ponta de baixo e pino de metal que prende a de cima
    f = curva(baixo, 24)
    for q in range(5): furar(k, c, f, 92+q*11, furo)
    k.cilindro(.05, .03, (0, -.1, -.598), mat=aco, pai=c, v=48, b=.008)

def mostrador(k, c, z):
    branco = luz(k, (1, 1, 1), 1.5); cinza = luz(k, (.45, .5, .5), .6); verde = luz(k, (.10, 1, .12), .8); azul = luz(k, (.0, .36, 1), .95); laranja = luz(k, (1, .17, .0), .95); verm = luz(k, (1, .02, .06), .9)
    for m, r, f, cor in ((verde, .507, 285, (.02,.16,.03)), (azul, .452, 215, (.0,.05,.17)), (laranja, .397, 250, (.17,.03,.0))):
        arco(r, .042, 0, 360, z, luz(k, cor, .35), c); arco(r, .042, 0, f, z+.0008, m, c)
    for i in range(60):
        a = 6*i; g5 = i % 5 == 0; arco(.560, .014 if g5 else .009, a-(.9 if g5 else .25), a+(.9 if g5 else .25), z, branco if g5 else cinza, c)
    texto('10', .355, 0, .165, z+.001, branco, c, .008, esp=.95); texto('09', .355, 0, -.095, z+.001, verde, c, .008, esp=.95)
    coracao(.033, -.055, -.288, z+.001, verm, c); texto('72', .085, .042, -.288, z+.001, branco, c, .002)
    # segundos: ponto que dá uma volta por ciclo
    s = k.vazio('segundos', c); disco(.017, z+.0016, luz(k, (1, .2, .0), 1.6), s, (0, .558), 32); return s
