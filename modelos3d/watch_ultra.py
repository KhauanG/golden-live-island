"""Relógio robusto: caixa squircle de titânio, moldura circular, botão laranja."""
import math, bpy
from watch7 import *
from watch7 import PI
def montar(k):
    g, c = corpo_de_frente(k); luzes_de_borda()
    tit = k.material('titanio', (.46, .43, .39), 1, .36); claro = k.material('titanio_claro', (.66, .63, .58), 1, .2); escuro = k.material('ranhura', (.03, .03, .03), .6, .5)
    lar = k.material('laranja', (1, .16, .01), .3, .35); sil = fosco(k.material('silicone', (.68, .10, .008), rug=.55)); furo = k.material('furo', (.05, .008, .002), rug=.8); preto = k.material('preto', (.004, .004, .005), rug=.12); aco = claro
    # caixa em almofada
    A = .635; sq = lambda a, n=3.6: k.superelipse(a, a, n, 160)
    v = k.camadas([(sq(.45, 3), .19), (sq(.55, 3.2), .20), (sq(.60), .235), (sq(.628), .285), (sq(A), .33), (sq(A), .425), (sq(.628), .455), (sq(.608), .475), (sq(.585, 3.4), .485)], tit, c); vincar(v, 40)
    # moldura circular elevada com ranhura e riscos
    v = k.torneado([(.59,.44),(.59,.500),(.583,.512),(.572,.518),(.552,.518),(.540,.511),(.536,.498),(.536,.44)], claro, c, passos=160); vincar(v, 45)
    k.torneado([(.585,.470),(.600,.4855),(.590,.4900),(.585,.489)], escuro, c, passos=128)
    disco(.538, .4975, preto, c); disco(.537, .5055, pelicula(), c)
    seg = mostrador(k, c, .4995)
    k.torneado([(0,.150),(.20,.153),(.30,.165),(.35,.185),(.36,.20)], k.material('sensor', (.01,.012,.012), rug=.08, verniz=1), c)
    # botões: dois redondos e o laranja no meio; do outro lado, grade do alto-falante
    for y in (.265, -.265):
        k.cilindro(.066, .10, (A-.005, y, .375), (0, PI/2, 0), tit, c, b=.016); k.cilindro(.046, .012, (A+.046, y, .375), (0, PI/2, 0), claro, c, b=.004)
    k.caixa((.075, .20, .096), (A+.004, 0, .375), (0, 0, 0), lar, c, b=.036)
    for i in range(4): k.cilindro(.012, .02, (-A+.006, -.09+.06*i, .375), (0, PI/2, 0), escuro, c, v=24)
    # pulseira com sulcos
    cima = [(.50,.33,.66,.13),(.64,.335,.65,.135),(.745,.27,.60,.115),(.81,.14,.56,.095),(.835,-.04,.53,.08),(.785,-.26,.50,.074),(.62,-.45,.48,.072),(.36,-.56,.47,.07),(.05,-.592,.46,.07),(-.22,-.57,.46,.07)]
    baixo = [(-y, z, w, e) for y, z, w, e in cima[:7]] + [(-.36,-.505,.47,.06),(-.05,-.515,.46,.055),(.2,-.50,.44,.055)]
    fita(k, cima, sil, c); fita(k, baixo, sil, c)
    for f, s in ((curva(cima, 24), 1), (curva(baixo, 24), -1)):
        for i in range(44, 74, 7): frisar(k, c, f, i, s, furo)
    f = curva(baixo, 24)
    for q in range(6):
        for x in (-.09, .09): furar(k, c, f, 100+q*9, furo, .024, x)
    k.caixa((.30, .07, .03), (0, -.08, -.632), mat=aco, pai=c, b=.012)
    gira = girador(g)
    def animar(t): gira(t); seg.rotation_euler = (0, 0, -2*PI*t)
    return animar
def frisar(k, c, f, i, lado, mat):
    """Sulco escuro fino atravessado na face de fora da pulseira."""
    t = Vector((0, f[i+1][0]-f[i-1][0], f[i+1][1]-f[i-1][1])).normalized(); n = Vector((0, -t.z, t.y))
    if n.dot(Vector((0, f[i][0], f[i][1]))) < 0: n = -n
    m = Matrix((t.cross(n), t, n)).transposed(); p = Vector((0, f[i][0], f[i][1])) + n*(f[i][3]/2-.003)
    k.caixa((f[i][2]*.62, .013, .010), p, m.to_euler(), mat, c, b=.004, seg=2)
def mostrador(k, c, z):
    """Analógico: numerais, ponteiros, bússola de cor e mostrador menor."""
    br = luz(k, (1, 1, 1), 1.5); ci = luz(k, (.5, .5, .5), .6); la = luz(k, (1, .17, 0), 1.1); az = luz(k, (0, .4, 1), .9); vd = luz(k, (.1, 1, .12), .8)
    for i in range(60):
        a = 6*i
        if i % 5: arco(.512, .010, a-.3, a+.3, z, ci, c)
        else: arco(.500, .030, a-.35, a+.35, z, br, c)
    arco(.512, .012, 300, 360, z+.0004, la, c)
    for h in range(1, 13):
        if h in (3, 6, 9): continue
        a = math.radians(90-30*h); texto(str(h), .125 if h != 12 else .16, .405*math.cos(a), .405*math.sin(a), z, br, c, .003)
    for (x, y), m, f, cor in (((-.27, 0), vd, 270, (.02,.16,.03)), ((.27, 0), az, 200, (0,.05,.17)), ((0, -.27), la, 300, (.17,.03,0))):
        arco(.098, .024, 0, 360, z, luz(k, cor, .35), c, (x, y)); arco(.098, .024, 0, f, z+.0006, m, c, (x, y))
    coracao(.036, -.27, 0, z, luz(k, (1, .02, .06), .9), c); texto('29', .085, .27, 0, z, br, c, .002); texto('82', .085, 0, -.27, z, br, c, .002)
    def mao(comp, larg, graus, alt, m, cauda=0.0):
        a = math.radians(90-graus); u = Vector((math.cos(a), math.sin(a))); w = Vector((-u.y, u.x)); n = 10; h = larg/2
        p = [u*comp + w*h*math.sin(-PI/2+PI*i/n) + u*h*math.cos(-PI/2+PI*i/n) for i in range(n+1)] + [-u*cauda + w*h*math.sin(PI/2+PI*i/n) + u*h*math.cos(PI/2+PI*i/n) for i in range(n+1)]
        return [(q.x, q.y) for q in p]
    pr = luz(k, (0, 0, 0), 0)
    for comp, larg, gr, alt in ((.215, .046, 304.5, .0014), (.325, .036, 54, .0024)):
        plano(mao(comp, larg+.016, gr, alt, br), z+alt, pr, c); plano(mao(comp, larg, gr, alt, br), z+alt+.0004, br, c)
    s = k.vazio('segundos', c); plano(mao(.46, .012, 0, 0, la, .09), z+.0036, la, s); disco(.034, z+.0040, la, s, n=40); disco(.014, z+.0044, pr, s, n=24); return s
