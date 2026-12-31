"""Fones em feijão, bronze brilhante, em estojo quadrado arredondado da mesma cor. Reaproveita as malhas de buds_fe.py."""
import math
from mathutils import Vector
import buds_fe as B
PI = math.pi

def adesivo(k, corpo, centro, a, b, lado_z, mat, pai, giro=0, n=2.4, alto=.0016, seg=48):
    """Peça oval fina que acompanha a curva do corpo (grade, sensor, microfone), projetada ao longo de Z."""
    an = []; cg, sg = math.cos(giro), math.sin(giro)
    for e, h in ((1.0, -.006), (1.0, alto), (.8, alto), (.55, alto), (.3, alto), (.02, alto)):
        A = []
        for x, y in B.plano(n, seg):
            u, v = x*a*e, y*b*e; p = Vector((centro[0]+cg*u-sg*v, centro[1]+sg*u+cg*v, lado_z))
            ok, q, nn, _ = corpo.ray_cast(p, Vector((0, 0, -lado_z)).normalized()); A.append(q+nn*h if ok else Vector((p.x, p.y, 0)))
        an.append(A)
    return B.aneis(k, an, mat, pai, 'adesivo')

def feijao(k, lado, M):
    """Corpo: dois lóbulos com cintura de um lado. Face externa em +Z, comprido em Y."""
    g = k.vazio('feijao'); L = .345; an = []; m = 72; sec = B.plano(2.25, 80)
    for j in range(m+1):
        v = -math.cos(PI*j/m)*.99999; f = (1-abs(v)**2.45)**(1/2.45); cint = math.exp(-(v/.40)**2)
        fora = .055+(.150+.012*v)*f; den = .055-(.262+.018*v)*f+.092*cint; esp = .182*f*(1-.10*cint)*(1+.05*v)
        cx, w = (fora+den)/2, (fora-den)/2; an.append([Vector((lado*(cx+w*x), L*v, esp*y+.012*cint)) for x, y in sec])
    c = B.aneis(k, an, M['bronze'], g, 'feijao')
    # face externa: microfones em fenda
    adesivo(k, c, (lado*.035, .262), .034, .0085, .5, M['escuro'], g, lado*-.25)
    adesivo(k, c, (lado*.035, -.258), .034, .0085, .5, M['escuro'], g, lado*.25)
    # lado do ouvido: saída de som com moldura, sensor, contatos e respiro
    adesivo(k, c, (lado*-.020, -.150), .098, .108, -.5, M['silicone'], g, alto=.010)
    adesivo(k, c, (lado*-.020, -.150), .064, .072, -.5, M['ouro_fosco'], g, alto=.0125)
    adesivo(k, c, (lado*-.020, -.150), .056, .064, -.5, M['escuro'], g, alto=.0145)
    adesivo(k, c, (lado*.0, .165), .030, .042, -.5, M['vidro'], g, alto=.003)
    for x in (-.03, .03): B.contato(k, c, (lado*(.075)+x, .025, -.5), .0135, M['ouro'], g)
    return g

def montar(k):
    g = k.vazio(); cor = (.43, .205, .135)
    M = dict(bronze=k.material('bronze', cor, .72, .17, .8), escuro=k.material('escuro', (.02, .013, .011), rug=.55), silicone=k.material('silicone', (.26, .125, .085), 0, .42),
             ouro=k.material('ouro', (.95, .60, .32), 1, .25), ouro_fosco=k.material('ouro_fosco', (.85, .50, .34), 1, .3), vidro=k.material('sensor', (.03, .015, .015), 0, .08, 1))
    casca = k.material('casca', cor, .62, .20, .9); dentro = k.material('dentro', (.27, .125, .085), .4, .36, .3)
    a, h, corte = .625, .345, .055
    def fundo(x, y):
        s = abs(x); return B.junta(B.cova(s, y, .262, .0, .20, .335, .20, 0, 2.4), B.cova(s, y, .18, .19, .13, .13, .17), B.cova(s, y, .18, -.19, .13, .13, .17))
    piv = B.estojo(k, g, a, h, corte, casca, dentro, fundo, n=4.1, p=2.6)
    led = k.material('led', (.02, .5, .12), emissao=(.02, .85, .16), forca=1.1)
    B.pastilha(k, .05, .016, .006, (0, -.6235, -.045), (PI/2+.03, 0, 0), led, g)
    B.pastilha(k, .05, .014, .006, (0, -.14, corte-.0315), (0, 0, 0), led, g)
    B.pastilha(k, .20, .07, .006, (0, .6085, -.11), (-PI/2-.09, 0, 0), M['escuro'], g)
    fones = []
    for s in (-1, 1):
        f = feijao(k, s, M); b = k.vazio('feijao_g'); f.parent = b
        fones.append((b, (s*.225, 0, corte+.005), B.quat(0, 0, 0), (s*.35, -.20, .56), B.quat(1.35, 0, .12) if s < 0 else B.quat(1.70, .1, PI+.02)))
    g2 = k.vazio('palco'); g.parent = g2; g2.location = (.05, 0, -.53)
    return B.coreografia(k, g, piv, fones, z=(0, .47), esc=(1.1, 1.38), cresce=1.08)
