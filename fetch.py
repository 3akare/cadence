"""Fetch the pinned TinyASR sources and verify the uncompressed model assets."""
import concurrent.futures, gzip, hashlib, json, pathlib, subprocess

root = pathlib.Path('build')
rev = 'c2e03f26442ab2e4b9e14c3919a85eede2f86d84'
hf = 'https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/'

def get(url):
    return subprocess.check_output(['curl','--retry','3','-fsSL',url])

def source(entry):
    name = entry['path']
    if entry['type'] != 'blob' or not (name.startswith(('src/', 'include/')) or name in ('Cargo.toml','LICENSE')):
        return
    dest = root / 'tinyasr' / name
    dest.parent.mkdir(exist_ok=True, parents=True)
    data = dest.read_bytes() if dest.exists() else get(f'https://raw.githubusercontent.com/dkaraush/tinyasr/{rev}/{name}')
    if hashlib.sha1(f'blob {len(data)}\0'.encode()+data).hexdigest() != entry['sha']:
        raise ValueError(name)
    if not dest.exists():
        dest.write_bytes(data)

tree = json.loads(get(f'https://api.github.com/repos/dkaraush/tinyasr/git/trees/{rev}?recursive=1'))
with concurrent.futures.ThreadPoolExecutor(6) as pool:
    list(pool.map(source, tree['tree']))

for file,name,digest in [
    ('en-es-it-pt.tzf','en','93d31b5893148bc52012611ad0075fd84d1b51eee5b32bac8fca39fa1c8afdf3'),
    ('silero_vad.onnx','vad','f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31')]:
    dest = root / 'assets' / name
    dest.parent.mkdir(exist_ok=True, parents=True)
    data = dest.read_bytes() if dest.exists() else gzip.decompress(get(hf+file+'.gz'))
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(name)
    if not dest.exists():
        dest.write_bytes(data)
