"""Pulseira fitness de tela em pílula."""
import math, bpy
from watch7 import *
from watch7 import PI
def montar(k):
    g, c = corpo_de_frente(k); luzes_de_borda()
    corpo = k.material('corpo', (.10, .12, .16), 1, .28); aro = k.material('aro', (.55, .62, .74), 1, .18); preto = k.material('preto', (.004, .004, .005), rug=.1)
    sil = fosco(k.material('silicone', (.035, .07, .17), rug=.52)); furo = k.material('furo', (.008, .014, .03), rug=.8)
    P = lambda a, b: pilula(a, b, 160)
    v = k.camadas([(P(.17, .45), .27), (P(.225, .505), .285), (P(.25, .53), .32), (P(.258, .538), .36), (P(.258, .538), .40), (P(.250, .530), .425)], corpo, c); vincar(v, 40)
    v = k.camadas([(P(.250, .530), .40), (P(.254, .534), .428), (P(.246, .526), .442), (P(.236, .516), .447), (P(.230, .510), .443)], aro, c); vincar(v, 40)
    plano(P(.233, .513), .4475, preto, c); plano(P(.232, .512), .4535, pelicula(), c)
    pt = tela(k, c, .4490)
    k.camadas([(P(.09, .16), .262), (P(.115, .185), .27), (P(.12, .19), .29)], k.material('sensor', (.01,.012,.012), rug=.08, verniz=1), c)
    for y in (.06, -.06): disco(.025, .2605, luz(k, (.05, 1, .2), 1.5), c, (0, y), 24)
    # pulseira que abraça o corpo
    cima = [(.38,.35,.38,.10),(.53,.342,.43,.10),(.65,.255,.45,.09),(.715,.11,.42,.072),(.735,-.06,.40,.062),(.69,-.25,.385,.058),(.55,-.42,.375,.056),(.32,-.515,.37,.055),(.05,-.54,.365,.055),(-.2,-.52,.36,.055)]
    baixo = [(-y, z, w, e) for y, z, w, e in cima[:7]] + [(-.32,-.468,.365,.05),(-.05,-.48,.36,.046),(.2,-.465,.35,.046)]
    fita(k, cima, sil, c); fita(k, baixo, sil, c); f = curva(baixo, 24)
    for q in range(6): furar(k, c, f, 98+q*9, furo, .022)
    k.cilindro(.045, .028, (0, -.08, -.563), mat=aro, pai=c, v=48, b=.008)
    gira = girador(g)
    def animar(t): gira(t); pt.scale = (1+.12*math.sin(4*PI*t)**2,)*3
    return animar
def pilula(a, b, n):
    """Retângulo de lados retos e pontas bem redondas (raio quase igual à meia largura)."""
    r = a*.96; q = n//4; c = []
    for i, (cx, cy) in enumerate(((a-r, b-r), (-a+r, b-r), (-a+r, -b+r), (a-r, -b+r))):
        for j in range(q): t = PI/2*(i + j/(q-1)); c.append((cx+r*math.cos(t), cy+r*math.sin(t)))
    return c
def tela(k, c, z):
    br = luz(k, (1, 1, 1), 1.5); la = luz(k, (1, .17, 0), 1.0); az = luz(k, (0, .42, 1), 1.0); vd = luz(k, (.1, 1, .12), .8); ve = luz(k, (1, .02, .06), .9)
    texto('10', .27, 0, .215, z, br, c, .005, esp=.95); texto('09', .27, 0, .010, z, az, c, .005, esp=.95)
    texto('TER 29', .066, 0, .375, z, la, c, .001)
    arco(.115, .030, 0, 360, z, luz(k, (.02,.16,.03), .35), c, (0, -.265)); arco(.115, .030, 0, 270, z+.0006, vd, c, (0, -.265))
    p = k.vazio('pulso', c); p.location = (0, -.268, z); coracao(.046, 0, 0, 0, ve, p); return p
