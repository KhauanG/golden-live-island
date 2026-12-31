"""Fones brancos de haste curta, ponteira de silicone e grade preta, com estojo deitado."""
import math
import airpods as ap

def ponteira(k, o, mat, escuro, pos, incl, r=6.1, c=6.6, oval=.86):
    """Silicone em forma de cogumelo, com a boca do som no fundo. A base fica na origem, crescendo em +z e deitada para +x."""
    p = [(2.6, 0), (r-.7, -.5), (r-.2, -.3), (r, .3), (r-.05, 1.2), (r-.5, 2.7), (r-1.4, 4.4), (r-2.4, 5.7), (r-3.0, c-.25), (r-3.4, c), (r-3.8, c-.2), (r-3.95, c-.8), (r-4.0, c-2.2), (0, c-2.2)]
    t = k.torneado(p, mat, o, pos, (0, math.pi/2-incl, 0), 64); k.subdiv(t, 1); t.scale = (1, oval, 1)
    d = k.cilindro(r-3.95, .2, pos, (0, math.pi/2-incl, 0), escuro, o, 40); d.data.transform(__import__('mathutils').Matrix.Translation((0, 0, c-2.0))); return t

def fone(k, g, M):
    o = k.vazio('fone', g); une, cone = ap.une, ap.cone
    f = une(ap.elipsoide((4.2, .8, 0), (6.6, 7.8, 7.4)), cone((5, .5, 0), (10.2, .2, 1.6), 5.6, 3.6), 3.5)
    f = une(f, cone((0, -1.6, -2), (0, -1.6, -25), 3.3, 3.1, (.95, 1.05, 1)), 4.0); f = ap.corta(f, ap.plano((0, 0, -19), (0, 0, -1)), .5)
    ap.malha(k, f, (-6, -11, -21), (17, 11, 11), .5, M['br'], o)
    k.torneado([(0, -20.4), (2.1, -20.4), (2.65, -20.25), (3.0, -19.8), (3.05, -19.2), (3.05, -18.6), (0, -18.6)], M['ci'], o, pos=(0, -1.6, 0))
    ponteira(k, o, M['si'], M['pr'], (11.6, .15, 1.95), .28)
    ap.decalque(k, f, (3.6, -7, 3.2), (.05, -1, .42), 2.9, 1.25, M['pr'], o, nexp=2.4)
    ap.decalque(k, f, (-1, .5, 3), (-1, .1, .55), 1.0, 2.4, M['pr'], o, cima=(0, 1, 0), nexp=2.4)
    ap.decalque(k, f, (0, -5, -12.5), (0, -1, 0), .75, 3.2, M['se'], o, alto=.03, nexp=2.6)
    return o

def montar(k):
    g = k.vazio(); M = ap.brancos(k); M['si'] = ap.volume(k.material('silicone', (.7, .7, .7), rug=.5), (.74, .745, .76), (.3, .315, .35)); M['se'] = k.material('sensor', (.5, .51, .53), rug=.3)
    a, b, H, zs = 30.3, 10.9, 45.2, 29.5; c = 21.5
    cavs = [(s*14.6, 11.7, 8.4, s*c, 3.9, 24, -2.4) for s in (-1, 1)]
    piv = ap.estojo(k, g, M['br'], M['de'], M['me'], a, b, H, zs, 10.0, 10.0, cavs, dob=25)
    k.cilindro(.55, .3, (0, -b*1.1+.02, 20), (math.pi/2, 0, 0), k.material('led', (.1, .5, .2), emissao=(.25, 1, .4), forca=2.5), g, 24)
    k.cilindro(3.6, .3, (0, b, 14), (math.pi/2, 0, 0), M['br'], g, 64, .1)
    f1 = fone(k, g, M); f2 = ap.espelha(f1)
    return ap.animacao(k, g, piv, [(f1, -1), (f2, 1)], (-c, -.8, zs-1.5, 0, 0, 0), (-17.5, -5, 56.5, -42, 6, 8), (32.5, 22.6), 1.0, .0278, yaw0=.12)
