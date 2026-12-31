"""Fones sem fio genéricos: estojo preto oval fosco com friso de metal e fones de haste curta com lâmina metálica."""
import math
import airpods as ap
from airpods_pro import ponteira

def fone(k, g, M):
    o = k.vazio('fone', g); une, cone = ap.une, ap.cone
    f = une(ap.elipsoide((4.0, .6, 0), (6.8, 7.9, 7.6)), cone((5, .4, 0), (10.2, .2, 1.5), 5.6, 3.7), 3.5)
    f = une(f, cone((-.6, -2.2, 0), (-.6, -2.2, -22), 3.5, 3.1, (.95, 1.3, 1)), 3.6); f = ap.corta(f, ap.plano((0, 0, -16.2), (0, 0, -1)), 1.6)
    ap.malha(k, f, (-7, -12, -18), (17, 11, 11), .5, M['co'], o)
    k.toro(4.15, .5, (10.9, .18, 1.72), (0, math.pi/2-.24, 0), M['me'], o); ponteira(k, o, M['si'], M['pr'], (11.5, .15, 1.9), .28)
    # lâmina de metal na face da haste, com microfone e contato
    ap.decalque(k, f, (-.6, -5, -6.4), (-.15, -1, .06), 1.75, 7.9, M['me'], o, alto=.12, nexp=3.2, aneis=12)
    ap.decalque(k, lambda p: f(p)-.12, (-.6, -5, -12.1), (-.15, -1, .06), .5, .5, M['pr'], o, alto=.03, aneis=3)
    ap.decalque(k, f, (4.6, -7, 4.2), (.15, -1, .5), 1.7, .75, M['pr'], o, nexp=2.4)
    return o

def vaza(o):
    """Tira as tampas de um anel feito com camadas."""
    import bmesh
    bm = bmesh.new(); bm.from_mesh(o.data); bmesh.ops.delete(bm, geom=[f for f in bm.faces if len(f.verts) > 4], context='FACES_ONLY'); bm.to_mesh(o.data); bm.free()

def contorno(m, base, borda, mistura=.35):
    """Clareia as bordas de raspão, para o preto se separar do fundo escuro."""
    nt = m.node_tree; b = next(n for n in nt.nodes if n.type == 'BSDF_PRINCIPLED'); lw = nt.nodes.new('ShaderNodeLayerWeight'); lw.inputs['Blend'].default_value = mistura
    ra = nt.nodes.new('ShaderNodeValToRGB'); ra.color_ramp.elements[0].color = (*base, 1); ra.color_ramp.elements[0].position = .5; ra.color_ramp.elements[1].color = (*borda, 1)
    nt.links.new(lw.outputs['Facing'], ra.inputs[0]); nt.links.new(ra.outputs[0], b.inputs['Base Color'])
    nt.links.new(ra.outputs[0], b.inputs['Emission Color']); b.inputs['Emission Strength'].default_value = .12; return m

def montar(k):
    g = k.vazio(); a, b, H, zs, bojo = 31, 14.6, 36, 23, .06
    pt = k.material('fosco', (.068, .069, .074), rug=.38, verniz=.2); M = dict(co=k.material('corpo', (.04, .041, .045), rug=.2, verniz=.6), si=k.material('silicone', (.13, .132, .14), rug=.45),
        me=k.material('metal', (.95, .8, .64), 1, .36), pr=k.material('furo', (.01, .01, .012), rug=.6)); de = k.material('dentro', (.13, .132, .142), rug=.45); led = k.material('led', (.8, .85, .9), emissao=(.8, .92, 1), forca=2.2)
    contorno(pt, (.054, .055, .059), (.24, .25, .275)); contorno(M['co'], (.036, .037, .041), (.22, .23, .25))
    c = 21; cavs = [(s*14.5, 12.3, 9.6, s*c, 5.5, 17, -2.6) for s in (-1, 1)]
    piv = ap.estojo(k, g, pt, de, M['me'], a, b, H, zs, 12.8, 13, cavs, nc=2.0, e=2.0, parede=1.8, deck=1.2, dob=22, bojo=bojo, Rt=12)
    fr = k.camadas([(ap.pilula(a+i, b+i, 2.0), z) for i, z in ((-.5, zs-2.6), (.0, zs-2.6), (.12, zs-2.48), (.12, zs-1.72), (.0, zs-1.6), (-.5, zs-1.6))], M['me'], g); vaza(fr); ap.abaula(fr, a, H, 0, bojo); ap.acaba(fr)
    for i in range(4):
        x, z = (i-1.5)*2.6, 12.5; h = 2*z/H-1; y = -b*(1+bojo*(1-(x/a)**2)*(1-h*h)); k.cilindro(.48, .3, (x, y+.06, z), (math.pi/2, 0, 0), led, g, 24)
    f1 = fone(k, g, M); f2 = ap.espelha(f1)
    return ap.animacao(k, g, piv, [(f1, -1), (f2, 1)], (-c, -.6, zs-1.6, 0, 0, 0), (-19.5, -5, 53, -36, 8, 6), (31.5, 18), 1.0, .0282, yaw0=.12)
