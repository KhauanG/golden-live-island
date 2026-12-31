"""Junta os quadros prontos em WebP animado (app/src/main/res/raw/m_NOME.webp) e guarda a pose final (p_NOME.webp). Sem quadros finais, usa os da prévia."""
import glob, os, sys
from PIL import Image
raw = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/res/raw'); os.makedirs(raw, exist_ok=True)
nomes = 'watch7 buds_fe watch_ultra pulseira buds2 buds3 buds_live airpods airpods_pro airpods_max tws headphone caixa_som controle carro teclado'.split()
from concurrent.futures import ThreadPoolExecutor
def faz(n):
    fs = sorted(glob.glob(f'/tmp/r3d/{n}/f_*.png')); final = len(fs) == 72
    if not final: fs = [f'/tmp/r3d/{n}/p{i}.png' for i in (1, 2, 3, 4, 5, 0)]
    ims = [Image.open(f).convert('RGBA') for f in fs]; ims = [i.resize((380, 380), Image.LANCZOS) for i in ims]; a = f'{raw}/m_{n}.webp'
    ims[0].save(a, save_all=True, append_images=ims[1:], duration=[42 if final else 300]*(len(ims)), loop=1, quality=78, method=4, minimize_size=False, kmax=24)
    ims[-1].resize((200, 200), Image.LANCZOS).save(f'{raw}/p_{n}.webp', quality=86)
    print(n, 'final' if final else 'provisório', os.path.getsize(a)//1024, 'KB', flush=True)
with ThreadPoolExecutor(2) as x: list(x.map(faz, sys.argv[1:] or nomes))
