"""Fones intra-auriculares tipo botão, estojo quadrado arredondado fosco lavanda."""
import math, bpy, bmesh
from mathutils import Matrix, Vector, Euler

def montar(k):
    LAV = (.40, .325, .62); PI = math.pi
    casca = k.material('casca', LAV, rug=.42); casca_in = k.material('interno', (.27, .205, .46), rug=.32)
    corpo = k.material('corpo', (.43, .35, .66), rug=.28, verniz=.3); face = k.material('face', (.45, .37, .68), rug=.27, verniz=.35)
    sil = k.material('silicone', (.50, .44, .66), rug=.55); preto = k.material('preto', (.012, .012, .016), rug=.18, verniz=.6)
    ouro = k.material('ouro', (.95, .68, .35), 1, .22); grade = k.material('grade', (.10, .09, .13), .8, .4)
    led = k.material('led', (.1, .8, .3), emissao=(.15, 1, .35), forca=3); fosco = k.material('dobradica', (.34, .28, .54), rug=.4)

    def aplicar(o, ang=35):
        """Aplica modificadores e marca como vivas só as quinas de verdade."""
        bpy.context.view_layer.update(); dg = bpy.context.evaluated_depsgraph_get()
        me = bpy.data.meshes.new_from_object(o.evaluated_get(dg)); o.modifiers.clear(); o.data = me
        for p in me.polygons: p.use_smooth = True
        me.set_sharp_from_angle(angle=math.radians(ang)); return o
    def loft(secs, mat, pai, n=3.0, passos=96):
        """Seções (centro, rx, rz, inclinação em Z, inclinação em X) ao longo de +Y; corpo orgânico contínuo."""
        vs = []; fs = []; c0 = k.superelipse(1, 1, n, passos); N = passos
        for c, rx, rz, iz, ix in secs:
            m = Matrix.Translation(c) @ Euler((ix, 0, iz)).to_matrix().to_4x4()
            vs += [m @ Vector((x*rx, 0, z*rz)) for x, z in c0]
        for s in range(len(secs)-1):
            for i in range(N): j = (i+1) % N; fs.append((s*N+i, s*N+j, (s+1)*N+j, (s+1)*N+i))
        fs += [tuple(range(N)), tuple(range((len(secs)-1)*N, len(secs)*N))]
        me = bpy.data.meshes.new('loft'); me.from_pydata(vs, [], fs); bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
        o = bpy.data.objects.new('loft', me); bpy.context.collection.objects.link(o); return k._fim(o, mat, True, pai)

    cy = bpy.context.scene.cycles; cy.diffuse_bounces = 2; cy.glossy_bounces = 3; cy.caustics_reflective = False; cy.transparent_max_bounces = 10  # mais rápido, mesma aparência
    raiz = k.vazio('raiz'); giro = k.vazio('giro', raiz)
    # ---- estojo: 1,36 x 1,36 x 0,76; divisão em z=0
    A, B, NQ, HB, HT, R = .68, .68, 3.7, .44, .32, .25
    def arco(z0, z1, r, dentro=0., passos=14):
        """Anéis do canto arredondado, de z0 (lado reto) a z1 (tampo levemente abaulado)."""
        s = 1 if z1 > z0 else -1; an = []
        for i in range(passos+1):
            a = PI/2*i/passos; d = dentro + r*(1-math.cos(a)); an.append((A-d, B-d, z1 - s*.02 - s*r*(1-math.sin(a))))
        for f in (.85, .65, .4, .15): an.append((A-dentro-r - (A-dentro-r)*(1-f), B-dentro-r - (B-dentro-r)*(1-f), z1 - s*.02*f*f))
        return an
    def anel(l): return [(k.superelipse(a, b, NQ), z) for a, b, z in l]
    q = .012; E = .05
    fora = list(reversed(arco(0, -HB, R)))
    base = k.camadas(anel(fora + [(A, B, -.03), (A, B, -q-.004), (A-.004, B-.004, -.006), (A-q, B-q, -.003), (A-E, B-E, -.003), (A-E-.008, B-E-.008, -.010), (A-E-.012, B-E-.012, -.05), (A-E-.03, B-E-.03, -.06)]), casca, giro)
    base.data.materials.append(casca_in)
    NIV = -.06; PX, PY = .305, .0
    for s in (-1, 1):
        c = k.esfera(1, (s*PX, PY, NIV-.0), (.272, .30, .30)); k.booleano(base, c)
    aplicar(base)
    for p in base.data.polygons:
        r = max(abs(p.center.x), abs(p.center.y))
        if p.center.z > -.34 and p.center.z < -.008 and r < A-E-.002 and (abs(p.center.x)**NQ + abs(p.center.y)**NQ)**(1/NQ) < A-E+.002: p.material_index = 1
    for s in (-1, 1):
        for d in (-.03, .03): k.cilindro(.012, .03, (s*PX+d, PY+.2, NIV-.215), (.6, 0, 0), ouro, giro, v=24)
    k.cilindro(.014, .012, (0, -A+.003, -.13), (PI/2, 0, 0), led, giro, v=32)
    k.caixa((.085, .012, .034), (0, B-.002, -.24), mat=preto, pai=giro, b=.005, seg=3)
    tampa = k.vazio('tampa', giro); tampa.location = (0, B, 0)
    dentro_t = list(reversed(arco(0, HT-.045, R-.03, E)))
    T = k.camadas(anel(dentro_t + [(A-E, B-E, .02), (A-E+.004, B-E+.004, .004), (A-q, B-q, .003), (A-.004, B-.004, .006), (A, B, q+.004), (A, B, .03)] + arco(0, HT, R)), casca, tampa, pos=(0, -B, 0))
    T.data.materials.append(casca_in); aplicar(T, 60)
    N = len(k.superelipse(1, 1)); lim = len(dentro_t)*N
    for p in T.data.polygons:
        if max(p.vertices) < lim + N: p.material_index = 1
    k.cilindro(.030, .52, (0, B-.012, 0), (0, PI/2, 0), fosco, giro, b=.008)

    # ---- fone: face externa para -Y, ouvido para +Y
    def fone(s):
        g = k.vazio('fone', giro)
        # face oval abaulada que afina para dentro até o bico inclinado
        secs = [((0, -.150, 0), .02, .02, 0, 0), ((0, -.149, 0), .07, .078, 0, 0), ((0, -.145, 0), .125, .138, 0, 0), ((0, -.136, 0), .175, .192, 0, 0),
                ((0, -.120, 0), .212, .232, 0, 0), ((0, -.098, 0), .238, .259, 0, 0), ((0, -.070, 0), .252, .273, 0, 0), ((0, -.040, 0), .256, .277, 0, 0)]
        corpo_s = [((0, -.034, 0), .249, .270, 0, 0), ((0, -.028, 0), .249, .270, 0, 0), ((0, -.022, 0), .254, .275, 0, 0), ((0, .005, 0), .250, .270, 0, 0), ((-s*.003, .045, .002), .242, .260, 0, 0), ((-s*.010, .085, .006), .226, .241, s*.05, 0),
                   ((-s*.022, .125, .012), .200, .212, s*.12, .04), ((-s*.038, .162, .020), .165, .172, s*.22, .08), ((-s*.058, .197, .028), .130, .133, s*.32, .12), ((-s*.078, .235, .036), .108, .108, s*.38, .15), ((-s*.10, .285, .044), .104, .104, s*.40, .16), ((-s*.105, .297, .046), .098, .098, s*.40, .16)]
        loft(secs + corpo_s[:1], face, g, 2.35); loft(corpo_s, corpo, g, 2.25)
        # ponteira de silicone (cogumelo oco) no eixo do bico
        e = k.vazio('eixo', g); e.location = (-s*.092, .268, .042); e.rotation_euler = (-PI/2+.16, 0, 0); e.rotation_mode = 'XYZ'
        d = Euler((.16, 0, s*.40)).to_matrix() @ Vector((0, 1, 0)); e.rotation_euler = d.to_track_quat('Z', 'Y').to_euler()
        perfil = [(.112, -.030), (.150, -.040), (.170, -.040), (.182, -.030), (.186, -.010), (.183, .020), (.172, .055), (.153, .090), (.127, .118), (.100, .133), (.084, .136), (.074, .130), (.070, .118), (.070, .02), (.100, .0), (.112, -.030)]
        t = k.torneado(perfil, sil, e); k.subdiv(t, 1)
        k.cilindro(.071, .01, (0, 0, .085), mat=grade, pai=e, v=48)
        # microfone na face e janela do sensor + contatos no lado de dentro
        mic = k.caixa((.082, .02, .026), (0, -.1335, .172), (-.36, 0, 0), preto, g, .0125, 6)
        k.esfera(1, (s*.135, .088, -.03), (.052, .030, .072), preto, g)
        for z in (-.155, -.105): k.esfera(.017, (-s*.035-.0, .112+(-.155-z)*-.55, z-.02), (1, 1, 1), ouro, g)
        return g
    fones = [fone(-1), fone(1)]

    def animar(t):
        o = 2*PI*t; ab = 1 - k.janela(t, .30, .43, .53, .66); so = 1 - k.janela(t, .10, .33, .62, .88)
        tampa.rotation_euler = (-math.radians(106)*ab, 0, 0)
        raiz.rotation_euler = (.30 + .06*(1-ab), 0, 0); e = .80 + .27*(1-ab); raiz.scale = (e, e, e)
        desv = .46*math.sin(o); giro.rotation_euler = (0, 0, -.36 + desv)
        raiz.location = (-.4*desv*desv*ab, 0, -.445*ab)
        for s, f in zip((-1, 1), fones):
            v = 2*PI*k.suave((t-.71)/.29) if t > .5 else 0.
            gira = k.suave((so-.42)/.58)  # sobe reto primeiro e só depois gira, sem raspar no estojo
            f.location = (s*(PX + .13*so), PY - .30*gira, NIV + .02 + so*(.76 + .025*math.sin(o + s*.8))- .06*s*gira)
            f.scale = [1 + .22*so]*3
            # guardado: face para cima; solto: um de frente e outro mostrando a ponteira
            f.rotation_euler = (-PI/2*(1-gira) + .10*gira, 0, (.30 if s < 0 else 2.35)*gira + s*v + .10*math.sin(o)*gira)
    return animar
