"""Writes pack.json, which tells Jlauncher what to install. Usage: python3 tools/pack.py <built jar> <release tag>
The release workflow runs this and attaches the result to the GitHub release, next to the jar."""
import hashlib
import json
import os
import pathlib
import re
import sys

root = pathlib.Path(__file__).resolve().parent.parent
minecraft, forge = re.search(r'net\.minecraftforge:forge:([\d.]+)-([\d.]+)', (root / 'build.gradle').read_text()).groups()
jar, tag = pathlib.Path(sys.argv[1]), sys.argv[2]
data = jar.read_bytes()
repo = os.environ.get('GITHUB_REPOSITORY', 'jannispkz/shrink-beyond')
url = f'https://github.com/{repo}/releases/download/{tag}/{jar.name}'
pack = {'parts': {'net.minecraft': minecraft, 'net.minecraftforge': forge},
        'files': {'mods/' + jar.name: [hashlib.sha512(data).hexdigest(), len(data), url]}}
pathlib.Path('pack.json').write_text(json.dumps(pack))
print(json.dumps(pack, indent=2))
