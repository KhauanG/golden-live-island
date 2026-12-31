"""Base comum dos aparelhos em 3D da Ilha. Uso (Python com bpy):
  python kit.py NOME previa            -> /tmp/r3d/NOME/previa.png (6 momentos lado a lado)
  python kit.py NOME final [ini] [fim] -> /tmp/r3d/NOME/f_000.png ... (72 quadros, 3 s a 24 por segundo)
Cada aparelho fica em NOME.py com: montar(k) que cria os objetos e devolve animar(t), com t de 0 a 1 em ciclo (t=1 igual a t=0).
Medidas livres; o conjunto precisa caber numa esfera de raio 1 na origem. Eixo Z para cima, câmera olhando de -Y, um pouco de cima.
"""
import bpy, bmesh, sys, os, math, importlib, time
from mathutils import Vector
QUADROS = 72; LADO = 400
# Com estojo, a animação é só a abertura (do fechado à pose final); os outros dão uma volta. Todos param na pose de t=1.
ESTOJO = {'buds_fe', 'buds2', 'buds3', 'buds_live', 'airpods', 'airpods_pro', 'tws'}

def limpar():
    bpy.ops.wm.read_factory_settings(use_empty=True)

def material(nome, cor, metal=0.0, rug=0.35, verniz=0.0, emissao=None, forca=1.0, vidro=0.0, ior=1.45):
    m = bpy.data.materials.new(nome); m.use_nodes = True
    b = next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED')
    def por(k, v):
        if k in b.inputs: b.inputs[k].default_value = v
    por('Base Color', (*cor, 1)); por('Metallic', metal); por('Roughness', rug); por('Coat Weight', verniz); por('Coat Roughness', .05)
    por('Transmission Weight', vidro); por('IOR', ior)
    if emissao: por('Emission Color', (*emissao, 1)); por('Emission Strength', forca)
    return m

def _fim(o, mat, liso=True, pai=None):
    if mat: o.data.materials.append(mat)
    if liso and hasattr(o.data, 'polygons'):
        for p in o.data.polygons: p.use_smooth = True
    if pai: o.parent = pai
    return o
def vazio(nome='grupo', pai=None):
    o = bpy.data.objects.new(nome, None); bpy.context.collection.objects.link(o); o.parent = pai; return o
def bisel(o, larg=.03, seg=4, angulo=40):
    m = o.modifiers.new('bisel', 'BEVEL'); m.width = larg; m.segments = seg; m.limit_method = 'ANGLE'; m.angle_limit = math.radians(angulo); return o
def subdiv(o, n=2):
    m = o.modifiers.new('sub', 'SUBSURF'); m.levels = n; m.render_levels = n; return o
def booleano(o, corte, op='DIFFERENCE'):
    m = o.modifiers.new('bool', 'BOOLEAN'); m.object = corte; m.operation = op; m.solver = 'EXACT'; corte.hide_render = True; return o
def cilindro(r=1, h=1, pos=(0,0,0), rot=(0,0,0), mat=None, pai=None, v=96, b=0.0):
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=h, vertices=v, location=pos, rotation=rot); o = _fim(bpy.context.object, mat, True, pai)
    if b: bisel(o, b)
    return o
def esfera(r=1, pos=(0,0,0), esc=(1,1,1), mat=None, pai=None):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r, segments=64, ring_count=32, location=pos); o = bpy.context.object; o.scale = esc; return _fim(o, mat, True, pai)
def caixa(d=(1,1,1), pos=(0,0,0), rot=(0,0,0), mat=None, pai=None, b=0.05, seg=6):
    bpy.ops.mesh.primitive_cube_add(size=1, location=pos, rotation=rot); o = bpy.context.object; o.scale = d
    bpy.context.view_layer.update(); o.data.transform(__import__('mathutils').Matrix.Diagonal((*d, 1))); o.scale = (1,1,1); _fim(o, mat, True, pai)
    if b: bisel(o, b, seg)
    return o
def toro(R=1, r=.1, pos=(0,0,0), rot=(0,0,0), mat=None, pai=None):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=128, minor_segments=24, location=pos, rotation=rot); return _fim(bpy.context.object, mat, True, pai)
def torneado(perfil, mat=None, pai=None, pos=(0,0,0), rot=(0,0,0), passos=96):
    """Gira o perfil [(raio, z), ...] em volta de Z."""
    me = bpy.data.meshes.new('torno'); vs = []; fs = []; n = len(perfil)
    for i in range(passos):
        a = 2*math.pi*i/passos
        vs += [(r*math.cos(a), r*math.sin(a), z) for r, z in perfil]
    for i in range(passos):
        j = (i+1) % passos
        fs += [(i*n+k, j*n+k, j*n+k+1, i*n+k+1) for k in range(n-1)]
    me.from_pydata(vs, [], fs); me.validate(); o = bpy.data.objects.new('torno', me); bpy.context.collection.objects.link(o)
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    o.location = pos; o.rotation_euler = rot; return _fim(o, mat, True, pai)
def superelipse(a, b, n=4.0, passos=128):
    """Contorno de quadrado arredondado: n=2 elipse, n=4 a 5 squircle."""
    f = lambda c: math.copysign(abs(c)**(2/n), c)
    return [(a*f(math.cos(2*math.pi*i/passos)), b*f(math.sin(2*math.pi*i/passos))) for i in range(passos)]
def camadas(contornos, mat=None, pai=None, pos=(0,0,0), rot=(0,0,0)):
    """Liga contornos [(lista de (x,y), z), ...] com o mesmo número de pontos e fecha as pontas. Serve para caixas, estojos e corpos suaves."""
    n = len(contornos[0][0]); vs = [(x, y, z) for c, z in contornos for x, y in c]; fs = []
    for k in range(len(contornos)-1):
        for i in range(n): j = (i+1) % n; fs.append((k*n+i, k*n+j, (k+1)*n+j, (k+1)*n+i))
    fs += [tuple(reversed(range(n))), tuple(range((len(contornos)-1)*n, len(contornos)*n))]
    me = bpy.data.meshes.new('camadas'); me.from_pydata(vs, [], fs); me.validate(); o = bpy.data.objects.new('camadas', me); bpy.context.collection.objects.link(o)
    o.location = pos; o.rotation_euler = rot; return _fim(o, mat, True, pai)
def tubo(pontos, r=.05, mat=None, pai=None, achatar=None):
    """Tubo suave que passa pelos pontos; achatar=(largura, espessura) faz uma fita (pulseira, arco)."""
    cu = bpy.data.curves.new('tubo', 'CURVE'); cu.dimensions = '3D'; cu.resolution_u = 16
    s = cu.splines.new('BEZIER'); s.bezier_points.add(len(pontos)-1)
    for bp, p in zip(s.bezier_points, pontos): bp.co = p; bp.handle_left_type = bp.handle_right_type = 'AUTO'
    if achatar:
        pf = bpy.data.curves.new('perfil', 'CURVE'); pf.dimensions = '2D'; q = pf.splines.new('POLY'); c = superelipse(achatar[0]/2, achatar[1]/2, 4, 40); q.points.add(len(c)-1)
        for a, (x, y) in zip(q.points, c): a.co = (x, y, 0, 1)
        q.use_cyclic_u = True; po = bpy.data.objects.new('perfil', pf); bpy.context.collection.objects.link(po); po.hide_render = True; cu.bevel_mode = 'OBJECT'; cu.bevel_object = po
    else: cu.bevel_depth = r; cu.bevel_resolution = 8
    cu.use_fill_caps = True; o = bpy.data.objects.new('tubo', cu); bpy.context.collection.objects.link(o)
    if mat: cu.materials.append(mat)
    if pai: o.parent = pai
    return o
def suave(t): t = max(0., min(1., t)); return t*t*(3-2*t)
def janela(t, a, b, c, d):
    """0 até a, sobe até b, fica em 1 até c, desce até d: para abrir e fechar tampas dentro do ciclo."""
    return suave((t-a)/(b-a)) * (1 - suave((t-c)/(d-c)))

def estudio(amostras):
    s = bpy.context.scene; s.render.engine = 'CYCLES'; c = s.cycles; c.device = 'CPU'; c.samples = amostras; c.use_denoising = True
    try: c.denoiser = 'OPENIMAGEDENOISE'
    except Exception: pass
    c.max_bounces = 6; c.use_adaptive_sampling = True; c.adaptive_threshold = .03
    s.render.film_transparent = True; s.render.resolution_x = s.render.resolution_y = LADO; s.render.image_settings.file_format = 'PNG'; s.render.image_settings.color_mode = 'RGBA'
    s.render.threads_mode = 'FIXED'; s.render.threads = int(os.environ.get('FIOS', '2')); s.render.use_persistent_data = True
    s.view_settings.view_transform = 'AgX'
    try: s.view_settings.look = 'AgX - High Contrast'
    except Exception: pass
    w = bpy.data.worlds.new('mundo'); s.world = w; w.use_nodes = True
    bg = next(n for n in w.node_tree.nodes if n.type == 'BACKGROUND'); bg.inputs[0].default_value = (.55, .6, .7, 1); bg.inputs[1].default_value = .22
    def luz(pos, tam, forca, cor=(1,1,1), tam2=None):
        l = bpy.data.lights.new('luz', 'AREA'); l.energy = forca; l.size = tam; l.color = cor
        if tam2: l.shape = 'RECTANGLE'; l.size_y = tam2
        o = bpy.data.objects.new('luz', l); bpy.context.collection.objects.link(o); o.location = pos; o.rotation_euler = (-Vector(pos)).to_track_quat('-Z', 'Y').to_euler()
    luz((-3, -3.4, 4), 2.5, 330); luz((3.6, -1.6, 1.4), .7, 170, (.86, .92, 1), 4); luz((-3.6, 2.2, 1.6), .7, 260, (1, 1, 1), 4); luz((0, 3, 4), 2, 160)
    cam = bpy.data.cameras.new('cam'); cam.lens = 98; oc = bpy.data.objects.new('cam', cam); bpy.context.collection.objects.link(oc)
    oc.location = (0, -6.1, 1.35); oc.rotation_euler = (-Vector(oc.location)).to_track_quat('-Z', 'Y').to_euler(); s.camera = oc

def main():
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); nome, modo = sys.argv[1], sys.argv[2]
    k = sys.modules[__name__]; sys.modules['kit'] = k; limpar(); animar = importlib.import_module(nome).montar(k); estudio(14 if modo == 'previa' else 16)
    d = f'/tmp/r3d/{nome}'; os.makedirs(d, exist_ok=True); s = bpy.context.scene; t0 = time.time()
    if modo == 'previa':
        s.render.resolution_percentage = 75; fs = []
        for i in range(6): animar(i/6); s.render.filepath = f'{d}/p{i}.png'; fs.append(s.render.filepath); bpy.ops.render.render(write_still=True)
        from PIL import Image
        L = 300; w = Image.new('RGB', (L*3, L*2), (28, 28, 32))
        for i, f in enumerate(fs): im = Image.open(f).convert('RGBA'); w.paste(im, (L*(i % 3), L*(i//3)), im)
        w.save(f'{d}/previa.png')
    else:
        a = int(sys.argv[3]) if len(sys.argv) > 3 else 0; b = int(sys.argv[4]) if len(sys.argv) > 4 else QUADROS
        for i in range(a, b):
            f = f'{d}/f_{i:03d}.png'
            if os.path.exists(f): continue
            animar(.5 + (i+1)/(2*QUADROS) if nome in ESTOJO else (i+1)/QUADROS); s.render.filepath = f; bpy.ops.render.render(write_still=True)
    print('pronto', nome, modo, round(time.time()-t0, 1), 's')
if __name__ == '__main__': main()
