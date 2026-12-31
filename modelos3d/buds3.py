"""Fones prateados com haste angular facetada e filete de luz; estojo em pé com tampa transparente fumê."""
import math, bpy, bmesh
from mathutils import Matrix, Vector, Euler

def montar(k):
    PI = math.pi
    casca = k.material('casca', (.68, .685, .70), .5, .34, verniz=.2); casca_in = k.material('interno', (.17, .175, .20), .3, .38)
    prata = k.material('prata', (.70, .71, .74), 1, .24); corpo = k.material('corpo', (.55, .565, .60), .55, .26, verniz=.5)
    sil = k.material('silicone', (.52, .53, .56), rug=.55); preto = k.material('preto', (.012, .012, .016), rug=.18, verniz=.6)
    ouro = k.material('ouro', (.95, .68, .35), 1, .22); grade = k.material('grade', (.12, .12, .14), .8, .4)
    luz = k.material('filete', (.9, .95, 1), emissao=(.62, .82, 1), forca=5); led = k.material('led', (.1, .8, .3), emissao=(.15, 1, .35), forca=3)
    dobra = k.material('dobradica', (.35, .36, .39), .8, .3)
    # fumê: alfa parcial que cresce nas bordas (não depende do fundo e continua legível sobre transparente)
    fume = k.material('fume', (.30, .31, .35), 0, .16, verniz=.6); nt = fume.node_tree; L = nt.links
    pb = next(n for n in nt.nodes if n.type == 'BSDF_PRINCIPLED'); sai = next(n for n in nt.nodes if n.type == 'OUTPUT_MATERIAL')
    tr = nt.nodes.new('ShaderNodeBsdfTransparent'); tr.inputs[0].default_value = (.86, .87, .90, 1)
    lw = nt.nodes.new('ShaderNodeLayerWeight'); lw.inputs['Blend'].default_value = .35
    mr = nt.nodes.new('ShaderNodeMapRange'); mr.inputs['To Min'].default_value = .10; mr.inputs['To Max'].default_value = .85
    mx = nt.nodes.new('ShaderNodeMixShader'); L.new(lw.outputs['Facing'], mr.inputs['Value']); L.new(mr.outputs[0], mx.inputs[0])
    L.new(tr.outputs[0], mx.inputs[1]); L.new(pb.outputs[0], mx.inputs[2]); L.new(mx.outputs[0], sai.inputs[0])

    def aplicar(o, ang=35):
        bpy.context.view_layer.update(); dg = bpy.context.evaluated_depsgraph_get()
        me = bpy.data.meshes.new_from_object(o.evaluated_get(dg)); o.modifiers.clear(); o.data = me
        for p in me.polygons: p.use_smooth = True
        me.set_sharp_from_angle(angle=math.radians(ang)); return o
    def pele(aneis, mat, pai):
        """Liga anéis de pontos 3D (mesma contagem) e fecha as pontas, normais para fora."""
        n = len(aneis[0]); vs = [p for a in aneis for p in a]; fs = []
        for s in range(len(aneis)-1):
            for i in range(n): j = (i+1) % n; fs.append((s*n+i, s*n+j, (s+1)*n+j, (s+1)*n+i))
        fs += [tuple(range(n)), tuple(range((len(aneis)-1)*n, len(aneis)*n))]
        me = bpy.data.meshes.new('pele'); me.from_pydata(vs, [], fs); bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
        o = bpy.data.objects.new('pele', me); bpy.context.collection.objects.link(o); return k._fim(o, mat, True, pai)
    def retang(a, b, r, por=14, reto=10):
        """Retângulo de cantos redondos com contagem fixa de pontos."""
        r = max(.004, min(r, a-.001, b-.001)); pts = []
        cs = [(a-r, b-r, 0), (-(a-r), b-r, 1), (-(a-r), -(b-r), 2), (a-r, -(b-r), 3)]
        for i, (cx, cy, q) in enumerate(cs):
            for j in range(por+1): an = PI/2*(q + j/por); pts.append((cx + r*math.cos(an), cy + r*math.sin(an)))
            nx, ny, q2 = cs[(i+1) % 4]; f = pts[-1]; an = PI/2*q2; g = (nx + r*math.cos(an), ny + r*math.sin(an))
            for j in range(1, reto): u = j/reto; pts.append((f[0]+(g[0]-f[0])*u, f[1]+(g[1]-f[1])*u))
        return pts

    cy = bpy.context.scene.cycles; cy.diffuse_bounces = 2; cy.glossy_bounces = 3; cy.caustics_reflective = False; cy.transparent_max_bounces = 8  # mais rápido, mesma aparência
    raiz = k.vazio('raiz'); giro = k.vazio('giro', raiz)
    # ---- estojo em pé: 1,50 x 0,66 x 1,16; divisão em z=0
    A, B, RC, HB, HT = .75, .33, .30, .74, .42
    def ponta(z1, rz, e=0., passos=14):
        """Anéis de z=0 até o topo z1, com canto maior na frente (x) que no perfil (y)."""
        s = 1 if z1 > 0 else -1; an = []; rx, ry = .34-e, .27-e
        for i in range(passos+1):
            a = PI/2*i/passos; c = 1-math.cos(a); an.append((A-e-rx*c, B-e-ry*c, RC-e-ry*c*.95, z1 - s*.012 - s*rz*(1-math.sin(a))))
        a0, b0, r0, _ = an[-1]
        for f in (.8, .5, .15): an.append((a0-b0*(1-f), b0*f, r0*f, z1 - s*.012*f*f))
        return an
    def anel(l): return [(retang(a, b, r), z) for a, b, r, z in l]
    E = .045; ins = lambda d, z: (A-d, B-d, RC-d, z)
    base = k.camadas(anel(list(reversed(ponta(-HB, .32))) + [ins(0, -.03), ins(0, -.014), ins(.004, -.006), ins(.012, -.003), ins(E, -.003), ins(E+.007, -.010), ins(E+.010, -.045), ins(E+.022, -.055)]), casca, giro)
    base.data.materials.append(casca_in)
    PX = .390; NIV = .085
    for s in (-1, 1):   # berço da cabeça + poço da haste
        k.booleano(base, k.esfera(1, (s*(PX-.075), .015, .02), (.285, .225, .21)))
        c = k.caixa((.26, .28, 1.16), (s*(PX+.055), -.045, 0), b=0); k.bisel(c, .07, 4); k.booleano(base, c)
    aplicar(base)
    ri = retang(A-E-.002, B-E-.002, RC-E)
    for p in base.data.polygons:
        c = p.center
        if -.70 < c.z < -.0035 and abs(c.y) < B-E+.001 and abs(c.x) < A-E+.001:
            dx, dy = abs(c.x)-(A-RC), abs(c.y)-(B-RC)
            if (math.hypot(max(dx, 0), max(dy, 0))) < RC-E+.001 and (c.z > -.40 or p.normal.z > .3 or abs(p.normal.z) < .1): p.material_index = 1
    k.cilindro(.014, .012, (0, -B+.003, -.20), (PI/2, 0, 0), led, giro, v=32)
    tampa = k.vazio('tampa', giro); tampa.location = (0, B, 0); e = .035
    T = k.camadas(anel(list(reversed(ponta(HT-e, .27, e))) + [ins(e, .02), ins(e, .006), ins(e-.006, .003), ins(.010, .003), ins(.003, .006), ins(0, .014), ins(0, .03)] + ponta(HT, .30)), fume, tampa, pos=(0, -B, 0)); aplicar(T, 60); T.visible_shadow = T.visible_diffuse = False  # tampa não escurece o interior e o render fica leve
    k.cilindro(.030, .46, (0, B-.014, 0), (0, PI/2, 0), dobra, giro, b=.008); k.caixa((.40, .02, .07), (0, -.012, .035), mat=dobra, pai=tampa, b=.008, seg=3)

    # ---- fone: haste em lâmina (aresta para -Y) e cabeça saindo para o lado de dentro (-s*X)
    ESC = [(.215, .55), (.205, .80), (.12, 1.0), (-.10, .98), (-.30, .90), (-.50, .80), (-.575, .74), (-.590, .60)]
    def esc(z):
        for (z0, e0), (z1, e1) in zip(ESC, ESC[1:]):
            if z <= z0 and z >= z1: return e0 + (e1-e0)*(z0-z)/(z0-z1)
        return ESC[-1][1]
    AR = -.105   # posição da aresta na seção
    def fone(s):
        g = k.vazio('fone', giro); X0 = s*.055
        sec = [(-.020, AR), (.020, AR), (.098, .012), (.090, .045), (.045, .080), (-.045, .080), (-.090, .045), (-.098, .012)]
        lam = pele([[Vector((X0 + x*q, y*q - .02, z + y*.35*(1 if z > .15 else -.5 if z < -.5 else 0))) for x, y in sec] for z, q in ESC], prata, g)
        k.bisel(lam, .010, 3, 18); aplicar(lam, 30)
        # filete luminoso embutido na aresta
        def fita(l, sai_, z0, z1, mat):
            an = []
            for i in range(13):
                z = z0 + (z1-z0)*i/12; y = AR*esc(z) - .02; h = l*(1 if 0 < i < 12 else .6)
                an.append([Vector((X0-h, y-sai_, z)), Vector((X0+h, y-sai_, z)), Vector((X0+h, y+.03, z)), Vector((X0-h, y+.03, z))])
            return pele(an, mat, g)
        fita(.0195, .002, .125, -.515, preto); fita(.0135, .006, .108, -.498, luz)
        # cabeça: anéis ao longo do eixo do ouvido
        cab = []
        for d, r1, r2, dz, inc in [(-.075, .02, .02, .03, 0), (-.073, .07, .07, .03, 0), (-.062, .115, .125, .03, 0), (-.035, .155, .165, .03, 0), (.005, .176, .186, .03, 0), (.05, .178, .186, .032, .05), (.095, .164, .170, .036, .12), (.135, .140, .144, .042, .2), (.170, .115, .118, .049, .28), (.205, .096, .097, .057, .33), (.25, .086, .086, .068, .35), (.262, .080, .080, .071, .35)]:
            m = Matrix.Translation((-s*d, .035, dz)) @ Euler((0, s*inc, 0)).to_matrix().to_4x4()
            cab.append([m @ Vector((0, r1*x, r2*y)) for x, y in k.superelipse(1, 1, 2.15, 72)])
        o = pele(cab, corpo, g); aplicar(o, 50)
        ex = k.vazio('eixo', g); ex.location = (-s*.243, .035, .066); d = Vector((-s*math.cos(.35), 0, math.sin(.35))); ex.rotation_euler = d.to_track_quat('Z', 'Y').to_euler()
        perfil = [(.090, -.026), (.122, -.034), (.138, -.033), (.148, -.024), (.151, -.008), (.148, .018), (.139, .046), (.123, .074), (.102, .096), (.080, .108), (.067, .110), (.059, .105), (.056, .095), (.056, .015), (.080, .0), (.090, -.026)]
        k.subdiv(k.torneado(perfil, sil, ex), 1); k.cilindro(.057, .01, (0, 0, .070), mat=grade, pai=ex, v=48)
        # janela do sensor, microfone no topo e contatos na ponta da haste
        k.esfera(1, (-s*.075, .203, .035), (.046, .016, .030), preto, g); k.caixa((.05, .012, .016), (X0, .048, .150), mat=preto, pai=g, b=.005, seg=3)
        for z in (-.50, -.45): k.esfera(.011, (X0, .080*esc(z)-.02, z), (1, .5, 1), ouro, g)
        return g
    fones = [fone(-1), fone(1)]

    # o denoiser do Cycles só limpa a cor; a granulação do alfa da tampa é limpa aqui, no compositor
    cena = bpy.context.scene; gr = bpy.data.node_groups.new('limpa_alfa', 'CompositorNodeTree'); gr.interface.new_socket('Image', in_out='OUTPUT', socket_type='NodeSocketColor')
    rl = gr.nodes.new('CompositorNodeRLayers'); dn = gr.nodes.new('CompositorNodeDenoise'); sa = gr.nodes.new('CompositorNodeSetAlpha'); go = gr.nodes.new('NodeGroupOutput')
    rl.scene = cena; sa.inputs['Type'].default_value = 'Replace Alpha'; G = gr.links
    G.new(rl.outputs['Alpha'], dn.inputs['Image']); G.new(rl.outputs['Image'], sa.inputs['Image']); G.new(dn.outputs[0], sa.inputs['Alpha']); G.new(sa.outputs[0], go.inputs[0]); cena.compositing_node_group = gr; cena.render.compositor_device = 'CPU'

    def animar(t):
        o = 2*PI*t; ab = 1 - k.janela(t, .30, .43, .53, .66); so = 1 - k.janela(t, .08, .33, .62, .90); gira = k.suave((so-.60)/.40)
        tampa.rotation_euler = (-math.radians(112)*ab, 0, 0)
        desv = .46*math.sin(o); giro.rotation_euler = (0, 0, -.34 + desv); raiz.rotation_euler = (.13, 0, 0)
        e = 1.0 + .20*(1-ab); raiz.scale = (e, e, e); raiz.location = (-.3*desv*desv*ab, 0, -.23 + .42*(1-ab) + .12*ab*(1-so))
        for s, f in zip((-1, 1), fones):
            v = 2*PI*k.suave((t-.76)/.24) if t > .5 else 0.
            f.location = (s*(PX + .01*gira), -.02 - .10*gira, NIV + so*(.74 + .02*math.sin(o + s*.8)) - .03*s*gira)
            f.scale = [1 + .08*gira]*3
            f.rotation_euler = (0, s*.13*gira, (.42 if s < 0 else .80)*gira + s*v + .10*math.sin(o)*gira)
    return animar
